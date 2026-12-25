package com.hm.filemanager.base;

import android.content.Context;
import android.os.Environment;
import android.util.Base64;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

public class RecycleBin {

	public static final String DIR_NAME = ".hm_recycle";
	private static final String ITEMS = "items";
	private static final String INDEX = "index.tsv";
	private static final String PRIVATE_INDEX_DIR = "recycle_index";
	private static final Object LOCK = new Object();
	private static final AtomicInteger SEQ = new AtomicInteger(0);
	private static Context appCtx;

	private RecycleBin() {
	}

	public static void init(Context ctx) {
		if (ctx == null) {
			return;
		}
		Context app = ctx.getApplicationContext();
		appCtx = app != null ? app : ctx;
		try {
			File d = new File(appCtx.getFilesDir(), PRIVATE_INDEX_DIR);
			if (!d.isDirectory() && !d.mkdirs() && !d.isDirectory()) {
				LogDog.e("RecycleBin.init", new IllegalStateException("无法创建回收站索引目录 " + d.getAbsolutePath()));
			}
		} catch (Exception e) {
			LogDog.e("RecycleBin.init", e);
		}
	}

	private static File privateIndexDir() {
		if (appCtx == null) {
			throw new IllegalStateException("回收站私有索引未初始化");
		}
		File d = new File(appCtx.getFilesDir(), PRIVATE_INDEX_DIR);
		if (!d.isDirectory() && !d.mkdirs() && !d.isDirectory()) {
			throw new IllegalStateException("无法创建回收站私有索引目录 " + d.getAbsolutePath());
		}
		return d;
	}

	private static File privateIndexFile(File recBase) {
		File rootFile = recBase.getParentFile();
		String root = canon(rootFile != null ? rootFile.getAbsolutePath() : recBase.getAbsolutePath());
		String tag;
		try {
			tag = Base64.encodeToString(root.getBytes("UTF-8"), Base64.URL_SAFE | Base64.NO_WRAP);
		} catch (Exception e) {
			LogDog.e("RecycleBin.privateIndexFile", e);
			tag = String.valueOf(root.hashCode());
		}
		return new File(privateIndexDir(), tag + ".tsv");
	}

	public static class Entry {
		public String id;
		public String root;
		public String name;
		public String originalPath;
		public long time;
		public long size;
		public boolean isDir;

		public String storedRel;

		public File recycleBase() {
			return new File(root, DIR_NAME);
		}

		public File entryDir() {
			return new File(new File(recycleBase(), ITEMS), id);
		}

		public File storedFile() {
			if (storedRel != null && storedRel.length() > 0) {
				return new File(recycleBase(), storedRel);
			}
			return new File(entryDir(), name);
		}
	}

	public static List<String> volumeRoots() {
		List<String> roots = new ArrayList<String>();
		try {
			File ext = Environment.getExternalStorageDirectory();
			if (ext != null) {
				roots.add(ext.getAbsolutePath());
			}
		} catch (Exception e) {
			LogDog.e("RecycleBin.volumeRoots.ext", e);
		}
		try {
			File storage = new File("/storage");
			File[] fs = storage.listFiles();
			if (fs != null) {
				for (int i = 0; i < fs.length; i++) {
					File f = fs[i];
					String n = f.getName();
					if (n.equals("emulated") || n.equals("self")) {
						continue;
					}
					if (f.isDirectory() && f.canWrite() && !roots.contains(f.getAbsolutePath())) {
						roots.add(f.getAbsolutePath());
					}
				}
			}
		} catch (Exception e) {
			LogDog.e("RecycleBin.volumeRoots.storage", e);
		}
		return roots;
	}

	private static String canon(String path) {
		try {
			return new File(path).getCanonicalPath();
		} catch (Exception e) {
			LogDog.e("RecycleBin.canon", e);
			return new File(path).getAbsolutePath();
		}
	}

	public static String volumeRootFor(String path) {
		if (path == null || path.length() == 0) {
			return null;
		}
		String p = canon(path);
		List<String> roots = volumeRoots();
		for (int i = 0; i < roots.size(); i++) {
			String r = roots.get(i);
			if (p.startsWith(r + "/")) {
				return r;
			}
		}
		return null;
	}

