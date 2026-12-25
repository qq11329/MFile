package com.hm.filemanager.base;

import org.apache.commons.compress.archivers.sevenz.SevenZArchiveEntry;
import org.apache.commons.compress.archivers.sevenz.SevenZFile;
import org.apache.commons.compress.archivers.tar.TarArchiveEntry;
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream;
import org.apache.commons.compress.archivers.zip.Zip64Mode;
import org.apache.commons.compress.archivers.zip.ZipArchiveEntry;
import org.apache.commons.compress.archivers.zip.ZipArchiveOutputStream;
import org.apache.commons.compress.archivers.zip.ZipFile;
import org.apache.commons.compress.archivers.zip.ZipSplitReadOnlySeekableByteChannel;
import org.apache.commons.compress.utils.MultiReadOnlySeekableByteChannel;
import org.apache.commons.compress.utils.SeekableInMemoryByteChannel;
import org.tukaani.xz.CorruptedInputException;
import net.lingala.zip4j.model.FileHeader;
import net.lingala.zip4j.model.ZipParameters;
import net.lingala.zip4j.model.enums.AesKeyStrength;
import net.lingala.zip4j.model.enums.CompressionLevel;
import net.lingala.zip4j.model.enums.EncryptionMethod;
import org.apache.commons.compress.compressors.bzip2.BZip2CompressorInputStream;
import org.apache.commons.compress.compressors.gzip.GzipCompressorInputStream;
import org.apache.commons.compress.compressors.xz.XZCompressorInputStream;
import org.apache.commons.compress.PasswordRequiredException;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.RandomAccessFile;
import java.nio.channels.SeekableByteChannel;
import java.nio.charset.Charset;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Enumeration;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.zip.CRC32;
import java.util.zip.Deflater;
import java.util.zip.DeflaterOutputStream;
import java.util.zip.ZipEntry;

public final class ArchiveOps {

	public static final String SEP = "!/";

	public static final int FORMAT_UNKNOWN = 0;
	public static final int FORMAT_ZIP = 1;
	public static final int FORMAT_7Z = 2;
	public static final int FORMAT_RAR = 3;
	public static final int FORMAT_TAR = 4;
	public static final int FORMAT_TAR_GZ = 5;
	public static final int FORMAT_TAR_BZ2 = 6;
	public static final int FORMAT_TAR_XZ = 7;
	public static final int FORMAT_GZ = 8;
	public static final int FORMAT_BZ2 = 9;
	public static final int FORMAT_XZ = 10;

	private static final int COPY_BUFFER = 256 * 1024;

	private static final int SMALL_FILE_LIMIT = 2 * 1024 * 1024;

	private ArchiveOps() {
	}

	public static int sniffFormat(File file) {
		if (file == null || !file.isFile()) {
			return FORMAT_UNKNOWN;
		}
		byte[] head = new byte[512];
		int n = 0;
		FileInputStream in = null;
		try {
			in = new FileInputStream(file);
			while (n < head.length) {
				int r = in.read(head, n, head.length - n);
				if (r <= 0) {
					break;
				}
				n += r;
			}
		} catch (Throwable t) {
			LogDog.e("ArchiveOps.sniffFormat", t);
			return FORMAT_UNKNOWN;
		} finally {
			if (in != null) {
				try {
					in.close();
				} catch (Exception e) {

				}
			}
		}
		if (n >= 2 && (head[0] & 0xFF) == 0x1F && (head[1] & 0xFF) == 0x8B) {
			return innerLooksLikeTar(file, FORMAT_GZ) ? FORMAT_TAR_GZ : FORMAT_GZ;
		}
		if (n >= 3 && head[0] == 'B' && head[1] == 'Z' && head[2] == 'h') {
			return innerLooksLikeTar(file, FORMAT_BZ2) ? FORMAT_TAR_BZ2 : FORMAT_BZ2;
		}
		if (n >= 6 && (head[0] & 0xFF) == 0xFD && head[1] == 0x37 && head[2] == 0x7A && head[3] == 0x58 && head[4] == 0x5A && head[5] == 0x00) {
			return innerLooksLikeTar(file, FORMAT_XZ) ? FORMAT_TAR_XZ : FORMAT_XZ;
		}
		if (n >= 4 && head[0] == 'P' && head[1] == 'K' && ((head[2] == 3 && head[3] == 4) || (head[2] == 5 && head[3] == 6) || (head[2] == 7 && head[3] == 8))) {
			return FORMAT_ZIP;
		}
		if (n >= 6 && head[0] == 0x37 && head[1] == 0x7A && (head[2] & 0xFF) == 0xBC && (head[3] & 0xFF) == 0xAF && head[4] == 0x27 && head[5] == 0x1C) {
			return FORMAT_7Z;
		}
		if (n >= 6 && head[0] == 'R' && head[1] == 'a' && head[2] == 'r' && head[3] == '!' && head[4] == 0x1A && head[5] == 0x07) {
			return FORMAT_RAR;
		}
		if (n >= 262 && head[257] == 'u' && head[258] == 's' && head[259] == 't' && head[260] == 'a' && head[261] == 'r') {
			return FORMAT_TAR;
		}
		return FORMAT_UNKNOWN;
	}

	private static boolean innerLooksLikeTar(File file, int streamFormat) {
		InputStream in = null;
		try {
			in = openSingleStream(file, streamFormat);
			byte[] buf = new byte[512];
			int n = 0;
			while (n < buf.length) {
				int r = in.read(buf, n, buf.length - n);
				if (r <= 0) {
					break;
				}
				n += r;
			}
			return n >= 262 && buf[257] == 'u' && buf[258] == 's' && buf[259] == 't' && buf[260] == 'a' && buf[261] == 'r';
		} catch (Throwable t) {
			return false;
		} finally {
			if (in != null) {
				try {
					in.close();
				} catch (Exception e) {

				}
			}
		}
	}

	public static boolean looksLikeArchive(String path) {
		if (path == null) {
			return false;
		}
		File f = new File(path);
		return f.isFile() && sniffFormat(f) != FORMAT_UNKNOWN;
	}

	public static int formatOf(String fileName) {
		if (fileName == null) {
			return FORMAT_UNKNOWN;
		}
		String lower = fileName.toLowerCase(Locale.ROOT);
		if (lower.endsWith(".tar.gz") || lower.endsWith(".tgz")) {
			return FORMAT_TAR_GZ;
		}
		if (lower.endsWith(".tar.bz2") || lower.endsWith(".tbz2") || lower.endsWith(".tbz")) {
			return FORMAT_TAR_BZ2;
		}
		if (lower.endsWith(".tar.xz") || lower.endsWith(".txz")) {
			return FORMAT_TAR_XZ;
		}
		if (lower.endsWith(".zip.001") || lower.endsWith(".zip") || lower.endsWith(".jar")) {
			return FORMAT_ZIP;
		}
		if (lower.endsWith(".7z.001") || lower.endsWith(".7z")) {
			return FORMAT_7Z;
		}
		if (lower.endsWith(".rar")) {
			return FORMAT_RAR;
		}
		if (lower.endsWith(".tar")) {
			return FORMAT_TAR;
		}
		if (lower.endsWith(".gz")) {
			return FORMAT_GZ;
		}
		if (lower.endsWith(".bz2")) {
			return FORMAT_BZ2;
		}
		if (lower.endsWith(".xz")) {
			return FORMAT_XZ;
		}
		return FORMAT_UNKNOWN;
	}

	public static boolean isSupportedName(String name) {
		return formatOf(name) != FORMAT_UNKNOWN;
	}

	public static boolean isWritable(int format) {
		return format == FORMAT_ZIP;
	}

	public static String baseNameForFolder(String archiveName) {
		if (archiveName == null) {
			return "";
		}
		String lower = archiveName.toLowerCase(Locale.ROOT);
		String[] suffixes = {".tar.gz", ".tar.bz2", ".tar.xz", ".tgz", ".tbz2", ".tbz", ".txz",
			".zip.001", ".7z.001", ".zip", ".jar", ".7z", ".rar", ".tar", ".gz", ".bz2", ".xz"};
		for (int i = 0; i < suffixes.length; i++) {
			if (lower.endsWith(suffixes[i]) && archiveName.length() > suffixes[i].length()) {
				return archiveName.substring(0, archiveName.length() - suffixes[i].length());
			}
		}
		return archiveName;
	}

	public static String virtualPath(String archivePath, String inner) {
		String in = normalizeInner(inner);
		return archivePath + SEP + in;
	}

	public static boolean isVirtual(String path) {
		return path != null && path.contains(SEP);
	}

	public static String archiveOf(String virtualPath) {
		int i = virtualPath.indexOf(SEP);
		return i < 0 ? virtualPath : virtualPath.substring(0, i);
	}

	public static String innerOf(String virtualPath) {
		int i = virtualPath.indexOf(SEP);
		return i < 0 ? "" : normalizeInner(virtualPath.substring(i + SEP.length()));
	}

	public static String normalizeInner(String inner) {
		if (inner == null) {
			return "";
		}
		String s = inner.replace('\\', '/');
		while (s.startsWith("/")) {
			s = s.substring(1);
		}
		while (s.endsWith("/")) {
			s = s.substring(0, s.length() - 1);
		}
		return s;
	}

	public static String innerBaseName(String inner) {
		String s = normalizeInner(inner);
		int i = s.lastIndexOf('/');
		return i < 0 ? s : s.substring(i + 1);
	}

	public static String innerParent(String inner) {
		String s = normalizeInner(inner);
		int i = s.lastIndexOf('/');
		return i < 0 ? "" : s.substring(0, i);
	}

	public static String joinInner(String parent, String name) {
		String p = normalizeInner(parent);
		return p.length() == 0 ? name : p + "/" + name;
	}

	public static int workerCount(boolean multiThread) {
		if (!multiThread) {
			return 1;
		}
		int cores = Runtime.getRuntime().availableProcessors();
		int n = cores - 1;
		return n < 1 ? 1 : n;
	}

	private static String describe(Throwable t) {
		if (t == null) {
			return "未知错误";
		}
		String m = t.getMessage();
		if (m != null && m.trim().length() > 0) {
			return m.trim();
		}
		return t.getClass().getSimpleName();
	}

	private static void deleteQuiet(File f) {
		if (f == null) {
			return;
		}
		try {
			if (f.exists()) {
				f.delete();
			}
		} catch (Exception e) {
			LogDog.e("ArchiveOps.deleteQuiet", e);
		}
	}

	public static boolean deleteFileTree(File f) {
		if (f == null) {
			return false;
		}
		try {
			if (!f.exists() && !FileOps.pathExistsNoFollow(f)) {
				return true;
			}
			if (FileOps.isSymlink(f) || f.isFile()) {
				return f.delete();
			}
			File[] children = f.listFiles();
			boolean ok = true;
			if (children != null) {
				for (int i = 0; i < children.length; i++) {
					if (!deleteFileTree(children[i])) {
						ok = false;
					}
				}
			}
			return f.delete() && ok;
		} catch (Exception e) {
			LogDog.e("ArchiveOps.deleteFileTree", e);
			return false;
		}
	}

	public static class Entry {

		public String path;

		public String name;

		public String rawName;
		public boolean isDir;
		public long size;
		public long packedSize;
		public long mtime;
		public long crc32 = -1;
		public boolean encrypted;
		public boolean link;

		public boolean synthetic;

		public int zipOrdinal = -1;
	}

	public static class Index {
		public final String archivePath;
		public final File archiveFile;
		public final int format;
		public final long archiveSize;
		public final long archiveMtime;

		public String password;
		public final List<Entry> entries = new ArrayList<Entry>();
		public final Map<String, Entry> byPath = new HashMap<String, Entry>();

		public final Map<String, List<Entry>> children = new HashMap<String, List<Entry>>();

		public boolean hasEncrypted;

		public boolean splitZip;

		Index(String archivePath, File file, int format) {
			this.archivePath = archivePath;
			this.archiveFile = file;
			this.format = format;
			this.archiveSize = file.length();
			this.archiveMtime = file.lastModified();
			this.children.put("", new ArrayList<Entry>());
		}

		public List<Entry> childrenOf(String inner) {
			List<Entry> list = children.get(normalizeInner(inner));
			return list == null ? new ArrayList<Entry>() : list;
		}

		public Entry entryOf(String inner) {
			return byPath.get(normalizeInner(inner));
		}
	}

	public static class BadArchiveException extends IOException {
		public BadArchiveException(String msg) {
			super(msg);
		}

		public BadArchiveException(String msg, Throwable cause) {
			super(msg, cause);
		}
	}

	public static class PasswordException extends BadArchiveException {
		public final boolean wrong;

		public PasswordException(String msg, boolean wrong) {
			super(msg);
			this.wrong = wrong;
		}
	}

	private static final Map<String, String> passwordCache = new HashMap<String, String>();

	private static synchronized String cachedPassword(String archivePath) {
		return passwordCache.get(archivePath);
	}

	private static synchronized void rememberPassword(String archivePath, String password) {
		if (archivePath != null && password != null && password.length() > 0) {
			passwordCache.put(archivePath, password);
		}
	}

	public static Index openIndex(String archivePath) throws IOException {
		return openIndex(archivePath, null);
	}

	public static Index openIndex(String archivePath, String password) throws IOException {
		if (archivePath == null) {
			throw new BadArchiveException("压缩包路径为空");
		}
		File file = new File(archivePath);
		if (!file.exists() || !file.isFile()) {
			throw new BadArchiveException("压缩包不存在");
		}

		int format = formatOf(file.getName());
		if (format == FORMAT_UNKNOWN) {
			throw new BadArchiveException("不支持的压缩包格式");
		}
		String usePassword = password;
		if (usePassword == null || usePassword.length() == 0) {
			usePassword = cachedPassword(archivePath);
		}
		Index idx = new Index(archivePath, file, format);
		idx.password = (usePassword == null || usePassword.length() == 0) ? null : usePassword;
		if (format == FORMAT_ZIP) {
			idx.splitZip = isSplitZipFile(file);
		}
		try {
			readIndexByFormat(idx);
		} catch (Exception e) {

			int sniffed = (e instanceof PasswordException) ? FORMAT_UNKNOWN : sniffFormat(file);
			if (sniffed == FORMAT_UNKNOWN || sniffed == format) {
				if (e instanceof IOException) {
					throw (IOException) e;
				}
				throw new BadArchiveException("压缩包解析失败：" + describe(e), e);
			}
			LogDog.op("ARCHIVE", "扩展名与实际格式不符 扩展名格式=" + format + " 文件头格式=" + sniffed + " path=" + archivePath);
			Index retry = new Index(archivePath, file, sniffed);
			retry.password = idx.password;
			if (sniffed == FORMAT_ZIP) {
				retry.splitZip = isSplitZipFile(file);
			}
			try {
				readIndexByFormat(retry);
			} catch (Exception again) {

				if (e instanceof IOException) {
					throw (IOException) e;
				}
				throw new BadArchiveException("压缩包解析失败：" + describe(e), e);
			}
			idx = retry;
		}
		buildHierarchy(idx);
		rememberPassword(archivePath, idx.password);
		LogDog.op("ARCHIVE", "打开压缩包 format=" + idx.format + " entries=" + idx.entries.size()
			+ " encrypted=" + (idx.password != null) + " path=" + archivePath);
		return idx;
	}

	private static void readIndexByFormat(Index idx) throws IOException {
		switch (idx.format) {
			case FORMAT_ZIP:
				readZipIndex(idx);
				break;
			case FORMAT_7Z:
				read7zIndex(idx);
				break;
			case FORMAT_RAR:
				readRarIndex(idx);
				break;
			case FORMAT_TAR:
			case FORMAT_TAR_GZ:
			case FORMAT_TAR_BZ2:
			case FORMAT_TAR_XZ:
				readTarIndex(idx);
				break;
			case FORMAT_GZ:
			case FORMAT_BZ2:
			case FORMAT_XZ:
				readSingleIndex(idx);
				break;
			default:
				throw new BadArchiveException("不支持的压缩包格式");
		}
	}

	private static String addEntry(Index idx, String rawName, boolean isDir, long size, long packedSize,
	                              long mtime, long crc32, boolean encrypted, boolean link) throws BadArchiveException {
		if (rawName == null || rawName.length() == 0) {
			throw new BadArchiveException("压缩包结构异常（存在空条目名）");
		}
		if (rawName.indexOf('\0') >= 0) {
			throw new BadArchiveException("压缩包结构异常（条目名包含非法字符）");
		}
		if (rawName.indexOf('\\') >= 0) {
			throw new BadArchiveException("压缩包结构异常（条目路径包含反斜杠）");
		}
		if (rawName.startsWith("/")) {
			throw new BadArchiveException("压缩包结构异常（条目路径是绝对路径）");
		}
		if (rawName.length() >= 2 && rawName.charAt(1) == ':') {
			throw new BadArchiveException("压缩包结构异常（条目路径包含盘符）");
		}
		boolean dir = isDir || rawName.endsWith("/");
		String trimmed = rawName;
		while (trimmed.endsWith("/")) {
			trimmed = trimmed.substring(0, trimmed.length() - 1);
		}
		String[] parts = trimmed.split("/", -1);
		StringBuilder sb = new StringBuilder();
		for (int i = 0; i < parts.length; i++) {
			String seg = parts[i];
			if (seg.length() == 0) {
				throw new BadArchiveException("压缩包结构异常（条目路径包含空路径段）");
			}
			if (seg.equals("..")) {
				throw new BadArchiveException("压缩包结构异常（条目路径包含上级目录 ..）");
			}
			if (seg.equals(".")) {
				continue;
			}
			if (sb.length() > 0) {
				sb.append('/');
			}
			sb.append(seg);
		}
		String path = sb.toString();
		if (path.length() == 0) {
			return null;
		}
		if (idx.byPath.containsKey(path)) {
			throw new BadArchiveException("压缩包结构异常（存在重复条目：" + path + "）");
		}
		Entry e = new Entry();
		e.path = path;
		int slash = path.lastIndexOf('/');
		e.name = slash < 0 ? path : path.substring(slash + 1);
		e.rawName = rawName;
		e.isDir = dir;

		e.size = dir ? 0 : size;
		e.packedSize = packedSize;
		e.mtime = mtime;
		e.crc32 = crc32;
		e.encrypted = encrypted;
		e.link = link;
		idx.entries.add(e);
		idx.byPath.put(path, e);
		return path;
	}

