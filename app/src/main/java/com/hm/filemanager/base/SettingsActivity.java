package com.hm.filemanager.base;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.DialogInterface;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CompoundButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;

import com.hm.filemanager.R;

public class SettingsActivity extends Activity {

	private LinearLayout rowTheme, rowAccent, rowLang, rowGridCols, rowIconScale, rowOpenMode;

	@Override
	protected void attachBaseContext(Context newBase) {
		super.attachBaseContext(LocaleHelper.wrap(newBase));
	}

	@Override
	protected void onCreate(Bundle savedInstanceState) {
		setTheme(Prefs.isDark(this) ? R.style.AppThemeDark : R.style.AppThemeLight);
		super.onCreate(savedInstanceState);
		Skin.applyStatusBar(this);
		int accent = Skin.accent(this);

		LinearLayout root = Ui.root(this);
		root.addView(Ui.header(this, getString(R.string.settings_title), new View.OnClickListener() {
			@Override
			public void onClick(View v) {
				finish();
			}
		}));

		ScrollView sv = new ScrollView(this);
		LinearLayout box = new LinearLayout(this);
		box.setOrientation(LinearLayout.VERTICAL);
		int bottom = Codes.dp(this, 24);
		box.setPadding(0, 0, 0, bottom);

		box.addView(Ui.section(this, R.string.set_appearance));

		rowTheme = Ui.row(this, getString(R.string.set_theme), themeLabel(Prefs.theme(this)), new View.OnClickListener() {
			@Override
			public void onClick(View v) {
				showThemeDialog();
			}
		});
		box.addView(rowTheme);

		rowAccent = Ui.row(this, getString(R.string.set_accent), accentLabel(Prefs.accent(this)), new View.OnClickListener() {
			@Override
			public void onClick(View v) {
				showAccentDialog();
			}
		});
		box.addView(rowAccent);

		rowLang = Ui.row(this, getString(R.string.set_language), langLabel(Prefs.lang(this)), new View.OnClickListener() {
			@Override
			public void onClick(View v) {
				showLangDialog();
			}
		});
		box.addView(rowLang);

		rowGridCols = Ui.row(this, getString(R.string.set_grid_cols), gridColsLabel(Prefs.gridCols(this)), new View.OnClickListener() {
			@Override
			public void onClick(View v) {
				showGridColsDialog();
			}
		});
		box.addView(rowGridCols);

		rowIconScale = Ui.row(this, getString(R.string.set_icon_scale), iconScaleLabel(Prefs.iconScale(this)), new View.OnClickListener() {
			@Override
			public void onClick(View v) {
				showIconScaleDialog();
			}
		});
		box.addView(rowIconScale);

		box.addView(Ui.divider(this));

		box.addView(Ui.section(this, R.string.set_files));

		box.addView(switchRow(R.string.set_recycle, R.string.set_recycle_desc, Prefs.recycle(this), new CompoundButton.OnCheckedChangeListener() {
			@Override
			public void onCheckedChanged(CompoundButton b, boolean checked) {
				Prefs.setRecycle(SettingsActivity.this, checked);
				LogDog.op("SETTING", "recycle=" + checked);
			}
		}));

		box.addView(switchRow(R.string.set_hidden, 0, Prefs.hidden(this), new CompoundButton.OnCheckedChangeListener() {
			@Override
			public void onCheckedChanged(CompoundButton b, boolean checked) {
				Prefs.setHidden(SettingsActivity.this, checked);
				LogDog.op("SETTING", "hidden=" + checked);
			}
		}));

		box.addView(switchRow(R.string.set_multithread_copy, R.string.set_multithread_copy_desc, Prefs.multiCopy(this), new CompoundButton.OnCheckedChangeListener() {
			@Override
			public void onCheckedChanged(CompoundButton b, boolean checked) {
				Prefs.setMultiCopy(SettingsActivity.this, checked);
				LogDog.op("SETTING", "multi_copy=" + checked);
			}
		}));

		box.addView(switchRow(R.string.set_multithread_delete, R.string.set_multithread_delete_desc, Prefs.multiDelete(this), new CompoundButton.OnCheckedChangeListener() {
			@Override
			public void onCheckedChanged(CompoundButton b, boolean checked) {
				Prefs.setMultiDelete(SettingsActivity.this, checked);
				LogDog.op("SETTING", "multi_delete=" + checked);
			}
		}));

		box.addView(switchRow(R.string.set_multithread_recycle, R.string.set_multithread_recycle_desc, Prefs.multiRecycle(this), new CompoundButton.OnCheckedChangeListener() {
			@Override
			public void onCheckedChanged(CompoundButton b, boolean checked) {
				Prefs.setMultiRecycle(SettingsActivity.this, checked);
				LogDog.op("SETTING", "multi_recycle=" + checked);
			}
		}));

		box.addView(switchRow(R.string.set_multithread_extract, R.string.set_multithread_extract_desc, Prefs.extractMulti(this), new CompoundButton.OnCheckedChangeListener() {
			@Override
			public void onCheckedChanged(CompoundButton b, boolean checked) {
				Prefs.setExtractMulti(SettingsActivity.this, checked);
				LogDog.op("SETTING", "archive_extract_multi=" + checked);
			}
		}));

		box.addView(switchRow(R.string.set_multithread_compress, R.string.set_multithread_compress_desc, Prefs.compressMulti(this), new CompoundButton.OnCheckedChangeListener() {
			@Override
			public void onCheckedChanged(CompoundButton b, boolean checked) {
				Prefs.setCompressMulti(SettingsActivity.this, checked);
				LogDog.op("SETTING", "archive_compress_multi=" + checked);
			}
		}));

		box.addView(switchRow(R.string.set_media_refresh, R.string.set_media_refresh_desc, Prefs.mediaRefresh(this), new CompoundButton.OnCheckedChangeListener() {
			@Override
			public void onCheckedChanged(CompoundButton b, boolean checked) {
				Prefs.setMediaRefresh(SettingsActivity.this, checked);
				LogDog.op("SETTING", "media_refresh=" + checked);
			}
		}));

		box.addView(switchRow(R.string.set_media_delete, R.string.set_media_delete_desc, Prefs.mediaDelete(this), new CompoundButton.OnCheckedChangeListener() {
			@Override
			public void onCheckedChanged(CompoundButton b, boolean checked) {
				Prefs.setMediaDelete(SettingsActivity.this, checked);
				LogDog.op("SETTING", "media_delete=" + checked);
			}
		}));

		rowOpenMode = Ui.row(this, getString(R.string.set_open_mode),
			openModeLabel(Prefs.openMode(this)) + "\n" + getString(R.string.set_open_mode_desc),
			new View.OnClickListener() {
				@Override
				public void onClick(View v) {
					showOpenModeDialog();
				}
			});
		box.addView(rowOpenMode);

		box.addView(Ui.divider(this));

		box.addView(Ui.section(this, R.string.set_thumb));

		box.addView(switchRow(R.string.set_thumb_img, 0, Prefs.thumbImg(this), new CompoundButton.OnCheckedChangeListener() {
			@Override
			public void onCheckedChanged(CompoundButton b, boolean checked) {
				Prefs.setThumbImg(SettingsActivity.this, checked);
				ThumbLoader.get(SettingsActivity.this).invalidate();
			}
		}));

		box.addView(switchRow(R.string.set_thumb_video, 0, Prefs.thumbVid(this), new CompoundButton.OnCheckedChangeListener() {
			@Override
			public void onCheckedChanged(CompoundButton b, boolean checked) {
				Prefs.setThumbVid(SettingsActivity.this, checked);
				ThumbLoader.get(SettingsActivity.this).invalidate();
			}
		}));

		box.addView(Ui.divider(this));

		box.addView(Ui.section(this, R.string.set_data));

		box.addView(Ui.row(this, getString(R.string.set_clear_thumb), "", new View.OnClickListener() {
			@Override
			public void onClick(View v) {
				Codes.confirm(SettingsActivity.this, getString(R.string.confirm_clear_title),
					getString(R.string.set_clear_thumb_confirm), getString(R.string.ok),
					new DialogInterface.OnClickListener() {
						@Override
						public void onClick(DialogInterface d, int w) {
							ThumbLoader.get(SettingsActivity.this).clearCache();
							LogDog.op("SETTING", "清空缩略图缓存");
							Codes.toast(SettingsActivity.this, getString(R.string.set_clear_thumb_done));
						}
					});
			}
		}));

		box.addView(Ui.row(this, getString(R.string.set_clear_log), "", new View.OnClickListener() {
			@Override
			public void onClick(View v) {
				Codes.confirm(SettingsActivity.this, getString(R.string.confirm_clear_title),
					getString(R.string.set_clear_log_confirm), getString(R.string.ok),
					new DialogInterface.OnClickListener() {
						@Override
						public void onClick(DialogInterface d, int w) {
							LogDog.clear();
							LogDog.op("SETTING", "用户清空操作日志");
							Codes.toast(SettingsActivity.this, getString(R.string.set_clear_log_done));
						}
					});
			}
		}));

		box.addView(Ui.divider(this));

		sv.addView(box, new ScrollView.LayoutParams(Ui.MATCH, Ui.WRAP));
		root.addView(sv, new LinearLayout.LayoutParams(Ui.MATCH, 0, 1f));
		setContentView(root);
	}