	public static boolean isRecyclePath(String path) {
		if (path == null) {
			return false;
		}
		String p = canon(path);
		List<String> roots = volumeRoots();
		for (int i = 0; i < roots.size(); i++) {
			String rec = canon(roots.get(i)) + "/" + DIR_NAME;
			if (p.equals(rec) || p.startsWith(rec + "/")) {
				return true;
			}
		}
		return false;
	}

	public static boolean isForbiddenRoot(String path) {
		if (path == null || path.length() == 0) {
			return true;
		}
		String p = canon(path);
		if (p.equals("/") || p.equals("/storage") || p.equals("/storage/emulated")) {
			return true;
		}
		List<String> roots = volumeRoots();
		for (int i = 0; i < roots.size(); i++) {
			if (p.equals(canon(roots.get(i)))) {
				return true;
			}
		}
		return false;
	}

	public static boolean touchesRecycle(String path) {
		if (path == null || path.length() == 0) {
			return false;
		}
		String p = canon(path);
		if (isRecyclePath(p)) {
			return true;
		}
		List<String> roots = volumeRoots();
		for (int i = 0; i < roots.size(); i++) {
			String rec = canon(roots.get(i)) + "/" + DIR_NAME;
			if (p.equals("/") || rec.startsWith(p + "/")) {
				return true;
			}
		}
		return false;
	}

	public static boolean isProtected(String path) {
		if (isForbiddenRoot(path)) {
			return true;
		}
		return touchesRecycle(path);
	}

	public static int getIndexLineCount(File indexFile) {
		int n = 0;
		try {
			if (!indexFile.exists()) {
				return 0;
			}
			BufferedReader br = new BufferedReader(new InputStreamReader(new FileInputStream(indexFile), "UTF-8"));
			try {
				while (br.readLine() != null) {
					n++;
				}
			} finally {
				br.close();
			}
		} catch (Exception e) {
			LogDog.e("RecycleBin.lineCount", e);
		}
		return n;
	}

	private static String nextId(File itemsDir) {
		int n = SEQ.incrementAndGet();
		String id = System.currentTimeMillis() + "_" + n;
		File f = new File(itemsDir, id);
		while (f.exists()) {
			n = SEQ.incrementAndGet();
			id = System.currentTimeMillis() + "_" + n;
			f = new File(itemsDir, id);
		}
		return id;
	}

	private static void ensureNoMedia(File recBase) {
		try {
			File nm = new File(recBase, ".nomedia");
			if (!nm.exists()) {
				nm.createNewFile();
			}
		} catch (Exception e) {
			LogDog.e("RecycleBin.ensureNoMedia", e);
		}
	}

	public static boolean moveToRecycle(String path, StringBuilder msg) {
		return moveToRecycle(path, msg, false);
	}

	public static boolean moveToRecycle(String path, StringBuilder msg, boolean scanMedia) {
		if (!PathLock.tryLock(path)) {
			msg.append("正在被其他操作占用，请稍后再试");
			return false;
		}
		try {
			synchronized (LOCK) {
				return moveToRecycleLocked(path, msg, scanMedia);
			}
		} finally {
			PathLock.unlock(path);
		}
	}

	public static boolean moveBackupToRecycle(File backup, File originalDst, StringBuilder msg) {
		if (backup == null || originalDst == null) {
			msg.append("备份路径为空");
			return false;
		}
		String backupPath = backup.getAbsolutePath();
		if (!PathLock.tryLock(backupPath)) {
			msg.append("备份文件正在被其他操作占用");
			return false;
		}
		try {
			synchronized (LOCK) {
				return moveToRecycleLocked(backupPath, originalDst.getName(),
					originalDst.getAbsolutePath(), msg, false, null);
			}
		} finally {
			PathLock.unlock(backupPath);
		}
	}

	public static boolean isRecycleEnabled() {
		try {
			return appCtx != null && Prefs.recycle(appCtx);
		} catch (Exception e) {
			LogDog.e("RecycleBin.isRecycleEnabled", e);
			return false;
		}
	}

	private static boolean moveToRecycleLocked(String path, StringBuilder msg, boolean scanMedia) {
		return moveToRecycleLocked(path, null, null, msg, scanMedia, null);
	}

