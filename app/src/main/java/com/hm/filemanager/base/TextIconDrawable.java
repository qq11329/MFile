package com.hm.filemanager.base;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;

import java.util.Locale;

public class TextIconDrawable extends Drawable {

	private static final int[] COLORS = new int[26];

	static {
		for (int i = 0; i < 26; i++) {
			float hue = (i * 360f) / 26f;
			COLORS[i] = Color.HSVToColor(new float[]{hue, 0.52f, 0.78f});
		}
	}

	private static final int NEUTRAL = 0xFF78909C;

	private final String label;
	private final int bgColor;
	private final Paint bgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
	private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
	private final RectF rect = new RectF();

	public TextIconDrawable(String ext) {
		String e = ext == null ? "" : ext.trim().toUpperCase(Locale.US);
		if (e.length() > 4) {
			e = e.substring(0, 4);
		}
		if (e.length() == 0) {
			e = "?";
		}
		label = e;
		char c = e.charAt(0);
		if (c >= 'A' && c <= 'Z') {
			bgColor = COLORS[c - 'A'];
		} else {
			bgColor = NEUTRAL;
		}
		bgPaint.setColor(bgColor);
		textPaint.setColor(Color.WHITE);
		textPaint.setTypeface(Typeface.DEFAULT_BOLD);
		textPaint.setTextAlign(Paint.Align.CENTER);
	}

	public static int colorForExtension(String ext) {
		if (ext == null || ext.length() == 0) {
			return NEUTRAL;
		}
		char c = Character.toUpperCase(ext.charAt(0));
		if (c >= 'A' && c <= 'Z') {
			return COLORS[c - 'A'];
		}
		return NEUTRAL;
	}

	@Override
	public void draw(Canvas canvas) {
		Rect b = getBounds();
		int w = b.width();
		int h = b.height();
		if (w <= 0 || h <= 0) {
			return;
		}
		float radius = Math.min(w, h) * 0.24f;
		rect.set(b.left, b.top, b.right, b.bottom);
		canvas.drawRoundRect(rect, radius, radius, bgPaint);
		float maxTextWidth = rect.width() * 0.82f;
		float size = rect.height() * 0.38f;
		textPaint.setTextSize(size);
		float tw = textPaint.measureText(label);
		if (tw > maxTextWidth && tw > 0) {
			size = size * maxTextWidth / tw;
			textPaint.setTextSize(Math.max(size, 1f));
		}
		Paint.FontMetrics fm = textPaint.getFontMetrics();
		float baseline = rect.centerY() - (fm.ascent + fm.descent) / 2f;
		canvas.drawText(label, rect.centerX(), baseline, textPaint);
	}

	@Override
	public void setAlpha(int alpha) {
		bgPaint.setAlpha(alpha);
		textPaint.setAlpha(alpha);
	}

	@Override
	public void setColorFilter(ColorFilter cf) {
		bgPaint.setColorFilter(cf);
		textPaint.setColorFilter(cf);
	}

	@Override
	public int getOpacity() {
		return PixelFormat.TRANSLUCENT;
	}
}
