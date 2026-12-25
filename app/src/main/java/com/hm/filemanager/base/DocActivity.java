package com.hm.filemanager.base;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.hm.filemanager.R;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;

public class DocActivity extends Activity {

	public static final String EXTRA_TITLE = "title";
	public static final String EXTRA_ASSET = "asset";

	public static void start(Activity from, String title, String asset) {
		Intent i = new Intent(from, DocActivity.class);
		i.putExtra(EXTRA_TITLE, title);
		i.putExtra(EXTRA_ASSET, asset);
		from.startActivity(i);
	}

	@Override
	protected void attachBaseContext(Context newBase) {
		super.attachBaseContext(LocaleHelper.wrap(newBase));
	}

	@Override
	protected void onCreate(Bundle savedInstanceState) {
		setTheme(Prefs.isDark(this) ? R.style.AppThemeDark : R.style.AppThemeLight);
		super.onCreate(savedInstanceState);
		Skin.applyStatusBar(this);
		String title = getIntent().getStringExtra(EXTRA_TITLE);
		String asset = getIntent().getStringExtra(EXTRA_ASSET);
		if (title == null) {
			title = "";
		}
		LinearLayout root = Ui.root(this);
		root.addView(Ui.header(this, title, new View.OnClickListener() {
			@Override
			public void onClick(View v) {
				finish();
			}
		}));

		ScrollView sv = new ScrollView(this);
		TextView tv = new TextView(this);
		tv.setTextSize(15);
		tv.setTextColor(Skin.text(this));
		tv.setLineSpacing(Codes.dp(this, 4), 1f);
		tv.setTextIsSelectable(true);
		int p = Codes.dp(this, 18);
		tv.setPadding(p, p, p, p);
		String content = readAsset(asset);

		if (asset != null && asset.startsWith("docs/agreement_")) {
			tv.setText(DocText.format(content));
		} else {
			tv.setText(content);
		}
		sv.addView(tv, new ScrollView.LayoutParams(Ui.MATCH, Ui.WRAP));
		root.addView(sv, new LinearLayout.LayoutParams(Ui.MATCH, 0, 1f));
		setContentView(root);
	}

	private String readAsset(String asset) {
		InputStream in = null;
		try {
			in = getAssets().open(asset);
			ByteArrayOutputStream bos = new ByteArrayOutputStream();
			byte[] buf = new byte[8192];
			int n;
			while ((n = in.read(buf)) > 0) {
				bos.write(buf, 0, n);
			}
			return new String(bos.toByteArray(), "UTF-8");
		} catch (Exception e) {
			LogDog.e("DocActivity.readAsset", e);
			return getString(R.string.log_empty);
		} finally {
			if (in != null) {
				try {
					in.close();
				} catch (Exception e) {
					LogDog.e("DocActivity.close", e);
				}
			}
		}
	}
}