	private static boolean moveToRecycleLocked(String path, String entryName, String originalPath, StringBuilder msg,
		boolean scanMedia, List<String> mediaOut) {
		File entryDir = null;
		File dst = null;
		boolean renamed = false;
		{
			try {
				File src = new File(path);
				if (!FileOps.pathExistsNoFollow(src)) {
					msg.append("源不存在");
					LogDog.op("RECYCLE-FAIL", path + ": 源不存在");
					return false;
				}
				if (isProtected(path)) {
					msg.append("受保护路径");
					LogDog.op("RECYCLE-FAIL", path + ": 受保护路径");
					return false;
				}
				String root = volumeRootFor(path);
				if (root == null) {
					msg.append("不在可回收存储卷");
					LogDog.op("RECYCLE-FAIL", path + ": 不在可回收存储卷");
					return false;
				}
				File recBase = new File(root, DIR_NAME);
				File itemsDir = new File(recBase, ITEMS);
				String id;
				synchronized (LOCK) {
					if (!itemsDir.isDirectory() && !itemsDir.mkdirs() && !itemsDir.isDirectory()) {
						msg.append("无法创建回收站目录");
						LogDog.op("RECYCLE-FAIL", path + ": 无法创建回收站目录 " + itemsDir.getAbsolutePath());
						return false;
					}
					ensureNoMedia(recBase);
					id = nextId(itemsDir);
					entryDir = new File(itemsDir, id);
					if (!entryDir.isDirectory() && !entryDir.mkdirs() && !entryDir.isDirectory()) {
						msg.append("无法创建回收站条目目录");
						LogDog.op("RECYCLE-FAIL", path + ": 无法创建回收站条目目录 " + entryDir.getAbsolutePath());
						return false;
					}
				}
				boolean wasDir = src.isDirectory() && !FileOps.isSymlink(src);
				long size = wasDir ? -1 : src.length();
				String name = entryName != null ? entryName : src.getName();
				dst = new File(entryDir, name);
				renamed = FileOps.renameChecked(src, dst);
				if (!renamed || !FileOps.pathExistsNoFollow(dst) || FileOps.pathExistsNoFollow(src)) {
					boolean dstHas = dst != null && FileOps.pathExistsNoFollow(dst);
					if (entryDir != null && !dstHas) {
						FileOps.deleteRecursiveUnlocked(entryDir);
					}
					if (dstHas) {
						msg.append("移入回收站失败，文件保留在: " + dst.getAbsolutePath());
					} else {
						msg.append("移入回收站失败(rename)");
					}
					LogDog.op("RECYCLE-FAIL", path + ": " + msg.toString());
					return false;
				}
				Entry e = new Entry();
				e.id = id;
				e.root = root;
				e.name = name;
				e.originalPath = originalPath != null ? originalPath : path;
				e.time = System.currentTimeMillis();
				e.size = size;
				e.isDir = wasDir;
				boolean indexOk;
				synchronized (LOCK) {
					indexOk = appendIndex(recBase, e);
				}
				if (!indexOk) {

					FileOps.renameChecked(dst, src);
					boolean restored = FileOps.pathExistsNoFollow(src) && !FileOps.pathExistsNoFollow(dst);
					if (restored) {
						FileOps.deleteRecursiveUnlocked(entryDir);
						msg.append("回收站索引写入失败，已还原源文件");
					} else {
						msg.append("回收站索引写入失败，回滚失败，文件保留在: "
							+ (FileOps.pathExistsNoFollow(dst) ? dst.getAbsolutePath() : entryDir.getAbsolutePath()));
					}
					LogDog.op("RECYCLE-FAIL", path + ": " + msg.toString());
					return false;
				}
				msg.append(dst.getAbsolutePath());
				LogDog.op("RECYCLE", "id=" + id + " time=" + e.time + " path=" + path + " -> " + dst.getAbsolutePath());
				if (mediaOut != null) {
					mediaOut.add(path);
				} else if (scanMedia) {
					MediaScan.onDeleted(path);
				}
				return true;
			} catch (Exception e) {
				LogDog.e("RecycleBin.moveToRecycle", e);
				if (renamed && dst != null && entryDir != null && FileOps.pathExistsNoFollow(dst)
					&& !FileOps.pathExistsNoFollow(new File(path))) {
					FileOps.renameChecked(dst, new File(path));
					if (FileOps.pathExistsNoFollow(new File(path)) && !FileOps.pathExistsNoFollow(dst)) {
						FileOps.deleteRecursiveUnlocked(entryDir);
					}
				}
				if (FileOps.pathExistsNoFollow(new File(path))) {
					msg.append(e.toString()).append("；已还原源文件");
				} else if (dst != null && FileOps.pathExistsNoFollow(dst)) {
					msg.append(e.toString()).append("；文件保留在: ").append(dst.getAbsolutePath());
				} else {
					msg.append(e.toString());
				}
				LogDog.op("RECYCLE-FAIL", path + ": " + e.toString());
				return false;
			}
		}
	}