	private View switchRow(int titleRes, int descRes, boolean checked, CompoundButton.OnCheckedChangeListener l) {
		LinearLayout r = new LinearLayout(this);
		r.setOrientation(LinearLayout.HORIZONTAL);
		r.setGravity(android.view.Gravity.CENTER_VERTICAL);
		int hp = Codes.dp(this, 16);
		int vp = Codes.dp(this, 10);
		r.setPadding(hp, vp, hp, vp);
		LinearLayout col = new LinearLayout(this);
		col.setOrientation(LinearLayout.VERTICAL);
		TextView t = new TextView(this);
		t.setText(titleRes);
		t.setTextSize(15);
		t.setTextColor(Skin.text(this));
		col.addView(t);
		if (descRes != 0) {
			TextView d = new TextView(this);
			d.setText(descRes);
			d.setTextSize(12);
			d.setTextColor(Skin.textSecondary(this));
			LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(Ui.MATCH, Ui.WRAP);
			dlp.topMargin = Codes.dp(this, 3);
			col.addView(d, dlp);
		}
		r.addView(col, new LinearLayout.LayoutParams(0, Ui.WRAP, 1f));
		Switch sw = new Switch(this);
		sw.setChecked(checked);
		sw.setOnCheckedChangeListener(l);
		r.addView(sw, new LinearLayout.LayoutParams(Ui.WRAP, Ui.WRAP));
		return r;
	}

