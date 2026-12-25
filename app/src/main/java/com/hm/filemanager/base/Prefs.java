package com.hm.filemanager.base;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.Configuration;

public class Prefs {

	public static final String KEY_THEME = "theme";
	public static final String KEY_ACCENT = "accent";
	public static final String KEY_LANG = "lang";
	public static final String KEY_RECYCLE = "recycle";
	public static final String KEY_HIDDEN = "hidden";
	public static final String KEY_OPEN_MODE = "open_mode";
	public static final String KEY_THUMB_IMG = "thumb_img";
	public static final String KEY_THUMB_VID = "thumb_vid";
	public static final String KEY_SORT = "sort";
	public static final String KEY_VIEW = "view_mode";
	public static final String KEY_GRID_COLS = "grid_cols";
	public static final String KEY_ICON_SCALE = "icon_scale";
	public static final String KEY_BOOKMARKS = "bookmarks";
	public static final String KEY_MULTI_COPY = "multi_copy";
	public static final String KEY_MULTI_DELETE = "multi_delete";
	public static final String KEY_MULTI_RECYCLE = "multi_recycle";
	public static final String KEY_MEDIA_REFRESH = "media_refresh";
	public static final String KEY_MEDIA_DELETE = "media_delete";
	public static final String KEY_ARCHIVE_EXTRACT_MULTI = "archive_extract_multi";
	public static final String KEY_ARCHIVE_COMPRESS_MULTI = "archive_compress_multi";
	public static final String KEY_AGREEMENT_VERSION = "agreement_version";

	private static final String SP_NAME = "settings";

	private Prefs() {
	}

	private static SharedPreferences sp(Context ctx) {
		return ctx.getApplicationContext().getSharedPreferences(SP_NAME, Context.MODE_PRIVATE);
	}

	public static int theme(Context c) {
		return sp(c).getInt(KEY_THEME, 0);
	}

	public static void setTheme(Context c, int v) {
		sp(c).edit().putInt(KEY_THEME, v).commit();
	}

	public static boolean isDark(Context c) {
		int t = theme(c);
		if (t == 1) {
			return false;
		}
		if (t == 2) {
			return true;
		}
		try {
			int mode = c.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK;
			return mode == Configuration.UI_MODE_NIGHT_YES;
		} catch (Exception e) {
			LogDog.e("Prefs.isDark", e);
			return false;
		}
	}

	public static int accent(Context c) {
		int v = sp(c).getInt(KEY_ACCENT, 0);
		if (v < 0 || v > 7) {
			v = 0;
		}
		return v;
	}

	public static void setAccent(Context c, int v) {
		sp(c).edit().putInt(KEY_ACCENT, v).commit();
	}

	public static String lang(Context c) {
		return sp(c).getString(KEY_LANG, "");
	}

	public static void setLang(Context c, String v) {
		sp(c).edit().putString(KEY_LANG, v == null ? "" : v).commit();
	}

	public static boolean recycle(Context c) {
		return sp(c).getBoolean(KEY_RECYCLE, true);
	}

	public static void setRecycle(Context c, boolean v) {
		sp(c).edit().putBoolean(KEY_RECYCLE, v).commit();
	}

	public static boolean hidden(Context c) {
		return sp(c).getBoolean(KEY_HIDDEN, true);
	}

	public static void setHidden(Context c, boolean v) {
		sp(c).edit().putBoolean(KEY_HIDDEN, v).commit();
	}

	public static int openMode(Context c) {
		int v = sp(c).getInt(KEY_OPEN_MODE, 0);
		if (v < 0 || v > 2) {
			v = 0;
		}
		return v;
	}

	public static void setOpenMode(Context c, int v) {
		sp(c).edit().putInt(KEY_OPEN_MODE, v).commit();
	}

	public static boolean thumbImg(Context c) {
		return sp(c).getBoolean(KEY_THUMB_IMG, true);
	}

	public static void setThumbImg(Context c, boolean v) {
		sp(c).edit().putBoolean(KEY_THUMB_IMG, v).commit();
	}

	public static boolean thumbVid(Context c) {
		return sp(c).getBoolean(KEY_THUMB_VID, true);
	}

	public static void setThumbVid(Context c, boolean v) {
		sp(c).edit().putBoolean(KEY_THUMB_VID, v).commit();
	}

