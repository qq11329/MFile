package com.hm.filemanager.base;

import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.drawable.Drawable;
import android.media.MediaMetadataRetriever;
import android.system.Os;
import android.system.StructStat;
import android.util.LruCache;
import android.widget.ImageView;

import com.hm.filemanager.R;

import java.io.File;
import java.io.FileOutputStream;
import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

public class ThumbLoader {

	private static final int TARGET = 192;
	private static final long MAX_DISK_FILES = 2000;

	private static ThumbLoader inst;

	private final Context appCtx;
	private final LruCache<String, Bitmap> mem;
	private final File diskDir;
	private volatile long activeGen = 0;
	private volatile boolean paused = false;
	private final AtomicLong writes = new AtomicLong(0);
	private final AtomicLong seqGen = new AtomicLong(0);
	private final ConcurrentHashMap<String, AtomicLong> dirVersions = new ConcurrentHashMap<String, AtomicLong>();

	private final Object qLock = new Object();
	private final ArrayList<Task> pending = new ArrayList<Task>();
	private final Set<String> visiblePaths = new HashSet<String>();
	private boolean workersStarted = false;
	private int thumbFailCount = 0;
	private String thumbFailSampleName = null;
	private String thumbFailSampleDetail = null;

	private static class Task {
		String path;
		int type;
		String key;
		long gen;
		long seq;
		WeakReference<ImageView> ref;
	}

	public static synchronized ThumbLoader get(Context ctx) {
		if (inst == null) {
			inst = new ThumbLoader(ctx.getApplicationContext());
		}
		return inst;
	}

	private ThumbLoader(Context app) {
		appCtx = app;
		int maxKb = (int) (Runtime.getRuntime().maxMemory() / 1024);

		final int cacheKb = Math.max(4096, Math.min(12288, maxKb / 10));
		mem = new LruCache<String, Bitmap>(cacheKb) {
			@Override
			protected int sizeOf(String key, Bitmap value) {
				return value == null ? 0 : value.getByteCount() / 1024;
			}
		};
		diskDir = new File(app.getFilesDir(), "thumb_cache");
		if (!diskDir.exists()) {
			diskDir.mkdirs();
		}
	}

	private void ensureWorkers() {
		if (workersStarted) {
			return;
		}
		workersStarted = true;
		for (int i = 0; i < 2; i++) {
			Thread t = new Thread(new Runnable() {
				@Override
				public void run() {
					workerLoop();
				}
			}, "thumb-loader-" + i);
			t.setDaemon(true);
			t.start();
		}
	}

	public void invalidate() {
		activeGen++;
		boolean hasFail;
		synchronized (qLock) {
			pending.clear();
			qLock.notifyAll();
			hasFail = thumbFailCount > 0;
		}
		if (hasFail) {
			flushThumbFailuresIfIdle();
		}
	}

	public void forceRefreshDir(String dir) {
		if (dir == null) {
			return;
		}
		String prefix = dir.endsWith("/") ? dir : (dir + "/");
		AtomicLong version = dirVersions.get(prefix);
		if (version == null) {
			version = new AtomicLong(0);
			AtomicLong old = dirVersions.putIfAbsent(prefix, version);
			if (old != null) {
				version = old;
			}
		}
		version.incrementAndGet();
		invalidate();
		try {
			Map<String, Bitmap> snapshot = mem.snapshot();
			for (String key : snapshot.keySet()) {
				if (key.startsWith(prefix)) {
					mem.remove(key);
				}
			}
		} catch (Exception e) {
			LogDog.e("ThumbLoader.forceRefreshDir", e);
		}
	}

	private String buildKey(String path, int type) {
		File f = new File(path);
		long ctime = 0;
		long ino = 0;
		try {
			StructStat st = Os.lstat(path);
			ctime = st.st_ctime;
			ino = st.st_ino;
		} catch (Exception e) {
			LogDog.e("ThumbLoader.stat", e);
		}
		String dir = f.getParent();
		if (dir == null) {
			dir = "/";
		}
		String prefix = dir.endsWith("/") ? dir : (dir + "/");
		AtomicLong version = dirVersions.get(prefix);
		long forceVersion = version == null ? 0 : version.get();
		return path + "|" + f.length() + "|" + f.lastModified() + "|" + ctime + "|" + ino + "|" + forceVersion + "|" + type + "|orv5";
	}