	private static void ensureParentDir(Index idx, String parentPath, long mtime) throws BadArchiveException {
		if (parentPath.length() == 0) {
			return;
		}
		Entry exist = idx.byPath.get(parentPath);
		if (exist != null) {
			if (!exist.isDir) {
				throw new BadArchiveException("压缩包结构异常（文件与目录路径冲突：" + parentPath + "）");
			}
			return;
		}
		Entry e = new Entry();
		e.path = parentPath;
		int slash = parentPath.lastIndexOf('/');
		e.name = slash < 0 ? parentPath : parentPath.substring(slash + 1);
		e.rawName = parentPath;
		e.isDir = true;
		e.mtime = mtime;
		e.synthetic = true;
		idx.entries.add(e);
		idx.byPath.put(parentPath, e);
	}

	private static void buildHierarchy(Index idx) throws BadArchiveException {
		List<Entry> snapshot = new ArrayList<Entry>(idx.entries);
		long fallbackTime = idx.archiveMtime;

		for (int i = 0; i < snapshot.size(); i++) {
			Entry e = snapshot.get(i);
			if (e.isDir) {

			}
			String p = e.path;
			int slash = p.lastIndexOf('/');
			while (slash > 0) {
				String parent = p.substring(0, slash);
				ensureParentDir(idx, parent, fallbackTime);
				slash = parent.lastIndexOf('/');
			}
		}

		for (int i = 0; i < idx.entries.size(); i++) {
			Entry e = idx.entries.get(i);
			int slash = e.path.lastIndexOf('/');
			String parent = slash < 0 ? "" : e.path.substring(0, slash);
			List<Entry> list = idx.children.get(parent);
			if (list == null) {
				list = new ArrayList<Entry>();
				idx.children.put(parent, list);
			}
			list.add(e);
			if (e.isDir && !idx.children.containsKey(e.path)) {
				idx.children.put(e.path, new ArrayList<Entry>());
			}
		}
	}

	private static boolean isNumberedFirstPart(String lowerName, String ext) {
		return lowerName.endsWith(ext + ".001");
	}

	private static List<File> numberedParts(File first, String ext) throws IOException {
		String path = first.getAbsolutePath();
		String stem = path.substring(0, path.length() - 3);
		List<File> parts = new ArrayList<File>();
		for (int i = 1; i <= 9999; i++) {
			String num = i < 10 ? "00" + i : (i < 100 ? "0" + i : String.valueOf(i));
			File part = new File(stem + num);
			if (part.isFile()) {
				parts.add(part);
			} else {
				break;
			}
		}
		if (parts.size() < 2) {
			throw new IOException("分卷压缩包缺少后续分卷（只找到第一卷）");
		}
		return parts;
	}

	private static boolean isSplitZipFile(File file) {
		String name = file.getName();
		String lower = name.toLowerCase(Locale.ROOT);
		if (isNumberedFirstPart(lower, ".zip")) {
			return true;
		}
		if (lower.endsWith(".zip")) {
			File z01 = new File(file.getParentFile(), name.substring(0, name.length() - 4) + ".z01");
			return z01.isFile();
		}
		return false;
	}

	private static SeekableByteChannel openSplitZipChannel(File file) throws IOException {
		if (!isSplitZipFile(file)) {
			return null;
		}
		String lower = file.getName().toLowerCase(Locale.ROOT);
		if (isNumberedFirstPart(lower, ".zip")) {

			List<File> parts = numberedParts(file, ".zip");
			return MultiReadOnlySeekableByteChannel.forFiles(parts.toArray(new File[0]));
		}
		return ZipSplitReadOnlySeekableByteChannel.buildFromLastSplitSegment(file);
	}

	private static ZipFile openZipFile(File file) throws IOException {
		SeekableByteChannel splitChannel = openSplitZipChannel(file);
		if (splitChannel != null) {
			return ZipFile.builder()
				.setSeekableByteChannel(splitChannel)
				.setCharset(Charset.forName("GBK"))
				.setUseUnicodeExtraFields(true)
				.get();
		}
		return ZipFile.builder()
			.setFile(file)
			.setCharset(Charset.forName("GBK"))
			.setUseUnicodeExtraFields(true)
			.get();
	}

	private static net.lingala.zip4j.ZipFile openZip4j(String path, String password) {
		if (password == null || password.length() == 0) {
			return new net.lingala.zip4j.ZipFile(path);
		}
		return new net.lingala.zip4j.ZipFile(path, password.toCharArray());
	}

	private static class Zip4jReader {
		private final net.lingala.zip4j.ZipFile zipFile;
		private List<FileHeader> headers;

		Zip4jReader(Index idx) throws IOException {
			this.zipFile = openZip4j(idx.archivePath, idx.password);
			try {
				this.headers = zipFile.getFileHeaders();
			} catch (Exception e) {
				throw new IOException("打开加密 ZIP 失败：" + describe(e), e);
			}
		}

		InputStream open(Entry entry) throws IOException {
			if (headers == null || entry.zipOrdinal < 0 || entry.zipOrdinal >= headers.size()) {
				throw new IOException("压缩包内找不到该条目：" + entry.path);
			}
			try {
				return zipFile.getInputStream(headers.get(entry.zipOrdinal));
			} catch (Exception e) {
				String m = describe(e);
				if (m.toLowerCase(Locale.ROOT).contains("password")) {
					throw new IOException("密码错误，请重新输入", e);
				}
				throw new IOException(m, e);
			}
		}
	}

	private static void readZipIndex(Index idx) throws IOException {
		ZipFile zf = null;
		try {
			zf = openZipFile(idx.archiveFile);
			Enumeration<ZipArchiveEntry> en = zf.getEntries();
			int ordinal = 0;
			while (en.hasMoreElements()) {
				ZipArchiveEntry ze = en.nextElement();
				String name = ze.getName();
				if (ze.isUnixSymlink()) {
					throw new BadArchiveException("压缩包结构异常（包含符号链接：" + name + "）");
				}
				boolean encrypted = ze.getGeneralPurposeBit().usesEncryption();
				int method = ze.getMethod();

				if (!ze.isDirectory() && method != ZipEntry.STORED && method != ZipEntry.DEFLATED
					&& !(encrypted && method == 99)) {
					throw new BadArchiveException("压缩包使用了不支持的压缩方式（条目：" + name + "）");
				}
				long time = ze.getTime();
				if (time < 0) {
					time = idx.archiveMtime;
				}
				long crc = ze.getCrc();

				if (encrypted && crc == 0) {
					crc = -1;
				}
				String added = addEntry(idx, name, ze.isDirectory(), ze.getSize(), ze.getCompressedSize(), time, crc,
					encrypted, false);
				if (added != null) {
					idx.byPath.get(added).zipOrdinal = ordinal;
				}
				if (encrypted && !ze.isDirectory()) {
					idx.hasEncrypted = true;
				}
				ordinal++;
			}
		} catch (BadArchiveException be) {
			throw be;
		} catch (Exception e) {
			throw new BadArchiveException("无法解析 ZIP 压缩包：" + describe(e), e);
		} finally {
			if (zf != null) {
				try {
					zf.close();
				} catch (Exception e) {
					LogDog.e("ArchiveOps.readZipIndex.close", e);
				}
			}
		}

		if (idx.hasEncrypted) {
			if (idx.password == null) {
				throw new PasswordException("压缩包已加密，请输入密码", false);
			}
			Entry probe = null;
			for (int i = 0; i < idx.entries.size(); i++) {
				Entry e = idx.entries.get(i);
				if (!e.isDir && e.encrypted) {
					if (probe == null || e.size < probe.size) {
						probe = e;
					}
				}
			}
			if (probe != null) {
				Zip4jReader reader = null;
				InputStream in = null;
				try {
					reader = new Zip4jReader(idx);
					in = reader.open(probe);
					if (in.read() < 0) {

					}
				} catch (Throwable t) {
					String m = describe(t).toLowerCase(Locale.ROOT);
					if (m.contains("密码") || m.contains("password") || t instanceof net.lingala.zip4j.exception.ZipException) {
						throw new PasswordException("密码错误，请重新输入", true);
					}
					throw new BadArchiveException("无法解密 ZIP 压缩包：" + describe(t), t);
				} finally {
					if (in != null) {
						try {
							in.close();
						} catch (Exception e) {

						}
					}
				}
			}
		}
	}

	private static SevenZFile openSevenZFile(Index idx) throws IOException {
		SevenZFile.Builder b = SevenZFile.builder();
		String lower = idx.archiveFile.getName().toLowerCase(Locale.ROOT);
		if (isNumberedFirstPart(lower, ".7z")) {
			List<File> parts = numberedParts(idx.archiveFile, ".7z");
			b.setSeekableByteChannel(MultiReadOnlySeekableByteChannel.forFiles(parts.toArray(new File[0])));
		} else {
			b.setFile(idx.archiveFile);
		}
		if (idx.password != null) {
			b.setPassword(idx.password);
		}
		return b.get();
	}

	private static void read7zIndex(Index idx) throws IOException {
		SevenZFile sz = null;
		try {
			sz = openSevenZFile(idx);
			boolean hasFileData = false;
			for (SevenZArchiveEntry se : sz.getEntries()) {
				String name = se.getName();
				if (se.isAntiItem()) {
					throw new BadArchiveException("压缩包结构异常（包含反条目：" + name + "）");
				}
				long mtime = se.getHasLastModifiedDate() ? se.getLastModifiedDate().getTime() : idx.archiveMtime;
				long crc = se.getHasCrc() ? se.getCrcValue() : -1;
				addEntry(idx, name, se.isDirectory(), se.getSize(), -1, mtime, crc, false, false);
				if (!se.isDirectory() && se.getSize() > 0) {
					hasFileData = true;
				}
			}
			if (hasFileData) {

				SevenZArchiveEntry probe = null;
				for (SevenZArchiveEntry se : sz.getEntries()) {
					if (!se.isDirectory() && se.getSize() > 0) {
						if (probe == null || se.getSize() < probe.getSize()) {
							probe = se;
						}
					}
				}
				if (probe != null) {
					InputStream pin = null;
					try {
						pin = sz.getInputStream(probe);
						pin.read();
					} catch (PasswordRequiredException pe) {
						if (idx.password == null) {
							throw new PasswordException("压缩包已加密，请输入密码", false);
						}
						throw new PasswordException("密码错误，请重新输入", true);
					} catch (CorruptedInputException ce) {
						if (idx.password != null) {
							throw new PasswordException("密码错误，请重新输入", true);
						}
						throw new BadArchiveException("无法解析 7Z 压缩包：" + describe(ce), ce);
					} finally {
						if (pin != null) {
							try {
								pin.close();
							} catch (Exception e) {

							}
						}
					}
				}
			}
			idx.hasEncrypted = idx.password != null;
		} catch (BadArchiveException be) {
			throw be;
		} catch (PasswordRequiredException pe) {
			if (idx.password == null) {
				throw new PasswordException("压缩包已加密，请输入密码", false);
			}
			throw new PasswordException("密码错误，请重新输入", true);
		} catch (Exception e) {
			String msg = describe(e);
			String lowerMsg = msg.toLowerCase(Locale.ROOT);
			if (idx.password != null && (lowerMsg.contains("header") || lowerMsg.contains("broken") || lowerMsg.contains("password"))) {

				throw new PasswordException("密码错误，请重新输入", true);
			}
			if (lowerMsg.contains("password") || lowerMsg.contains("encrypted")) {
				throw new PasswordException("压缩包已加密，请输入密码", false);
			}
			throw new BadArchiveException("无法解析 7Z 压缩包：" + msg, e);
		} finally {
			if (sz != null) {
				try {
					sz.close();
				} catch (Exception e) {
					LogDog.e("ArchiveOps.read7zIndex.close", e);
				}
			}
		}
	}

	private static String rarResultText(int code) {
		if (code == 22) {
			return "解压失败：需要密码";
		}
		if (code == 24) {
			return "解压失败：密码错误";
		}
		if (code == 12) {
			return "解压失败：数据校验不对（文件可能已损坏或密码错误）";
		}
		if (code == 13) {
			return "解压失败：RAR 文件损坏";
		}
		return "解压失败（错误码 " + code + "）";
	}

	private static String rarErrorText(String token, Index idx) {
		String t = token == null ? "" : token.trim();
		if (t.equals("RAR_NEED_PASSWORD")) {
			return "压缩包已加密，需要输入密码";
		}
		if (t.equals("RAR_WRONG_PASSWORD")) {
			return "密码错误，请重新输入";
		}
		if (t.equals("RAR_BAD_ARCHIVE")) {
			return "RAR 文件已损坏或不是有效的 RAR 压缩包";
		}
		if (t.equals("RAR_EOPEN")) {
			return "无法打开 RAR 文件（可能没有读取权限或文件被占用）";
		}
		if (t.equals("RAR_SPLIT")) {
			return "分卷 RAR 压缩包不完整或缺少分卷";
		}
		if (t.startsWith("RAR_ERROR_")) {
			return "打开 RAR 失败（错误码 " + t.substring("RAR_ERROR_".length()) + "）";
		}
		return t.length() == 0 ? "无法解析 RAR 压缩包" : t;
	}

	private static void readRarIndex(Index idx) throws IOException {

		try {
			FileInputStream sigIn = new FileInputStream(idx.archiveFile);
			byte[] sig = new byte[8];
			int sn = 0;
			try {
				sn = sigIn.read(sig);
			} finally {
				sigIn.close();
			}
			if (sn >= 7 && sig[0] == 'R' && sig[1] == 'a' && sig[2] == 'r' && sig[3] == '!' && sig[4] == 0x1A && sig[5] == 0x07
				&& (sig[6] & 0xFF) >= 2 && (sig[6] & 0xFF) <= 4) {
				throw new BadArchiveException("该 RAR 使用了更新一代的格式（签名版本 " + (sig[6] & 0xFF) + "），当前内置 unrar 7.3.3 暂不支持");
			}
		} catch (BadArchiveException be) {
			throw be;
		} catch (Exception e) {
			LogDog.e("ArchiveOps.readRarIndex.sig", e);
		}
		String[] records;
		try {
			records = RarNative.list(idx.archivePath, idx.password);
		} catch (Throwable t) {
			String token = describe(t);
			if (token.contains("RAR_NEED_PASSWORD")) {
				throw new PasswordException("压缩包已加密，请输入密码", false);
			}
			if (token.contains("RAR_WRONG_PASSWORD")) {
				throw new PasswordException("密码错误，请重新输入", true);
			}
			if (token.contains("RAR_SPLIT")) {
				throw new BadArchiveException("分卷 RAR 压缩包不完整或缺少分卷", t);
			}
			throw new BadArchiveException(rarErrorText(token, idx), t);
		}
		if (records == null) {
			throw new BadArchiveException("无法解析 RAR 压缩包");
		}
		boolean hasEncrypted = false;
		for (int i = 0; i < records.length; i++) {
			String[] f = records[i].split("\u001f", -1);
			if (f.length < 6) {
				throw new BadArchiveException("无法解析 RAR 压缩包（目录记录不完整）");
			}
			String name = f[0];
			int flags;
			long size;
			long packed;
			long mtime;
			long crc;
			try {
				flags = Integer.parseInt(f[1]);
				size = Long.parseLong(f[2]);
				packed = Long.parseLong(f[3]);
				mtime = Long.parseLong(f[4]);
				crc = Long.parseLong(f[5]);
			} catch (NumberFormatException nfe) {
				throw new BadArchiveException("无法解析 RAR 压缩包（目录记录格式错误）", nfe);
			}
			if ((flags & 4) != 0) {
				throw new BadArchiveException("压缩包结构异常（包含符号链接：" + name + "）");
			}
			boolean isDir = (flags & 1) != 0;
			boolean encrypted = (flags & 2) != 0;
			if (encrypted && !isDir) {
				hasEncrypted = true;
			}
			if (isDir) {

				size = 0;
			}
			if (encrypted) {

				crc = -1;
			}
			if ((flags & 8) != 0) {

				crc = -1;
			}
			addEntry(idx, name, isDir, size, packed, mtime, crc, encrypted, false);
		}

		if (hasEncrypted && (idx.password == null || idx.password.length() == 0)) {
			throw new PasswordException("压缩包已加密，请输入密码", false);
		}
	}

