package com.hm.filemanager.base;

import java.io.Closeable;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Formatter;
import java.util.HashSet;
import java.util.List;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicIntegerArray;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.locks.ReentrantLock;
import java.util.zip.CRC32;

public class FileOps {

	public static final int CONFLICT_OVERWRITE = 0;
	public static final int CONFLICT_RENAME = 1;
	public static final int CONFLICT_SKIP = 2;

	public static boolean isPathBusy(String path) {
		return PathLock.isLocked(path);
	}
	private static final AtomicLong TEMP_SEQ = new AtomicLong(0);

	private FileOps() {
	}

	public static class Result {
		public int ok = 0;
		public int failed = 0;
		public int skipped = 0;
		public final ArrayList<String> errors = new ArrayList<String>();
		public final ArrayList<String> warnings = new ArrayList<String>();

		public final ArrayList<String> targets = new ArrayList<String>();

		public synchronized void addTarget(String path) {
			if (path != null && path.length() > 0) {
				targets.add(path);
			}
		}

		public synchronized void addError(String s) {
			failed++;
			errors.add(s);
		}

		public synchronized void addWarning(String s) {
			warnings.add(s);
		}
	}

	public interface Progress {
		void onPhase(long total);

		void onProgress(long done, long total, String currentPath);

		void onCopyPhase(long totalFiles, long totalBytes);

		void onCopyProgress(long filesDone, long totalFiles, long bytesDone, long totalBytes, String currentPath);

		void onCopyUnknown(long filesDone, long bytesDone, String currentPath);
	}

	private static class FileTask {
		File src;
		File dst;
		int srcIndex;
	}

	private static class DirTime {
		File dir;
		long time;
	}

	private static class Resolved {
		String srcPath;
		File src;
		File dst;
		File stage;
		boolean overwrite;
	}

	private static class CopyPlan {
		final ArrayList<FileTask> tasks = new ArrayList<FileTask>();
		final ArrayList<DirTime> dirTimes = new ArrayList<DirTime>();
		String[] srcs;
		String[] dsts;
		String[] srcErr;
		int[] srcTotal;
		Resolved[] resolved;
	}

	public static boolean pathExistsNoFollow(File f) {
		if (f == null) {
			return false;
		}
		try {
			android.system.StructStat st = android.system.Os.lstat(f.getAbsolutePath());
			return st != null;
		} catch (Exception e) {

			return f.exists();
		}
	}

	public static boolean isSymlink(File f) {
		if (f == null) {
			return false;
		}
		try {
			android.system.StructStat st = android.system.Os.lstat(f.getAbsolutePath());
			return android.system.OsConstants.S_ISLNK(st.st_mode);
		} catch (Exception e) {
			LogDog.e("FileOps.isSymlink", e);

			return f.exists();
		}
	}

	static class TargetGuard {
		final File dst;
		File backup;
		String err;

		TargetGuard(File dst) {
			this.dst = dst;
		}

		boolean restoreBackup() {
			if (backup == null) {
				return true;
			}
			if (!pathExistsNoFollow(backup)) {
				err = "旧目标备份不存在: " + backup.getAbsolutePath();
				return false;
			}
			if (pathExistsNoFollow(dst)) {
				err = "目标位置已被占用，无法恢复旧目标，备份保留在: " + backup.getAbsolutePath();
				return false;
			}
			if (!renameChecked(backup, dst)) {
				err = "恢复旧目标失败，备份保留在: " + backup.getAbsolutePath();
				return false;
			}
			backup = null;
			return true;
		}

		File cleanupBackup() {
			if (backup == null) {
				return null;
			}
			boolean wantRecycle = false;
			try {
				String bp = backup.getAbsolutePath();
				wantRecycle = RecycleBin.isRecycleEnabled() && RecycleBin.volumeRootFor(bp) != null
					&& !RecycleBin.isRecyclePath(bp) && !RecycleBin.isProtected(bp);
			} catch (Exception e) {
				LogDog.e("FileOps.cleanupBackup.check", e);
				wantRecycle = false;
			}
			if (wantRecycle) {
				boolean moved = false;
				try {
					StringBuilder msg = new StringBuilder();
					moved = RecycleBin.moveBackupToRecycle(backup, dst, msg);
					if (moved) {
						LogDog.op("OVERWRITE-RECYCLE", dst.getAbsolutePath() + " 旧目标已移入回收站 " + msg);
					} else {
						LogDog.op("OVERWRITE-RECYCLE-FAIL", dst.getAbsolutePath() + ": " + msg);
					}
				} catch (Exception e) {
					LogDog.e("FileOps.cleanupBackup.recycle", e);
					moved = false;
				}
				if (moved || !pathExistsNoFollow(backup)) {
					backup = null;
					return null;
				}

				return backup;
			}
			boolean ok = deleteRecursive(backup, false, null);
			if (!ok || pathExistsNoFollow(backup)) {
				return backup;
			}
			backup = null;
			return null;
		}
	}

	static File newTempSibling(File parent, String prefix) {
		if (parent == null) {
			return null;
		}
		String tag = prefix + Long.toHexString(System.currentTimeMillis()) + "_" + TEMP_SEQ.incrementAndGet();
		File f = new File(parent, tag);
		int n = 0;
		while (pathExistsNoFollow(f)) {
			n++;
			f = new File(parent, tag + "_" + n);
		}
		return f;
	}

	static boolean renameChecked(File src, File dst) {
		if (src == null || dst == null) {
			return false;
		}
		if (pathExistsNoFollow(dst)) {
			return false;
		}
		boolean r = src.renameTo(dst);
		boolean ok = pathExistsNoFollow(dst) && !pathExistsNoFollow(src);
		if (r != ok) {
			LogDog.op("RENAME-CHECK", "renameTo=" + r + " actual=" + ok + " " + src.getAbsolutePath() + " -> " + dst.getAbsolutePath());
		}
		return ok;
	}

	static TargetGuard backupTarget(File dst) {
		TargetGuard g = new TargetGuard(dst);
		if (!pathExistsNoFollow(dst)) {
			return g;
		}
		File parent = dst.getParentFile();
		if (parent == null) {
			g.err = "目标没有父目录，无法备份旧目标";
			return g;
		}
		File bak = newTempSibling(parent, ".hm_bak_");
		if (bak == null || !renameChecked(dst, bak)) {
			g.err = "无法备份旧目标 " + dst.getAbsolutePath();
			return g;
		}
		LogDog.op("OVERWRITE-BACKUP", dst.getAbsolutePath() + " -> " + bak.getAbsolutePath());
		g.backup = bak;
		return g;
	}

	public static boolean forceSyncTree(File f) {
		if (f == null || !pathExistsNoFollow(f)) {
			return true;
		}
		try {
			if (isSymlink(f)) {
				return true;
			}
			if (f.isDirectory()) {
				File[] children = f.listFiles();
				boolean all = true;
				if (children != null) {
					for (int i = 0; i < children.length; i++) {
						if (!forceSyncTree(children[i])) {
							all = false;
						}
					}
				}
				syncDirectory(f);
				return all;
			}
			FileInputStream in = null;
			try {
				in = new FileInputStream(f);
				in.getFD().sync();
			} finally {
				closeQuietly(in);
			}
			return true;
		} catch (Exception e) {
			LogDog.e("FileOps.forceSyncTree", e);
			LogDog.op("FSYNC-FAIL", f.getAbsolutePath() + ": " + e);
			return false;
		}
	}

	private static void syncDirectory(File dir) {
		java.io.FileDescriptor fd = null;
		try {
			fd = android.system.Os.open(dir.getAbsolutePath(), android.system.OsConstants.O_RDONLY, 0);
			if (fd != null) {
				android.system.Os.fsync(fd);
			}
		} catch (Exception e) {
			LogDog.e("FileOps.syncDirectory", e);
		} finally {
			if (fd != null) {
				try {
					android.system.Os.close(fd);
				} catch (Exception e) {
					LogDog.e("FileOps.syncDirectory.close", e);
				}
			}
		}
	}

	private static void closeQuietly(Closeable c) {
		if (c == null) {
			return;
		}
		try {
			c.close();
		} catch (Exception e) {
			LogDog.e("FileOps.close", e);
		}
	}

	public static boolean deleteRecursive(File f) {
		return deleteRecursive(f, false, null);
	}

	public static boolean deleteRecursive(File f, boolean scanMedia) {
		return deleteRecursive(f, scanMedia, null);
	}

	public static boolean deleteRecursive(File f, boolean scanMedia, Progress progress) {
		if (!PathLock.tryLock(f.getAbsolutePath())) {
			LogDog.op("DELETE-LOCK-BUSY", f.getAbsolutePath());
			return false;
		}
		try {
			ArrayList<String> removed = scanMedia ? new ArrayList<String>() : null;
			long[] done = new long[]{0};
			boolean ok = deleteRecursiveInternal(f, removed, progress, done);
			if (scanMedia && removed != null && !removed.isEmpty()) {
				MediaScan.onDeleted(removed);
			}
			return ok;
		} finally {
			PathLock.unlock(f.getAbsolutePath());
		}
	}

	static boolean deleteRecursiveUnlocked(File f) {
		try {
			return deleteRecursiveInternal(f, null, null, new long[]{0});
		} catch (Exception e) {
			LogDog.e("FileOps.deleteRecursiveUnlocked", e);
			return false;
		}
	}

	private static class DelTask {
		final File file;
		final int rootIndex;
		final boolean finalOnly;
		final Wait parent;

		DelTask(File file, int rootIndex, boolean finalOnly, Wait parent) {
			this.file = file;
			this.rootIndex = rootIndex;
			this.finalOnly = finalOnly;
			this.parent = parent;
		}
	}

	private interface Wait {
		void done();
	}

	private static class ParallelDelete {
		private final int threadCount;
		private final List<String> removed;
		private final Progress progress;
		private final LinkedBlockingQueue<DelTask> queue = new LinkedBlockingQueue<DelTask>();
		private final AtomicInteger pending = new AtomicInteger(0);
		private final AtomicInteger done;
		private final AtomicBoolean stop = new AtomicBoolean(false);
		private AtomicIntegerArray rootFailed;

