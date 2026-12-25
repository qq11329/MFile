package com.hm.filemanager.base;

public final class RarNative {

	private static final boolean AVAILABLE;

	static {
		boolean ok = false;
		try {
			System.loadLibrary("unrar");
			ok = true;
		} catch (Throwable t) {
			LogDog.e("RarNative.load", new RuntimeException(t.toString()));
		}
		AVAILABLE = ok;
	}

	private RarNative() {
	}

	public static boolean available() {
		return AVAILABLE;
	}

	public interface Callback {
		boolean onEntryStart(String name, int flags, long size, long crc);

		void onEntryData(byte[] data, int length);

		void onEntryEnd(int resultCode);
	}

	public static String[] list(String archivePath, String password) {
		if (!AVAILABLE) {
			throw new IllegalStateException("缺少 RAR 原生库，无法解析");
		}
		return nativeList(archivePath, password == null ? "" : password);
	}

	public static String[] list(String archivePath) {
		return list(archivePath, null);
	}

	public static String extract(String archivePath, String password, Callback callback) {
		if (!AVAILABLE) {
			return "缺少 RAR 原生库，无法解析";
		}
		return nativeExtract(archivePath, password == null ? "" : password, callback);
	}

	public static String extract(String archivePath, Callback callback) {
		return extract(archivePath, null, callback);
	}

	public static String test(String archivePath, String password) {
		if (!AVAILABLE) {
			return "缺少 RAR 原生库，无法解析";
		}
		return nativeTest(archivePath, password == null ? "" : password);
	}

	private static native String[] nativeList(String archivePath, String password);

	private static native String nativeTest(String archivePath, String password);

	private static native String nativeExtract(String archivePath, String password, Callback callback);
}