	private static InputStream openTarStream(File file, int format) throws IOException {
		InputStream raw = new BufferedInputStream(new FileInputStream(file), COPY_BUFFER);
		try {
			if (format == FORMAT_TAR) {
				return raw;
			}
			if (format == FORMAT_TAR_GZ) {
				return new GzipCompressorInputStream(raw, true);
			}
			if (format == FORMAT_TAR_BZ2) {
				return new BZip2CompressorInputStream(raw, true);
			}
			if (format == FORMAT_TAR_XZ) {
				return new XZCompressorInputStream(raw, true);
			}
			throw new IOException("不支持的 TAR 压缩方式");
		} catch (IOException e) {
			try {
				raw.close();
			} catch (Exception ce) {

			}
			throw e;
		}
	}

	private static void readTarIndex(Index idx) throws IOException {
		InputStream in = null;
		try {
			in = openTarStream(idx.archiveFile, idx.format);
			TarArchiveInputStream tais = new TarArchiveInputStream(in, "UTF-8");
			TarArchiveEntry te;
			while ((te = tais.getNextEntry()) != null) {
				String name = te.getName();
				if (te.isSymbolicLink() || te.isLink()) {
					throw new BadArchiveException("压缩包结构异常（包含符号链接：" + name + "）");
				}
				if (te.isDirectory()) {
					addEntry(idx, name, true, 0, -1, te.getModTime() == null ? idx.archiveMtime : te.getModTime().getTime(),
						-1, false, false);
				} else if (te.isFile()) {
					addEntry(idx, name, false, te.getSize(), -1, te.getModTime() == null ? idx.archiveMtime : te.getModTime().getTime(),
						-1, false, false);
				} else {
					throw new BadArchiveException("压缩包结构异常（包含特殊文件：" + name + "）");
				}
			}
		} catch (BadArchiveException be) {
			throw be;
		} catch (Exception e) {
			throw new BadArchiveException("无法解析 " + idx.archiveFile.getName() + "：" + describe(e), e);
		} finally {
			if (in != null) {
				try {
					in.close();
				} catch (Exception e) {

				}
			}
		}
	}

	private static void readSingleIndex(Index idx) throws IOException {
		String base = baseNameForFolder(idx.archiveFile.getName());
		if (base == null || base.length() == 0) {
			base = idx.archiveFile.getName() + ".out";
		}

		long size = -1;
		if (idx.format == FORMAT_GZ && idx.archiveSize >= 18) {
			RandomAccessFile raf = null;
			try {
				raf = new RandomAccessFile(idx.archiveFile, "r");
				raf.seek(idx.archiveSize - 4);
				long b0 = raf.read();
				long b1 = raf.read();
				long b2 = raf.read();
				long b3 = raf.read();
				if (b0 >= 0 && b1 >= 0 && b2 >= 0 && b3 >= 0) {
					size = (b0 & 0xFFL) | ((b1 & 0xFFL) << 8) | ((b2 & 0xFFL) << 16) | ((b3 & 0xFFL) << 24);
				}
			} catch (Throwable t) {
				LogDog.e("ArchiveOps.readSingleIndex.size", t);
			} finally {
				if (raf != null) {
					try {
						raf.close();
					} catch (Exception e) {

					}
				}
			}
		}
		addEntry(idx, base, false, size, idx.archiveSize, idx.archiveMtime, -1, false, false);
	}

	public static List<FileItem> listDir(Index idx, String inner) {
		List<FileItem> out = new ArrayList<FileItem>();
		String dir = normalizeInner(inner);
		if (dir.length() > 0) {
			Entry de = idx.byPath.get(dir);
			if (de == null || !de.isDir) {
				return out;
			}
		}
		List<Entry> list = idx.children.get(dir);
		if (list == null) {
			return out;
		}
		for (int i = 0; i < list.size(); i++) {
			Entry e = list.get(i);
			String vpath = virtualPath(idx.archivePath, e.path);
			int childCount = -1;
			if (e.isDir) {
				List<Entry> ch = idx.children.get(e.path);
				childCount = ch == null ? 0 : ch.size();
			}
			long size = e.isDir ? 0 : e.size;
			out.add(new FileItem(e.name, vpath, e.isDir, size, e.mtime,
				FileItem.typeOf(e.name, e.isDir), childCount));
		}
		return out;
	}

	public static boolean isValidInnerDir(Index idx, String inner) {
		String dir = normalizeInner(inner);
		if (dir.length() == 0) {
			return true;
		}
		Entry e = idx.byPath.get(dir);
		return e != null && e.isDir;
	}

	public static boolean isSingleTopFolder(Index idx) {
		List<Entry> roots = idx.children.get("");
		return roots != null && roots.size() == 1 && roots.get(0).isDir;
	}

	public static String singleTopFolder(Index idx) {
		List<Entry> roots = idx.children.get("");
		if (roots != null && roots.size() == 1 && roots.get(0).isDir) {
			return roots.get(0).path;
		}
		return "";
	}

	public static class ExtractSel {
		public final String innerPath;
		public final File dest;

		public ExtractSel(String innerPath, File dest) {
			this.innerPath = innerPath;
			this.dest = dest;
		}
	}

	private static class FileJob {
		Entry entry;
		File dest;
	}

	private static class DirJob {
		File dir;
		long mtime;
	}

	private static class ProgressTracker {
		final FileOps.Progress p;
		volatile long totalFiles;
		volatile long totalBytes;

		final boolean unknownTotal;
		final AtomicLong filesDone = new AtomicLong(0);
		final AtomicLong bytesDone = new AtomicLong(0);

		ProgressTracker(FileOps.Progress p, long totalFiles, long totalBytes) {
			this.p = p;
			this.totalFiles = totalFiles;
			this.totalBytes = totalBytes;
			this.unknownTotal = totalFiles <= 0 && totalBytes <= 0;
			if (p != null) {
				p.onCopyPhase(totalFiles, totalBytes);
			}
		}

		void discover(long size) {
			synchronized (this) {
				totalFiles++;
				if (size > 0) {
					totalBytes += size;
				}
			}
			notifyProgress("");
		}

		void addBytes(long n, String path) {
			if (n <= 0) {
				return;
			}
			bytesDone.addAndGet(n);
			notifyProgress(path);
		}

		void finishFile(String path) {
			filesDone.incrementAndGet();
			notifyProgress(path);
		}

		private void notifyProgress(String path) {
			if (p == null) {
				return;
			}
			if (unknownTotal) {

				p.onCopyUnknown(filesDone.get(), bytesDone.get(), path);
			} else {
				p.onCopyProgress(filesDone.get(), totalFiles, bytesDone.get(), totalBytes, path);
			}
		}
	}

	public static void extract(Index idx, List<ExtractSel> selections, boolean multiThread,
	                           boolean scanMedia, FileOps.Result r, FileOps.Progress progress) {
		if (idx == null || selections == null || selections.isEmpty()) {
			return;
		}

		ArrayList<ExtractSel> allowed = new ArrayList<ExtractSel>();
		ArrayList<String> locked = new ArrayList<String>();
		for (int i = 0; i < selections.size(); i++) {
			ExtractSel sel = selections.get(i);
			String dp = sel.dest == null ? "" : sel.dest.getAbsolutePath();
			if (PathLock.tryLock(dp)) {
				locked.add(dp);
				allowed.add(sel);
			} else {
				r.addError(dp + ": 正在被其他操作占用，已跳过");
				LogDog.op("EXTRACT-LOCK-BUSY", dp);
			}
		}
		try {
			if (!allowed.isEmpty()) {
				doExtract(idx, allowed, multiThread, scanMedia, r, progress);
			}
		} catch (Throwable t) {
			LogDog.e("ArchiveOps.extract", t);
			r.addError("解压失败：" + describe(t));
		} finally {
			for (int i = locked.size() - 1; i >= 0; i--) {
				PathLock.unlock(locked.get(i));
			}
		}
	}

	private static void doExtract(Index idx, List<ExtractSel> selections, boolean multiThread,
	                              boolean scanMedia, FileOps.Result r, FileOps.Progress progress) {
		List<FileJob> files = new ArrayList<FileJob>();
		List<DirJob> dirs = new ArrayList<DirJob>();
		long totalBytes = 0;

		for (int i = 0; i < selections.size(); i++) {
			ExtractSel sel = selections.get(i);
			String inner = normalizeInner(sel.innerPath);
			if (inner.length() == 0) {

				List<Entry> roots = idx.children.get("");
				if (roots != null) {
					for (int k = 0; k < roots.size(); k++) {
						addSelectionExpand(idx, roots.get(k), sel.dest == null ? null : new File(sel.dest, roots.get(k).name),
							files, dirs);
					}
				}
				continue;
			}
			Entry e = idx.byPath.get(inner);
			if (e == null) {
				r.addError("压缩包内找不到条目：" + inner);
				continue;
			}
			addSelectionExpand(idx, e, sel.dest, files, dirs);
		}
		for (int i = 0; i < files.size(); i++) {
			FileJob job = files.get(i);
			if (job.entry.size > 0) {
				totalBytes += job.entry.size;
			}
		}
		ProgressTracker tracker = new ProgressTracker(progress, files.size(), totalBytes);

		Collections.sort(dirs, new Comparator<DirJob>() {
			@Override
			public int compare(DirJob a, DirJob b) {
				return a.dir.getAbsolutePath().length() - b.dir.getAbsolutePath().length();
			}
		});
		for (int i = 0; i < dirs.size(); i++) {
			DirJob dj = dirs.get(i);
			try {
				if (dj.dir.exists()) {
					if (!dj.dir.isDirectory()) {
						r.addError("无法创建目录（同名文件已存在）：" + dj.dir.getAbsolutePath());
					}
					continue;
				}
				if (dj.dir.mkdirs()) {
					r.ok++;
				} else if (!dj.dir.isDirectory()) {
					r.addError("无法创建目录：" + dj.dir.getAbsolutePath());
				}
			} catch (Exception ex) {
				LogDog.e("ArchiveOps.mkdir", ex);
				r.addError("无法创建目录：" + dj.dir.getAbsolutePath() + "（" + describe(ex) + "）");
			}
		}

		List<String> createdFiles = new ArrayList<String>();
		switch (idx.format) {
			case FORMAT_ZIP:
				if (multiThread && files.size() > 1) {
					extractZipParallel(idx, files, tracker, r, createdFiles);
				} else {
					extractZipSequential(idx, files, tracker, r, createdFiles);
				}
				break;
			case FORMAT_7Z:
				extract7z(idx, files, multiThread, tracker, r, createdFiles);
				break;
			case FORMAT_RAR:
				extractRar(idx, files, multiThread, tracker, r, createdFiles);
				break;
			case FORMAT_TAR:
			case FORMAT_TAR_GZ:
			case FORMAT_TAR_BZ2:
			case FORMAT_TAR_XZ:
				extractTar(idx, files, multiThread, tracker, r, createdFiles);
				break;
			case FORMAT_GZ:
			case FORMAT_BZ2:
			case FORMAT_XZ:
				extractSingle(idx, files, tracker, r, createdFiles);
				break;
			default:
				r.addError("不支持的压缩包格式");
		}

		for (int i = 0; i < dirs.size(); i++) {
			DirJob dj = dirs.get(i);
			try {
				if (dj.mtime > 0 && dj.dir.isDirectory()) {
					dj.dir.setLastModified(dj.mtime);
				}
			} catch (Exception ex) {
				LogDog.e("ArchiveOps.dirTime", ex);
			}
		}
		if (scanMedia) {
			try {
				ArrayList<String> roots = new ArrayList<String>();
				for (int i = 0; i < selections.size(); i++) {
					ExtractSel sel = selections.get(i);
					if (sel.dest == null) {
						continue;
					}
					File f = sel.dest;
					if (f.exists() && !f.isDirectory()) {
						f = f.getParentFile();
					}
					if (f != null) {
						roots.add(f.getAbsolutePath());
					}
				}
				if (!roots.isEmpty()) {
					MediaScan.onCreated(roots);
				}
			} catch (Exception ex) {
				LogDog.e("ArchiveOps.mediaScan", ex);
			}
		}
	}

	private static void addSelectionExpand(Index idx, Entry e, File dest, List<FileJob> files, List<DirJob> dirs) {
		if (dest == null) {
			return;
		}
		if (!e.isDir) {
			FileJob job = new FileJob();
			job.entry = e;
			job.dest = dest;
			files.add(job);
			return;
		}
		DirJob dj = new DirJob();
		dj.dir = dest;
		dj.mtime = e.mtime;
		dirs.add(dj);
		String prefix = e.path + "/";
		for (int i = 0; i < idx.entries.size(); i++) {
			Entry child = idx.entries.get(i);
			if (!child.path.startsWith(prefix)) {
				continue;
			}
			String rel = child.path.substring(prefix.length());
			File childDest = new File(dest, rel);
			if (child.isDir) {
				DirJob cdj = new DirJob();
				cdj.dir = childDest;
				cdj.mtime = child.mtime;
				dirs.add(cdj);
			} else {
				FileJob job = new FileJob();
				job.entry = child;
				job.dest = childDest;
				files.add(job);
			}
		}
	}

	private static String displayName(Index idx, Entry e) {
		return new File(idx.archivePath).getName() + "/" + e.path;
	}

	private static void prepareDestFile(File dest) throws IOException {
		if (dest == null) {
			throw new IOException("目标路径为空");
		}
		File parent = dest.getParentFile();
		if (parent != null && !parent.exists() && !parent.mkdirs() && !parent.isDirectory()) {
			throw new IOException("无法创建目录：" + parent.getAbsolutePath());
		}
		if (dest.exists() || FileOps.pathExistsNoFollow(dest)) {
			throw new IOException("目标已存在：" + dest.getName());
		}
	}

	private static long copyStream(InputStream in, OutputStream out, CRC32 crc, ProgressTracker tracker, String display) throws IOException {
		byte[] buf = new byte[COPY_BUFFER];
		long total = 0;
		int n;
		while ((n = in.read(buf)) > 0) {
			if (BusyTracker.isStopRequested() || Thread.currentThread().isInterrupted()) {
				throw new IOException("已停止");
			}
			out.write(buf, 0, n);
			if (crc != null) {
				crc.update(buf, 0, n);
			}
			total += n;
			tracker.addBytes(n, display);
		}
		return total;
	}

	private static void verifyCrc(Entry entry, CRC32 crc) throws IOException {
		if (entry.crc32 >= 0 && crc != null && crc.getValue() != entry.crc32) {
			throw new IOException("CRC 校验失败");
		}
	}

	private static void extractOneFromStream(Index idx, FileJob job, InputStream in, ProgressTracker tracker,
	                                         FileOps.Result r, List<String> createdFiles) {
		String display = displayName(idx, job.entry);
		OutputStream out = null;
		boolean success = false;
		try {
			prepareDestFile(job.dest);
			CRC32 crc = new CRC32();
			out = new BufferedOutputStream(new FileOutputStream(job.dest), COPY_BUFFER);
			copyStream(in, out, crc, tracker, display);
			out.close();
			out = null;
			verifyCrc(job.entry, crc);
			if (job.entry.mtime > 0) {
				job.dest.setLastModified(job.entry.mtime);
			}
			r.ok++;
			createdFiles.add(job.dest.getAbsolutePath());
			success = true;
		} catch (Throwable t) {
			LogDog.e("ArchiveOps.extractOne", t);
			r.addError(display + "：" + describe(t));
		} finally {
			if (out != null) {
				try {
					out.close();
				} catch (Exception e) {

				}
			}
			if (!success) {
				deleteQuiet(job.dest);
			}
			tracker.finishFile(display);
		}
	}

	private static void extractZipSequential(Index idx, List<FileJob> jobs, ProgressTracker tracker,
	                                         FileOps.Result r, List<String> createdFiles) {
		ZipFile zf = null;
		try {
			zf = openZipFile(idx.archiveFile);
			Zip4jReader encryptedReader = idx.hasEncrypted ? new Zip4jReader(idx) : null;
			for (int i = 0; i < jobs.size(); i++) {
				if (BusyTracker.isStopRequested() || Thread.currentThread().isInterrupted()) {
					LogDog.op("ARCHIVE-STOP", "ZIP 顺序解压已停止，剩余 " + (jobs.size() - i));
					break;
				}
				FileJob job = jobs.get(i);
				String display = displayName(idx, job.entry);
				ZipArchiveEntry ze = job.entry.encrypted ? null : zf.getEntry(job.entry.rawName);
				if (!job.entry.encrypted && ze == null) {
					r.addError(display + "：压缩包内找不到该条目");
					tracker.finishFile(display);
					continue;
				}
				InputStream in = null;
				try {
					in = job.entry.encrypted ? encryptedReader.open(job.entry) : zf.getInputStream(ze);
					extractOneFromStream(idx, job, in, tracker, r, createdFiles);
				} catch (Throwable t) {
					LogDog.e("ArchiveOps.extractZipSeq", t);
					r.addError(display + "：" + describe(t));
					tracker.finishFile(display);
				} finally {
					if (in != null) {
						try {
							in.close();
						} catch (Exception e) {

						}
					}
				}
			}
		} catch (Throwable t) {
			LogDog.e("ArchiveOps.extractZipSequential", t);
			r.addError("读取 ZIP 失败：" + describe(t));
		} finally {
			if (zf != null) {
				try {
					zf.close();
				} catch (Exception e) {

				}
			}
		}
	}