		ParallelDelete(int threadCount, List<String> removed, Progress progress, int startDone) {
			this.threadCount = threadCount;
			this.removed = removed;
			this.progress = progress;
			this.done = new AtomicInteger(startDone);
		}

		private class DirWait implements Wait {
			final File dir;
			final int rootIndex;
			final AtomicInteger remaining;
			final Wait parent;

			DirWait(File dir, int rootIndex, int count, Wait parent) {
				this.dir = dir;
				this.rootIndex = rootIndex;
				this.remaining = new AtomicInteger(count);
				this.parent = parent;
			}

			@Override
			public void done() {
				if (remaining.decrementAndGet() == 0) {

					queue.offer(new DelTask(dir, rootIndex, true, parent));
				}
			}
		}

		boolean[] run(String[] roots) {
			int n = roots.length;
			rootFailed = new AtomicIntegerArray(n);
			for (int i = 0; i < n; i++) {
				enqueue(new DelTask(new File(roots[i]), i, false, null), true);
			}
			Thread[] workers = new Thread[threadCount];
			for (int i = 0; i < threadCount; i++) {
				Thread th = new Thread(new Runnable() {
					@Override
					public void run() {
						BusyTracker.registerThread(Thread.currentThread());
						try {
							work();
						} finally {
							BusyTracker.unregisterThread(Thread.currentThread());
						}
					}
				}, "fm-del-" + i);
				workers[i] = th;
				th.start();
			}
			boolean interrupted = false;
			for (int i = 0; i < workers.length; i++) {
				while (workers[i].isAlive()) {
					try {
						workers[i].join();
					} catch (InterruptedException e) {
						interrupted = true;
						stop.set(true);
					}
				}
			}
			if (interrupted) {
				Thread.currentThread().interrupt();
			}
			boolean[] res = new boolean[n];
			for (int i = 0; i < n; i++) {
				res[i] = rootFailed.get(i) == 0 && !new File(roots[i]).exists();
			}
			return res;
		}

		private void enqueue(DelTask t, boolean countPending) {
			if (countPending) {
				pending.incrementAndGet();
			}
			queue.offer(t);
		}

		private void work() {
			try {
				while (!stop.get() && !BusyTracker.isStopRequested() && !Thread.currentThread().isInterrupted()) {
					DelTask t = queue.poll(5, TimeUnit.MILLISECONDS);
					if (t == null) {
						if (pending.get() == 0) {
							break;
						}
						continue;
					}
					boolean keepPending = process(t);
					if (!keepPending) {
						pending.decrementAndGet();
					}
				}
			} catch (InterruptedException e) {

			}
		}

		private boolean process(DelTask t) {
			File f = t.file;
			try {
				if (!pathExistsNoFollow(f)) {
					notifyParent(t);
					return false;
				}
				boolean isDir = f.isDirectory() && !isSymlink(f);
				if (isDir && !t.finalOnly) {
					File[] children = f.listFiles();
					if (children == null) {
						LogDog.op("DELETE-FAIL", "无法列出目录 " + f.getAbsolutePath());
						rootFailed.incrementAndGet(t.rootIndex);
						notifyParent(t);
						return false;
					}
					if (children.length > 0) {
						DirWait wait = new DirWait(f, t.rootIndex, children.length, t.parent);
						for (int i = 0; i < children.length; i++) {
							enqueue(new DelTask(children[i], t.rootIndex, false, wait), true);
						}
						return true;
					}
				}
				boolean deleted = f.delete();
				boolean ok = deleted || !f.exists();
				if (!ok) {
					LogDog.op("DELETE-FAIL", "无法删除" + (isDir ? "目录 " : "文件 ") + f.getAbsolutePath());
					rootFailed.incrementAndGet(t.rootIndex);
				} else {
					LogDog.op(isDir ? "DELETE-DIR" : "DELETE-FILE", f.getAbsolutePath());
					if (removed != null) {
						synchronized (removed) {
							removed.add(f.getAbsolutePath());
						}
					}
					if (progress != null) {
						progress.onProgress(done.incrementAndGet(), -1, f.getAbsolutePath());
					}
				}
				notifyParent(t);
				return false;
			} catch (Exception e) {
				LogDog.e("FileOps.deleteParallel", e);
				rootFailed.incrementAndGet(t.rootIndex);
				try {
					notifyParent(t);
				} catch (Exception ex) {
					LogDog.e("FileOps.deleteParallel.parent", ex);
				}
				return false;
			}
		}

		private void notifyParent(DelTask t) {
			if (t.parent != null) {
				t.parent.done();
			}
		}
	}

	private static boolean deleteRecursiveInternal(File f, List<String> removed, Progress progress, long[] done) {
		if (f == null) {
			return false;
		}
		if (BusyTracker.isStopRequested() || Thread.currentThread().isInterrupted()) {
			return false;
		}
		try {
			if (!pathExistsNoFollow(f)) {
				return true;
			}
			if (f.isDirectory() && !isSymlink(f)) {
				File[] children = f.listFiles();
				if (children == null) {
					LogDog.op("DELETE-FAIL", "无法列出目录 " + f.getAbsolutePath());
					return false;
				}
				boolean all = true;
				for (int i = 0; i < children.length; i++) {
					if (!deleteRecursiveInternal(children[i], removed, progress, done)) {
						all = false;
					}
				}
				boolean r = f.delete();
				boolean gone = r || !pathExistsNoFollow(f);
				if (!gone) {
					LogDog.op("DELETE-FAIL", "无法删除目录 " + f.getAbsolutePath());
				} else {
					LogDog.op("DELETE-DIR", f.getAbsolutePath());
				}
				boolean ok = all && gone;
				if (ok) {
					if (removed != null) {
						removed.add(f.getAbsolutePath());
					}
					if (progress != null) {
						done[0]++;
						progress.onProgress(done[0], -1, f.getAbsolutePath());
					}
				}
				return ok;
			}
			boolean r = f.delete();
			boolean gone = r || !pathExistsNoFollow(f);
			if (!gone) {
				LogDog.op("DELETE-FAIL", "无法删除文件 " + f.getAbsolutePath());
			} else {
				LogDog.op("DELETE-FILE", f.getAbsolutePath());
			}
			boolean ok = gone;
			if (ok) {
				if (removed != null) {
					removed.add(f.getAbsolutePath());
				}
				if (progress != null) {
					done[0]++;
					progress.onProgress(done[0], -1, f.getAbsolutePath());
				}
			}
			return ok;
		} catch (Exception e) {
			LogDog.e("FileOps.deleteRecursive", e);
			return false;
		}
	}

	public static boolean copyRecursive(File src, File dst) {
		return copyRecursive(src, dst, false, null);
	}

	public static boolean copyRecursive(File src, File dst, boolean multiThread, Progress progress) {
		String srcPath = src == null ? "" : src.getAbsolutePath();
		String dstPath = dst == null ? "" : dst.getAbsolutePath();
		if (!PathLock.tryLockPair(srcPath, dstPath)) {
			LogDog.op("COPY-LOCK-BUSY", srcPath + " -> " + dstPath);
			return false;
		}
		try {
			if (src == null || dst == null || !pathExistsNoFollow(src) || pathExistsNoFollow(dst)) {
				return false;
			}
			File parent = dst.getParentFile();
			if (parent == null || (!parent.exists() && !parent.mkdirs())) {
				return false;
			}
			File stage = newTempSibling(parent, ".hm_tmp_");
			if (stage == null || !copyToStagePath(src, stage, multiThread, progress)) {
				if (stage != null) {
					deleteRecursive(stage, false, null);
				}
				return false;
			}
			if (!renameChecked(stage, dst)) {
				deleteRecursive(stage, false, null);
				return false;
			}
			return true;
		} catch (Exception e) {
			LogDog.e("FileOps.copyRecursive", e);
			return false;
		} finally {
			PathLock.unlockPair(srcPath, dstPath);
		}
	}

	static boolean copyToStagePath(File src, File stage, boolean multiThread, Progress progress) {
		try {
			Resolved rs = new Resolved();
			rs.srcPath = src == null ? "null" : src.getAbsolutePath();
			rs.src = src;
			rs.dst = stage;
			rs.stage = null;
			Result r = new Result();
			streamCopy(new Resolved[]{rs}, false, multiThread, progress, r);
			return r.ok == 1 && r.failed == 0 && r.warnings.isEmpty() && stage != null && pathExistsNoFollow(stage);
		} catch (Exception e) {
			LogDog.e("FileOps.copyToStagePath", e);
			return false;
		}
	}

	public static boolean moveFile(File src, File dst) {
		String srcPath = src == null ? "" : src.getAbsolutePath();
		String dstPath = dst == null ? "" : dst.getAbsolutePath();
		if (!PathLock.tryLockPair(srcPath, dstPath)) {
			LogDog.op("MOVE-LOCK-BUSY", srcPath + " -> " + dstPath);
			return false;
		}
		try {
			return moveFileInternal(src, dst, false, false, null);
		} finally {
			PathLock.unlockPair(srcPath, dstPath);
		}
	}

