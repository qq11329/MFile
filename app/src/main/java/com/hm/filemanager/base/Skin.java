package com.hm.filemanager.base;

import android.app.Activity;
import android.content.Context;
import android.graphics.Color;
import android.os.Build;
import android.graphics.drawable.GradientDrawable;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

public class Skin {

	public static final int[] ACCENTS = {
		0xFF1976D2,
		0xFF2E7D32,
		0xFF6A1B9A,
		0xFFE65100,
		0xFF00695C,
		0xFFAD1457
	};

	public static final int[] ACCENT_DARKS = {
		0xFF1565C0,
		0xFF256628,
		0xFF55157B,
		0xFFB84000,
		0xFF00544A,
		0xFF8E1048
	};

	private Skin() {
	}

	public static void applyStatusBar(Activity a) {
		if (a == null) {
			return;
		}
		try {
			a.getWindow().setStatusBarColor(accentDark(a));
			if (Build.VERSION.SDK_INT >= 23) {
				int flags = a.getWindow().getDecorView().getSystemUiVisibility();

				flags &= ~0x00002000;
				a.getWindow().getDecorView().setSystemUiVisibility(flags);
			}
		} catch (Exception e) {
			LogDog.e("Skin.applyStatusBar", e);
		}
	}

	public static int accent(Context c) {
		return ACCENTS[Prefs.accent(c)];
	}

	public static int accentDark(Context c) {
		return ACCENT_DARKS[Prefs.accent(c)];
	}

	public static int bg(Context c) {
		return Prefs.isDark(c) ? 0xFF121212 : 0xFFFFFFFF;
	}

	public static int surface(Context c) {
		return Prefs.isDark(c) ? 0xFF1E1E1E : 0xFFF1F2F4;
	}

	public static int card(Context c) {
		return Prefs.isDark(c) ? 0xFF262626 : 0xFFFFFFFF;
	}

	public static int text(Context c) {
		return Prefs.isDark(c) ? 0xFFE8E8E8 : 0xFF212121;
	}

	public static int textSecondary(Context c) {
		return Prefs.isDark(c) ? 0xFF9E9E9E : 0xFF757575;
	}

	public static int divider(Context c) {
		return Prefs.isDark(c) ? 0xFF2C2C2C : 0xFFE0E0E0;
	}

	public static int onAccent(Context c) {
		return Color.WHITE;
	}

	public static int selectedBg(Context c) {
		int a = accent(c);
		int alpha = Prefs.isDark(c) ? 0x40 : 0x2E;
		return (alpha << 24) | (a & 0x00FFFFFF);
	}

	public static int locateBg(Context c) {
		return Prefs.isDark(c) ? 0x66FFD54F : 0xFFFFF59D;
	}

	public static GradientDrawable roundRect(int color, float radiusDp) {
		GradientDrawable g = new GradientDrawable();
		g.setShape(GradientDrawable.RECTANGLE);
		g.setColor(color);
		g.setCornerRadius(radiusDp);
		return g;
	}

	public static GradientDrawable roundRectStroke(int fill, int strokeColor, int strokeWidthPx, float radiusPx) {
		GradientDrawable g = new GradientDrawable();
		g.setShape(GradientDrawable.RECTANGLE);
		g.setColor(fill);
		g.setStroke(strokeWidthPx, strokeColor);
		g.setCornerRadius(radiusPx);
		return g;
	}

	public static GradientDrawable circle(int fill, int strokeColor, int strokeWidthPx) {
		GradientDrawable g = new GradientDrawable();
		g.setShape(GradientDrawable.OVAL);
		g.setColor(fill);
		if (strokeWidthPx > 0) {
			g.setStroke(strokeWidthPx, strokeColor);
		}
		return g;
	}

	public static void applyRootBg(View root, Context c) {
		if (root != null) {
			root.setBackgroundColor(bg(c));
		}
	}

	public static void textColors(TextView tv, int color) {
		if (tv != null) {
			tv.setTextColor(color);
		}
	}

	public static void setMargins(View v, int l, int t, int r, int b) {
		ViewGroup.LayoutParams lp = v.getLayoutParams();
		if (lp instanceof ViewGroup.MarginLayoutParams) {
			((ViewGroup.MarginLayoutParams) lp).setMargins(l, t, r, b);
			v.setLayoutParams(lp);
		}
	}
}