	private static void extractZipParallel(final Index idx, final List<FileJob> jobs, final ProgressTracker tracker,
	                                       final FileOps.Result r, final List<String> createdFiles) {
		final int threads = Math.min(workerCount(true), jobs.size());
		final List<ZipFile> openedZips = Collections.synchronizedList(new ArrayList<ZipFile>());
		final ThreadLocal<ZipFile> localZip = new ThreadLocal<ZipFile>() {
			@Override
			protected ZipFile initialValue() {
				try {
					ZipFile z = openZipFile(idx.archiveFile);
					openedZips.add(z);
					return z;
				} catch (IOException e) {
					throw new RuntimeException("打开 ZIP 失败：" + describe(e), e);
				}
			}
		};
		final ThreadLocal<Zip4jReader> localEncrypted = new ThreadLocal<Zip4jReader>() {
			@Override
			protected Zip4jReader initialValue() {
				try {
					return new Zip4jReader(idx);
				} catch (IOException e) {
					throw new RuntimeException("打开加密 ZIP 失败：" + describe(e), e);
				}
			}
		};
		ExecutorService pool = Executors.newFixedThreadPool(threads, new ThreadFactory() {
			private int seq = 0;

			@Override
			public Thread newThread(Runnable runnable) {
				Thread t = new Thread(new Runnable() {
					@Override
					public void run() {
						BusyTracker.registerThread(Thread.currentThread());
						try {
							runnable.run();
						} finally {
							BusyTracker.unregisterThread(Thread.currentThread());
						}
					}
				}, "archive-zip-" + (++seq));
				t.setDaemon(true);
				return t;
			}
		});
		try {
			for (int i = 0; i < jobs.size(); i++) {
				final FileJob job = jobs.get(i);
				pool.execute(new Runnable() {
					@Override
					public void run() {
						String display = displayName(idx, job.entry);
						if (BusyTracker.isStopRequested() || Thread.currentThread().isInterrupted()) {
							tracker.finishFile(display);
							return;
						}
						ZipFile zf;
						try {
							zf = localZip.get();
						} catch (Throwable t) {
							r.addError(display + "：" + describe(t));
							tracker.finishFile(display);
							return;
						}
						ZipArchiveEntry ze = job.entry.encrypted ? null : zf.getEntry(job.entry.rawName);
						if (!job.entry.encrypted && ze == null) {
							r.addError(display + "：压缩包内找不到该条目");
							tracker.finishFile(display);
							return;
						}
						InputStream in = null;
						try {
							in = job.entry.encrypted ? localEncrypted.get().open(job.entry) : zf.getInputStream(ze);
							extractOneFromStream(idx, job, in, tracker, r, createdFiles);
						} catch (Throwable t) {
							LogDog.e("ArchiveOps.extractZipParallel", t);
							r.addError(display + "：" + describe(t));
							tracker.finishFile(display);
						} finally {
							if (in != null) {
								try {
									in.close();
								} catch (Exception e) {

								}
							}
						}
					}
				});
			}
			pool.shutdown();
			while (!pool.isTerminated()) {
				try {
					if (pool.awaitTermination(1, TimeUnit.SECONDS)) {
						break;
					}
				} catch (InterruptedException ie) {
					Thread.currentThread().interrupt();
					break;
				}
			}
		} finally {
			for (int i = 0; i < openedZips.size(); i++) {
				try {
					openedZips.get(i).close();
				} catch (Exception e) {

				}
			}
			if (!pool.isShutdown()) {
				pool.shutdownNow();
			}
		}
	}

	private static class WritePool {
		final int threads;
		final ExecutorService pool;
		final AtomicInteger pending = new AtomicInteger(0);
		final List<Throwable> errors = Collections.synchronizedList(new ArrayList<Throwable>());

		WritePool(boolean multiThread) {
			threads = workerCount(multiThread);
			if (threads <= 1) {
				pool = null;
			} else {
				pool = Executors.newFixedThreadPool(threads, new ThreadFactory() {
					private int seq = 0;

					@Override
					public Thread newThread(Runnable runnable) {
						Thread t = new Thread(new Runnable() {
							@Override
							public void run() {
								BusyTracker.registerThread(Thread.currentThread());
								try {
									runnable.run();
								} finally {
									BusyTracker.unregisterThread(Thread.currentThread());
								}
							}
						}, "archive-write-" + (++seq));
						t.setDaemon(true);
						return t;
					}
				});
			}
		}

		void submit(final byte[] data, final FileJob job, final ProgressTracker tracker,
		            final FileOps.Result r, final List<String> createdFiles, final Index idx) {
			if (pool == null) {
				writeSmallFile(data, job, tracker, r, createdFiles, idx);
				return;
			}
			pending.incrementAndGet();
			pool.execute(new Runnable() {
				@Override
				public void run() {
					try {
						writeSmallFile(data, job, tracker, r, createdFiles, idx);
					} finally {
						pending.decrementAndGet();
					}
				}
			});
		}

		void submitRaw(final byte[] data, final File dest, final long mtime, final String display,
		               final ProgressTracker tracker, final FileOps.Result r) {
			if (pool == null) {
				writeRawFile(data, dest, mtime, display, tracker, r);
				return;
			}
			pending.incrementAndGet();
			pool.execute(new Runnable() {
				@Override
				public void run() {
					try {
						writeRawFile(data, dest, mtime, display, tracker, r);
					} finally {
						pending.decrementAndGet();
					}
				}
			});
		}

		void waitIdle() {
			while (pending.get() > 0) {
				try {
					Thread.sleep(10);
				} catch (InterruptedException ie) {
					Thread.currentThread().interrupt();
					return;
				}
			}
		}

		void closeAndWait() {
			if (pool == null) {
				return;
			}
			pool.shutdown();
			while (!pool.isTerminated()) {
				try {
					if (pool.awaitTermination(1, TimeUnit.SECONDS)) {
						break;
					}
				} catch (InterruptedException ie) {
					Thread.currentThread().interrupt();
					break;
				}
			}
		}
	}

	private static void writeSmallFile(byte[] data, FileJob job, ProgressTracker tracker,
	                                   FileOps.Result r, List<String> createdFiles, Index idx) {
		String display = displayName(idx, job.entry);
		if (BusyTracker.isStopRequested() || Thread.currentThread().isInterrupted()) {
			tracker.finishFile(display);
			return;
		}
		OutputStream out = null;
		boolean success = false;
		try {
			prepareDestFile(job.dest);
			out = new BufferedOutputStream(new FileOutputStream(job.dest), 64 * 1024);
			out.write(data);
			out.close();
			out = null;
			if (job.entry.mtime > 0) {
				job.dest.setLastModified(job.entry.mtime);
			}
			synchronized (r) {
				r.ok++;
			}
			synchronized (createdFiles) {
				createdFiles.add(job.dest.getAbsolutePath());
			}
			success = true;
		} catch (Throwable t) {
			LogDog.e("ArchiveOps.writeSmallFile", t);
			synchronized (r) {
				r.addError(display + "：" + describe(t));
			}
		} finally {
			if (out != null) {
				try {
					out.close();
				} catch (Exception e) {

				}
			}
			if (!success) {
				deleteQuiet(job.dest);
			}
			tracker.finishFile(display);
		}
	}

	private static void writeRawFile(byte[] data, File dest, long mtime, String display,
	                                 ProgressTracker tracker, FileOps.Result r) {
		if (BusyTracker.isStopRequested() || Thread.currentThread().isInterrupted()) {
			return;
		}
		OutputStream out = null;
		boolean success = false;
		try {
			prepareDestFile(dest);
			out = new BufferedOutputStream(new FileOutputStream(dest), 64 * 1024);
			out.write(data);
			out.close();
			out = null;
			if (mtime > 0) {
				dest.setLastModified(mtime);
			}
			synchronized (r) {
				r.ok++;
			}
			success = true;
		} catch (Throwable t) {
			LogDog.e("ArchiveOps.writeRawFile", t);
			synchronized (r) {
				r.addError(display + "：" + describe(t));
			}
		} finally {
			if (out != null) {
				try {
					out.close();
				} catch (Exception e) {

				}
			}
			if (!success) {
				deleteQuiet(dest);
			}
			tracker.finishFile(display);
		}
	}

	private static void extract7z(Index idx, List<FileJob> jobs, boolean multiThread, ProgressTracker tracker,
	                              FileOps.Result r, List<String> createdFiles) {
		Map<String, FileJob> byRaw = new HashMap<String, FileJob>();
		for (int i = 0; i < jobs.size(); i++) {
			byRaw.put(jobs.get(i).entry.rawName, jobs.get(i));
		}
		SevenZFile sz = null;
		WritePool writePool = new WritePool(multiThread);
		try {
			sz = openSevenZFile(idx);
			SevenZArchiveEntry se;
			while ((se = sz.getNextEntry()) != null) {
				if (BusyTracker.isStopRequested() || Thread.currentThread().isInterrupted()) {
					LogDog.op("ARCHIVE-STOP", "7z 解压已停止");
					break;
				}
				if (se.isDirectory()) {
					continue;
				}
				FileJob job = byRaw.get(se.getName());
				if (job == null) {
					continue;
				}
				String display = displayName(idx, job.entry);
				InputStream in = null;
				OutputStream directOut = null;
				boolean done = false;
				boolean destTouched = false;
				ByteArrayOutputStream mem = null;
				boolean useMem = job.entry.size >= 0 && job.entry.size <= SMALL_FILE_LIMIT;
				try {
					CRC32 crc = new CRC32();
					if (useMem) {
						mem = new ByteArrayOutputStream((int) Math.max(16, job.entry.size));
					} else {
						prepareDestFile(job.dest);
						destTouched = true;
						directOut = new BufferedOutputStream(new FileOutputStream(job.dest), COPY_BUFFER);
					}
					in = sz.getInputStream(se);
					byte[] buf = new byte[COPY_BUFFER];
					int n;
					while ((n = in.read(buf)) > 0) {
						if (BusyTracker.isStopRequested() || Thread.currentThread().isInterrupted()) {
							throw new IOException("已停止");
						}
						crc.update(buf, 0, n);
						if (mem != null) {
							if (mem.size() + n > SMALL_FILE_LIMIT) {

								prepareDestFile(job.dest);
								destTouched = true;
								directOut = new BufferedOutputStream(new FileOutputStream(job.dest), COPY_BUFFER);
								mem.writeTo(directOut);
								mem = null;
								directOut.write(buf, 0, n);
							} else {
								mem.write(buf, 0, n);
							}
						} else {
							directOut.write(buf, 0, n);
						}
						tracker.addBytes(n, display);
					}
					if (directOut != null) {
						directOut.close();
						directOut = null;
					}
					verifyCrc(job.entry, crc);
					if (mem != null) {
						writePool.submit(mem.toByteArray(), job, tracker, r, createdFiles, idx);
						done = true;
					} else {
						if (job.entry.mtime > 0) {
							job.dest.setLastModified(job.entry.mtime);
						}
						synchronized (r) {
							r.ok++;
						}
						synchronized (createdFiles) {
							createdFiles.add(job.dest.getAbsolutePath());
						}
						tracker.finishFile(display);
						done = true;
					}
				} catch (Throwable t) {
					LogDog.e("ArchiveOps.extract7z", t);
					synchronized (r) {
						r.addError(display + "：" + describe(t));
					}
				} finally {
					if (in != null) {
						try {
							in.close();
						} catch (Exception e) {

						}
					}
					if (directOut != null) {
						try {
							directOut.close();
						} catch (Exception e) {

						}
					}
					if (!done) {
						if (destTouched) {
							deleteQuiet(job.dest);
						}
						tracker.finishFile(display);
					}
				}
			}
		} catch (Throwable t) {
			LogDog.e("ArchiveOps.extract7z.open", t);
			synchronized (r) {
				r.addError("读取 7Z 失败：" + describe(t));
			}
		} finally {
			if (sz != null) {
				try {
					sz.close();
				} catch (Exception e) {

				}
			}
			writePool.closeAndWait();
		}
	}

	private static void extractTar(final Index idx, final List<FileJob> jobs, boolean multiThread,
	                               final ProgressTracker tracker, final FileOps.Result r, final List<String> createdFiles) {
		final Map<String, FileJob> byRaw = new HashMap<String, FileJob>();
		for (int i = 0; i < jobs.size(); i++) {
			byRaw.put(jobs.get(i).entry.rawName, jobs.get(i));
		}
		InputStream in = null;
		WritePool writePool = new WritePool(multiThread);
		try {
			in = openTarStream(idx.archiveFile, idx.format);
			TarArchiveInputStream tais = new TarArchiveInputStream(in, "UTF-8");
			TarArchiveEntry te;
			while ((te = tais.getNextEntry()) != null) {
				if (BusyTracker.isStopRequested() || Thread.currentThread().isInterrupted()) {
					LogDog.op("ARCHIVE-STOP", "tar 解压已停止");
					break;
				}
				if (te.isDirectory()) {
					continue;
				}
				FileJob job = byRaw.get(te.getName());
				if (job == null) {
					continue;
				}
				String display = displayName(idx, job.entry);
				OutputStream directOut = null;
				boolean done = false;
				boolean destTouched = false;
				try {
					if (job.entry.size >= 0 && job.entry.size <= SMALL_FILE_LIMIT) {
						ByteArrayOutputStream mem = new ByteArrayOutputStream((int) Math.max(16, job.entry.size));
						byte[] buf = new byte[COPY_BUFFER];
						int n;
						while ((n = tais.read(buf)) > 0) {
							if (BusyTracker.isStopRequested() || Thread.currentThread().isInterrupted()) {
								throw new IOException("已停止");
							}
							mem.write(buf, 0, n);
							tracker.addBytes(n, display);
							if (mem.size() > SMALL_FILE_LIMIT) {

								prepareDestFile(job.dest);
								destTouched = true;
								directOut = new BufferedOutputStream(new FileOutputStream(job.dest), COPY_BUFFER);
								mem.writeTo(directOut);
								mem = null;
								break;
							}
						}
						if (mem != null) {
							writePool.submit(mem.toByteArray(), job, tracker, r, createdFiles, idx);
							done = true;
						} else {
							byte[] buf2 = new byte[COPY_BUFFER];
							int n2;
							while ((n2 = tais.read(buf2)) > 0) {
								if (BusyTracker.isStopRequested() || Thread.currentThread().isInterrupted()) {
									throw new IOException("已停止");
								}
								directOut.write(buf2, 0, n2);
								tracker.addBytes(n2, display);
							}
							directOut.close();
							directOut = null;
							if (job.entry.mtime > 0) {
								job.dest.setLastModified(job.entry.mtime);
							}
							synchronized (r) {
								r.ok++;
							}
							synchronized (createdFiles) {
								createdFiles.add(job.dest.getAbsolutePath());
							}
							tracker.finishFile(display);
							done = true;
						}
					} else {
						prepareDestFile(job.dest);
						destTouched = true;
						directOut = new BufferedOutputStream(new FileOutputStream(job.dest), COPY_BUFFER);
						byte[] buf = new byte[COPY_BUFFER];
						int n;
						while ((n = tais.read(buf)) > 0) {
							directOut.write(buf, 0, n);
							tracker.addBytes(n, display);
						}
						directOut.close();
						directOut = null;
						if (job.entry.mtime > 0) {
							job.dest.setLastModified(job.entry.mtime);
						}
						synchronized (r) {
							r.ok++;
						}
						synchronized (createdFiles) {
							createdFiles.add(job.dest.getAbsolutePath());
						}
						tracker.finishFile(display);
						done = true;
					}
				} catch (Throwable t) {
					LogDog.e("ArchiveOps.extractTar", t);
					synchronized (r) {
						r.addError(display + "：" + describe(t));
					}
				} finally {
					if (directOut != null) {
						try {
							directOut.close();
						} catch (Exception e) {

						}
					}
					if (!done) {
						if (destTouched) {
							deleteQuiet(job.dest);
						}
						tracker.finishFile(display);
					}
				}
			}
		} catch (Throwable t) {
			LogDog.e("ArchiveOps.extractTar.open", t);
			synchronized (r) {
				r.addError("读取 TAR 失败：" + describe(t));
			}
		} finally {
			if (in != null) {
				try {
					in.close();
				} catch (Exception e) {

				}
			}
			writePool.closeAndWait();
		}
	}

	private static InputStream openSingleStream(File file, int format) throws IOException {
		InputStream raw = new BufferedInputStream(new FileInputStream(file), COPY_BUFFER);
		if (format == FORMAT_GZ) {
			return new GzipCompressorInputStream(raw, true);
		}
		if (format == FORMAT_BZ2) {
			return new BZip2CompressorInputStream(raw, true);
		}
		return new XZCompressorInputStream(raw, true);
	}

	private static void verifyGzipTrailer(File gzFile, long actualSize, long actualCrc, long headSize) throws IOException {
		RandomAccessFile raf = null;
		try {
			raf = new RandomAccessFile(gzFile, "r");
			long len = raf.length();
			if (len < 18) {
				throw new IOException("gz 文件不完整（缺少校验尾）");
			}
			raf.seek(len - 8);
			long wantCrc = readLe32(raf);
			long wantSize = readLe32(raf);
			if (headSize >= 0 && headSize < 0x100000000L && wantSize != headSize) {
				throw new IOException("gz 头部记录的大小与尾部不一致（文件可能已损坏）");
			}
			if (actualSize > 0xFFFFFFFFL) {
				return;
			}
			if (actualSize != wantSize) {
				throw new IOException("解压后大小校验不对（文件可能已损坏或被截断）");
			}
			if (actualCrc != wantCrc) {
				throw new IOException("gz CRC 校验失败（文件已损坏）");
			}
		} finally {
			if (raf != null) {
				try {
					raf.close();
				} catch (Exception e) {

				}
			}
		}
	}