	private static boolean moveFileInternal(File src, File dst, boolean scanMedia, boolean multiThread, Progress progress) {
		try {
			if (src == null || dst == null || !pathExistsNoFollow(src)) {
				return false;
			}
			if (pathExistsNoFollow(dst)) {
				return false;
			}
			File parent = dst.getParentFile();
			if (parent == null || (!parent.exists() && !parent.mkdirs())) {
				return false;
			}
			if (renameChecked(src, dst)) {
				LogDog.op("MOVE", src.getAbsolutePath() + " -> " + dst.getAbsolutePath() + " (rename)");
				return true;
			}
			LogDog.op("MOVE", "rename 失败，回退复制到暂存再替换: " + src.getAbsolutePath() + " -> " + dst.getAbsolutePath());
			File stage = newTempSibling(parent, ".hm_tmp_");
			if (stage == null || !copyToStagePath(src, stage, multiThread, progress)) {
				if (stage != null) {
					deleteRecursive(stage, false, null);
				}
				LogDog.op("MOVE-FAIL", "复制阶段失败 " + src.getAbsolutePath() + " -> " + dst.getAbsolutePath());
				return false;
			}
			if (!renameChecked(stage, dst)) {
				deleteRecursive(stage, false, null);
				LogDog.op("MOVE-FAIL", "暂存替换失败 " + src.getAbsolutePath() + " -> " + dst.getAbsolutePath());
				return false;
			}

			if (!forceSyncTree(dst)) {
				LogDog.op("MOVE-FAIL", "强制写盘失败，未删除源 " + src.getAbsolutePath() + " -> " + dst.getAbsolutePath());
				return false;
			}
			if (!deleteRecursive(src, false, null) || pathExistsNoFollow(src)) {
				LogDog.op("MOVE-FAIL", "已复制但源未删净 " + src.getAbsolutePath());
				return false;
			}
			LogDog.op("MOVE", src.getAbsolutePath() + " -> " + dst.getAbsolutePath() + " (copy+delete)");
			return true;
		} catch (Exception e) {
			LogDog.e("FileOps.moveFile", e);
			return false;
		}
	}

	public static File uniqueFile(File dir, String name) {
		return uniqueFile(dir, name, null);
	}

	private static File uniqueFile(File dir, String name, HashSet<String> reserved) {
		String base = name;
		String ext = "";
		int dot = name.lastIndexOf('.');
		if (dot > 0) {
			base = name.substring(0, dot);
			ext = name.substring(dot);
		}
		File f = new File(dir, name);
		long i = 1;
		while (pathExistsNoFollow(f) || (reserved != null && reserved.contains(f.getAbsolutePath()))) {
			f = new File(dir, base + " (" + i + ")" + ext);
			i++;
		}
		return f;
	}

	static String cleanupBackupWarning(TargetGuard guard, String srcPath, File dst, Result r) {
		if (guard == null) {
			return null;
		}
		File left = guard.cleanupBackup();
		if (left == null) {
			return null;
		}
		String w = "旧目标备份未能清理，保留在: " + left.getAbsolutePath();
		LogDog.op("OVERWRITE-BACKUP", w);
		if (r != null) {
			r.addWarning(srcPath + " -> " + dst.getAbsolutePath() + ": " + w);
		}
		return w;
	}

	static String rollbackTarget(TargetGuard guard) {
		if (guard == null || guard.backup == null) {
			return "";
		}
		if (guard.restoreBackup()) {
			LogDog.op("OVERWRITE-ROLLBACK", "已恢复旧目标 " + guard.dst.getAbsolutePath());
			return "";
		}
		String e = guard.err != null ? guard.err : ("旧目标恢复失败，备份保留在: " + guard.backup.getAbsolutePath());
		LogDog.op("OVERWRITE-ROLLBACK-FAIL", e);
		return "，" + e;
	}

	public static void deleteBatch(String[] paths, boolean recycle, Result r) {
		deleteBatch(paths, recycle, r, false, null, false);
	}

	public static void deleteBatch(String[] paths, boolean recycle, Result r, boolean scanMedia, Progress progress) {
		deleteBatch(paths, recycle, r, scanMedia, progress, false);
	}

	public static void deleteBatch(String[] paths, boolean recycle, Result r, boolean scanMedia, Progress progress,
		boolean multiThread) {
		deleteBatch(paths, recycle, r, scanMedia, progress, multiThread, false);
	}

	public static void deleteBatch(String[] paths, boolean recycle, Result r, boolean scanMedia, Progress progress,
		boolean multiThread, boolean multiRecycle) {
		if (paths == null) {
			return;
		}
		deleteBatchLocked(paths, recycle, r, scanMedia, progress, multiThread, multiRecycle);
	}

	private static void deleteBatchLocked(String[] paths, boolean recycle, Result r, boolean scanMedia, Progress progress,
		boolean multiThread, boolean multiRecycle) {
		ArrayList<String> permPaths = new ArrayList<String>();
		ArrayList<String> recyclePaths = new ArrayList<String>();
		if (progress != null) {
			progress.onPhase(-1);
		}
		int doneCount = 0;
		for (int i = 0; i < paths.length; i++) {
			String p = paths[i];
			try {
				File f = new File(p);
				if (!pathExistsNoFollow(f)) {
					r.skipped++;
					r.errors.add(p + ": 源不存在");
					LogDog.op("DELETE", "SKIP 源不存在 " + p);
					continue;
				}
				if (PathLock.isLocked(p)) {

					r.skipped++;
					r.errors.add(p + ": 正在被其他操作占用，已跳过");
					LogDog.op("DELETE", "SKIP 被占用 " + p);
					continue;
				}
				if (RecycleBin.isForbiddenRoot(p)) {
					r.addError(p + ": 受保护路径");
					LogDog.op("DELETE", "REFUSE 受保护路径 " + p);
					continue;
				}
				if (recycle && RecycleBin.isRecyclePath(p)) {

					LogDog.op("DELETE", "回收站内项目强制永久删除 " + p);
				} else if (recycle) {
					String root = RecycleBin.volumeRootFor(p);
					if (root != null) {
						recyclePaths.add(p);
						continue;
					}
					LogDog.op("DELETE", "不在可回收存储卷，永久删除 " + p);
				}
				permPaths.add(p);
			} catch (Exception e) {
				LogDog.e("FileOps.deleteBatch", e);
				r.addError(p + ": " + e.toString());
			}
		}
		if (!recyclePaths.isEmpty()) {
			String[] recArr = recyclePaths.toArray(new String[recyclePaths.size()]);
			String[] recMsgs = new String[recArr.length];
			boolean[] recOks = RecycleBin.moveBatchToRecycle(recArr, multiRecycle, scanMedia, progress, doneCount, recMsgs);
			for (int i = 0; i < recArr.length; i++) {
				String p = recArr[i];
				String m = recMsgs[i] == null ? "" : recMsgs[i];
				if (recOks[i]) {
					r.ok++;
					doneCount++;
					LogDog.op("DELETE->RECYCLE", p + " -> " + m);
				} else {
					r.addError(p + ": " + m);
					LogDog.op("DELETE->RECYCLE-FAIL", p + ": " + m);
				}
			}
		}
		if (permPaths.isEmpty()) {
			return;
		}
		String[] arr = permPaths.toArray(new String[permPaths.size()]);
		boolean[] oks = deletePermanentBatch(arr, multiThread, scanMedia, progress, doneCount);
		for (int i = 0; i < arr.length; i++) {
			String p = arr[i];
			if (oks[i]) {
				r.ok++;
				LogDog.op("DELETE-PERM", p);
			} else {
				r.addError(p + ": 删除失败");
				LogDog.op("DELETE-PERM-FAIL", p);
			}
		}
	}

	public static boolean[] deletePermanentBatch(String[] roots, boolean multiThread, boolean scanMedia, Progress progress) {
		return deletePermanentBatch(roots, multiThread, scanMedia, progress, 0);
	}

	public static boolean[] deletePermanentBatch(String[] roots, boolean multiThread, boolean scanMedia,
		Progress progress, int startDone) {
		int total = roots == null ? 0 : roots.length;
		boolean[] finalResult = new boolean[total];
		if (total == 0) {
			return finalResult;
		}

		ArrayList<Integer> activeIdx = new ArrayList<Integer>();
		ArrayList<String> activePaths = new ArrayList<String>();
		for (int i = 0; i < total; i++) {
			String p = roots[i];
			if (p != null && PathLock.tryLock(p)) {
				activeIdx.add(Integer.valueOf(i));
				activePaths.add(p);
			} else {
				LogDog.op("DELETE-LOCK-BUSY", String.valueOf(p));
			}
		}
		try {
			if (activePaths.isEmpty()) {
				return finalResult;
			}
			String[] active = activePaths.toArray(new String[activePaths.size()]);
			boolean[] sub = deletePermanentBatchCore(active, multiThread, scanMedia, progress, startDone);
			for (int k = 0; k < sub.length; k++) {
				finalResult[activeIdx.get(k).intValue()] = sub[k];
			}
			return finalResult;
		} finally {
			for (int k = 0; k < activePaths.size(); k++) {
				PathLock.unlock(activePaths.get(k));
			}
		}
	}

	private static boolean[] deletePermanentBatchCore(String[] roots, boolean multiThread, boolean scanMedia,
		Progress progress, int startDone) {
		int n = roots == null ? 0 : roots.length;
		boolean[] result = new boolean[n];
		if (n == 0) {
			return result;
		}
		long start = System.currentTimeMillis();
		ArrayList<String> removed = scanMedia ? new ArrayList<String>() : null;
		int cores = Runtime.getRuntime().availableProcessors();
		int autoThreads = Math.max(1, cores - 1);
		boolean hasDir = false;
		for (int i = 0; i < n; i++) {
			File f = new File(roots[i]);
			if (pathExistsNoFollow(f) && f.isDirectory() && !isSymlink(f)) {
				hasDir = true;
				break;
			}
		}
		boolean useParallel = multiThread && autoThreads > 1 && (n > 1 || hasDir);
		int threads = useParallel ? autoThreads : 1;
		int okCount = 0;
		if (threads > 1) {
			ParallelDelete pd = new ParallelDelete(threads, removed, progress, startDone);
			result = pd.run(roots);
			for (int i = 0; i < n; i++) {
				if (result[i]) {
					okCount++;
				}
			}
			if (removed != null && !removed.isEmpty()) {
				ArrayList<String> snap;
				synchronized (removed) {
					snap = new ArrayList<String>(removed);
				}
				MediaScan.onDeleted(snap);
			}
		} else {
			long[] done = new long[]{startDone};
			for (int i = 0; i < n; i++) {
				if (BusyTracker.isStopRequested() || Thread.currentThread().isInterrupted()) {
					LogDog.op("DELETE-STOP", "用户停止，跳过剩余 " + (n - i) + " 项");
					break;
				}
				try {
					File f = new File(roots[i]);
					result[i] = deleteRecursiveInternal(f, removed, progress, done);
					if (result[i] && pathExistsNoFollow(f)) {
						result[i] = false;
					}
					if (result[i]) {
						okCount++;
					}
				} catch (Exception e) {
					LogDog.e("FileOps.deletePermanentBatch", e);
					result[i] = false;
				}
			}
			if (removed != null && !removed.isEmpty()) {
				MediaScan.onDeleted(removed);
			}
		}
		LogDog.op("DELETE-BATCH", "mode=" + (threads > 1 ? "parallel" : "serial") + " threads=" + threads
			+ " multiDelete=" + multiThread + " cores=" + cores + " roots=" + n + " ok=" + okCount
			+ " failed=" + (n - okCount) + " cost=" + (System.currentTimeMillis() - start) + "ms");
		return result;
	}

