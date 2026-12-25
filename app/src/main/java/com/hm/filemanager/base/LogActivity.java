package com.hm.filemanager.base;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.hm.filemanager.R;

import java.io.File;

public class LogActivity extends Activity {

	private TextView tvLog;
	private TextView tvPath;
	private ScrollView scrollView;

	@Override
	protected void attachBaseContext(Context newBase) {
		super.attachBaseContext(LocaleHelper.wrap(newBase));
	}

	@Override
	protected void onCreate(Bundle savedInstanceState) {
		setTheme(Prefs.isDark(this) ? R.style.AppThemeDark : R.style.AppThemeLight);
		super.onCreate(savedInstanceState);
		Skin.applyStatusBar(this);
		LinearLayout root = Ui.root(this);
		LinearLayout header = Ui.header(this, getString(R.string.log_title), new View.OnClickListener() {
			@Override
			public void onClick(View v) {
				finish();
			}
		});
		TextView btnCopy = Ui.headerButton(this, getString(R.string.copy), new View.OnClickListener() {
			@Override
			public void onClick(View v) {
				copyAll();
			}
		});
		header.addView(btnCopy, new LinearLayout.LayoutParams(Ui.WRAP, Ui.MATCH));
		TextView btnClear = Ui.headerButton(this, getString(R.string.log_clear), new View.OnClickListener() {
			@Override
			public void onClick(View v) {
				confirmClear();
			}
		});
		header.addView(btnClear, new LinearLayout.LayoutParams(Ui.WRAP, Ui.MATCH));
		root.addView(header);

		LinearLayout pathRow = new LinearLayout(this);
		pathRow.setOrientation(LinearLayout.HORIZONTAL);
		pathRow.setGravity(Gravity.CENTER_VERTICAL);
		int p = Codes.dp(this, 12);
		tvPath = new TextView(this);
		tvPath.setTextSize(11);
		tvPath.setTextColor(Skin.textSecondary(this));
		tvPath.setSingleLine(true);
		tvPath.setEllipsize(TextUtils.TruncateAt.MIDDLE);
		tvPath.setPadding(p, Codes.dp(this, 6), p, Codes.dp(this, 6));
		tvPath.setText(LogDog.getLogPath());
		pathRow.addView(tvPath, new LinearLayout.LayoutParams(0, Ui.WRAP, 1f));
		TextView btnOpen = new TextView(this);
		btnOpen.setText(R.string.log_open_external);
		btnOpen.setTextSize(12);
		btnOpen.setTextColor(Skin.accent(this));
		btnOpen.setGravity(Gravity.CENTER);
		btnOpen.setPadding(p, Codes.dp(this, 6), p, Codes.dp(this, 6));
		btnOpen.setClickable(true);
		Ui.ripple(btnOpen);
		btnOpen.setOnClickListener(new View.OnClickListener() {
			@Override
			public void onClick(View v) {
				openExternal();
			}
		});
		pathRow.addView(btnOpen, new LinearLayout.LayoutParams(Ui.WRAP, Ui.WRAP));
		root.addView(pathRow, new LinearLayout.LayoutParams(Ui.MATCH, Ui.WRAP));
		root.addView(Ui.divider(this));

		scrollView = new ScrollView(this);
		tvLog = new TextView(this);
		tvLog.setTextSize(11);
		tvLog.setTypeface(android.graphics.Typeface.MONOSPACE);
		tvLog.setTextColor(Skin.text(this));
		tvLog.setTextIsSelectable(true);
		tvLog.setPadding(p, p, p, p);
		scrollView.addView(tvLog, new ScrollView.LayoutParams(Ui.MATCH, Ui.WRAP));
		root.addView(scrollView, new LinearLayout.LayoutParams(Ui.MATCH, 0, 1f));

		setContentView(root);
		refresh();
	}

	private void refresh() {
		String s = LogDog.readTail(300 * 1024);
		if (s.length() == 0) {
			tvLog.setText(R.string.log_empty);
		} else {
			tvLog.setText(s);
		}
		scrollView.post(new Runnable() {
			@Override
			public void run() {
				scrollView.fullScroll(View.FOCUS_DOWN);
			}
		});
	}

	private void copyAll() {
		try {
			android.content.ClipboardManager cm = (android.content.ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
			cm.setPrimaryClip(ClipData.newPlainText("log", LogDog.readTail(300 * 1024)));
			Codes.toast(this, getString(R.string.copied));
		} catch (Exception e) {
			LogDog.e("LogActivity.copyAll", e);
			Codes.toast(this, getString(R.string.copy_failed));
		}
	}

	private void openExternal() {
		try {
			String path = LogDog.getLogPath();
			File f = new File(path);
			if (path.length() == 0 || !f.exists()) {
				Codes.toast(this, getString(R.string.log_empty));
				return;
			}
			Uri uri = FileProvider.uriFor(path);
			Intent view = new Intent(Intent.ACTION_VIEW);
			view.setDataAndType(uri, "text/plain");
			view.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
			Intent chooser = Intent.createChooser(view, getString(R.string.log_open_external));
			chooser.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
			startActivity(chooser);
			LogDog.op("LOG", "外部打开完整日志 " + path);
		} catch (ActivityNotFoundException e) {
			LogDog.e("LogActivity.openExternal", e);
			Codes.toast(this, getString(R.string.log_open_failed));
		} catch (Exception e) {
			LogDog.e("LogActivity.openExternal", e);
			Codes.toast(this, getString(R.string.log_open_failed));
		}
	}

	private void confirmClear() {
		Codes.confirm(this, getString(R.string.confirm_clear_title), getString(R.string.log_clear_confirm),
			getString(R.string.ok), new DialogInterface.OnClickListener() {
				@Override
				public void onClick(DialogInterface d, int w) {
					LogDog.clear();
					LogDog.op("LOG", "用户清空操作日志");
					refresh();
				}
			});
	}
}
