package com.hm.filemanager.base;

import java.util.Locale;

public class FileItem {

	public static final int TYPE_DIR = 0;
	public static final int TYPE_IMAGE = 1;
	public static final int TYPE_VIDEO = 2;
	public static final int TYPE_AUDIO = 3;
	public static final int TYPE_PDF = 4;
	public static final int TYPE_DOC = 5;
	public static final int TYPE_SHEET = 6;
	public static final int TYPE_SLIDE = 7;
	public static final int TYPE_WEB = 8;
	public static final int TYPE_CODE = 9;
	public static final int TYPE_TEXT = 10;
	public static final int TYPE_ARCHIVE = 11;
	public static final int TYPE_APK = 12;
	public static final int TYPE_FONT = 13;
	public static final int TYPE_BOOK = 14;
	public static final int TYPE_OTHER = 15;

	public final String name;
	public final String path;
	public final boolean isDir;
	public final long size;
	public final long lastModified;
	public final int type;

	public int childCount;

	public FileItem(String name, String path, boolean isDir, long size, long lastModified, int type) {
		this(name, path, isDir, size, lastModified, type, -1);
	}

	public FileItem(String name, String path, boolean isDir, long size, long lastModified, int type, int childCount) {
		this.name = name;
		this.path = path;
		this.isDir = isDir;
		this.size = size;
		this.lastModified = lastModified;
		this.type = type;
		this.childCount = childCount;
	}

	private static boolean in(String ext, String[] arr) {
		for (int i = 0; i < arr.length; i++) {
			if (ext.equals(arr[i])) {
				return true;
			}
		}
		return false;
	}

	public static int typeOf(String name, boolean isDir) {
		if (isDir) {
			return TYPE_DIR;
		}
		String ext = Codes.extOf(name);
		if (ext.length() == 0) {
			return TYPE_OTHER;
		}
		if (in(ext, new String[]{"jpg", "jpeg", "png", "gif", "webp", "bmp", "heic", "heif", "avif", "tif", "tiff"})) {
			return TYPE_IMAGE;
		}
		if (in(ext, new String[]{"mp4", "mkv", "avi", "mov", "3gp", "webm", "m4v", "ts", "flv", "wmv", "rmvb", "rm", "mpg", "mpeg", "m2ts", "mts", "vob"})) {
			return TYPE_VIDEO;
		}
		if (in(ext, new String[]{"mp3", "flac", "wav", "ogg", "m4a", "aac", "ape", "opus", "wma", "mid", "midi", "amr", "aiff", "dsf", "dff", "mka"})) {
			return TYPE_AUDIO;
		}
		if (ext.equals("pdf")) {
			return TYPE_PDF;
		}
		if (in(ext, new String[]{"doc", "docx", "docm", "dot", "dotx", "wps", "odt", "rtf", "pages"})) {
			return TYPE_DOC;
		}
		if (in(ext, new String[]{"xls", "xlsx", "xlsm", "xlsb", "xlt", "xltx", "et", "ods", "numbers", "csv", "tsv"})) {
			return TYPE_SHEET;
		}
		if (in(ext, new String[]{"ppt", "pptx", "pptm", "pot", "potx", "pps", "ppsx", "dps", "odp", "key"})) {
			return TYPE_SLIDE;
		}
		if (in(ext, new String[]{"html", "htm", "xhtml", "mhtml", "mht", "css"})) {
			return TYPE_WEB;
		}
		if (in(ext, new String[]{"json", "xml", "yml", "yaml", "js", "mjs", "ts", "jsx", "tsx", "java", "kt", "kts",
			"py", "c", "h", "cpp", "cc", "cxx", "hpp", "hh", "cs", "go", "rs", "rb", "php", "swift", "m", "mm",
			"scala", "lua", "pl", "sql", "sh", "bash", "zsh", "bat", "cmd", "ps1", "smali", "ini", "conf", "cfg",
			"properties", "gradle", "toml", "vue", "svelte", "dart", "r", "vbs", "asm",
			"db", "sqlite", "sqlite3", "mdb", "accdb", "reg", "env", "makefile", "cmake"})) {
			return TYPE_CODE;
		}
		if (in(ext, new String[]{"txt", "log", "md", "markdown", "srt", "ass", "ssa", "vtt", "lrc", "nfo", "text"})) {
			return TYPE_TEXT;
		}
		if (in(ext, new String[]{"zip", "rar", "7z", "tar", "gz", "tgz", "bz2", "xz", "zst", "lz4", "cab", "jar", "iso"})) {
			return TYPE_ARCHIVE;
		}
		if (in(ext, new String[]{"apk", "apks", "xapk", "apkm"})) {
			return TYPE_APK;
		}
		if (in(ext, new String[]{"ttf", "otf", "ttc", "woff", "woff2"})) {
			return TYPE_FONT;
		}
		if (in(ext, new String[]{"epub", "mobi", "azw", "azw3", "fb2", "chm", "djvu", "cbz", "cbr"})) {
			return TYPE_BOOK;
		}
		return TYPE_OTHER;
	}

	public boolean thumbEligible(boolean imgOn, boolean vidOn) {
		if (type == TYPE_IMAGE) {
			return imgOn;
		}
		if (type == TYPE_VIDEO) {
			return vidOn;
		}
		return type == TYPE_APK || type == TYPE_AUDIO;
	}

	public String extLower() {
		return Codes.extOf(name).toLowerCase(Locale.US);
	}
}