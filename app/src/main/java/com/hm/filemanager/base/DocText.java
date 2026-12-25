package com.hm.filemanager.base;

import android.graphics.Typeface;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.StyleSpan;

public class DocText {

	private DocText() {
	}

	public static CharSequence format(String raw) {
		if (raw == null) {
			return "";
		}
		if (raw.indexOf("**") < 0) {
			return raw;
		}
		SpannableStringBuilder builder = new SpannableStringBuilder();
		int position = 0;
		while (position < raw.length()) {
			int start = raw.indexOf("**", position);
			if (start < 0) {
				builder.append(raw, position, raw.length());
				break;
			}
			builder.append(raw, position, start);
			int end = raw.indexOf("**", start + 2);
			if (end < 0) {
				builder.append(raw, start, raw.length());
				break;
			}
			int spanStart = builder.length();
			builder.append(raw, start + 2, end);
			if (builder.length() > spanStart) {
				builder.setSpan(new StyleSpan(Typeface.BOLD), spanStart, builder.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
			}
			position = end + 2;
		}
		return builder;
	}
}