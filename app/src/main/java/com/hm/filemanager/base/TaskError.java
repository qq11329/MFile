package com.hm.filemanager.base;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;

import com.hm.filemanager.R;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.WeakHashMap;

public final class TaskError {

	private static final Object LOCK = new Object();
	private static final WeakHashMap<Activity, ArrayList<Msg>> QUEUES = new WeakHashMap<Activity, ArrayList<Msg>>();
	private static final WeakHashMap<Activity, Boolean> SHOWING = new WeakHashMap<Activity, Boolean>();
	private static WeakReference<Activity> foreground;

	private static class Msg {
		String title;
		String body;
	}

	private TaskError() {
	}

	public static void setForeground(Activity a) {
		if (a != null) {
			foreground = new WeakReference<Activity>(a);
		}
	}

	public static void clearForeground(Activity a) {
		Activity cur = currentActivity();
		if (a != null && cur == a) {
			foreground = null;
			InAppToast.clear(a);
		}
	}

	public static Activity currentActivity() {
		Activity a = foreground == null ? null : foreground.get();
		if (a == null || a.isFinishing() || a.isDestroyed()) {
			return null;
		}
		return a;
	}

	public static String describe(Throwable t) {
		if (t == null) {
			return "";
		}
		String m = t.getMessage();
		String s = t.getClass().getSimpleName();
		if (m != null && m.trim().length() > 0) {
			s = s + ": " + m.trim();
		}
		if (s.length() > 500) {
			s = s.substring(0, 500);
		}
		return s;
	}

	private static String normalize(Activity a, String text) {
		String s = text == null ? "" : text.trim();
		if (s.length() == 0 && a != null) {
			s = a.getString(R.string.unknown_error);
		}
		return s;
	}

	private static String joinTask(String task, String detail) {
		String t = task == null ? "" : task.trim();
		String d = detail == null ? "" : detail.trim();
		if (t.length() == 0) {
			return d;
		}
		if (d.length() == 0) {
			return t;
		}
		return t + ": " + d;
	}

	public static void severe(Activity a, String task, String detail) {
		String title = a == null ? "后台任务出错" : a.getString(R.string.async_error_title);
		String body = joinTask(task, normalize(a, detail));
		severeWithTitle(a, title, body);
	}

	public static void severeThrowable(Activity a, String task, Throwable t) {
		severe(a, task, describe(t));
	}

	public static void severeWithTitle(Activity a, String title, String body) {
		String b = normalize(a, body);
		String logText = "[" + (title == null ? "" : title) + "] " + b;
		LogDog.log("[SEVERE] " + logText);
		if (a == null) {
			return;
		}
		showDialog(a, title == null ? a.getString(R.string.async_error_title) : title, b);
	}

	public static void notice(Activity a, String shortMsg, String detail) {
		Activity target = a;
		if (target == null || target.isFinishing() || target.isDestroyed()) {
			target = currentActivity();
		}
		String logText = detail == null || detail.trim().length() == 0 ? shortMsg : detail;
		LogDog.log("[NOTICE] " + (logText == null ? "" : logText));
		if (target == null) {
			return;
		}
		InAppToast.show(target, shortMsg);
	}

	public static void noticeGlobal(String shortMsg, String detail) {
		notice(currentActivity(), shortMsg, detail);
	}

	public static void noticeGlobal(String shortMsg) {
		notice(currentActivity(), shortMsg, shortMsg);
	}

	private static void showDialog(final Activity a, final String title, final String body) {
		if (a == null) {
			return;
		}
		a.runOnUiThread(new Runnable() {
			@Override
			public void run() {
				if (a.isFinishing() || a.isDestroyed()) {
					return;
				}
				Msg m = new Msg();
				m.title = title;
				m.body = body;
				boolean start;
				synchronized (LOCK) {
					ArrayList<Msg> q = QUEUES.get(a);
					if (q == null) {
						q = new ArrayList<Msg>();
						QUEUES.put(a, q);
					}
					q.add(m);
					start = !Boolean.TRUE.equals(SHOWING.get(a));
					if (start) {
						SHOWING.put(a, Boolean.TRUE);
					}
				}
				if (start) {
					showNext(a);
				}
			}
		});
	}

	private static void showNext(final Activity a) {
		if (a == null || a.isFinishing() || a.isDestroyed()) {
			clearActivity(a);
			return;
		}
		final Msg m;
		synchronized (LOCK) {
			ArrayList<Msg> q = QUEUES.get(a);
			if (q == null || q.isEmpty()) {
				QUEUES.remove(a);
				SHOWING.remove(a);
				return;
			}
			m = q.remove(0);
		}
		try {
			AlertDialog dlg = new AlertDialog.Builder(a)
				.setTitle(m.title)
				.setMessage(m.body)
				.setCancelable(false)
				.setPositiveButton(R.string.ok, null)
				.setOnDismissListener(new DialogInterface.OnDismissListener() {
					@Override
					public void onDismiss(DialogInterface d) {
						showNext(a);
					}
				})
				.create();
			dlg.setCanceledOnTouchOutside(false);
			dlg.show();
		} catch (Exception e) {
			LogDog.e("TaskError.show", e);
			try {
				InAppToast.show(a, m.title + ": " + m.body);
			} catch (Exception e2) {
				LogDog.e("TaskError.fallbackNotice", e2);
			}
			showNext(a);
		}
	}

	private static void clearActivity(Activity a) {
		if (a == null) {
			return;
		}
		synchronized (LOCK) {
			QUEUES.remove(a);
			SHOWING.remove(a);
		}
	}
}