	private String themeLabel(int v) {
		if (v == 1) {
			return getString(R.string.theme_light);
		}
		if (v == 2) {
			return getString(R.string.theme_dark);
		}
		return getString(R.string.theme_system);
	}

	private String accentLabel(int v) {
		if (v == 1) return getString(R.string.accent_green);
		if (v == 2) return getString(R.string.accent_purple);
		if (v == 3) return getString(R.string.accent_orange);
		if (v == 4) return getString(R.string.accent_teal);
		if (v == 5) return getString(R.string.accent_pink);
		return getString(R.string.accent_blue);
	}

	private String langLabel(String lang) {
		if ("zh-CN".equals(lang)) return "简体中文";
		if ("zh-TW".equals(lang)) return "繁體中文";
		if ("en".equals(lang)) return "English";
		if ("ja".equals(lang)) return "日本語";
		if ("ko".equals(lang)) return "한국어";
		if ("ru".equals(lang)) return "Русский";
		return getString(R.string.lang_system);
	}

	private String openModeLabel(int v) {
		if (v == 1) return getString(R.string.open_file);
		if (v == 2) return getString(R.string.open_path);
		return getString(R.string.open_content);
	}

	private String gridColsLabel(int v) {
		if (v == 0) {
			return getString(R.string.grid_cols_auto);
		}
		return getString(R.string.grid_cols_count, v);
	}

