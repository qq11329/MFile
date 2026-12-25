package com.hm.filemanager.base;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;

import java.io.File;
import java.io.FileNotFoundException;

public class FileProvider extends ContentProvider {

	public static final String AUTHORITY = "com.hm.filemanager.provider";
	private static final String[] DEFAULT_COLUMNS = {
		"_data", OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE, "mime_type"
	};

	public static Uri uriFor(String path) {
		return Uri.parse("content://" + AUTHORITY + "/files" + Uri.encode(path, "/"));
	}

	@Override
	public boolean onCreate() {
		return true;
	}

	private boolean isAllowed(String path) {
		try {
			String cp = new File(path).getCanonicalPath();
			if (cp.startsWith("/storage/")) {
				return true;
			}
			Context ctx = getContext();
			if (ctx != null) {
				String files = ctx.getFilesDir().getCanonicalPath();
				if (cp.equals(files) || cp.startsWith(files + "/")) {
					return true;
				}
				File[] ext = ctx.getExternalFilesDirs(null);
				if (ext != null) {
					for (int i = 0; i < ext.length; i++) {
						if (ext[i] == null) {
							continue;
						}
						String c = ext[i].getCanonicalPath();
						if (cp.equals(c) || cp.startsWith(c + "/")) {
							return true;
						}
					}
				}
			}
			return false;
		} catch (Exception e) {
			LogDog.e("FileProvider.isAllowed", e);
			return false;
		}
	}

	private String pathFromUri(Uri uri) {
		if (uri == null) {
			return null;
		}
		String p = uri.getPath();
		if (p == null || !p.startsWith("/files/")) {
			return null;
		}
		String path = p.substring(6);
		if (!isAllowed(path)) {
			LogDog.op("PROVIDER", "拒绝访问 " + path);
			return null;
		}
		return path;
	}

	@Override
	public String getType(Uri uri) {
		String path = pathFromUri(uri);
		if (path == null) {
			return null;
		}
		return Codes.mimeOf(path);
	}

	@Override
	public Cursor query(Uri uri, String[] projection, String selection, String[] selectionArgs, String sortOrder) {
		String path = pathFromUri(uri);
		if (path == null) {
			return null;
		}
		File f = new File(path);
		if (!f.exists()) {
			return null;
		}
		String[] cols = projection == null ? DEFAULT_COLUMNS : projection;
		MatrixCursor mc = new MatrixCursor(cols, 1);
		Object[] row = new Object[cols.length];
		for (int i = 0; i < cols.length; i++) {
			String c = cols[i];
			if ("_data".equals(c)) {
				row[i] = f.getAbsolutePath();
			} else if (OpenableColumns.DISPLAY_NAME.equals(c)) {
				row[i] = f.getName();
			} else if (OpenableColumns.SIZE.equals(c)) {
				row[i] = f.length();
			} else if ("mime_type".equals(c)) {
				row[i] = Codes.mimeOf(path);
			} else {
				row[i] = null;
			}
		}
		mc.addRow(row);
		return mc;
	}

	@Override
	public ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException {
		String path = pathFromUri(uri);
		if (path == null) {
			throw new FileNotFoundException("不允许访问: " + uri);
		}
		File f = new File(path);
		if (!f.exists() || f.isDirectory()) {
			throw new FileNotFoundException("文件不存在: " + path);
		}
		try {
			return ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_ONLY);
		} catch (Exception e) {
			LogDog.e("FileProvider.openFile", e);
			throw new FileNotFoundException(e.toString());
		}
	}

	@Override
	public Uri insert(Uri uri, ContentValues values) {
		LogDog.log("FileProvider 拒绝 insert: " + uri);
		return null;
	}

	@Override
	public int delete(Uri uri, String selection, String[] selectionArgs) {
		LogDog.log("FileProvider 拒绝 delete: " + uri);
		return 0;
	}

	@Override
	public int update(Uri uri, ContentValues values, String selection, String[] selectionArgs) {
		LogDog.log("FileProvider 拒绝 update: " + uri);
		return 0;
	}
}