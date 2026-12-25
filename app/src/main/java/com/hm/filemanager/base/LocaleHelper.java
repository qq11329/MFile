package com.hm.filemanager.base;

import android.content.Context;
import android.content.res.Configuration;

import java.util.Locale;

public class LocaleHelper {

	private LocaleHelper() {
	}

	public static Context wrap(Context base) {
		try {
			String lang = Prefs.lang(base);
			if (lang == null || lang.length() == 0) {

				Locale sys = base.getResources().getConfiguration().locale;
				if (sys != null) {
					Locale.setDefault(sys);
				}
				return base;
			}
			Locale l;
			if (lang.equals("zh-CN")) {
				l = Locale.SIMPLIFIED_CHINESE;
			} else if (lang.equals("zh-TW")) {
				l = Locale.TRADITIONAL_CHINESE;
			} else if (lang.equals("en")) {
				l = Locale.ENGLISH;
			} else if (lang.equals("ja")) {
				l = Locale.JAPANESE;
			} else if (lang.equals("ko")) {
				l = Locale.KOREAN;
			} else if (lang.equals("ru")) {
				l = new Locale("ru");
			} else {
				return base;
			}
			Locale.setDefault(l);
			Configuration cfg = new Configuration(base.getResources().getConfiguration());
			cfg.setLocale(l);
			return base.createConfigurationContext(cfg);
		} catch (Exception e) {
			LogDog.e("LocaleHelper.wrap", e);
			return base;
		}
	}

	public static String docLang(Context c) {
		try {
			String l = c.getResources().getConfiguration().locale.getLanguage();
			if ("zh".equals(l)) {
				return "zh";
			}
		} catch (Exception e) {
			LogDog.e("LocaleHelper.docLang", e);
		}
		return "en";
	}
}