	private String iconScaleLabel(float v) {
		return Math.round(v * 100f) + "%";
	}

	private void showThemeDialog() {
		final String[] opts = {getString(R.string.theme_system), getString(R.string.theme_light), getString(R.string.theme_dark)};
		new AlertDialog.Builder(this)
			.setTitle(R.string.set_theme)
			.setSingleChoiceItems(opts, Prefs.theme(this), new DialogInterface.OnClickListener() {
				@Override
				public void onClick(DialogInterface d, int which) {
					d.dismiss();
					Prefs.setTheme(SettingsActivity.this, which);
					LogDog.op("SETTING", "theme=" + which);
					recreate();
				}
			})
			.show();
	}

	private void showAccentDialog() {
		final String[] opts = {
			getString(R.string.accent_blue), getString(R.string.accent_green), getString(R.string.accent_purple),
			getString(R.string.accent_orange), getString(R.string.accent_teal), getString(R.string.accent_pink)
		};
		new AlertDialog.Builder(this)
			.setTitle(R.string.set_accent)
			.setSingleChoiceItems(opts, Prefs.accent(this), new DialogInterface.OnClickListener() {
				@Override
				public void onClick(DialogInterface d, int which) {
					d.dismiss();
					Prefs.setAccent(SettingsActivity.this, which);
					LogDog.op("SETTING", "accent=" + which);
					recreate();
				}
			})
			.show();
	}

	private void showLangDialog() {
		final String[] values = {"", "zh-CN", "zh-TW", "en", "ja", "ko", "ru"};
		final String[] labels = {
			getString(R.string.lang_system), "简体中文", "繁體中文", "English", "日本語", "한국어", "Русский"
		};
		String cur = Prefs.lang(this);
		int checked = 0;
		for (int i = 0; i < values.length; i++) {
			if (values[i].equals(cur)) {
				checked = i;
				break;
			}
		}
		new AlertDialog.Builder(this)
			.setTitle(R.string.set_language)
			.setSingleChoiceItems(labels, checked, new DialogInterface.OnClickListener() {
				@Override
				public void onClick(DialogInterface d, int which) {
					d.dismiss();
					Prefs.setLang(SettingsActivity.this, values[which]);
					LogDog.op("SETTING", "lang=" + values[which]);
					recreate();
				}
			})
			.show();
	}

	private void showGridColsDialog() {
		final int[] values = {0, 2, 3, 4, 5};
		final String[] opts = {
			getString(R.string.grid_cols_auto),
			getString(R.string.grid_cols_count, 2),
			getString(R.string.grid_cols_count, 3),
			getString(R.string.grid_cols_count, 4),
			getString(R.string.grid_cols_count, 5)
		};
		int cur = Prefs.gridCols(this);
		int checked = 0;
		for (int i = 0; i < values.length; i++) {
			if (values[i] == cur) {
				checked = i;
				break;
			}
		}
		new AlertDialog.Builder(this)
			.setTitle(R.string.set_grid_cols)
			.setSingleChoiceItems(opts, checked, new DialogInterface.OnClickListener() {
				@Override
				public void onClick(DialogInterface d, int which) {
					d.dismiss();
					Prefs.setGridCols(SettingsActivity.this, values[which]);
					LogDog.op("SETTING", "grid_cols=" + values[which]);
					Ui.setRowSubtitle(rowGridCols, gridColsLabel(values[which]));
				}
			})
			.show();
	}

