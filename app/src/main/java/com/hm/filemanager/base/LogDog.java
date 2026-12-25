package com.hm.filemanager.base;

import android.content.Context;

import java.io.File;
import java.io.FileOutputStream;
import java.io.RandomAccessFile;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

public class LogDog {

	private static final Object LOCK = new Object();
	private static final long MAX_BYTES = 100L * 1024 * 1024;

	private static File logDir;
	private static File logFile;
	private static final SimpleDateFormat TIME_FMT =
		new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US);

	private LogDog() {
	}

	public static void init(Context ctx) {
		synchronized (LOCK) {
			try {
				logDir = new File(ctx.getFilesDir(), "logs");
				if (!logDir.exists()) {
					logDir.mkdirs();
				}
				logFile = new File(logDir, "fileops.log");
				if (logFile.length() > MAX_BYTES) {
					trimLocked();
				}
			} catch (Throwable t) {
				t.printStackTrace();
			}
		}
	}

	public static void log(String msg) {
		write(msg);
	}

	public static void op(String op, String detail) {
		write("[" + op + "] " + detail);
	}

	public static void e(String tag, Throwable t) {
		StringBuilder sb = new StringBuilder();
		sb.append("[").append(tag).append("] ");
		sb.append(t == null ? "null" : t.toString());
		if (t != null) {
			try {
				java.io.StringWriter sw = new java.io.StringWriter();
				java.io.PrintWriter pw = new java.io.PrintWriter(sw);
				t.printStackTrace(pw);
				pw.flush();
				sb.append("\n").append(sw.toString());
			} catch (Throwable t2) {
				t2.printStackTrace();
			}
		}
		write(sb.toString());
	}

	private static void write(String raw) {
		synchronized (LOCK) {
			if (logFile == null) {
				return;
			}
			try {
				if (logFile.length() > MAX_BYTES) {
					trimLocked();
				}
				FileOutputStream fos = new FileOutputStream(logFile, true);
				try {
					String line = TIME_FMT.format(new Date()) + "  " + raw + "\n";
					fos.write(line.getBytes("UTF-8"));
					fos.flush();
				} finally {
					fos.close();
				}
			} catch (Throwable t) {
				t.printStackTrace();
			}
		}
	}

	private static void trimLocked() {
		try {
			long len = logFile.length();
			if (len <= MAX_BYTES) {
				return;
			}
			long keep = MAX_BYTES / 2;
			RandomAccessFile raf = new RandomAccessFile(logFile, "rw");
			try {
				long begin = len - keep;
				if (begin < 0) {
					begin = 0;
				}
				byte[] buf = new byte[64 * 1024];

				long start = begin;
				boolean foundLine = false;
				while (start < len) {
					int want = (int) Math.min(buf.length, len - start);
					raf.seek(start);
					raf.readFully(buf, 0, want);
					int idx = -1;
					for (int i = 0; i < want; i++) {
						if (buf[i] == '\n') {
							idx = i;
							break;
						}
					}
					if (idx >= 0) {
						start += idx + 1;
						foundLine = true;
						break;
					}
					start += want;
				}
				if (!foundLine) {
					start = len;
				}

				long readPos = start;
				long writePos = 0;
				while (readPos < len) {
					int want = (int) Math.min(buf.length, len - readPos);
					raf.seek(readPos);
					raf.readFully(buf, 0, want);
					raf.seek(writePos);
					raf.write(buf, 0, want);
					readPos += want;
					writePos += want;
				}
				raf.setLength(writePos);
				raf.getFD().sync();
			} finally {
				raf.close();
			}
		} catch (Throwable t) {
			t.printStackTrace();
		}
	}

	public static String readTail(int maxBytes) {
		synchronized (LOCK) {
			if (logFile == null || !logFile.exists()) {
				return "";
			}
			try {
				RandomAccessFile raf = new RandomAccessFile(logFile, "r");
				try {
					long len = raf.length();
					int toRead = (int) Math.min(len, maxBytes);
					long begin = len - toRead;
					byte[] buf = new byte[toRead];
					raf.seek(begin);
					raf.readFully(buf);
					if (begin > 0) {
						int nl = 0;
						while (nl < buf.length && buf[nl] != '\n') {
							nl++;
						}
						if (nl < buf.length) {
							nl++;
						}
						return new String(buf, nl, buf.length - nl, "UTF-8");
					}
					return new String(buf, "UTF-8");
				} finally {
					raf.close();
				}
			} catch (Throwable t) {
				t.printStackTrace();
				return "";
			}
		}
	}

	public static String getLogPath() {
		return logFile == null ? "" : logFile.getAbsolutePath();
	}

	public static boolean clear() {
		synchronized (LOCK) {
			if (logFile == null) {
				return false;
			}
			try {
				FileOutputStream fos = new FileOutputStream(logFile, false);
				fos.close();
				return true;
			} catch (Throwable t) {
				e("LogDog.clear", t);
				return false;
			}
		}
	}
}