	public static int viewMode(Context c) {
		int v = sp(c).getInt(KEY_VIEW, 0);
		if (v < 0 || v > 2) {
			v = 0;
		}
		return v;
	}

	public static void setViewMode(Context c, int v) {
		if (v < 0 || v > 2) {
			v = 0;
		}
		sp(c).edit().putInt(KEY_VIEW, v).commit();
	}

	public static int gridCols(Context c) {
		int v = sp(c).getInt(KEY_GRID_COLS, 0);
		if (v != 0 && (v < 2 || v > 5)) {
			v = 0;
		}
		return v;
	}

	public static void setGridCols(Context c, int v) {
		if (v != 0 && (v < 2 || v > 5)) {
			v = 0;
		}
		sp(c).edit().putInt(KEY_GRID_COLS, v).commit();
	}

	public static float iconScale(Context c) {
		float v = sp(c).getFloat(KEY_ICON_SCALE, 0.8f);
		if (Float.isNaN(v) || v < 0.4f || v > 1.0f) {
			v = 0.8f;
		}
		return v;
	}

	public static void setIconScale(Context c, float v) {
		if (Float.isNaN(v) || v < 0.4f || v > 1.0f) {
			v = 0.8f;
		}
		sp(c).edit().putFloat(KEY_ICON_SCALE, v).commit();
	}
	public static int sort(Context c) {
		int v = sp(c).getInt(KEY_SORT, 0);
		if (v < 0 || v > 7) {
			v = 0;
		}
		return v;
	}

	public static void setSort(Context c, int v) {
		sp(c).edit().putInt(KEY_SORT, v).commit();
	}

	public static boolean hasBookmarksKey(Context c) {
		return sp(c).contains(KEY_BOOKMARKS);
	}

	public static String bookmarksRaw(Context c) {
		return sp(c).getString(KEY_BOOKMARKS, "");
	}

	public static void setBookmarksRaw(Context c, String v) {
		sp(c).edit().putString(KEY_BOOKMARKS, v == null ? "" : v).commit();
	}

	public static boolean multiCopy(Context c) {
		return sp(c).getBoolean(KEY_MULTI_COPY, true);
	}

	public static void setMultiCopy(Context c, boolean v) {
		sp(c).edit().putBoolean(KEY_MULTI_COPY, v).commit();
	}

	public static boolean multiDelete(Context c) {
		return sp(c).getBoolean(KEY_MULTI_DELETE, true);
	}

	public static void setMultiDelete(Context c, boolean v) {
		sp(c).edit().putBoolean(KEY_MULTI_DELETE, v).commit();
	}

	public static boolean multiRecycle(Context c) {
		return sp(c).getBoolean(KEY_MULTI_RECYCLE, false);
	}

	public static void setMultiRecycle(Context c, boolean v) {
		sp(c).edit().putBoolean(KEY_MULTI_RECYCLE, v).commit();
	}

	public static boolean mediaRefresh(Context c) {
		return sp(c).getBoolean(KEY_MEDIA_REFRESH, true);
	}

	public static void setMediaRefresh(Context c, boolean v) {
		sp(c).edit().putBoolean(KEY_MEDIA_REFRESH, v).commit();
	}

	public static boolean mediaDelete(Context c) {
		return sp(c).getBoolean(KEY_MEDIA_DELETE, false);
	}

	public static void setMediaDelete(Context c, boolean v) {
		sp(c).edit().putBoolean(KEY_MEDIA_DELETE, v).commit();
	}

	public static boolean extractMulti(Context c) {
		return sp(c).getBoolean(KEY_ARCHIVE_EXTRACT_MULTI, true);
	}

	public static void setExtractMulti(Context c, boolean v) {
		sp(c).edit().putBoolean(KEY_ARCHIVE_EXTRACT_MULTI, v).commit();
	}

	public static boolean compressMulti(Context c) {
		return sp(c).getBoolean(KEY_ARCHIVE_COMPRESS_MULTI, true);
	}

	public static void setCompressMulti(Context c, boolean v) {
		sp(c).edit().putBoolean(KEY_ARCHIVE_COMPRESS_MULTI, v).commit();
	}

	public static String agreementVersion(Context c) {
		String v = sp(c).getString(KEY_AGREEMENT_VERSION, "");
		return v == null ? "" : v;
	}

	public static void setAgreementVersion(Context c, String v) {
		sp(c).edit().putString(KEY_AGREEMENT_VERSION, v == null ? "" : v).commit();
	}
}