	private static long readLe32(RandomAccessFile raf) throws IOException {
		long b0 = raf.read();
		long b1 = raf.read();
		long b2 = raf.read();
		long b3 = raf.read();
		if (b0 < 0 || b1 < 0 || b2 < 0 || b3 < 0) {
			throw new IOException("读取文件尾失败");
		}
		return (b0 & 0xFFL) | ((b1 & 0xFFL) << 8) | ((b2 & 0xFFL) << 16) | ((b3 & 0xFFL) << 24);
	}

	private static void extractSingle(Index idx, List<FileJob> jobs, ProgressTracker tracker,
	                                  FileOps.Result r, List<String> createdFiles) {
		if (jobs.isEmpty()) {
			return;
		}
		InputStream in = null;
		for (int i = 0; i < jobs.size(); i++) {
			FileJob job = jobs.get(i);
			String display = displayName(idx, job.entry);
			OutputStream out = null;
			boolean success = false;
			try {
				prepareDestFile(job.dest);
				in = openSingleStream(idx.archiveFile, idx.format);
				CRC32 crc = new CRC32();
				out = new BufferedOutputStream(new FileOutputStream(job.dest), COPY_BUFFER);
				long written = copyStream(in, out, crc, tracker, display);
				out.close();
				out = null;
				verifyCrc(job.entry, crc);
				if (idx.format == FORMAT_GZ) {
					verifyGzipTrailer(idx.archiveFile, written, crc.getValue(), job.entry.size);
				}
				if (job.entry.mtime > 0) {
					job.dest.setLastModified(job.entry.mtime);
				}
				r.ok++;
				createdFiles.add(job.dest.getAbsolutePath());
				success = true;
			} catch (Throwable t) {
				LogDog.e("ArchiveOps.extractSingle", t);
				r.addError(display + "：" + describe(t));
			} finally {
				if (out != null) {
					try {
						out.close();
					} catch (Exception e) {

					}
				}
				if (in != null) {
					try {
						in.close();
					} catch (Exception e) {

					}
					in = null;
				}
				if (!success) {
					deleteQuiet(job.dest);
				}
				tracker.finishFile(display);
			}
		}
	}

	private static void extractRar(final Index idx, final List<FileJob> jobs, boolean multiThread,
	                               final ProgressTracker tracker, final FileOps.Result r, final List<String> createdFiles) {
		final Map<String, FileJob> byRaw = new HashMap<String, FileJob>();
		for (int i = 0; i < jobs.size(); i++) {
			byRaw.put(jobs.get(i).entry.rawName, jobs.get(i));
		}
		final WritePool writePool = new WritePool(multiThread);

		class RarExtractCallback implements RarNative.Callback {
			FileJob current;
			ByteArrayOutputStream memory;
			OutputStream directOut;
			CRC32 crc;
			boolean failed;
			boolean errorReported;
			boolean destTouched;
			boolean submitted;

			@Override
			public boolean onEntryStart(String name, int flags, long size, long crcValue) {
				if (BusyTracker.isStopRequested() || Thread.currentThread().isInterrupted()) {

					return false;
				}
				resetCurrent();
				if ((flags & 1) != 0) {
					return false;
				}
				if ((flags & 4) != 0) {

					return false;
				}
				FileJob job = byRaw.get(name);
				if (job == null) {
					return false;
				}
				current = job;
				crc = new CRC32();
				failed = false;
				errorReported = false;
				destTouched = false;
				submitted = false;
				long expect = size >= 0 ? size : job.entry.size;
				if (expect >= 0 && expect <= SMALL_FILE_LIMIT) {
					memory = new ByteArrayOutputStream((int) Math.max(16, expect));
				} else {
					memory = null;
				}
				return true;
			}

			@Override
			public void onEntryData(byte[] data, int length) {
				if (current == null || failed) {
					return;
				}
				String display = displayName(idx, current.entry);
				try {
					if (memory != null && memory.size() + length > SMALL_FILE_LIMIT) {

						prepareDestFile(current.dest);
						destTouched = true;
						directOut = new BufferedOutputStream(new FileOutputStream(current.dest), COPY_BUFFER);
						memory.writeTo(directOut);
						memory = null;
					} else if (memory == null && directOut == null) {

						prepareDestFile(current.dest);
						destTouched = true;
						directOut = new BufferedOutputStream(new FileOutputStream(current.dest), COPY_BUFFER);
					}
					if (memory != null) {
						memory.write(data, 0, length);
					} else {
						directOut.write(data, 0, length);
					}
					if (crc != null) {
						crc.update(data, 0, length);
					}
					tracker.addBytes(length, display);
				} catch (Throwable t) {
					LogDog.e("ArchiveOps.extractRar.data", t);
					failed = true;
					if (!errorReported) {
						errorReported = true;
						synchronized (r) {
							r.addError(display + "：" + describe(t));
						}
					}
					closeDirectQuiet();
					if (destTouched && current != null) {
						deleteQuiet(current.dest);
					}
				}
			}

			@Override
			public void onEntryEnd(int resultCode) {
				if (current == null) {
					return;
				}
				FileJob job = current;
				String display = displayName(idx, job.entry);
				boolean progressDone = false;
				try {
					if (directOut != null) {
						directOut.close();
						directOut = null;
					}
					if (failed) {
						if (destTouched) {
							deleteQuiet(job.dest);
						}
						progressDone = true;
						return;
					}
					if (resultCode != 0) {
						throw new IOException(rarResultText(resultCode));
					}
					verifyCrc(job.entry, crc);
					if (memory != null) {

						submitted = true;
						writePool.submit(memory.toByteArray(), job, tracker, r, createdFiles, idx);
					} else {
						if (job.entry.mtime > 0) {
							job.dest.setLastModified(job.entry.mtime);
						}
						synchronized (r) {
							r.ok++;
						}
						synchronized (createdFiles) {
							createdFiles.add(job.dest.getAbsolutePath());
						}
						tracker.finishFile(display);
						progressDone = true;
					}
				} catch (Throwable t) {
					LogDog.e("ArchiveOps.extractRar.end", t);
					closeDirectQuiet();
					if (destTouched) {
						deleteQuiet(job.dest);
					}
					if (!errorReported) {
						errorReported = true;
						synchronized (r) {
							r.addError(display + "：" + describe(t));
						}
					}
				} finally {
					if (!progressDone && !submitted) {
						tracker.finishFile(display);
					}
					resetCurrent();
				}
			}

			void abortPending() {
				if (current == null) {
					return;
				}
				String display = displayName(idx, current.entry);
				closeDirectQuiet();
				if (destTouched) {
					deleteQuiet(current.dest);
				}
				if (!submitted) {
					tracker.finishFile(display);
				}
				resetCurrent();
			}

			void closeDirectQuiet() {
				if (directOut != null) {
					try {
						directOut.close();
					} catch (Exception e) {

					}
					directOut = null;
				}
			}

			void resetCurrent() {
				closeDirectQuiet();
				current = null;
				memory = null;
				crc = null;
				failed = false;
				errorReported = false;
				destTouched = false;
				submitted = false;
			}
		}

		RarExtractCallback callback = new RarExtractCallback();
		String fatal = null;
		try {
			fatal = RarNative.extract(idx.archivePath, idx.password, callback);
		} catch (Throwable t) {
			LogDog.e("ArchiveOps.extractRar", t);
			fatal = describe(t);
		}
		if (fatal != null) {
			callback.abortPending();
		}
		writePool.closeAndWait();
		if (fatal != null) {
			synchronized (r) {
				r.addError("RAR 解压中断：" + rarErrorText(fatal, idx));
			}
		}
	}

	public static boolean isRarName(String path) {
		return path != null && formatOf(new File(path).getName()) == FORMAT_RAR;
	}

	public static void extractRarFresh(String archivePath, String destDirPath, int mode, String password,
	                                   boolean multiThread, boolean scanMedia, FileOps.Result r,
	                                   FileOps.Progress progress) throws IOException {
		String lockPath = PathLock.normalize(destDirPath);
		if (!PathLock.tryLock(lockPath)) {
			throw new BadArchiveException("目标目录正在被其他操作占用，请稍后再试");
		}
		try {
			extractRarFreshCore(archivePath, destDirPath, mode, password, multiThread, scanMedia, r, progress);
		} finally {
			PathLock.unlock(lockPath);
		}
	}

	private static void extractRarFreshCore(String archivePath, String destDirPath, int mode, String password,
	                                        boolean multiThread, boolean scanMedia, FileOps.Result r,
	                                        FileOps.Progress progress) throws IOException {
		final File baseDir = new File(destDirPath);
		if (!baseDir.isDirectory()) {
			throw new BadArchiveException("目标目录不存在");
		}
		String pwd = password;
		if (pwd == null || pwd.length() == 0) {
			pwd = cachedPassword(archivePath);
		}
		final String archiveName = new File(archivePath).getName();
		final String archiveBase = baseNameForFolder(archiveName);
		final ProgressTracker tracker = new ProgressTracker(progress, 0, 0);
		final WritePool writePool = new WritePool(multiThread);
		final ArrayList<String> scanRoots = new ArrayList<String>();

		class FreshRarCallback implements RarNative.Callback {
			boolean decided;
			boolean singleTop;
			String topName;
			File rootDir;
			boolean rootCreated;
			boolean conflict;
			String conflictMsg;
			final java.util.HashSet<String> checkedTop = new java.util.HashSet<String>();
			ByteArrayOutputStream memory;
			OutputStream directOut;
			File currentDest;
			String currentDisplay;
			long currentMtime;
			boolean failed;
			boolean submitted;
			boolean destTouched;

			File mapDest(String rawName, boolean isDir) {
				String inner = normalizeInner(rawName);
				if (inner.length() == 0 || hasParentSegment(inner)) {
					conflict = true;
					conflictMsg = "压缩包包含不安全的条目路径：" + rawName;
					return null;
				}
				if (mode == 2) {
					rootDir = baseDir;
					decided = true;
					String top = inner.indexOf('/') > 0 ? inner.substring(0, inner.indexOf('/')) : inner;
					if (checkedTop.add(top)) {
						File t = new File(baseDir, top);
						if (FileOps.pathExistsNoFollow(t)) {
							conflict = true;
							conflictMsg = "目标已存在：" + top;
							return null;
						}
					}
					return new File(baseDir, inner);
				}
				if (mode == 1) {
					if (!decided) {
						rootDir = new File(baseDir, archiveBase);
						if (FileOps.pathExistsNoFollow(rootDir)) {
							conflict = true;
							conflictMsg = "目标文件夹已存在：" + archiveBase;
							return null;
						}
						rootDir.mkdirs();
						rootCreated = rootDir.isDirectory();
						decided = true;
					}
					if (!rootCreated) {
						conflict = true;
						conflictMsg = "无法创建目标文件夹：" + rootDir.getAbsolutePath();
						return null;
					}
					return new File(rootDir, inner);
				}
				if (!decided) {
					int slash = inner.indexOf('/');
					if (slash > 0) {
						singleTop = true;
						topName = inner.substring(0, slash);
						rootDir = new File(baseDir, topName);
						if (FileOps.pathExistsNoFollow(rootDir)) {
							conflict = true;
							conflictMsg = "目标文件夹已存在：" + topName;
							return null;
						}
						rootDir.mkdirs();
						rootCreated = rootDir.isDirectory();
						decided = true;
					} else if (isDir) {

						singleTop = true;
						topName = inner;
						rootDir = new File(baseDir, topName);
						if (FileOps.pathExistsNoFollow(rootDir)) {
							conflict = true;
							conflictMsg = "目标文件夹已存在：" + topName;
							return null;
						}
						rootDir.mkdirs();
						rootCreated = rootDir.isDirectory();
						decided = true;
						return rootDir;
					} else {
						singleTop = false;
						rootDir = new File(baseDir, archiveBase);
						if (FileOps.pathExistsNoFollow(rootDir)) {
							conflict = true;
							conflictMsg = "目标文件夹已存在：" + archiveBase;
							return null;
						}
						decided = true;
					}
				}
				if (singleTop) {
					int slash = inner.indexOf('/');
					if (slash <= 0 || !inner.substring(0, slash).equals(topName)) {

						writePool.waitIdle();
						File newRoot = new File(baseDir, archiveBase);
						File oldRoot = rootDir;
						try {
							if (oldRoot.equals(newRoot)) {
								File temp = new File(baseDir, ".hm_switch_" + System.nanoTime());
								if (!oldRoot.renameTo(temp)) {
									throw new IOException("无法调整目录");
								}
								if (!newRoot.mkdirs() && !newRoot.isDirectory()) {
									throw new IOException("无法创建目录");
								}
								if (!temp.renameTo(new File(newRoot, topName))) {
									throw new IOException("无法调整目录");
								}
							} else {
								if (!newRoot.mkdirs() && !newRoot.isDirectory()) {
									throw new IOException("无法创建目录");
								}
								File nested = new File(newRoot, topName);
								if (FileOps.pathExistsNoFollow(nested) || !oldRoot.renameTo(nested)) {
									throw new IOException("无法调整目录");
								}
							}
						} catch (Exception moveErr) {
							LogDog.e("ArchiveOps.extractRarFresh.switch", moveErr);
							conflict = true;
							conflictMsg = "压缩包顶层结构不一致，无法按单文件夹规则解压";
							return null;
						}
						rootDir = newRoot;
						rootCreated = true;
						singleTop = false;
						return new File(rootDir, inner);
					}
					String rest = inner.length() > topName.length() ? inner.substring(topName.length() + 1) : "";
					return new File(rootDir, rest);
				}
				if (!rootCreated) {
					rootDir.mkdirs();
					rootCreated = rootDir.isDirectory();
					if (!rootCreated) {
						conflict = true;
						conflictMsg = "无法创建目标文件夹：" + rootDir.getAbsolutePath();
						return null;
					}
				}
				return new File(rootDir, inner);
			}

			@Override
			public boolean onEntryStart(String name, int flags, long size, long crcValue) {
				if (BusyTracker.isStopRequested() || Thread.currentThread().isInterrupted()) {

					return false;
				}
				resetCurrent();
				if (conflict || failed) {
					return false;
				}
				if ((flags & 4) != 0) {
					return false;
				}
				File dest = mapDest(name, (flags & 1) != 0);
				if (dest == null || conflict) {
					return false;
				}
				String rootAbs = rootDir.getAbsolutePath();
				if (!scanRoots.contains(rootAbs)) {
					scanRoots.add(rootAbs);
				}
				if ((flags & 1) != 0) {
					if (!dest.exists()) {
						dest.mkdirs();
					}
					return false;
				}
				File parent = dest.getParentFile();
				if (parent != null && !parent.exists() && !parent.mkdirs() && !parent.isDirectory()) {
					conflict = true;
					conflictMsg = "无法创建目录：" + parent.getAbsolutePath();
					return false;
				}
				if (FileOps.pathExistsNoFollow(dest)) {
					conflict = true;
					conflictMsg = "目标已存在：" + dest.getAbsolutePath();
					return false;
				}
				currentDest = dest;
				currentDisplay = archiveName + "/" + normalizeInner(name);
				tracker.discover(size);
				memory = (size >= 0 && size <= SMALL_FILE_LIMIT)
					? new ByteArrayOutputStream((int) Math.max(16, size)) : null;
				return true;
			}

			@Override
			public void onEntryData(byte[] data, int length) {
				if (currentDest == null || failed || conflict) {
					return;
				}
				try {
					if (memory != null && memory.size() + length > SMALL_FILE_LIMIT) {
						prepareDestFile(currentDest);
						destTouched = true;
						directOut = new BufferedOutputStream(new FileOutputStream(currentDest), COPY_BUFFER);
						memory.writeTo(directOut);
						memory = null;
					} else if (memory == null && directOut == null) {
						prepareDestFile(currentDest);
						destTouched = true;
						directOut = new BufferedOutputStream(new FileOutputStream(currentDest), COPY_BUFFER);
					}
					if (memory != null) {
						memory.write(data, 0, length);
					} else {
						directOut.write(data, 0, length);
					}
					tracker.addBytes(length, currentDisplay);
				} catch (Throwable t) {
					LogDog.e("ArchiveOps.extractRarFresh.data", t);
					failed = true;
					synchronized (r) {
						r.addError(currentDisplay + "：" + describe(t));
					}
					closeDirectQuiet();
					if (destTouched) {
						deleteQuiet(currentDest);
					}
				}
			}

			@Override
			public void onEntryEnd(int resultCode) {
				if (currentDest == null) {
					return;
				}
				File dest = currentDest;
				String display = currentDisplay;
				boolean progressDone = false;
				try {
					if (directOut != null) {
						directOut.close();
						directOut = null;
					}
					if (failed) {
						return;
					}
					if (resultCode != 0) {
						throw new IOException(rarResultText(resultCode));
					}
					if (memory != null) {
						submitted = true;
						writePool.submitRaw(memory.toByteArray(), dest, currentMtime, display, tracker, r);
					} else {
						synchronized (r) {
							r.ok++;
						}
						tracker.finishFile(display);
						progressDone = true;
					}
				} catch (Throwable t) {
					LogDog.e("ArchiveOps.extractRarFresh.end", t);
					closeDirectQuiet();
					if (destTouched) {
						deleteQuiet(dest);
					}
					failed = true;
					synchronized (r) {
						r.addError(display + "：" + describe(t));
					}
				} finally {
					if (!progressDone && !submitted && currentDest != null) {
						tracker.finishFile(display);
					}
					resetCurrent();
				}
			}

			void abortPending() {
				closeDirectQuiet();
				if (destTouched && currentDest != null) {
					deleteQuiet(currentDest);
				}
				resetCurrent();
			}

			void closeDirectQuiet() {
				if (directOut != null) {
					try {
						directOut.close();
					} catch (Exception e) {

					}
					directOut = null;
				}
			}

			void resetCurrent() {
				closeDirectQuiet();
				currentDest = null;
				memory = null;
				failed = false;
				submitted = false;
				destTouched = false;
			}

			void cleanupRootOnFailure() {
				if (rootCreated && rootDir != null && rootDir.exists() && rootDir != baseDir) {
					FileOps.deleteRecursive(rootDir);
				}
			}
		}

		FreshRarCallback callback = new FreshRarCallback();
		String fatal = null;
		try {
			fatal = RarNative.extract(archivePath, pwd, callback);
		} catch (Throwable t) {
			LogDog.e("ArchiveOps.extractRarFresh", t);
			fatal = describe(t);
		}
		if (fatal != null) {
			callback.abortPending();
		}
		writePool.closeAndWait();
		boolean passwordToken = "RAR_NEED_PASSWORD".equals(fatal) || "RAR_WRONG_PASSWORD".equals(fatal);
		if (callback.conflict || passwordToken || (fatal != null && callback.rootCreated)) {
			callback.cleanupRootOnFailure();
		}
		if (passwordToken) {
			throw new PasswordException(rarErrorText(fatal, null), "RAR_WRONG_PASSWORD".equals(fatal));
		}
		if (callback.conflict) {
			r.addError(callback.conflictMsg == null ? "目标路径冲突" : callback.conflictMsg);
			return;
		}
		if (fatal != null) {
			r.addError("RAR 解压中断：" + rarErrorText(fatal, null));
			return;
		}
		if (callback.failed) {
			callback.cleanupRootOnFailure();
			return;
		}
		if (scanMedia && !scanRoots.isEmpty()) {
			try {
				MediaScan.onCreated(scanRoots);
			} catch (Exception ex) {
				LogDog.e("ArchiveOps.mediaScan", ex);
			}
		}
	}