	public static void paste(String[] srcs, String destDirPath, boolean cut, int strategy, Result r) {
		paste(srcs, destDirPath, cut, strategy, r, true, false, null);
	}

	public static void paste(String[] srcs, String destDirPath, boolean cut, int strategy, Result r,
		boolean scanMedia, boolean multiThread, Progress progress) {
		if (srcs == null) {
			return;
		}
		long start = System.currentTimeMillis();
		ArrayList<String> lockedPaths = new ArrayList<String>();
		try {
			File destDir = new File(destDirPath);
			if (!pathExistsNoFollow(destDir) || !destDir.isDirectory()) {
				r.addError(destDirPath + ": 目标目录不存在");
				LogDog.op("PASTE-FAIL", "目标目录不存在 " + destDirPath);
				return;
			}
			ArrayList<Resolved> all = resolvePaste(srcs, destDir, cut, strategy, r);
			if (all.isEmpty()) {
				return;
			}

			ArrayList<Resolved> resolved = new ArrayList<Resolved>();
			for (int i = 0; i < all.size(); i++) {
				Resolved rs = all.get(i);
				String srcPath = rs.srcPath;
				String dstPath = rs.dst == null ? "" : rs.dst.getAbsolutePath();
				if (!PathLock.tryLockPair(srcPath, dstPath)) {
					r.skipped++;
					r.errors.add(srcPath + ": 正在被其他操作占用，已跳过");
					LogDog.op("PASTE", "SKIP 被占用 " + srcPath + " / " + dstPath);
					continue;
				}
				lockedPaths.add(srcPath);
				lockedPaths.add(dstPath);
				resolved.add(rs);
			}
			if (resolved.isEmpty()) {
				return;
			}
			if (cut) {
				pasteCut(resolved, scanMedia, multiThread, progress, r);
			} else {
				pasteCopy(resolved, scanMedia, multiThread, progress, r);
			}
			LogDog.op("PASTE-BATCH", (cut ? "MOVE" : "COPY") + " strategy=" + strategy
				+ " scanMedia=" + scanMedia + " multiThread=" + multiThread
				+ " ok=" + r.ok + " failed=" + r.failed + " skipped=" + r.skipped
				+ " cost=" + (System.currentTimeMillis() - start) + "ms");
		} catch (Exception e) {
			LogDog.e("FileOps.paste", e);
			r.addError(destDirPath + ": " + e.toString());
		} finally {
			for (int i = lockedPaths.size() - 1; i >= 0; i--) {
				PathLock.unlock(lockedPaths.get(i));
			}
		}
	}

	private static ArrayList<Resolved> resolvePaste(String[] srcs, File destDir, boolean cut, int strategy, Result r)
		throws Exception {
		ArrayList<Resolved> out = new ArrayList<Resolved>();
		HashSet<String> reserved = new HashSet<String>();
		HashSet<String> sourceCanons = new HashSet<String>();
		String destCanon = destDir.getCanonicalPath();
		for (int i = 0; i < srcs.length; i++) {
			try {
				File s = new File(srcs[i]);
				if (pathExistsNoFollow(s)) {
					sourceCanons.add(s.getCanonicalPath());
				}
			} catch (Exception e) {
				LogDog.e("FileOps.paste.resolve.canon", e);
			}
		}
		for (int i = 0; i < srcs.length; i++) {
			String srcPath = srcs[i];
			try {
				File src = new File(srcPath);
				if (!pathExistsNoFollow(src)) {
					r.skipped++;
					r.errors.add(srcPath + ": 源不存在");
					LogDog.op("PASTE", "SKIP 源不存在 " + srcPath);
					continue;
				}
				String srcCanon = src.getCanonicalPath();
				String name = src.getName();
				if (src.isDirectory() && !isSymlink(src)
					&& (destCanon.equals(srcCanon) || destCanon.startsWith(srcCanon + File.separator))) {
					r.addError(srcPath + ": 不能" + (cut ? "移动" : "复制") + "到自身或子目录");
					LogDog.op("PASTE", "REFUSE 自包含 " + srcPath + " -> " + destDir.getAbsolutePath());
					continue;
				}
				File dst = new File(destDir, name);
				String dstCanon = dst.getCanonicalPath();
				if (dstCanon.equals(srcCanon) || sourceCanons.contains(dstCanon)) {
					r.skipped++;
					r.errors.add(srcPath + ": 源与目标相同，已跳过");
					LogDog.op("PASTE", "SKIP 源与目标相同 " + srcPath);
					continue;
				}
				boolean dstOccupied = pathExistsNoFollow(dst) || reserved.contains(dst.getAbsolutePath());
				Resolved rs = new Resolved();
				rs.srcPath = srcPath;
				rs.src = src;
				if (dstOccupied) {
					if (strategy == CONFLICT_SKIP) {
						r.skipped++;
						LogDog.op("PASTE", "SKIP 同名 " + dst.getAbsolutePath());
						continue;
					}
					if (strategy == CONFLICT_RENAME) {
						dst = uniqueFile(destDir, name, reserved);
					} else {
						if (reserved.contains(dst.getAbsolutePath())) {
							r.addError(srcPath + ": 目标路径与其他待复制项冲突");
							LogDog.op("PASTE-FAIL", "目标路径与其他待复制项冲突 " + dst.getAbsolutePath());
							continue;
						}
						rs.overwrite = true;
						LogDog.op("PASTE", "OVERWRITE 待替换 " + dst.getAbsolutePath());
					}
				}
				rs.dst = dst;
				reserved.add(dst.getAbsolutePath());
				out.add(rs);
			} catch (Exception e) {
				LogDog.e("FileOps.paste.resolve", e);
				r.addError(srcPath + ": " + e.toString());
			}
		}
		return out;
	}

	private static void pasteCopy(ArrayList<Resolved> resolved, boolean scanMedia, boolean multiThread,
		Progress progress, Result r) {
		ArrayList<Resolved> valid = new ArrayList<Resolved>();
		for (int i = 0; i < resolved.size(); i++) {
			Resolved rs = resolved.get(i);
			rs.stage = newTempSibling(rs.dst.getParentFile(), ".hm_tmp_");
			if (rs.stage == null) {
				r.addError(rs.srcPath + ": 无法创建暂存路径");
				continue;
			}
			valid.add(rs);
		}
		Resolved[] arr = new Resolved[valid.size()];
		valid.toArray(arr);
		streamCopy(arr, scanMedia, multiThread, progress, r);
	}

	private static void pasteCut(ArrayList<Resolved> resolved, boolean scanMedia, boolean multiThread,
		Progress progress, Result r) {
		int n = resolved.size();
		if (progress != null) {
			progress.onPhase(n);
		}

		ArrayList<String> oldPaths = new ArrayList<String>();
		ArrayList<String> newPaths = new ArrayList<String>();
		for (int i = 0; i < n; i++) {
			if (BusyTracker.isStopRequested() || Thread.currentThread().isInterrupted()) {
				r.addError(resolved.get(i).srcPath + ": 已停止");
				LogDog.op("MOVE-STOP", "用户停止，跳过剩余 " + (n - i) + " 项");
				break;
			}
			Resolved rs = resolved.get(i);
			boolean ok = moveResolved(rs, scanMedia, multiThread, progress, r);
			if (ok && pathExistsNoFollow(rs.dst)) {
				r.ok++;
				r.addTarget(rs.dst.getAbsolutePath());
				oldPaths.add(rs.srcPath);
				newPaths.add(rs.dst.getAbsolutePath());
				LogDog.op("MOVE", rs.srcPath + " -> " + rs.dst.getAbsolutePath());
			} else {
				LogDog.op("MOVE-FAIL", rs.srcPath + " -> " + rs.dst.getAbsolutePath());
			}
			if (progress != null) {
				progress.onProgress(i + 1, n, rs.srcPath);
			}
		}
		if (scanMedia && !oldPaths.isEmpty()) {
			MediaScan.onMovedBatch(oldPaths, newPaths);
		}
	}

