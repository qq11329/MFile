package com.hm.filemanager.base;

import android.content.ContentResolver;
import android.content.Context;
import android.media.MediaScannerConnection;
import android.net.Uri;
import android.os.Build;
import android.provider.MediaStore;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.atomic.AtomicInteger;

public final class MediaScan {

	private static final int SCAN_CHUNK = 200;

	private static final int ROW_DELETE_CHUNK = 100;

	private static Context appCtx;
	private static ExecutorService exec;

	private MediaScan() {
	}

	public static void init(Context ctx) {
		if (ctx == null) {
			return;
		}
		appCtx = ctx.getApplicationContext();
		if (exec == null || exec.isShutdown()) {
			exec = Executors.newSingleThreadExecutor(new ThreadFactory() {
				@Override
				public Thread newThread(Runnable r) {
					Thread t = new Thread(r, "media-scan");
					t.setDaemon(true);
					return t;
				}
			});
		}
	}

	private static void submit(final Runnable r) {
		if (appCtx == null) {
			LogDog.op("MEDIA-SCAN", "跳过：媒体扫描未初始化");
			return;
		}
		try {
			if (exec == null || exec.isShutdown()) {
				init(appCtx);
			}
			exec.execute(r);
		} catch (Exception e) {
			LogDog.e("MediaScan.submit", e);
		}
	}

	public static void onCreated(String path) {
		if (path == null) {
			return;
		}
		ArrayList<String> list = new ArrayList<String>();
		list.add(path);
		onCreated(list);
	}

	public static void onCreated(List<String> paths) {
		if (paths == null || paths.isEmpty()) {
			return;
		}
		final ArrayList<String> copy = new ArrayList<String>(paths);
		submit(new Runnable() {
			@Override
			public void run() {
				try {
					scanCreatedPaths(copy);
				} catch (Exception e) {
					LogDog.e("MediaScan.onCreated", e);
				}
			}
		});
	}

	private static void scanCreatedPaths(List<String> paths) {
		ArrayList<String> dirs = new ArrayList<String>();
		for (int i = 0; i < paths.size(); i++) {
			String p = paths.get(i);
			if (p == null) {
				continue;
			}
			File f = new File(p);
			if (!f.exists()) {
				LogDog.op("MEDIA-SCAN", "SKIP 路径不存在 " + p);
				continue;
			}
			File dir = f.isDirectory() ? f : f.getParentFile();
			if (dir != null) {
				dirs.add(dir.getAbsolutePath());
			}
		}
		ArrayList<String> roots = collapsePaths(dirs);
		if (roots.isEmpty()) {
			LogDog.op("MEDIA-SCAN", "没有可扫描目录 count=" + paths.size());
			return;
		}
		scanRoots(roots);
	}

	public static void onDeleted(String path) {
		if (path == null) {
			return;
		}
		ArrayList<String> list = new ArrayList<String>();
		list.add(path);
		onDeleted(list);
	}

	public static void onDeleted(List<String> paths) {
		if (paths == null || paths.isEmpty()) {
			return;
		}
		final ArrayList<String> copy = new ArrayList<String>(paths);
		submit(new Runnable() {
			@Override
			public void run() {
				try {
					ArrayList<String> roots = collapsePaths(copy);
					ArrayList<String> failed = deleteRowsBatch(roots);
					if (!failed.isEmpty()) {
						scanMissing(failed);
					}
					LogDog.op("MEDIA-DELETE", "paths=" + copy.size() + " roots=" + roots.size()
						+ " failed=" + failed.size() + " result=" + (failed.isEmpty() ? "OK" : "PARTIAL"));
				} catch (Exception e) {
					LogDog.e("MediaScan.onDeleted", e);
				}
			}
		});
	}

	public static void onMoved(String oldPath, String newPath) {
		if (oldPath == null && newPath == null) {
			return;
		}
		ArrayList<String> olds = new ArrayList<String>();
		ArrayList<String> news = new ArrayList<String>();
		if (oldPath != null) {
			olds.add(oldPath);
		}
		if (newPath != null) {
			news.add(newPath);
		}
		onMovedBatch(olds, news);
	}

	public static void onMovedBatch(List<String> oldPaths, List<String> newPaths) {
		boolean hasOld = oldPaths != null && !oldPaths.isEmpty();
		boolean hasNew = newPaths != null && !newPaths.isEmpty();
		if (!hasOld && !hasNew) {
			return;
		}
		final ArrayList<String> oldCopy = hasOld ? new ArrayList<String>(oldPaths) : new ArrayList<String>();
		final ArrayList<String> newCopy = hasNew ? new ArrayList<String>(newPaths) : new ArrayList<String>();
		submit(new Runnable() {
			@Override
			public void run() {
				try {
					int oldCount = 0;
					if (!oldCopy.isEmpty()) {
						ArrayList<String> oldRoots = collapsePaths(oldCopy);
						oldCount = oldRoots.size();
						ArrayList<String> failed = deleteRowsBatch(oldRoots);
						if (!failed.isEmpty()) {
							scanMissing(failed);
						}
						LogDog.op("MEDIA-DELETE", "move-old paths=" + oldCopy.size() + " roots=" + oldCount
							+ " failed=" + failed.size());
					}
					if (!newCopy.isEmpty()) {
						scanCreatedPaths(newCopy);
					}
					LogDog.op("MEDIA-MOVE", "old=" + oldCopy.size() + " new=" + newCopy.size());
				} catch (Exception e) {
					LogDog.e("MediaScan.onMovedBatch", e);
				}
			}
		});
	}