	private static boolean hasParentSegment(String normalized) {
		String[] segs = normalized.split("/");
		for (int i = 0; i < segs.length; i++) {
			if (segs[i].equals("..")) {
				return true;
			}
		}
		return false;
	}

	public static class CompressItem {
		public final File source;
		public final String name;

		public CompressItem(File source, String name) {
			this.source = source;
			this.name = name;
		}
	}

	private static class WritePlanEntry {
		String entryPath;
		boolean isDir;
		File source;
		long size;
		long mtime;
	}

	private static class WritePlan {
		final List<WritePlanEntry> entries = new ArrayList<WritePlanEntry>();
		final Set<String> paths = new HashSet<String>();
		long totalBytes;
		int totalFiles;
	}

	private static void collectSource(File source, String prefix, String name, WritePlan plan, FileOps.Result r) throws IOException {
		if (name == null || name.length() == 0) {
			r.addError("文件名为空，无法压缩");
			return;
		}
		if (name.indexOf('/') >= 0 || name.indexOf('\\') >= 0 || name.equals(".") || name.equals("..")) {
			r.addError("文件名包含不支持的字符，无法压缩：" + name);
			return;
		}
		String entryPath = prefix.length() == 0 ? name : prefix + "/" + name;
		addPlanEntry(source, entryPath, source.isDirectory(), plan, r, true);
	}

	private static void addPlanEntry(File source, String entryPath, boolean isDir, WritePlan plan, FileOps.Result r, boolean recursive) throws IOException {
		if (FileOps.isSymlink(source)) {
			r.addWarning("已跳过符号链接：" + source.getAbsolutePath());
			return;
		}
		if (isDir) {
			if (!plan.paths.add(entryPath)) {
				r.addError("压缩包内存在重名条目：" + entryPath);
				return;
			}
			WritePlanEntry e = new WritePlanEntry();
			e.entryPath = entryPath;
			e.isDir = true;
			e.source = source;
			e.mtime = source.lastModified();
			plan.entries.add(e);
			if (!recursive) {
				return;
			}
			File[] children = source.listFiles();
			if (children == null) {
				r.addError("无法读取文件夹：" + source.getAbsolutePath());
				return;
			}
			List<File> sorted = new ArrayList<File>();
			for (int i = 0; i < children.length; i++) {
				sorted.add(children[i]);
			}
			Collections.sort(sorted, new Comparator<File>() {
				@Override
				public int compare(File a, File b) {
					return a.getName().compareToIgnoreCase(b.getName());
				}
			});
			for (int i = 0; i < sorted.size(); i++) {
				File child = sorted.get(i);
				String childName = child.getName();
				if (child.isDirectory()) {
					addPlanEntry(child, entryPath + "/" + childName, true, plan, r, true);
				} else if (child.isFile()) {
					addPlanEntry(child, entryPath + "/" + childName, false, plan, r, true);
				} else {
					r.addWarning("已跳过特殊文件：" + child.getAbsolutePath());
				}
			}
		} else {
			if (!source.exists() || !source.isFile()) {
				r.addError("源文件不存在或不是普通文件：" + source.getAbsolutePath());
				return;
			}
			if (!plan.paths.add(entryPath)) {
				r.addError("压缩包内存在重名条目：" + entryPath);
				return;
			}
			WritePlanEntry e = new WritePlanEntry();
			e.entryPath = entryPath;
			e.isDir = false;
			e.source = source;
			e.size = source.length();
			e.mtime = source.lastModified();
			plan.entries.add(e);
			plan.totalBytes += e.size;
			plan.totalFiles++;
		}
	}

	private static WritePlan buildPlan(List<CompressItem> items, String parentPrefix, FileOps.Result r) throws IOException {
		WritePlan plan = new WritePlan();
		String prefix = normalizeInner(parentPrefix);
		for (int i = 0; i < items.size(); i++) {
			CompressItem it = items.get(i);
			if (it == null || it.source == null) {
				continue;
			}
			collectSource(it.source, prefix, it.name, plan, r);
		}
		return plan;
	}

	private static void configureZipWriter(ZipArchiveOutputStream zos, int level) {
		zos.setEncoding("UTF-8");
		zos.setUseZip64(Zip64Mode.AsNeeded);

		zos.setLevel(level);
	}

	private static ZipArchiveOutputStream openZipWriter(OutputStream os, int level) {
		ZipArchiveOutputStream zos = new ZipArchiveOutputStream(os);
		configureZipWriter(zos, level);
		return zos;
	}

	private static int countZipVolumes(File destZip) {
		String name = destZip.getName();
		String stem = name.toLowerCase(Locale.ROOT).endsWith(".zip") ? name.substring(0, name.length() - 4) : name;
		int count = destZip.isFile() ? 1 : 0;
		File dir = destZip.getParentFile();
		for (int seq = 1; seq <= 9999; seq++) {
			String ext = seq < 10 ? "0" + seq : String.valueOf(seq);
			if (new File(dir, stem + ".z" + ext).isFile()) {
				count++;
			} else {
				break;
			}
		}
		return count;
	}

	private static void deleteZipVolumes(File destZip) {
		deleteQuiet(destZip);
		String name = destZip.getName();
		String stem = name.toLowerCase(Locale.ROOT).endsWith(".zip") ? name.substring(0, name.length() - 4) : name;
		File dir = destZip.getParentFile();
		for (int seq = 1; seq <= 9999; seq++) {
			String ext = seq < 10 ? "0" + seq : String.valueOf(seq);
			File vol = new File(dir, stem + ".z" + ext);
			if (vol.exists()) {
				deleteQuiet(vol);
			} else {
				break;
			}
		}
	}

	public static class ZipOptions {
		public int level = Deflater.DEFAULT_COMPRESSION;
		public long splitBytes = 0;

		public int volumeCount = 1;
	}

	private static class CompressTracker {
		final FileOps.Progress p;
		final long totalFiles;
		final long totalBytes;
		final AtomicLong filesDone = new AtomicLong(0);
		final AtomicLong bytesDone = new AtomicLong(0);

		CompressTracker(FileOps.Progress p, long totalFiles, long totalBytes) {
			this.p = p;
			this.totalFiles = totalFiles;
			this.totalBytes = totalBytes;
			if (p != null && totalFiles > 0) {
				p.onCopyPhase(totalFiles, totalBytes);
			}
		}

		void addBytes(long n, String path) {
			if (n <= 0) {
				return;
			}
			bytesDone.addAndGet(n);
			if (p != null && totalFiles > 0) {
				p.onCopyProgress(filesDone.get(), totalFiles, bytesDone.get(), totalBytes, path);
			}
		}

		void finishFile(String path) {
			filesDone.incrementAndGet();
			if (p != null && totalFiles > 0) {
				p.onCopyProgress(filesDone.get(), totalFiles, bytesDone.get(), totalBytes, path);
			}
		}
	}

	private static class RawJobResult {
		File tempFile;
		long compressedSize;
		long rawSize;
		long crcValue;
	}

	private static RawJobResult compressRaw(final WritePlanEntry pe, final File workDir, final int index, final int level) throws IOException {
		File tmp = new File(workDir, "raw-" + index + ".tmp");

		Deflater deflater = new Deflater(level, true);
		CRC32 crc = new CRC32();
		long rawSize = 0;
		FileInputStream in = null;
		FileOutputStream fos = null;
		DeflaterOutputStream dos = null;
		try {
			in = new FileInputStream(pe.source);
			fos = new FileOutputStream(tmp);
			dos = new DeflaterOutputStream(fos, deflater, COPY_BUFFER);
			byte[] buf = new byte[COPY_BUFFER];
			int n;
			while ((n = in.read(buf)) > 0) {
				crc.update(buf, 0, n);
				rawSize += n;
				dos.write(buf, 0, n);
			}
			dos.finish();
			dos.close();
			dos = null;
			fos = null;
			in.close();
			in = null;
		} finally {
			if (dos != null) {
				try {
					dos.close();
				} catch (Exception e) {

				}
			}
			if (fos != null) {
				try {
					fos.close();
				} catch (Exception e) {

				}
			}
			if (in != null) {
				try {
					in.close();
				} catch (Exception e) {

				}
			}
			deflater.end();
		}
		RawJobResult res = new RawJobResult();
		res.tempFile = tmp;
		res.compressedSize = tmp.length();
		res.rawSize = rawSize;
		res.crcValue = crc.getValue();
		return res;
	}

	private static void writeDirEntry(ZipArchiveOutputStream zos, WritePlanEntry pe) throws IOException {
		ZipArchiveEntry ze = new ZipArchiveEntry(pe.entryPath + "/");
		if (pe.mtime > 0) {
			ze.setTime(pe.mtime);
		}
		zos.putArchiveEntry(ze);
		zos.closeArchiveEntry();
	}

	private static void writeFileEntrySingle(ZipArchiveOutputStream zos, WritePlanEntry pe, CompressTracker tracker) throws IOException {
		ZipArchiveEntry ze = new ZipArchiveEntry(pe.entryPath);
		ze.setSize(pe.size);
		if (pe.mtime > 0) {
			ze.setTime(pe.mtime);
		}
		zos.putArchiveEntry(ze);
		FileInputStream in = null;
		try {
			in = new FileInputStream(pe.source);
			byte[] buf = new byte[COPY_BUFFER];
			int n;
			while ((n = in.read(buf)) > 0) {
				if (BusyTracker.isStopRequested() || Thread.currentThread().isInterrupted()) {
					throw new IOException("已停止");
				}
				zos.write(buf, 0, n);
				tracker.addBytes(n, pe.entryPath);
			}
			zos.closeArchiveEntry();
		} finally {
			if (in != null) {
				try {
					in.close();
				} catch (Exception e) {

				}
			}
		}
		tracker.finishFile(pe.entryPath);
	}

	private static int writePlanEntries(final ZipArchiveOutputStream zos, final WritePlan plan, boolean multiThread,
	                                     final CompressTracker tracker, final FileOps.Result r, File workDir,
	                                     final int level) throws IOException {
		int threads = workerCount(multiThread);
		if (threads <= 1 || plan.totalFiles <= 1) {
			int success = 0;
			for (int i = 0; i < plan.entries.size(); i++) {
				if (BusyTracker.isStopRequested() || Thread.currentThread().isInterrupted()) {
					throw new IOException("已停止");
				}
				WritePlanEntry pe = plan.entries.get(i);
				if (pe.isDir) {
					writeDirEntry(zos, pe);
				} else {
					writeFileEntrySingle(zos, pe, tracker);
					success++;
				}
			}
			return success;
		}
		final int windowSize = Math.max(2, threads * 2);
		ExecutorService pool = Executors.newFixedThreadPool(threads, new ThreadFactory() {
			private int seq = 0;

			@Override
			public Thread newThread(Runnable runnable) {
				Thread t = new Thread(new Runnable() {
					@Override
					public void run() {
						BusyTracker.registerThread(Thread.currentThread());
						try {
							runnable.run();
						} finally {
							BusyTracker.unregisterThread(Thread.currentThread());
						}
					}
				}, "archive-zipdef-" + (++seq));
				t.setDaemon(true);
				return t;
			}
		});
		List<Future<RawJobResult>> futures = new ArrayList<Future<RawJobResult>>();
		List<WritePlanEntry> pending = new ArrayList<WritePlanEntry>();
		int[] success = new int[1];
		int rawSeq = 0;
		try {
			for (int i = 0; i < plan.entries.size(); i++) {
				if (BusyTracker.isStopRequested() || Thread.currentThread().isInterrupted()) {
					throw new IOException("已停止");
				}
				WritePlanEntry pe = plan.entries.get(i);
				if (pe.isDir) {

					drain(pool, futures, pending, zos, tracker, r, success);
					writeDirEntry(zos, pe);
					continue;
				}
				final WritePlanEntry taskPe = pe;
				final int taskIndex = rawSeq++;
				futures.add(pool.submit(new java.util.concurrent.Callable<RawJobResult>() {
					@Override
					public RawJobResult call() throws Exception {
						return compressRaw(taskPe, workDir, taskIndex, level);
					}
				}));
				pending.add(pe);
				while (futures.size() >= windowSize) {
					flushOne(futures, pending, zos, tracker, r, success);
				}
			}
			drain(pool, futures, pending, zos, tracker, r, success);
			return success[0];
		} finally {
			pool.shutdownNow();
			for (int i = 0; i < futures.size(); i++) {
				try {
					Future<RawJobResult> f = futures.get(i);
					if (f.isDone()) {
						RawJobResult rr = f.get();
						if (rr != null && rr.tempFile != null) {
							deleteQuiet(rr.tempFile);
						}
					}
				} catch (Exception e) {

				}
			}
		}
	}

	private static void drain(ExecutorService pool, List<Future<RawJobResult>> futures, List<WritePlanEntry> pending,
	                          ZipArchiveOutputStream zos, CompressTracker tracker, FileOps.Result r, int[] success) throws IOException {
		while (!futures.isEmpty()) {
			flushOne(futures, pending, zos, tracker, r, success);
		}
	}

	private static void flushOne(List<Future<RawJobResult>> futures, List<WritePlanEntry> pending,
	                             ZipArchiveOutputStream zos, CompressTracker tracker, FileOps.Result r, int[] success) throws IOException {
		Future<RawJobResult> f = futures.remove(0);
		WritePlanEntry pe = pending.remove(0);
		RawJobResult res;
		try {
			res = f.get();
		} catch (InterruptedException ie) {
			Thread.currentThread().interrupt();
			throw new IOException("压缩被中断");
		} catch (Exception e) {
			Throwable cause = e.getCause() == null ? e : e.getCause();
			LogDog.e("ArchiveOps.flushOne", cause);
			r.addError("压缩失败：" + pe.entryPath + "（" + describe(cause) + "）");
			tracker.finishFile(pe.entryPath);
			return;
		}
		FileInputStream raw = null;
		try {
			ZipArchiveEntry ze = new ZipArchiveEntry(pe.entryPath);
			ze.setMethod(ZipEntry.DEFLATED);
			ze.setSize(res.rawSize);
			ze.setCompressedSize(res.compressedSize);
			ze.setCrc(res.crcValue);
			if (pe.mtime > 0) {
				ze.setTime(pe.mtime);
			}
			raw = new FileInputStream(res.tempFile);
			zos.addRawArchiveEntry(ze, raw);
			success[0]++;
			tracker.finishFile(pe.entryPath);
		} catch (Throwable t) {
			LogDog.e("ArchiveOps.flushOne.write", t);
			r.addError("压缩失败：" + pe.entryPath + "（" + describe(t) + "）");
		} finally {
			if (raw != null) {
				try {
					raw.close();
				} catch (Exception e) {

				}
			}
			deleteQuiet(res.tempFile);
		}
	}

	public static void createZip(List<CompressItem> items, File destZip, boolean multiThread, boolean scanMedia,
	                             FileOps.Result r, FileOps.Progress progress) throws IOException {
		createZip(items, destZip, multiThread, scanMedia, r, progress, null);
	}

