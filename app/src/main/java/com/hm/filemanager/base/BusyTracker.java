package com.hm.filemanager.base;

import java.util.concurrent.CopyOnWriteArrayList;

public final class BusyTracker {

	public interface Listener {
		void onBusyChanged(int activeCount);
	}

	private static final Object LOCK = new Object();
	private static int active = 0;
	private static final CopyOnWriteArrayList<Listener> listeners = new CopyOnWriteArrayList<Listener>();

	private static final CopyOnWriteArrayList<Thread> opThreads = new CopyOnWriteArrayList<Thread>();

	private static volatile boolean stopRequested = false;

	private BusyTracker() {
	}

	public static void registerThread(Thread t) {
		if (t != null) {
			opThreads.addIfAbsent(t);
		}
	}

	public static void unregisterThread(Thread t) {
		if (t != null) {
			opThreads.remove(t);
		}
	}

	public static boolean isStopRequested() {
		return stopRequested;
	}

	public static void resetStop() {
		stopRequested = false;
		for (int i = 0; i < opThreads.size(); i++) {
			Thread t = opThreads.get(i);
			if (t == null || !t.isAlive()) {
				opThreads.remove(t);
			}
		}
	}

	public static void stopAll() {
		stopRequested = true;
		int count = 0;
		for (int i = 0; i < opThreads.size(); i++) {
			Thread t = opThreads.get(i);
			if (t != null && t.isAlive() && t != Thread.currentThread()) {
				try {
					t.interrupt();
					count++;
				} catch (Exception e) {
					LogDog.e("BusyTracker.stopAll", e);
				}
			}
		}
		LogDog.op("OP-STOP", "用户点击停止，已中断线程数=" + count);
	}

	public static void begin(String tag) {
		int now;
		synchronized (LOCK) {
			active++;
			now = active;
		}
		notifyListeners(now);
	}

	public static void end(String tag) {
		int now;
		synchronized (LOCK) {
			if (active > 0) {
				active--;
			}
			now = active;
		}
		notifyListeners(now);
	}

	public static int activeCount() {
		synchronized (LOCK) {
			return active;
		}
	}

	public static void addListener(Listener l) {
		if (l != null) {
			listeners.addIfAbsent(l);
		}
	}

	public static void removeListener(Listener l) {
		if (l != null) {
			listeners.remove(l);
		}
	}

	public static Runnable wrap(final String tag, final Runnable work) {
		return new Runnable() {
			@Override
			public void run() {
				begin(tag);
				try {
					work.run();
				} finally {
					end(tag);
				}
			}
		};
	}

	private static void notifyListeners(int now) {
		for (int i = 0; i < listeners.size(); i++) {
			Listener l = listeners.get(i);
			try {
				l.onBusyChanged(now);
			} catch (Exception e) {
				LogDog.e("BusyTracker.notify", e);
			}
		}
	}
}