	public void pause() {
		paused = true;
		invalidate();
		synchronized (qLock) {
			visiblePaths.clear();
		}
	}

	public void resume() {
		paused = false;
		synchronized (qLock) {
			qLock.notifyAll();
		}
	}

	public void setVisiblePaths(Collection<String> paths) {
		synchronized (qLock) {
			visiblePaths.clear();
			if (paths != null) {
				visiblePaths.addAll(paths);
				qLock.notifyAll();
			}
		}
	}

	public boolean supports(int type) {
		return type == FileItem.TYPE_IMAGE || type == FileItem.TYPE_VIDEO
			|| type == FileItem.TYPE_APK || type == FileItem.TYPE_AUDIO;
	}

	public void request(final String path, final int type, final ImageView view) {
		try {
			if (!supports(type)) {
				return;
			}
			final String key = buildKey(path, type);
			final long gen = activeGen;
			view.setTag(R.id.tag_thumb, key);
			Bitmap cached = mem.get(key);
			if (cached != null && !cached.isRecycled()) {
				apply(view, cached, type);
				return;
			}
			if (paused) {
				return;
			}
			Task task = new Task();
			task.path = path;
			task.type = type;
			task.key = key;
			task.gen = gen;
			task.seq = seqGen.incrementAndGet();
			task.ref = new WeakReference<ImageView>(view);
			synchronized (qLock) {
				if (paused || gen != activeGen) {
					return;
				}

				for (int i = 0; i < pending.size(); i++) {
					if (pending.get(i).key.equals(key)) {
						return;
					}
				}
				pending.add(task);
				ensureWorkers();
				qLock.notifyAll();
			}
		} catch (Exception e) {
			LogDog.e("ThumbLoader.request", e);
		}
	}

	private Task takeNextLocked() {
		for (int i = pending.size() - 1; i >= 0; i--) {
			if (pending.get(i).gen != activeGen) {
				pending.remove(i);
			}
		}
		if (pending.isEmpty()) {
			return null;
		}
		int idx = 0;

		for (int i = 0; i < pending.size(); i++) {
			if (visiblePaths.contains(pending.get(i).path)) {
				idx = i;
				break;
			}
		}
		return pending.remove(idx);
	}

	private void workerLoop() {
		while (true) {
			Task t;
			synchronized (qLock) {
				while (true) {
					if (!paused) {
						t = takeNextLocked();
						if (t != null) {
							break;
						}
					}
					try {
						qLock.wait();
					} catch (InterruptedException ie) {
						LogDog.e("ThumbLoader.wait", new RuntimeException(ie.toString()));
					}
				}
			}
			BusyTracker.begin("thumb");
			try {
				if (t.gen != activeGen || paused) {
					continue;
				}
				Bitmap b = loadFromDisk(t.key);
				if (b == null) {
					if (t.gen != activeGen || paused) {
						continue;
					}
					StringBuilder derr = new StringBuilder();
					b = decode(t.path, t.type, derr);
					if (b != null) {
						String saveErr = saveToDisk(t.key, b);
						if (saveErr != null && t.gen == activeGen && !paused) {
							noteThumbFailure(t.path, saveErr);
						}
					}
					if (b == null) {
						if (t.gen == activeGen && !paused && (derr.length() > 0 || t.type != FileItem.TYPE_AUDIO)) {
							String reason = derr.length() > 0 ? derr.toString() : appCtx.getString(R.string.thumb_decode_failed);
							LogDog.e("ThumbLoader.decode", new IllegalStateException("缩略图解码失败 path=" + t.path
								+ " type=" + t.type + " reason=" + reason));
							noteThumbFailure(t.path, reason);
						}
						continue;
					}
				}
				if (b == null) {
					continue;
				}
				mem.put(t.key, b);
				if (t.gen != activeGen || paused) {
					continue;
				}
				final ImageView v = t.ref.get();
				if (v == null) {
					continue;
				}
				final Bitmap fb = b;
				final String fk = t.key;
				final int ft = t.type;
				v.post(new Runnable() {
					@Override
					public void run() {
						Object tag = v.getTag(R.id.tag_thumb);
						if (fk.equals(tag)) {
							apply(v, fb, ft);
						}
					}
				});
			} catch (Throwable e) {
				LogDog.e("ThumbLoader.worker", e);
				if (t.gen == activeGen && !paused) {
					noteThumbFailure(t.path, TaskError.describe(e));
				}
			} finally {
				BusyTracker.end("thumb");
				flushThumbFailuresIfIdle();
			}
		}
	}