	public static void createZip(List<CompressItem> items, File destZip, boolean multiThread, boolean scanMedia,
	                             FileOps.Result r, FileOps.Progress progress, ZipOptions options) throws IOException {
		String lockPath = destZip == null ? "" : destZip.getAbsolutePath();
		if (!PathLock.tryLock(lockPath)) {
			throw new IOException("目标文件正在被其他操作占用，请稍后再试");
		}
		try {
			createZipCore(items, destZip, multiThread, scanMedia, r, progress, options);
		} finally {
			PathLock.unlock(lockPath);
		}
	}

	private static void createZipCore(List<CompressItem> items, File destZip, boolean multiThread, boolean scanMedia,
	                                  FileOps.Result r, FileOps.Progress progress, ZipOptions options) throws IOException {
		int level = (options == null) ? Deflater.DEFAULT_COMPRESSION : options.level;
		long splitBytes = (options == null) ? 0 : options.splitBytes;
		if (level < Deflater.DEFAULT_COMPRESSION || level > Deflater.BEST_COMPRESSION) {
			level = Deflater.DEFAULT_COMPRESSION;
		}
		WritePlan plan = buildPlan(items, "", r);
		if (plan.entries.isEmpty()) {
			r.addError("没有可压缩的文件");
			return;
		}
		File parent = destZip.getParentFile();
		if (parent != null && !parent.exists() && !parent.mkdirs() && !parent.isDirectory()) {
			throw new IOException("无法创建目录：" + parent.getAbsolutePath());
		}
		if (destZip.exists()) {
			throw new IOException("目标已存在：" + destZip.getName());
		}
		File temp = new File(parent, "." + destZip.getName() + ".fmzip-" + System.nanoTime() + ".tmp");
		File workDir = new File(parent, "." + destZip.getName() + ".fmwork-" + System.nanoTime());
		CompressTracker tracker = new CompressTracker(progress, plan.totalFiles, plan.totalBytes);
		boolean ok = false;
		try {
			if (multiThread && workerCount(true) > 1 && plan.totalFiles > 1) {
				if (!workDir.mkdirs() && !workDir.isDirectory()) {
					throw new IOException("无法创建临时工作目录");
				}
			}
			int successFiles;
			if (splitBytes > 0) {

				ZipArchiveOutputStream zos = new ZipArchiveOutputStream(destZip, splitBytes);
				configureZipWriter(zos, level);
				try {
					successFiles = writePlanEntries(zos, plan, multiThread, tracker, r, workDir, level);
					zos.finish();
				} finally {
					try {
						zos.close();
					} catch (Exception e) {

					}
				}
				synchronized (r) {
					r.ok += successFiles;
				}
				if (!destZip.isFile()) {
					throw new IOException("写入分卷 ZIP 失败");
				}
				ok = true;
				int volumes = countZipVolumes(destZip);
				if (options != null) {
					options.volumeCount = volumes;
				}
				LogDog.op("ARCHIVE-ZIP", "分卷完成 volumes=" + volumes + " dest=" + destZip.getAbsolutePath());
			} else {
				FileOutputStream fos = new FileOutputStream(temp);
				ZipArchiveOutputStream zos = openZipWriter(fos, level);
				try {
					successFiles = writePlanEntries(zos, plan, multiThread, tracker, r, workDir, level);
					zos.finish();
				} finally {
					try {
						zos.close();
					} catch (Exception e) {

					}
				}
				synchronized (r) {
					r.ok += successFiles;
				}
				if (destZip.exists()) {
					throw new IOException("目标已存在：" + destZip.getName());
				}
				if (!temp.renameTo(destZip)) {
					throw new IOException("无法写入目标文件：" + destZip.getAbsolutePath());
				}
				ok = true;
			}
			LogDog.op("ARCHIVE-ZIP", "创建 ZIP 完成 entries=" + plan.entries.size() + " dest=" + destZip.getAbsolutePath());
			if (scanMedia) {
				MediaScan.onCreated(destZip.getAbsolutePath());
			}
		} finally {
			if (!ok) {
				deleteQuiet(temp);
				if (splitBytes > 0) {
					deleteZipVolumes(destZip);
				}
			}
			deleteFileTree(workDir);
		}
	}

	public static void addToZip(Index idx, final String parentInner, List<CompressItem> items, boolean multiThread,
	                            boolean scanMedia, final FileOps.Result r, FileOps.Progress progress) throws IOException {
		String lockPath = idx == null || idx.archivePath == null ? "" : idx.archivePath;
		if (!PathLock.tryLock(lockPath)) {
			throw new IOException("压缩包正在被其他操作占用，请稍后再试");
		}
		try {
			addToZipCore(idx, parentInner, items, multiThread, scanMedia, r, progress);
		} finally {
			PathLock.unlock(lockPath);
		}
	}

	private static void addToZipCore(Index idx, final String parentInner, List<CompressItem> items, boolean multiThread,
	                                 boolean scanMedia, final FileOps.Result r, FileOps.Progress progress) throws IOException {
		if (!isWritableIndex(idx)) {
			throw new IOException("该压缩包只读，不能写入");
		}
		final String prefix = normalizeInner(parentInner);
		WritePlan plan = buildPlan(items, prefix, r);
		if (plan.entries.isEmpty()) {
			r.addError("没有可写入的文件");
			return;
		}

		final Set<String> overwriteRoots = new HashSet<String>();
		for (int i = 0; i < items.size(); i++) {
			String full = joinInner(prefix, items.get(i).name);
			overwriteRoots.add(full);
		}
		File original = idx.archiveFile;
		File parent = original.getParentFile();
		String baseName = original.getName();
		File temp = new File(parent, "." + baseName + ".fmzip-" + System.nanoTime() + ".tmp");
		File backup = new File(parent, "." + baseName + ".fmbak-" + System.nanoTime());
		File workDir = new File(parent, "." + baseName + ".fmwork-" + System.nanoTime());
		CompressTracker tracker = new CompressTracker(progress, plan.totalFiles, plan.totalBytes);
		boolean replaced = false;
		ZipFile zf = null;
		int successFiles = 0;
		boolean oldClosed = false;
		try {
			if (multiThread && workerCount(true) > 1 && plan.totalFiles > 1) {
				if (!workDir.mkdirs() && !workDir.isDirectory()) {
					throw new IOException("无法创建临时工作目录");
				}
			}
			FileOutputStream fos = new FileOutputStream(temp);
			ZipArchiveOutputStream zos = openZipWriter(fos, Deflater.DEFAULT_COMPRESSION);
			try {
				zf = openZipFile(original);
				Enumeration<ZipArchiveEntry> en = zf.getEntries();
				while (en.hasMoreElements()) {
					if (BusyTracker.isStopRequested() || Thread.currentThread().isInterrupted()) {
						throw new IOException("已停止");
					}
					ZipArchiveEntry oe = en.nextElement();
					String raw = oe.getName();
					String norm = normalizeInner(raw);
					if (overwriteRoots.contains(norm)) {
						continue;
					}
					boolean covered = false;
					for (int i = 0; i < items.size(); i++) {
						String root = joinInner(prefix, items.get(i).name);
						if (norm.startsWith(root + "/")) {
							covered = true;
							break;
						}
					}
					if (covered) {
						continue;
					}

					String outName = oe.isDirectory() && !raw.endsWith("/") ? raw + "/" : raw;
					ZipArchiveEntry ne = new ZipArchiveEntry(outName);
					ne.setMethod(oe.getMethod());
					ne.setSize(oe.getSize());
					ne.setCompressedSize(oe.getCompressedSize());
					ne.setCrc(oe.getCrc());
					if (oe.getTime() >= 0) {
						ne.setTime(oe.getTime());
					}
					InputStream rawIn = null;
					try {
						rawIn = zf.getRawInputStream(oe);
					} catch (Exception e) {
						LogDog.e("ArchiveOps.addToZip.raw", e);
					}
					if (rawIn == null) {
						rawIn = new ByteArrayInputStream(new byte[0]);
					}
					try {
						zos.addRawArchiveEntry(ne, rawIn);
					} finally {
						try {
							rawIn.close();
						} catch (Exception e) {

						}
					}
				}
				zf.close();
				oldClosed = true;
				zf = null;
				successFiles = writePlanEntries(zos, plan, multiThread, tracker, r, workDir, Deflater.DEFAULT_COMPRESSION);
				zos.finish();
			} finally {
				try {
					zos.close();
				} catch (Exception e) {

				}
			}
			synchronized (r) {
				r.ok += successFiles;
			}
			if (!original.renameTo(backup)) {
				throw new IOException("无法替换原压缩包（改名备份失败）");
			}
			if (!temp.renameTo(original)) {

				boolean restored = backup.renameTo(original);
				throw new IOException(restored ? "无法替换原压缩包，已恢复原文件" : "无法替换原压缩包，原文件备份在：" + backup.getAbsolutePath());
			}
			replaced = true;
			deleteQuiet(backup);
			LogDog.op("ARCHIVE-ZIP", "追加到 ZIP 完成 entries=" + plan.entries.size() + " archive=" + original.getAbsolutePath());
			if (scanMedia) {
				MediaScan.onCreated(original.getAbsolutePath());
			}
		} finally {
			if (zf != null) {
				try {
					zf.close();
				} catch (Exception e) {

				}
			}
			if (!replaced) {
				deleteQuiet(temp);
			}
			deleteFileTree(workDir);
		}
	}

	public static boolean isWritableIndex(Index idx) {
		return idx != null && idx.format == FORMAT_ZIP && !idx.splitZip && !idx.hasEncrypted && idx.password == null;
	}

	private static final class ZipEditPlan {
		Set<String> deleteRoots = new HashSet<String>();
		String renameOld;
		String renameNew;
		String addDir;
	}

	private static void copyRawEntry(ZipFile zf, ZipArchiveOutputStream zos, ZipArchiveEntry oe, String outName) throws IOException {
		ZipArchiveEntry ne = new ZipArchiveEntry(outName);
		ne.setMethod(oe.getMethod());
		ne.setSize(oe.getSize());
		ne.setCompressedSize(oe.getCompressedSize());
		ne.setCrc(oe.getCrc());
		if (oe.getTime() >= 0) {
			ne.setTime(oe.getTime());
		}
		InputStream rawIn = null;
		try {
			rawIn = zf.getRawInputStream(oe);
		} catch (Exception e) {
			LogDog.e("ArchiveOps.copyRawEntry.raw", e);
		}
		if (rawIn == null) {
			rawIn = new ByteArrayInputStream(new byte[0]);
		}
		try {
			zos.addRawArchiveEntry(ne, rawIn);
		} finally {
			try {
				rawIn.close();
			} catch (Exception e) {

			}
		}
	}

	private static void rewriteZip(Index idx, ZipEditPlan plan, boolean scanMedia, FileOps.Result r, int okDelta) throws IOException {
		File original = idx.archiveFile;
		File parent = original.getParentFile();
		String baseName = original.getName();
		File temp = new File(parent, "." + baseName + ".fmedit-" + System.nanoTime() + ".tmp");
		File backup = new File(parent, "." + baseName + ".fmbak-" + System.nanoTime());
		boolean replaced = false;
		ZipFile zf = null;
		try {
			zf = openZipFile(original);
			FileOutputStream fos = new FileOutputStream(temp);
			ZipArchiveOutputStream zos = openZipWriter(fos, Deflater.DEFAULT_COMPRESSION);
			try {

				Map<Integer, Entry> byOrdinal = new HashMap<Integer, Entry>();
				for (int i = 0; i < idx.entries.size(); i++) {
					Entry ie = idx.entries.get(i);
					if (ie.zipOrdinal >= 0) {
						byOrdinal.put(ie.zipOrdinal, ie);
					}
				}
				Enumeration<ZipArchiveEntry> en = zf.getEntries();
				int ordinal = 0;
				boolean dirEntryWritten = plan.addDir == null || plan.addDir.length() == 0;
				while (en.hasMoreElements()) {
					ZipArchiveEntry oe = en.nextElement();
					String raw = oe.getName();
					int myOrdinal = ordinal++;
					boolean skip = false;
					Entry ie = byOrdinal.get(myOrdinal);
					if (ie != null) {

						for (String del : plan.deleteRoots) {
							if (ie.path.equals(del) || ie.path.startsWith(del + "/")) {
								skip = true;
								break;
							}
						}
						if (!skip && plan.renameOld != null && plan.renameNew != null
							&& (ie.path.equals(plan.renameOld) || ie.path.startsWith(plan.renameOld + "/"))) {

							String suffix = ie.path.substring(plan.renameOld.length());
							String newPath = plan.renameNew + suffix;
							String outName = ie.isDir ? newPath + "/" : newPath;
							copyRawEntry(zf, zos, oe, outName);
							skip = true;
						}
					}
					if (skip) {
						continue;
					}
					String outName = oe.isDirectory() && !raw.endsWith("/") ? raw + "/" : raw;
					copyRawEntry(zf, zos, oe, outName);
				}
				if (!dirEntryWritten) {
					ZipArchiveEntry de = new ZipArchiveEntry(plan.addDir + "/");
					de.setSize(0);
					de.setTime(System.currentTimeMillis());
					zos.putArchiveEntry(de);
					zos.closeArchiveEntry();
				}
				zos.finish();
			} finally {
				try {
					zos.close();
				} catch (Exception e) {

				}
			}
			zf.close();
			zf = null;
			if (!original.renameTo(backup)) {
				throw new IOException("无法替换原压缩包（改名备份失败）");
			}
			if (!temp.renameTo(original)) {
				boolean restored = backup.renameTo(original);
				throw new IOException(restored ? "无法替换原压缩包，已恢复原文件" : "无法替换原压缩包，原文件备份在：" + backup.getAbsolutePath());
			}
			replaced = true;
			deleteQuiet(backup);
			if (scanMedia) {
				MediaScan.onCreated(original.getAbsolutePath());
			}
			synchronized (r) {
				if (okDelta > 0) {
					r.ok += okDelta;
				}
			}
		} finally {
			if (zf != null) {
				try {
					zf.close();
				} catch (Exception e) {

				}
			}
			if (!replaced) {
				deleteQuiet(temp);
			}
		}
	}

	public static void deleteFromZip(final Index idx, List<String> inners, boolean scanMedia, final FileOps.Result r,
	                                 final FileOps.Progress progress) throws IOException {
		String lockPath = idx == null || idx.archivePath == null ? "" : idx.archivePath;
		if (!PathLock.tryLock(lockPath)) {
			throw new IOException("压缩包正在被其他操作占用，请稍后再试");
		}
		try {
			deleteFromZipCore(idx, inners, scanMedia, r, progress);
		} finally {
			PathLock.unlock(lockPath);
		}
	}

	private static void deleteFromZipCore(final Index idx, List<String> inners, boolean scanMedia, final FileOps.Result r,
	                                      final FileOps.Progress progress) throws IOException {
		if (!isWritableIndex(idx)) {
			throw new IOException("该压缩包只读，不能删除内部文件");
		}
		ZipEditPlan plan = new ZipEditPlan();
		int count = 0;
		for (int i = 0; i < inners.size(); i++) {
			String p = normalizeInner(inners.get(i));
			if (p.length() == 0) {
				throw new IOException("不能删除压缩包根目录");
			}
			if (idx.byPath.get(p) == null) {
				throw new IOException("压缩包内找不到条目：" + p);
			}
			plan.deleteRoots.add(p);
			Entry e = idx.byPath.get(p);
			count += e != null && e.isDir ? 2 : 1;
		}
		if (progress != null) {
			progress.onPhase(1);
			progress.onProgress(0, 1, "正在重写压缩包…");
		}
		rewriteZip(idx, plan, scanMedia, r, 0);
		LogDog.op("ARCHIVE-ZIP", "删除包内条目 count=" + inners.size() + " archive=" + idx.archivePath);
	}

	public static void renameInZip(final Index idx, String oldInner, String newName, boolean scanMedia, final FileOps.Result r,
	                               final FileOps.Progress progress) throws IOException {
		String lockPath = idx == null || idx.archivePath == null ? "" : idx.archivePath;
		if (!PathLock.tryLock(lockPath)) {
			throw new IOException("压缩包正在被其他操作占用，请稍后再试");
		}
		try {
			renameInZipCore(idx, oldInner, newName, scanMedia, r, progress);
		} finally {
			PathLock.unlock(lockPath);
		}
	}

	private static void renameInZipCore(final Index idx, String oldInner, String newName, boolean scanMedia, final FileOps.Result r,
	                                    final FileOps.Progress progress) throws IOException {
		if (!isWritableIndex(idx)) {
			throw new IOException("该压缩包只读，不能重命名内部文件");
		}
		String oldPath = normalizeInner(oldInner);
		Entry old = idx.byPath.get(oldPath);
		if (old == null || oldPath.length() == 0) {
			throw new IOException("压缩包内找不到条目：" + oldInner);
		}
		if (newName == null || newName.length() == 0 || newName.indexOf('/') >= 0 || newName.indexOf('\\') >= 0
			|| newName.equals(".") || newName.equals("..")) {
			throw new IOException("文件名不合法");
		}
		if (newName.equals(old.name)) {
			return;
		}
		String newPath = joinInner(innerParent(oldPath), newName);

		for (int i = 0; i < idx.entries.size(); i++) {
			Entry e = idx.entries.get(i);
			if (e.path.equals(oldPath) || e.path.startsWith(oldPath + "/")) {
				continue;
			}
			if (e.path.equals(newPath) || e.path.startsWith(newPath + "/")) {
				throw new IOException("压缩包内已存在同名文件或文件夹：" + newPath);
			}
		}
		ZipEditPlan plan = new ZipEditPlan();
		plan.renameOld = oldPath;
		plan.renameNew = newPath;
		if (progress != null) {
			progress.onPhase(1);
			progress.onProgress(0, 1, "正在重写压缩包…");
		}
		rewriteZip(idx, plan, scanMedia, r, 0);
		LogDog.op("ARCHIVE-ZIP", "重命名包内条目 " + oldPath + " -> " + newPath + " archive=" + idx.archivePath);
	}

