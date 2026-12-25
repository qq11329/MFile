package com.hm.filemanager.base;

import android.app.Activity;
import android.content.res.ColorStateList;
import android.graphics.drawable.GradientDrawable;
import android.os.Looper;
import android.os.SystemClock;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

import com.hm.filemanager.R;

import java.util.WeakHashMap;

public final class OpProgress implements FileOps.Progress {

	private static final WeakHashMap<Activity, OpProgress> ACTIVE = new WeakHashMap<Activity, OpProgress>();

	private final Activity activity;
	private final FrameLayout host;
	private final TextView tvCount;
	private final TextView tvPath;
	private final ProgressBar bar;
	private volatile boolean finished;
	private long lastEmit;

	private int maxBarProgress;
	private boolean hasProgress;

	private OpProgress(Activity a, String title) {
		activity = a;
		host = new FrameLayout(a);
		host.setClickable(false);
		host.setFocusable(false);

		LinearLayout card = new LinearLayout(a);
		card.setOrientation(LinearLayout.VERTICAL);
		card.setClickable(false);
		card.setFocusable(false);
		int hp = Codes.dp(a, 12);
		int vp = Codes.dp(a, 9);
		card.setPadding(hp, vp, hp, vp);
		GradientDrawable bg = new GradientDrawable();
		bg.setColor(0xEE2E3238);
		bg.setCornerRadius(Codes.dp(a, 6));
		card.setBackground(bg);
		card.setElevation(Codes.dp(a, 6));

		LinearLayout top = new LinearLayout(a);
		top.setOrientation(LinearLayout.HORIZONTAL);
		top.setGravity(Gravity.CENTER_VERTICAL);
		TextView tvTitle = new TextView(a);
		tvTitle.setText(title == null ? "" : title);
		tvTitle.setTextSize(13f);
		tvTitle.setTextColor(0xFFFFFFFF);
		tvTitle.setSingleLine(true);
		top.addView(tvTitle, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
		tvCount = new TextView(a);
		tvCount.setTextSize(12f);
		tvCount.setTextColor(0xFFE0E0E0);
		tvCount.setSingleLine(true);
		top.addView(tvCount, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));

		final TextView btnStop = new TextView(a);
		btnStop.setText(R.string.op_stop);
		btnStop.setTextSize(13f);
		btnStop.setTextColor(0xFFFF6B6B);
		btnStop.setSingleLine(true);
		int stopPadH = Codes.dp(a, 10);
		btnStop.setPadding(stopPadH, Codes.dp(a, 2), stopPadH, Codes.dp(a, 2));
		btnStop.setClickable(true);
		btnStop.setOnClickListener(new View.OnClickListener() {
			@Override
			public void onClick(View v) {
				if (!btnStop.isEnabled()) {
					return;
				}
				btnStop.setEnabled(false);
				btnStop.setText(R.string.op_stop_doing);
				btnStop.setTextColor(0xFF9E9E9E);
				BusyTracker.stopAll();
			}
		});
		LinearLayout.LayoutParams stopLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
		stopLp.leftMargin = Codes.dp(a, 10);
		top.addView(btnStop, stopLp);
		card.addView(top, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

		tvPath = new TextView(a);
		tvPath.setTextSize(11f);
		tvPath.setTextColor(0xFFBFBFBF);
		tvPath.setSingleLine(true);
		tvPath.setEllipsize(TextUtils.TruncateAt.MIDDLE);
		LinearLayout.LayoutParams pathLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
		pathLp.topMargin = Codes.dp(a, 2);
		card.addView(tvPath, pathLp);

		bar = new ProgressBar(a, null, android.R.attr.progressBarStyleHorizontal);
		bar.setMax(1000);
		bar.setIndeterminate(true);
		try {
			bar.setProgressTintList(ColorStateList.valueOf(Skin.accent(a)));
			bar.setProgressBackgroundTintList(ColorStateList.valueOf(0x55FFFFFF));
		} catch (Exception e) {
			LogDog.e("OpProgress.tint", e);
		}
		LinearLayout.LayoutParams barLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Codes.dp(a, 4));
		barLp.topMargin = Codes.dp(a, 6);
		card.addView(bar, barLp);

		FrameLayout.LayoutParams cardLp = new FrameLayout.LayoutParams(
			ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT,
			Gravity.BOTTOM);
		cardLp.leftMargin = Codes.dp(a, 12);
		cardLp.rightMargin = Codes.dp(a, 12);
		cardLp.bottomMargin = Codes.dp(a, 64);
		host.addView(card, cardLp);
	}

