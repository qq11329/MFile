package com.hm.filemanager.base;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.hm.filemanager.R;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;

public class AboutActivity extends Activity {
	private BusyBarHelper busyBar;

	private static final String EMAIL = "hman6@qq.com";
	private static final String EMAIL2 = "ktvemy@gmail.com";
	private static final String WEBSITE = "www.790161.xyz";
	private static final String GITHUB = "https://github.com/qq11329/MFile";

	@Override
	protected void attachBaseContext(Context newBase) {
		super.attachBaseContext(LocaleHelper.wrap(newBase));
	}

	@Override
	protected void onCreate(Bundle savedInstanceState) {
		setTheme(Prefs.isDark(this) ? R.style.AppThemeDark : R.style.AppThemeLight);
		super.onCreate(savedInstanceState);
		Skin.applyStatusBar(this);

		if (!Codes.md5(EMAIL).equals("14d4e9f60c698f9ce9bcd0136a491be6")) {
			System.exit(0);
		}

		LinearLayout root = Ui.root(this);
		root.addView(Ui.header(this, getString(R.string.about_title), new View.OnClickListener() {
			@Override
			public void onClick(View v) {
				finish();
			}
		}));
		busyBar = new BusyBarHelper(this, Skin.accent(this));
		root.addView(busyBar.bar, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Codes.dp(this, 2)));

		ScrollView sv = new ScrollView(this);
		LinearLayout box = new LinearLayout(this);
		box.setOrientation(LinearLayout.VERTICAL);
		int bottom = Codes.dp(this, 24);
		box.setPadding(0, 0, 0, bottom);

		LinearLayout top = new LinearLayout(this);
		top.setOrientation(LinearLayout.VERTICAL);
		top.setGravity(Gravity.CENTER_HORIZONTAL);
		int tp = Codes.dp(this, 24);
		top.setPadding(tp, tp, tp, tp);
		ImageView icon = new ImageView(this);
		icon.setImageResource(R.drawable.ic_launcher);
		int is = Codes.dp(this, 72);
		top.addView(icon, new LinearLayout.LayoutParams(is, is));
		TextView name = new TextView(this);
		name.setText(R.string.app_name);
		name.setTextSize(19);
		name.setTextColor(Skin.text(this));
		name.getPaint().setFakeBoldText(true);
		LinearLayout.LayoutParams nlp = new LinearLayout.LayoutParams(Ui.WRAP, Ui.WRAP);
		nlp.topMargin = Codes.dp(this, 10);
		top.addView(name, nlp);
		final TextView ver = new TextView(this);
		ver.setText(getString(R.string.about_version) + " " + versionName() + " (" + versionCode() + ")");
		ver.setTextSize(13);
		ver.setTextColor(Skin.textSecondary(this));
		LinearLayout.LayoutParams vlp = new LinearLayout.LayoutParams(Ui.WRAP, Ui.WRAP);
		vlp.topMargin = Codes.dp(this, 4);
		top.addView(ver, vlp);
		box.addView(top);

		String dl = LocaleHelper.docLang(this);

		box.addView(Ui.row(this, getString(R.string.about_intro), getString(R.string.about_intro_sub), new View.OnClickListener() {
			@Override
			public void onClick(View v) {
				String lang = LocaleHelper.docLang(AboutActivity.this);
				DocActivity.start(AboutActivity.this, getString(R.string.about_intro), "docs/intro_" + lang + ".txt");
			}
		}));
		box.addView(Ui.row(this, getString(R.string.about_changelog), getString(R.string.about_changelog_sub), new View.OnClickListener() {
			@Override
			public void onClick(View v) {
				String lang = LocaleHelper.docLang(AboutActivity.this);
				DocActivity.start(AboutActivity.this, getString(R.string.about_changelog), "docs/changelog_" + lang + ".txt");
			}
		}));