	private static boolean moveResolved(Resolved rs, boolean scanMedia, boolean multiThread, Progress progress, Result r) {
		File src = rs.src;
		File dst = rs.dst;
		TargetGuard guard = null;
		try {
			if (!pathExistsNoFollow(src)) {
				r.addError(rs.srcPath + ": 源不存在");
				return false;
			}
			File parent = dst.getParentFile();
			if (parent == null || (!parent.exists() && !parent.mkdirs())) {
				r.addError(rs.srcPath + ": 无法创建目标目录");
				return false;
			}
			if (rs.overwrite) {
				guard = backupTarget(dst);
				if (guard.err != null) {
					r.addError(rs.srcPath + ": 移动失败，" + guard.err);
					return false;
				}
			} else if (pathExistsNoFollow(dst)) {
				r.addError(rs.srcPath + ": 目标已存在，未覆盖");
				return false;
			}
			if (pathExistsNoFollow(dst)) {
				r.addError(rs.srcPath + ": 移动失败，目标路径被占用" + rollbackTarget(guard));
				return false;
			}
			if (BusyTracker.isStopRequested() || Thread.currentThread().isInterrupted()) {
				r.addError(rs.srcPath + ": 已停止");
				LogDog.op("MOVE-FAIL", "已停止 " + src.getAbsolutePath());
				return false;
			}
			if (renameChecked(src, dst)) {
				cleanupBackupWarning(guard, rs.srcPath, dst, r);
				LogDog.op("MOVE", src.getAbsolutePath() + " -> " + dst.getAbsolutePath() + " (rename)");
				if (scanMedia) {
					MediaScan.onMoved(src.getAbsolutePath(), dst.getAbsolutePath());
				}
				return true;
			}
			LogDog.op("MOVE", "rename 失败，回退复制到暂存再替换: " + src.getAbsolutePath() + " -> " + dst.getAbsolutePath());
			File stage = newTempSibling(parent, ".hm_tmp_");
			if (stage == null || !copyToStagePath(src, stage, multiThread, progress)) {
				if (stage != null) {
					deleteRecursive(stage, false, null);
				}
				String rb = rollbackTarget(guard);
				r.addError(rs.srcPath + ": 移动失败，复制阶段失败" + rb);
				return false;
			}
			if (pathExistsNoFollow(dst) || !renameChecked(stage, dst)) {
				deleteRecursive(stage, false, null);
				String rb = rollbackTarget(guard);
				r.addError(rs.srcPath + ": 移动失败，无法写入目标" + rb);
				return false;
			}

			if (!forceSyncTree(dst)) {
				r.addError(rs.srcPath + ": 新文件强制写盘失败，未删除源文件");
				LogDog.op("MOVE-FAIL", "强制写盘失败，未删除源 " + src.getAbsolutePath() + " -> " + dst.getAbsolutePath());
				return false;
			}
			boolean srcGone = deleteRecursive(src, false, null) && !pathExistsNoFollow(src);
			if (!srcGone) {
				String keep = "";
				if (guard != null && guard.backup != null) {
					keep = "，旧目标备份保留在: " + guard.backup.getAbsolutePath();
				}
				LogDog.op("MOVE-FAIL", "已复制到目标但源未删净 " + src.getAbsolutePath() + keep);
				r.addError(rs.srcPath + ": 已复制到目标，但源未删净" + keep);
				return false;
			}
			cleanupBackupWarning(guard, rs.srcPath, dst, r);
			LogDog.op("MOVE", src.getAbsolutePath() + " -> " + dst.getAbsolutePath() + " (copy+delete)");
			if (scanMedia) {
				MediaScan.onMoved(src.getAbsolutePath(), dst.getAbsolutePath());
			}
			return true;
		} catch (Exception e) {
			LogDog.e("FileOps.moveResolved", e);
			String rb = rollbackTarget(guard);
			r.addError(rs.srcPath + ": 移动失败，" + TaskError.describe(e) + rb);
			return false;
		}
	}

	private static String commitStaged(Resolved rs, Result r) {
		File dst = rs.dst;
		TargetGuard guard = null;
		if (rs.overwrite) {
			guard = backupTarget(dst);
			if (guard.err != null) {
				return guard.err;
			}
		} else if (pathExistsNoFollow(dst)) {
			return "目标已存在，未覆盖";
		}
		if (pathExistsNoFollow(dst)) {
			return "目标路径被占用" + rollbackTarget(guard);
		}
		if (!renameChecked(rs.stage, dst)) {
			return "无法写入目标" + rollbackTarget(guard);
		}
		if (rs.overwrite) {

			if (!forceSyncTree(dst)) {
				LogDog.op("COPY-FAIL", rs.srcPath + " -> " + dst.getAbsolutePath() + ": 新文件强制写盘失败，未删除旧目标备份");
				return "新文件强制写盘失败，旧目标备份已保留";
			}
		}
		cleanupBackupWarning(guard, rs.srcPath, dst, r);
		return null;
	}

	private static void planCopySource(Resolved rs, int srcIndex, CopyPlan plan) {
		planCopySourceTo(rs.src, rs.dst, srcIndex, plan);
	}

	private static void planCopySourceTo(File src, File dst, int srcIndex, CopyPlan plan) {

		int taskStart = plan.tasks.size();
		boolean ok = planWalk(src, dst, srcIndex, plan);
		if (ok) {
			plan.srcTotal[srcIndex] = plan.tasks.size() - taskStart;
		} else {

			while (plan.tasks.size() > taskStart) {
				plan.tasks.remove(plan.tasks.size() - 1);
			}
			plan.srcTotal[srcIndex] = 0;
			if (plan.srcErr[srcIndex] == null) {
				plan.srcErr[srcIndex] = "准备复制失败";
			}
		}
	}

	private interface ByteSink {
		void onBytes(long delta, String srcPath);
	}

	private static boolean mkdirsLogged(File dir) {
		if (dir == null) {
			return false;
		}
		if (dir.exists()) {
			return dir.isDirectory();
		}
		ArrayList<File> missing = new ArrayList<File>();
		File cur = dir;
		while (cur != null && !cur.exists()) {
			missing.add(cur);
			cur = cur.getParentFile();
		}
		if (!dir.mkdirs() || !dir.isDirectory()) {
			LogDog.op("COPY-DIR-FAIL", dir.getAbsolutePath());
			return false;
		}
		for (int i = missing.size() - 1; i >= 0; i--) {
			LogDog.op("COPY-DIR", missing.get(i).getAbsolutePath());
		}
		return true;
	}

	private static boolean planWalk(File src, File dst, int srcIndex, CopyPlan plan) {
		try {
			if (src == null || !pathExistsNoFollow(src)) {
				return false;
			}
			if (isSymlink(src)) {
				plan.srcErr[srcIndex] = "跳过符号链接 " + src.getAbsolutePath();
				return false;
			}
			if (src.isDirectory()) {
				if (!pathExistsNoFollow(dst) && !mkdirsLogged(dst)) {
					plan.srcErr[srcIndex] = "无法创建目录 " + dst.getAbsolutePath();
					return false;
				}
				if (!dst.isDirectory()) {
					plan.srcErr[srcIndex] = "目标不是目录 " + dst.getAbsolutePath();
					return false;
				}
				File[] cs = src.listFiles();
				if (cs == null) {
					plan.srcErr[srcIndex] = "无法读取目录 " + src.getAbsolutePath();
					return false;
				}
				for (int i = 0; i < cs.length; i++) {
					if (!planWalk(cs[i], new File(dst, cs[i].getName()), srcIndex, plan)) {
						return false;
					}
				}
				DirTime dt = new DirTime();
				dt.dir = dst;
				dt.time = src.lastModified();
				plan.dirTimes.add(dt);
				return true;
			}
			File parent = dst.getParentFile();
			if (parent != null && !parent.exists() && !mkdirsLogged(parent)) {
				plan.srcErr[srcIndex] = "无法创建父目录 " + parent.getAbsolutePath();
				return false;
			}
			FileTask t = new FileTask();
			t.src = src;
			t.dst = dst;
			t.srcIndex = srcIndex;
			plan.tasks.add(t);
			return true;
		} catch (Exception e) {
			LogDog.e("FileOps.planWalk", e);
			plan.srcErr[srcIndex] = TaskError.describe(e);
			return false;
		}
	}

	private static class StreamTask {
		File src;
		File dst;
		int srcIndex;
	}