	private static boolean hasNestedPaths(String[] paths) {
		String[] cans = new String[paths.length];
		for (int i = 0; i < paths.length; i++) {
			cans[i] = canon(paths[i]);
		}
		java.util.Arrays.sort(cans);
		for (int i = 1; i < cans.length; i++) {
			if (!cans[i].equals(cans[i - 1]) && cans[i].startsWith(cans[i - 1] + "/")) {
				return true;
			}
		}
		return false;
	}

	public static boolean[] moveBatchToRecycle(final String[] paths, boolean multiThread, final boolean scanMedia,
		final FileOps.Progress progress, final int startDone, final String[] messages) {
		final int n = paths == null ? 0 : paths.length;
		final boolean[] res = new boolean[n];
		if (messages != null) {
			for (int i = 0; i < messages.length && i < n; i++) {
				messages[i] = "";
			}
		}
		if (n == 0) {
			return res;
		}
		final AtomicInteger done = new AtomicInteger(startDone);

		final List<String> mediaPaths = java.util.Collections.synchronizedList(new ArrayList<String>());
		try {
			int cores = Runtime.getRuntime().availableProcessors();
			int autoThreads = Math.max(1, cores - 1);
			boolean nested = hasNestedPaths(paths);
			boolean useParallel = multiThread && autoThreads > 1 && n > 1 && !nested;
			if (nested) {
				LogDog.op("RECYCLE-BATCH", "包含父子路径，退回串行 n=" + n);
			}
			if (!useParallel) {
				synchronized (LOCK) {
					for (int i = 0; i < n; i++) {
						if (BusyTracker.isStopRequested() || Thread.currentThread().isInterrupted()) {
							break;
						}
						StringBuilder sb = new StringBuilder();
						boolean ok;
						if (!PathLock.tryLock(paths[i])) {

							res[i] = false;
							if (messages != null && i < messages.length) {
								messages[i] = "正在被其他操作占用，已跳过";
							}
							LogDog.op("RECYCLE-BATCH", "SKIP 被占用 " + paths[i]);
							continue;
						}
						try {
							ok = moveToRecycleLocked(paths[i], null, null, sb, false, mediaPaths);
						} catch (Throwable t) {
							LogDog.e("RecycleBin.moveBatch", t);
							ok = false;
							sb.setLength(0);
							sb.append(t.toString());
						} finally {
							PathLock.unlock(paths[i]);
						}
						res[i] = ok;
						if (messages != null && i < messages.length) {
							messages[i] = sb.toString();
						}
						if (ok && progress != null) {
							progress.onProgress(done.incrementAndGet(), -1, paths[i]);
						}
					}
				}
			} else {
				int threads = Math.min(autoThreads, n);
				final AtomicInteger next = new AtomicInteger(0);
				Thread[] workers = new Thread[threads];
				for (int t = 0; t < threads; t++) {
					Thread th = new Thread(new Runnable() {
						@Override
						public void run() {
							BusyTracker.registerThread(Thread.currentThread());
							try {
								while (true) {
									if (BusyTracker.isStopRequested() || Thread.currentThread().isInterrupted()) {
										break;
									}
									int i = next.getAndIncrement();
									if (i >= n) {
										break;
									}
									StringBuilder sb = new StringBuilder();
									boolean ok;
									if (!PathLock.tryLock(paths[i])) {
										res[i] = false;
										if (messages != null && i < messages.length) {
											messages[i] = "正在被其他操作占用，已跳过";
										}
										LogDog.op("RECYCLE-BATCH", "SKIP 被占用 " + paths[i]);
										continue;
									}
									try {
										ok = moveToRecycleLocked(paths[i], null, null, sb, false, mediaPaths);
									} catch (Throwable ex) {
										LogDog.e("RecycleBin.moveBatch", ex);
										ok = false;
										sb.setLength(0);
										sb.append(ex.toString());
									} finally {
										PathLock.unlock(paths[i]);
									}
									res[i] = ok;
									if (messages != null && i < messages.length) {
										messages[i] = sb.toString();
									}
									if (ok && progress != null) {
										progress.onProgress(done.incrementAndGet(), -1, paths[i]);
									}
								}
							} finally {
								BusyTracker.unregisterThread(Thread.currentThread());
							}
						}
					}, "fm-recycle-" + t);
					workers[t] = th;
					th.start();
				}
				boolean interrupted = false;
				for (int t = 0; t < workers.length; t++) {
					while (workers[t].isAlive()) {
						try {
							workers[t].join();
						} catch (InterruptedException e) {
							interrupted = true;
						}
					}
				}
				if (interrupted) {
					Thread.currentThread().interrupt();
				}
				LogDog.op("RECYCLE-BATCH", "mode=parallel threads=" + threads + " cores=" + cores + " n=" + n);
			}

			if (scanMedia && !mediaPaths.isEmpty()) {
				MediaScan.onDeleted(new ArrayList<String>(mediaPaths));
			}
			return res;
		} finally {

		}
	}