	private static ArrayList<String> collapsePaths(List<String> paths) {
		ArrayList<String> list = new ArrayList<String>();
		for (int i = 0; i < paths.size(); i++) {
			String p = paths.get(i);
			if (p != null && p.length() > 0) {
				list.add(p);
			}
		}
		Collections.sort(list, new Comparator<String>() {
			@Override
			public int compare(String a, String b) {
				int d = a.length() - b.length();
				return d != 0 ? d : a.compareTo(b);
			}
		});
		ArrayList<String> roots = new ArrayList<String>();
		for (int i = 0; i < list.size(); i++) {
			String p = list.get(i);
			boolean covered = false;
			for (int j = 0; j < roots.size(); j++) {
				String root = roots.get(j);
				if (p.equals(root) || p.startsWith(root + "/")) {
					covered = true;
					break;
				}
			}
			if (!covered) {
				roots.add(p);
			}
		}
		return roots;
	}

	private static void scanRoots(List<String> dirs) {
		int total = dirs.size();
		for (int start = 0; start < total; start += SCAN_CHUNK) {
			int end = Math.min(total, start + SCAN_CHUNK);
			final ArrayList<String> chunk = new ArrayList<String>(dirs.subList(start, end));
			final int chunkSize = chunk.size();
			String[] paths = chunk.toArray(new String[0]);
			LogDog.op("MEDIA-SCAN", "request dirs=" + chunkSize + " first=" + chunk.get(0));
			try {
				final AtomicInteger done = new AtomicInteger(0);
				final AtomicInteger failed = new AtomicInteger(0);
				MediaScannerConnection.scanFile(appCtx, paths, null, new MediaScannerConnection.OnScanCompletedListener() {
					@Override
					public void onScanCompleted(String path, Uri uri) {
						if (uri == null) {
							failed.incrementAndGet();
							LogDog.op("MEDIA-SCAN-FAIL", "扫描返回失败 " + path);
						}
						if (done.incrementAndGet() >= chunkSize) {
							LogDog.op("MEDIA-SCAN", "done count=" + chunkSize + " failed=" + failed.get()
								+ " result=" + (failed.get() == 0 ? "OK" : "PARTIAL"));
						}
					}
				});
			} catch (Exception e) {
				LogDog.e("MediaScan.scanFiles", e);
				LogDog.op("MEDIA-SCAN-FAIL", "扫描调用异常 count=" + chunkSize);
			}
		}
	}

	private static void scanMissing(List<String> paths) {
		for (int start = 0; start < paths.size(); start += SCAN_CHUNK) {
			int end = Math.min(paths.size(), start + SCAN_CHUNK);
			final ArrayList<String> chunk = new ArrayList<String>(paths.subList(start, end));
			try {
				MediaScannerConnection.scanFile(appCtx, chunk.toArray(new String[0]), null,
					new MediaScannerConnection.OnScanCompletedListener() {
						@Override
						public void onScanCompleted(String path, Uri uri) {
							if (uri == null) {
								LogDog.op("MEDIA-DELETE-FALLBACK-FAIL", "兜底扫描失败 " + path);
							}
						}
					});
			} catch (Exception e) {
				LogDog.e("MediaScan.scanMissing", e);
			}
		}
	}

	private static ArrayList<String> deleteRowsBatch(List<String> paths) {
		ArrayList<String> failed = new ArrayList<String>();
		if (paths == null || paths.isEmpty()) {
			return failed;
		}
		ContentResolver cr = appCtx.getContentResolver();
		Uri table = Build.VERSION.SDK_INT >= 29
			? MediaStore.Files.getContentUri(MediaStore.VOLUME_EXTERNAL)
			: MediaStore.Files.getContentUri("external");
		String data = MediaStore.MediaColumns.DATA;
		for (int start = 0; start < paths.size(); start += ROW_DELETE_CHUNK) {
			int end = Math.min(paths.size(), start + ROW_DELETE_CHUNK);
			int count = end - start;
			StringBuilder selection = new StringBuilder();
			String[] args = new String[count * 2];
			for (int i = 0; i < count; i++) {
				if (i > 0) {
					selection.append(" OR ");
				}
				selection.append("(").append(data).append("=? OR ").append(data).append(" LIKE ? ESCAPE '\\')");
				String p = paths.get(start + i);
				args[i * 2] = p;
				args[i * 2 + 1] = escapeLike(p) + "/%";
			}
			try {
				cr.delete(table, selection.toString(), args);
			} catch (Exception e) {
				LogDog.e("MediaScan.deleteRowsBatch", e);
				for (int i = start; i < end; i++) {
					failed.add(paths.get(i));
				}
			}
		}
		return failed;
	}

	private static String escapeLike(String path) {
		return path.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
	}
}