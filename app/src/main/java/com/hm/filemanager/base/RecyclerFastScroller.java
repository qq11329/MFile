package com.hm.filemanager.base;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.MotionEvent;
import android.view.View;

import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

public class RecyclerFastScroller extends View {

	private static final int HIDE_DELAY = 700;
	private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
	private final RectF rect = new RectF();
	private RecyclerView rv;
	private LinearLayoutManager lm;
	private float thumbTop = 0f;
	private float thumbH = 0f;
	private boolean dragging = false;
	private int scrollState = RecyclerView.SCROLL_STATE_IDLE;
	private final int quickThreshold;
	private float dragRatio = 0f;
	private final int thumbW;
	private final int hitW;
	private final int minThumbH;
	private final Runnable hideTask = new Runnable() {
		@Override
		public void run() {
			if (!dragging) {
				animate().alpha(0f).setDuration(180).start();
			}
		}
	};

	public RecyclerFastScroller(Context ctx) {
		super(ctx);
		thumbW = Math.max(2, Codes.dp(ctx, 4));
		hitW = Codes.dp(ctx, 24);
		minThumbH = Codes.dp(ctx, 40);
		quickThreshold = Math.max(6, Codes.dp(ctx, 8));
		paint.setColor((0xD0 << 24) | (Skin.accent(ctx) & 0x00FFFFFF));
		setAlpha(0f);
		setFocusable(false);
		setClickable(false);
	}

	public void bindLayoutManager(LinearLayoutManager layoutManager) {
		lm = layoutManager;
		refresh();
	}

	public void attach(RecyclerView recycler, LinearLayoutManager layoutManager) {
		rv = recycler;
		lm = layoutManager;
		rv.addOnScrollListener(new RecyclerView.OnScrollListener() {
			@Override
			public void onScrolled(RecyclerView recyclerView, int dx, int dy) {

				if (!dragging && (Math.abs(dy) >= quickThreshold || scrollState == RecyclerView.SCROLL_STATE_SETTLING)) {
					showAndPoke();
				}
				updateGeometry();
				invalidate();
			}

			@Override
			public void onScrollStateChanged(RecyclerView recyclerView, int newState) {
				scrollState = newState;
				if (newState == RecyclerView.SCROLL_STATE_SETTLING) {
					showAndPoke();
				} else if (newState == RecyclerView.SCROLL_STATE_IDLE && !dragging) {
					removeCallbacks(hideTask);
					postDelayed(hideTask, HIDE_DELAY);
				}
			}
		});
		post(new Runnable() {
			@Override
			public void run() {
				updateGeometry();
				invalidate();
			}
		});
	}

	private void showAndPoke() {
		removeCallbacks(hideTask);
		if (getAlpha() < 0.99f) {
			animate().cancel();
			setAlpha(1f);
		}
		postDelayed(hideTask, HIDE_DELAY);
	}

	public void refresh() {
		post(new Runnable() {
			@Override
			public void run() {
				updateGeometry();
				invalidate();
			}
		});
	}

	@Override
	protected void onSizeChanged(int w, int h, int oldw, int oldh) {
		super.onSizeChanged(w, h, oldw, oldh);
		updateGeometry();
	}

	private void updateGeometry() {
		if (rv == null) {
			return;
		}
		int h = getHeight();
		int range = rv.computeVerticalScrollRange();
		int extent = rv.computeVerticalScrollExtent();
		if (h <= 0 || range <= extent || extent <= 0) {
			thumbH = 0f;
			return;
		}
		thumbH = Math.max(minThumbH, (h * (float) extent) / range);
		thumbH = Math.min(thumbH, h);
		if (dragging) {
			thumbTop = dragRatio * (h - thumbH);
			return;
		}
		int offset = rv.computeVerticalScrollOffset();
		int scrollable = Math.max(1, range - extent);
		float ratio = Math.max(0f, Math.min(1f, offset / (float) scrollable));
		thumbTop = ratio * (h - thumbH);
	}

	@Override
	protected void onDraw(Canvas canvas) {
		super.onDraw(canvas);
		if (thumbH <= 0f) {
			return;
		}
		float right = getWidth() - Codes.dp(getContext(), 3);
		float left = right - thumbW;
		float radius = thumbW / 2f;
		rect.set(left, thumbTop, right, thumbTop + thumbH);
		canvas.drawRoundRect(rect, radius, radius, paint);
	}

	@Override
	public boolean onTouchEvent(MotionEvent ev) {
		if (getAlpha() < 0.05f || rv == null || thumbH <= 0f) {
			return false;
		}
		int h = getHeight();
		float x = ev.getX();
		float y = ev.getY();
		switch (ev.getActionMasked()) {
			case MotionEvent.ACTION_DOWN:
				if (x < getWidth() - hitW) {
					return false;
				}
				if (y < thumbTop - hitW || y > thumbTop + thumbH + hitW) {
					return false;
				}
				dragging = true;
				removeCallbacks(hideTask);
				animate().cancel();
				setAlpha(1f);
				getParent().requestDisallowInterceptTouchEvent(true);
				dragTo(y);
				return true;
			case MotionEvent.ACTION_MOVE:
				if (dragging) {
					dragTo(y);
					return true;
				}
				return false;
			case MotionEvent.ACTION_UP:
			case MotionEvent.ACTION_CANCEL:
				if (dragging) {
					dragging = false;
					getParent().requestDisallowInterceptTouchEvent(false);
					postDelayed(hideTask, HIDE_DELAY);
					return true;
				}
				return false;
			default:
				return dragging;
		}
	}

	private void dragTo(float y) {
		int h = getHeight();
		if (h <= thumbH || lm == null || rv == null || rv.getAdapter() == null) {
			return;
		}
		float ratio = (y - thumbH / 2f) / (h - thumbH);
		if (ratio < 0f) {
			ratio = 0f;
		} else if (ratio > 1f) {
			ratio = 1f;
		}
		dragRatio = ratio;
		thumbTop = ratio * (h - thumbH);
		int count = rv.getAdapter().getItemCount();
		if (count > 0) {
			int pos = Math.round(ratio * (count - 1));
			lm.scrollToPositionWithOffset(pos, 0);
		}
		invalidate();
	}

	@Override
	protected void onDetachedFromWindow() {
		super.onDetachedFromWindow();
		removeCallbacks(hideTask);
	}
}