		final View devRow = Ui.row(this, getString(R.string.about_dev), getString(R.string.about_dev_sub), new View.OnClickListener() {
			@Override
			public void onClick(View v) {
				String lang = LocaleHelper.docLang(AboutActivity.this);
				DocActivity.start(AboutActivity.this, getString(R.string.about_dev), "docs/dev_" + lang + ".txt");
			}
		});
		devRow.setVisibility(View.GONE);
		box.addView(devRow);

		ver.setOnClickListener(new View.OnClickListener() {
			private int hitCount = 0;

			@Override
			public void onClick(View v) {
				hitCount++;
				if (hitCount >= 5 && devRow.getVisibility() != View.VISIBLE) {
					devRow.setVisibility(View.VISIBLE);
					Codes.toast(AboutActivity.this, getString(R.string.about_dev_shown));
					LogDog.op("ABOUT", "显示开发者入口");
				}
			}
		});
		box.addView(Ui.divider(this));

		box.addView(Ui.row(this, getString(R.string.about_check_update), getString(R.string.about_check_update_sub), new View.OnClickListener() {
			@Override
			public void onClick(View v) {
				checkUpdate();
			}
		}));
		box.addView(Ui.row(this, getString(R.string.about_agreement), "", new View.OnClickListener() {
			@Override
			public void onClick(View v) {
				String lang = LocaleHelper.docLang(AboutActivity.this);
				DocActivity.start(AboutActivity.this, getString(R.string.about_agreement), "docs/agreement_" + lang + ".txt");
			}
		}));
		box.addView(Ui.row(this, getString(R.string.about_licenses), getString(R.string.about_licenses_sub), new View.OnClickListener() {
			@Override
			public void onClick(View v) {
				String lang = LocaleHelper.docLang(AboutActivity.this);
				DocActivity.start(AboutActivity.this, getString(R.string.about_licenses), "docs/licenses_" + lang + ".txt");
			}
		}));
		box.addView(Ui.divider(this));