	private static String encodeLine(Entry e) {
		String b64 = Base64.encodeToString(e.originalPath.getBytes(java.nio.charset.StandardCharsets.UTF_8), Base64.NO_WRAP);
		return e.id + "\t" + e.time + "\t" + (e.isDir ? "1" : "0") + "\t" + e.size + "\t" + b64 + "\n";
	}

	private static boolean appendIndex(File recBase, Entry e) {
		File idx;
		try {
			idx = ensurePrivateIndex(recBase);
		} catch (Exception ex) {
			LogDog.e("RecycleBin.appendIndex", ex);
			return false;
		}
		long oldLen = idx.exists() ? idx.length() : 0L;
		FileOutputStream fos = null;
		try {
			String line = encodeLine(e);
			fos = new FileOutputStream(idx, true);
			fos.write(line.getBytes("UTF-8"));
			fos.flush();
			fos.getFD().sync();
			fos.close();
			fos = null;
			return true;
		} catch (Exception ex) {
			LogDog.e("RecycleBin.appendIndex", ex);
			if (fos != null) {
				try {
					fos.close();
				} catch (Exception ce) {
					LogDog.e("RecycleBin.appendIndex.close", ce);
				}
			}
			try {
				if (idx.exists() && idx.length() > oldLen) {
					FileOutputStream cut = new FileOutputStream(idx, true);
					try {
						cut.getChannel().truncate(oldLen);
						cut.getFD().sync();
					} finally {
						cut.close();
					}
				}
			} catch (Exception te) {
				LogDog.e("RecycleBin.appendIndex.truncate", te);
				try {
					java.io.RandomAccessFile raf = new java.io.RandomAccessFile(idx, "rw");
					try {
						raf.setLength(oldLen);
						raf.getFD().sync();
					} finally {
						raf.close();
					}
				} catch (Exception te2) {
					LogDog.e("RecycleBin.appendIndex.truncate2", te2);
				}
			}
			return false;
		}
	}

	private static List<String> readLinesFrom(File index) {
		List<String> lines = new ArrayList<String>();
		try {
			if (!index.exists()) {
				return lines;
			}
			BufferedReader br = new BufferedReader(new InputStreamReader(new FileInputStream(index), "UTF-8"));
			try {
				String l;
				while ((l = br.readLine()) != null) {
					if (l.length() > 0) {
						lines.add(l);
					}
				}
			} finally {
				br.close();
			}
		} catch (Exception e) {
			LogDog.e("RecycleBin.readLinesFrom", e);
			throw new IllegalStateException("无法读取回收站索引: " + e.getMessage(), e);
		}
		return lines;
	}

