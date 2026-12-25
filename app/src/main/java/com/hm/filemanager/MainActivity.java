package com.hm.filemanager;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.app.Dialog;
import android.content.ClipData;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.StatFs;
import android.os.StrictMode;
import android.text.InputType;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.text.style.UnderlineSpan;
import android.util.Base64;
import android.util.DisplayMetrics;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MenuItem;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.view.Window;
import android.view.WindowManager;
import android.view.inputmethod.InputMethodManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.PopupMenu;
import android.widget.RelativeLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.hm.filemanager.base.AboutActivity;
import com.hm.filemanager.base.ArchiveOps;
import com.hm.filemanager.base.Clip;
import com.hm.filemanager.base.Codes;
import com.hm.filemanager.base.BusyTracker;
import com.hm.filemanager.base.DocText;
import com.hm.filemanager.base.FileAdapter;
import com.hm.filemanager.base.FileItem;
import com.hm.filemanager.base.FileOps;
import com.hm.filemanager.base.FileProvider;
import com.hm.filemanager.base.FileTab;
import com.hm.filemanager.base.LocaleHelper;
import com.hm.filemanager.base.LogActivity;
import com.hm.filemanager.base.LogDog;
import com.hm.filemanager.base.OpProgress;
import com.hm.filemanager.base.Prefs;
import com.hm.filemanager.base.RecycleActivity;
import com.hm.filemanager.base.RecycleBin;
import com.hm.filemanager.base.SettingsActivity;
import com.hm.filemanager.base.Skin;
import com.hm.filemanager.base.TaskError;
import com.hm.filemanager.base.RecyclerFastScroller;
import com.hm.filemanager.base.ThumbLoader;
import com.hm.filemanager.base.ThinProgressBar;
import com.hm.filemanager.base.Ui;
import com.hm.filemanager.base.UsageBar;
import com.hm.filemanager.base.ViewerActivity;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.text.Collator;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import androidx.drawerlayout.widget.DrawerLayout;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.viewpager2.widget.ViewPager2;

public class MainActivity extends Activity implements FileAdapter.Host {

	private static final int REQ_PERM = 1001;

	private static final String AGREEMENT_VERSION = "1.0";

	private static final int EXTRACT_MODE_RULE = 0;
	private static final int EXTRACT_MODE_SAME = 1;
	private static final int EXTRACT_MODE_CUSTOM = 2;
	private static final double TAB_SWIPE_TAN60 = 1.7320508075688772d;

	private DrawerLayout root;
	private LinearLayout contentRoot, headerBar, normalBar, selectBar, barNormal, barSelect, tabStrip, drawer, pasteBar, permBox;
	private FrameLayout bottomBar;
	private View tabDivider, searchBar;
	private ThinProgressBar busyBar;
	private EditText etSearch;
	private boolean syncingSearch = false;
	private ViewPager2 pager;
	private PagerAdapter pagerAdapter;
	private boolean programmaticPager = false;

	private boolean userDraggingPager = false;
	private HorizontalScrollView tabScroll;
	private TextView tvTitle, tvSubtitle, tvSelCount, btnSelectAll, tvPaste, btnPasteCancel, tvPermTitle, tvPermMsg, btnGrant;
	private ImageView btnMenu, btnMore, btnSelClose;

	private final ArrayList<FileTab> tabs = new ArrayList<FileTab>();
	private int current = -1;
	private long tabSeq = 0;
	private ExecutorService opExec;
	private ExecutorService scanExec;
	private BusyTracker.Listener busyListener;
	private LinearLayout bookmarksBox;
	private TextView tvStorageUsed, tvStoragePct;
	private UsageBar usageBar;
	private boolean storageRefreshedForOpen = false;
	private long storageGen = 0;
	private boolean uiInited = false;
	private boolean skipFirstResumeRefresh = false;
	private String snapSig = "";
	private int snapGridCols = 0;
	private boolean pasteBusy = false;

	private final ArrayList<ImageView> bottomIcons = new ArrayList<ImageView>();
	private ImageView ivSortIndicator;
	private View cellSortIndicator;
	private final ArrayList<TextView> bottomLabels = new ArrayList<TextView>();
	private View renameCell, moreCell, cutCell, deleteCell;
	private boolean barArchiveMode = false;

	private boolean drawerOpen = false;
	private int touchSlop = 0;
	private boolean touchTracking = false;
	private boolean gestureDecided = false;
	private boolean pagerInputLocked = false;
	private float gestureDownX = 0f;
	private float gestureDownY = 0f;

