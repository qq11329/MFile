package com.hm.filemanager.base;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Path;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.widget.ImageView;

public class RoundedImageView extends ImageView {

	private final Path clipPath = new Path();
	private final RectF clipRect = new RectF();

	public RoundedImageView(Context c) {
		super(c);
	}

	public RoundedImageView(Context c, AttributeSet a) {
		super(c, a);
	}

	public RoundedImageView(Context c, AttributeSet a, int defStyle) {
		super(c, a, defStyle);
	}

	@Override
	protected void onDraw(Canvas canvas) {
		int pl = getPaddingLeft();
		int pt = getPaddingTop();
		int pr = getPaddingRight();
		int pb = getPaddingBottom();
		float l = pl;
		float t = pt;
		float r = getWidth() - pr;
		float b = getHeight() - pb;
		if (r <= l || b <= t) {
			super.onDraw(canvas);
			return;
		}
		clipPath.reset();
		clipRect.set(l, t, r, b);
		float rad = Math.min(r - l, b - t) * 0.24f;
		clipPath.addRoundRect(clipRect, rad, rad, Path.Direction.CW);
		int save = canvas.save();
		canvas.clipPath(clipPath);
		super.onDraw(canvas);
		canvas.restoreToCount(save);
	}
}
