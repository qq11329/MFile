package com.hm.filemanager.base;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;

public class UsageBar extends android.view.View {

	private final Paint trackPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
	private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
	private final RectF rect = new RectF();
	private float fraction = 0f;

	public UsageBar(Context c) {
		super(c);
	}

	public void setColors(int fill, int track) {
		fillPaint.setColor(fill);
		trackPaint.setColor(track);
		invalidate();
	}

	public void setFraction(float f) {
		if (f < 0f) {
			f = 0f;
		}
		if (f > 1f) {
			f = 1f;
		}
		if (fraction != f) {
			fraction = f;
			invalidate();
		}
	}

	@Override
	protected void onDraw(Canvas canvas) {
		super.onDraw(canvas);
		float w = getWidth();
		float h = getHeight();
		if (w <= 0 || h <= 0) {
			return;
		}
		float r = h / 2f;
		rect.set(0, 0, w, h);
		canvas.drawRoundRect(rect, r, r, trackPaint);
		if (fraction > 0f) {
			rect.set(0, 0, Math.max(h, w * fraction), h);
			canvas.drawRoundRect(rect, r, r, fillPaint);
		}
	}
}