	@Override
	public boolean dispatchTouchEvent(MotionEvent ev) {
		int action = ev.getActionMasked();
		if (action == MotionEvent.ACTION_DOWN) {
			if (pagerInputLocked && pager != null) {
				pager.setUserInputEnabled(true);
				pagerInputLocked = false;
			}
			touchTracking = true;
			gestureDecided = false;
			gestureDownX = ev.getX();
			gestureDownY = ev.getY();
		} else if (action == MotionEvent.ACTION_MOVE) {
			if (touchTracking && !gestureDecided && pager != null) {
				if (touchSlop <= 0) {
					touchSlop = ViewConfiguration.get(this).getScaledTouchSlop();
				}
				float dx = Math.abs(ev.getX() - gestureDownX);
				float dy = Math.abs(ev.getY() - gestureDownY);
				if (dx * dx + dy * dy >= touchSlop * touchSlop) {
					gestureDecided = true;

					if (!(dx > dy * TAB_SWIPE_TAN60)) {
						pagerInputLocked = true;
						pager.setUserInputEnabled(false);
					}
				}
			}
		} else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
			touchTracking = false;
			gestureDecided = false;
		}
		boolean handled = super.dispatchTouchEvent(ev);
		if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
			if (pagerInputLocked && pager != null) {
				pager.setUserInputEnabled(true);
			}
			pagerInputLocked = false;
		}
		return handled;
	}

	@Override
	protected void attachBaseContext(Context newBase) {
		super.attachBaseContext(LocaleHelper.wrap(newBase));
	}

	@Override
	protected void onCreate(Bundle savedInstanceState) {
		setTheme(Prefs.isDark(this) ? R.style.AppThemeDark : R.style.AppThemeLight);
		super.onCreate(savedInstanceState);
		setContentView(R.layout.activity_main);
		bindViews();
		opExec = Executors.newSingleThreadExecutor();
		scanExec = Executors.newFixedThreadPool(Math.max(1, Runtime.getRuntime().availableProcessors() - 1));
		busyListener = new BusyTracker.Listener() {
			@Override
			public void onBusyChanged(final int activeCount) {
				runOnUiThread(new Runnable() {
					@Override
					public void run() {
						if (!isFinishing() && !isDestroyed()) {
							busyBar.setActive(BusyTracker.activeCount() > 0);
						}
					}
				});
			}
		};
		BusyTracker.addListener(busyListener);
		busyBar.setActive(BusyTracker.activeCount() > 0);
		int drawerWidth = Math.min(Codes.dp(this, 300), (int) (getResources().getDisplayMetrics().widthPixels * 0.82f));
		ViewGroup.LayoutParams dlp = drawer.getLayoutParams();
		dlp.width = drawerWidth;
		drawer.setLayoutParams(dlp);
		drawer.setClickable(true);
		root.setScrimColor(0x99000000);
		root.setDrawerElevation(Codes.dp(this, 8));
		root.addDrawerListener(new DrawerLayout.SimpleDrawerListener() {
			@Override
			public void onDrawerOpened(View d) {
				drawerOpen = true;
				if (!storageRefreshedForOpen) {
					storageRefreshedForOpen = true;
					refreshDrawerStorage();
				}
			}

			@Override
			public void onDrawerClosed(View d) {
				drawerOpen = false;
				storageRefreshedForOpen = false;
				invalidateStoragePanel();
			}

			@Override
			public void onDrawerSlide(View d, float slideOffset) {
				drawerOpen = slideOffset > 0.02f;
				if (!drawerOpen) {

					if (storageRefreshedForOpen) {
						storageRefreshedForOpen = false;
						invalidateStoragePanel();
					}
					return;
				}
				if (!storageRefreshedForOpen) {
					storageRefreshedForOpen = true;
					refreshDrawerStorage();
				}
			}
		});
		buildBottomBar();
		setupListeners();
		applySkin();
		buildDrawer();
		snapSig = themeSig();
		snapGridCols = Prefs.gridCols(this);
		refreshPasteBar();
		if (hasPermission()) {
			ensureTabs();
			skipFirstResumeRefresh = true;
		} else {
			showPermissionUi();
		}
		LogDog.op("APP", "启动 v" + versionName());

		maybeShowAgreement();
	}

	@Override
	protected void onResume() {
		super.onResume();
		if (uiInited && !themeSig().equals(snapSig)) {
			snapSig = themeSig();
			recreate();
			return;
		}
		if (uiInited) {
			int gc = Prefs.gridCols(this);
			if (gc != snapGridCols) {
				snapGridCols = gc;
				updateTabLayoutManagers();
			}
		}
		if (hasPermission()) {
			if (permBox.getVisibility() == View.VISIBLE) {
				permBox.setVisibility(View.GONE);
			}
			if (!uiInited) {
				ensureTabs();
			} else {
				ThumbLoader.get(this).resume();

				if (skipFirstResumeRefresh) {
					skipFirstResumeRefresh = false;
				} else {
					refreshCurrent();
				}
			}
		} else {
			showPermissionUi();
		}
	}

	@Override
	protected void onPause() {
		super.onPause();
		ThumbLoader.get(this).pause();
	}

	@Override
	protected void onDestroy() {
		super.onDestroy();
		if (busyListener != null) {
			BusyTracker.removeListener(busyListener);
		}
		if (busyBar != null) {
			busyBar.setActive(false);
		}
		OpProgress.clear(this);
		try {
			scanExec.shutdownNow();
		} catch (Exception e) {
			LogDog.e("Main.onDestroy.scan", e);
		}
		try {
			opExec.shutdownNow();
		} catch (Exception e) {
			LogDog.e("Main.onDestroy", e);
		}
	}

	private void bindViews() {
		root = (DrawerLayout) findViewById(R.id.root);
		contentRoot = (LinearLayout) findViewById(R.id.contentRoot);
		headerBar = (LinearLayout) findViewById(R.id.headerBar);
		normalBar = (LinearLayout) findViewById(R.id.normalBar);
		selectBar = (LinearLayout) findViewById(R.id.selectBar);
		bottomBar = (FrameLayout) findViewById(R.id.bottomBar);
		barNormal = (LinearLayout) findViewById(R.id.barNormal);
		barSelect = (LinearLayout) findViewById(R.id.barSelect);
		tabDivider = findViewById(R.id.tabDivider);
		busyBar = (ThinProgressBar) findViewById(R.id.busyBar);
		searchBar = findViewById(R.id.searchBar);
		etSearch = (EditText) findViewById(R.id.etSearch);
		tabStrip = (LinearLayout) findViewById(R.id.tabStrip);
		tabScroll = (HorizontalScrollView) findViewById(R.id.tabScroll);
		pager = (ViewPager2) findViewById(R.id.pager);
		drawer = (LinearLayout) findViewById(R.id.drawer);
		pasteBar = (LinearLayout) findViewById(R.id.pasteBar);
		permBox = (LinearLayout) findViewById(R.id.permBox);
		tvTitle = (TextView) findViewById(R.id.tvTitle);
		tvSubtitle = (TextView) findViewById(R.id.tvSubtitle);
		tvSelCount = (TextView) findViewById(R.id.tvSelCount);
		btnSelectAll = (TextView) findViewById(R.id.btnSelectAll);
		tvPaste = (TextView) findViewById(R.id.tvPaste);
		btnPasteCancel = (TextView) findViewById(R.id.btnPasteCancel);
		tvPermTitle = (TextView) findViewById(R.id.tvPermTitle);
		tvPermMsg = (TextView) findViewById(R.id.tvPermMsg);
		btnGrant = (TextView) findViewById(R.id.btnGrant);
		btnMenu = (ImageView) findViewById(R.id.btnMenu);
		btnMore = (ImageView) findViewById(R.id.btnMore);
		btnSelClose = (ImageView) findViewById(R.id.btnSelClose);
	}

	private void applySkin() {
		int accent = Skin.accent(this);
		int accentDark = Skin.accentDark(this);
		Skin.applyStatusBar(this);
		root.setBackgroundColor(Skin.bg(this));
		headerBar.setBackgroundColor(accent);
		tabDivider.setBackgroundColor(Skin.divider(this));
		busyBar.setColor(accent);
		searchBar.setBackgroundColor(Skin.surface(this));
		etSearch.setTextColor(Skin.text(this));
		etSearch.setHintTextColor(Skin.textSecondary(this));
		TextView sc = (TextView) findViewById(R.id.btnSearchClear);
		if (sc != null) {
			sc.setTextColor(Skin.textSecondary(this));
		}
		ImageView si = (ImageView) ((ViewGroup) searchBar).getChildAt(0);
		si.setColorFilter(Skin.textSecondary(this));
		btnMenu.setColorFilter(Color.WHITE);
		btnMore.setColorFilter(Color.WHITE);
		btnSelClose.setColorFilter(Color.WHITE);
		pager.setBackgroundColor(Skin.bg(this));
		bottomBar.setBackgroundColor(Skin.surface(this));
		bottomBar.setElevation(Codes.dp(this, 6));
		barNormal.setBackgroundColor(Skin.surface(this));
		barSelect.setBackgroundColor(Skin.surface(this));
		drawer.setBackgroundColor(Skin.card(this));
		GradientDrawable pill = Skin.roundRect(accent, Codes.dp(this, 24));
		pasteBar.setBackground(pill);
		pasteBar.setElevation(Codes.dp(this, 6));
		permBox.setBackgroundColor(Skin.bg(this));
		tvPermTitle.setTextColor(Skin.text(this));
		tvPermMsg.setTextColor(Skin.textSecondary(this));
		btnGrant.setBackground(Skin.roundRect(accent, Codes.dp(this, 24)));
		btnGrant.setTextColor(Color.WHITE);
		int iconColor = Skin.text(this);
		int labelColor = Skin.textSecondary(this);
		for (int i = 0; i < bottomIcons.size(); i++) {
			bottomIcons.get(i).setColorFilter(accent);
		}
		for (int i = 0; i < bottomLabels.size(); i++) {
			bottomLabels.get(i).setTextColor(labelColor);
		}
		if (ivSortIndicator != null) {
			ivSortIndicator.setColorFilter(accent);
		}
		updateTabStripStyles();
	}

	private void setupListeners() {
		btnMenu.setOnClickListener(new View.OnClickListener() {
			@Override
			public void onClick(View v) {
				if (drawerOpen) {
					closeDrawer();
				} else {
					openDrawer();
				}
			}
		});
		btnMore.setOnClickListener(new View.OnClickListener() {
			@Override
			public void onClick(View v) {
				showOverflowMenu();
			}
		});
		btnSelClose.setOnClickListener(new View.OnClickListener() {
			@Override
			public void onClick(View v) {
				clearCurrentSelection();
			}
		});
		btnSelectAll.setOnClickListener(new View.OnClickListener() {
			@Override
			public void onClick(View v) {
				selectAllToggle();
			}
		});
		tvPaste.setOnClickListener(new View.OnClickListener() {
			@Override
			public void onClick(View v) {
				onPasteClicked();
			}
		});
		btnPasteCancel.setOnClickListener(new View.OnClickListener() {
			@Override
			public void onClick(View v) {

				Clip.clear();
				refreshPasteBar();
				LogDog.op("CLIP", "用户取消剪贴板");
			}
		});
		btnGrant.setOnClickListener(new View.OnClickListener() {
			@Override
			public void onClick(View v) {
				requestPermission();
			}
		});
		findViewById(R.id.btnSearchClear).setOnClickListener(new View.OnClickListener() {
			@Override
			public void onClick(View v) {
				etSearch.setText("");
			}
		});
		etSearch.addTextChangedListener(new TextWatcher() {
			@Override
			public void beforeTextChanged(CharSequence cs, int start, int count, int after) {
			}

			@Override
			public void onTextChanged(CharSequence cs, int start, int before, int count) {
			}

			@Override
			public void afterTextChanged(Editable ed) {
				if (syncingSearch) {
					return;
				}
				onSearchTextChanged(ed == null ? "" : ed.toString());
			}
		});
		pagerAdapter = new PagerAdapter();
		pager.setAdapter(pagerAdapter);
		pager.setOrientation(ViewPager2.ORIENTATION_HORIZONTAL);
		pager.setUserInputEnabled(true);
		pager.setOffscreenPageLimit(1);
		pager.registerOnPageChangeCallback(new ViewPager2.OnPageChangeCallback() {
			@Override
			public void onPageSelected(int position) {
				if (programmaticPager) {
					return;
				}
				if (position == tabs.size() && !tabs.isEmpty()) {

					if (!userDraggingPager) {
						return;
					}
					if (pager.getCurrentItem() != position) {
						return;
					}

					userDraggingPager = false;
					addNewTab();
					return;
				}
				if (position == current) {
					return;
				}
				handlePageChanged(current, position);
			}

			@Override
			public void onPageScrollStateChanged(int state) {
				if (state == ViewPager2.SCROLL_STATE_DRAGGING) {

					userDraggingPager = true;
				} else if (state == ViewPager2.SCROLL_STATE_IDLE) {
					userDraggingPager = false;
				}
			}
		});
	}

	private class PagerHolder extends RecyclerView.ViewHolder {
		final FrameLayout box;

		PagerHolder(FrameLayout f) {
			super(f);
			box = f;
		}
	}

	private void bindNewTabPlaceholder(FrameLayout box) {
		box.setBackgroundColor(Skin.bg(this));
		LinearLayout center = new LinearLayout(this);
		center.setOrientation(LinearLayout.VERTICAL);
		center.setGravity(Gravity.CENTER);
		TextView plus = new TextView(this);
		plus.setText("+");
		plus.setTextSize(46);
		plus.setTextColor(Skin.accent(this));
		plus.setGravity(Gravity.CENTER);
		center.addView(plus, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
		TextView hint = new TextView(this);
		hint.setText(R.string.tab_new_hint);
		hint.setTextSize(15);
		hint.setTextColor(Skin.textSecondary(this));
		hint.setGravity(Gravity.CENTER);
		LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
		hlp.topMargin = Codes.dp(this, 6);
		center.addView(hint, hlp);
		box.addView(center, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
	}

	private class PagerAdapter extends RecyclerView.Adapter<PagerHolder> {
		@Override
		public PagerHolder onCreateViewHolder(ViewGroup parent, int viewType) {
			FrameLayout box = new FrameLayout(MainActivity.this);
			box.setLayoutParams(new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
			return new PagerHolder(box);
		}

		@Override
		public void onBindViewHolder(PagerHolder holder, int position) {
			holder.box.removeAllViews();
			if (position == tabs.size()) {
				bindNewTabPlaceholder(holder.box);
				return;
			}
			if (position < 0 || position >= tabs.size()) {
				return;
			}
			FileTab tab = tabs.get(position);
			if (tab.page != null) {
				if (tab.page.getParent() instanceof ViewGroup) {
					((ViewGroup) tab.page.getParent()).removeView(tab.page);
				}
				holder.box.addView(tab.page, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
			}
		}

		@Override
		public int getItemCount() {

			if (tabs.isEmpty()) {
				return 0;
			}

			return tabs.size() + 1;
		}
	}

	private FileTab currentTab() {
		if (current < 0 || current >= tabs.size()) {
			return null;
		}
		return tabs.get(current);
	}

	private void ensureTabs() {
		if (uiInited) {
			return;
		}
		uiInited = true;
		String rootDir = Environment.getExternalStorageDirectory().getAbsolutePath();
		createTab(rootDir, 0, true);

		pager.post(new Runnable() {
			@Override
			public void run() {
				if (current < 0 || current >= tabs.size()) {
					pager.setCurrentItem(0, false);
				}
			}
		});
	}

	private void handlePageChanged(int from, int to) {
		if (from >= 0 && from < tabs.size() && from != to) {
			FileTab old = tabs.get(from);
			if (!old.selected.isEmpty() || old.anchorPath != null) {
				old.selected.clear();
				old.anchorPath = null;
				old.adapter.notifyDataSetChanged();
				LogDog.op("SELECT", "切换标签页，清空原标签页选中项 from=" + from + " to=" + to);
			}
		}
		if (to >= 0 && to < tabs.size()) {
			current = to;
			ThumbLoader.get(this).invalidate();
		}

		FileTab cur = currentTab();
		boolean loaded = false;
		if (cur != null && cur.archivePath != null && cur.archiveIndex != null) {

			loaded = loadArchiveInner(cur, cur.archiveInner, false);
		} else if (cur != null && cur.dir != null && new File(cur.dir).isDirectory()) {
			loaded = loadDir(cur, cur.dir, false);
		}
		if (!loaded) {
			syncSearchBar();
			updateHeaderForCurrent();
			updateTabStripStyles();
			updateSelectionUi();
		}
		refreshPasteBar();
		if (cur != null && cur.adapter != null) {
			cur.adapter.updateVisiblePaths();
		}
	}

	private void updateTabLayoutManagers() {
		int mode = Prefs.viewMode(this);
		for (FileTab t : tabs) {
			RecyclerView.LayoutManager lm = makeLayoutManager(mode);
			t.layoutManager = lm;
			t.list.setLayoutManager(lm);
			if (t.adapter != null) {
				t.adapter.setMode(mode);
			}
			if (t.fastScroller != null) {
				t.fastScroller.bindLayoutManager((LinearLayoutManager) lm);
			}
		}
	}

	private void showViewModeDialog() {
		final String[] opts = {getString(R.string.view_list), getString(R.string.view_grid), getString(R.string.view_detail)};
		int cur = Prefs.viewMode(this);
		if (cur < 0 || cur > 2) {
			cur = 0;
		}
		Ui.choice(this, getString(R.string.view_mode_title), null, opts, cur, new DialogInterface.OnClickListener() {
			@Override
			public void onClick(DialogInterface d, int which) {
				Prefs.setViewMode(MainActivity.this, which);
				updateTabLayoutManagers();
				updateSelectionUi();
				LogDog.op("VIEW", "切换显示方式=" + which);
			}
		});
	}

	private RecyclerView.LayoutManager makeLayoutManager(int mode) {
		if (mode == FileAdapter.MODE_GRID) {
			int cols = Prefs.gridCols(this);
			if (cols <= 0) {
				int w = getResources().getDisplayMetrics().widthPixels;
				cols = Math.max(3, w / Codes.dp(this, 104));
			}
			return new GridLayoutManager(this, cols);
		}
		return new LinearLayoutManager(this);
	}

	private void scrollTabTop(FileTab tab) {
		if (tab == null || tab.list == null) {
			return;
		}
		tab.list.scrollToPosition(0);
		if (tab.layoutManager instanceof LinearLayoutManager) {
			((LinearLayoutManager) tab.layoutManager).scrollToPositionWithOffset(0, 0);
		}
	}

	private FileTab.ScrollState captureTabScroll(FileTab tab) {
		if (tab == null || tab.list == null || !(tab.layoutManager instanceof LinearLayoutManager)) {
			return null;
		}
		LinearLayoutManager lm = (LinearLayoutManager) tab.layoutManager;
		int pos = lm.findFirstVisibleItemPosition();
		if (pos == RecyclerView.NO_POSITION || pos < 0 || pos >= tab.items.size()) {
			return null;
		}
		int offset = 0;
		View child = lm.findViewByPosition(pos);
		if (child != null) {
			offset = child.getTop() - tab.list.getPaddingTop();
		}
		return new FileTab.ScrollState(tab.items.get(pos).path, pos, offset);
	}

	private void restoreTabScroll(FileTab tab, FileTab.ScrollState state) {
		if (tab == null || state == null || tab.list == null || tab.items.isEmpty()
			|| !(tab.layoutManager instanceof LinearLayoutManager)) {
			return;
		}
		int pos = state.index;
		if (state.anchorPath != null) {
			int found = indexOfPath(tab, state.anchorPath);
			if (found >= 0) {
				pos = found;
			}
		}
		if (pos < 0) {
			pos = 0;
		}
		if (pos >= tab.items.size()) {
			pos = tab.items.size() - 1;
		}
		((LinearLayoutManager) tab.layoutManager).scrollToPositionWithOffset(pos, state.offset);
	}

	private FileTab createTab(String dir, int index, boolean makeCurrent) {
		FileTab tab = new FileTab(++tabSeq);
		File d = new File(dir);
		if (!d.exists() || !d.isDirectory()) {
			dir = Environment.getExternalStorageDirectory().getAbsolutePath();
		}
		tab.dir = dir;
		int match = ViewGroup.LayoutParams.MATCH_PARENT;
		FrameLayout page = new FrameLayout(this);
		RecyclerView rv = new RecyclerView(this);
		rv.setLayoutManager(makeLayoutManager(Prefs.viewMode(this)));
		rv.setOverScrollMode(View.OVER_SCROLL_IF_CONTENT_SCROLLS);
		rv.setItemAnimator(null);
		rv.setClipToPadding(false);
		rv.setBackgroundColor(Skin.bg(this));
		page.addView(rv, new FrameLayout.LayoutParams(match, match));
		RecyclerFastScroller scroller = new RecyclerFastScroller(this);
		page.addView(scroller, new FrameLayout.LayoutParams(match, match));
		TextView empty = new TextView(this);
		empty.setGravity(Gravity.CENTER);
		empty.setText(R.string.empty_dir);
		empty.setTextSize(14);
		empty.setTextColor(Skin.textSecondary(this));
		empty.setVisibility(View.GONE);
		page.addView(empty, new FrameLayout.LayoutParams(match, match));
		tab.page = page;
		tab.list = rv;
		tab.layoutManager = rv.getLayoutManager();
		tab.fastScroller = scroller;
		tab.empty = empty;
		tab.adapter = new FileAdapter(this, tab, this);
		rv.setAdapter(tab.adapter);
		tab.adapter.attachRecyclerView(rv);
		scroller.attach(rv, (LinearLayoutManager) rv.getLayoutManager());
		if (rv.getLayoutManager() instanceof GridLayoutManager) {
			attachFastScrollerGrid(scroller, rv);
		}

		int idx = Math.max(0, Math.min(index, tabs.size()));
		int from = current;
		tabs.add(idx, tab);
		programmaticPager = true;
		try {
			pagerAdapter.notifyItemInserted(idx);
			if (makeCurrent) {
				pager.setCurrentItem(idx, false);
			} else if (from >= idx) {
				current = from + 1;
			}
		} catch (Exception e) {
			LogDog.e("Main.createTab", e);
		} finally {
			programmaticPager = false;
		}
		rebuildTabStrip();
		if (makeCurrent) {

			handlePageChanged(from == idx ? -1 : from, idx);
		} else {
			loadDir(tab, dir, false);
		}
		LogDog.op("TAB", "新建标签页 dir=" + dir + " index=" + idx);
		return tab;
	}

	private void attachFastScrollerGrid(RecyclerFastScroller scroller, RecyclerView rv) {
	}

	private void addNewTab() {
		String dir = Environment.getExternalStorageDirectory().getAbsolutePath();
		createTab(dir, tabs.size(), true);
		tabScroll.post(new Runnable() {
			@Override
			public void run() {
				tabScroll.fullScroll(View.FOCUS_RIGHT);
			}
		});
	}

	private void onTabClicked(int idx) {
		if (idx < 0 || idx >= tabs.size()) {
			return;
		}
		if (drawerOpen) {
			closeDrawer();
		}
		if (idx != current) {
			pager.setCurrentItem(idx, true);
		}
	}

	private void onTabClose(int idx) {
		if (idx < 0 || idx >= tabs.size()) {
			return;
		}
		if (tabs.size() <= 1) {
			return;
		}
		FileTab removed = tabs.remove(idx);
		removed.loadGen++;
		int from = current;
		int target;
		if (current > idx) {
			target = current - 1;
		} else if (current == idx) {
			target = Math.min(idx, tabs.size() - 1);
		} else {
			target = current;
		}
		programmaticPager = true;
		try {
			pagerAdapter.notifyItemRemoved(idx);
			current = target;
			pager.setCurrentItem(target, false);
		} catch (Exception e) {
			LogDog.e("Main.onTabClose", e);
		} finally {
			programmaticPager = false;
		}
		rebuildTabStrip();
		ThumbLoader.get(this).invalidate();
		if (from == idx) {

			handlePageChanged(-1, target);
		} else {
			updateHeaderForCurrent();
			updateTabStripStyles();
			updateSelectionUi();
			refreshPasteBar();
			if (currentTab() != null && currentTab().adapter != null) {
				currentTab().adapter.notifyDataSetChanged();
				currentTab().adapter.updateVisiblePaths();
			}
		}
		LogDog.op("TAB", "关闭标签页 dir=" + removed.dir + " index=" + idx);
	}

	private void rebuildTabStrip() {
		tabStrip.removeAllViews();
		for (int i = 0; i < tabs.size(); i++) {
			final int idx = i;
			FileTab tab = tabs.get(i);
			LinearLayout cell = new LinearLayout(this);
			cell.setOrientation(LinearLayout.HORIZONTAL);
			cell.setGravity(Gravity.CENTER_VERTICAL);
			cell.setPadding(Codes.dp(this, 11), 0, Codes.dp(this, 2), 0);
			TextView title = new TextView(this);
			title.setText(tabTitleFor(tab));
			title.setSingleLine(true);
			title.setEllipsize(TextUtils.TruncateAt.MIDDLE);
			title.setMaxWidth(Codes.dp(this, 168));
			title.setTextSize(13);
			TextView close = new TextView(this);
			close.setText("×");
			close.setTextSize(16);
			close.setPadding(Codes.dp(this, 6), 0, Codes.dp(this, 6), 0);
			cell.addView(title);
			cell.addView(close);
			cell.setOnClickListener(new View.OnClickListener() {
				@Override
				public void onClick(View v) {
					onTabClicked(idx);
				}
			});
			close.setOnClickListener(new View.OnClickListener() {
				@Override
				public void onClick(View v) {
					onTabClose(idx);
				}
			});
			tabStrip.addView(cell, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT));
		}
		TextView plus = new TextView(this);
		plus.setText("+");
		plus.setTextSize(18);
		plus.setGravity(Gravity.CENTER);
		plus.setPadding(Codes.dp(this, 12), 0, Codes.dp(this, 12), 0);
		plus.setOnClickListener(new View.OnClickListener() {
			@Override
			public void onClick(View v) {
				addNewTab();
			}
		});
		tabStrip.addView(plus, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT));
		updateTabStripStyles();
	}

	private void updateTabStripStyles() {
		for (int i = 0; i < tabStrip.getChildCount(); i++) {
			View child = tabStrip.getChildAt(i);
			if (i < tabs.size() && child instanceof LinearLayout) {
				LinearLayout cell = (LinearLayout) child;
				boolean sel = (i == current);
				cell.setBackgroundColor(sel ? 0x26FFFFFF : 0x00000000);
				TextView title = (TextView) cell.getChildAt(0);
				TextView close = (TextView) cell.getChildAt(1);
				title.setText(tabTitleFor(tabs.get(i)));
				title.setTextColor(sel ? Color.WHITE : 0xCCFFFFFF);
				close.setTextColor(sel ? 0xE6FFFFFF : 0x99FFFFFF);
			} else if (child instanceof TextView) {
				((TextView) child).setTextColor(0xCCFFFFFF);
			}
		}
	}

	private String tabTitleFor(FileTab tab) {
		if (tab == null) {
			return "";
		}
		if (tab.archivePath != null) {
			if (tab.archiveInner != null && tab.archiveInner.length() > 0) {
				return ArchiveOps.innerBaseName(tab.archiveInner);
			}
			return new File(tab.archivePath).getName();
		}
		return tabTitleForDir(tab.dir);
	}

	private String tabTitleForDir(String dir) {
		if (dir == null) {
			return "";
		}
		String extRoot = Environment.getExternalStorageDirectory().getAbsolutePath();
		if (dir.equals(extRoot)) {
			return getString(R.string.internal_storage);
		}
		String n = new File(dir).getName();
		return n.length() == 0 ? dir : n;
	}

	private String titleFor(String dir) {
		if (dir == null) {
			return "";
		}
		String extRoot = Environment.getExternalStorageDirectory().getAbsolutePath();
		if (dir.equals(extRoot)) {
			return getString(R.string.internal_storage);
		}
		if (dir.startsWith(extRoot + "/")) {
			return dir.substring(extRoot.length());
		}
		return dir;
	}

	private void updateHeaderForCurrent() {
		FileTab tab = currentTab();
		if (tab == null) {
			return;
		}
		tvTitle.setText(locationTitle(tab));
		int dc = 0;
		int fc = 0;
		for (int i = 0; i < tab.items.size(); i++) {
			if (tab.items.get(i).isDir) {
				dc++;
			} else {
				fc++;
			}
		}
		tvSubtitle.setText(getString(R.string.item_count, dc, fc));
	}

	private List<FileItem> readDir(File dir, boolean showHidden) throws IOException {
		List<FileItem> out = new ArrayList<FileItem>();
		File[] fs;
		try {
			fs = dir.listFiles();
		} catch (Exception e) {
			LogDog.e("Main.readDir", e);
			throw new IOException("无法读取目录: " + dir.getAbsolutePath() + " (" + e + ")", e);
		}
		if (fs == null) {
			String path = dir.getAbsolutePath();
			LogDog.op("LIST", "File.listFiles 返回 null: " + path);
			throw new IOException("无法读取目录: " + path);
		}
		for (int i = 0; i < fs.length; i++) {
			File f = fs[i];
			String n = f.getName();
			if (!showHidden && n.startsWith(".")) {
				continue;
			}
			boolean isDir = f.isDirectory();
			out.add(new FileItem(n, f.getAbsolutePath(), isDir, isDir ? 0 : f.length(),
				f.lastModified(), FileItem.typeOf(n, isDir), -1));
		}
		return out;
	}

	private static boolean isCjkName(String n) {
		if (n == null || n.length() == 0) {
			return false;
		}
		char c = n.charAt(0);
		return (c >= 0x4E00 && c <= 0x9FFF) || (c >= 0x3400 && c <= 0x4DBF) || (c >= 0xF900 && c <= 0xFAFF);
	}

	private int compareName(FileItem a, FileItem b, Collator zh) {
		boolean ca = isCjkName(a.name);
		boolean cb = isCjkName(b.name);
		if (ca != cb) {
			return ca ? 1 : -1;
		}
		int r;
		if (ca) {
			try {
				r = zh.compare(a.name, b.name);
			} catch (Exception e) {
				LogDog.e("Main.sortPinyin", e);
				r = String.CASE_INSENSITIVE_ORDER.compare(a.name, b.name);
			}
		} else {
			r = String.CASE_INSENSITIVE_ORDER.compare(a.name, b.name);
		}
		if (r == 0) {
			r = a.name.compareTo(b.name);
		}
		return r;
	}

	private void sortList(List<FileItem> list, final int mode) {
		final Collator zh;
		Collator c = null;
		try {
			c = Collator.getInstance(Locale.CHINA);
			c.setStrength(Collator.SECONDARY);
		} catch (Exception e) {
			LogDog.e("Main.sortCollator", e);
		}
		zh = c;
		Collections.sort(list, new Comparator<FileItem>() {
			@Override
			public int compare(FileItem a, FileItem b) {
				if (a.isDir != b.isDir) {
					return a.isDir ? -1 : 1;
				}
				int r = 0;
				switch (mode) {
					case 0:
						r = zh != null ? compareName(a, b, zh) : String.CASE_INSENSITIVE_ORDER.compare(a.name, b.name);
						break;
					case 1:
						r = -(zh != null ? compareName(a, b, zh) : String.CASE_INSENSITIVE_ORDER.compare(a.name, b.name));
						break;
					case 2:
						r = a.size < b.size ? -1 : (a.size > b.size ? 1 : 0);
						break;
					case 3:
						r = a.size > b.size ? -1 : (a.size < b.size ? 1 : 0);
						break;
					case 4:
						r = a.lastModified < b.lastModified ? -1 : (a.lastModified > b.lastModified ? 1 : 0);
						break;
					case 5:
						r = a.lastModified > b.lastModified ? -1 : (a.lastModified < b.lastModified ? 1 : 0);
						break;
					case 6:
						r = a.type < b.type ? -1 : (a.type > b.type ? 1 : 0);
						break;
					case 7:
						r = a.type > b.type ? -1 : (a.type < b.type ? 1 : 0);
						break;
					default:
						break;
				}
				if (r == 0) {
					r = zh != null ? compareName(a, b, zh) : String.CASE_INSENSITIVE_ORDER.compare(a.name, b.name);
				}
				return r;
			}
		});
	}

	private String taskLabel(String tag) {
		if ("scan".equals(tag)) {
			return getString(R.string.task_dir_scan);
		} else if ("paste".equals(tag)) {
			return getString(R.string.task_paste);
		} else if ("delete".equals(tag)) {
			return getString(R.string.task_delete);
		} else if ("prop-hash".equals(tag) || "prop-size".equals(tag) || "prop-stat".equals(tag) || "prop-multi".equals(tag)) {
			return getString(R.string.task_prop);
		} else if ("storage".equals(tag)) {
			return getString(R.string.task_storage_load);
		} else if ("archive".equals(tag)) {
			return getString(R.string.archive_task_label);
		}
		return tag;
	}

	private void submitOp(final String tag, final Runnable work) {
		final String label = taskLabel(tag);

		BusyTracker.resetStop();
		BusyTracker.begin(tag);
		try {
			opExec.execute(new Runnable() {
				@Override
				public void run() {
					BusyTracker.registerThread(Thread.currentThread());
					try {
						work.run();
					} catch (Throwable t) {
						if (BusyTracker.isStopRequested() || t instanceof InterruptedException) {

							LogDog.op("OP-STOP", tag + " 用户停止: " + TaskError.describe(t));
						} else {
							LogDog.e("Main.op." + tag, t);
							TaskError.severe(MainActivity.this, label, TaskError.describe(t));
						}
					} finally {
						BusyTracker.unregisterThread(Thread.currentThread());
						BusyTracker.end(tag);
					}
				}
			});
		} catch (Exception e) {
			BusyTracker.end(tag);
			LogDog.e("Main.submitOp", e);
			TaskError.severe(MainActivity.this, label, TaskError.describe(e));
		}
	}

	private void submitScan(final String tag, final Runnable work) {
		final String label = taskLabel(tag);
		BusyTracker.begin(tag);
		try {
			scanExec.execute(new Runnable() {
				@Override
				public void run() {
					try {
						work.run();
					} catch (Throwable t) {
						LogDog.e("Main.scan." + tag, t);
						TaskError.noticeGlobal(getString(R.string.task_failed_short, label), TaskError.describe(t));
					} finally {
						BusyTracker.end(tag);
					}
				}
			});
		} catch (Exception e) {
			BusyTracker.end(tag);
			LogDog.e("Main.submitScan", e);
			TaskError.noticeGlobal(getString(R.string.task_failed_short, label), TaskError.describe(e));
		}
	}

	private void startTrackedThread(final String tag, final Runnable work) {
		final String label = taskLabel(tag);
		BusyTracker.begin(tag);
		try {
			Thread t = new Thread(new Runnable() {
				@Override
				public void run() {
					try {
						work.run();
					} catch (Throwable th) {
						LogDog.e("Main.thread." + tag, th);
						TaskError.noticeGlobal(getString(R.string.task_failed_short, label), TaskError.describe(th));
					} finally {
						BusyTracker.end(tag);
					}
				}
			}, tag);
			t.start();
		} catch (Exception e) {
			BusyTracker.end(tag);
			LogDog.e("Main.startThread", e);
			TaskError.noticeGlobal(getString(R.string.task_failed_short, label), TaskError.describe(e));
		}
	}

	private boolean loadDir(final FileTab tab, final String path, boolean pushHistory) {
		if (tab == null || path == null) {
			return false;
		}
		final File dir = new File(path);
		if (!dir.exists() || !dir.isDirectory()) {
			Codes.toast(this, getString(R.string.dir_not_exist));
			LogDog.op("NAV", "目录不存在 " + path);
			return false;
		}

		final boolean leavingArchive = tab.archivePath != null;
		final String fromLocation = currentLocation(tab);
		final boolean sameDir = !leavingArchive && path.equals(tab.dir);
		if (pushHistory && fromLocation != null && !fromLocation.equals(path)) {
			tab.history.add(fromLocation);
			tab.historyScroll.add(captureTabScroll(tab));
		}
		tab.archivePath = null;
		tab.archiveFormat = 0;
		tab.archiveIndex = null;
		tab.archiveInner = "";
		tab.dir = path;
		String keepFilter = sameDir ? (tab.filter == null ? "" : tab.filter) : "";
		if (!sameDir) {

			tab.selected.clear();
			tab.anchorPath = null;
			tab.allItems = new ArrayList<FileItem>();
			tab.items = new ArrayList<FileItem>();
			if (tab.empty != null) {
				tab.empty.setVisibility(View.GONE);
			}
		}
		tab.filter = keepFilter;
		ThumbLoader.get(this).invalidate();
		final long gen = ++tab.loadGen;
		final boolean showHidden = Prefs.hidden(this);
		final int sortMode = Prefs.sort(this);
		final String targetPath = path;
		final List<FileItem> all;
		try {

			all = readDir(dir, showHidden);
			sortList(all, sortMode);
		} catch (final Throwable t) {
			LogDog.e("Main.loadDir", t);
			if (!sameDir) {
				tab.allItems = new ArrayList<FileItem>();
				tab.items = new ArrayList<FileItem>();
				if (tab.empty != null) {
					tab.empty.setText(R.string.dir_load_failed);
					tab.empty.setVisibility(View.VISIBLE);
				}
				if (tab.adapter != null) {
					tab.adapter.notifyDataSetChanged();
				}
				if (tab == currentTab()) {
					updateTabStripStyles();
					updateHeaderForCurrent();
					updateSelectionUi(false);
					syncSearchBar();
				}
			}
			TaskError.noticeGlobal(getString(R.string.task_failed_short, getString(R.string.task_dir_scan)),
				TaskError.describe(t));
			return false;
		}
		tab.allItems = all;
		applyFilter(tab);
		if (sameDir) {

			ArrayList<String> alive = new ArrayList<String>();
			for (int i = 0; i < tab.items.size(); i++) {
				String pth = tab.items.get(i).path;
				if (tab.selected.contains(pth)) {
					alive.add(pth);
				}
			}
			tab.selected.retainAll(alive);
			if (tab.anchorPath != null && !tab.selected.contains(tab.anchorPath)) {
				tab.anchorPath = null;
			}
		}
		if (tab == currentTab()) {
			updateTabStripStyles();
			syncSearchBar();
			updateSelectionUi(false);
		}

		final List<FileItem> scanItems = all;
		submitScan("scan", new Runnable() {
			@Override
			public void run() {
				if (tab.loadGen != gen || !targetPath.equals(tab.dir)) {
					return;
				}
				final int[] counts = new int[scanItems.size()];
				for (int i = 0; i < scanItems.size(); i++) {
					FileItem it = scanItems.get(i);
					int cc = -1;
					if (it.isDir) {
						try {
							File[] ch = new File(it.path).listFiles();
							cc = ch == null ? -1 : ch.length;
						} catch (Exception e) {
							LogDog.e("Main.childCount", e);
						}
					}
					counts[i] = cc;
				}
				if (tab.loadGen != gen || !targetPath.equals(tab.dir)) {
					return;
				}
				runOnUiThread(new Runnable() {
					@Override
					public void run() {
						if (isFinishing() || isDestroyed()) {
							return;
						}
						if (tab.loadGen != gen || !targetPath.equals(tab.dir) || tab.allItems != scanItems) {
							return;
						}
						boolean changed = false;
						for (int i = 0; i < scanItems.size(); i++) {
							FileItem it = scanItems.get(i);
							if (it.childCount != counts[i]) {
								it.childCount = counts[i];
								changed = true;
							}
						}
						if (!changed || tab.adapter == null) {
							return;
						}
						for (int i = 0; i < tab.items.size(); i++) {
							if (tab.items.get(i).isDir) {
								tab.adapter.notifyItemChanged(i, FileAdapter.PAYLOAD_COUNT);
							}
						}
					}
				});
			}
		});
		LogDog.op("NAV", "进入目录 " + path);
		return true;
	}

	private String currentLocation(FileTab tab) {
		if (tab == null) {
			return null;
		}
		if (tab.archivePath != null) {
			return ArchiveOps.virtualPath(tab.archivePath, tab.archiveInner);
		}
		return tab.dir;
	}

	private String locationTitle(FileTab tab) {
		if (tab == null) {
			return "";
		}
		if (tab.archivePath == null) {
			return titleFor(tab.dir);
		}
		StringBuilder sb = new StringBuilder(titleFor(tab.dir));
		sb.append("/").append(new File(tab.archivePath).getName());
		if (tab.archiveInner != null && tab.archiveInner.length() > 0) {
			sb.append("/").append(tab.archiveInner);
		}
		return sb.toString();
	}

	private boolean loadLocation(FileTab tab, String location, boolean pushHistory) {
		if (tab == null || location == null) {
			return false;
		}
		if (ArchiveOps.isVirtual(location)) {
			String archivePath = ArchiveOps.archiveOf(location);
			String inner = ArchiveOps.innerOf(location);
			if (tab.archiveIndex != null && archivePath.equals(tab.archivePath)) {
				return loadArchiveInner(tab, inner, pushHistory);
			}
			enterArchive(tab, archivePath, inner, pushHistory);
			return false;
		}
		return loadDir(tab, location, pushHistory);
	}

	private boolean loadArchiveInner(final FileTab tab, final String inner, boolean pushHistory) {
		if (tab == null || tab.archiveIndex == null || tab.archivePath == null) {
			return false;
		}
		final String norm = ArchiveOps.normalizeInner(inner);
		if (!ArchiveOps.isValidInnerDir(tab.archiveIndex, norm)) {
			Codes.toast(this, getString(R.string.dir_not_exist));
			LogDog.op("ARCHIVE", "包内目录不存在 " + norm);
			return false;
		}
		final String fromLocation = currentLocation(tab);
		final String targetLocation = ArchiveOps.virtualPath(tab.archivePath, norm);
		final boolean sameDir = norm.equals(tab.archiveInner == null ? "" : tab.archiveInner);
		if (pushHistory && fromLocation != null && !fromLocation.equals(targetLocation)) {
			tab.history.add(fromLocation);
			tab.historyScroll.add(captureTabScroll(tab));
		}
		if (!sameDir) {
			tab.selected.clear();
			tab.anchorPath = null;
			tab.allItems = new ArrayList<FileItem>();
			tab.items = new ArrayList<FileItem>();
			if (tab.empty != null) {
				tab.empty.setVisibility(View.GONE);
			}
		}
		tab.archiveInner = norm;
		tab.filter = sameDir ? (tab.filter == null ? "" : tab.filter) : "";
		ThumbLoader.get(this).invalidate();
		final long gen = ++tab.loadGen;
		final List<FileItem> all = ArchiveOps.listDir(tab.archiveIndex, norm);
		sortList(all, Prefs.sort(this));
		tab.allItems = all;
		applyFilter(tab);
		if (sameDir) {
			ArrayList<String> alive = new ArrayList<String>();
			for (int i = 0; i < tab.items.size(); i++) {
				String pth = tab.items.get(i).path;
				if (tab.selected.contains(pth)) {
					alive.add(pth);
				}
			}
			tab.selected.retainAll(alive);
			if (tab.anchorPath != null && !tab.selected.contains(tab.anchorPath)) {
				tab.anchorPath = null;
			}
		}
		if (tab == currentTab()) {
			updateTabStripStyles();
			syncSearchBar();
			updateSelectionUi(false);
		}
		LogDog.op("ARCHIVE-NAV", "进入包内目录 " + targetLocation + " gen=" + gen);
		return true;
	}

	private void enterArchive(final FileTab tab, final String archivePath, final String startInner, final boolean pushHistory) {
		enterArchiveWithPassword(tab, archivePath, startInner, pushHistory, null);
	}

	private void reopenArchiveAt(final FileTab tab, final String startInner) {
		if (tab == null || tab.archivePath == null || tab.archiveIndex == null) {
			return;
		}
		String pwd = tab.archiveIndex.password;
		enterArchiveWithPassword(tab, tab.archivePath, startInner, false, pwd);
	}

	private void previewArchiveEntry(final FileTab tab, final FileItem item) {
		if (tab == null || tab.archiveIndex == null || tab.archivePath == null) {
			return;
		}
		final String archivePath = tab.archivePath;
		final String password = tab.archiveIndex.password;
		final String inner = ArchiveOps.innerOf(item.path);
		final String fileName = ArchiveOps.innerBaseName(inner);
		final File cacheDir = new File(getFilesDir(), "archive_open");
		final File out = new File(cacheDir, fileName);
		final OpProgress progress = OpProgress.show(this, getString(R.string.archive_open_preview));
		if (progress != null) {
			progress.onPhase(0);
		}
		submitOp("archive", new Runnable() {
			@Override
			public void run() {
				final FileOps.Result r = new FileOps.Result();
				try {
					ArchiveOps.deleteFileTree(cacheDir);
					if (!cacheDir.mkdirs() && !cacheDir.isDirectory()) {
						throw new IOException("无法创建预览缓存目录");
					}
					ArchiveOps.Index idx = ArchiveOps.openIndex(archivePath, password);
					if (idx.entryOf(inner) == null) {
						r.addError("压缩包内找不到该条目：" + inner);
					} else {
						List<ArchiveOps.ExtractSel> sels = new ArrayList<ArchiveOps.ExtractSel>();
						sels.add(new ArchiveOps.ExtractSel(inner, out));
						ArchiveOps.extract(idx, sels, false, false, r, progress);
					}
				} catch (Throwable t) {
					LogDog.e("Main.previewArchiveEntry", t);
					r.addError(TaskError.describe(t));
				} finally {
					runOnUiThread(new Runnable() {
						@Override
						public void run() {
							if (progress != null) {
								progress.finish();
							}
							if (isFinishing() || isDestroyed()) {
								return;
							}
							if (r.failed == 0 && out.isFile()) {
								openPreviewFile(out);
							} else {
								String msg = r.errors.isEmpty() ? getString(R.string.unknown_error) : r.errors.get(0);
								Codes.alert(MainActivity.this, getString(R.string.archive_open_failed), msg);
							}
						}
					});
				}
			}
		});
	}

	private void openPreviewFile(File f) {
		int type = FileItem.typeOf(f.getName(), false);
		if (type == FileItem.TYPE_IMAGE) {
			ViewerActivity.start(this, f.getAbsolutePath(), ViewerActivity.MODE_IMAGE);
		} else if (type == FileItem.TYPE_VIDEO) {
			ViewerActivity.start(this, f.getAbsolutePath(), ViewerActivity.MODE_VIDEO);
		} else if ((type == FileItem.TYPE_TEXT || type == FileItem.TYPE_CODE) && f.length() <= 2 * 1024 * 1024) {
			ViewerActivity.start(this, f.getAbsolutePath(), ViewerActivity.MODE_TEXT);
		} else {
			openExternal(f.getAbsolutePath(), false);
		}
	}

	private void enterArchiveWithPassword(final FileTab tab, final String archivePath, final String startInner,
	                                      final boolean pushHistory, final String password) {
		if (tab == null || archivePath == null) {
			return;
		}
		final File archiveFile = new File(archivePath);
		if (!archiveFile.isFile()) {
			Codes.alert(this, getString(R.string.archive_parse_failed_title), getString(R.string.dir_not_exist));
			return;
		}
		final OpProgress progress = OpProgress.show(this, getString(R.string.archive_open_loading));
		if (progress != null) {
			progress.onPhase(0);
		}
		LogDog.op("ARCHIVE", "开始打开压缩包 " + archivePath);
		submitScan("archive", new Runnable() {
			@Override
			public void run() {
				ArchiveOps.Index index = null;
				String error = null;
				boolean needPassword = false;
				boolean wrongPassword = false;
				try {
					index = ArchiveOps.openIndex(archivePath, password);
				} catch (ArchiveOps.PasswordException pe) {
					needPassword = true;
					wrongPassword = pe.wrong;
					LogDog.op("ARCHIVE", "需要密码 " + archivePath + " wrong=" + wrongPassword);
				} catch (ArchiveOps.BadArchiveException be) {
					error = be.getMessage();
					LogDog.op("ARCHIVE", "打开失败 " + archivePath + "：" + error);
				} catch (Throwable t) {
					LogDog.e("Main.enterArchive", t);
					error = TaskError.describe(t);
				}
				final ArchiveOps.Index finalIndex = index;
				final String finalError = error;
				final boolean finalNeedPassword = needPassword;
				final boolean finalWrongPassword = wrongPassword;
				runOnUiThread(new Runnable() {
					@Override
					public void run() {
						if (progress != null) {
							progress.finish();
						}
						if (isFinishing() || isDestroyed()) {
							return;
						}
						if (!tabs.contains(tab)) {
							return;
						}
						if (finalNeedPassword) {
							showArchivePasswordDialog(tab, archivePath, startInner, pushHistory, finalWrongPassword);
							return;
						}
						if (finalIndex == null) {
							Codes.alert(MainActivity.this, getString(R.string.archive_parse_failed_title),
								finalError == null ? getString(R.string.unknown_error) : finalError);
							return;
						}
						if (pushHistory) {
							String fromLocation = currentLocation(tab);
							String targetLocation = ArchiveOps.virtualPath(archivePath, ArchiveOps.normalizeInner(startInner));
							if (fromLocation != null && !fromLocation.equals(targetLocation)) {
								tab.history.add(fromLocation);
								tab.historyScroll.add(captureTabScroll(tab));
							}
						}

						tab.selected.clear();
						tab.anchorPath = null;
						tab.allItems = new ArrayList<FileItem>();
						tab.items = new ArrayList<FileItem>();
						tab.filter = "";
						tab.archivePath = archivePath;
						tab.archiveFormat = finalIndex.format;
						tab.archiveIndex = finalIndex;
						tab.archiveInner = "";
						boolean ok = loadArchiveInner(tab, startInner, false);
						if (ok && tab == currentTab()) {
							scrollTabTop(tab);
							updateTabStripStyles();
							updateHeaderForCurrent();
							updateSelectionUi();
						}
					}
				});
			}
		});
	}

	private void showArchivePasswordDialog(final FileTab tab, final String archivePath, final String startInner,
	                                       final boolean pushHistory, boolean wrong) {
		int pad = Codes.dp(this, 18);
		LinearLayout box = new LinearLayout(this);
		box.setOrientation(LinearLayout.VERTICAL);
		box.setPadding(pad, Codes.dp(this, 8), pad, Codes.dp(this, 4));

		final TextView msgView = new TextView(this);
		msgView.setText(wrong ? R.string.archive_password_wrong : R.string.archive_password_msg);
		msgView.setTextSize(13);
		msgView.setTextColor(wrong ? 0xFFE53935 : Skin.textSecondary(this));
		box.addView(msgView);

		final EditText input = new EditText(this);
		input.setSingleLine(true);
		input.setTextSize(15);
		input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
		box.addView(input);

		final AlertDialog dlg = new AlertDialog.Builder(this)
			.setTitle(R.string.archive_password_title)
			.setView(box)
			.setPositiveButton(R.string.ok, null)
			.setNegativeButton(R.string.cancel, null)
			.create();
		dlg.show();
		Button okButton = dlg.getButton(DialogInterface.BUTTON_POSITIVE);
		if (okButton != null) {
			okButton.setOnClickListener(new View.OnClickListener() {
				@Override
				public void onClick(View v) {
					String typed = input.getText() == null ? "" : input.getText().toString();
					if (typed.length() == 0) {
						msgView.setText(R.string.archive_password_msg);
						msgView.setTextColor(0xFFE53935);
						return;
					}
					dlg.dismiss();
					enterArchiveWithPassword(tab, archivePath, startInner, pushHistory, typed);
				}
			});
		}
	}

	private void applyFilter(FileTab tab) {
		if (tab == null) {
			return;
		}
		List<FileItem> out = new ArrayList<FileItem>();
		String f = tab.filter == null ? "" : tab.filter.trim().toLowerCase(Locale.ROOT);
		if (f.length() == 0) {
			out.addAll(tab.allItems);
		} else {
			for (int i = 0; i < tab.allItems.size(); i++) {
				FileItem it = tab.allItems.get(i);
				if (it.name.toLowerCase(Locale.ROOT).contains(f)) {
					out.add(it);
				}
			}
		}
		tab.items = out;
		if (tab.empty != null) {
			tab.empty.setText(f.length() == 0 ? getString(R.string.empty_dir) : getString(R.string.search_empty));
			tab.empty.setVisibility(out.isEmpty() ? View.VISIBLE : View.GONE);
		}
		if (tab.adapter != null) {
			tab.adapter.notifyDataSetChanged();
		}
		if (tab.fastScroller != null) {
			tab.fastScroller.refresh();
		}
		if (tab == currentTab()) {
			tab.adapter.updateVisiblePaths();
			updateHeaderForCurrent();
		}
	}

	private void refreshCurrent() {
		FileTab tab = currentTab();
		if (tab == null) {
			return;
		}
		if (tab.archivePath != null) {
			if (tab.archiveIndex != null) {
				loadArchiveInner(tab, tab.archiveInner, false);
			}
			return;
		}
		if (tab.dir == null) {
			return;
		}
		loadDir(tab, tab.dir, false);
	}

	private void reloadCurrent() {
		refreshCurrent();
	}

	private void resortAll() {
		for (int i = 0; i < tabs.size(); i++) {
			FileTab tab = tabs.get(i);
			if (tab.archivePath != null) {
				if (tab.archiveIndex != null) {
					loadArchiveInner(tab, tab.archiveInner, false);
				}
			} else if (tab.dir != null) {
				loadDir(tab, tab.dir, false);
			}
		}
	}

	private void openSearch() {
		FileTab tab = currentTab();
		if (tab == null || tab.dir == null) {
			return;
		}
		searchBar.setVisibility(View.VISIBLE);
		syncingSearch = true;
		etSearch.setText(tab.filter == null ? "" : tab.filter);
		etSearch.setSelection(etSearch.getText().length());
		syncingSearch = false;
		etSearch.requestFocus();
		try {
			InputMethodManager imm = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
			if (imm != null) {
				imm.showSoftInput(etSearch, InputMethodManager.SHOW_IMPLICIT);
			}
		} catch (Exception e) {
			LogDog.e("Main.openSearch", e);
		}
	}

	private void hideKeyboard() {
		try {
			InputMethodManager imm = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
			if (imm != null) {
				imm.hideSoftInputFromWindow(etSearch.getWindowToken(), 0);
			}
		} catch (Exception e) {
			LogDog.e("Main.hideKeyboard", e);
		}
	}

	private void syncSearchBar() {
		FileTab tab = currentTab();
		String f = tab == null || tab.filter == null ? "" : tab.filter;
		if (f.length() > 0) {
			searchBar.setVisibility(View.VISIBLE);
			if (!f.equals(etSearch.getText().toString())) {
				syncingSearch = true;
				etSearch.setText(f);
				etSearch.setSelection(etSearch.getText().length());
				syncingSearch = false;
			}
		} else {
			searchBar.setVisibility(View.GONE);
			if (etSearch.getText().length() > 0) {
				syncingSearch = true;
				etSearch.setText("");
				syncingSearch = false;
			}
		}
	}

	private void onSearchTextChanged(String text) {
		FileTab tab = currentTab();
		if (tab == null) {
			return;
		}
		String f = text == null ? "" : text.trim();
		if (f.equals(tab.filter)) {
			return;
		}
		tab.filter = f;
		tab.selected.clear();
		tab.anchorPath = null;
		applyFilter(tab);
		updateSelectionUi();
		LogDog.op("SEARCH", "搜索 dir=" + tab.dir + " kw=" + f);
	}

	@Override
	public void onFileClick(FileTab tab, FileItem item) {
		if (tab != currentTab()) {
			return;
		}
		if (!tab.selected.isEmpty()) {

			toggleSelect(tab, item);
			return;
		}
		if (item.isDir) {
			if (tab.archivePath != null) {

				if (loadArchiveInner(tab, ArchiveOps.innerOf(item.path), true)) {
					scrollTabTop(tab);
				}
			} else if (ArchiveOps.isSupportedName(item.name)) {

				enterArchive(tab, item.path, "", true);
			} else if (item.type == FileItem.TYPE_ARCHIVE) {

				Codes.alert(this, getString(R.string.archive_parse_failed_title), getString(R.string.archive_unsupported_format));
			} else if (loadDir(tab, item.path, true)) {
				scrollTabTop(tab);
			}
		} else {
			if (tab.archivePath != null) {

				previewArchiveEntry(tab, item);
				return;
			}

			if (ArchiveOps.isSupportedName(item.name)) {
				enterArchive(tab, item.path, "", true);
				return;
			}
			if (item.type == FileItem.TYPE_ARCHIVE) {

				Codes.alert(this, getString(R.string.archive_parse_failed_title), getString(R.string.archive_unsupported_format));
				return;
			}
			openItem(item);
		}
	}

	@Override
	public void onFileLongClick(FileTab tab, FileItem item) {
		if (tab != currentTab()) {
			return;
		}
		if (tab.selected.isEmpty()) {

			tab.selected.clear();
			tab.selected.add(item.path);
			tab.anchorPath = item.path;
			LogDog.op("SELECT", "进入多选 path=" + item.path);
		} else {

			int a = indexOfPath(tab, tab.anchorPath);
			int b = indexOfPath(tab, item.path);
			if (a < 0 || b < 0) {
				tab.selected.add(item.path);
				tab.anchorPath = item.path;
			} else {
				int from = Math.min(a, b);
				int to = Math.max(a, b);
				for (int i = from; i <= to; i++) {
					tab.selected.add(tab.items.get(i).path);
				}
				LogDog.op("SELECT", "连选 " + from + ".." + to + " anchor=" + tab.anchorPath + " to=" + item.path);
			}
		}
		updateSelectionUi();
	}

	private int indexOfPath(FileTab tab, String path) {
		if (tab == null || path == null) {
			return -1;
		}
		for (int i = 0; i < tab.items.size(); i++) {
			if (tab.items.get(i).path.equals(path)) {
				return i;
			}
		}
		return -1;
	}

	private boolean locateInCurrentTab(final String targetPath) {
		final FileTab tab = currentTab();
		if (tab == null || tab.dir == null || targetPath == null || tab.list == null || tab.adapter == null) {
			return false;
		}
		File parent = new File(targetPath).getParentFile();
		if (parent == null || !tab.dir.equals(parent.getAbsolutePath())) {
			return false;
		}
		int pos = indexOfPath(tab, targetPath);
		if (pos < 0 && tab.filter != null && tab.filter.length() > 0) {
			boolean inAll = false;
			for (int i = 0; i < tab.allItems.size(); i++) {
				if (tab.allItems.get(i).path.equals(targetPath)) {
					inAll = true;
					break;
				}
			}
			if (inAll) {
				tab.filter = "";
				applyFilter(tab);
				syncSearchBar();
				pos = indexOfPath(tab, targetPath);
			}
		}
		if (pos < 0) {
			return false;
		}
		final String path = targetPath;
		tab.highlightPath = path;
		final int seq = ++tab.highlightSeq;
		tab.adapter.notifyItemChanged(pos);
		final RecyclerView list = tab.list;
		list.post(new Runnable() {
			@Override
			public void run() {
				if (tab != currentTab() || tab.highlightSeq != seq) {
					return;
				}
				int p = indexOfPath(tab, path);
				if (p < 0) {
					return;
				}
				int offset = Math.max(0, list.getHeight() / 3);
				if (tab.layoutManager instanceof LinearLayoutManager) {
					((LinearLayoutManager) tab.layoutManager).scrollToPositionWithOffset(p, offset);
				} else {
					list.scrollToPosition(p);
				}
				list.postDelayed(new Runnable() {
					@Override
					public void run() {
						if (tab.highlightSeq != seq) {
							return;
						}
						tab.highlightPath = null;
						int q = indexOfPath(tab, path);
						if (q >= 0 && tab.adapter != null) {
							tab.adapter.notifyItemChanged(q);
						}
					}
				}, 1600);
			}
		});
		LogDog.op("LOCATE", "path=" + path + " index=" + pos);
		return true;
	}

	private void toggleSelect(FileTab tab, FileItem item) {
		if (tab.selected.contains(item.path)) {
			tab.selected.remove(item.path);
		} else {
			tab.selected.add(item.path);
		}
		tab.anchorPath = item.path;
		updateSelectionUi();
	}

	private void clearCurrentSelection() {
		FileTab tab = currentTab();
		if (tab != null && (!tab.selected.isEmpty() || tab.anchorPath != null)) {
			tab.selected.clear();
			tab.anchorPath = null;
			updateSelectionUi();
		}
	}

	private void selectAllToggle() {
		FileTab tab = currentTab();
		if (tab == null || tab.items.isEmpty()) {
			return;
		}
		if (isAllSelected(tab)) {
			tab.selected.clear();
			tab.anchorPath = null;
		} else {
			for (int i = 0; i < tab.items.size(); i++) {
				tab.selected.add(tab.items.get(i).path);
			}
		}
		updateSelectionUi();
		LogDog.op("SELECT", (tab.selected.isEmpty() ? "全不选" : "全选") + " count=" + tab.selected.size());
	}

	private boolean isAllSelected(FileTab tab) {
		if (tab.items.isEmpty()) {
			return false;
		}
		for (int i = 0; i < tab.items.size(); i++) {
			if (!tab.selected.contains(tab.items.get(i).path)) {
				return false;
			}
		}
		return true;
	}

	private void updateSelectionUi() {
		updateSelectionUi(true);
	}

	private void updateSelectionUi(boolean notifyAdapter) {

		syncBottomBarMode();
		FileTab tab = currentTab();
		boolean selMode = tab != null && !tab.selected.isEmpty();
		if (!selMode && tab != null) {
			tab.anchorPath = null;
		}
		if (selMode) {
			normalBar.setVisibility(View.GONE);
			selectBar.setVisibility(View.VISIBLE);
			barSelect.setVisibility(View.VISIBLE);
			barNormal.setVisibility(View.GONE);
			bottomBar.setVisibility(View.VISIBLE);
			tvSelCount.setText(getString(R.string.selected_count, tab.selected.size()));
			btnSelectAll.setText(isAllSelected(tab) ? R.string.deselect_all : R.string.select_all);
			boolean single = tab.selected.size() == 1;

			boolean archiveTab = tab.archivePath != null;
			boolean editableZip = !archiveTab || (tab.archiveIndex != null && ArchiveOps.isWritableIndex(tab.archiveIndex));
			if (cutCell != null) {
				cutCell.setEnabled(!archiveTab);
				cutCell.setAlpha(archiveTab ? 0.35f : 1f);
			}
			if (deleteCell != null) {
				deleteCell.setEnabled(editableZip);
				deleteCell.setAlpha(editableZip ? 1f : 0.35f);
			}
			if (renameCell != null) {
				renameCell.setEnabled(single && editableZip);
				renameCell.setAlpha(single && editableZip ? 1f : 0.35f);
			}
			if (moreCell != null) {

				moreCell.setEnabled(!archiveTab);
				moreCell.setAlpha(archiveTab ? 0.35f : 1f);
			}
		} else {
			normalBar.setVisibility(View.VISIBLE);
			selectBar.setVisibility(View.GONE);
			barNormal.setVisibility(View.VISIBLE);
			barSelect.setVisibility(View.GONE);
			bottomBar.setVisibility(View.VISIBLE);
		}
		positionPasteBar(selMode);
		if (notifyAdapter && tab != null && tab.adapter != null) {
			tab.adapter.notifyDataSetChanged();
		}
	}

	private boolean isArchiveTab() {
		FileTab tab = currentTab();
		return tab != null && tab.archivePath != null;
	}

	private void syncBottomBarMode() {
		boolean archive = isArchiveTab();
		if (archive != barArchiveMode) {
			barArchiveMode = archive;
			buildBottomBar();
		}
	}

	private void buildBottomBar() {
		barNormal.removeAllViews();
		barSelect.removeAllViews();
		bottomIcons.clear();
		bottomLabels.clear();
		ivSortIndicator = null;
		cellSortIndicator = null;
		cutCell = null;
		deleteCell = null;
		renameCell = null;
		moreCell = null;
		final boolean archiveTab = isArchiveTab();

		addBottomCell(barNormal, R.drawable.ic_search, R.string.toolbar_search, new View.OnClickListener() {
			@Override
			public void onClick(View v) {
				openSearch();
			}
		});
		addBottomCell(barNormal, R.drawable.ic_refresh, R.string.toolbar_refresh, new View.OnClickListener() {
			@Override
			public void onClick(View v) {
				FileTab tab = currentTab();
				if (tab != null && tab.dir != null && tab.archivePath == null) {
					ThumbLoader.get(MainActivity.this).forceRefreshDir(tab.dir);
				}
				refreshCurrent();
				LogDog.op("REFRESH", "手动刷新");
			}
		});
		if (archiveTab) {

			addBottomCell(barNormal, R.drawable.ic_extract, R.string.archive_extract_here, new View.OnClickListener() {
				@Override
				public void onClick(View v) {
					extractArchiveHere();
				}
			});
		} else {
			addBottomCell(barNormal, R.drawable.ic_new, R.string.toolbar_new, new View.OnClickListener() {
				@Override
				public void onClick(View v) {
					showNewChooser();
				}
			});
		}
		addBottomSortCell(barNormal, new View.OnClickListener() {
			@Override
			public void onClick(View v) {
				showSortDialog();
			}
		});
		addBottomCell(barNormal, R.drawable.ic_view, R.string.view_mode_title, new View.OnClickListener() {
			@Override
			public void onClick(View v) {
				showViewModeDialog();
			}
		});

		addBottomCell(barSelect, R.drawable.ic_copy, R.string.copy, new View.OnClickListener() {
			@Override
			public void onClick(View v) {
				doClipboard(Clip.MODE_COPY);
			}
		});
		cutCell = addBottomCell(barSelect, R.drawable.ic_cut, R.string.cut, new View.OnClickListener() {
			@Override
			public void onClick(View v) {
				doClipboard(Clip.MODE_CUT);
			}
		});
		renameCell = addBottomCell(barSelect, R.drawable.ic_edit, R.string.rename, new View.OnClickListener() {
			@Override
			public void onClick(View v) {
				FileTab tab = currentTab();
				if (tab == null || tab.selected.size() != 1) {
					return;
				}
				showRenameDialog(tab.selected.iterator().next());
			}
		});
		deleteCell = addBottomCell(barSelect, R.drawable.ic_delete, R.string.delete, new View.OnClickListener() {
			@Override
			public void onClick(View v) {
				doDelete();
			}
		});
		addBottomCell(barSelect, R.drawable.ic_select_all, R.string.select_all, new View.OnClickListener() {
			@Override
			public void onClick(View v) {
				selectAllToggle();
			}
		});
		moreCell = addBottomCell(barSelect, R.drawable.ic_more, R.string.more, new View.OnClickListener() {
			@Override
			public void onClick(View v) {
				FileTab tab = currentTab();
				if (tab == null || tab.selected.isEmpty()) {
					return;
				}

				if (tab.selected.size() == 1) {
					showMoreDialog(tab.selected.iterator().next(), v);
				} else {
					showMultiMoreDialog(orderedSelected(tab), v);
				}
			}
		});
		int accent = Skin.accent(this);
		for (int i = 0; i < bottomIcons.size(); i++) {
			bottomIcons.get(i).setColorFilter(accent);
		}
	}

	private void showNewChooser() {
		if (currentTab() == null || currentTab().dir == null) {
			return;
		}
		final String[] opts = {getString(R.string.new_folder_title), getString(R.string.new_file_title)};
		Ui.choice(this, getString(R.string.new_choose_title), null, opts, -1, new DialogInterface.OnClickListener() {
			@Override
			public void onClick(DialogInterface d, int which) {
				showCreateDialog(which == 0);
			}
		});
	}

	private static int sortIconRes(int mode) {
		switch (mode) {
			case 0:
				return R.drawable.ic_sort_name_asc;
			case 1:
				return R.drawable.ic_sort_name_desc;
			case 2:
				return R.drawable.ic_sort_size_asc;
			case 3:
				return R.drawable.ic_sort_size_desc;
			case 4:
				return R.drawable.ic_sort_time_asc;
			case 5:
				return R.drawable.ic_sort_time_desc;
			case 6:
				return R.drawable.ic_sort_type_asc;
			default:
				return R.drawable.ic_sort_type_desc;
		}
	}

	private String sortDescText(int mode) {
		switch (mode) {
			case 0:
				return getString(R.string.sort_name_asc);
			case 1:
				return getString(R.string.sort_name_desc);
			case 2:
				return getString(R.string.sort_size_asc);
			case 3:
				return getString(R.string.sort_size_desc);
			case 4:
				return getString(R.string.sort_time_asc);
			case 5:
				return getString(R.string.sort_time_desc);
			case 6:
				return getString(R.string.sort_type_asc);
			default:
				return getString(R.string.sort_type_desc);
		}
	}

	private void updateSortIndicator() {
		if (ivSortIndicator == null) {
			return;
		}
		int mode = Prefs.sort(this);
		ivSortIndicator.setImageResource(sortIconRes(mode));
		ivSortIndicator.setColorFilter(Skin.accent(this));
		if (cellSortIndicator != null) {
			cellSortIndicator.setContentDescription(getString(R.string.toolbar_sort) + "：" + sortDescText(mode));
		}
	}

	private View addBottomSortCell(LinearLayout bar, View.OnClickListener l) {
		LinearLayout cell = new LinearLayout(this);
		cell.setOrientation(LinearLayout.HORIZONTAL);
		cell.setGravity(Gravity.CENTER);
		cell.setClickable(true);
		setRipple(cell);
		int s = Codes.dp(this, 25);
		ImageView iv = new ImageView(this);
		cell.addView(iv, new LinearLayout.LayoutParams(s, s));
		cell.setOnClickListener(l);
		bar.addView(cell, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));
		ivSortIndicator = iv;
		cellSortIndicator = cell;
		updateSortIndicator();
		return cell;
	}

	private View addBottomCell(LinearLayout bar, int iconRes, int labelRes, View.OnClickListener l) {

		LinearLayout cell = new LinearLayout(this);
		cell.setOrientation(LinearLayout.HORIZONTAL);
		cell.setGravity(Gravity.CENTER);
		cell.setClickable(true);
		cell.setContentDescription(getString(labelRes));
		setRipple(cell);
		int s = Codes.dp(this, 25);
		ImageView iv = new ImageView(this);
		iv.setImageResource(iconRes);
		cell.addView(iv, new LinearLayout.LayoutParams(s, s));
		cell.setOnClickListener(l);
		bar.addView(cell, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));
		bottomIcons.add(iv);
		return cell;
	}

	private static void setRipple(View v) {
		try {
			TypedValue tv = new TypedValue();
			if (v.getContext().getTheme().resolveAttribute(android.R.attr.selectableItemBackground, tv, true)) {
				v.setBackgroundResource(tv.resourceId);
			}
		} catch (Exception e) {
			LogDog.e("Main.setRipple", e);
		}
	}

	private void doClipboard(final int mode) {
		final FileTab tab = currentTab();
		if (tab == null || tab.selected.isEmpty()) {
			return;
		}
		final String[] snap = tab.selected.toArray(new String[0]);
		boolean touches = false;
		for (int i = 0; i < snap.length; i++) {
			if (RecycleBin.isRecyclePath(snap[i])) {
				touches = true;
				break;
			}
		}
		if (touches) {

			Codes.recycleGuard(this, new Runnable() {
				@Override
				public void run() {
					performClipboard(mode, tab, snap);
				}
			});
			return;
		}
		performClipboard(mode, tab, snap);
	}

	private void performClipboard(int mode, FileTab tab, String[] snap) {
		if (tab == null || !tabs.contains(tab)) {
			return;
		}
		Clip.set(mode, snap, tab.dir);
		tab.selected.clear();
		tab.anchorPath = null;
		updateSelectionUi();
		refreshPasteBar();
	}

	private void refreshPasteBar() {
		Clip.Snapshot s = Clip.snapshot();

		if (s == null || pasteBusy) {
			pasteBar.setVisibility(View.GONE);
			return;
		}
		pasteBar.setVisibility(View.VISIBLE);
		tvPaste.setText(getString(s.mode == Clip.MODE_CUT ? R.string.paste_bar_cut : R.string.paste_bar, s.paths.length));
		tvPaste.setEnabled(true);
		tvPaste.setAlpha(1f);
		FileTab tab = currentTab();
		positionPasteBar(tab != null && !tab.selected.isEmpty());
	}

	private void setPasteBusy(boolean busy) {
		pasteBusy = busy;
		refreshPasteBar();
	}

	private void cancelPasteClick() {
		setPasteBusy(false);
		LogDog.op("PASTE", "取消粘贴操作");
	}

	private void positionPasteBar(boolean selMode) {
		ViewGroup.LayoutParams lp = pasteBar.getLayoutParams();
		if (lp instanceof FrameLayout.LayoutParams) {
			FrameLayout.LayoutParams flp = (FrameLayout.LayoutParams) lp;
			int bottom = Codes.dp(this, 60);
			if (flp.bottomMargin != bottom) {
				flp.bottomMargin = bottom;
				pasteBar.setLayoutParams(flp);
			}
		}
	}

	private void onPasteClicked() {
		if (pasteBusy) {
			return;
		}

		pasteBusy = true;
		pasteBar.setVisibility(View.GONE);
		tvPaste.setEnabled(false);
		final Clip.Snapshot c = Clip.snapshot();
		if (c == null) {
			setPasteBusy(false);
			return;
		}
		final FileTab tab = currentTab();
		if (tab == null || tab.dir == null) {
			setPasteBusy(false);
			return;
		}
		boolean hasVirtual = false;
		boolean allVirtual = true;
		boolean sameArchive = true;
		String firstArchive = null;
		for (int i = 0; i < c.paths.length; i++) {
			if (ArchiveOps.isVirtual(c.paths[i])) {
				hasVirtual = true;
				String arch = ArchiveOps.archiveOf(c.paths[i]);
				if (firstArchive == null) {
					firstArchive = arch;
				} else if (!firstArchive.equals(arch)) {
					sameArchive = false;
				}
			} else {
				allVirtual = false;
			}
		}
		if (tab.archivePath != null) {

			if (tab.archiveIndex == null || !ArchiveOps.isWritableIndex(tab.archiveIndex)) {
				setPasteBusy(false);
				Codes.alert(this, getString(R.string.archive_readonly_hint));
				return;
			}
			if (c.mode == Clip.MODE_CUT) {
				setPasteBusy(false);
				Codes.alert(this, getString(R.string.archive_cut_not_allowed));
				return;
			}
			if (hasVirtual) {
				setPasteBusy(false);
				Codes.alert(this, getString(R.string.archive_cross_copy_not_supported));
				return;
			}
			proceedArchivePasteInZip(tab, c);
			return;
		}

		final String destDir = tab.dir;
		if (!new File(destDir).isDirectory()) {
			setPasteBusy(false);
			Codes.toast(this, getString(R.string.dir_not_exist));
			return;
		}
		if (hasVirtual) {

			if (!allVirtual || !sameArchive) {
				setPasteBusy(false);
				Codes.alert(this, getString(R.string.archive_cross_copy_not_supported));
				return;
			}
			proceedArchiveExtractPaste(tab, c);
			return;
		}
		boolean guard = RecycleBin.isRecyclePath(destDir);
		if (!guard) {
			for (int i = 0; i < c.paths.length; i++) {
				if (RecycleBin.isRecyclePath(c.paths[i])) {
					guard = true;
					break;
				}
			}
		}
		if (!guard) {

			for (int i = 0; i < c.paths.length; i++) {
				File src = new File(c.paths[i]);
				if (RecycleBin.isRecyclePath(new File(destDir, src.getName()).getAbsolutePath())) {
					guard = true;
					break;
				}
			}
		}
		if (guard) {

			Codes.recycleGuard(this, new Runnable() {
				@Override
				public void run() {
					proceedPasteClick(c, destDir);
				}
			}, new Runnable() {
				@Override
				public void run() {
					cancelPasteClick();
				}
			});
			return;
		}
		proceedPasteClick(c, destDir);
	}

	private interface ConflictHandler {
		void onChoice(int which);
	}

	private void showConflictDialog(int conflicts, final ConflictHandler handler) {
		final String[] opts = {
			getString(R.string.conflict_overwrite),
			getString(R.string.conflict_rename),
			getString(R.string.conflict_skip),
			getString(R.string.cancel)
		};
		final AlertDialog dlg = Ui.choice(this, getString(R.string.conflict_title), getString(R.string.conflict_msg, conflicts),
			opts, -1, new DialogInterface.OnClickListener() {
				@Override
				public void onClick(DialogInterface d, int which) {
					if (which == 3) {
						cancelPasteClick();
						return;
					}
					handler.onChoice(which);
				}
			});
		if (dlg == null) {
			cancelPasteClick();
			return;
		}
		dlg.setOnCancelListener(new DialogInterface.OnCancelListener() {
			@Override
			public void onCancel(DialogInterface d) {
				cancelPasteClick();
			}
		});
		android.widget.Button neg = dlg.getButton(DialogInterface.BUTTON_NEGATIVE);
		if (neg != null) {
			neg.setOnClickListener(new View.OnClickListener() {
				@Override
				public void onClick(View v) {
					cancelPasteClick();
					dlg.dismiss();
				}
			});
		}
	}

	private void proceedPasteClick(final Clip.Snapshot c, final String destDir) {
		int conflicts = 0;
		for (int i = 0; i < c.paths.length; i++) {
			File src = new File(c.paths[i]);
			if (!src.exists()) {
				continue;
			}
			File dst = new File(destDir, src.getName());
			if (dst.getAbsolutePath().equals(src.getAbsolutePath())) {
				continue;
			}
			if (dst.exists()) {
				conflicts++;
			}
		}
		if (conflicts > 0) {
			showConflictDialog(conflicts, new ConflictHandler() {
				@Override
				public void onChoice(int which) {
					executePaste(c, destDir, which);
				}
			});
		} else {
			executePaste(c, destDir, FileOps.CONFLICT_SKIP);
		}
	}

	private void proceedArchiveExtractPaste(final FileTab destTab, final Clip.Snapshot c) {
		final String destDir = destTab.dir;
		int conflicts = 0;
		for (int i = 0; i < c.paths.length; i++) {
			String name = ArchiveOps.innerBaseName(ArchiveOps.innerOf(c.paths[i]));
			if (name.length() == 0) {
				continue;
			}
			File dst = new File(destDir, name);
			if (dst.exists() || FileOps.pathExistsNoFollow(dst)) {
				conflicts++;
			}
		}
		if (conflicts > 0) {
			showConflictDialog(conflicts, new ConflictHandler() {
				@Override
				public void onChoice(int which) {
					executeArchiveExtractPaste(destTab, c, which);
				}
			});
		} else {
			executeArchiveExtractPaste(destTab, c, FileOps.CONFLICT_SKIP);
		}
	}

	private void executeArchiveExtractPaste(final FileTab destTab, final Clip.Snapshot c, final int strategy) {
		final String destDir = destTab.dir;
		final boolean multiThread = Prefs.extractMulti(this);
		final boolean scanMedia = Prefs.mediaRefresh(this);
		final OpProgress progress = OpProgress.show(this, getString(R.string.archive_extract_title));
		submitOp("archive", new Runnable() {
			@Override
			public void run() {
				final FileOps.Result r = new FileOps.Result();
				try {
					ArchiveOps.Index idx = ArchiveOps.openIndex(ArchiveOps.archiveOf(c.paths[0]));
					List<ArchiveOps.ExtractSel> sels = new ArrayList<ArchiveOps.ExtractSel>();
					for (int i = 0; i < c.paths.length; i++) {
						String inner = ArchiveOps.innerOf(c.paths[i]);
						String name = ArchiveOps.innerBaseName(inner);
						if (name.length() == 0) {
							r.addError("压缩包条目无效：" + c.paths[i]);
							continue;
						}
						File target = new File(destDir, name);
						boolean exists = target.exists() || FileOps.pathExistsNoFollow(target);
						if (exists) {
							if (strategy == FileOps.CONFLICT_OVERWRITE) {
								if (!ArchiveOps.deleteFileTree(target)) {
									r.addError("无法覆盖已有目标：" + target.getAbsolutePath());
									continue;
								}
							} else if (strategy == FileOps.CONFLICT_RENAME) {
								target = FileOps.uniqueFile(new File(destDir), name);
							} else {
								r.skipped++;
								continue;
							}
						}
						r.addTarget(target.getAbsolutePath());
						sels.add(new ArchiveOps.ExtractSel(inner, target));
					}
					if (!sels.isEmpty()) {
						ArchiveOps.extract(idx, sels, multiThread, scanMedia, r, progress);
					}
				} catch (Throwable t) {
					LogDog.e("Main.executeArchiveExtractPaste", t);
					r.addError(TaskError.describe(t));
				} finally {
					runOnUiThread(new Runnable() {
						@Override
						public void run() {
							if (progress != null) {
								progress.finish();
							}
							pasteBusy = false;
							if (r.failed == 0) {
								Clip.clearIf(c.token);
							}
							refreshPasteBar();
							showResult(r);
							reloadTabsAffected(new String[0], destDir);
							if (r.failed == 0 && r.targets != null && !r.targets.isEmpty()) {
								locateInCurrentTab(r.targets.get(0));
							}
						}
					});
				}
			}
		});
	}

	private void proceedArchivePasteInZip(final FileTab tab, final Clip.Snapshot c) {
		final ArchiveOps.Index idx = tab.archiveIndex;
		final String parentInner = tab.archiveInner == null ? "" : tab.archiveInner;
		int conflicts = 0;
		for (int i = 0; i < c.paths.length; i++) {
			File src = new File(c.paths[i]);
			if (!src.exists()) {
				continue;
			}
			String full = ArchiveOps.joinInner(parentInner, src.getName());
			if (idx.byPath.containsKey(full)) {
				conflicts++;
			}
		}
		if (conflicts > 0) {
			showConflictDialog(conflicts, new ConflictHandler() {
				@Override
				public void onChoice(int which) {
					executeArchivePasteInZip(tab, c, which);
				}
			});
		} else {
			executeArchivePasteInZip(tab, c, FileOps.CONFLICT_SKIP);
		}
	}

	private void executeArchivePasteInZip(final FileTab tab, final Clip.Snapshot c, final int strategy) {
		final String archivePath = tab.archivePath;
		final String parentInner = tab.archiveInner == null ? "" : tab.archiveInner;
		final boolean multiThread = Prefs.compressMulti(this);
		final OpProgress progress = OpProgress.show(this, getString(R.string.archive_paste_title));
		submitOp("archive", new Runnable() {
			@Override
			public void run() {
				final FileOps.Result r = new FileOps.Result();
				ArchiveOps.Index refreshed = null;
				try {
					ArchiveOps.Index idx = ArchiveOps.openIndex(archivePath);
					if (!ArchiveOps.isWritableIndex(idx)) {
						throw new IOException(getString(R.string.archive_readonly_hint));
					}
					if (parentInner.length() > 0) {
						ArchiveOps.Entry parentEntry = idx.entryOf(parentInner);
						if (parentEntry == null || !parentEntry.isDir) {
							throw new IOException("压缩包内目录不存在：" + parentInner);
						}
					}
					List<ArchiveOps.CompressItem> items = new ArrayList<ArchiveOps.CompressItem>();
					for (int i = 0; i < c.paths.length; i++) {
						File src = new File(c.paths[i]);
						if (!src.exists()) {
							r.addError("源文件不存在：" + src.getAbsolutePath());
							continue;
						}
						String name = src.getName();
						String full = ArchiveOps.joinInner(parentInner, name);
						if (idx.byPath.containsKey(full)) {
							if (strategy == FileOps.CONFLICT_RENAME) {
								name = ArchiveOps.uniqueInnerName(idx, parentInner, name);
							} else if (strategy == FileOps.CONFLICT_SKIP) {
								r.skipped++;
								continue;
							}
						}
						items.add(new ArchiveOps.CompressItem(src, name));
					}
					if (!items.isEmpty()) {
						ArchiveOps.addToZip(idx, parentInner, items, multiThread, false, r, progress);
					}
					refreshed = ArchiveOps.openIndex(archivePath);
				} catch (Throwable t) {
					LogDog.e("Main.executeArchivePasteInZip", t);
					r.addError(TaskError.describe(t));
				}
				final ArchiveOps.Index newIndex = refreshed;
				runOnUiThread(new Runnable() {
					@Override
					public void run() {
						if (progress != null) {
							progress.finish();
						}
						pasteBusy = false;
						if (r.failed == 0) {
							Clip.clearIf(c.token);
						}
						refreshPasteBar();
						showResult(r);
						if (tabs.contains(tab) && archivePath.equals(tab.archivePath) && newIndex != null) {
							tab.archiveIndex = newIndex;
							tab.archiveFormat = newIndex.format;
							if (tab == currentTab()) {
								loadArchiveInner(tab, tab.archiveInner, false);
							} else {
								tab.items = new ArrayList<FileItem>();
								tab.allItems = new ArrayList<FileItem>();
							}
						}
					}
				});
			}
		});
	}

	private void executePaste(final Clip.Snapshot c, final String destDir, final int strategy) {
		final boolean cut = c.mode == Clip.MODE_CUT;
		final boolean scanMedia = Prefs.mediaRefresh(this);
		final boolean multiThread = Prefs.multiCopy(this);
		final OpProgress progress = OpProgress.show(this, getString(cut ? R.string.op_move : R.string.copy));
		submitOp("paste", new Runnable() {
			@Override
			public void run() {
				final FileOps.Result r = new FileOps.Result();
				try {
					FileOps.paste(c.paths, destDir, cut, strategy, r, scanMedia, multiThread, progress);
				} catch (Throwable t) {
					LogDog.e("Main.executePaste", t);
					r.addError(TaskError.describe(t));
				} finally {
					runOnUiThread(new Runnable() {
						@Override
						public void run() {
							if (progress != null) {
								progress.finish();
							}
							pasteBusy = false;
							if (r.failed == 0) {
								Clip.clearIf(c.token);
							}
							refreshPasteBar();
							showResult(r);
							reloadTabsAffected(c.paths, destDir);
							if (r.targets != null && !r.targets.isEmpty()) {
								locateInCurrentTab(r.targets.get(0));
							}
						}
					});
				}
			}
		});
	}

	private void doDelete() {
		final FileTab tab = currentTab();
		if (tab == null || tab.selected.isEmpty()) {
			return;
		}
		final String[] snap = tab.selected.toArray(new String[0]);
		if (tab.archivePath != null) {
			deleteArchiveInner(tab, snap);
			return;
		}
		final boolean recycle = Prefs.recycle(this);
		int recyclable = 0;
		boolean touchesRecycle = false;
		for (int i = 0; i < snap.length; i++) {
			if (RecycleBin.isRecyclePath(snap[i])) {
				touchesRecycle = true;
			}
			if (RecycleBin.volumeRootFor(snap[i]) != null && !RecycleBin.isForbiddenRoot(snap[i])
				&& !RecycleBin.isRecyclePath(snap[i])) {
				recyclable++;
			}
		}
		String msg;
		if (recycle) {
			int perm = snap.length - recyclable;
			if (perm > 0) {
				msg = getString(R.string.delete_confirm_mixed, snap.length, perm);
			} else {
				msg = getString(R.string.delete_confirm_recycle, snap.length);
			}
		} else {
			msg = getString(R.string.delete_confirm_permanent, snap.length);
		}
		if (touchesRecycle) {

			msg = msg + "\n\n" + getString(R.string.recycle_touch_warning);
		}
		final String finalMsg = msg;
		final boolean guard = touchesRecycle;
		LinearLayout delBox = new LinearLayout(this);
		delBox.setOrientation(LinearLayout.VERTICAL);
		int dm = Codes.dp(this, 20);
		delBox.setPadding(dm, Codes.dp(this, 8), dm, Codes.dp(this, 4));
		TextView delMsg = new TextView(this);
		delMsg.setText(finalMsg);
		delMsg.setTextSize(15f);
		delMsg.setTextColor(Skin.text(this));
		delMsg.setTextIsSelectable(true);
		delBox.addView(delMsg, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
		new AlertDialog.Builder(this)
			.setTitle(R.string.delete)
			.setView(delBox)
			.setPositiveButton(R.string.ok, new DialogInterface.OnClickListener() {
				@Override
				public void onClick(DialogInterface d, int w) {
					final boolean scanMedia = Prefs.mediaDelete(MainActivity.this);
					if (guard) {
						Codes.confirm(MainActivity.this, getString(R.string.recycle_guard_title), getString(R.string.recycle_touch_confirm_again),
							getString(R.string.ok), new DialogInterface.OnClickListener() {
								@Override
								public void onClick(DialogInterface d2, int w2) {
									Codes.requireCaptcha(MainActivity.this, new Runnable() {
										@Override
										public void run() {
											startDelete(snap, recycle, tab, scanMedia);
										}
									});
								}
							});
					} else {
						startDelete(snap, recycle, tab, scanMedia);
					}
				}
			})
			.setNegativeButton(R.string.cancel, null)
			.show();
	}

	private void startDelete(final String[] snap, final boolean recycle, final FileTab tab, final boolean scanMedia) {
		final OpProgress progress = OpProgress.show(this, getString(R.string.delete));
		final boolean multiDelete = Prefs.multiDelete(this);
		final boolean multiRecycle = Prefs.multiRecycle(this);
		submitOp("delete", new Runnable() {
			@Override
			public void run() {
				final FileOps.Result r = new FileOps.Result();
				try {
					FileOps.deleteBatch(snap, recycle, r, scanMedia, progress, multiDelete, multiRecycle);
				} finally {
					runOnUiThread(new Runnable() {
						@Override
						public void run() {
							if (progress != null) {
								progress.finish();
							}
						}
					});
				}
				runOnUiThread(new Runnable() {
					@Override
					public void run() {
						showResult(r);
						String destDir = tab.dir != null ? tab.dir : Environment.getExternalStorageDirectory().getAbsolutePath();
						reloadTabsAffected(snap, destDir);
					}
				});
			}
		});
	}

	private void deleteArchiveInner(final FileTab tab, final String[] snap) {
		if (tab == null || tab.archiveIndex == null || snap == null || snap.length == 0) {
			return;
		}
		if (!ArchiveOps.isWritableIndex(tab.archiveIndex)) {
			Codes.alert(this, getString(R.string.archive_edit_failed), getString(R.string.archive_readonly_hint));
			return;
		}
		new AlertDialog.Builder(this)
			.setTitle(R.string.delete)
			.setMessage(getString(R.string.archive_delete_inner_confirm, snap.length))
			.setPositiveButton(R.string.ok, new DialogInterface.OnClickListener() {
				@Override
				public void onClick(DialogInterface d, int w) {
					startDeleteArchiveInner(tab, snap);
				}
			})
			.setNegativeButton(R.string.cancel, null)
			.show();
	}

	private void startDeleteArchiveInner(final FileTab tab, final String[] snap) {
		final String archivePath = tab.archivePath;
		final String password = tab.archiveIndex == null ? null : tab.archiveIndex.password;
		final String innerDir = tab.archiveInner;
		final OpProgress progress = OpProgress.show(this, getString(R.string.delete));
		submitOp("archive", new Runnable() {
			@Override
			public void run() {
				final FileOps.Result r = new FileOps.Result();
				try {
					ArchiveOps.Index idx = ArchiveOps.openIndex(archivePath, password);
					List<String> inners = new ArrayList<String>();
					for (int i = 0; i < snap.length; i++) {
						inners.add(ArchiveOps.innerOf(snap[i]));
					}
					ArchiveOps.deleteFromZip(idx, inners, Prefs.mediaRefresh(MainActivity.this), r, progress);
				} catch (Throwable t) {
					LogDog.e("Main.deleteArchiveInner", t);
					r.addError(TaskError.describe(t));
				} finally {
					runOnUiThread(new Runnable() {
						@Override
						public void run() {
							if (progress != null) {
								progress.finish();
							}
							if (isFinishing() || isDestroyed() || !tabs.contains(tab)) {
								return;
							}
							if (r.failed > 0 || !r.errors.isEmpty()) {
								String msg = r.errors.isEmpty() ? getString(R.string.unknown_error) : r.errors.get(0);
								Codes.alert(MainActivity.this, getString(R.string.archive_edit_failed), msg);
								return;
							}
							Codes.toast(MainActivity.this, getString(R.string.archive_delete_ok));
							reopenArchiveAt(tab, innerDir);
						}
					});
				}
			}
		});
	}

	private void renameArchiveInner(final String virtualPath) {
		final FileTab tab = currentTab();
		if (tab == null || tab.archiveIndex == null || tab.archivePath == null) {
			return;
		}
		if (!ArchiveOps.isWritableIndex(tab.archiveIndex)) {
			Codes.alert(this, getString(R.string.archive_edit_failed), getString(R.string.archive_readonly_hint));
			return;
		}
		final String archivePath = tab.archivePath;
		final String password = tab.archiveIndex.password;
		final String innerPath = ArchiveOps.innerOf(virtualPath);
		final String oldName = ArchiveOps.innerBaseName(innerPath);
		final EditText et = makeInput(oldName);
		new AlertDialog.Builder(this)
			.setTitle(R.string.rename_title)
			.setView(wrapInput(et))
			.setPositiveButton(R.string.ok, new DialogInterface.OnClickListener() {
				@Override
				public void onClick(DialogInterface d, int w) {
					final String name = et.getText().toString().trim();
					if (!FileOps.checkName(name)) {
						Codes.toast(MainActivity.this, getString(R.string.err_invalid_name));
						return;
					}
					if (name.equals(oldName)) {
						return;
					}
					final OpProgress progress = OpProgress.show(MainActivity.this, getString(R.string.rename_title));
					submitOp("archive", new Runnable() {
						@Override
						public void run() {
							final FileOps.Result r = new FileOps.Result();
							try {
								ArchiveOps.Index idx = ArchiveOps.openIndex(archivePath, password);
								ArchiveOps.renameInZip(idx, innerPath, name, Prefs.mediaRefresh(MainActivity.this), r, progress);
							} catch (Throwable t) {
								LogDog.e("Main.renameArchiveInner", t);
								r.addError(TaskError.describe(t));
							} finally {
								runOnUiThread(new Runnable() {
									@Override
									public void run() {
										if (progress != null) {
											progress.finish();
										}
										if (isFinishing() || isDestroyed() || !tabs.contains(tab)) {
											return;
										}
										if (r.failed > 0 || !r.errors.isEmpty()) {
											String msg = r.errors.isEmpty() ? getString(R.string.unknown_error) : r.errors.get(0);
											Codes.alert(MainActivity.this, getString(R.string.archive_edit_failed), msg);
											return;
										}
										Codes.toast(MainActivity.this, getString(R.string.archive_rename_ok));
										reopenArchiveAt(tab, ArchiveOps.innerParent(innerPath));
									}
								});
							}
						}
					});
				}
			})
			.setNegativeButton(R.string.cancel, null)
			.show();
	}

	private void showNewFolderInArchive() {
		final FileTab tab = currentTab();
		if (tab == null || tab.archiveIndex == null || tab.archivePath == null) {
			return;
		}
		if (!ArchiveOps.isWritableIndex(tab.archiveIndex)) {
			Codes.alert(this, getString(R.string.archive_edit_failed), getString(R.string.archive_readonly_hint));
			return;
		}
		final String archivePath = tab.archivePath;
		final String password = tab.archiveIndex.password;
		final String innerDir = tab.archiveInner;
		final EditText et = new EditText(this);
		et.setSingleLine(true);
		et.setTextColor(Skin.text(this));
		et.setHintTextColor(Skin.textSecondary(this));
		et.setHint(R.string.archive_folder_name_hint);
		new AlertDialog.Builder(this)
			.setTitle(R.string.archive_new_folder_title)
			.setView(wrapInput(et))
			.setPositiveButton(R.string.ok, new DialogInterface.OnClickListener() {
				@Override
				public void onClick(DialogInterface d, int w) {
					final String name = et.getText().toString().trim();
					if (!FileOps.checkName(name)) {
						Codes.toast(MainActivity.this, getString(R.string.err_invalid_name));
						return;
					}
					final OpProgress progress = OpProgress.show(MainActivity.this, getString(R.string.archive_new_folder_title));
					submitOp("archive", new Runnable() {
						@Override
						public void run() {
							final FileOps.Result r = new FileOps.Result();
							try {
								ArchiveOps.Index idx = ArchiveOps.openIndex(archivePath, password);
								ArchiveOps.newFolderInZip(idx, innerDir, name, Prefs.mediaRefresh(MainActivity.this), r, progress);
							} catch (Throwable t) {
								LogDog.e("Main.showNewFolderInArchive", t);
								r.addError(TaskError.describe(t));
							} finally {
								runOnUiThread(new Runnable() {
									@Override
									public void run() {
										if (progress != null) {
											progress.finish();
										}
										if (isFinishing() || isDestroyed() || !tabs.contains(tab)) {
											return;
										}
										if (r.failed > 0 || !r.errors.isEmpty()) {
											String msg = r.errors.isEmpty() ? getString(R.string.unknown_error) : r.errors.get(0);
											Codes.alert(MainActivity.this, getString(R.string.archive_edit_failed), msg);
											return;
										}
										Codes.toast(MainActivity.this, getString(R.string.archive_folder_ok));
										reopenArchiveAt(tab, innerDir);
									}
								});
							}
						}
					});
				}
			})
			.setNegativeButton(R.string.cancel, null)
			.show();
	}

	private void showRenameDialog(final String path) {
		if (ArchiveOps.isVirtual(path)) {
			renameArchiveInner(path);
			return;
		}
		final File f = new File(path);
		if (!f.exists()) {
			Codes.toast(this, getString(R.string.dir_not_exist));
			return;
		}
		if (RecycleBin.isRecyclePath(path)) {
			Codes.recycleGuard(this, new Runnable() {
				@Override
				public void run() {
					renameDialogInner(path);
				}
			});
			return;
		}
		renameDialogInner(path);
	}

	private void renameDialogInner(final String path) {
		final File f = new File(path);
		if (!f.exists()) {
			Codes.toast(this, getString(R.string.dir_not_exist));
			return;
		}
		final EditText et = makeInput(f.getName());
		new AlertDialog.Builder(this)
			.setTitle(R.string.rename_title)
			.setView(wrapInput(et))
			.setPositiveButton(R.string.ok, new DialogInterface.OnClickListener() {
				@Override
				public void onClick(DialogInterface d, int w) {
					String name = et.getText().toString().trim();
					if (!FileOps.checkName(name)) {
						Codes.toast(MainActivity.this, getString(R.string.err_invalid_name));
						return;
					}
					if (name.equals(f.getName())) {
						return;
					}
					if (new File(f.getParentFile(), name).exists()) {
						Codes.toast(MainActivity.this, getString(R.string.err_name_exists));
						return;
					}
					String newPath = new File(f.getParentFile(), name).getAbsolutePath();
					if (FileOps.isPathBusy(path) || FileOps.isPathBusy(newPath)) {

						Codes.alert(MainActivity.this, getString(R.string.op_busy_title), getString(R.string.op_path_busy));
						return;
					}
					StringBuilder msg = new StringBuilder();
					boolean ok = FileOps.rename(path, name, msg, Prefs.mediaRefresh(MainActivity.this));
					if (ok) {
						Codes.toast(MainActivity.this, getString(R.string.rename_ok));
					} else {
						TaskError.severe(MainActivity.this, getString(R.string.rename_failed), msg.toString());
					}
					reloadCurrent();
					if (ok) {
						locateInCurrentTab(new File(f.getParentFile(), name).getAbsolutePath());
					}
				}
			})
			.setNegativeButton(R.string.cancel, null)
			.show();
	}

	private EditText makeInput(String def) {
		EditText et = new EditText(this);
		et.setSingleLine(true);
		et.setTextColor(Skin.text(this));
		et.setHintTextColor(Skin.textSecondary(this));
		if (def != null) {
			et.setText(def);
			et.setSelection(def.length());
		}
		return et;
	}

	private View wrapInput(EditText et) {
		FrameLayout box = new FrameLayout(this);
		int m = Codes.dp(this, 20);
		box.setPadding(m, Codes.dp(this, 8), m, 0);
		box.addView(et, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
		return box;
	}

	private void showCreateDialog(final boolean isDir) {
		final FileTab tab = currentTab();
		if (tab == null || tab.dir == null) {
			return;
		}
		if (RecycleBin.isRecyclePath(tab.dir)) {

			Codes.recycleGuard(this, new Runnable() {
				@Override
				public void run() {
					showCreateDialogInner(isDir);
				}
			});
			return;
		}
		showCreateDialogInner(isDir);
	}

	private void showCreateDialogInner(final boolean isDir) {
		final FileTab tab = currentTab();
		if (tab == null || tab.dir == null) {
			return;
		}
		final String dir = tab.dir;
		final String defName = getString(isDir ? R.string.new_folder_title : R.string.new_file_title);
		final EditText et = makeInput(defName);
		new AlertDialog.Builder(this)
			.setTitle(isDir ? R.string.new_folder_title : R.string.new_file_title)
			.setView(wrapInput(et))
			.setPositiveButton(R.string.ok, new DialogInterface.OnClickListener() {
				@Override
				public void onClick(DialogInterface d, int w) {
					String name = et.getText().toString().trim();
					if (!FileOps.checkName(name)) {
						Codes.toast(MainActivity.this, getString(R.string.err_invalid_name));
						return;
					}

					File target = uniqueCreateTarget(new File(dir), name);
					if (FileOps.isPathBusy(target.getAbsolutePath())) {
						Codes.alert(MainActivity.this, getString(R.string.op_busy_title), getString(R.string.op_path_busy));
						return;
					}
					String finalName = target.getName();
					StringBuilder msg = new StringBuilder();
					boolean ok = FileOps.create(new File(dir), finalName, isDir, msg, Prefs.mediaRefresh(MainActivity.this));
					if (ok) {
						Codes.toast(MainActivity.this, getString(R.string.done));
					} else {
						TaskError.severe(MainActivity.this, getString(R.string.create_failed), msg.toString());
					}
					reloadCurrent();
					if (ok) {
						locateInCurrentTab(target.getAbsolutePath());
					}
				}
			})
			.setNegativeButton(R.string.cancel, null)
			.show();
	}

	private File uniqueCreateTarget(File dir, String name) {
		File f = new File(dir, name);
		if (!f.exists()) {
			return f;
		}
		int dot = name.lastIndexOf('.');
		String base = dot > 0 ? name.substring(0, dot) : name;
		String ext = dot > 0 ? name.substring(dot) : "";
		int i = 1;
		while (i < 100000) {
			f = new File(dir, base + "（" + i + "）" + ext);
			if (!f.exists()) {
				return f;
			}
			i++;
		}
		return new File(dir, base + "（" + System.currentTimeMillis() + "）" + ext);
	}

	private void openItem(FileItem it) {
		File f = new File(it.path);
		if (!f.exists()) {
			Codes.toast(this, getString(R.string.dir_not_exist));
			return;
		}
		if (it.type == FileItem.TYPE_IMAGE) {
			ViewerActivity.start(this, it.path, ViewerActivity.MODE_IMAGE);
			return;
		}
		if (it.type == FileItem.TYPE_VIDEO) {
			ViewerActivity.start(this, it.path, ViewerActivity.MODE_VIDEO);
			return;
		}
		if (it.type == FileItem.TYPE_TEXT && f.length() <= 2 * 1024 * 1024) {
			ViewerActivity.start(this, it.path, ViewerActivity.MODE_TEXT);
			return;
		}
		openExternal(it.path, false);
	}

	private void ensureFileUriAllowed() {
		try {
			StrictMode.setVmPolicy(new StrictMode.VmPolicy.Builder()
				.detectFileUriExposure()
				.penaltyLog()
				.build());
		} catch (Throwable t) {
			LogDog.e("Main.strictMode", new RuntimeException(t.toString()));
		}
	}

	private void openExternal(String path, boolean share) {
		try {
			String mime = Codes.mimeOf(path);
			Intent intent = new Intent(share ? Intent.ACTION_SEND : Intent.ACTION_VIEW);
			int mode = Prefs.openMode(this);
			if (share || mode == 0) {
				Uri uri = FileProvider.uriFor(path);
				intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
				intent.setClipData(ClipData.newRawUri("file", uri));
				if (share) {
					intent.setType(mime);
					intent.putExtra(Intent.EXTRA_STREAM, uri);
				} else {
					intent.setDataAndType(uri, mime);
				}
			} else if (mode == 1) {
				ensureFileUriAllowed();
				intent.setDataAndType(Uri.fromFile(new File(path)), mime);
				intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
			} else {

				intent.setType(mime);
				intent.putExtra("path", path);
				intent.putExtra(Intent.EXTRA_TEXT, path);
			}
			if (!share) {

				intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
			}
			Intent chooser = Intent.createChooser(intent, getString(share ? R.string.share : R.string.open_with));
			chooser.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
			if (!share) {
				chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
			}
			startActivity(chooser);
			LogDog.op(share ? "SHARE" : "OPEN", path + " uriMode=" + (share ? 0 : mode));
		} catch (Exception e) {
			LogDog.e("Main.openExternal", e);
			Codes.toast(this, getString(R.string.no_app_to_open));
		}
	}

	private void showMoreDialog(final String path, View anchor) {
		final File f = new File(path);
		if (!f.exists()) {
			Codes.toast(this, getString(R.string.dir_not_exist));
			return;
		}
		final boolean isDir = f.isDirectory();

		final ArrayList<String> opts = new ArrayList<String>();
		opts.add(getString(R.string.menu_open_external));
		if (!isDir) {
			opts.add(getString(R.string.open_as));
		}
		opts.add(getString(R.string.share));
		opts.add(getString(R.string.archive_compress_zip));

		final boolean archiveFile = !isDir && ArchiveOps.isSupportedName(f.getName());
		if (archiveFile) {
			opts.add(getString(R.string.archive_extract_here));
			opts.add(getString(R.string.archive_extract_same));
			opts.add(getString(R.string.archive_extract_to));
			opts.add(getString(R.string.archive_test_title));
		}
		if (isDir) {
			opts.add(getString(R.string.item_add_bookmark));
		}
		opts.add(getString(R.string.open_in_new_tab));
		opts.add(getString(R.string.menu_properties));
		PopupMenu popup = new PopupMenu(this, anchor);
		for (int i = 0; i < opts.size(); i++) {
			popup.getMenu().add(0, i, i, opts.get(i));
		}
		popup.setOnMenuItemClickListener(new PopupMenu.OnMenuItemClickListener() {
			@Override
			public boolean onMenuItemClick(MenuItem item) {
				String label = opts.get(item.getItemId());
				File parent = f.getParentFile();
				String destDir = parent != null ? parent.getAbsolutePath() : null;
				if (label.equals(getString(R.string.archive_extract_here)) && archiveFile && destDir != null) {
					startArchiveExtract(path, destDir, EXTRACT_MODE_RULE, null);
				} else if (label.equals(getString(R.string.archive_extract_same)) && archiveFile && destDir != null) {
					startArchiveExtract(path, destDir, EXTRACT_MODE_SAME, null);
				} else if (label.equals(getString(R.string.archive_extract_to)) && archiveFile && destDir != null) {
					showExtractDirPicker(path, destDir, null);
				} else if (label.equals(getString(R.string.archive_test_title)) && archiveFile) {
					startArchiveTest(path, null);
				}
				if (label.equals(getString(R.string.menu_open_external))) {
					openExternal(path, false);
				} else if (label.equals(getString(R.string.open_as))) {
					showOpenAsMimeDialog(path);
				} else if (label.equals(getString(R.string.share))) {
					openExternal(path, true);
				} else if (label.equals(getString(R.string.archive_compress_zip))) {
					showCompressDialog(new String[]{path});
				} else if (label.equals(getString(R.string.item_add_bookmark))) {
					addBookmarkPath(path);
				} else if (label.equals(getString(R.string.open_in_new_tab))) {
					openInNewTab(path);
				} else if (label.equals(getString(R.string.menu_properties))) {
					showProperties(path);
				}
				return true;
			}
		});
		popup.show();
	}

	private static boolean validMime(String m) {
		if (m == null) {
			return false;
		}

		return m.matches("[A-Za-z0-9!#$&^_.+-]+/[A-Za-z0-9!#$&^_.+*+-]+");
	}

	private void showOpenAsMimeDialog(final String path) {
		final String[] opts = {
			"image/*", "video/*", "audio/*", "text/*", "text/html",
			"application/pdf", "application/zip", "*/*", getString(R.string.open_as_custom)
		};
		Ui.choice(this, getString(R.string.open_as_title), null, opts, -1, new DialogInterface.OnClickListener() {
			@Override
			public void onClick(DialogInterface d, int which) {
				if (which >= 0 && which < opts.length - 1) {
					openAs(path, opts[which]);
				} else if (which == opts.length - 1) {
					showCustomMimeDialog(path);
				}
			}
		});
	}

	private void showCustomMimeDialog(final String path) {
		final EditText et = makeInput("image/");
		et.setHint(R.string.open_as_hint);
		et.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_VARIATION_URI | android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
		new AlertDialog.Builder(this)
			.setTitle(R.string.open_as_custom_title)
			.setView(wrapInput(et))
			.setPositiveButton(R.string.ok, new DialogInterface.OnClickListener() {
				@Override
				public void onClick(DialogInterface d, int w) {
					String m = et.getText().toString().trim().toLowerCase(Locale.ROOT);
					if (!validMime(m)) {
						Codes.toast(MainActivity.this, getString(R.string.open_as_invalid));
						return;
					}
					openAs(path, m);
				}
			})
			.setNegativeButton(R.string.cancel, null)
			.show();
	}

	private void openAs(String path, String mime) {
		if (!validMime(mime)) {
			Codes.toast(this, getString(R.string.open_as_invalid));
			return;
		}
		try {
			File f = new File(path);
			if (!f.exists() || !f.isFile()) {
				Codes.toast(this, getString(R.string.dir_not_exist));
				return;
			}
			Intent intent = new Intent(Intent.ACTION_VIEW);
			Uri uri;
			int mode = Prefs.openMode(this);
			if (mode == 1) {
				ensureFileUriAllowed();
				uri = Uri.fromFile(f);
			} else {
				uri = FileProvider.uriFor(path);
				intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
				intent.setClipData(ClipData.newRawUri("file", uri));
			}
			intent.setDataAndType(uri, mime);
			intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
			intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
			intent.addCategory(Intent.CATEGORY_DEFAULT);
			if (intent.resolveActivity(getPackageManager()) == null) {
				Codes.toast(this, getString(R.string.open_as_no_app));
				LogDog.op("OPEN_AS", "无匹配应用 " + mime + " " + path);
				return;
			}
			Intent chooser = Intent.createChooser(intent, getString(R.string.open_as_title));
			chooser.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
			chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
			startActivity(chooser);
			LogDog.op("OPEN_AS", mime + " " + path);
		} catch (android.content.ActivityNotFoundException e) {
			LogDog.e("Main.openAs", e);
			Codes.toast(this, getString(R.string.open_as_no_app));
		} catch (Exception e) {
			LogDog.e("Main.openAs", e);
			Codes.toast(this, getString(R.string.no_app_to_open));
		}
	}

	private ArrayList<String> orderedSelected(FileTab tab) {
		ArrayList<String> out = new ArrayList<String>();
		if (tab == null) {
			return out;
		}
		for (int i = 0; i < tab.items.size(); i++) {
			FileItem it = tab.items.get(i);
			if (tab.selected.contains(it.path)) {
				out.add(it.path);
			}
		}
		return out;
	}

	private void showMultiMoreDialog(final ArrayList<String> paths, View anchor) {
		if (paths == null || paths.isEmpty()) {
			return;
		}
		final String[] opts = {getString(R.string.archive_compress_zip), getString(R.string.share), getString(R.string.menu_properties)};
		PopupMenu popup = new PopupMenu(this, anchor);
		for (int i = 0; i < opts.length; i++) {
			popup.getMenu().add(0, i, i, opts[i]);
		}
		popup.setOnMenuItemClickListener(new PopupMenu.OnMenuItemClickListener() {
			@Override
			public boolean onMenuItemClick(MenuItem item) {
				switch (item.getItemId()) {
					case 0:
						showCompressDialog(paths.toArray(new String[0]));
						return true;
					case 1:
						shareMultiple(paths);
						return true;
					case 2:
						showMultiProperties(paths);
						return true;
					default:
						return false;
				}
			}
		});
		popup.show();
	}

	private void shareMultiple(ArrayList<String> paths) {
		try {
			final ArrayList<String> valid = new ArrayList<String>();
			for (int i = 0; i < paths.size(); i++) {
				String p = paths.get(i);
				if (p != null && new File(p).exists()) {
					valid.add(p);
				}
			}
			if (valid.isEmpty()) {
				Codes.toast(this, getString(R.string.dir_not_exist));
				return;
			}
			int mode = Prefs.openMode(this);
			Intent intent = new Intent(Intent.ACTION_SEND_MULTIPLE);
			intent.setType("*/*");
			if (mode == 0) {
				ArrayList<Uri> uris = new ArrayList<Uri>();
				ClipData clip = null;
				for (int i = 0; i < valid.size(); i++) {
					Uri uri = FileProvider.uriFor(valid.get(i));
					uris.add(uri);
					if (clip == null) {
						clip = ClipData.newRawUri("files", uri);
					} else {
						clip.addItem(new ClipData.Item(uri));
					}
				}
				intent.putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris);
				intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
				if (clip != null) {
					intent.setClipData(clip);
				}
			} else if (mode == 1) {
				ensureFileUriAllowed();
				ArrayList<Uri> uris = new ArrayList<Uri>();
				for (int i = 0; i < valid.size(); i++) {
					uris.add(Uri.fromFile(new File(valid.get(i))));
				}
				intent.putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris);
				intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
			} else {
				intent.putStringArrayListExtra("paths", valid);
				intent.putExtra(Intent.EXTRA_TEXT, TextUtils.join("\n", valid));
			}
			Intent chooser = Intent.createChooser(intent, getString(R.string.share));
			chooser.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
			startActivity(chooser);
			LogDog.op("SHARE", "多文件分享 count=" + valid.size() + " uriMode=" + mode);
		} catch (Exception e) {
			LogDog.e("Main.shareMultiple", e);
			Codes.toast(this, getString(R.string.no_app_to_open));
		}
	}

	private void showMultiProperties(final ArrayList<String> paths) {
		if (paths == null || paths.isEmpty()) {
			return;
		}
		final int n = paths.size();
		LinearLayout box = new LinearLayout(this);
		box.setOrientation(LinearLayout.VERTICAL);
		int m = Codes.dp(this, 20);
		box.setPadding(m, Codes.dp(this, 8), m, Codes.dp(this, 4));

		final TextView tvInfo = new TextView(this);
		tvInfo.setTextSize(14);
		tvInfo.setTextColor(Skin.text(this));
		tvInfo.setTextIsSelectable(true);
		tvInfo.setText(getString(R.string.prop_item_count) + ": " + n + "\n"
			+ getString(R.string.prop_total_size) + ": " + getString(R.string.prop_calculating));
		box.addView(tvInfo, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

		LinearLayout btnRow = new LinearLayout(this);
		btnRow.setOrientation(LinearLayout.HORIZONTAL);
		LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
		rowLp.topMargin = Codes.dp(this, 14);
		box.addView(btnRow, rowLp);
		final String allPaths = TextUtils.join("\n", paths);
		TextView btnPaths = propButton(getString(R.string.prop_copy_paths), new View.OnClickListener() {
			@Override
			public void onClick(View v) {
				copyText(allPaths);
			}
		});
		btnRow.addView(btnPaths, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

		ScrollView sv = new ScrollView(this);
		sv.addView(box, new ScrollView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
		final AlertDialog[] dlgRef = new AlertDialog[1];
		dlgRef[0] = new AlertDialog.Builder(this)
			.setTitle(getString(R.string.prop_multi_title, n))
			.setView(sv)
			.setNegativeButton(R.string.close, null)
			.create();
		propDialog = dlgRef[0];
		dlgRef[0].show();
		final String[] pathArr = paths.toArray(new String[0]);
		startTrackedThread("prop-multi", new Runnable() {
			@Override
			public void run() {
				final FileOps.MultiPropResult res = FileOps.multiProp(pathArr);
				runOnUiThread(new Runnable() {
					@Override
					public void run() {
						try {
							if (dlgRef[0].isShowing()) {
								tvInfo.setText(getString(R.string.prop_item_count) + ": " + n + "\n"
									+ getString(R.string.prop_type_file) + ": " + res.files + "  ·  "
									+ getString(R.string.prop_type_dir) + ": " + res.dirs + "\n"
									+ getString(R.string.prop_total_size) + ": " + Codes.formatSize(res.totalSize));
							}
						} catch (Exception e) {
							LogDog.e("Main.multiPropUpdate", e);
							TaskError.noticeGlobal(getString(R.string.task_failed_short, getString(R.string.task_prop)),
								TaskError.describe(e));
						}
						if (res.bad > 0) {
							TaskError.noticeGlobal(getString(R.string.task_failed_short, getString(R.string.task_prop)),
								getString(R.string.prop_partial_failed, res.bad,
									res.firstErr == null ? getString(R.string.unknown_error) : res.firstErr));
						}
					}
				});
			}
		});
	}
	private void addBookmarkPath(final String path) {
		if (path == null) {
			return;
		}
		List<String> list = loadBookmarks();
		if (list.contains(path)) {
			Codes.toast(this, getString(R.string.bookmark_exists));
			return;
		}
		list.add(path);
		saveBookmarks(list);
		Codes.toast(this, getString(R.string.bookmark_added));
		LogDog.op("BOOKMARK", "添加 " + path);
		refreshBookmarkRows();
	}

	private void openInNewTab(final String path) {
		File f = new File(path);
		String target = f.isDirectory() ? path : f.getParent();
		if (target == null || !new File(target).isDirectory()) {
			Codes.toast(this, getString(R.string.dir_not_exist));
			return;
		}
		if (drawerOpen) {
			closeDrawer();
		}
		FileTab old = currentTab();
		if (old != null) {
			old.selected.clear();
			old.anchorPath = null;
		}
		createTab(target, tabs.size(), true);
		updateSelectionUi();
		tabScroll.post(new Runnable() {
			@Override
			public void run() {
				tabScroll.fullScroll(View.FOCUS_RIGHT);
			}
		});
		LogDog.op("TAB", "在新标签中打开 " + target);
	}

	private AlertDialog propDialog;

	private TextView propButton(String text, View.OnClickListener l) {
		TextView tv = new TextView(this);
		tv.setText(text);
		tv.setTextSize(13);
		tv.setTextColor(Skin.accent(this));
		tv.setGravity(Gravity.CENTER);
		int h = Codes.dp(this, 10);
		int v = Codes.dp(this, 7);
		tv.setPadding(h, v, h, v);
		tv.setBackground(Skin.roundRectStroke(0x00000000, Skin.accent(this), Math.max(1, Codes.dp(this, 1)), Codes.dp(this, 8)));
		tv.setClickable(true);
		tv.setOnClickListener(l);
		return tv;
	}

	private void showProperties(final String path) {
		final File f = new File(path);
		if (!f.exists()) {
			Codes.toast(this, getString(R.string.dir_not_exist));
			return;
		}
		final boolean isDir = f.isDirectory();
		final String name = f.getName();

		final String headerInfo = getString(R.string.prop_type) + ": " + getString(isDir ? R.string.prop_type_dir : R.string.prop_type_file) + "\n"
			+ getString(R.string.prop_perm) + ": " + FileOps.permOf(path) + "\n"
			+ getString(R.string.prop_time) + ": " + Codes.formatTime(f.lastModified());
		final String baseInfo = isDir
			? headerInfo + "\n" + getString(R.string.prop_size) + ": " + getString(R.string.prop_calculating)
				+ "\n" + getString(R.string.prop_file_count) + ": " + getString(R.string.prop_calculating)
				+ "\n" + getString(R.string.prop_dir_count) + ": " + getString(R.string.prop_calculating)
			: headerInfo + "\n" + getString(R.string.prop_size) + ": " + Codes.formatSize(f.length());

		LinearLayout box = new LinearLayout(this);
		box.setOrientation(LinearLayout.VERTICAL);
		int m = Codes.dp(this, 20);
		box.setPadding(m, Codes.dp(this, 8), m, Codes.dp(this, 4));

		final TextView tvName = new TextView(this);
		tvName.setText(getString(R.string.prop_name) + ": " + name);
		tvName.setTextSize(14);
		tvName.setTextColor(Skin.text(this));
		tvName.setTextIsSelectable(true);
		box.addView(tvName, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

		final TextView tvPath = new TextView(this);
		String pathLabel = getString(R.string.prop_path) + ": ";
		SpannableString pathLine = new SpannableString(pathLabel + path);
		int linkStart = pathLabel.length();
		int linkEnd = pathLine.length();
		pathLine.setSpan(new ForegroundColorSpan(Skin.accent(this)), linkStart, linkEnd, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
		pathLine.setSpan(new UnderlineSpan(), linkStart, linkEnd, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
		tvPath.setText(pathLine);
		tvPath.setTextSize(14);
		tvPath.setTextColor(Skin.text(this));
		tvPath.setOnLongClickListener(new View.OnLongClickListener() {
			@Override
			public boolean onLongClick(View v) {
				copyText(path);
				return true;
			}
		});
		box.addView(tvPath, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

		final TextView tvInfo = new TextView(this);
		tvInfo.setText(baseInfo);
		tvInfo.setTextSize(14);
		tvInfo.setTextColor(Skin.text(this));
		tvInfo.setTextIsSelectable(true);
		box.addView(tvInfo, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

		final TextView tvHash = new TextView(this);
		tvHash.setTextSize(12);
		tvHash.setTextColor(Skin.accent(this));
		tvHash.setTypeface(Typeface.MONOSPACE);
		tvHash.setVisibility(View.GONE);
		tvHash.setPadding(0, Codes.dp(this, 8), 0, 0);
		tvHash.setOnClickListener(new View.OnClickListener() {
			@Override
			public void onClick(View v) {
				copyText(tvHash.getText().toString());
			}
		});

		final AlertDialog[] dlgRef = new AlertDialog[1];

		final String[] hashAlgs = {"CRC32", "MD5", "SHA-1", "SHA-256"};
		LinearLayout hashRow = new LinearLayout(this);
		hashRow.setOrientation(LinearLayout.HORIZONTAL);
		LinearLayout.LayoutParams hashLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
		hashLp.topMargin = Codes.dp(this, 8);
		box.addView(hashRow, hashLp);
		for (int i = 0; i < hashAlgs.length; i++) {
			final String alg = hashAlgs[i];
			TextView link = new TextView(this);
			link.setText(alg);
			link.setTextSize(13);
			link.setTextColor(Skin.accent(this));
			link.getPaint().setUnderlineText(true);
			link.setPadding(0, Codes.dp(this, 6), Codes.dp(this, 18), Codes.dp(this, 6));
			link.setOnClickListener(new View.OnClickListener() {
				@Override
				public void onClick(View v) {
					if (isDir) {
						Codes.toast(MainActivity.this, getString(R.string.hash_only_file));
						return;
					}
					tvHash.setVisibility(View.VISIBLE);
					tvHash.setText(alg + ": " + getString(R.string.hash_calculating));
					startTrackedThread("prop-hash", new Runnable() {
						@Override
						public void run() {
							StringBuilder err = new StringBuilder();
							final String h = FileOps.hashOf(f, alg, err);
							final String ferr = err.toString();
							runOnUiThread(new Runnable() {
								@Override
								public void run() {
									if (h == null) {
										TaskError.noticeGlobal(getString(R.string.task_failed_short, getString(R.string.task_prop)),
											ferr.length() > 0 ? ferr : getString(R.string.hash_failed));
									}
									if (propDialog != dlgRef[0] || !dlgRef[0].isShowing()) {
										return;
									}
									if (h == null) {
										tvHash.setText(alg + ": " + getString(R.string.hash_failed));
									} else {
										tvHash.setText(alg + ": " + h);
									}
								}
							});
						}
					});
				}
			});
			hashRow.addView(link, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
		}
		box.addView(tvHash, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

		ScrollView sv = new ScrollView(this);
		sv.addView(box, new ScrollView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
		dlgRef[0] = new AlertDialog.Builder(this)
			.setTitle(R.string.prop_title)
			.setView(sv)
			.setNegativeButton(R.string.close, null)
			.create();
		propDialog = dlgRef[0];
		dlgRef[0].show();

		if (isDir) {
			startTrackedThread("prop-stat", new Runnable() {
				@Override
				public void run() {
					final FileOps.DirStat st = FileOps.statTree(f);
					final String ferr = st.bad > 0 ? (st.firstErr == null ? getString(R.string.failed) : st.firstErr) : "";
					runOnUiThread(new Runnable() {
						@Override
						public void run() {
							if (ferr.length() > 0) {
								TaskError.noticeGlobal(getString(R.string.task_failed_short, getString(R.string.task_prop)), ferr);
							}
							try {
								if (propDialog == dlgRef[0] && dlgRef[0].isShowing()) {
									tvInfo.setText(headerInfo
										+ "\n" + getString(R.string.prop_size) + ": " + Codes.formatSize(st.totalSize)
										+ "\n" + getString(R.string.prop_file_count) + ": " + getString(R.string.prop_count_value, st.files)
										+ "\n" + getString(R.string.prop_dir_count) + ": " + getString(R.string.prop_count_value, st.dirs));
								}
							} catch (Exception e) {
								LogDog.e("Main.propUpdate", e);
								TaskError.noticeGlobal(getString(R.string.task_failed_short, getString(R.string.task_prop)),
									TaskError.describe(e));
							}
						}
					});
				}
			});
		}
	}

	private void copyText(String s) {
		try {
			android.content.ClipboardManager cm = (android.content.ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
			cm.setPrimaryClip(ClipData.newPlainText("text", s));
			Codes.toast(this, getString(R.string.copied));
		} catch (Exception e) {
			LogDog.e("Main.copyText", e);
			Codes.toast(this, getString(R.string.copy_failed));
		}
	}

	private void extractArchiveHere() {
		final FileTab tab = currentTab();
		if (tab == null || tab.archivePath == null || tab.archiveIndex == null) {
			return;
		}
		final String archivePath = tab.archivePath;
		final File destDirFile = new File(tab.dir);
		if (!destDirFile.isDirectory()) {
			Codes.alert(this, getString(R.string.archive_extract_exists_title), getString(R.string.dir_not_exist));
			return;
		}
		final ArchiveOps.Index cachedIndex = tab.archiveIndex;
		final String folderName;
		if (ArchiveOps.isSingleTopFolder(cachedIndex)) {
			folderName = ArchiveOps.innerBaseName(ArchiveOps.singleTopFolder(cachedIndex));
		} else {
			folderName = ArchiveOps.baseNameForFolder(new File(archivePath).getName());
		}
		final File targetFolder = new File(tab.dir, folderName);
		if (targetFolder.exists() || FileOps.pathExistsNoFollow(targetFolder)) {
			Codes.alert(this, getString(R.string.archive_extract_exists_title),
				getString(R.string.archive_extract_exists_msg, folderName));
			LogDog.op("ARCHIVE", "一键解压取消：目标已存在 " + targetFolder.getAbsolutePath());
			return;
		}
		final String destDir = tab.dir;
		final boolean multiThread = Prefs.extractMulti(this);
		final boolean scanMedia = Prefs.mediaRefresh(this);
		final OpProgress progress = OpProgress.show(this, getString(R.string.archive_extract_title));
		submitOp("archive", new Runnable() {
			@Override
			public void run() {
				final FileOps.Result r = new FileOps.Result();
				try {

					ArchiveOps.Index idx = ArchiveOps.openIndex(archivePath);
					List<ArchiveOps.ExtractSel> sels = new ArrayList<ArchiveOps.ExtractSel>();
					if (ArchiveOps.isSingleTopFolder(idx)) {
						String topInner = ArchiveOps.singleTopFolder(idx);
						sels.add(new ArchiveOps.ExtractSel(topInner, targetFolder));
					} else {

						if (targetFolder.exists() || FileOps.pathExistsNoFollow(targetFolder)) {
							r.addError(getString(R.string.archive_extract_exists_msg, folderName));
						} else if (!targetFolder.mkdirs() && !targetFolder.isDirectory()) {
							r.addError("无法创建文件夹：" + targetFolder.getAbsolutePath());
						} else {
							List<ArchiveOps.Entry> roots = idx.childrenOf("");
							for (int i = 0; i < roots.size(); i++) {
								ArchiveOps.Entry e = roots.get(i);
								sels.add(new ArchiveOps.ExtractSel(e.path, new File(targetFolder, e.name)));
							}
						}
					}
					if (r.failed == 0 && !sels.isEmpty()) {
						ArchiveOps.extract(idx, sels, multiThread, scanMedia, r, progress);
					}
				} catch (Throwable t) {
					LogDog.e("Main.extractArchiveHere", t);
					r.addError(TaskError.describe(t));
				} finally {
					runOnUiThread(new Runnable() {
						@Override
						public void run() {
							if (progress != null) {
								progress.finish();
							}
							showResult(r);
							reloadTabsAffected(new String[0], destDir);
							LogDog.op("ARCHIVE", "一键解压完成 dest=" + targetFolder.getAbsolutePath()
								+ " ok=" + r.ok + " failed=" + r.failed);
						}
					});
				}
			}
		});
	}

	private interface ArchivePasswordCallback {
		void onPassword(String password);
	}

	private void promptArchivePassword(String archivePath, boolean wrong, final ArchivePasswordCallback callback) {
		int pad = Codes.dp(this, 18);
		LinearLayout box = new LinearLayout(this);
		box.setOrientation(LinearLayout.VERTICAL);
		box.setPadding(pad, Codes.dp(this, 8), pad, Codes.dp(this, 4));
		final TextView msgView = new TextView(this);
		msgView.setText(wrong ? R.string.archive_password_wrong : R.string.archive_password_msg);
		msgView.setTextSize(13);
		msgView.setTextColor(wrong ? 0xFFE53935 : Skin.textSecondary(this));
		box.addView(msgView);
		final EditText input = new EditText(this);
		input.setSingleLine(true);
		input.setTextSize(15);
		input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
		box.addView(input);
		final AlertDialog dlg = new AlertDialog.Builder(this)
			.setTitle(R.string.archive_password_title)
			.setView(box)
			.setPositiveButton(R.string.ok, null)
			.setNegativeButton(R.string.cancel, null)
			.create();
		dlg.show();
		android.widget.Button okButton = dlg.getButton(DialogInterface.BUTTON_POSITIVE);
		if (okButton != null) {
			okButton.setOnClickListener(new View.OnClickListener() {
				@Override
				public void onClick(View v) {
					String typed = input.getText() == null ? "" : input.getText().toString();
					if (typed.length() == 0) {
						msgView.setText(R.string.archive_password_msg);
						msgView.setTextColor(0xFFE53935);
						return;
					}
					dlg.dismiss();
					callback.onPassword(typed);
				}
			});
		}
	}

	private void startArchiveExtract(final String archivePath, final String destDirPath, final int mode, final String password) {
		startArchiveExtract(archivePath, destDirPath, mode, password, null);
	}

	private void startArchiveExtract(final String archivePath, final String destDirPath, final int mode, final String password,
	                                 final ArchiveOps.Index cachedIndex) {
		final File baseDir = new File(destDirPath);
		if (!baseDir.isDirectory()) {
			Codes.alert(this, getString(R.string.archive_extract_exists_title), getString(R.string.dir_not_exist));
			return;
		}
		final OpProgress progress = OpProgress.show(this, getString(R.string.archive_extract_title));
		if (progress != null) {
			progress.onPhase(0);
		}
		submitOp("archive", new Runnable() {
			@Override
			public void run() {
				final FileOps.Result r = new FileOps.Result();
				boolean needPassword = false;
				boolean wrongPassword = false;
				try {

					if (cachedIndex == null && ArchiveOps.isRarName(archivePath)) {
						int failedBefore = r.failed;
						int errorsBefore = r.errors.size();
						ArchiveOps.extractRarFresh(archivePath, destDirPath, mode, password,
							Prefs.extractMulti(MainActivity.this), Prefs.mediaRefresh(MainActivity.this), r, progress);
						if (r.failed == failedBefore) {
							return;
						}

						int realFormat = ArchiveOps.sniffFormat(new File(archivePath));
						if (realFormat == ArchiveOps.FORMAT_UNKNOWN || realFormat == ArchiveOps.FORMAT_RAR) {
							return;
						}
						LogDog.op("ARCHIVE", "扩展名与实际格式不符 扩展名格式=RAR 文件头格式=" + realFormat + " path=" + archivePath);
						while (r.errors.size() > errorsBefore) {
							r.errors.remove(r.errors.size() - 1);
						}
						r.failed = failedBefore;
					}

					ArchiveOps.Index idx = cachedIndex != null ? cachedIndex : ArchiveOps.openIndex(archivePath, password);
					List<ArchiveOps.ExtractSel> sels = new ArrayList<ArchiveOps.ExtractSel>();
					List<ArchiveOps.Entry> roots = idx.childrenOf("");
					boolean singleTop = ArchiveOps.isSingleTopFolder(idx);
					if (mode == EXTRACT_MODE_CUSTOM) {
						if (roots.isEmpty()) {
							r.addError("压缩包是空的，没有可解压的内容");
						}
						for (int i = 0; i < roots.size(); i++) {
							ArchiveOps.Entry e = roots.get(i);
							File target = new File(baseDir, e.name);
							if (target.exists() || FileOps.pathExistsNoFollow(target)) {
								r.addError(getString(R.string.archive_target_exists_msg, e.name));
							} else {
								sels.add(new ArchiveOps.ExtractSel(e.path, target));
							}
						}
					} else {
						String baseFolder = ArchiveOps.baseNameForFolder(new File(archivePath).getName());
						String folderName = (mode == EXTRACT_MODE_RULE && singleTop)
							? ArchiveOps.innerBaseName(ArchiveOps.singleTopFolder(idx)) : baseFolder;
						File targetFolder = new File(baseDir, folderName);
						if (targetFolder.exists() || FileOps.pathExistsNoFollow(targetFolder)) {
							r.addError(getString(R.string.archive_extract_exists_msg, folderName));
						} else if (mode == EXTRACT_MODE_RULE && singleTop) {
							sels.add(new ArchiveOps.ExtractSel(ArchiveOps.singleTopFolder(idx), targetFolder));
						} else if (roots.isEmpty()) {
							r.addError("压缩包是空的，没有可解压的内容");
						} else if (!targetFolder.mkdirs() && !targetFolder.isDirectory()) {
							r.addError("无法创建文件夹：" + targetFolder.getAbsolutePath());
						} else {
							for (int i = 0; i < roots.size(); i++) {
								ArchiveOps.Entry e = roots.get(i);
								sels.add(new ArchiveOps.ExtractSel(e.path, new File(targetFolder, e.name)));
							}
						}
					}
					if (r.failed == 0 && !sels.isEmpty()) {
						ArchiveOps.extract(idx, sels, Prefs.extractMulti(MainActivity.this), Prefs.mediaRefresh(MainActivity.this), r, progress);
					}
				} catch (ArchiveOps.PasswordException pe) {
					needPassword = true;
					wrongPassword = pe.wrong;
				} catch (Throwable t) {
					LogDog.e("Main.startArchiveExtract", t);
					r.addError(TaskError.describe(t));
				} finally {
					final boolean fNeed = needPassword;
					final boolean fWrong = wrongPassword;
					runOnUiThread(new Runnable() {
						@Override
						public void run() {
							if (progress != null) {
								progress.finish();
							}
							if (isFinishing() || isDestroyed()) {
								return;
							}
							if (fNeed) {
								promptArchivePassword(archivePath, fWrong, new ArchivePasswordCallback() {
									@Override
									public void onPassword(String pwd) {
										startArchiveExtract(archivePath, destDirPath, mode, pwd, null);
									}
								});
								return;
							}
							showResult(r);
							reloadTabsAffected(new String[0], destDirPath);
							LogDog.op("ARCHIVE", "解压完成 mode=" + mode + " dest=" + destDirPath + " ok=" + r.ok + " failed=" + r.failed);
						}
					});
				}
			}
		});
	}

	private void extractArchiveFromTab(int mode) {
		FileTab tab = currentTab();
		if (tab == null || tab.archivePath == null || tab.archiveIndex == null) {
			return;
		}
		String destDir = tab.dir != null ? tab.dir : new File(tab.archivePath).getParent();
		if (destDir == null) {
			Codes.alert(this, getString(R.string.archive_extract_exists_title), getString(R.string.dir_not_exist));
			return;
		}
		String pwd = tab.archiveIndex.password;
		if (mode == EXTRACT_MODE_CUSTOM) {
			showExtractDirPicker(tab.archivePath, destDir, pwd, tab.archiveIndex);
		} else {
			startArchiveExtract(tab.archivePath, destDir, mode, pwd, tab.archiveIndex);
		}
	}

	private void showExtractDirPicker(final String archivePath, String startDir, final String password) {
		showExtractDirPicker(archivePath, startDir, password, null);
	}

	private void showExtractDirPicker(final String archivePath, String startDir, final String password,
	                                  final ArchiveOps.Index cachedIndex) {
		final String[] currentDir = {startDir};
		int pad = Codes.dp(this, 18);
		LinearLayout box = new LinearLayout(this);
		box.setOrientation(LinearLayout.VERTICAL);
		box.setPadding(pad, Codes.dp(this, 8), pad, Codes.dp(this, 4));
		final TextView tvPath = new TextView(this);
		tvPath.setTextSize(13);
		tvPath.setTextColor(Skin.textSecondary(this));
		tvPath.setSingleLine(false);
		box.addView(tvPath);
		final android.widget.ListView listView = new android.widget.ListView(this);
		final List<String> names = new ArrayList<String>();
		final android.widget.ArrayAdapter<String> adapter = new android.widget.ArrayAdapter<String>(this,
			android.R.layout.simple_list_item_1, names);
		listView.setAdapter(adapter);
		int listHeight = Codes.dp(this, 300);
		box.addView(listView, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, listHeight));
		final Runnable refresh = new Runnable() {
			@Override
			public void run() {
				names.clear();
				File dir = new File(currentDir[0]);
				tvPath.setText(dir.getAbsolutePath());
				File parent = dir.getParentFile();
				if (parent != null) {
					names.add("..");
				}
				File[] children = dir.listFiles();
				if (children != null) {
					List<String> dirNames = new ArrayList<String>();
					for (int i = 0; i < children.length; i++) {
						File c = children[i];
						if (c.isDirectory() && !FileOps.isSymlink(c) && !c.getName().startsWith(".")) {
							dirNames.add(c.getName());
						}
					}
					Collections.sort(dirNames, String.CASE_INSENSITIVE_ORDER);
					names.addAll(dirNames);
				}
				adapter.notifyDataSetChanged();
			}
		};
		listView.setOnItemClickListener(new android.widget.AdapterView.OnItemClickListener() {
			@Override
			public void onItemClick(android.widget.AdapterView<?> parent, View view, int position, long id) {
				String picked = names.get(position);
				if (picked.equals("..")) {
					File up = new File(currentDir[0]).getParentFile();
					if (up != null) {
						currentDir[0] = up.getAbsolutePath();
					}
				} else {
					currentDir[0] = new File(currentDir[0], picked).getAbsolutePath();
				}
				refresh.run();
			}
		});
		refresh.run();
		final AlertDialog dlg = new AlertDialog.Builder(this)
			.setTitle(R.string.archive_extract_dest_title)
			.setView(box)
			.setPositiveButton(R.string.archive_extract_do, null)
			.setNegativeButton(R.string.cancel, null)
			.create();
		dlg.show();
		android.widget.Button okButton = dlg.getButton(DialogInterface.BUTTON_POSITIVE);
		if (okButton != null) {
			okButton.setOnClickListener(new View.OnClickListener() {
				@Override
				public void onClick(View v) {
					File dir = new File(currentDir[0]);
					if (!dir.isDirectory()) {
						Codes.alert(MainActivity.this, getString(R.string.archive_extract_dest_title), getString(R.string.dir_not_exist));
						return;
					}
					dlg.dismiss();
					startArchiveExtract(archivePath, currentDir[0], EXTRACT_MODE_CUSTOM, password, cachedIndex);
				}
			});
		}
	}

	private void startArchiveTest(final String archivePath, final String password) {
		final OpProgress progress = OpProgress.show(this, getString(R.string.archive_test_title));
		if (progress != null) {
			progress.onPhase(0);
		}
		submitOp("archive", new Runnable() {
			@Override
			public void run() {
				final FileOps.Result r = new FileOps.Result();
				boolean needPassword = false;
				boolean wrongPassword = false;
				try {
					ArchiveOps.Index idx = ArchiveOps.openIndex(archivePath, password);
					ArchiveOps.testArchive(idx, r, progress);
				} catch (ArchiveOps.PasswordException pe) {
					needPassword = true;
					wrongPassword = pe.wrong;
				} catch (Throwable t) {
					LogDog.e("Main.startArchiveTest", t);
					r.addError(TaskError.describe(t));
				} finally {
					final boolean fNeed = needPassword;
					final boolean fWrong = wrongPassword;
					runOnUiThread(new Runnable() {
						@Override
						public void run() {
							if (progress != null) {
								progress.finish();
							}
							if (isFinishing() || isDestroyed()) {
								return;
							}
							if (fNeed) {
								promptArchivePassword(archivePath, fWrong, new ArchivePasswordCallback() {
									@Override
									public void onPassword(String pwd) {
										startArchiveTest(archivePath, pwd);
									}
								});
								return;
							}
							if (r.failed == 0 && r.errors.isEmpty()) {
								Codes.alert(MainActivity.this, getString(R.string.archive_test_title),
									getString(R.string.archive_test_ok, r.ok));
							} else {
								StringBuilder sb = new StringBuilder(getString(R.string.archive_test_failed, r.failed));
								int n = Math.min(r.errors.size(), 6);
								for (int i = 0; i < n; i++) {
									sb.append("\n").append(r.errors.get(i));
								}
								if (r.errors.size() > n) {
									sb.append("\n…");
								}
								Codes.alert(MainActivity.this, getString(R.string.archive_test_title), sb.toString());
							}
						}
					});
				}
			}
		});
	}

	private void testCurrentTabArchive() {
		FileTab tab = currentTab();
		if (tab == null || tab.archivePath == null || tab.archiveIndex == null) {
			return;
		}
		startArchiveTest(tab.archivePath, tab.archiveIndex.password);
	}

	private void showCompressDialog(final String[] sources) {
		final FileTab tab = currentTab();
		if (tab == null || tab.dir == null || tab.archivePath != null || sources == null || sources.length == 0) {
			return;
		}
		final File destDirFile = new File(tab.dir);
		if (!destDirFile.isDirectory()) {
			Codes.alert(this, getString(R.string.archive_compress_title), getString(R.string.dir_not_exist));
			return;
		}

		String defaultName;
		if (sources.length == 1) {
			File only = new File(sources[0]);
			if (!only.exists()) {
				Codes.alert(this, getString(R.string.archive_compress_title), getString(R.string.dir_not_exist));
				return;
			}
			defaultName = ArchiveOps.baseNameForFolder(only.getName());
		} else {
			String dirName = destDirFile.getName();
			if (tab.dir.equals(Environment.getExternalStorageDirectory().getAbsolutePath()) || dirName.length() == 0) {
				dirName = getString(R.string.internal_storage);
			}
			defaultName = dirName;
		}
		if (defaultName == null || defaultName.length() == 0) {
			defaultName = "archive";
		}
		final String zipName = defaultName + ".zip";

		final int[] levelChoices = {0, 1, 6, 9};
		final String[] levelNames = {
			getString(R.string.compress_level_store),
			getString(R.string.compress_level_fast),
			getString(R.string.compress_level_normal),
			getString(R.string.compress_level_max)
		};

		final long[] splitChoices = {0L, 10L * 1024 * 1024, 50L * 1024 * 1024, 100L * 1024 * 1024, 500L * 1024 * 1024};
		final String[] splitNames = {
			getString(R.string.compress_split_none),
			"10 MB", "50 MB", "100 MB", "500 MB"
		};
		final int[] levelIndex = {2};
		final int[] splitIndex = {0};

		int pad = Codes.dp(this, 18);
		LinearLayout box = new LinearLayout(this);
		box.setOrientation(LinearLayout.VERTICAL);
		box.setPadding(pad, Codes.dp(this, 8), pad, Codes.dp(this, 4));

		TextView nameLabel = new TextView(this);
		nameLabel.setText(R.string.compress_name_label);
		nameLabel.setTextSize(13);
		nameLabel.setTextColor(Skin.textSecondary(this));
		box.addView(nameLabel);
		final EditText nameInput = new EditText(this);
		nameInput.setText(zipName);
		nameInput.setSingleLine(true);
		nameInput.setTextSize(15);
		nameInput.setSelection(nameInput.getText().length());
		box.addView(nameInput);

		final TextView levelRow = new TextView(this);
		levelRow.setTextSize(15);
		levelRow.setPadding(0, Codes.dp(this, 14), 0, Codes.dp(this, 14));
		levelRow.setText(getString(R.string.compress_level_label) + "：" + levelNames[levelIndex[0]]);
		levelRow.setClickable(true);
		levelRow.setOnClickListener(new View.OnClickListener() {
			@Override
			public void onClick(View v) {
				Ui.choice(MainActivity.this, getString(R.string.compress_level_label), null, levelNames, levelIndex[0],
					new DialogInterface.OnClickListener() {
						@Override
						public void onClick(DialogInterface d, int which) {
							levelIndex[0] = which;
							levelRow.setText(getString(R.string.compress_level_label) + "：" + levelNames[which]);
						}
					});
			}
		});
		box.addView(levelRow);

		final TextView splitRow = new TextView(this);
		splitRow.setTextSize(15);
		splitRow.setPadding(0, 0, 0, Codes.dp(this, 14));
		splitRow.setText(getString(R.string.compress_split_label) + "：" + splitNames[splitIndex[0]]);
		splitRow.setClickable(true);
		splitRow.setOnClickListener(new View.OnClickListener() {
			@Override
			public void onClick(View v) {
				Ui.choice(MainActivity.this, getString(R.string.compress_split_label), getString(R.string.compress_split_desc), splitNames, splitIndex[0],
					new DialogInterface.OnClickListener() {
						@Override
						public void onClick(DialogInterface d, int which) {
							splitIndex[0] = which;
							splitRow.setText(getString(R.string.compress_split_label) + "：" + splitNames[which]);
						}
					});
			}
		});
		box.addView(splitRow);

		TextView passwordLabel = new TextView(this);
		passwordLabel.setText(R.string.compress_password_label);
		passwordLabel.setTextSize(13);
		passwordLabel.setTextColor(Skin.textSecondary(this));
		box.addView(passwordLabel);
		final EditText passwordInput = new EditText(this);
		passwordInput.setSingleLine(true);
		passwordInput.setTextSize(15);
		passwordInput.setHint(R.string.compress_password_hint);
		passwordInput.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
		box.addView(passwordInput);

		final AlertDialog dlg = new AlertDialog.Builder(this)
			.setTitle(R.string.archive_compress_zip)
			.setView(box)
			.setPositiveButton(R.string.ok, null)
			.setNegativeButton(R.string.cancel, null)
			.create();
		dlg.show();

		android.widget.Button okButton = dlg.getButton(DialogInterface.BUTTON_POSITIVE);
		if (okButton != null) {
			okButton.setOnClickListener(new View.OnClickListener() {
				@Override
				public void onClick(View v) {
					String typed = nameInput.getText() == null ? "" : nameInput.getText().toString().trim();
					if (typed.length() == 0) {
						Codes.alert(MainActivity.this, getString(R.string.archive_compress_title), getString(R.string.compress_name_empty));
						return;
					}
					if (typed.contains("/") || typed.contains("\\")) {
						Codes.alert(MainActivity.this, getString(R.string.archive_compress_title), getString(R.string.compress_name_bad));
						return;
					}
					if (typed.equals(".") || typed.equals("..")) {
						Codes.alert(MainActivity.this, getString(R.string.archive_compress_title), getString(R.string.compress_name_bad));
						return;
					}
					if (!typed.toLowerCase(Locale.US).endsWith(".zip")) {
						typed = typed + ".zip";
					}
					String password = passwordInput.getText() == null ? "" : passwordInput.getText().toString();
					dlg.dismiss();
					startCompressZip(sources, typed, levelChoices[levelIndex[0]], splitChoices[splitIndex[0]], password);
				}
			});
		}
	}

	private void startCompressZip(final String[] sources, final String zipName, final int level, final long splitBytes, final String password) {
		final FileTab tab = currentTab();
		if (tab == null || tab.dir == null || tab.archivePath != null) {
			return;
		}
		final String destDirPath = tab.dir;
		final File destZip = new File(destDirPath, zipName);
		if (destZip.exists() || FileOps.pathExistsNoFollow(destZip)) {
			Codes.alert(this, getString(R.string.archive_compress_title), getString(R.string.archive_compress_exists_msg, zipName));
			LogDog.op("ARCHIVE", "压缩取消：目标已存在 " + destZip.getAbsolutePath());
			return;
		}
		if (splitBytes > 0) {
			String stem = zipName;
			if (stem.toLowerCase(Locale.US).endsWith(".zip")) {
				stem = stem.substring(0, stem.length() - 4);
			}
			File firstVolume = new File(destDirPath, stem + ".z01");
			if (firstVolume.exists() || FileOps.pathExistsNoFollow(firstVolume)) {
				Codes.alert(this, getString(R.string.archive_compress_title), getString(R.string.archive_compress_exists_msg, firstVolume.getName()));
				LogDog.op("ARCHIVE", "压缩取消：分卷已存在 " + firstVolume.getAbsolutePath());
				return;
			}
		}
		final List<ArchiveOps.CompressItem> items = new ArrayList<ArchiveOps.CompressItem>();
		for (int i = 0; i < sources.length; i++) {
			File src = new File(sources[i]);
			if (!src.exists()) {
				Codes.alert(this, getString(R.string.archive_compress_title), getString(R.string.dir_not_exist));
				return;
			}
			items.add(new ArchiveOps.CompressItem(src, src.getName()));
		}
		final boolean multiThread = Prefs.compressMulti(this);
		final boolean scanMedia = Prefs.mediaRefresh(this);
		final ArchiveOps.ZipOptions options = new ArchiveOps.ZipOptions();
		options.level = level;
		options.splitBytes = splitBytes;
		final OpProgress progress = OpProgress.show(this, getString(R.string.archive_compress_title));
		submitOp("archive", new Runnable() {
			@Override
			public void run() {
				final FileOps.Result r = new FileOps.Result();
				try {
					if (password != null && password.length() > 0) {

						ArchiveOps.createEncryptedZip(items, destZip, options, password, scanMedia, r, progress);
					} else {
						ArchiveOps.createZip(items, destZip, multiThread, scanMedia, r, progress, options);
					}
				} catch (Throwable t) {
					LogDog.e("Main.startCompressZip", t);
					r.addError(TaskError.describe(t));
				} finally {
					runOnUiThread(new Runnable() {
						@Override
						public void run() {
							if (progress != null) {
								progress.finish();
							}
							showResult(r);
							if (r.failed == 0 && destZip.isFile()) {
								r.addTarget(destZip.getAbsolutePath());
								reloadTabsAffected(new String[0], destDirPath);
								locateInCurrentTab(destZip.getAbsolutePath());
								if (options.volumeCount > 1) {

									Codes.alert(MainActivity.this, getString(R.string.archive_compress_title),
										getString(R.string.compress_volume_done, options.volumeCount));
								}
							}
						}
					});
				}
			}
		});
	}

	private void showResult(FileOps.Result r) {
		String summary = getString(R.string.op_summary, r.ok, r.failed, r.skipped);
		boolean hasErr = r.failed > 0 || !r.errors.isEmpty();
		boolean hasWarn = !r.warnings.isEmpty();
		if (hasErr || hasWarn) {
			StringBuilder sb = new StringBuilder(summary);
			if (hasErr) {
				int n = Math.min(r.errors.size(), 8);
				for (int i = 0; i < n; i++) {
					sb.append("\n").append(r.errors.get(i));
				}
				if (r.errors.size() > n) {
					sb.append("\n…");
				}
			}
			if (hasWarn) {
				int wn = Math.min(r.warnings.size(), 8);
				for (int i = 0; i < wn; i++) {
					sb.append("\n").append(r.warnings.get(i));
				}
				if (r.warnings.size() > wn) {
					sb.append("\n…");
				}
			}
			TaskError.severeWithTitle(this, getString(hasErr ? R.string.op_failed_title : R.string.op_warning_title),
				sb.toString());
		} else {
			Codes.toastIfForeground(this, summary);
		}
	}

	private void reloadTabsAffected(String[] srcs, String fallbackDir) {
		for (int i = 0; i < tabs.size(); i++) {
			FileTab tab = tabs.get(i);
			if (tab.dir == null) {
				continue;
			}

			if (tab.archivePath != null) {
				continue;
			}
			boolean hit = tab.dir.equals(fallbackDir);
			String newDir = null;
			if (!hit) {
				for (int j = 0; j < srcs.length; j++) {
					String s = srcs[j];
					if (tab.dir.equals(s)) {
						hit = true;
						newDir = fallbackDir;
						break;
					}
					if (tab.dir.startsWith(s + "/")) {
						hit = true;
						String cand = fallbackDir + tab.dir.substring(s.length());
						newDir = new File(cand).isDirectory() ? cand : fallbackDir;
						break;
					}
				}
			}
			if (hit) {
				loadDir(tab, newDir != null ? newDir : tab.dir, false);
			}
		}
		updateHeaderForCurrent();
		updateSelectionUi();
		refreshPasteBar();
	}

	private void showOverflowMenu() {
		PopupMenu popup = new PopupMenu(this, btnMore);
		boolean archiveTab = isArchiveTab();
		if (!archiveTab) {
			popup.getMenu().add(0, 1, 1, R.string.menu_new_folder);
			popup.getMenu().add(0, 2, 2, R.string.menu_new_file);
		} else {

			FileTab cur = currentTab();
			boolean editableZip = cur != null && cur.archiveIndex != null && ArchiveOps.isWritableIndex(cur.archiveIndex);
			if (editableZip) {
				popup.getMenu().add(0, 11, 1, R.string.archive_new_folder_title);
			}
			popup.getMenu().add(0, 12, 2, R.string.archive_test_title);
			popup.getMenu().add(0, 13, 3, R.string.archive_extract_same);
			popup.getMenu().add(0, 14, 4, R.string.archive_extract_to);
		}
		popup.getMenu().add(0, 3, 3, R.string.select_all);
		popup.getMenu().add(0, 4, 4, R.string.menu_sort);
		popup.getMenu().add(0, 5, 5, R.string.menu_refresh);
		if (!archiveTab) {
			popup.getMenu().add(0, 6, 6, R.string.menu_add_bookmark);
		}
		MenuItem hiddenItem = popup.getMenu().add(0, 7, 7, R.string.menu_show_hidden);
		hiddenItem.setCheckable(true);
		hiddenItem.setChecked(Prefs.hidden(this));
		popup.setOnMenuItemClickListener(new PopupMenu.OnMenuItemClickListener() {
			@Override
			public boolean onMenuItemClick(MenuItem item) {
				switch (item.getItemId()) {
					case 1:
						showCreateDialog(true);
						return true;
					case 2:
						showCreateDialog(false);
						return true;
					case 11:
						showNewFolderInArchive();
						return true;
					case 12:
						testCurrentTabArchive();
						return true;
					case 13:
						extractArchiveFromTab(EXTRACT_MODE_SAME);
						return true;
					case 14:
						extractArchiveFromTab(EXTRACT_MODE_CUSTOM);
						return true;
					case 3: {
						FileTab tab = currentTab();
						if (tab != null && !tab.items.isEmpty()) {
							for (int i = 0; i < tab.items.size(); i++) {
								tab.selected.add(tab.items.get(i).path);
							}
							updateSelectionUi();
						}
						return true;
					}
					case 4:
						showSortDialog();
						return true;
					case 5:
						reloadCurrent();
						return true;
					case 6:
						addBookmarkCurrent();
						return true;
					case 7:
						Prefs.setHidden(MainActivity.this, !Prefs.hidden(MainActivity.this));
						for (int i = 0; i < tabs.size(); i++) {
							FileTab t = tabs.get(i);
							if (t.archivePath != null) {
								loadArchiveInner(t, t.archiveInner, false);
							} else if (t.dir != null) {
								loadDir(t, t.dir, false);
							}
						}
						return true;
					default:
						return false;
				}
			}
		});
		popup.show();
	}

	private void showSortDialog() {
		final String[] opts = {
			getString(R.string.sort_name_asc),
			getString(R.string.sort_name_desc),
			getString(R.string.sort_size_asc),
			getString(R.string.sort_size_desc),
			getString(R.string.sort_time_asc),
			getString(R.string.sort_time_desc),
			getString(R.string.sort_type_asc),
			getString(R.string.sort_type_desc)
		};
		Ui.choice(this, getString(R.string.menu_sort), null, opts, Prefs.sort(this), new DialogInterface.OnClickListener() {
			@Override
			public void onClick(DialogInterface d, int which) {
				Prefs.setSort(MainActivity.this, which);
				resortAll();
				updateSortIndicator();
				LogDog.op("SORT", "排序方式=" + which);
			}
		});
	}

	private void openDrawer() {
		refreshBookmarkRows();
		storageRefreshedForOpen = true;
		refreshDrawerStorage();
		root.openDrawer(drawer);
	}

	private void closeDrawer() {
		root.closeDrawer(drawer);
	}

	private void closeDrawerImmediate() {
		root.closeDrawer(drawer, false);
		drawerOpen = false;
		storageRefreshedForOpen = false;
		invalidateStoragePanel();
	}

	private void openFromDrawer(Intent intent) {
		closeDrawerImmediate();
		startActivity(intent);
	}

	private void buildDrawer() {
		drawer.removeAllViews();
		int accent = Skin.accent(this);
		LinearLayout head = new LinearLayout(this);
		head.setOrientation(LinearLayout.VERTICAL);
		head.setBackgroundColor(accent);
		int hp = Codes.dp(this, 16);
		head.setPadding(hp, Codes.dp(this, 22), hp, Codes.dp(this, 16));
		TextView name = new TextView(this);
		name.setText(R.string.app_name);
		name.setTextColor(Color.WHITE);
		name.setTextSize(19);
		name.getPaint().setFakeBoldText(true);
		TextView ver = new TextView(this);
		ver.setText("v" + versionName());
		ver.setTextColor(0xCCFFFFFF);
		ver.setTextSize(12);
		head.addView(name);
		head.addView(ver);
		drawer.addView(head, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

		ScrollView sv = new ScrollView(this);
		LinearLayout box = new LinearLayout(this);
		box.setOrientation(LinearLayout.VERTICAL);
		int vp = Codes.dp(this, 8);
		box.setPadding(0, vp, 0, vp);

		bookmarksBox = new LinearLayout(this);
		bookmarksBox.setOrientation(LinearLayout.VERTICAL);
		box.addView(bookmarksBox, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
		box.addView(divider());
		box.addView(drawerRow(R.drawable.ic_restore, accent, getString(R.string.drawer_recycle), null,
			new View.OnClickListener() {
				@Override
				public void onClick(View v) {
					openFromDrawer(new Intent(MainActivity.this, RecycleActivity.class));
				}
			}, null));
		box.addView(drawerRow(R.drawable.ic_settings, accent, getString(R.string.drawer_settings), null,
			new View.OnClickListener() {
				@Override
				public void onClick(View v) {
					openFromDrawer(new Intent(MainActivity.this, SettingsActivity.class));
				}
			}, null));
		box.addView(drawerRow(R.drawable.ic_file, accent, getString(R.string.drawer_log), null,
			new View.OnClickListener() {
				@Override
				public void onClick(View v) {
					openFromDrawer(new Intent(MainActivity.this, LogActivity.class));
				}
			}, null));
		box.addView(drawerRow(R.drawable.ic_info, accent, getString(R.string.drawer_about), null,
			new View.OnClickListener() {
				@Override
				public void onClick(View v) {
					openFromDrawer(new Intent(MainActivity.this, AboutActivity.class));
				}
			}, null));
		sv.addView(box, new ScrollView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
		drawer.addView(sv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
		drawer.addView(buildStoragePanel(), new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
		refreshBookmarkRows();
		setStoragePlaceholder(R.string.storage_loading);
	}

	private void refreshBookmarkRows() {
		if (bookmarksBox == null) {
			return;
		}
		bookmarksBox.removeAllViews();
		int accent = Skin.accent(this);
		bookmarksBox.addView(sectionLabel(getString(R.string.drawer_bookmarks)));
		final List<String> bms = loadBookmarks();
		for (int i = 0; i < bms.size(); i++) {
			final String p = bms.get(i);

			if (p == null || p.length() == 0) {
				continue;
			}
			View row = drawerRow(R.drawable.ic_heart, accent, titleForBookmark(p), p,
				new View.OnClickListener() {
					@Override
					public void onClick(View v) {
						closeDrawer();
						FileTab tab = currentTab();
						if (tab != null) {
							if (loadDir(tab, p, true)) {
								scrollTabTop(tab);
							}
						}
					}
				},
				new View.OnLongClickListener() {
					@Override
					public boolean onLongClick(View v) {
						showBookmarkMenu(p);
						return true;
					}
				});
			bookmarksBox.addView(row);
		}
		bookmarksBox.addView(drawerRow(R.drawable.ic_add, Skin.textSecondary(this), getString(R.string.drawer_add_bookmark), null,
			new View.OnClickListener() {
				@Override
				public void onClick(View v) {
					addBookmarkCurrent();
				}
			}, null));
	}

	private View buildStoragePanel() {
		LinearLayout panel = new LinearLayout(this);
		panel.setOrientation(LinearLayout.VERTICAL);
		int hp = Codes.dp(this, 16);
		panel.setPadding(hp, Codes.dp(this, 10), hp, Codes.dp(this, 14));
		View topLine = new View(this);
		topLine.setBackgroundColor(Skin.divider(this));
		panel.addView(topLine, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, Codes.dp(this, 0.5f))));

		LinearLayout titleRow = new LinearLayout(this);
		titleRow.setOrientation(LinearLayout.HORIZONTAL);
		titleRow.setGravity(Gravity.CENTER_VERTICAL);
		LinearLayout.LayoutParams trp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
		trp.topMargin = Codes.dp(this, 10);
		TextView title = new TextView(this);
		title.setText(R.string.drawer_storage);
		title.setTextSize(13);
		title.setTextColor(Skin.text(this));
		title.getPaint().setFakeBoldText(true);
		titleRow.addView(title, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
		tvStoragePct = new TextView(this);
		tvStoragePct.setTextSize(12);
		tvStoragePct.setTextColor(Skin.accent(this));
		tvStoragePct.setText("");
		titleRow.addView(tvStoragePct);
		panel.addView(titleRow, trp);

		usageBar = new UsageBar(this);
		usageBar.setColors(Skin.accent(this), Skin.divider(this));
		usageBar.setFraction(0f);
		usageBar.setVisibility(View.INVISIBLE);
		LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Codes.dp(this, 8));
		blp.topMargin = Codes.dp(this, 7);
		panel.addView(usageBar, blp);

		tvStorageUsed = new TextView(this);
		tvStorageUsed.setTextSize(11);
		tvStorageUsed.setTextColor(Skin.textSecondary(this));
		tvStorageUsed.setSingleLine(true);
		tvStorageUsed.setEllipsize(TextUtils.TruncateAt.END);
		tvStorageUsed.setText(R.string.storage_loading);
		LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
		tlp.topMargin = Codes.dp(this, 6);
		panel.addView(tvStorageUsed, tlp);
		return panel;
	}

	private void setStoragePlaceholder(int textRes) {
		if (tvStorageUsed == null || tvStoragePct == null || usageBar == null) {
			return;
		}
		tvStorageUsed.setText(textRes);
		tvStoragePct.setText("");
		usageBar.setFraction(0f);
		usageBar.setVisibility(View.INVISIBLE);
	}

	private void invalidateStoragePanel() {
		storageGen++;
		setStoragePlaceholder(R.string.storage_loading);
	}

	private void refreshDrawerStorage() {
		if (tvStorageUsed == null || tvStoragePct == null || usageBar == null) {
			return;
		}
		setStoragePlaceholder(R.string.storage_loading);
		final long gen = ++storageGen;
		if (scanExec == null || scanExec.isShutdown()) {
			setStoragePlaceholder(R.string.storage_failed_retry);
			TaskError.noticeGlobal(getString(R.string.storage_load_failed), getString(R.string.unknown_error));
			return;
		}
		File ext = Environment.getExternalStorageDirectory();
		final String storagePath = ext == null ? null : ext.getAbsolutePath();
		submitScan("storage", new Runnable() {
			@Override
			public void run() {
				try {
					if (storagePath == null) {
						throw new IOException(getString(R.string.storage_unavailable));
					}
					StatFs sf = new StatFs(storagePath);
					long bs = sf.getBlockSizeLong();
					final long total = bs * sf.getBlockCountLong();
					long avail = bs * sf.getAvailableBlocksLong();
					if (total <= 0) {
						throw new IOException(getString(R.string.storage_invalid_total));
					}
					if (avail < 0) {
						avail = 0;
					}
					if (avail > total) {
						avail = total;
					}
					final long used = total - avail;
					final float frac = (float) ((double) used / (double) total);
					runOnUiThread(new Runnable() {
						@Override
						public void run() {
							if (isFinishing() || isDestroyed() || gen != storageGen) {
								return;
							}
							tvStorageUsed.setText(getString(R.string.storage_used_of, Codes.formatSize(used), Codes.formatSize(total)));
							tvStoragePct.setText(Math.round(frac * 100f) + "%");
							usageBar.setFraction(frac);
							usageBar.setVisibility(View.VISIBLE);
						}
					});
				} catch (final Throwable t) {
					LogDog.e("Main.storage", t);
					final String detail = TaskError.describe(t);
					runOnUiThread(new Runnable() {
						@Override
						public void run() {
							if (isFinishing() || isDestroyed() || gen != storageGen) {
								return;
							}
							setStoragePlaceholder(R.string.storage_failed_retry);
							TaskError.noticeGlobal(getString(R.string.storage_load_failed),
								detail.length() == 0 ? getString(R.string.unknown_error) : detail);
						}
					});
				}
			}
		});
	}

	private String titleForBookmark(String p) {
		String t = titleFor(p);
		if (t.equals(p)) {
			return p;
		}
		return t;
	}

	private TextView sectionLabel(String text) {
		TextView tv = new TextView(this);
		tv.setText(text);
		tv.setTextSize(12);
		tv.setTextColor(Skin.accent(this));
		tv.getPaint().setFakeBoldText(true);
		int h = Codes.dp(this, 16);
		int v = Codes.dp(this, 8);
		tv.setPadding(h, v, h, v / 2);
		return tv;
	}

	private View divider() {
		View v = new View(this);
		LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, Codes.dp(this, 0.5f)));
		lp.topMargin = Codes.dp(this, 6);
		lp.bottomMargin = Codes.dp(this, 6);
		v.setLayoutParams(lp);
		v.setBackgroundColor(Skin.divider(this));
		return v;
	}

	private View drawerRow(int iconRes, int iconTint, String title, String sub,
						   View.OnClickListener click, View.OnLongClickListener longClick) {
		LinearLayout r = new LinearLayout(this);
		r.setOrientation(LinearLayout.HORIZONTAL);
		r.setGravity(Gravity.CENTER_VERTICAL);
		int hp = Codes.dp(this, 16);
		int vp = Codes.dp(this, 10);
		r.setPadding(hp, vp, hp, vp);
		r.setClickable(true);
		setRipple(r);
		int s = Codes.dp(this, 24);
		ImageView iv = new ImageView(this);
		iv.setImageResource(iconRes);
		iv.setColorFilter(iconTint);
		r.addView(iv, new LinearLayout.LayoutParams(s, s));
		LinearLayout col = new LinearLayout(this);
		col.setOrientation(LinearLayout.VERTICAL);
		LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
		clp.leftMargin = Codes.dp(this, 16);
		TextView t = new TextView(this);
		t.setText(title);
		t.setTextSize(15);
		t.setTextColor(Skin.text(this));
		t.setSingleLine(true);
		t.setEllipsize(TextUtils.TruncateAt.END);
		col.addView(t);
		if (sub != null) {
			TextView st = new TextView(this);
			st.setText(sub);
			st.setTextSize(11);
			st.setTextColor(Skin.textSecondary(this));
			st.setSingleLine(true);
			st.setEllipsize(TextUtils.TruncateAt.MIDDLE);
			LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
			slp.topMargin = Codes.dp(this, 2);
			col.addView(st, slp);
		}
		r.addView(col, clp);
		r.setOnClickListener(click);
		if (longClick != null) {
			r.setOnLongClickListener(longClick);
		}
		return r;
	}

	private List<String> loadBookmarks() {
		List<String> list = new ArrayList<String>();
		if (!Prefs.hasBookmarksKey(this)) {
			File ext = Environment.getExternalStorageDirectory();
			if (ext != null) {
				list.add(ext.getAbsolutePath());
				saveBookmarks(list);
				LogDog.op("BOOKMARK", "初始化默认书签 " + ext.getAbsolutePath());
			}
			return list;
		}
		String raw = Prefs.bookmarksRaw(this);
		if (raw.length() > 0) {
			String[] lines = raw.split("\n");
			for (int i = 0; i < lines.length; i++) {
				if (lines[i].length() == 0) {
					continue;
				}
				try {
					String p = new String(Base64.decode(lines[i], Base64.NO_WRAP), "UTF-8");

					if (p.length() == 0) {
						continue;
					}
					if (!list.contains(p)) {
						list.add(p);
					}
				} catch (Exception e) {
					LogDog.e("Main.loadBookmarks", e);
				}
			}
		}
		return list;
	}

	private void saveBookmarks(List<String> list) {
		StringBuilder sb = new StringBuilder();
		for (int i = 0; i < list.size(); i++) {
			String path = list.get(i);

			if (path == null || path.length() == 0) {
				continue;
			}
			try {
				sb.append(Base64.encodeToString(path.getBytes("UTF-8"), Base64.NO_WRAP)).append("\n");
			} catch (Exception e) {
				LogDog.e("Main.saveBookmarks", e);
			}
		}
		Prefs.setBookmarksRaw(this, sb.toString());
	}

	private void addBookmarkCurrent() {
		FileTab tab = currentTab();
		if (tab == null || tab.dir == null) {
			return;
		}
		addBookmarkPath(tab.dir);
	}

	private void showBookmarkMenu(final String path) {
		final String[] opts = {
			getString(R.string.bookmark_open_new),
			getString(R.string.bookmark_delete),
			getString(R.string.cancel)
		};
		Ui.choice(this, titleForBookmark(path), null, opts, -1, new DialogInterface.OnClickListener() {
				@Override
				public void onClick(DialogInterface d, int which) {
					if (which == 0) {
						closeDrawer();
						createTab(path, tabs.size(), true);
					} else if (which == 1) {
						List<String> list = loadBookmarks();
						list.remove(path);
						saveBookmarks(list);
						Codes.toast(MainActivity.this, getString(R.string.bookmark_removed));
						LogDog.op("BOOKMARK", "删除 " + path);
						refreshBookmarkRows();
					}
				}
			});
	}

	@Override
	public void onBackPressed() {
		if (drawerOpen) {
			closeDrawer();
			return;
		}
		FileTab tab = currentTab();
		if (tab != null && !tab.selected.isEmpty()) {
			tab.selected.clear();
			updateSelectionUi();
			return;
		}
		if (tab != null && !tab.history.isEmpty()) {
			String prev = tab.history.remove(tab.history.size() - 1);
			FileTab.ScrollState state = null;
			if (!tab.historyScroll.isEmpty()) {
				state = tab.historyScroll.remove(tab.historyScroll.size() - 1);
			}
			if (loadLocation(tab, prev, false)) {
				restoreTabScroll(tab, state);
			}
			return;
		}
		super.onBackPressed();
	}

	private boolean hasPermission() {
		if (Build.VERSION.SDK_INT >= 30) {
			try {
				return Environment.isExternalStorageManager();
			} catch (Exception e) {
				LogDog.e("Main.hasPermission", e);
				return false;
			}
		}
		if (Build.VERSION.SDK_INT >= 23) {
			return checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED
				&& checkSelfPermission(Manifest.permission.READ_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED;
		}
		return true;
	}

	private void maybeShowAgreement() {
		if (AGREEMENT_VERSION.equals(Prefs.agreementVersion(this))) {
			return;
		}
		showAgreementDialog();
	}

	private void showAgreementDialog() {
		String lang = LocaleHelper.docLang(this);
		String text = readAssetText("docs/agreement_" + lang + ".txt");

		final int accent = Skin.accent(this);
		final int textColor = Skin.text(this);
		final int secondaryColor = Skin.textSecondary(this);
		final int dividerColor = Skin.divider(this);

		final int disabledBg = Prefs.isDark(this) ? 0xFF333333 : 0xFFE4E6E8;
		final int disabledText = Prefs.isDark(this) ? 0xFF6E6E6E : 0xFFA9ADB2;
		final int buttonRadius = Codes.dp(this, 12);

		final Dialog dialog = new Dialog(this);
		dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
		dialog.setCancelable(false);
		dialog.setCanceledOnTouchOutside(false);

		FrameLayout outer = new FrameLayout(this);
		int outerHorPadding = Codes.dp(this, 16);
		int outerVerPadding = Codes.dp(this, 20);
		outer.setPadding(outerHorPadding, outerVerPadding, outerHorPadding, outerVerPadding);

		DisplayMetrics metrics = getResources().getDisplayMetrics();
		int cardWidth = Math.min(metrics.widthPixels - outerHorPadding * 2, Codes.dp(this, 560));
		int availableHeight = metrics.heightPixels - outerVerPadding * 2;
		int cardHeight = Math.min(availableHeight, Codes.dp(this, 620));

		RelativeLayout card = new RelativeLayout(this);
		card.setBackground(Skin.roundRect(Skin.card(this), Codes.dp(this, 16)));
		card.setElevation(Codes.dp(this, 8));
		FrameLayout.LayoutParams cardParams = new FrameLayout.LayoutParams(cardWidth, cardHeight);
		cardParams.gravity = Gravity.CENTER;
		outer.addView(card, cardParams);

		int sidePadding = Codes.dp(this, 18);

		LinearLayout header = new LinearLayout(this);
		header.setId(View.generateViewId());
		header.setOrientation(LinearLayout.HORIZONTAL);
		header.setGravity(Gravity.CENTER_VERTICAL);
		header.setPadding(sidePadding, Codes.dp(this, 18), sidePadding, Codes.dp(this, 14));

		ImageView icon = new ImageView(this);
		icon.setImageResource(R.drawable.ic_launcher);
		int iconSize = Codes.dp(this, 42);
		header.addView(icon, new LinearLayout.LayoutParams(iconSize, iconSize));

		LinearLayout titleBox = new LinearLayout(this);
		titleBox.setOrientation(LinearLayout.VERTICAL);
		LinearLayout.LayoutParams titleBoxParams = new LinearLayout.LayoutParams(0, Ui.WRAP, 1f);
		titleBoxParams.leftMargin = Codes.dp(this, 12);

		TextView title = new TextView(this);
		title.setText(R.string.agreement_dialog_title);
		title.setTextSize(18);
		title.setTextColor(textColor);
		title.getPaint().setFakeBoldText(true);
		titleBox.addView(title);

		TextView subtitle = new TextView(this);
		subtitle.setText(R.string.agreement_dialog_subtitle);
		subtitle.setTextSize(12);
		subtitle.setTextColor(secondaryColor);
		LinearLayout.LayoutParams subtitleParams = new LinearLayout.LayoutParams(Ui.WRAP, Ui.WRAP);
		subtitleParams.topMargin = Codes.dp(this, 2);
		titleBox.addView(subtitle, subtitleParams);
		header.addView(titleBox, titleBoxParams);
		RelativeLayout.LayoutParams headerParams = new RelativeLayout.LayoutParams(Ui.MATCH, Ui.WRAP);
		headerParams.addRule(RelativeLayout.ALIGN_PARENT_TOP);
		card.addView(header, headerParams);

		View line = new View(this);
		line.setId(View.generateViewId());
		line.setBackgroundColor(dividerColor);
		RelativeLayout.LayoutParams lineParams = new RelativeLayout.LayoutParams(Ui.MATCH, Codes.dp(this, 1));
		lineParams.addRule(RelativeLayout.BELOW, header.getId());
		card.addView(line, lineParams);

		LinearLayout buttonRow = new LinearLayout(this);
		buttonRow.setId(View.generateViewId());
		buttonRow.setOrientation(LinearLayout.HORIZONTAL);
		buttonRow.setPadding(sidePadding, Codes.dp(this, 14), sidePadding, sidePadding);

		int buttonHeight = Codes.dp(this, 46);

		final TextView declineButton = new TextView(this);
		declineButton.setText(R.string.agreement_disagree);
		declineButton.setTextSize(15);
		declineButton.setGravity(Gravity.CENTER);
		declineButton.setTextColor(secondaryColor);
		declineButton.setBackground(Skin.roundRectStroke(0, dividerColor, Codes.dp(this, 1), buttonRadius));
		LinearLayout.LayoutParams declineParams = new LinearLayout.LayoutParams(0, buttonHeight, 1f);
		declineParams.rightMargin = Codes.dp(this, 10);
		buttonRow.addView(declineButton, declineParams);

		final TextView agreeButton = new TextView(this);
		agreeButton.setText(R.string.agreement_agree);
		agreeButton.setTextSize(15);
		agreeButton.setGravity(Gravity.CENTER);
		agreeButton.getPaint().setFakeBoldText(true);
		agreeButton.setTextColor(disabledText);
		agreeButton.setBackground(Skin.roundRect(disabledBg, buttonRadius));
		buttonRow.addView(agreeButton, new LinearLayout.LayoutParams(0, buttonHeight, 1f));
		RelativeLayout.LayoutParams buttonRowParams = new RelativeLayout.LayoutParams(Ui.MATCH, Ui.WRAP);
		buttonRowParams.addRule(RelativeLayout.ALIGN_PARENT_BOTTOM);
		card.addView(buttonRow, buttonRowParams);

		final TextView hint = new TextView(this);
		hint.setId(View.generateViewId());
		hint.setText(R.string.agreement_scroll_hint);
		hint.setTextSize(12);
		hint.setTextColor(accent);
		hint.setGravity(Gravity.CENTER);
		hint.setPadding(0, Codes.dp(this, 6), 0, Codes.dp(this, 6));
		RelativeLayout.LayoutParams hintParams = new RelativeLayout.LayoutParams(Ui.MATCH, Ui.WRAP);
		hintParams.addRule(RelativeLayout.ABOVE, buttonRow.getId());
		card.addView(hint, hintParams);

		FrameLayout scrollBox = new FrameLayout(this);
		int scrollBoxPadding = Codes.dp(this, 14);
		scrollBox.setPadding(scrollBoxPadding, scrollBoxPadding, scrollBoxPadding, Codes.dp(this, 10));

		final ScrollView scroll = new ScrollView(this);
		scroll.setFillViewport(true);
		scroll.setBackground(Skin.roundRectStroke(Skin.bg(this), dividerColor, Codes.dp(this, 1), Codes.dp(this, 10)));
		final TextView body = new TextView(this);
		body.setText(DocText.format(text));
		body.setTextSize(14);
		body.setTextColor(textColor);
		body.setLineSpacing(Codes.dp(this, 5), 1f);
		int bodyPadding = Codes.dp(this, 14);
		body.setPadding(bodyPadding, bodyPadding, bodyPadding, bodyPadding);
		scroll.addView(body, new ScrollView.LayoutParams(Ui.MATCH, Ui.WRAP));
		scrollBox.addView(scroll, new FrameLayout.LayoutParams(Ui.MATCH, Ui.MATCH));
		RelativeLayout.LayoutParams scrollBoxParams = new RelativeLayout.LayoutParams(Ui.MATCH, Ui.MATCH);
		scrollBoxParams.addRule(RelativeLayout.BELOW, line.getId());
		scrollBoxParams.addRule(RelativeLayout.ABOVE, hint.getId());
		card.addView(scrollBox, scrollBoxParams);

		dialog.setContentView(outer);

		final boolean[] unlocked = new boolean[]{false};
		scroll.getViewTreeObserver().addOnScrollChangedListener(new ViewTreeObserver.OnScrollChangedListener() {
			@Override
			public void onScrollChanged() {
				if (unlocked[0]) {
					return;
				}
				View content = scroll.getChildAt(0);
				if (content == null) {
					return;
				}

				if (scroll.getScrollY() + scroll.getHeight() >= content.getHeight() - Codes.dp(MainActivity.this, 6)) {
					unlocked[0] = true;
					agreeButton.setTextColor(Color.WHITE);
					agreeButton.setBackground(Skin.roundRect(accent, buttonRadius));
					hint.setVisibility(View.GONE);
				}
			}
		});

		agreeButton.setOnClickListener(new View.OnClickListener() {
			@Override
			public void onClick(View v) {
				if (!unlocked[0]) {
					return;
				}
				Prefs.setAgreementVersion(MainActivity.this, AGREEMENT_VERSION);
				LogDog.op("AGREEMENT", "同意 版本" + AGREEMENT_VERSION);
				dialog.dismiss();
			}
		});

		declineButton.setOnClickListener(new View.OnClickListener() {
			@Override
			public void onClick(View v) {
				LogDog.op("AGREEMENT", "不同意 退出");
				dialog.dismiss();
				finish();
			}
		});

		scroll.post(new Runnable() {
			@Override
			public void run() {
				View content = scroll.getChildAt(0);
				if (content == null) {
					return;
				}
				if (scroll.getHeight() >= content.getHeight()) {
					unlocked[0] = true;
					agreeButton.setTextColor(Color.WHITE);
					agreeButton.setBackground(Skin.roundRect(accent, buttonRadius));
					hint.setVisibility(View.GONE);
				}
			}
		});

		dialog.show();
		Window window = dialog.getWindow();
		if (window != null) {
			window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));

			window.setLayout(Ui.MATCH, Ui.MATCH);
			window.setGravity(Gravity.CENTER);
		}
	}

	private String readAssetText(String path) {
		InputStream input = null;
		try {
			input = getAssets().open(path);
			ByteArrayOutputStream buffer = new ByteArrayOutputStream();
			byte[] chunk = new byte[8192];
			int count;
			while ((count = input.read(chunk)) > 0) {
				buffer.write(chunk, 0, count);
			}
			return new String(buffer.toByteArray(), "UTF-8");
		} catch (Exception e) {
			LogDog.e("Main.readAssetText", e);
			return "";
		} finally {
			if (input != null) {
				try {
					input.close();
				} catch (Exception e) {
					LogDog.e("Main.readAssetText.close", e);
				}
			}
		}
	}

	private void showPermissionUi() {
		permBox.setVisibility(View.VISIBLE);
		bottomBar.setVisibility(View.GONE);
		searchBar.setVisibility(View.GONE);
	}

	private void requestPermission() {
		try {
			if (Build.VERSION.SDK_INT >= 30) {
				Intent i = new Intent("android.settings.MANAGE_APP_ALL_FILES_ACCESS_PERMISSION");
				i.setData(Uri.parse("package:" + getPackageName()));
				try {
					startActivity(i);
				} catch (Exception e) {
					LogDog.e("Main.requestPermission.app", e);
					startActivity(new Intent("android.settings.MANAGE_ALL_FILES_ACCESS_PERMISSION"));
				}
			} else if (Build.VERSION.SDK_INT >= 23) {
				requestPermissions(new String[]{
					Manifest.permission.READ_EXTERNAL_STORAGE,
					Manifest.permission.WRITE_EXTERNAL_STORAGE
				}, REQ_PERM);
			}
		} catch (Exception e) {
			LogDog.e("Main.requestPermission", e);
		}
	}

	@Override
	public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
		super.onRequestPermissionsResult(requestCode, permissions, grantResults);
		if (requestCode != REQ_PERM) {
			return;
		}
		if (hasPermission()) {
			permBox.setVisibility(View.GONE);
			if (!uiInited) {
				ensureTabs();
			}
		} else {
			Codes.toast(this, getString(R.string.perm_denied_toast));
		}
	}

	private String themeSig() {
		return Prefs.theme(this) + "/" + Prefs.accent(this) + "/" + Prefs.lang(this) + "/" + Prefs.isDark(this);
	}

	private String versionName() {
		try {
			return getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
		} catch (Exception e) {
			LogDog.e("Main.versionName", e);
			return "";
		}
	}
}