	public static OpProgress show(Activity activity, String title) {
		if (activity == null || activity.isFinishing() || activity.isDestroyed()) {
			return null;
		}
		OpProgress old = ACTIVE.get(activity);
		if (old != null) {
			old.finish();
		}
		final OpProgress p = new OpProgress(activity, title);
		try {
			ViewGroup content = (ViewGroup) activity.findViewById(android.R.id.content);
			if (content == null) {
				return null;
			}
			content.addView(p.host, new FrameLayout.LayoutParams(
				ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
			ACTIVE.put(activity, p);
			InAppToast.setExtraBottom(activity, Codes.dp(activity, 86));
		} catch (Exception e) {
			LogDog.e("OpProgress.show", e);
			return null;
		}
		return p;
	}

	@Override
	public synchronized void onPhase(final long total) {
		if (finished) {
			return;
		}
		lastEmit = 0;
		runOnUi(new Runnable() {
			@Override
			public void run() {
				if (finished) {
					return;
				}
				try {
					tvPath.setText("");
					if (total > 0) {
						bar.setIndeterminate(false);
						bar.setMax(1000);
						if (!hasProgress) {
							bar.setProgress(0);
						}
						tvCount.setText("0 / " + total);
					} else {
						bar.setIndeterminate(true);
						tvCount.setText("");
					}
				} catch (Exception e) {
					LogDog.e("OpProgress.onPhase", e);
				}
			}
		});
	}

	@Override
	public synchronized void onProgress(final long done, final long total, final String currentPath) {
		if (finished) {
			return;
		}
		long now = SystemClock.uptimeMillis();
		boolean force = total > 0 && done >= total;
		if (!force && now - lastEmit < 60L) {
			return;
		}
		lastEmit = now;
		runOnUi(new Runnable() {
			@Override
			public void run() {
				if (finished) {
					return;
				}
				try {
					if (currentPath != null) {
						tvPath.setText(currentPath);
					}
					if (total > 0) {
						if (bar.isIndeterminate()) {
							bar.setIndeterminate(false);
						}
						bar.setMax(1000);
						int p = (int) Math.min(1000L, Math.max(0L, done * 1000L / total));
						if (p < maxBarProgress) {
							p = maxBarProgress;
						} else {
							maxBarProgress = p;
						}
						hasProgress = true;
						bar.setProgress(p);
						tvCount.setText(done + " / " + total);
					} else {
						if (!bar.isIndeterminate()) {
							bar.setIndeterminate(true);
						}
						tvCount.setText(activity.getString(R.string.op_progress_processed, done));
					}
				} catch (Exception e) {
					LogDog.e("OpProgress.onProgress", e);
				}
			}
		});
	}

	@Override
	public synchronized void onCopyPhase(final long totalFiles, final long totalBytes) {
		if (finished) {
			return;
		}
		lastEmit = 0;
		runOnUi(new Runnable() {
			@Override
			public void run() {
				if (finished) {
					return;
				}
				try {
					tvPath.setText("");
					if (totalBytes > 0) {
						bar.setIndeterminate(false);
						bar.setMax(1000);
						if (!hasProgress) {
							bar.setProgress(0);
						}
						tvCount.setText(activity.getString(R.string.op_progress_copy, 0L, totalFiles,
							Codes.formatSize(0), Codes.formatSize(totalBytes)));
					} else if (totalFiles > 0) {
						bar.setIndeterminate(false);
						bar.setMax(1000);
						if (!hasProgress) {
							bar.setProgress(0);
						}
						tvCount.setText("0 / " + totalFiles);
					} else {
						bar.setIndeterminate(true);
						tvCount.setText("");
					}
				} catch (Exception e) {
					LogDog.e("OpProgress.onCopyPhase", e);
				}
			}
		});
	}

	@Override
	public synchronized void onCopyProgress(final long filesDone, final long totalFiles, final long bytesDone,
		final long totalBytes, final String currentPath) {
		if (finished) {
			return;
		}
		long now = SystemClock.uptimeMillis();
		boolean force = totalFiles > 0 && filesDone >= totalFiles;
		if (!force && now - lastEmit < 60L) {
			return;
		}
		lastEmit = now;
		runOnUi(new Runnable() {
			@Override
			public void run() {
				if (finished) {
					return;
				}
				try {
					if (currentPath != null) {
						tvPath.setText(currentPath);
					}
					if (totalBytes > 0) {
						if (bar.isIndeterminate()) {
							bar.setIndeterminate(false);
						}
						bar.setMax(1000);
						int p = (int) Math.min(1000L, Math.max(0L, bytesDone * 1000L / totalBytes));
						if (p < maxBarProgress) {
							p = maxBarProgress;
						} else {
							maxBarProgress = p;
						}
						hasProgress = true;
						bar.setProgress(p);
						tvCount.setText(activity.getString(R.string.op_progress_copy, filesDone, totalFiles,
							Codes.formatSize(bytesDone), Codes.formatSize(totalBytes)));
					} else if (totalFiles > 0) {
						if (bar.isIndeterminate()) {
							bar.setIndeterminate(false);
						}
						bar.setMax(1000);
						int p = (int) Math.min(1000L, Math.max(0L, filesDone * 1000L / totalFiles));
						if (p < maxBarProgress) {
							p = maxBarProgress;
						} else {
							maxBarProgress = p;
						}
						hasProgress = true;
						bar.setProgress(p);
						tvCount.setText(filesDone + " / " + totalFiles);
					} else {
						if (!bar.isIndeterminate()) {
							bar.setIndeterminate(true);
						}
						tvCount.setText("");
					}
				} catch (Exception e) {
					LogDog.e("OpProgress.onCopyProgress", e);
				}
			}
		});
	}

	@Override
	public synchronized void onCopyUnknown(final long filesDone, final long bytesDone, final String currentPath) {
		if (finished) {
			return;
		}
		long now = SystemClock.uptimeMillis();
		if (now - lastEmit < 60L) {
			return;
		}
		lastEmit = now;
		runOnUi(new Runnable() {
			@Override
			public void run() {
				if (finished) {
					return;
				}
				try {
					if (currentPath != null) {
						tvPath.setText(currentPath);
					}
					if (!bar.isIndeterminate()) {
						bar.setIndeterminate(true);
					}
					hasProgress = false;
					tvCount.setText(activity.getString(R.string.op_progress_unknown, filesDone, Codes.formatSize(bytesDone)));
				} catch (Exception e) {
					LogDog.e("OpProgress.onCopyUnknown", e);
				}
			}
		});
	}

	private void runOnUi(Runnable r) {
		if (Looper.myLooper() == Looper.getMainLooper()) {
			r.run();
		} else {
			activity.runOnUiThread(r);
		}
	}

	public void finish() {
		if (finished) {
			return;
		}
		finished = true;
		final Activity a = activity;
		runOnUi(new Runnable() {
			@Override
			public void run() {
				try {
					if (host.getParent() instanceof ViewGroup) {
						((ViewGroup) host.getParent()).removeView(host);
					}
					if (ACTIVE.get(a) == OpProgress.this) {
						ACTIVE.remove(a);
					}
					InAppToast.setExtraBottom(a, 0);
				} catch (Exception e) {
					LogDog.e("OpProgress.finish", e);
				}
			}
		});
	}

	public static void clear(Activity activity) {
		if (activity == null) {
			return;
		}
		OpProgress p = ACTIVE.remove(activity);
		if (p != null) {
			p.finish();
		}
		InAppToast.setExtraBottom(activity, 0);
	}
}