	private static void streamCopy(final Resolved[] resolved, final boolean scanMedia, boolean multiThread,
		final Progress progress, final Result r) {
		long start = System.currentTimeMillis();
		final int n = resolved == null ? 0 : resolved.length;
		if (n == 0) {
			if (progress != null) {
				progress.onCopyPhase(0, 0);
			}
			return;
		}
		final String[] srcErr = new String[n];
		final AtomicIntegerArray srcTotal = new AtomicIntegerArray(Math.max(1, n));
		final AtomicIntegerArray srcDone = new AtomicIntegerArray(Math.max(1, n));
		final AtomicLong discoveredFiles = new AtomicLong(0);
		final AtomicLong discoveredBytes = new AtomicLong(0);
		final AtomicLong doneFiles = new AtomicLong(0);
		final AtomicLong bytesDone = new AtomicLong(0);
		final AtomicBoolean failed = new AtomicBoolean(false);
		final AtomicBoolean producerDone = new AtomicBoolean(false);
		final LinkedBlockingQueue<StreamTask> queue = new LinkedBlockingQueue<StreamTask>(256);
		final ArrayList<DirTime> dirTimes = new ArrayList<DirTime>();
		final Object errLock = new Object();
		int cores = Runtime.getRuntime().availableProcessors();
		int autoThreads = Math.max(1, cores - 1);
		final int threads = (multiThread && autoThreads > 1) ? autoThreads : 1;
		if (progress != null) {
			progress.onCopyPhase(0, 0);
		}
		final ByteSink sink = new ByteSink() {
			@Override
			public void onBytes(long delta, String srcPath) {
				long b = bytesDone.addAndGet(delta);
				if (progress != null) {
					progress.onCopyProgress(doneFiles.get(), discoveredFiles.get(), b, discoveredBytes.get(), srcPath);
				}
			}
		};
		Runnable worker = new Runnable() {
			@Override
			public void run() {
				BusyTracker.registerThread(Thread.currentThread());
				try {
					while (true) {
						if (failed.get() || BusyTracker.isStopRequested()) {
							break;
						}
						StreamTask t = null;
						try {
							t = queue.poll(50, TimeUnit.MILLISECONDS);
						} catch (InterruptedException ie) {
							Thread.currentThread().interrupt();
							break;
						}
						if (t == null) {
							if (producerDone.get() && queue.isEmpty()) {
								break;
							}
							continue;
						}
						String err = copyFileData(t.src, t.dst, sink);
						if (err == null) {
							srcDone.incrementAndGet(t.srcIndex);
							long d = doneFiles.incrementAndGet();
							if (progress != null) {
								progress.onCopyProgress(d, discoveredFiles.get(), bytesDone.get(), discoveredBytes.get(), t.src.getAbsolutePath());
							}
						} else {
							synchronized (errLock) {
								if (srcErr[t.srcIndex] == null) {
									srcErr[t.srcIndex] = t.src.getAbsolutePath() + ": " + err;
								}
							}
							LogDog.op("COPY-FAIL", t.src.getAbsolutePath() + " -> " + t.dst.getAbsolutePath() + ": " + err);
							failed.set(true);
							break;
						}
					}
				} finally {
					BusyTracker.unregisterThread(Thread.currentThread());
				}
			}
		};
		Thread[] ws = new Thread[threads];
		for (int i = 0; i < threads; i++) {
			ws[i] = new Thread(worker, "copy-worker-" + (i + 1));
			ws[i].start();
		}
		try {
			for (int i = 0; i < n; i++) {
				if (failed.get() || Thread.currentThread().isInterrupted() || BusyTracker.isStopRequested()) {
					break;
				}
				final Resolved rs = resolved[i];
				if (rs == null || rs.src == null || !pathExistsNoFollow(rs.src)) {
					synchronized (errLock) {
						if (srcErr[i] == null) {
							srcErr[i] = "源不存在 " + (rs == null ? "null" : rs.srcPath);
						}
					}
					continue;
				}
				if (isSymlink(rs.src)) {
					synchronized (errLock) {
						srcErr[i] = "跳过符号链接 " + rs.src.getAbsolutePath();
					}
					continue;
				}
				File targetRoot = rs.stage != null ? rs.stage : rs.dst;
				if (targetRoot == null) {
					synchronized (errLock) {
						srcErr[i] = "目标路径为空";
					}
					continue;
				}
				walkStream(rs.src, targetRoot, i, queue, dirTimes, srcTotal, discoveredFiles, discoveredBytes,
					failed, srcErr, errLock, progress, doneFiles, bytesDone);
			}
		} finally {
			producerDone.set(true);
		}
		for (int i = 0; i < threads; i++) {
			while (true) {
				try {
					ws[i].join();
					break;
				} catch (InterruptedException e) {
					failed.set(true);
					LogDog.e("FileOps.streamCopy.join", e);
					for (int j = 0; j < threads; j++) {
						if (ws[j] != null) {
							ws[j].interrupt();
						}
					}
				}
			}
		}
		for (int i = dirTimes.size() - 1; i >= 0; i--) {
			DirTime dt = dirTimes.get(i);
			try {
				dt.dir.setLastModified(dt.time);
			} catch (Exception e) {
				LogDog.e("FileOps.dirTime", e);
			}
		}
		boolean canceled = Thread.currentThread().isInterrupted() || BusyTracker.isStopRequested();
		ArrayList<String> scanRoots = new ArrayList<String>();
		for (int i = 0; i < n; i++) {
			Resolved rs = resolved[i];
			if (rs == null) {
				continue;
			}
			int copied = srcDone.get(i);
			int expected = srcTotal.get(i);
			String err;
			synchronized (errLock) {
				err = srcErr[i];
			}
			boolean copyOk = !canceled && err == null && copied >= expected;
			if (!copyOk) {
				File cleanup = rs.stage != null ? rs.stage : rs.dst;
				if (rs.stage != null && cleanup != null && pathExistsNoFollow(cleanup)) {
					deleteRecursive(cleanup, false, null);
				}
				String detail = err != null ? err : (canceled ? "已取消" : "未完成 " + copied + "/" + expected);
				r.addError(rs.srcPath + ": 复制失败");
				LogDog.op("COPY-FAIL", rs.srcPath + " -> " + (rs.stage != null ? rs.stage.getAbsolutePath() : rs.dst.getAbsolutePath()) + ": " + detail);
			} else if (rs.stage != null) {
				String commitErr = commitStaged(rs, r);
				if (commitErr != null) {
					if (pathExistsNoFollow(rs.stage)) {
						deleteRecursive(rs.stage, false, null);
					}
					r.addError(rs.srcPath + ": " + commitErr);
					LogDog.op("COPY-FAIL", rs.srcPath + " -> " + rs.dst.getAbsolutePath() + ": " + commitErr);
				} else {
					r.ok++;
					r.addTarget(rs.dst.getAbsolutePath());
					if (scanMedia) {
						scanRoots.add(rs.dst.getAbsolutePath());
					}
					LogDog.op("COPY", rs.srcPath + " -> " + rs.dst.getAbsolutePath() + (expected == 0 ? " (空目录)" : ""));
				}
			} else {
				r.ok++;
				LogDog.op("COPY", rs.srcPath + " -> " + rs.dst.getAbsolutePath() + (expected == 0 ? " (空目录)" : ""));
			}
		}
		if (scanMedia && !scanRoots.isEmpty()) {
			MediaScan.onCreated(scanRoots);
		}
		if (progress != null) {
			progress.onCopyProgress(doneFiles.get(), discoveredFiles.get(), bytesDone.get(), discoveredBytes.get(), "");
		}
		LogDog.op("COPY-BATCH", "mode=" + (threads > 1 ? "parallel" : "serial") + " threads=" + threads
			+ " multiThread=" + multiThread + " cores=" + cores + " discovered=" + discoveredFiles.get()
			+ " done=" + doneFiles.get() + " bytes=" + bytesDone.get() + "/" + discoveredBytes.get()
			+ " scanMedia=" + scanMedia + " cost=" + (System.currentTimeMillis() - start) + "ms");
	}

	private static void walkStream(File src, File dst, int srcIndex, LinkedBlockingQueue<StreamTask> queue,
	                               ArrayList<DirTime> dirTimes, AtomicIntegerArray srcTotal,
	                               AtomicLong discoveredFiles, AtomicLong discoveredBytes, AtomicBoolean failed,
	                               String[] srcErr, Object errLock, Progress progress, AtomicLong doneFiles,
	                               AtomicLong bytesDone) {
		try {
			if (failed.get()) {
				return;
			}
			if (src.isDirectory()) {
				if (!pathExistsNoFollow(dst) && !mkdirsLogged(dst)) {
					synchronized (errLock) {
						if (srcErr[srcIndex] == null) {
							srcErr[srcIndex] = "无法创建目录 " + dst.getAbsolutePath();
						}
					}
					return;
				}
				if (!dst.isDirectory()) {
					synchronized (errLock) {
						if (srcErr[srcIndex] == null) {
							srcErr[srcIndex] = "目标不是目录 " + dst.getAbsolutePath();
						}
					}
					return;
				}
				File[] cs = src.listFiles();
				if (cs == null) {
					synchronized (errLock) {
						if (srcErr[srcIndex] == null) {
							srcErr[srcIndex] = "无法读取目录 " + src.getAbsolutePath();
						}
					}
					return;
				}
				for (int i = 0; i < cs.length; i++) {
					if (failed.get()) {
						return;
					}
					walkStream(cs[i], new File(dst, cs[i].getName()), srcIndex, queue, dirTimes, srcTotal,
						discoveredFiles, discoveredBytes, failed, srcErr, errLock, progress, doneFiles, bytesDone);
					if (srcErr[srcIndex] != null) {
						return;
					}
				}
				DirTime dt = new DirTime();
				dt.dir = dst;
				dt.time = src.lastModified();
				dirTimes.add(dt);
				return;
			}
			File parent = dst.getParentFile();
			if (parent != null && !parent.exists() && !mkdirsLogged(parent)) {
				synchronized (errLock) {
					if (srcErr[srcIndex] == null) {
						srcErr[srcIndex] = "无法创建父目录 " + parent.getAbsolutePath();
					}
				}
				return;
			}
			long len = src.length();
			srcTotal.incrementAndGet(srcIndex);
			long totalFiles = discoveredFiles.incrementAndGet();
			long totalBytes = discoveredBytes.addAndGet(len);
			if (progress != null) {
				progress.onCopyProgress(doneFiles.get(), totalFiles, bytesDone.get(), totalBytes, src.getAbsolutePath());
			}
			StreamTask t = new StreamTask();
			t.src = src;
			t.dst = dst;
			t.srcIndex = srcIndex;
			while (!failed.get()) {
				try {
					if (queue.offer(t, 50, TimeUnit.MILLISECONDS)) {
						break;
					}
				} catch (InterruptedException ie) {
					Thread.currentThread().interrupt();
					failed.set(true);
					break;
				}
			}
		} catch (Exception e) {
			LogDog.e("FileOps.walkStream", e);
			synchronized (errLock) {
				if (srcErr[srcIndex] == null) {
					srcErr[srcIndex] = TaskError.describe(e);
				}
			}
		}
	}