	public static void newFolderInZip(final Index idx, String parentInner, String folderName, boolean scanMedia,
	                                  final FileOps.Result r, final FileOps.Progress progress) throws IOException {
		if (!isWritableIndex(idx)) {
			throw new IOException("该压缩包只读，不能在内部新建文件夹");
		}
		String parentPath = normalizeInner(parentInner);
		Entry parentEntry = parentPath.length() == 0 ? null : idx.byPath.get(parentPath);
		if (parentPath.length() > 0 && (parentEntry == null || !parentEntry.isDir)) {
			throw new IOException("压缩包内找不到目录：" + parentPath);
		}
		if (folderName == null || folderName.length() == 0 || folderName.indexOf('/') >= 0 || folderName.indexOf('\\') >= 0
			|| folderName.equals(".") || folderName.equals("..")) {
			throw new IOException("文件夹名不合法");
		}
		String full = joinInner(parentPath, folderName);
		if (idx.byPath.containsKey(full)) {
			throw new IOException("压缩包内已存在同名文件或文件夹：" + full);
		}
		ZipEditPlan plan = new ZipEditPlan();
		plan.addDir = full;
		if (progress != null) {
			progress.onPhase(1);
			progress.onProgress(0, 1, "正在重写压缩包…");
		}
		rewriteZip(idx, plan, scanMedia, r, 1);
		LogDog.op("ARCHIVE-ZIP", "包内新建文件夹 " + full + " archive=" + idx.archivePath);
	}

	public static void testArchive(Index idx, FileOps.Result r, FileOps.Progress progress) {
		if (idx == null) {
			return;
		}
		try {
			switch (idx.format) {
				case FORMAT_ZIP:
					testZip(idx, r, progress);
					break;
				case FORMAT_7Z:
					test7z(idx, r, progress);
					break;
				case FORMAT_RAR:
					testRar(idx, r, progress);
					break;
				case FORMAT_TAR:
				case FORMAT_TAR_GZ:
				case FORMAT_TAR_BZ2:
				case FORMAT_TAR_XZ:
					testTar(idx, r, progress);
					break;
				case FORMAT_GZ:
				case FORMAT_BZ2:
				case FORMAT_XZ:
					testSingle(idx, r, progress);
					break;
				default:
					r.addError("不支持的压缩包格式");
					break;
			}
		} catch (Throwable t) {
			LogDog.e("ArchiveOps.testArchive", t);
			r.addError("测试失败：" + describe(t));
		}
	}

	private static void testZip(Index idx, FileOps.Result r, FileOps.Progress progress) {
		List<Entry> files = new ArrayList<Entry>();
		long totalBytes = 0;
		for (int i = 0; i < idx.entries.size(); i++) {
			Entry e = idx.entries.get(i);
			if (!e.isDir && !e.synthetic) {
				files.add(e);
				if (e.size > 0) {
					totalBytes += e.size;
				}
			}
		}
		ProgressTracker tracker = new ProgressTracker(progress, files.size(), totalBytes);
		ZipFile zf = null;
		Zip4jReader encrypted = null;
		try {
			zf = openZipFile(idx.archiveFile);
			if (idx.hasEncrypted) {
				encrypted = new Zip4jReader(idx);
			}
			byte[] buf = new byte[COPY_BUFFER];
			for (int i = 0; i < files.size(); i++) {
				Entry e = files.get(i);
				String display = displayName(idx, e);
				InputStream in = null;
				try {
					if (e.encrypted) {
						in = encrypted.open(e);
					} else {
						ZipArchiveEntry ze = zf.getEntry(e.rawName);
						if (ze == null) {
							r.addError(display + "：压缩包内找不到该条目");
							continue;
						}
						in = zf.getInputStream(ze);
					}
					CRC32 crc = new CRC32();
					long count = 0;
					int n;
					while ((n = in.read(buf)) > 0) {
						crc.update(buf, 0, n);
						count += n;
						tracker.addBytes(n, display);
					}
					if (e.crc32 >= 0 && crc.getValue() != e.crc32) {
						r.addError(display + "：CRC 校验不通过（数据已损坏）");
					} else if (e.size >= 0 && count != e.size) {
						r.addError(display + "：大小不符（目录表写 " + e.size + " 字节，实际 " + count + " 字节）");
					} else {
						synchronized (r) {
							r.ok++;
						}
					}
				} catch (Throwable t) {
					LogDog.e("ArchiveOps.testZip", t);
					r.addError(display + "：" + describe(t));
				} finally {
					if (in != null) {
						try {
							in.close();
						} catch (Exception ex) {

						}
					}
					tracker.finishFile(display);
				}
			}
		} catch (Throwable t) {
			LogDog.e("ArchiveOps.testZip.open", t);
			r.addError("读取 ZIP 失败：" + describe(t));
		} finally {
			if (zf != null) {
				try {
					zf.close();
				} catch (Exception e) {

				}
			}
		}
	}

	private static void test7z(Index idx, FileOps.Result r, FileOps.Progress progress) {
		SevenZFile sz = null;
		try {
			sz = openSevenZFile(idx);
			long totalBytes = 0;
			int fileCount = 0;
			for (int i = 0; i < idx.entries.size(); i++) {
				Entry e = idx.entries.get(i);
				if (!e.isDir && e.size > 0) {
					totalBytes += e.size;
				}
				if (!e.isDir) {
					fileCount++;
				}
			}
			ProgressTracker tracker = new ProgressTracker(progress, fileCount, totalBytes);
			SevenZArchiveEntry se;
			byte[] buf = new byte[COPY_BUFFER];
			while ((se = sz.getNextEntry()) != null) {
				if (se.isDirectory()) {
					continue;
				}
				String display = idx.archivePath + "!/" + se.getName();
				CRC32 crc = new CRC32();
				long count = 0;
				int n;
				while ((n = sz.read(buf)) > 0) {
					crc.update(buf, 0, n);
					count += n;
					tracker.addBytes(n, display);
				}
				if (se.getHasCrc() && crc.getValue() != se.getCrcValue()) {
					r.addError(display + "：CRC 校验不通过（数据已损坏）");
				} else {
					synchronized (r) {
						r.ok++;
					}
				}
				tracker.finishFile(display);
			}
		} catch (Throwable t) {
			LogDog.e("ArchiveOps.test7z", t);
			r.addError("测试 7Z 失败：" + describe(t));
		} finally {
			if (sz != null) {
				try {
					sz.close();
				} catch (Exception e) {

				}
			}
		}
	}

	private static void testRar(Index idx, FileOps.Result r, FileOps.Progress progress) {
		String res = RarNative.test(idx.archivePath, idx.password);
		if (res == null) {
			res = "OK";
		}
		res = res.trim();
		if (res.equals("OK")) {
			int count = 0;
			for (int i = 0; i < idx.entries.size(); i++) {
				if (!idx.entries.get(i).isDir) {
					count++;
				}
			}
			r.ok += count;
		} else {
			if (res.contains("RAR_WRONG_PASSWORD")) {
				r.addError("密码错误，请重新输入");
			} else if (res.contains("RAR_NEED_PASSWORD")) {
				r.addError("压缩包已加密，需要输入密码");
			} else {

				String mapped = rarResultText(parseRarCode(res));
				r.addError(mapped + "（" + res + "）");
			}
		}
	}

	private static int parseRarCode(String token) {
		if (token == null) {
			return -1;
		}
		String t = token.trim();
		if (t.startsWith("RAR_ERROR_")) {
			try {
				return Integer.parseInt(t.substring("RAR_ERROR_".length()));
			} catch (Exception e) {
				return -1;
			}
		}
		try {
			return Integer.parseInt(t);
		} catch (Exception e) {
			return -1;
		}
	}

	private static void testTar(Index idx, FileOps.Result r, FileOps.Progress progress) {
		InputStream raw = null;
		TarArchiveInputStream tais = null;
		try {
			raw = openTarStream(idx.archiveFile, idx.format);
			tais = new TarArchiveInputStream(raw, "UTF-8");
			int fileCount = 0;
			long totalBytes = 0;
			for (int i = 0; i < idx.entries.size(); i++) {
				if (!idx.entries.get(i).isDir && idx.entries.get(i).size > 0) {
					totalBytes += idx.entries.get(i).size;
				}
			}
			for (int i = 0; i < idx.entries.size(); i++) {
				if (!idx.entries.get(i).isDir) {
					fileCount++;
				}
			}
			ProgressTracker tracker = new ProgressTracker(progress, fileCount, totalBytes);
			TarArchiveEntry te;
			byte[] buf = new byte[COPY_BUFFER];
			while ((te = tais.getNextEntry()) != null) {
				if (te.isDirectory()) {
					continue;
				}
				String display = idx.archivePath + "!/" + te.getName();
				long count = 0;
				int n;
				while ((n = tais.read(buf)) > 0) {
					count += n;
					tracker.addBytes(n, display);
				}
				if (te.getSize() >= 0 && count != te.getSize()) {
					r.addError(display + "：大小不符（目录表写 " + te.getSize() + " 字节，实际 " + count + " 字节）");
				} else {
					synchronized (r) {
						r.ok++;
					}
				}
				tracker.finishFile(display);
			}
		} catch (Throwable t) {
			LogDog.e("ArchiveOps.testTar", t);
			r.addError("测试 TAR 失败：" + describe(t));
		} finally {
			if (tais != null) {
				try {
					tais.close();
				} catch (Exception e) {

				}
			} else if (raw != null) {
				try {
					raw.close();
				} catch (Exception e) {

				}
			}
		}
	}

	private static void testSingle(Index idx, FileOps.Result r, FileOps.Progress progress) {
		InputStream in = null;
		try {
			in = openSingleStream(idx.archiveFile, idx.format);
			byte[] buf = new byte[COPY_BUFFER];
			long count = 0;
			int n;
			while ((n = in.read(buf)) > 0) {
				count += n;
			}
			Entry e = idx.entries.isEmpty() ? null : idx.entries.get(0);
			if (e != null && e.size >= 0 && count != e.size) {
				r.addError(e.name + "：大小不符（预期 " + e.size + " 字节，实际 " + count + " 字节）");
			} else {
				r.ok++;
			}
		} catch (Throwable t) {
			LogDog.e("ArchiveOps.testSingle", t);
			r.addError("测试失败：" + describe(t));
		} finally {
			if (in != null) {
				try {
					in.close();
				} catch (Exception e) {

				}
			}
		}
	}

	public static void createEncryptedZip(List<CompressItem> items, File destZip, ZipOptions options,
	                                      String password, boolean scanMedia, FileOps.Result r, FileOps.Progress progress) throws IOException {
		if (password == null || password.length() == 0) {
			throw new IOException("密码不能为空");
		}
		int level = options == null ? Deflater.DEFAULT_COMPRESSION : options.level;
		long splitBytes = options == null ? 0 : options.splitBytes;
		final List<File> files = new ArrayList<File>();
		final List<String> entryPaths = new ArrayList<String>();
		final List<Boolean> isDirs = new ArrayList<Boolean>();
		for (int i = 0; i < items.size(); i++) {
			CompressItem ci = items.get(i);
			collectEncryptedEntries(ci.source, ci.name, files, entryPaths, isDirs);
		}
		if (files.isEmpty()) {
			throw new IOException("没有可压缩的文件");
		}
		int fileCount = 0;
		long totalBytes = 0;
		for (int i = 0; i < files.size(); i++) {
			if (!isDirs.get(i)) {
				fileCount++;
				totalBytes += files.get(i).length();
			}
		}

		boolean split = splitBytes > 0;
		if (split && splitBytes < 65536L) {
			throw new IOException("分卷大小不能小于 64 KB");
		}
		File workTarget = split ? destZip : new File(destZip.getParentFile(), "." + destZip.getName() + ".fmenc-" + System.nanoTime() + ".tmp");
		boolean ok = false;
		CompressTracker tracker = new CompressTracker(progress, fileCount, totalBytes);
		try {
			net.lingala.zip4j.model.ZipModel model = new net.lingala.zip4j.model.ZipModel();
			model.setZipFile(workTarget);
			if (split) {
				model.setSplitArchive(true);
				model.setSplitLength(splitBytes);
			}
			OutputStream rawOut;
			if (split) {
				rawOut = new net.lingala.zip4j.io.outputstream.SplitOutputStream(workTarget, splitBytes);
			} else {
				rawOut = new BufferedOutputStream(new FileOutputStream(workTarget), COPY_BUFFER);
			}
			net.lingala.zip4j.io.outputstream.ZipOutputStream zos = new net.lingala.zip4j.io.outputstream.ZipOutputStream(
				rawOut, password.toCharArray(),
				new net.lingala.zip4j.model.Zip4jConfig(Charset.forName("UTF-8"), 8192, false), model);
			ZipParameters fileParams = new ZipParameters();
			fileParams.setCompressionMethod(net.lingala.zip4j.model.enums.CompressionMethod.DEFLATE);
			fileParams.setCompressionLevel(zip4jLevel(level));
			fileParams.setEncryptFiles(true);
			fileParams.setEncryptionMethod(EncryptionMethod.AES);
			fileParams.setAesKeyStrength(net.lingala.zip4j.model.enums.AesKeyStrength.KEY_STRENGTH_256);
			byte[] buffer = new byte[COPY_BUFFER];
			try {
				for (int i = 0; i < files.size(); i++) {
					String entryPath = entryPaths.get(i);
					boolean isDir = isDirs.get(i).booleanValue();
					ZipParameters zp = new ZipParameters(fileParams);
					zp.setFileNameInZip(entryPath);
					if (isDir) {

						zp.setCompressionMethod(net.lingala.zip4j.model.enums.CompressionMethod.STORE);
						zp.setEncryptFiles(false);
						zos.putNextEntry(zp);
						zos.closeEntry();
					} else {
						zos.putNextEntry(zp);
						FileInputStream in = null;
						try {
							in = new FileInputStream(files.get(i));
							int n;
							while ((n = in.read(buffer)) > 0) {
								zos.write(buffer, 0, n);
								tracker.addBytes(n, entryPath);
							}
						} finally {
							if (in != null) {
								try {
									in.close();
								} catch (Exception e) {

								}
							}
						}
						zos.closeEntry();
						tracker.finishFile(entryPath);
					}
				}
			} finally {
				try {
					zos.close();
				} catch (Exception e) {

				}
			}
			if (!workTarget.isFile()) {
				throw new IOException("加密压缩失败：没有生成压缩包");
			}
			if (!split && !workTarget.renameTo(destZip)) {
				throw new IOException("无法写入目标压缩包：" + destZip.getAbsolutePath());
			}
			ok = true;
			int volumes = split ? countZipVolumes(destZip) : 1;
			if (options != null) {
				options.volumeCount = volumes;
			}
			r.ok += fileCount;
			if (scanMedia) {
				MediaScan.onCreated(destZip.getAbsolutePath());
			}
			LogDog.op("ARCHIVE-ZIP", "创建加密 ZIP 完成 files=" + fileCount + " volumes=" + volumes + " dest=" + destZip.getAbsolutePath());
		} catch (Throwable t) {
			if (t instanceof IOException) {
				throw (IOException) t;
			}
			throw new IOException("创建加密 ZIP 失败：" + describe(t), t);
		} finally {
			if (!ok) {
				deleteZipVolumes(split ? destZip : workTarget);
			}
		}
	}

	private static CompressionLevel zip4jLevel(int level) {
		if (level <= 0) {
			return CompressionLevel.NO_COMPRESSION;
		}
		if (level <= 1) {
			return CompressionLevel.FASTEST;
		}
		if (level <= 5) {
			return CompressionLevel.FAST;
		}
		if (level <= 6) {
			return CompressionLevel.NORMAL;
		}
		return CompressionLevel.MAXIMUM;
	}

	private static void collectEncryptedEntries(File source, String entryPath, List<File> files, List<String> entryPaths,
	                                            List<Boolean> isDirs) throws IOException {
		if (entryPath == null || entryPath.length() == 0) {
			throw new IOException("压缩条目名为空");
		}
		if (FileOps.isSymlink(source)) {
			return;
		}
		if (source.isDirectory()) {
			File[] children = source.listFiles();
			boolean empty = children == null || children.length == 0;
			if (empty) {
				files.add(source);
				entryPaths.add(entryPath + "/");
				isDirs.add(Boolean.TRUE);
				return;
			}
			for (int i = 0; i < children.length; i++) {
				File child = children[i];
				collectEncryptedEntries(child, entryPath + "/" + child.getName(), files, entryPaths, isDirs);
			}
		} else if (source.isFile()) {
			files.add(source);
			entryPaths.add(entryPath);
			isDirs.add(Boolean.FALSE);
		}
	}

	public static String uniqueInnerName(Index idx, String parentInner, String name) {
		String base = name;
		String ext = "";
		int dot = name.lastIndexOf('.');
		if (dot > 0) {
			base = name.substring(0, dot);
			ext = name.substring(dot);
		}
		String cand = name;
		long i = 1;
		while (idx.byPath.containsKey(joinInner(parentInner, cand))) {
			cand = base + " (" + i + ")" + ext;
			i++;
		}
		return cand;
	}
}