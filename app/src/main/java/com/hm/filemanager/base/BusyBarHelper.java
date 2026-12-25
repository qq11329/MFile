package com.hm.filemanager.base;

import android.app.Activity;

public final class BusyBarHelper implements BusyTracker.Listener {

	public final ThinProgressBar bar;
	private final Activity activity;

	public BusyBarHelper(Activity a, int color) {
		activity = a;
		bar = new ThinProgressBar(a);
		bar.setColor(color);
		bar.setActive(BusyTracker.activeCount() > 0);
		BusyTracker.addListener(this);
	}

	@Override
	public void onBusyChanged(final int activeCount) {
		activity.runOnUiThread(new Runnable() {
			@Override
			public void run() {
				if (!activity.isFinishing() && !activity.isDestroyed()) {
					bar.setActive(BusyTracker.activeCount() > 0);
				}
			}
		});
	}

	public void detach() {
		BusyTracker.removeListener(this);
		bar.setActive(false);
	}
}
