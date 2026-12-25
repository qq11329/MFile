package com.hm.filemanager.base;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;

public class TypeIconDrawable extends Drawable {

	private final int type;
	private final int bgColor;
	private final int intrinsic;
	private final float glyphScale;
	private final Paint bgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
	private final Paint whitePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
	private final Paint cutPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
	private final RectF rect = new RectF();
	private final Path path = new Path();

	public TypeIconDrawable(Context ctx, int type, int color) {
		this(ctx, type, color, Prefs.iconScale(ctx));
	}

	public TypeIconDrawable(Context ctx, int type, int color, float glyphScale) {
		this.type = type;
		this.bgColor = color;
		this.intrinsic = Codes.dp(ctx, 48);
		if (Float.isNaN(glyphScale) || glyphScale < 0.4f || glyphScale > 1.0f) {
			glyphScale = 0.8f;
		}
		this.glyphScale = glyphScale;
		bgPaint.setColor(color);
		bgPaint.setStyle(Paint.Style.FILL);
		whitePaint.setColor(Color.WHITE);
		whitePaint.setStyle(Paint.Style.FILL);
		whitePaint.setStrokeJoin(Paint.Join.ROUND);
		whitePaint.setStrokeCap(Paint.Cap.ROUND);
		cutPaint.setColor(color);
		cutPaint.setStyle(Paint.Style.FILL);
		cutPaint.setStrokeJoin(Paint.Join.ROUND);
		cutPaint.setStrokeCap(Paint.Cap.ROUND);
	}

	@Override
	public int getIntrinsicWidth() {
		return intrinsic;
	}

	@Override
	public int getIntrinsicHeight() {
		return intrinsic;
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

		float gs = Math.min(w, h) * glyphScale;
		float ox = b.left + (w - gs) / 2f;
		float oy = b.top + (h - gs) / 2f;
		canvas.save();
		canvas.translate(ox, oy);
		canvas.scale(gs / 100f, gs / 100f);
		drawGlyph(canvas);
		canvas.restore();
	}

