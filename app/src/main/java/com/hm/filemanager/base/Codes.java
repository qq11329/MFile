package com.hm.filemanager.base;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.DialogInterface;
import android.text.InputType;
import android.text.TextUtils;
import android.view.ViewGroup;
import android.webkit.MimeTypeMap;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.security.MessageDigest;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Formatter;
import java.util.Locale;
import java.util.Random;

public class Codes {

	private Codes() {
	}

	public static int dp(Context ctx, float v) {
		return (int) (v * ctx.getResources().getDisplayMetrics().density + 0.5f);
	}

	public static void toast(Context ctx, String msg) {
		if (ctx == null || msg == null) {
			return;
		}
		if (ctx instanceof Activity) {
			Activity a = (Activity) ctx;
			if (!a.isFinishing() && !a.isDestroyed()) {
				InAppToast.show(a, msg);
				return;
			}
		}
		showSystemToast(ctx, msg);
	}

	public static void toastIfForeground(Context ctx, String msg) {
		if (ctx == null || msg == null) {
			return;
		}
		if (ctx instanceof Activity) {
			Activity a = (Activity) ctx;
			if (!a.isFinishing() && !a.isDestroyed() && TaskError.currentActivity() == a) {
				InAppToast.show(a, msg);
				return;
			}
		}
		showSystemToast(ctx, msg);
	}

	private static void showSystemToast(Context ctx, String msg) {
		try {
			Context app = ctx.getApplicationContext();
			Toast.makeText(app != null ? app : ctx, msg, Toast.LENGTH_SHORT).show();
		} catch (Exception e) {
			LogDog.e("Codes.toast", e);
		}
	}

	public static void alert(Context con, String neirong) {
		try {
			AlertDialog dialog = new AlertDialog.Builder(con)
				.setTitle(com.hm.filemanager.R.string.tip)
				.setMessage(neirong)
				.setPositiveButton(com.hm.filemanager.R.string.ok, null)
				.create();
			dialog.show();
		} catch (Exception e) {
			LogDog.e("Codes.alert", e);
		}
	}

	public static void alert(Context con, String biaoti, String neirong) {
		try {
			AlertDialog dialog = new AlertDialog.Builder(con)
				.setTitle(biaoti)
				.setMessage(neirong)
				.setPositiveButton(com.hm.filemanager.R.string.ok, null)
				.create();
			dialog.show();
		} catch (Exception e) {
			LogDog.e("Codes.alert2", e);
		}
	}

	public static String formatSize(long size) {
		if (size < 0) {
			return "-";
		}
		if (size < 1024) {
			return size + " B";
		}
		double v = size;
		String[] units = {"KB", "MB", "GB", "TB"};
		int i = -1;
		while (v >= 1024 && i < units.length - 1) {
			v = v / 1024.0;
			i++;
		}
		return String.format(Locale.US, "%.2f %s", v, units[i]);
	}

	public static String formatTime(long time) {
		try {
			return new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(new Date(time));
		} catch (Exception e) {
			LogDog.e("Codes.formatTime", e);
			return String.valueOf(time);
		}
	}

	public static String extOf(String name) {
		if (name == null) {
			return "";
		}
		int i = name.lastIndexOf('.');
		if (i <= 0 || i == name.length() - 1) {
			return "";
		}
		return name.substring(i + 1).toLowerCase(Locale.US);
	}

