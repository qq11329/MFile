package com.hm.filemanager.base;

import android.app.Activity;
import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.os.Looper;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.WeakHashMap;

public final class InAppToast {

	private static final long DURATION_MS = 2000L;
	private static final WeakHashMap<Activity, FrameLayout> HOSTS = new WeakHashMap<Activity, FrameLayout>();
	private static final WeakHashMap<Activity, LinearLayout> LISTS = new WeakHashMap<Activity, LinearLayout>();
	private static final WeakHashMap<Activity, Integer> EXTRA_BOTTOM = new WeakHashMap<Activity, Integer>();

	private InAppToast() {
	}

	public static void show(final Activity activity, final String message) {
		if (activity == null || message == null) {
			return;
		}
		if (Looper.myLooper() != Looper.getMainLooper()) {
			activity.runOnUiThread(new Runnable() {
				@Override
				public void run() {
					showOnUi(activity, message);
				}
			});
			return;
		}
		showOnUi(activity, message);
	}

	private static void showOnUi(Activity activity, String message) {
		try {
			if (activity.isFinishing() || activity.isDestroyed()) {
				return;
			}
			ViewGroup content = (ViewGroup) activity.findViewById(android.R.id.content);
			if (content == null) {
				return;
			}
			FrameLayout host = HOSTS.get(activity);
			LinearLayout list = LISTS.get(activity);
			if (host == null || list == null || host.getParent() == null) {
				host = new FrameLayout(activity);
				host.setClickable(false);
				host.setFocusable(false);
				host.setClipChildren(false);
				host.setClipToPadding(false);
				list = new LinearLayout(activity);
				list.setOrientation(LinearLayout.VERTICAL);
				list.setClickable(false);
				list.setFocusable(false);
				list.setClipChildren(false);
				list.setClipToPadding(false);
				int left = Codes.dp(activity, 12);
				int bottom = Codes.dp(activity, 64) + extraBottom(activity);
				FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
					ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
					Gravity.BOTTOM | Gravity.START);
				lp.leftMargin = left;
				lp.bottomMargin = bottom;
				host.addView(list, lp);
				content.addView(host, new FrameLayout.LayoutParams(
					ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
				HOSTS.put(activity, host);
				LISTS.put(activity, list);
			}

			final TextView bar = createBar(activity, message);
			final LinearLayout finalList = list;
			final FrameLayout finalHost = host;
			LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
				ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
			blp.topMargin = Codes.dp(activity, 6);
			finalList.addView(bar, blp);
			bar.setAlpha(0f);
			bar.animate().alpha(1f).setDuration(120L).start();
			bar.postDelayed(new Runnable() {
				@Override
				public void run() {
					if (bar.getParent() != finalList) {
						return;
					}
					bar.animate().alpha(0f).setDuration(150L).withEndAction(new Runnable() {
						@Override
						public void run() {
							finalList.removeView(bar);
							if (finalList.getChildCount() == 0 && finalHost.getParent() != null) {
								finalHost.setVisibility(View.GONE);
							}
						}
					}).start();
				}
			}, DURATION_MS);
			host.setVisibility(View.VISIBLE);
		} catch (Exception e) {
			LogDog.e("InAppToast.show", e);
		}
	}

	private static TextView createBar(Context ctx, String message) {
		TextView tv = new TextView(ctx);
		tv.setText(message);
		tv.setTextSize(12f);
		tv.setTextColor(0xFFFFFFFF);
		tv.setSingleLine(true);
		tv.setEllipsize(TextUtils.TruncateAt.MIDDLE);
		tv.setGravity(Gravity.CENTER_VERTICAL);
		tv.setMaxWidth(Codes.dp(ctx, 260));
		int h = Codes.dp(ctx, 10);
		int v = Codes.dp(ctx, 6);
		tv.setPadding(h, v, h, v);
		GradientDrawable bg = new GradientDrawable();
		bg.setColor(0xE62E3238);
		bg.setCornerRadius(Codes.dp(ctx, 4));
		tv.setBackground(bg);
		tv.setClickable(false);
		tv.setFocusable(false);
		return tv;
	}

	public static void setExtraBottom(Activity activity, int px) {
		if (activity == null) {
			return;
		}
		try {
			if (px <= 0) {
				EXTRA_BOTTOM.remove(activity);
			} else {
				EXTRA_BOTTOM.put(activity, px);
			}
			LinearLayout list = LISTS.get(activity);
			if (list != null) {
				ViewGroup.LayoutParams lp = list.getLayoutParams();
				if (lp instanceof FrameLayout.LayoutParams) {
					((FrameLayout.LayoutParams) lp).bottomMargin = Codes.dp(activity, 64) + Math.max(0, px);
					list.setLayoutParams(lp);
				}
			}
		} catch (Exception e) {
			LogDog.e("InAppToast.setExtraBottom", e);
		}
	}

	private static int extraBottom(Activity activity) {
		Integer v = EXTRA_BOTTOM.get(activity);
		return v == null ? 0 : Math.max(0, v.intValue());
	}

	public static void clear(Activity activity) {
		if (activity == null) {
			return;
		}
		try {
			FrameLayout host = HOSTS.remove(activity);
			LISTS.remove(activity);
			EXTRA_BOTTOM.remove(activity);
			if (host != null && host.getParent() instanceof ViewGroup) {
				((ViewGroup) host.getParent()).removeView(host);
			}
		} catch (Exception e) {
			LogDog.e("InAppToast.clear", e);
		}
	}
}