	private void drawGlyph(Canvas c) {
		switch (type) {
			case FileItem.TYPE_DIR:
				path.reset();
				path.moveTo(14, 26);
				path.quadTo(14, 19, 20, 19);
				path.lineTo(40, 19);
				path.lineTo(48, 28);
				path.lineTo(79, 28);
				path.quadTo(86, 28, 86, 35);
				path.lineTo(86, 76);
				path.quadTo(86, 83, 79, 83);
				path.lineTo(20, 83);
				path.quadTo(14, 83, 14, 76);
				path.close();
				c.drawPath(path, whitePaint);
				break;
			case FileItem.TYPE_IMAGE:
				fillRound(c, 10, 16, 90, 84, 13, whitePaint);
				c.drawCircle(34, 38, 9, cutPaint);
				path.reset();
				path.moveTo(16, 76);
				path.lineTo(37, 52);
				path.lineTo(52, 67);
				path.lineTo(62, 57);
				path.lineTo(84, 76);
				path.close();
				c.drawPath(path, cutPaint);
				break;
			case FileItem.TYPE_VIDEO:
				whitePaint.setStyle(Paint.Style.STROKE);
				whitePaint.setStrokeWidth(8);
				c.drawCircle(50, 50, 38, whitePaint);
				whitePaint.setStyle(Paint.Style.FILL);
				path.reset();
				path.moveTo(42, 32);
				path.lineTo(42, 68);
				path.lineTo(70, 50);
				path.close();
				c.drawPath(path, whitePaint);
				break;
			case FileItem.TYPE_AUDIO:
				c.drawCircle(28, 74, 12, whitePaint);
				c.drawCircle(64, 66, 12, whitePaint);
				rect.set(36, 24, 44, 74);
				c.drawRect(rect, whitePaint);
				rect.set(72, 16, 80, 66);
				c.drawRect(rect, whitePaint);
				path.reset();
				path.moveTo(36, 24);
				path.lineTo(80, 16);
				path.lineTo(80, 31);
				path.lineTo(36, 39);
				path.close();
				c.drawPath(path, whitePaint);
				break;
			case FileItem.TYPE_PDF:
				fillRound(c, 14, 14, 86, 86, 18, whitePaint);
				cutPaint.setTextAlign(Paint.Align.CENTER);
				cutPaint.setTypeface(Typeface.DEFAULT_BOLD);
				cutPaint.setTextSize(23);
				c.drawText("PDF", 50, 58, cutPaint);
				strokeLine(c, cutPaint, 35, 71, 65, 71, 6);
				resetText(cutPaint);
				break;
			case FileItem.TYPE_DOC:
				fillRound(c, 16, 10, 84, 90, 16, whitePaint);
				rect.set(32, 26, 68, 34);
				c.drawRect(rect, cutPaint);
				path.reset();
				path.moveTo(28, 44);
				path.lineTo(38, 72);
				path.lineTo(50, 52);
				path.lineTo(62, 72);
				path.lineTo(72, 44);
				strokePath(c, cutPaint, 10, path);
				strokeLine(c, cutPaint, 34, 79, 66, 79, 7);
				break;
			case FileItem.TYPE_SHEET:
				fillRound(c, 16, 10, 84, 90, 16, whitePaint);
				path.reset();
				path.moveTo(30, 28);
				path.lineTo(70, 72);
				path.moveTo(70, 28);
				path.lineTo(30, 72);
				strokePath(c, cutPaint, 11, path);
				strokeLine(c, cutPaint, 32, 78, 68, 78, 7);
				break;
			case FileItem.TYPE_SLIDE:
				fillRound(c, 16, 10, 84, 90, 16, whitePaint);
				path.reset();
				path.moveTo(34, 24);
				path.lineTo(54, 24);
				path.cubicTo(65, 24, 72, 31, 72, 40);
				path.cubicTo(72, 49, 65, 56, 54, 56);
				path.lineTo(45, 56);
				path.lineTo(45, 78);
				path.lineTo(34, 78);
				path.close();
				c.drawPath(path, cutPaint);
				path.reset();
				path.moveTo(45, 34);
				path.lineTo(45, 46);
				path.lineTo(53, 46);
				path.cubicTo(58, 46, 61, 44, 61, 40);
				path.cubicTo(61, 36, 58, 34, 53, 34);
				path.close();
				c.drawPath(path, whitePaint);
				break;
			case FileItem.TYPE_WEB:
				whitePaint.setStyle(Paint.Style.STROKE);
				whitePaint.setStrokeWidth(8);
				c.drawCircle(50, 50, 38, whitePaint);
				strokeOval(c, whitePaint, 33, 12, 67, 88, 7);
				strokeLine(c, whitePaint, 15, 50, 85, 50, 7);
				strokeLine(c, whitePaint, 20, 32, 80, 32, 7);
				strokeLine(c, whitePaint, 20, 68, 80, 68, 7);
				whitePaint.setStyle(Paint.Style.FILL);
				break;
			case FileItem.TYPE_CODE:
				path.reset();
				path.moveTo(34, 30);
				path.lineTo(14, 50);
				path.lineTo(34, 70);
				path.moveTo(66, 30);
				path.lineTo(86, 50);
				path.lineTo(66, 70);
				path.moveTo(56, 24);
				path.lineTo(44, 76);
				strokePath(c, whitePaint, 9, path);
				break;
			case FileItem.TYPE_TEXT:
				fillRound(c, 16, 12, 84, 88, 16, whitePaint);
				path.reset();
				path.moveTo(30, 28);
				path.lineTo(70, 28);
				path.lineTo(70, 38);
				path.lineTo(56, 38);
				path.lineTo(56, 72);
				path.lineTo(44, 72);
				path.lineTo(44, 38);
				path.lineTo(30, 38);
				path.close();
				c.drawPath(path, cutPaint);
				break;
			case FileItem.TYPE_ARCHIVE:
				fillRound(c, 18, 14, 82, 31, 7, whitePaint);
				fillRound(c, 18, 41, 82, 58, 7, whitePaint);
				fillRound(c, 18, 68, 82, 85, 7, whitePaint);
				rect.set(33, 12, 45, 88);
				c.drawRect(rect, cutPaint);
				fillRound(c, 25, 36, 53, 64, 9, cutPaint);
				fillRound(c, 29, 40, 49, 60, 6, whitePaint);
				fillRound(c, 35, 46, 43, 54, 2, cutPaint);
				break;
			case FileItem.TYPE_APK:
				path.reset();
				path.moveTo(24, 46);
				path.quadTo(24, 24, 50, 24);
				path.quadTo(76, 24, 76, 46);
				path.lineTo(76, 65);
				path.quadTo(76, 74, 67, 74);
				path.lineTo(33, 74);
				path.quadTo(24, 74, 24, 65);
				path.close();
				c.drawPath(path, whitePaint);
				strokeLine(c, whitePaint, 37, 34, 26, 19, 8);
				strokeLine(c, whitePaint, 63, 34, 74, 19, 8);
				c.drawCircle(38, 48, 5, cutPaint);
				c.drawCircle(62, 48, 5, cutPaint);
				break;
			case FileItem.TYPE_FONT:
				fillRound(c, 12, 18, 88, 82, 16, whitePaint);
				cutPaint.setTextAlign(Paint.Align.CENTER);
				cutPaint.setTypeface(Typeface.DEFAULT_BOLD);
				cutPaint.setTextSize(38);
				c.drawText("Aa", 50, 62, cutPaint);
				resetText(cutPaint);
				break;
			case FileItem.TYPE_BOOK:
				path.reset();
				path.moveTo(10, 26);
				path.quadTo(30, 18, 48, 28);
				path.lineTo(48, 78);
				path.quadTo(30, 68, 10, 74);
				path.close();
				c.drawPath(path, whitePaint);
				path.reset();
				path.moveTo(90, 26);
				path.quadTo(70, 18, 52, 28);
				path.lineTo(52, 78);
				path.quadTo(70, 68, 90, 74);
				path.close();
				c.drawPath(path, whitePaint);
				break;
			default:
				path.reset();
				path.moveTo(24, 8);
				path.lineTo(64, 8);
				path.lineTo(82, 26);
				path.lineTo(82, 88);
				path.quadTo(82, 92, 78, 92);
				path.lineTo(24, 92);
				path.quadTo(20, 92, 20, 88);
				path.lineTo(20, 12);
				path.quadTo(20, 8, 24, 8);
				path.close();
				c.drawPath(path, whitePaint);
				path.reset();
				path.moveTo(64, 8);
				path.lineTo(82, 26);
				path.lineTo(64, 26);
				path.close();
				c.drawPath(path, cutPaint);
				break;
		}
	}

