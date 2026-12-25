package com.hm.filemanager.base;

import android.app.Activity;
import android.content.ClipData;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.hm.filemanager.R;

public class activitycuowu extends Activity {

	private TextView tvcuowurizhi;
	private TextView btchongqi;
	private TextView btfuzhi;
	private String chuanzhi = "";

	@Override
	protected void attachBaseContext(Context newBase) {
		super.attachBaseContext(LocaleHelper.wrap(newBase));
	}

	@Override
	protected void onCreate(Bundle savedInstanceState) {
		setTheme(R.style.AppThemeLight);
		super.onCreate(savedInstanceState);
		Skin.applyStatusBar(this);

		String extra = getIntent().getStringExtra("maple");
		if (extra != null) {
			chuanzhi = extra;
		}

		LinearLayout root = new LinearLayout(this);
		root.setOrientation(LinearLayout.VERTICAL);
		root.setBackgroundColor(Color.WHITE);
		int p = Codes.dp(this, 16);
		root.setPadding(p, p, p, p);

		TextView title = new TextView(this);
		title.setText(R.string.crash_title);
		title.setTextSize(19);
		title.setTextColor(0xFFD32F2F);
		title.setGravity(Gravity.CENTER_HORIZONTAL);
		title.getPaint().setFakeBoldText(true);
		root.addView(title);

		ScrollView sv = new ScrollView(this);
		tvcuowurizhi = new TextView(this);
		tvcuowurizhi.setTextSize(12);
		tvcuowurizhi.setTextColor(0xFF212121);
		tvcuowurizhi.setTypeface(Typeface.MONOSPACE);
		tvcuowurizhi.setTextIsSelectable(true);
		tvcuowurizhi.setPadding(0, p, 0, p);
		tvcuowurizhi.setText(chuanzhi);
		sv.addView(tvcuowurizhi, new ScrollView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
		root.addView(sv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

		LinearLayout btns = new LinearLayout(this);
		btns.setOrientation(LinearLayout.HORIZONTAL);
		btfuzhi = makeButton(getString(R.string.crash_copy));
		btchongqi = makeButton(getString(R.string.crash_restart));
		LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
		blp.rightMargin = Codes.dp(this, 8);
		btns.addView(btfuzhi, blp);
		LinearLayout.LayoutParams blp2 = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
		blp2.leftMargin = Codes.dp(this, 8);
		btns.addView(btchongqi, blp2);
		root.addView(btns);

		btfuzhi.setOnClickListener(new View.OnClickListener() {
			@Override
			public void onClick(View view) {
				try {
					android.content.ClipboardManager c = (android.content.ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
					c.setPrimaryClip(ClipData.newPlainText("crash", chuanzhi));
					Codes.toast(activitycuowu.this, getString(R.string.copied));
				} catch (Exception e) {
					LogDog.e("activitycuowu.copy", e);
				}
			}
		});
		btchongqi.setOnClickListener(new View.OnClickListener() {
			@Override
			public void onClick(View view) {
				try {
					Intent intent = getPackageManager().getLaunchIntentForPackage(getPackageName());
					if (intent != null) {
						intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP);
						startActivity(intent);
					}
					finish();
				} catch (Exception e) {
					LogDog.e("activitycuowu.restart", e);
				}
			}
		});
		setContentView(root);
	}

	private TextView makeButton(String text) {
		TextView b = new TextView(this);
		b.setText(text);
		b.setTextSize(15);
		b.setTextColor(Color.WHITE);
		b.setGravity(Gravity.CENTER);
		b.setPadding(Codes.dp(this, 16), Codes.dp(this, 12), Codes.dp(this, 16), Codes.dp(this, 12));
		b.setBackground(Skin.roundRect(0xFF1976D2, Codes.dp(this, 22)));
		return b;
	}
}