	public static String mimeOf(String path) {
		String ext = extOf(path);
		if (ext.length() == 0) {
			return "*/*";
		}
		String mime = null;
		try {
			mime = MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext);
		} catch (Exception e) {
			LogDog.e("Codes.mimeOf", e);
		}
		if (!TextUtils.isEmpty(mime)) {
			return mime;
		}
		if (ext.equals("mkv")) return "video/x-matroska";
		if (ext.equals("avi")) return "video/x-msvideo";
		if (ext.equals("mov")) return "video/quicktime";
		if (ext.equals("3gp")) return "video/3gpp";
		if (ext.equals("webm")) return "video/webm";
		if (ext.equals("flv")) return "video/x-flv";
		if (ext.equals("wmv")) return "video/x-ms-wmv";
		if (ext.equals("ts")) return "video/mp2t";
		if (ext.equals("rmvb") || ext.equals("rm")) return "video/*";
		if (ext.equals("m4v")) return "video/mp4";
		if (ext.equals("mpg") || ext.equals("mpeg")) return "video/mpeg";
		if (ext.equals("webp")) return "image/webp";
		if (ext.equals("bmp")) return "image/bmp";
		if (ext.equals("gif")) return "image/gif";
		if (ext.equals("jpg") || ext.equals("jpeg")) return "image/jpeg";
		if (ext.equals("png")) return "image/png";
		if (ext.equals("apk")) return "application/vnd.android.package-archive";
		if (ext.equals("zip")) return "application/zip";
		if (ext.equals("txt") || ext.equals("log") || ext.equals("md")) return "text/plain";
		if (ext.equals("json")) return "application/json";
		if (ext.equals("xml")) return "text/xml";
		if (ext.equals("html") || ext.equals("htm")) return "text/html";
		if (ext.equals("pdf")) return "application/pdf";
		if (ext.equals("mp3")) return "audio/mpeg";
		if (ext.equals("flac")) return "audio/flac";
		if (ext.equals("wav")) return "audio/wav";
		if (ext.equals("ogg")) return "audio/ogg";
		if (ext.equals("m4a")) return "audio/mp4";
		if (ext.equals("aac")) return "audio/aac";
		return "*/*";
	}

	public static String md5(String str) {
		try {
			MessageDigest md = MessageDigest.getInstance("MD5");
			md.update(str.getBytes("UTF-8"));
			byte[] bytes = md.digest();
			Formatter formatter = new Formatter();
			try {
				for (int i = 0; i < bytes.length; i++) {
					formatter.format("%02x", bytes[i]);
				}
				return formatter.toString();
			} finally {
				formatter.close();
			}
		} catch (Exception e) {
			LogDog.e("Codes.md5", e);
			return "";
		}
	}

	public static AlertDialog confirm(Context ctx, String title, String msg, String okText,
									  DialogInterface.OnClickListener onOk) {
		try {
			return new AlertDialog.Builder(ctx)
				.setTitle(title)
				.setMessage(msg)
				.setPositiveButton(okText, onOk)
				.setNegativeButton(com.hm.filemanager.R.string.cancel, null)
				.show();
		} catch (Exception e) {
			LogDog.e("Codes.confirm", e);
			return null;
		}
	}

	public static void recycleGuard(final Activity a, final Runnable onPass) {
		recycleGuard(a, onPass, null);
	}

	public static void recycleGuard(final Activity a, final Runnable onPass, final Runnable onCancel) {
		try {
			new AlertDialog.Builder(a)
				.setTitle(com.hm.filemanager.R.string.recycle_guard_title)
				.setMessage(com.hm.filemanager.R.string.recycle_touch_warning)
				.setPositiveButton(com.hm.filemanager.R.string.ok, new DialogInterface.OnClickListener() {
					@Override
					public void onClick(DialogInterface d, int w) {
						requireCaptcha(a, onPass, onCancel);
					}
				})
				.setNegativeButton(com.hm.filemanager.R.string.cancel, new DialogInterface.OnClickListener() {
					@Override
					public void onClick(DialogInterface d, int w) {
						runCancel(onCancel);
					}
				})
				.setOnCancelListener(new DialogInterface.OnCancelListener() {
					@Override
					public void onCancel(DialogInterface d) {
						runCancel(onCancel);
					}
				})
				.show();
		} catch (Exception e) {
			LogDog.e("Codes.recycleGuard", e);
			runCancel(onCancel);
		}
	}

	public static void requireCaptcha(final Activity a, final Runnable onPass) {
		requireCaptcha(a, onPass, null);
	}

	public static void requireCaptcha(final Activity a, final Runnable onPass, final Runnable onCancel) {
		try {
			final Random rnd = new Random(System.currentTimeMillis() ^ System.nanoTime());
			final int x = 3 + rnd.nextInt(17);
			final int y = 3 + rnd.nextInt(17);
			final int sum = x + y;
			int m = dp(a, 20);
			LinearLayout box = new LinearLayout(a);
			box.setOrientation(LinearLayout.VERTICAL);
			box.setPadding(m, dp(a, 6), m, 0);
			final EditText et = new EditText(a);
			et.setSingleLine(true);
			et.setInputType(InputType.TYPE_CLASS_NUMBER);
			et.setHint(a.getString(com.hm.filemanager.R.string.recycle_captcha_input_hint));
			et.setTextColor(Skin.text(a));
			et.setHintTextColor(Skin.textSecondary(a));
			box.addView(et, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
			final TextView err = new TextView(a);
			err.setTextSize(12);
			err.setTextColor(0xFFE53935);
			err.setVisibility(android.view.View.GONE);
			err.setPadding(0, dp(a, 4), 0, 0);
			box.addView(err, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
			final AlertDialog dlg = new AlertDialog.Builder(a)
				.setTitle(com.hm.filemanager.R.string.recycle_captcha_title)
				.setMessage(a.getString(com.hm.filemanager.R.string.recycle_captcha_msg, x, y))
				.setView(box)
				.setPositiveButton(com.hm.filemanager.R.string.ok, null)
				.setNegativeButton(com.hm.filemanager.R.string.cancel, new DialogInterface.OnClickListener() {
					@Override
					public void onClick(DialogInterface d, int w) {
						runCancel(onCancel);
					}
				})
				.setOnCancelListener(new DialogInterface.OnCancelListener() {
					@Override
					public void onCancel(DialogInterface d) {
						runCancel(onCancel);
					}
				})
				.create();
			dlg.show();
			dlg.getButton(DialogInterface.BUTTON_POSITIVE).setOnClickListener(new android.view.View.OnClickListener() {
				@Override
				public void onClick(android.view.View v) {
					String in = et.getText() == null ? "" : et.getText().toString().trim();
					if (!String.valueOf(sum).equals(in)) {
						err.setText(com.hm.filemanager.R.string.recycle_captcha_wrong);
						err.setVisibility(android.view.View.VISIBLE);
						et.setText("");
						et.requestFocus();
						LogDog.op("GUARD", "回收站验证码错误 answer=" + in);
						return;
					}
					LogDog.op("GUARD", "回收站验证码通过");
					dlg.dismiss();
					try {
						if (onPass != null) {
							onPass.run();
						}
					} catch (Exception e) {
						LogDog.e("Codes.requireCaptcha.onPass", e);
					}
				}
			});
		} catch (Exception e) {
			LogDog.e("Codes.requireCaptcha", e);
			runCancel(onCancel);
		}
	}

	private static void runCancel(Runnable onCancel) {
		if (onCancel == null) {
			return;
		}
		try {
			onCancel.run();
		} catch (Exception e) {
			LogDog.e("Codes.runCancel", e);
		}
	}

}
