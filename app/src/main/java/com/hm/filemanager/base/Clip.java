package com.hm.filemanager.base;

public class Clip {

	public static final int MODE_COPY = 0;
	public static final int MODE_CUT = 1;

	private static long seq = 0;
	private static long token = 0;
	private static int mode = 0;
	private static String[] paths = null;
	private static String sourceDir = null;

	private Clip() {
	}

	public static class Snapshot {
		public final long token;
		public final int mode;
		public final String[] paths;
		public final String sourceDir;

		Snapshot(long token, int mode, String[] paths, String sourceDir) {
			this.token = token;
			this.mode = mode;
			this.paths = paths;
			this.sourceDir = sourceDir;
		}
	}

	public static synchronized void set(int m, String[] p, String srcDir) {
		if (p == null || p.length == 0) {
			return;
		}
		String[] copy = new String[p.length];
		System.arraycopy(p, 0, copy, 0, p.length);
		seq++;
		token = seq;
		mode = m;
		paths = copy;
		sourceDir = srcDir;
		StringBuilder detail = new StringBuilder();
		detail.append("token=").append(token).append(" dir=").append(srcDir).append(" paths=");
		for (int i = 0; i < copy.length; i++) {
			if (i > 0) {
				detail.append(" | ");
			}
			detail.append(copy[i]);
		}
		LogDog.op(m == MODE_CUT ? "CLIP-CUT" : "CLIP-COPY", detail.toString());
	}

	public static synchronized boolean has() {
		return paths != null && paths.length > 0;
	}

	public static synchronized int count() {
		return paths == null ? 0 : paths.length;
	}

	public static synchronized int currentMode() {
		return mode;
	}

	public static synchronized Snapshot snapshot() {
		if (paths == null || paths.length == 0) {
			return null;
		}
		String[] copy = new String[paths.length];
		System.arraycopy(paths, 0, copy, 0, paths.length);
		return new Snapshot(token, mode, copy, sourceDir);
	}

	public static synchronized void clearIf(long t) {
		if (token == t) {
			paths = null;
			token = 0;
			sourceDir = null;
		}
	}

	public static synchronized void clear() {
		paths = null;
		token = 0;
		sourceDir = null;
	}
}