	private static File ensurePrivateIndex(File recBase) {
		File target = privateIndexFile(recBase);
		if (target.exists()) {
			return target;
		}
		File legacy = new File(recBase, INDEX);
		if (!legacy.exists()) {
			return target;
		}
		List<String> lines = readLinesFrom(legacy);
		if (!writeLinesAtomic(target, lines)) {
			throw new IllegalStateException("旧回收站清单迁移失败 " + legacy.getAbsolutePath());
		}
		try {
			if (legacy.delete()) {
				LogDog.op("RECYCLE-INDEX-MIGRATE", "legacy=" + legacy.getAbsolutePath()
					+ " -> " + target.getAbsolutePath() + " lines=" + lines.size());
			} else {
				LogDog.op("RECYCLE-INDEX-MIGRATE", "私有清单已写入但旧公共清单未能删除: " + legacy.getAbsolutePath());
			}
		} catch (Exception e) {
			LogDog.e("RecycleBin.migrate.deleteLegacy", e);
		}
		return target;
	}

	private static List<String> readIndexLines(File recBase) {
		try {
			return readLinesFrom(ensurePrivateIndex(recBase));
		} catch (Exception e) {
			LogDog.e("RecycleBin.readIndexLines", e);
			if (e instanceof IllegalStateException) {
				throw (IllegalStateException) e;
			}
			throw new IllegalStateException("无法读取回收站索引: " + e.getMessage(), e);
		}
	}

	private static Entry parseLine(String line, String root) {
		try {
			String[] p = line.split("\t");
			if (p.length < 5) {
				return null;
			}
			Entry e = new Entry();
			e.id = p[0];
			e.time = Long.parseLong(p[1]);
			e.isDir = "1".equals(p[2]);
			e.size = Long.parseLong(p[3]);
			if (p.length >= 6) {

				e.storedRel = new String(Base64.decode(p[4], Base64.NO_WRAP), "UTF-8");
				e.originalPath = new String(Base64.decode(p[5], Base64.NO_WRAP), "UTF-8");
			} else {
				e.originalPath = new String(Base64.decode(p[4], Base64.NO_WRAP), "UTF-8");
			}
			e.root = root;
			File f = new File(e.originalPath);
			e.name = f.getName();
			return e;
		} catch (Exception ex) {
			LogDog.e("RecycleBin.parseLine", ex);
			return null;
		}
	}

	public static List<Entry> listEntries(Context ctx) {
		synchronized (LOCK) {
			List<Entry> out = new ArrayList<Entry>();
			List<String> roots = volumeRoots();
			for (int i = 0; i < roots.size(); i++) {
				String root = canon(roots.get(i));
				File recBase = new File(root, DIR_NAME);
				if (!recBase.isDirectory()) {
					continue;
				}
				List<String> lines = readIndexLines(recBase);
				for (int j = 0; j < lines.size(); j++) {
					Entry e = parseLine(lines.get(j), root);
					if (e == null) {
						continue;
					}
					if (FileOps.pathExistsNoFollow(e.storedFile())) {
						out.add(e);
					} else {
						LogDog.op("RECYCLE", "索引条目对应文件不存在，忽略: " + e.originalPath);
					}
				}
			}
			Collections.sort(out, new Comparator<Entry>() {
				@Override
				public int compare(Entry a, Entry b) {
					return a.time > b.time ? -1 : (a.time < b.time ? 1 : 0);
				}
			});
			return out;
		}
	}

	private static boolean writeLinesAtomic(File index, List<String> lines) {
		if (index == null || index.getParentFile() == null) {
			return false;
		}
		File tmp = new File(index.getParentFile(), index.getName() + ".tmp");
		try {
			if (!index.getParentFile().isDirectory() && !index.getParentFile().mkdirs() && !index.getParentFile().isDirectory()) {
				return false;
			}
			StringBuilder sb = new StringBuilder();
			for (int i = 0; i < lines.size(); i++) {
				sb.append(lines.get(i)).append("\n");
			}
			byte[] data = sb.toString().getBytes("UTF-8");
			FileOutputStream fos = new FileOutputStream(tmp, false);
			try {
				fos.write(data);
				fos.flush();
				fos.getFD().sync();
			} finally {
				fos.close();
			}

			if (!tmp.renameTo(index) || tmp.exists() || !index.exists() || index.length() != data.length) {
				LogDog.op("RECYCLE", "索引替换失败 " + index.getAbsolutePath());
				tmp.delete();
				return false;
			}
			return true;
		} catch (Exception e) {
			LogDog.e("RecycleBin.writeLinesAtomic", e);
			try {
				if (tmp.exists()) {
					tmp.delete();
				}
			} catch (Exception ce) {
				LogDog.e("RecycleBin.writeLinesAtomic.cleanup", ce);
			}
			return false;
		}
	}