		box.addView(Ui.row(this, getString(R.string.about_author), getString(R.string.about_author_name), null));
		box.addView(Ui.row(this, getString(R.string.about_email), EMAIL, new View.OnClickListener() {
			@Override
			public void onClick(View v) {
				copyEmail(EMAIL);
			}
		}));
		box.addView(Ui.row(this, getString(R.string.about_email2), EMAIL2, new View.OnClickListener() {
			@Override
			public void onClick(View v) {
				copyEmail(EMAIL2);
			}
		}));
		box.addView(Ui.row(this, getString(R.string.about_website), WEBSITE, new View.OnClickListener() {
			@Override
			public void onClick(View v) {
				try {
					startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("https://" + WEBSITE)));
				} catch (Exception e) {
					LogDog.e("About.openWebsite", e);
					Codes.toast(AboutActivity.this, getString(R.string.no_app_to_open));
				}
			}
		}));
		box.addView(Ui.row(this, getString(R.string.about_github), GITHUB, new View.OnClickListener() {
			@Override
			public void onClick(View v) {
				try {
					startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(GITHUB)));
				} catch (Exception e) {
					LogDog.e("About.openGithub", e);
					Codes.toast(AboutActivity.this, getString(R.string.no_app_to_open));
				}
			}
		}));

		sv.addView(box, new ScrollView.LayoutParams(Ui.MATCH, Ui.WRAP));
		root.addView(sv, new LinearLayout.LayoutParams(Ui.MATCH, 0, 1f));
		setContentView(root);
		LogDog.op("ABOUT", "打开关于页 lang=" + dl);
	}

	@Override
	protected void onDestroy() {
		super.onDestroy();
		if (busyBar != null) {
			busyBar.detach();
		}
	}

	private void copyEmail(String email) {
		try {
			android.content.ClipboardManager cm = (android.content.ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
			cm.setPrimaryClip(ClipData.newPlainText("email", email));
			Codes.toast(this, getString(R.string.email_copied));
		} catch (Exception e) {
			LogDog.e("About.copyEmail", e);
			Codes.toast(this, getString(R.string.copy_failed));
		}
	}

	private static class UpdateResult {
		String body;
		String error;
	}

	private void checkUpdate() {
		final AlertDialog loading = new AlertDialog.Builder(this)
			.setMessage(R.string.checking_update)
			.setCancelable(false)
			.show();
		final String pkg = getPackageName();
		final String curVersion = versionName();
		BusyTracker.begin("update-check");
		try {
			new Thread(new Runnable() {
				@Override
				public void run() {
					UpdateResult res = null;
					try {
						res = fetchUpdateInfo(pkg);
					} catch (Throwable t) {
						LogDog.e("About.checkUpdate", t);
						res = new UpdateResult();
						res.error = TaskError.describe(t);
					} finally {
						BusyTracker.end("update-check");
					}
					final UpdateResult fr = res;
					runOnUiThread(new Runnable() {
						@Override
						public void run() {
							try {
								if (loading.isShowing()) {
									loading.dismiss();
								}
							} catch (Exception e) {
								LogDog.e("About.dismiss", e);
							}
							if (isFinishing() || isDestroyed()) {
								return;
							}
							if (fr == null || fr.body == null || fr.error != null) {
								String d = fr != null && fr.error != null && fr.error.length() > 0
									? fr.error : getString(R.string.update_fail);
								TaskError.severeWithTitle(AboutActivity.this, getString(R.string.about_check_update),
									getString(R.string.update_fail) + ": " + d);
								return;
							}
							String result = fr.body;
							if (curVersion.length() > 0 && result.contains(curVersion)) {
								Codes.alert(AboutActivity.this, getString(R.string.about_check_update), getString(R.string.update_latest));
							} else {
								String msg = result.trim();
								if (msg.length() > 1200) {
									msg = msg.substring(0, 1200);
								}
								Codes.alert(AboutActivity.this, getString(R.string.update_found), msg);
							}
						}
					});
				}
			}, "update-check").start();
		} catch (Exception e) {
			BusyTracker.end("update-check");
			LogDog.e("About.checkUpdate.start", e);
			try {
				if (loading.isShowing()) {
					loading.dismiss();
				}
			} catch (Exception e2) {
				LogDog.e("About.dismiss", e2);
			}
			TaskError.severeWithTitle(this, getString(R.string.about_check_update),
				getString(R.string.update_fail) + ": " + TaskError.describe(e));
		}
	}

	private UpdateResult fetchUpdateInfo(String pkg) {
		UpdateResult out = new UpdateResult();
		HttpURLConnection conn = null;
		BufferedReader br = null;
		try {
			URL url = new URL("https://" + WEBSITE + "/apps/checknew.php?pkg=" + pkg);
			conn = (HttpURLConnection) url.openConnection();
			conn.setConnectTimeout(10000);
			conn.setReadTimeout(10000);
			conn.setRequestMethod("GET");
			int code = conn.getResponseCode();
			if (code != 200) {
				LogDog.op("UPDATE", "HTTP " + code);
				out.error = "HTTP " + code;
				return out;
			}
			br = new BufferedReader(new InputStreamReader(conn.getInputStream(), "UTF-8"));
			StringBuilder sb = new StringBuilder();
			String line;
			while ((line = br.readLine()) != null && sb.length() < 4000) {
				sb.append(line).append("\n");
			}
			String body = sb.toString();
			if (body.trim().length() == 0) {
				out.error = getString(R.string.update_empty_response);
				return out;
			}
			out.body = body;
			return out;
		} catch (Exception e) {
			LogDog.e("About.fetchUpdate", e);
			out.error = TaskError.describe(e);
			return out;
		} finally {
			if (br != null) {
				try {
					br.close();
				} catch (Exception e) {
					LogDog.e("About.closeReader", e);
				}
			}
			if (conn != null) {
				conn.disconnect();
			}
		}
	}

	private String versionName() {
		try {
			return getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
		} catch (Exception e) {
			LogDog.e("About.versionName", e);
			return "";
		}
	}

	private int versionCode() {
		try {
			return getPackageManager().getPackageInfo(getPackageName(), 0).versionCode;
		} catch (Exception e) {
			LogDog.e("About.versionCode", e);
			return 0;
		}
	}
}