	private void noteThumbFailure(String path, String reason) {
		String name;
		try {
			name = new File(path).getName();
		} catch (Exception e) {
			LogDog.e("ThumbLoader.failName", e);
			name = path;
		}
		String detail = reason == null || reason.trim().length() == 0
			? appCtx.getString(R.string.thumb_decode_failed) : reason.trim();
		synchronized (qLock) {
			thumbFailCount++;
			if (thumbFailSampleName == null) {
				thumbFailSampleName = name;
				thumbFailSampleDetail = detail;
			}
		}
	}

	private void flushThumbFailuresIfIdle() {
		int count;
		String sampleName;
		String sampleDetail;
		synchronized (qLock) {
			if (thumbFailCount == 0 || !pending.isEmpty()) {
				return;
			}
			count = thumbFailCount;
			sampleName = thumbFailSampleName;
			sampleDetail = thumbFailSampleDetail;
			thumbFailCount = 0;
			thumbFailSampleName = null;
			thumbFailSampleDetail = null;
		}
		try {
			String name = sampleName == null ? "unknown" : sampleName;
			LogDog.op("THUMB-FAIL", "count=" + count + " sample=" + name + " reason="
				+ (sampleDetail == null ? "" : sampleDetail));
		} catch (Exception e) {
			LogDog.e("ThumbLoader.reportFail", e);
		}
	}

	private void apply(ImageView v, Bitmap b, int type) {
		v.setColorFilter(null);
		if (type == FileItem.TYPE_APK) {
			v.setScaleType(ImageView.ScaleType.FIT_CENTER);
			int p = Codes.dp(appCtx, 4);
			v.setPadding(p, p, p, p);
		} else {
			int p = Codes.dp(appCtx, 2);
			v.setPadding(p, p, p, p);
			v.setScaleType(ImageView.ScaleType.CENTER_CROP);
		}
		v.setImageBitmap(b);
	}

	private File cacheFile(String key) {
		return new File(diskDir, Codes.md5(key) + ".png");
	}

	private Bitmap loadFromDisk(String key) {
		File cf = null;
		try {
			cf = cacheFile(key);
			if (!cf.exists()) {
				return null;
			}
			Bitmap b = BitmapFactory.decodeFile(cf.getAbsolutePath());
			if (b == null) {
				cf.delete();
			}
			return b;
		} catch (Exception e) {
			LogDog.e("ThumbLoader.loadFromDisk", e);
			return null;
		}
	}

	private String saveToDisk(String key, Bitmap b) {
		FileOutputStream fos = null;
		try {
			if (!diskDir.exists()) {
				diskDir.mkdirs();
			}
			File cf = cacheFile(key);
			File tmp = new File(diskDir, cf.getName() + ".tmp");
			fos = new FileOutputStream(tmp, false);
			if (!b.compress(Bitmap.CompressFormat.PNG, 100, fos)) {
				throw new IllegalStateException("缩略图压缩写入失败");
			}
			fos.flush();
			fos.close();
			fos = null;
			if (cf.exists() && !cf.delete()) {
				throw new IllegalStateException("无法替换旧缩略图缓存 " + cf.getName());
			}
			if (!tmp.renameTo(cf)) {
				tmp.delete();
				throw new IllegalStateException("缩略图缓存改名失败 " + cf.getName());
			}
			if (writes.incrementAndGet() % 200 == 0) {
				trimDisk();
			}
			return null;
		} catch (Exception e) {
			LogDog.e("ThumbLoader.saveToDisk", e);
			return TaskError.describe(e);
		} finally {
			if (fos != null) {
				try {
					fos.close();
				} catch (Exception e) {
					LogDog.e("ThumbLoader.saveToDisk.close", e);
				}
			}
		}
	}

	private void trimDisk() {
		try {
			File[] fs = diskDir.listFiles();
			if (fs == null) {
				throw new IllegalStateException("无法读取缩略图缓存目录");
			}
			if (fs.length <= MAX_DISK_FILES) {
				return;
			}
			Arrays.sort(fs, new Comparator<File>() {
				@Override
				public int compare(File a, File b) {
					return a.lastModified() < b.lastModified() ? -1 : (a.lastModified() > b.lastModified() ? 1 : 0);
				}
			});
			int remove = fs.length / 2;
			for (int i = 0; i < remove; i++) {
				fs[i].delete();
			}
		} catch (Exception e) {
			LogDog.e("ThumbLoader.trimDisk", e);
			throw new IllegalStateException("裁剪缩略图缓存失败: " + TaskError.describe(e), e);
		}
	}