	private static boolean rewriteIndex(File recBase, List<String> lines) {
		try {
			return writeLinesAtomic(ensurePrivateIndex(recBase), lines);
		} catch (Exception e) {
			LogDog.e("RecycleBin.rewriteIndex", e);
			return false;
		}
	}

	private static boolean removeIndexRecord(File recBase, String id) {
		try {
			List<String> lines = readIndexLines(recBase);
			List<String> keep = new ArrayList<String>();
			for (int i = 0; i < lines.size(); i++) {
				String l = lines.get(i);
				int tab = l.indexOf('\t');
				String lid = tab > 0 ? l.substring(0, tab) : l;
				if (!lid.equals(id)) {
					keep.add(l);
				}
			}
			return rewriteIndex(recBase, keep);
		} catch (Exception e) {
			LogDog.e("RecycleBin.removeIndexRecord", e);
			return false;
		}
	}

	private static void cleanupEmptyParents(File start, File recBase) {
		try {
			File cur = start;
			String basePath = recBase.getCanonicalPath();
			while (cur != null) {
				String cp = cur.getCanonicalPath();
				if (!cp.startsWith(basePath + "/")) {
					break;
				}
				if (cur.exists()) {
					String[] kids = cur.list();
					if (kids == null || kids.length > 0) {
						break;
					}
					cur.delete();
				}
				cur = cur.getParentFile();
			}
		} catch (Exception e) {
			LogDog.e("RecycleBin.cleanupEmptyParents", e);
		}
	}

	public static boolean purge(Entry e, StringBuilder msg) {
		return purge(e, msg, false, false);
	}

	public static boolean purge(Entry e, StringBuilder msg, boolean scanMedia) {
		return purge(e, msg, scanMedia, false);
	}

	public static boolean purge(Entry e, StringBuilder msg, boolean scanMedia, boolean multiThread) {
		return purge(e, msg, scanMedia, multiThread, null);
	}

	public static boolean purge(Entry e, StringBuilder msg, boolean scanMedia, boolean multiThread, FileOps.Progress progress) {
		try {
			synchronized (LOCK) {
				try {
					File stored = e.storedFile();
					File parent = stored.getParentFile();
					boolean ok = FileOps.deletePermanentBatch(new String[]{stored.getAbsolutePath()},
						multiThread, false, progress)[0];
					if (!FileOps.pathExistsNoFollow(stored)) {
						if (e.storedRel != null) {
							cleanupEmptyParents(parent, e.recycleBase());
						} else {
							FileOps.deleteRecursive(e.entryDir());
						}
						boolean idxOk = removeIndexRecord(e.recycleBase(), e.id);
						if (idxOk) {
							msg.append("已删除");
						} else {
							msg.append(ok ? "已删除，但回收站索引更新失败" : "部分删除，且回收站索引更新失败");
						}
						LogDog.op("RECYCLE-PURGE", e.originalPath + " stored=" + stored.getAbsolutePath()
							+ " multiDelete=" + multiThread + (ok ? " OK" : " PARTIAL")
							+ " index=" + idxOk);

						return ok && idxOk;
					}
					msg.append("删除失败");
					LogDog.op("RECYCLE-PURGE-FAIL", e.originalPath + " stored=" + stored.getAbsolutePath() + ": 删除失败");
					return false;
				} catch (Exception ex) {
					LogDog.e("RecycleBin.purge", ex);
					msg.append(ex.toString());
					return false;
				}
			}
		} finally {

		}
	}

	public static boolean emptyAll(Context ctx) {
		return emptyAll(ctx, false, Prefs.multiDelete(ctx));
	}

	public static boolean emptyAll(Context ctx, boolean scanMedia) {
		return emptyAll(ctx, scanMedia, Prefs.multiDelete(ctx));
	}