	private void fillRound(Canvas c, float l, float t, float r, float b, float rad, Paint p) {
		rect.set(l, t, r, b);
		c.drawRoundRect(rect, rad, rad, p);
	}

	private void strokePath(Canvas c, Paint p, float width, Path path) {
		p.setStyle(Paint.Style.STROKE);
		p.setStrokeWidth(width);
		p.setStrokeCap(Paint.Cap.ROUND);
		p.setStrokeJoin(Paint.Join.ROUND);
		c.drawPath(path, p);
		p.setStyle(Paint.Style.FILL);
	}

	private void strokeLine(Canvas c, Paint p, float x1, float y1, float x2, float y2, float width) {
		p.setStyle(Paint.Style.STROKE);
		p.setStrokeWidth(width);
		p.setStrokeCap(Paint.Cap.ROUND);
		c.drawLine(x1, y1, x2, y2, p);
		p.setStyle(Paint.Style.FILL);
	}

	private void strokeOval(Canvas c, Paint p, float l, float t, float r, float b, float width) {
		p.setStyle(Paint.Style.STROKE);
		p.setStrokeWidth(width);
		rect.set(l, t, r, b);
		c.drawOval(rect, p);
		p.setStyle(Paint.Style.FILL);
	}

	private void resetText(Paint p) {
		p.setTextAlign(Paint.Align.LEFT);
		p.setTypeface(null);
	}

	@Override
	public void setAlpha(int alpha) {
		bgPaint.setAlpha(alpha);
		whitePaint.setAlpha(alpha);
		cutPaint.setAlpha(alpha);
	}

	@Override
	public void setColorFilter(ColorFilter cf) {
		bgPaint.setColorFilter(cf);
		whitePaint.setColorFilter(cf);
		cutPaint.setColorFilter(cf);
	}

	@Override
	public int getOpacity() {
		return PixelFormat.TRANSLUCENT;
	}
}