	private void showIconScaleDialog() {
		final int minPct = 40;
		final int maxPct = 100;
		int cur = Math.round(Prefs.iconScale(this) * 100f);
		if (cur < minPct) cur = minPct;
		if (cur > maxPct) cur = maxPct;

		LinearLayout box = new LinearLayout(this);
		box.setOrientation(LinearLayout.VERTICAL);
		int hp = Codes.dp(this, 20);
		box.setPadding(hp, Codes.dp(this, 8), hp, 0);

		final TextView value = new TextView(this);
		value.setTextSize(16);
		value.setTextColor(Skin.text(this));
		value.setText(iconScaleLabel(cur / 100f));
		box.addView(value);

		final SeekBar bar = new SeekBar(this);
		bar.setMax(maxPct - minPct);
		bar.setProgress(cur - minPct);
		box.addView(bar);

		LinearLayout previewRow = new LinearLayout(this);
		previewRow.setOrientation(LinearLayout.HORIZONTAL);
		previewRow.setGravity(android.view.Gravity.CENTER);
		int pr = Codes.dp(this, 8);
		previewRow.setPadding(0, pr, 0, pr);
		final ImageView pvArchive = previewIcon(FileItem.TYPE_ARCHIVE, 0xFFFB8C00, cur / 100f);
		final ImageView pvDoc = previewIcon(FileItem.TYPE_DOC, 0xFF1E88E5, cur / 100f);
		final ImageView pvText = previewIcon(FileItem.TYPE_TEXT, 0xFF78909C, cur / 100f);
		previewRow.addView(pvArchive);
		previewRow.addView(pvDoc);
		previewRow.addView(pvText);
		box.addView(previewRow);

		TextView desc = new TextView(this);
		desc.setText(R.string.set_icon_scale_desc);
		desc.setTextSize(12);
		desc.setTextColor(Skin.textSecondary(this));
		box.addView(desc);

		bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
			@Override
			public void onProgressChanged(SeekBar sb, int progress, boolean fromUser) {
				int pct = minPct + progress;
				float scale = pct / 100f;
				value.setText(iconScaleLabel(scale));
				pvArchive.setImageDrawable(new TypeIconDrawable(SettingsActivity.this, FileItem.TYPE_ARCHIVE, 0xFFFB8C00, scale));
				pvDoc.setImageDrawable(new TypeIconDrawable(SettingsActivity.this, FileItem.TYPE_DOC, 0xFF1E88E5, scale));
				pvText.setImageDrawable(new TypeIconDrawable(SettingsActivity.this, FileItem.TYPE_TEXT, 0xFF78909C, scale));
			}

			@Override
			public void onStartTrackingTouch(SeekBar sb) {
			}

			@Override
			public void onStopTrackingTouch(SeekBar sb) {
			}
		});

		new AlertDialog.Builder(this)
			.setTitle(R.string.set_icon_scale)
			.setView(box)
			.setNegativeButton(R.string.cancel, null)
			.setPositiveButton(R.string.ok, new DialogInterface.OnClickListener() {
				@Override
				public void onClick(DialogInterface d, int which) {
					int pct = minPct + bar.getProgress();
					float scale = pct / 100f;
					Prefs.setIconScale(SettingsActivity.this, scale);
					LogDog.op("SETTING", "icon_scale=" + pct);
					Ui.setRowSubtitle(rowIconScale, iconScaleLabel(scale));
				}
			})
			.show();
	}

	private ImageView previewIcon(int type, int color, float scale) {
		ImageView iv = new ImageView(this);
		int size = Codes.dp(this, 44);
		LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(size, size);
		lp.leftMargin = Codes.dp(this, 8);
		lp.rightMargin = Codes.dp(this, 8);
		iv.setLayoutParams(lp);
		int pad = Codes.dp(this, 2);
		iv.setPadding(pad, pad, pad, pad);
		iv.setScaleType(ImageView.ScaleType.FIT_XY);
		iv.setImageDrawable(new TypeIconDrawable(this, type, color, scale));
		return iv;
	}

	private void showOpenModeDialog() {
		final String[] opts = {
			getString(R.string.open_content),
			getString(R.string.open_file),
			getString(R.string.open_path)
		};
		new AlertDialog.Builder(this)
			.setTitle(R.string.set_open_mode)
			.setSingleChoiceItems(opts, Prefs.openMode(this), new DialogInterface.OnClickListener() {
				@Override
				public void onClick(DialogInterface d, int which) {
					d.dismiss();
					Prefs.setOpenMode(SettingsActivity.this, which);
					LogDog.op("SETTING", "open_mode=" + which);
					Ui.setRowSubtitle(rowOpenMode, openModeLabel(which) + "\n" + getString(R.string.set_open_mode_desc));
				}
			})
			.show();
	}
}