	private static void runCopyPlan(final CopyPlan plan, final Result r, boolean scanMedia,
		boolean multiThread, final Progress progress, int unused) {
		long start = System.currentTimeMillis();
		final int total = plan.tasks.size();
		final int n = plan.srcs == null ? 0 : plan.srcs.length;
		int cores = Runtime.getRuntime().availableProcessors();
		int autoThreads = Math.max(1, cores - 1);
		int threads = (multiThread && total > 1) ? Math.min(autoThreads, total) : 1;
		long sumBytes = 0;
		for (int i = 0; i < total; i++) {
			FileTask ft = plan.tasks.get(i);
			sumBytes += ft.src.length();
		}
		final long totalBytes = sumBytes;
		if (progress != null) {
			progress.onCopyPhase(total, totalBytes);
		}
		final ArrayList<String> created = new ArrayList<String>();
		final AtomicInteger next = new AtomicInteger(0);
		final AtomicInteger done = new AtomicInteger(0);
		final AtomicLong bytesDone = new AtomicLong(0);
		final AtomicBoolean failed = new AtomicBoolean(false);
		final AtomicIntegerArray srcDone = new AtomicIntegerArray(Math.max(1, n));
		final Object errLock = new Object();
		final ByteSink sink = new ByteSink() {
			@Override
			public void onBytes(long delta, String srcPath) {
				long b = bytesDone.addAndGet(delta);
				if (progress != null) {
					progress.onCopyProgress(done.get(), total, b, totalBytes, srcPath);
				}
			}
		};

		Runnable worker = new Runnable() {
			@Override
			public void run() {
				while (true) {
					if (failed.get() || BusyTracker.isStopRequested() || Thread.currentThread().isInterrupted()) {
						break;
					}
					int idx = next.getAndIncrement();
					if (idx >= total) {
						break;
					}
					FileTask t = plan.tasks.get(idx);
					String err = copyFileData(t.src, t.dst, sink);
					if (err == null) {
						if (plan.resolved == null) {
							synchronized (created) {
								created.add(t.dst.getAbsolutePath());
							}
						}
						srcDone.incrementAndGet(t.srcIndex);
						int d = done.incrementAndGet();
						if (progress != null) {
							progress.onCopyProgress(d, total, bytesDone.get(), totalBytes, t.src.getAbsolutePath());
						}
					} else {
						synchronized (errLock) {
							if (plan.srcErr[t.srcIndex] == null) {
								plan.srcErr[t.srcIndex] = t.src.getAbsolutePath() + ": " + err;
							}
						}
						LogDog.op("COPY-FAIL", t.src.getAbsolutePath() + " -> " + t.dst.getAbsolutePath() + ": " + err);
						failed.set(true);
						break;
					}
				}
			}
		};

		if (threads <= 1) {
			worker.run();
		} else {
			Thread[] ws = new Thread[threads];
			for (int i = 0; i < threads; i++) {
				ws[i] = new Thread(new Runnable() {
					@Override
					public void run() {
						BusyTracker.registerThread(Thread.currentThread());
						try {
							worker.run();
						} finally {
							BusyTracker.unregisterThread(Thread.currentThread());
						}
					}
				}, "copy-worker-" + (i + 1));
				ws[i].start();
			}
			boolean interrupted = false;
			for (int i = 0; i < threads; i++) {
				while (true) {
					try {
						ws[i].join();
						break;
					} catch (InterruptedException e) {
						interrupted = true;
						failed.set(true);
						LogDog.e("FileOps.copyPlan.join", e);
						for (int j = 0; j < threads; j++) {
							if (ws[j] != null) {
								ws[j].interrupt();
							}
						}
					}
				}
			}
			if (interrupted) {
				Thread.currentThread().interrupt();
			}
		}

		for (int i = plan.dirTimes.size() - 1; i >= 0; i--) {
			DirTime dt = plan.dirTimes.get(i);
			try {
				dt.dir.setLastModified(dt.time);
			} catch (Exception e) {
				LogDog.e("FileOps.dirTime", e);
			}
		}

		boolean canceled = Thread.currentThread().isInterrupted() || BusyTracker.isStopRequested();
		for (int i = 0; i < n; i++) {
			int copied = srcDone.get(i);
			int expected = plan.srcTotal[i];
			Resolved rs = plan.resolved == null ? null : plan.resolved[i];
			boolean copyOk = !canceled && plan.srcErr[i] == null && copied >= expected;
			if (!copyOk) {
				String detail;
				if (canceled && plan.srcErr[i] == null) {
					detail = BusyTracker.isStopRequested() ? "已停止" : "已取消";
				} else if (plan.srcErr[i] != null) {
					detail = plan.srcErr[i];
				} else {
					detail = failed.get() ? "其他文件失败后中止，未完成 " + copied + "/" + expected
						: "未完成 " + copied + "/" + expected;
				}
				if (rs != null && rs.stage != null) {
					deleteRecursive(rs.stage, false, null);
				}
				String logDst = rs != null ? rs.dst.getAbsolutePath() : plan.dsts[i];
				r.addError(plan.srcs[i] + ": 复制失败");
				LogDog.op("COPY-FAIL", plan.srcs[i] + " -> " + logDst + ": " + detail);
			} else if (rs == null) {
				r.ok++;
				LogDog.op("COPY", plan.srcs[i] + " -> " + plan.dsts[i] + (expected == 0 ? " (空目录)" : ""));
			} else {
				String commitErr = commitStaged(rs, r);
				if (commitErr != null) {
					if (rs.stage != null && pathExistsNoFollow(rs.stage)) {
						deleteRecursive(rs.stage, false, null);
					}
					r.addError(plan.srcs[i] + ": " + commitErr);
					LogDog.op("COPY-FAIL", plan.srcs[i] + " -> " + rs.dst.getAbsolutePath() + ": " + commitErr);
				} else {
					if (scanMedia) {
						synchronized (created) {
							created.add(rs.dst.getAbsolutePath());
						}
					}
					r.ok++;
					r.addTarget(rs.dst.getAbsolutePath());
					LogDog.op("COPY", plan.srcs[i] + " -> " + rs.dst.getAbsolutePath()
						+ (expected == 0 ? " (空目录)" : ""));
				}
			}
		}
		if (scanMedia && !created.isEmpty()) {
			MediaScan.onCreated(created);
		}
		if (progress != null) {
			progress.onCopyProgress(done.get(), total, bytesDone.get(), totalBytes, "");
		}
		LogDog.op("COPY-BATCH", "mode=" + (threads > 1 ? "parallel" : "serial") + " threads=" + threads
			+ " multiThread=" + multiThread + " cores=" + cores + " tasks=" + total + " done=" + done.get()
			+ " failed=" + failed.get() + " bytes=" + bytesDone.get() + "/" + totalBytes
			+ " scanMedia=" + scanMedia
			+ " cost=" + (System.currentTimeMillis() - start) + "ms");
	}

	private static String copyFileData(File src, File dst, ByteSink sink) {
		FileInputStream inStream = null;
		FileOutputStream outStream = null;
		String srcPath = src.getAbsolutePath();
		String dstPath = dst.getAbsolutePath();
		long copied = 0;
		try {
			inStream = new FileInputStream(src);
			outStream = new FileOutputStream(dst);
			FileChannel in = inStream.getChannel();
			FileChannel outCh = outStream.getChannel();
			long size = in.size();
			long pos = 0;
			final long chunk = 8L * 1024L * 1024L;
			boolean useBufferFallback = false;
			ByteBuffer direct = null;
			while (pos < size) {
				if (Thread.currentThread().isInterrupted() || BusyTracker.isStopRequested()) {
					throw new InterruptedException(BusyTracker.isStopRequested() ? "已停止" : "已取消");
				}
				long want = Math.min(chunk, size - pos);
				long n = 0;
				if (!useBufferFallback) {
					try {
						outCh.position(pos);
						n = in.transferTo(pos, want, outCh);
					} catch (IOException te) {
						LogDog.e("FileOps.copyFileData.transferTo", te);
						if (Thread.currentThread().isInterrupted() || BusyTracker.isStopRequested()) {
							throw new InterruptedException(BusyTracker.isStopRequested() ? "已停止" : "已取消");
						}
						useBufferFallback = true;
					}
				}
				if (n > 0) {
					pos += n;
					copied += n;
					if (sink != null) {
						sink.onBytes(n, srcPath);
					}
					continue;
				}

				if (direct == null) {
					direct = ByteBuffer.allocateDirect(64 * 1024);
				}
				direct.clear();
				in.position(pos);
				int r = in.read(direct);
				if (r <= 0) {
					break;
				}
				direct.flip();
				outCh.position(pos);
				while (direct.hasRemaining()) {
					int w = outCh.write(direct);
					if (w <= 0) {
						throw new IOException("写入未推进");
					}
				}
				pos += r;
				copied += r;
				if (sink != null) {
					sink.onBytes(r, srcPath);
				}
			}
			closeQuietly(inStream);
			closeQuietly(outStream);
			inStream = null;
			outStream = null;
			if (!dst.exists() || dst.length() != src.length()) {
				if (dst.exists() && !dst.delete()) {
					LogDog.op("COPY-FAIL", "无法清理半成品 " + dstPath);
				}
				String err = "长度校验不一致";
				LogDog.op("COPY-FILE-FAIL", srcPath + " -> " + dstPath + ": " + err);
				return err;
			}
			dst.setLastModified(src.lastModified());
			LogDog.op("COPY-FILE", srcPath + " -> " + dstPath + " bytes=" + copied + " method=FileChannel");
			return null;
		} catch (Exception e) {
			LogDog.e("FileOps.copyFileData", e);
			closeQuietly(inStream);
			closeQuietly(outStream);
			try {
				if (dst.exists() && !dst.delete()) {
					LogDog.op("COPY-FAIL", "无法清理半成品 " + dstPath);
				}
			} catch (Exception e2) {
				LogDog.e("FileOps.copyFileData.cleanup", e2);
			}
			String err = e instanceof InterruptedException ? "已取消" : TaskError.describe(e);
			LogDog.op("COPY-FILE-FAIL", srcPath + " -> " + dstPath + ": " + err);
			return err;
		}
	}

	public static boolean checkName(String name) {
		if (name == null || name.length() == 0 || name.length() > 255) {
			return false;
		}
		if (name.equals(".") || name.equals("..")) {
			return false;
		}
		if (name.indexOf('/') >= 0 || name.indexOf('\0') >= 0) {
			return false;
		}
		return true;
	}

	public static boolean create(File dir, String name, boolean isDir, StringBuilder msg) {
		return create(dir, name, isDir, msg, true);
	}

	public static boolean create(File dir, String name, boolean isDir, StringBuilder msg, boolean scanMedia) {
		String lockTarget = new File(dir, name).getAbsolutePath();
		if (!PathLock.tryLock(lockTarget)) {
			msg.append("目标正在被其他操作占用，请稍后再试");
			return false;
		}
		try {
			if (!checkName(name)) {
				msg.append("非法名称");
				LogDog.op("NEW-FAIL", "非法名称 " + name);
				return false;
			}
			if (dir == null || !dir.isDirectory()) {
				msg.append("目录不存在");
				LogDog.op("NEW-FAIL", (dir == null ? "null" : dir.getAbsolutePath()) + ": 目录不存在");
				return false;
			}
			File dst = new File(dir, name);
			if (pathExistsNoFollow(dst)) {
				msg.append("已存在同名项");
				LogDog.op("NEW-FAIL", dst.getAbsolutePath() + ": 已存在同名项");
				return false;
			}
			boolean ok;
			if (isDir) {
				ok = dst.mkdirs() && dst.isDirectory();
			} else {
				ok = dst.createNewFile() && dst.isFile();
			}
			if (ok) {
				LogDog.op(isDir ? "NEW-DIR" : "NEW-FILE", dst.getAbsolutePath());
				if (scanMedia) {
					MediaScan.onCreated(dst.getAbsolutePath());
				}
				msg.append(dst.getAbsolutePath());
				return true;
			}
			msg.append("创建失败");
			LogDog.op("NEW-FAIL", dst.getAbsolutePath() + ": 创建失败");
			return false;
		} catch (Exception e) {
			LogDog.e("FileOps.create", e);
			msg.append(e.toString());
			return false;
		} finally {
			PathLock.unlock(lockTarget);
		}
	}