	private Bitmap decode(String path, int type, StringBuilder err) {
		if (type == FileItem.TYPE_VIDEO) {
			return decodeVideo(path, err);
		}
		if (type == FileItem.TYPE_IMAGE) {
			return decodeImage(path, err);
		}
		if (type == FileItem.TYPE_APK) {
			return decodeApk(path, err);
		}
		if (type == FileItem.TYPE_AUDIO) {
			return decodeAudio(path, err);
		}
		return null;
	}

	private Bitmap decodeImage(String path, StringBuilder err) {
		try {
			BitmapFactory.Options opts = new BitmapFactory.Options();
			opts.inJustDecodeBounds = true;
			BitmapFactory.decodeFile(path, opts);
			int w = opts.outWidth;
			int h = opts.outHeight;
			if (w <= 0 || h <= 0) {
				return null;
			}
			int sample = 1;
			while (w / (sample * 2) >= TARGET && h / (sample * 2) >= TARGET) {
				sample *= 2;
			}
			BitmapFactory.Options o2 = new BitmapFactory.Options();
			o2.inSampleSize = sample;
			o2.inPreferredConfig = Bitmap.Config.RGB_565;
			Bitmap b = BitmapFactory.decodeFile(path, o2);
			if (b == null) {
				return null;
			}
			b = ImageExif.applyOrientation(b, ImageExif.readOrientation(path));
			return scaleDown(b);
		} catch (Exception e) {
			LogDog.e("ThumbLoader.decodeImage", e);
			if (err != null) {
				err.append(TaskError.describe(e));
			}
			return null;
		} catch (OutOfMemoryError oom) {
			LogDog.e("ThumbLoader.decodeImage.oom", new RuntimeException(oom.toString()));
			if (err != null) {
				err.append(TaskError.describe(oom));
			}
			return null;
		}
	}

	private Bitmap decodeVideo(String path, StringBuilder err) {
		MediaMetadataRetriever mmr = null;
		try {
			mmr = new MediaMetadataRetriever();
			mmr.setDataSource(path);
			Bitmap b = mmr.getFrameAtTime(1000000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC);
			if (b == null) {
				b = mmr.getFrameAtTime(0);
			}
			if (b == null) {
				return null;
			}
			Bitmap scaled = scaleDown(b);
			return markVideoOverlay(scaled);
		} catch (Exception e) {
			LogDog.e("ThumbLoader.decodeVideo", e);
			if (err != null) {
				err.append(TaskError.describe(e));
			}
			return null;
		} catch (OutOfMemoryError oom) {
			LogDog.e("ThumbLoader.decodeVideo.oom", new RuntimeException(oom.toString()));
			if (err != null) {
				err.append(TaskError.describe(oom));
			}
			return null;
		} finally {
			if (mmr != null) {
				try {
					mmr.release();
				} catch (Exception e) {
					LogDog.e("ThumbLoader.release", e);
				}
			}
		}
	}

	private Bitmap markVideoOverlay(Bitmap src) {
		if (src == null) {
			return null;
		}
		try {
			Bitmap out = src.copy(Bitmap.Config.ARGB_8888, true);
			if (out == null) {
				return src;
			}
			Canvas canvas = new Canvas(out);
			int w = out.getWidth();
			int h = out.getHeight();
			float cx = w / 2f;
			float cy = h / 2f;
			float m = Math.min(w, h);
			float strokeWidth = m * 0.064f;
			float radius = m * 0.304f;
			if (radius < 4f) {
				radius = 4f;
			}
			int alpha = 170;
			Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
			paint.setColor(Color.argb(alpha, 255, 255, 255));

			paint.setStyle(Paint.Style.STROKE);
			paint.setStrokeWidth(strokeWidth);
			canvas.drawCircle(cx, cy, radius, paint);

			paint.setStyle(Paint.Style.FILL);
			Path path = new Path();
			path.moveTo(cx - m * 0.064f, cy - m * 0.144f);
			path.lineTo(cx - m * 0.064f, cy + m * 0.144f);
			path.lineTo(cx + m * 0.16f, cy);
			path.close();
			canvas.drawPath(path, paint);
			if (out != src) {
				src.recycle();
			}
			return out;
		} catch (Exception e) {
			LogDog.e("ThumbLoader.markVideoOverlay", e);
			return src;
		}
	}