	public static boolean emptyAll(Context ctx, boolean scanMedia, boolean multiThread) {
		return emptyAll(ctx, scanMedia, multiThread, null);
	}

	public static boolean emptyAll(Context ctx, boolean scanMedia, boolean multiThread, FileOps.Progress progress) {
		try {
			synchronized (LOCK) {
				boolean all = true;
				SeqProgress seq = progress == null ? null : new SeqProgress(progress);
				if (seq != null) {
					seq.onPhase(-1);
				}

				List<String> roots = volumeRoots();
				for (int i = 0; i < roots.size(); i++) {
					try {
						String root = roots.get(i);
						File recBase = new File(canon(root), DIR_NAME);
						if (!recBase.isDirectory()) {
							continue;
						}
						List<String> oldLines;
						try {
							oldLines = readIndexLines(recBase);
						} catch (Exception re) {

							LogDog.e("RecycleBin.emptyAll.readIndex", re);
							all = false;
							continue;
						}
						File itemsDir = new File(recBase, ITEMS);
						File[] items = itemsDir.listFiles();
						ArrayList<String> targets = new ArrayList<String>();
						if (items != null) {
							for (int j = 0; j < items.length; j++) {
								targets.add(items[j].getAbsolutePath());
							}
						}

						File[] direct = recBase.listFiles();
						if (direct != null) {
							for (int j = 0; j < direct.length; j++) {
								String n = direct[j].getName();
								if (n.equals(ITEMS) || n.equals(INDEX) || n.equals(".nomedia") || n.equals(INDEX + ".tmp")) {
									continue;
								}
								targets.add(direct[j].getAbsolutePath());
							}
						}
						if (!targets.isEmpty()) {
							if (seq != null) {
								seq.beginBatch();
							}
							boolean[] oks = FileOps.deletePermanentBatch(targets.toArray(new String[targets.size()]),
								multiThread, false, seq);
							if (seq != null) {
								seq.finishBatch();
							}
							for (int j = 0; j < oks.length; j++) {
								if (!oks[j]) {
									all = false;
								}
							}
						}
						ArrayList<String> keep = new ArrayList<String>();
						for (int j = 0; j < oldLines.size(); j++) {
							String l = oldLines.get(j);
							Entry pe;
							try {
								pe = parseLine(l, root);
							} catch (Exception ex) {
								pe = null;
							}
							if (pe == null || FileOps.pathExistsNoFollow(pe.storedFile())) {
								keep.add(l);
								if (pe != null) {
									all = false;
								}
							}
						}
						if (!rewriteIndex(recBase, keep)) {
							all = false;
						}
						LogDog.op("RECYCLE-EMPTY", recBase.getAbsolutePath() + " multiDelete=" + multiThread
							+ " kept=" + keep.size() + " old=" + oldLines.size() + (all ? " OK" : " PARTIAL"));
					} catch (Exception e) {
						LogDog.e("RecycleBin.emptyAll", e);
						all = false;
					}
				}
				return all;
			}
		} finally {

		}
	}

	private static class SeqProgress implements FileOps.Progress {
		private final FileOps.Progress target;
		private long offset;
		private long lastDone;

		SeqProgress(FileOps.Progress target) {
			this.target = target;
		}

		synchronized void beginBatch() {
			lastDone = 0;
		}

		synchronized void finishBatch() {
			offset += lastDone;
			lastDone = 0;
		}

		@Override
		public void onPhase(long total) {
			target.onPhase(-1);
		}

		@Override
		public synchronized void onProgress(long done, long total, String currentPath) {
			if (done > lastDone) {
				lastDone = done;
			}
			target.onProgress(offset + lastDone, -1, currentPath);
		}

		@Override
		public void onCopyPhase(long totalFiles, long totalBytes) {
			target.onCopyPhase(totalFiles, totalBytes);
		}

		@Override
		public void onCopyProgress(long filesDone, long totalFiles, long bytesDone, long totalBytes, String currentPath) {
			target.onCopyProgress(filesDone, totalFiles, bytesDone, totalBytes, currentPath);
		}

		@Override
		public void onCopyUnknown(long filesDone, long bytesDone, String currentPath) {
			target.onCopyUnknown(filesDone, bytesDone, currentPath);
		}
	}

}
