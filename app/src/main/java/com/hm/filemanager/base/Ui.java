package com.hm.filemanager.base;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.graphics.Color;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.hm.filemanager.R;

public class Ui {

	private Ui() {
	}

	public static int MATCH = ViewGroup.LayoutParams.MATCH_PARENT;
	public static int WRAP = ViewGroup.LayoutParams.WRAP_CONTENT;

	public static void ripple(View v) {
		try {
			TypedValue tv = new TypedValue();
			if (v.getContext().getTheme().resolveAttribute(android.R.attr.selectableItemBackground, tv, true)) {
				v.setBackgroundResource(tv.resourceId);
			}
		} catch (Exception e) {
			LogDog.e("Ui.ripple", e);
		}
	}

	public static LinearLayout root(Activity a) {
		LinearLayout r = new LinearLayout(a);
		r.setOrientation(LinearLayout.VERTICAL);
		r.setBackgroundColor(Skin.bg(a));
		r.setLayoutParams(new ViewGroup.LayoutParams(MATCH, MATCH));
		return r;
	}

	public static LinearLayout header(Activity a, String title, View.OnClickListener onBack) {
		LinearLayout h = new LinearLayout(a);
		h.setOrientation(LinearLayout.HORIZONTAL);
		h.setGravity(Gravity.CENTER_VERTICAL);
		h.setBackgroundColor(Skin.accent(a));
		h.setLayoutParams(new LinearLayout.LayoutParams(MATCH, Codes.dp(a, 56)));
		int pad = Codes.dp(a, 10);
		if (onBack != null) {
			ImageView back = new ImageView(a);
			back.setImageResource(R.drawable.ic_arrow_back);
			back.setColorFilter(Color.WHITE);
			back.setPadding(pad, pad, pad, pad);
			back.setOnClickListener(onBack);
			LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(Codes.dp(a, 44), Codes.dp(a, 44));
			blp.leftMargin = Codes.dp(a, 4);
			h.addView(back, blp);
		}
		TextView t = new TextView(a);
		t.setText(title);
		t.setTextColor(Color.WHITE);
		t.setTextSize(18);
		t.setSingleLine(true);
		t.setEllipsize(TextUtils.TruncateAt.END);
		LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(0, WRAP, 1f);
		if (onBack == null) {
			tlp.leftMargin = Codes.dp(a, 16);
		} else {
			tlp.leftMargin = Codes.dp(a, 4);
		}
		h.addView(t, tlp);
		return h;
	}

	public static TextView headerButton(Activity a, String text, View.OnClickListener l) {
		TextView t = new TextView(a);
		t.setText(text);
		t.setTextColor(Color.WHITE);
		t.setTextSize(14);
		t.setGravity(Gravity.CENTER);
		int hp = Codes.dp(a, 14);
		t.setPadding(hp, 0, hp, 0);
		t.setClickable(true);
		ripple(t);
		t.setOnClickListener(l);
		return t;
	}

	public static TextView section(Activity a, int textRes) {
		TextView tv = new TextView(a);
		tv.setText(textRes);
		tv.setTextSize(12);
		tv.setTextColor(Skin.accent(a));
		tv.getPaint().setFakeBoldText(true);
		int hp = Codes.dp(a, 16);
		int vp = Codes.dp(a, 10);
		tv.setPadding(hp, vp, hp, vp / 2);
		return tv;
	}

	public static LinearLayout row(Activity a, String title, String subtitle, View.OnClickListener l) {
		LinearLayout r = new LinearLayout(a);
		r.setOrientation(LinearLayout.VERTICAL);
		int hp = Codes.dp(a, 16);
		int vp = Codes.dp(a, 12);
		r.setPadding(hp, vp, hp, vp);
		TextView t = new TextView(a);
		t.setText(title);
		t.setTextSize(15);
		t.setTextColor(Skin.text(a));
		r.addView(t);
		TextView s = new TextView(a);
		s.setText(subtitle == null ? "" : subtitle);
		s.setTextSize(12);
		s.setTextColor(Skin.textSecondary(a));
		LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(MATCH, WRAP);
		slp.topMargin = Codes.dp(a, 3);
		r.addView(s, slp);
		r.setTag(s);
		if (l != null) {
			r.setClickable(true);
			ripple(r);
			r.setOnClickListener(l);
		}
		return r;
	}

	public static void setRowSubtitle(LinearLayout row, String text) {
		Object tag = row.getTag();
		if (tag instanceof TextView) {
			((TextView) tag).setText(text);
		}
	}

	public static View divider(Activity a) {
		View v = new View(a);
		LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(MATCH, Math.max(1, Codes.dp(a, 0.5f)));
		v.setLayoutParams(lp);
		v.setBackgroundColor(Skin.divider(a));
		return v;
	}

	public static AlertDialog choice(final Activity a, String title, String message, final String[] items,
									final int checkedIndex, final DialogInterface.OnClickListener onPick) {
		try {
			LinearLayout box = new LinearLayout(a);
			box.setOrientation(LinearLayout.VERTICAL);
			int m = Codes.dp(a, 20);
			box.setPadding(0, Codes.dp(a, 8), 0, Codes.dp(a, 8));
			if (message != null && message.length() > 0) {
				TextView msg = new TextView(a);
				msg.setText(message);
				msg.setTextSize(14);
				msg.setTextColor(Skin.textSecondary(a));
				msg.setPadding(m, Codes.dp(a, 4), m, Codes.dp(a, 8));
				box.addView(msg, new LinearLayout.LayoutParams(MATCH, WRAP));
			}
			if (items != null) {
				for (int i = 0; i < items.length; i++) {
					final int which = i;
					TextView row = new TextView(a);
					row.setTextSize(15);
					row.setSingleLine(false);
					row.setGravity(Gravity.CENTER_VERTICAL);
					int hp = Codes.dp(a, 20);
					int vp = Codes.dp(a, 13);
					row.setPadding(hp, vp, hp, vp);
					boolean checked = i == checkedIndex;
					row.setTextColor(checked ? Skin.accent(a) : Skin.text(a));
					row.setText(checked ? "✓  " + items[i] : items[i]);
					row.setClickable(true);
					ripple(row);
					row.setOnClickListener(new View.OnClickListener() {
						@Override
						public void onClick(View v) {
							AlertDialog d = (AlertDialog) v.getTag(R.id.tag_choice);
							try {
								if (onPick != null) {
									onPick.onClick(d, which);
								}
							} catch (Exception e) {
								LogDog.e("Ui.choice.onPick", e);
							}
							if (d != null && d.isShowing()) {
								d.dismiss();
							}
						}
					});
					box.addView(row, new LinearLayout.LayoutParams(MATCH, WRAP));
					row.setTag(R.id.tag_choice, null);
				}
			}
			ScrollView sv = new ScrollView(a);
			sv.addView(box, new ScrollView.LayoutParams(MATCH, WRAP));
			final AlertDialog dlg = new AlertDialog.Builder(a)
				.setTitle(title)
				.setView(sv)
				.setNegativeButton(com.hm.filemanager.R.string.cancel, null)
				.create();

			for (int i = 0; i < box.getChildCount(); i++) {
				View c = box.getChildAt(i);
				c.setTag(R.id.tag_choice, dlg);
			}
			dlg.show();
			return dlg;
		} catch (Exception e) {
			LogDog.e("Ui.choice", e);
			return null;
		}
	}
}