	private Bitmap decodeApk(String path, StringBuilder err) {
		try {
			PackageManager pm = appCtx.getPackageManager();
			android.content.pm.PackageInfo pi = pm.getPackageArchiveInfo(path, PackageManager.GET_ACTIVITIES);
			if (pi == null) {
				if (err != null) {
					err.append("安装包解析失败：PackageInfo 为空");
				}
				return null;
			}
			ApplicationInfo ai = pi.applicationInfo;
			if (ai == null) {
				if (err != null) {
					err.append("安装包解析失败：applicationInfo 为空");
				}
				return null;
			}
			ai.sourceDir = path;
			ai.publicSourceDir = path;
			Drawable d = ai.loadIcon(pm);
			if (d == null) {
				if (err != null) {
					err.append("安装包图标为空");
				}
				return null;
			}
			Bitmap out = Bitmap.createBitmap(TARGET, TARGET, Bitmap.Config.ARGB_8888);
			Canvas c = new Canvas(out);
			d.setBounds(0, 0, TARGET, TARGET);
			d.draw(c);
			return out;
		} catch (Exception e) {
			LogDog.e("ThumbLoader.decodeApk", e);
			if (err != null) {
				err.append(TaskError.describe(e));
			}
			return null;
		} catch (OutOfMemoryError oom) {
			LogDog.e("ThumbLoader.decodeApk.oom", new RuntimeException(oom.toString()));
			if (err != null) {
				err.append(TaskError.describe(oom));
			}
			return null;
		}
	}

	private Bitmap decodeAudio(String path, StringBuilder err) {
		MediaMetadataRetriever mmr = null;
		try {
			mmr = new MediaMetadataRetriever();
			mmr.setDataSource(path);
			byte[] pic = mmr.getEmbeddedPicture();
			if (pic == null || pic.length == 0) {
				return null;
			}
			BitmapFactory.Options opts = new BitmapFactory.Options();
			opts.inJustDecodeBounds = true;
			BitmapFactory.decodeByteArray(pic, 0, pic.length, opts);
			int w = opts.outWidth;
			int h = opts.outHeight;
			if (w <= 0 || h <= 0) {
				return null;
			}
			int sample = 1;
			while (w / (sample * 2) >= TARGET && h / (sample * 2) >= TARGET) {
				sample *= 2;
			}
			BitmapFactory.Options o2 = new BitmapFactory.Options();
			o2.inSampleSize = sample;
			o2.inPreferredConfig = Bitmap.Config.RGB_565;
			Bitmap b = BitmapFactory.decodeByteArray(pic, 0, pic.length, o2);
			if (b == null) {
				return null;
			}
			return scaleDown(b);
		} catch (Exception e) {
			LogDog.e("ThumbLoader.decodeAudio", e);
			if (err != null) {
				err.append(TaskError.describe(e));
			}
			return null;
		} catch (OutOfMemoryError oom) {
			LogDog.e("ThumbLoader.decodeAudio.oom", new RuntimeException(oom.toString()));
			if (err != null) {
				err.append(TaskError.describe(oom));
			}
			return null;
		} finally {
			if (mmr != null) {
				try {
					mmr.release();
				} catch (Exception e) {
					LogDog.e("ThumbLoader.decodeAudio.release", e);
				}
			}
		}
	}

	private Bitmap scaleDown(Bitmap b) {
		try {
			int w = b.getWidth();
			int h = b.getHeight();
			int max = Math.max(w, h);
			if (max <= TARGET) {
				return b;
			}
			float s = (float) TARGET / max;
			int nw = Math.max(1, (int) (w * s));
			int nh = Math.max(1, (int) (h * s));
			Bitmap r = Bitmap.createScaledBitmap(b, nw, nh, true);
			if (r != b) {
				b.recycle();
			}
			return r;
		} catch (Exception e) {
			LogDog.e("ThumbLoader.scaleDown", e);
			return b;
		}
	}

	public void clearCache() {
		synchronized (this) {
			invalidate();
			mem.evictAll();
			try {
				File[] fs = diskDir.listFiles();
				if (fs != null) {
					for (int i = 0; i < fs.length; i++) {
						fs[i].delete();
					}
				}
			} catch (Exception e) {
				LogDog.e("ThumbLoader.clearCache", e);
			}
		}
	}
}