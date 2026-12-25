package com.hm.filemanager.base;

import java.io.File;
import java.util.HashMap;
import java.util.Map;

public final class PathLock {

	private static class Holder {
		Thread owner;
		int count;
	}

	private static final HashMap<String, Holder> LOCKS = new HashMap<String, Holder>();

	private PathLock() {
	}

	public static String normalize(String path) {
		if (path == null || path.length() == 0) {
			return "";
		}
		String p = path;

		if (p.equals("/sdcard") || p.startsWith("/sdcard/")) {
			p = "/storage/emulated/0" + p.substring("/sdcard".length());
		} else if (p.equals("/mnt/sdcard") || p.startsWith("/mnt/sdcard/")) {
			p = "/storage/emulated/0" + p.substring("/mnt/sdcard".length());
		} else if (p.equals("/storage/self/primary") || p.startsWith("/storage/self/primary/")) {
			p = "/storage/emulated/0" + p.substring("/storage/self/primary".length());
		}
		if (!p.startsWith("/")) {
			try {
				p = new File(p).getAbsolutePath();
			} catch (Exception e) {
				LogDog.e("PathLock.normalize", e);
			}
		}
		while (p.length() > 1 && p.endsWith("/")) {
			p = p.substring(0, p.length() - 1);
		}
		return p;
	}

	private static boolean hasConflict(String q, Thread ignoreThread) {
		if (q.length() == 0) {
			return false;
		}

		String cur = q;
		while (cur.length() > 0) {
			Holder h = LOCKS.get(cur);
			if (h != null && h.owner != ignoreThread) {
				return true;
			}
			int idx = cur.lastIndexOf('/');
			if (idx <= 0) {
				break;
			}
			cur = cur.substring(0, idx);
		}

		try {
			if (!q.equals("/") && new File(q).isDirectory()) {
				String prefix = q + "/";
				for (Map.Entry<String, Holder> e : LOCKS.entrySet()) {
					if (e.getValue().owner != ignoreThread && e.getKey().startsWith(prefix)) {
						return true;
					}
				}
			}
		} catch (Exception e) {
			LogDog.e("PathLock.hasConflict.down", e);
		}
		return false;
	}

	public static synchronized boolean isLocked(String path) {
		String q = normalize(path);
		return hasConflict(q, null);
	}

	public static synchronized boolean tryLock(String path) {
		String q = normalize(path);
		if (q.length() == 0) {
			return false;
		}
		if (hasConflict(q, Thread.currentThread())) {
			return false;
		}
		Holder h = LOCKS.get(q);
		if (h == null) {
			h = new Holder();
			h.owner = Thread.currentThread();
			h.count = 1;
			LOCKS.put(q, h);
		} else {
			h.count++;
		}
		return true;
	}

	public static synchronized void unlock(String path) {
		String q = normalize(path);
		Holder h = LOCKS.get(q);
		if (h == null) {
			return;
		}
		if (h.owner != Thread.currentThread()) {
			return;
		}
		h.count--;
		if (h.count <= 0) {
			LOCKS.remove(q);
		}
	}

	public static synchronized boolean tryLockPair(String a, String b) {
		if (!tryLock(a)) {
			return false;
		}
		if (normalize(a).equals(normalize(b))) {
			return true;
		}
		if (!tryLock(b)) {
			unlock(a);
			return false;
		}
		return true;
	}

	public static synchronized void unlockPair(String a, String b) {
		unlock(b);
		unlock(a);
	}

	public static synchronized int size() {
		return LOCKS.size();
	}
}