	public static boolean rename(String path, String newName, StringBuilder msg) {
		return rename(path, newName, msg, true);
	}

	public static boolean rename(String path, String newName, StringBuilder msg, boolean scanMedia) {
		String newPath = new File(new File(path).getParentFile(), newName).getAbsolutePath();
		if (!PathLock.tryLockPair(path, newPath)) {
			msg.append("文件正在被其他操作占用，请稍后再试");
			return false;
		}
		try {
			File src = new File(path);
			if (!pathExistsNoFollow(src)) {
				msg.append("源不存在");
				return false;
			}
			if (RecycleBin.isForbiddenRoot(path)) {
				msg.append("受保护路径");
				return false;
			}
			if (!checkName(newName)) {
				msg.append("非法名称");
				return false;
			}
			if (newName.equals(src.getName())) {
				msg.append("名称未变化");
				return false;
			}
			File dst = new File(src.getParentFile(), newName);
			if (pathExistsNoFollow(dst)) {
				msg.append("已存在同名项");
				return false;
			}
			boolean ok = renameChecked(src, dst);
			if (!ok) {
				ok = moveFileInternal(src, dst, false, false, null);
			}
			if (ok && pathExistsNoFollow(dst)) {
				LogDog.op("RENAME", path + " -> " + dst.getAbsolutePath());
				if (scanMedia) {
					MediaScan.onMoved(path, dst.getAbsolutePath());
				}
				msg.append(dst.getAbsolutePath());
				return true;
			}
			msg.append("重命名失败");
			LogDog.op("RENAME-FAIL", path + " -> " + dst.getAbsolutePath() + ": 重命名失败");
			return false;
		} catch (Exception e) {
			LogDog.e("FileOps.rename", e);
			msg.append(e.toString());
			return false;
		} finally {
			PathLock.unlockPair(path, newPath);
		}
	}

	public static long sizeOf(File f) {
		return sizeOf(f, null);
	}

	public static long sizeOf(File f, StringBuilder err) {
		long total = sizeOfInternal(f, err);
		LogDog.op("PROP-SIZE", (f == null ? "null" : f.getAbsolutePath()) + " size=" + total
			+ (err != null && err.length() > 0 ? " partial" : ""));
		return total;
	}

	private static long sizeOfInternal(File f, StringBuilder err) {
		long total = 0;
		try {
			if (f == null || !f.exists()) {
				if (err != null) {
					err.append("文件不存在: ").append(f == null ? "null" : f.getAbsolutePath());
				}
				return 0;
			}
			if (f.isDirectory() && !isSymlink(f)) {
				File[] cs = f.listFiles();
				if (cs == null) {
					if (err != null) {
						err.append("无法读取文件夹: ").append(f.getAbsolutePath());
					}
					return total;
				}
				for (int i = 0; i < cs.length; i++) {
					total += sizeOfInternal(cs[i], err);
				}
				return total;
			}
			return f.length();
		} catch (Exception e) {
			LogDog.e("FileOps.sizeOf", e);
			if (err != null) {
				err.append(TaskError.describe(e));
			}
			return total;
		}
	}

	public static class DirStat {
		public long totalSize;
		public int files;
		public int dirs;
		public int bad;
		public String firstErr;
	}

	public static DirStat statTree(File f) {
		long start = System.currentTimeMillis();
		DirStat res = new DirStat();
		if (f == null || !f.exists()) {
			res.bad++;
			res.firstErr = "文件不存在: " + (f == null ? "null" : f.getAbsolutePath());
		} else {
			res.totalSize = statTreeInternal(f, res, true);
		}
		LogDog.op("PROP-STAT", (f == null ? "null" : f.getAbsolutePath()) + " size=" + res.totalSize
			+ " files=" + res.files + " dirs=" + res.dirs + " bad=" + res.bad
			+ " cost=" + (System.currentTimeMillis() - start) + "ms"
			+ (res.bad > 0 ? " partial" : ""));
		return res;
	}

	private static long statTreeInternal(File f, DirStat res, boolean root) {
		long total = 0;
		try {
			if (f == null || !f.exists()) {
				res.bad++;
				if (res.firstErr == null) {
					res.firstErr = "文件不存在: " + (f == null ? "null" : f.getAbsolutePath());
				}
				return 0;
			}
			if (f.isDirectory() && !isSymlink(f)) {
				if (!root) {
					res.dirs++;
				}
				File[] cs = f.listFiles();
				if (cs == null) {
					res.bad++;
					if (res.firstErr == null) {
						res.firstErr = "无法读取文件夹: " + f.getAbsolutePath();
					}
					return 0;
				}
				for (int i = 0; i < cs.length; i++) {
					total += statTreeInternal(cs[i], res, false);
				}
				return total;
			}
			res.files++;
			return f.length();
		} catch (Exception e) {
			LogDog.e("FileOps.statTree", e);
			res.bad++;
			if (res.firstErr == null) {
				res.firstErr = TaskError.describe(e);
			}
			return total;
		}
	}

	public static class MultiPropResult {
		public long totalSize;
		public int files;
		public int dirs;
		public int bad;
		public String firstErr;
	}

	public static MultiPropResult multiProp(String[] paths) {
		long start = System.currentTimeMillis();
		MultiPropResult res = new MultiPropResult();
		if (paths == null) {
			return res;
		}
		int count = paths.length;
		for (int i = 0; i < count; i++) {
			try {
				File f = new File(paths[i]);
				if (!f.exists()) {
					res.bad++;
					if (res.firstErr == null) {
						res.firstErr = "文件不存在: " + paths[i];
					}
					continue;
				}
				if (f.isDirectory() && !isSymlink(f)) {
					res.dirs++;
					StringBuilder err = new StringBuilder();
					res.totalSize += sizeOfInternal(f, err);
					if (err.length() > 0) {
						res.bad++;
						if (res.firstErr == null) {
							res.firstErr = err.toString();
						}
					}
				} else {
					res.files++;
					res.totalSize += f.length();
				}
			} catch (Exception e) {
				LogDog.e("FileOps.multiProp", e);
				res.bad++;
				if (res.firstErr == null) {
					res.firstErr = TaskError.describe(e);
				}
			}
		}
		long cost = System.currentTimeMillis() - start;
		LogDog.op("PROP-MULTI", "count=" + count + " files=" + res.files + " dirs=" + res.dirs
			+ " total=" + res.totalSize + " bad=" + res.bad + " cost=" + cost + "ms");
		return res;
	}

	public static String permOf(String path) {
		try {
			android.system.StructStat st = android.system.Os.lstat(path);
			int m = st.st_mode;
			char[] c = new char[9];
			c[0] = (m & 0400) != 0 ? 'r' : '-';
			c[1] = (m & 0200) != 0 ? 'w' : '-';
			c[2] = (m & 0100) != 0 ? 'x' : '-';
			c[3] = (m & 0040) != 0 ? 'r' : '-';
			c[4] = (m & 0020) != 0 ? 'w' : '-';
			c[5] = (m & 0010) != 0 ? 'x' : '-';
			c[6] = (m & 0004) != 0 ? 'r' : '-';
			c[7] = (m & 0002) != 0 ? 'w' : '-';
			c[8] = (m & 0001) != 0 ? 'x' : '-';
			String type = "-";
			if (android.system.OsConstants.S_ISDIR(m)) {
				type = "d";
			} else if (android.system.OsConstants.S_ISLNK(m)) {
				type = "l";
			}
			return type + new String(c);
		} catch (Exception e) {
			LogDog.e("FileOps.permOf", e);
			return "-";
		}
	}

	public static String hashOf(File f, String alg) {
		return hashOf(f, alg, null);
	}

	public static String hashOf(File f, String alg, StringBuilder err) {
		String path = f == null ? "null" : f.getAbsolutePath();
		if (f == null || !f.exists() || !f.isFile() || alg == null) {
			String reason = "文件不存在或不是普通文件";
			if (err != null) {
				err.append(reason);
			}
			LogDog.op("HASH-FAIL", path + " alg=" + alg + ": " + reason);
			return null;
		}
		LogDog.op("HASH-START", alg + " " + path);
		FileInputStream in = null;
		String result = null;
		try {
			in = new FileInputStream(f);
			byte[] buf = new byte[64 * 1024];
			if ("CRC32".equals(alg)) {
				CRC32 crc = new CRC32();
				int r;
				while ((r = in.read(buf)) > 0) {
					crc.update(buf, 0, r);
				}
				String h = Long.toHexString(crc.getValue());
				while (h.length() < 8) {
					h = "0" + h;
				}
				result = h;
			} else {
				MessageDigest md = MessageDigest.getInstance(alg);
				int r;
				while ((r = in.read(buf)) > 0) {
					md.update(buf, 0, r);
				}
				byte[] bytes = md.digest();
				Formatter fm = new Formatter();
				try {
					for (int i = 0; i < bytes.length; i++) {
						fm.format("%02x", bytes[i]);
					}
					result = fm.toString();
				} finally {
					fm.close();
				}
			}
			LogDog.op("HASH", alg + " " + path + " = " + result);
			return result;
		} catch (Exception e) {
			LogDog.e("FileOps.hashOf", e);
			LogDog.op("HASH-FAIL", path + " alg=" + alg + ": " + TaskError.describe(e));
			if (err != null) {
				err.append(TaskError.describe(e));
			}
			return null;
		} finally {
			if (in != null) {
				try {
					in.close();
				} catch (Exception e) {
					LogDog.e("FileOps.hashOf.close", e);
				}
			}
		}
	}
}
