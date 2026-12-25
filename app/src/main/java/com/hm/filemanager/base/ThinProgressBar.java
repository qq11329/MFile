package com.hm.filemanager.base;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.os.SystemClock;
import android.util.AttributeSet;
import android.view.View;

public class ThinProgressBar extends View implements Runnable {

	private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
	private boolean active = false;
	private int color = 0xFF1E88E5;

	public ThinProgressBar(Context c) {
		super(c);
		init();
	}

	public ThinProgressBar(Context c, AttributeSet a) {
		super(c, a);
		init();
	}

	private void init() {
		paint.setStyle(Paint.Style.FILL);
		setVisibility(INVISIBLE);
	}

	public void setColor(int c) {
		color = c;
		invalidate();
	}

	public void setActive(boolean on) {
		if (active == on) {
			return;
		}
		active = on;
		removeCallbacks(this);
		if (active) {
			setVisibility(VISIBLE);
			postOnAnimation(this);
		} else {
			setVisibility(INVISIBLE);
			invalidate();
		}
	}

	public boolean isActive() {
		return active;
	}

	@Override
	public void run() {
		if (!active) {
			return;
		}
		invalidate();
		postOnAnimation(this);
	}

	@Override
	protected void onDraw(Canvas canvas) {
		super.onDraw(canvas);
		int w = getWidth();
		int h = getHeight();
		if (!active || w <= 0 || h <= 0) {
			return;
		}
		float barW = Math.max(w * 0.28f, Codes.dp(getContext(), 48));
		float phase = (SystemClock.uptimeMillis() % 1100L) / 1100f;
		float left = -barW + phase * (w + barW);
		paint.setColor(Color.argb(40, Color.red(color), Color.green(color), Color.blue(color)));
		canvas.drawRect(0, 0, w, h, paint);
		paint.setColor(color);
		canvas.drawRect(left, 0, left + barW, h, paint);
	}

	@Override
	protected void onDetachedFromWindow() {
		super.onDetachedFromWindow();
		removeCallbacks(this);
	}

	@Override
	protected void onAttachedToWindow() {
		super.onAttachedToWindow();
		if (active) {
			postOnAnimation(this);
		}
	}
}
