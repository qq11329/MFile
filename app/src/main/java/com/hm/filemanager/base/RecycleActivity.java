package com.hm.filemanager.base;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.DialogInterface;
import android.graphics.Typeface;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;

import com.hm.filemanager.R;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class RecycleActivity extends Activity {

	private final ArrayList<RecycleBin.Entry> entries = new ArrayList<RecycleBin.Entry>();
	private ExecutorService exec;
	private BusyBarHelper busyBar;
	private ListView listView;
	private TextView emptyView;
	private EntryAdapter adapter;

	@Override
	protected void attachBaseContext(Context newBase) {
		super.attachBaseContext(LocaleHelper.wrap(newBase));
	}

	@Override
	protected void onCreate(Bundle savedInstanceState) {
		setTheme(Prefs.isDark(this) ? R.style.AppThemeDark : R.style.AppThemeLight);
		super.onCreate(savedInstanceState);
		Skin.applyStatusBar(this);
		exec = Executors.newSingleThreadExecutor();

		LinearLayout root = Ui.root(this);
		LinearLayout header = Ui.header(this, getString(R.string.recycle_title), new View.OnClickListener() {
			@Override
			public void onClick(View v) {
				finish();
			}
		});
		TextView btnEmpty = Ui.headerButton(this, getString(R.string.recycle_empty_btn), new View.OnClickListener() {
			@Override
			public void onClick(View v) {
				confirmEmpty();
			}
		});
		header.addView(btnEmpty, new LinearLayout.LayoutParams(Ui.WRAP, Ui.MATCH));
		root.addView(header);
		busyBar = new BusyBarHelper(this, Skin.accent(this));
		root.addView(busyBar.bar, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Codes.dp(this, 2)));

		FrameLayout body = new FrameLayout(this);
		listView = new ListView(this);
		listView.setDivider(null);
		listView.setDividerHeight(0);
		listView.setCacheColorHint(0);
		adapter = new EntryAdapter();
		listView.setAdapter(adapter);
		body.addView(listView, new FrameLayout.LayoutParams(Ui.MATCH, Ui.MATCH));

		emptyView = new TextView(this);
		emptyView.setGravity(Gravity.CENTER);
		emptyView.setTextSize(14);
		emptyView.setTextColor(Skin.textSecondary(this));
		emptyView.setText(R.string.recycle_empty);
		body.addView(emptyView, new FrameLayout.LayoutParams(Ui.MATCH, Ui.MATCH));

		root.addView(body, new LinearLayout.LayoutParams(Ui.MATCH, 0, 1f));
		setContentView(root);
	}

	@Override
	protected void onResume() {
		super.onResume();
		reload();
	}

	@Override
	protected void onDestroy() {
		super.onDestroy();
		OpProgress.clear(this);
		if (busyBar != null) {
			busyBar.detach();
		}
		try {
			exec.shutdownNow();
		} catch (Exception e) {
			LogDog.e("RecycleActivity.onDestroy", e);
		}
	}

	private void reportTaskError(String tag, String detail) {
		if ("recycle-op".equals(tag)) {
			TaskError.severe(RecycleActivity.this, getString(R.string.task_recycle), detail);
		} else {
			TaskError.notice(RecycleActivity.this,
				getString(R.string.task_failed_short, getString(R.string.task_recycle)), detail);
		}
	}

	private void runTask(final String tag, final Runnable work) {
		BusyTracker.begin(tag);
		try {
			exec.execute(new Runnable() {
				@Override
				public void run() {
					BusyTracker.registerThread(Thread.currentThread());
					try {
						work.run();
					} catch (Throwable t) {
						LogDog.e("Recycle." + tag, t);
						reportTaskError(tag, TaskError.describe(t));
					} finally {
						BusyTracker.unregisterThread(Thread.currentThread());
						BusyTracker.end(tag);
					}
				}
			});
		} catch (Exception e) {
			BusyTracker.end(tag);
			LogDog.e("Recycle.runTask", e);
			reportTaskError(tag, TaskError.describe(e));
		}
	}

	private void reload() {
		runTask("recycle-load", new Runnable() {
			@Override
			public void run() {
				final List<RecycleBin.Entry> list = RecycleBin.listEntries(RecycleActivity.this);
				runOnUiThread(new Runnable() {
					@Override
					public void run() {
						entries.clear();
						entries.addAll(list);
						adapter.notifyDataSetChanged();
						emptyView.setVisibility(entries.isEmpty() ? View.VISIBLE : View.GONE);
					}
				});
			}
		});
	}

	private void showEntryDialog(final RecycleBin.Entry e) {
		final String[] opts = {
			getString(R.string.recycle_delete),
			getString(R.string.cancel)
		};
		Ui.choice(this, e.name, getString(R.string.recycle_deleted_at) + ": " + Codes.formatTime(e.time),
			opts, -1, new DialogInterface.OnClickListener() {
				@Override
				public void onClick(DialogInterface d, int which) {
					if (which == 0) {
						confirmPurge(e);
					}
				}
			});
	}

	private void confirmPurge(final RecycleBin.Entry e) {
		Codes.confirm(this, getString(R.string.recycle_delete), getString(R.string.recycle_item_deleted),
			getString(R.string.ok), new DialogInterface.OnClickListener() {
				@Override
				public void onClick(DialogInterface d, int w) {
					Codes.recycleGuard(RecycleActivity.this, new Runnable() {
						@Override
						public void run() {
							if (e.storedFile() != null && FileOps.isPathBusy(e.storedFile().getAbsolutePath())) {
								Codes.alert(RecycleActivity.this, getString(R.string.op_busy_title), getString(R.string.op_path_busy));
								return;
							}
							BusyTracker.resetStop();
							final OpProgress progress = OpProgress.show(RecycleActivity.this, getString(R.string.recycle_delete));
							runTask("recycle-op", new Runnable() {
								@Override
								public void run() {
									final StringBuilder msg = new StringBuilder();
									final boolean ok = RecycleBin.purge(e, msg, Prefs.mediaDelete(RecycleActivity.this), Prefs.multiDelete(RecycleActivity.this), progress);
									runOnUiThread(new Runnable() {
										@Override
										public void run() {
											if (progress != null) {
												progress.finish();
											}
											if (!ok) {
												String d = msg.toString();
												TaskError.severe(RecycleActivity.this, getString(R.string.task_recycle),
													getString(R.string.failed) + (d.length() > 0 ? ": " + d : ""));
											}
											reload();
										}
									});
								}
							});
						}
					});
				}
			});
	}

	private void confirmEmpty() {
		if (entries.isEmpty()) {
			return;
		}
		Codes.confirm(this, getString(R.string.recycle_empty_btn), getString(R.string.recycle_empty_confirm),
			getString(R.string.ok), new DialogInterface.OnClickListener() {
				@Override
				public void onClick(DialogInterface d, int w) {
					Codes.recycleGuard(RecycleActivity.this, new Runnable() {
						@Override
						public void run() {
							for (int i = 0; i < entries.size(); i++) {
								File sf = entries.get(i).storedFile();
								if (sf != null && FileOps.isPathBusy(sf.getAbsolutePath())) {
									Codes.alert(RecycleActivity.this, getString(R.string.op_busy_title), getString(R.string.op_path_busy));
									return;
								}
							}
							BusyTracker.resetStop();
							final OpProgress progress = OpProgress.show(RecycleActivity.this, getString(R.string.recycle_empty_btn));
							runTask("recycle-op", new Runnable() {
								@Override
								public void run() {
									final boolean ok = RecycleBin.emptyAll(RecycleActivity.this, Prefs.mediaDelete(RecycleActivity.this), Prefs.multiDelete(RecycleActivity.this), progress);
									runOnUiThread(new Runnable() {
										@Override
										public void run() {
											if (progress != null) {
												progress.finish();
											}
											if (!ok) {
												TaskError.severe(RecycleActivity.this, getString(R.string.task_recycle), getString(R.string.failed));
											}
											reload();
										}
									});
								}
							});
						}
					});
				}
			});
	}

	private void copyLine(String path) {
		try {
			android.content.ClipboardManager cm = (android.content.ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
			cm.setPrimaryClip(android.content.ClipData.newPlainText("path", path));
			Codes.toast(this, getString(R.string.copied));
		} catch (Exception e) {
			LogDog.e("RecycleActivity.copy", e);
		}
	}

	class EntryAdapter extends BaseAdapter {

		@Override
		public int getCount() {
			return entries.size();
		}

		@Override
		public Object getItem(int position) {
			return entries.get(position);
		}

		@Override
		public long getItemId(int position) {
			return position;
		}

		@Override
		public View getView(int position, View convertView, ViewGroup parent) {
			LinearLayout row;
			Holder h;
			if (convertView == null) {
				row = new LinearLayout(RecycleActivity.this);
				row.setOrientation(LinearLayout.HORIZONTAL);
				row.setGravity(Gravity.CENTER_VERTICAL);
				int hp = Codes.dp(RecycleActivity.this, 14);
				int vp = Codes.dp(RecycleActivity.this, 10);
				row.setPadding(hp, vp, hp, vp);
				Ui.ripple(row);
				h = new Holder();
				h.icon = new ImageView(RecycleActivity.this);
				int s = Codes.dp(RecycleActivity.this, 28);
				h.icon.setPadding(Codes.dp(RecycleActivity.this, 2), Codes.dp(RecycleActivity.this, 2), Codes.dp(RecycleActivity.this, 2), Codes.dp(RecycleActivity.this, 2));
				row.addView(h.icon, new LinearLayout.LayoutParams(s, s));
				LinearLayout col = new LinearLayout(RecycleActivity.this);
				col.setOrientation(LinearLayout.VERTICAL);
				LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(0, Ui.WRAP, 1f);
				clp.leftMargin = Codes.dp(RecycleActivity.this, 12);
				h.name = new TextView(RecycleActivity.this);
				h.name.setTextSize(15);
				h.name.setSingleLine(true);
				h.name.setEllipsize(TextUtils.TruncateAt.MIDDLE);
				col.addView(h.name);
				h.path = new TextView(RecycleActivity.this);
				h.path.setTextSize(12);
				h.path.setSingleLine(true);
				h.path.setEllipsize(TextUtils.TruncateAt.MIDDLE);
				LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(Ui.MATCH, Ui.WRAP);
				plp.topMargin = Codes.dp(RecycleActivity.this, 2);
				col.addView(h.path, plp);
				h.meta = new TextView(RecycleActivity.this);
				h.meta.setTextSize(11);
				LinearLayout.LayoutParams mlp = new LinearLayout.LayoutParams(Ui.MATCH, Ui.WRAP);
				mlp.topMargin = Codes.dp(RecycleActivity.this, 2);
				col.addView(h.meta, mlp);
				row.addView(col, clp);
				row.setTag(h);
			} else {
				row = (LinearLayout) convertView;
				h = (Holder) row.getTag();
			}
			final RecycleBin.Entry e = entries.get(position);
			h.name.setText(e.name);
			h.name.setTextColor(Skin.text(RecycleActivity.this));
			h.path.setText(e.originalPath);
			h.path.setTextColor(Skin.textSecondary(RecycleActivity.this));
			h.meta.setText(getString(R.string.recycle_deleted_at) + ": " + Codes.formatTime(e.time) + "  ·  "
				+ (e.isDir ? getString(R.string.prop_type_dir) : Codes.formatSize(e.size)));
			h.meta.setTextColor(Skin.textSecondary(RecycleActivity.this));
			h.icon.setImageResource(e.isDir ? R.drawable.ic_folder : R.drawable.ic_file);
			h.icon.setColorFilter(e.isDir ? Skin.accent(RecycleActivity.this) : Skin.textSecondary(RecycleActivity.this));
			row.setOnClickListener(new View.OnClickListener() {
				@Override
				public void onClick(View v) {
					showEntryDialog(e);
				}
			});
			row.setOnLongClickListener(new View.OnLongClickListener() {
				@Override
				public boolean onLongClick(View v) {
					copyLine(e.originalPath);
					return true;
				}
			});
			return row;
		}

		class Holder {
			ImageView icon;
			TextView name;
			TextView path;
			TextView meta;
		}
	}
}
