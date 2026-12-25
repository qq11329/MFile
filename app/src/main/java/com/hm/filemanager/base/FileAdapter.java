package com.hm.filemanager.base;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.hm.filemanager.R;

import java.util.ArrayList;
import java.util.List;

public class FileAdapter extends RecyclerView.Adapter<FileAdapter.Holder> {

	public interface Host {
		void onFileClick(FileTab tab, FileItem item);

		void onFileLongClick(FileTab tab, FileItem item);
	}

	public static final int MODE_LIST = 0;
	public static final int MODE_GRID = 1;
	public static final int MODE_DETAIL = 2;

	public static final int PAYLOAD_COUNT = 1;

	private final android.content.Context ctx;
	private final FileTab tab;
	private final Host host;
	private final LayoutInflater inflater;
	private RecyclerView recyclerView;
	private int mode = MODE_LIST;
	private final Runnable visibleRefresh = new Runnable() {
		@Override
		public void run() {
			updateVisiblePaths();
		}
	};

	public FileAdapter(android.content.Context ctx, FileTab tab, Host host) {
		this.ctx = ctx;
		this.tab = tab;
		this.host = host;
		this.inflater = LayoutInflater.from(ctx);
		this.mode = Prefs.viewMode(ctx);
	}

	public void setMode(int m) {
		if (m < 0 || m > 2) {
			m = MODE_LIST;
		}
		if (mode != m) {
			mode = m;
			notifyDataSetChanged();
		}
	}

	public int getMode() {
		return mode;
	}

	public void attachRecyclerView(RecyclerView rv) {
		recyclerView = rv;
		rv.addOnScrollListener(new RecyclerView.OnScrollListener() {
			@Override
			public void onScrolled(RecyclerView recyclerView, int dx, int dy) {
				updateVisiblePaths();
			}
		});
		rv.post(visibleRefresh);
	}

	public void updateVisiblePaths() {
		if (recyclerView == null) {
			return;
		}
		RecyclerView.LayoutManager lm = recyclerView.getLayoutManager();
		if (!(lm instanceof LinearLayoutManager)) {
			return;
		}
		LinearLayoutManager llm = (LinearLayoutManager) lm;
		int first = llm.findFirstVisibleItemPosition();
		int last = llm.findLastVisibleItemPosition();
		if (first < 0 || last < first) {
			return;
		}

		int from = Math.max(0, first - 2);
		int to = Math.min(tab.items.size() - 1, last + 2);
		List<String> visible = new ArrayList<String>();
		for (int i = from; i <= to; i++) {
			visible.add(tab.items.get(i).path);
		}
		ThumbLoader.get(ctx).setVisiblePaths(visible);
	}

	static class Holder extends RecyclerView.ViewHolder {
		ImageView ivIcon;
		TextView tvName;
		TextView tvMeta;
		TextView tvPath;
		TextView tvCount;

		Holder(View v) {
			super(v);
			ivIcon = (ImageView) v.findViewById(R.id.ivIcon);
			tvName = (TextView) v.findViewById(R.id.tvName);
			tvMeta = (TextView) v.findViewById(R.id.tvMeta);
			tvPath = (TextView) v.findViewById(R.id.tvPath);
			tvCount = (TextView) v.findViewById(R.id.tvCount);
		}
	}

	@Override
	public int getItemViewType(int position) {
		return mode;
	}

	@Override
	public Holder onCreateViewHolder(ViewGroup parent, int viewType) {
		int layout;
		if (viewType == MODE_GRID) {
			layout = R.layout.item_grid;
		} else if (viewType == MODE_DETAIL) {
			layout = R.layout.item_detail;
		} else {
			layout = R.layout.item_file;
		}
		View v = inflater.inflate(layout, parent, false);
		return new Holder(v);
	}

	private static int iconFor(int type) {
		switch (type) {
			case FileItem.TYPE_DIR:
				return R.drawable.ic_folder;
			case FileItem.TYPE_IMAGE:
				return R.drawable.ic_image;
			case FileItem.TYPE_VIDEO:
				return R.drawable.ic_video;
			case FileItem.TYPE_AUDIO:
				return R.drawable.ic_audio;
			case FileItem.TYPE_PDF:
				return R.drawable.ic_pdf;
			case FileItem.TYPE_DOC:
				return R.drawable.ic_doc;
			case FileItem.TYPE_SHEET:
				return R.drawable.ic_sheet;
			case FileItem.TYPE_SLIDE:
				return R.drawable.ic_slide;
			case FileItem.TYPE_WEB:
				return R.drawable.ic_web;
			case FileItem.TYPE_CODE:
				return R.drawable.ic_code;
			case FileItem.TYPE_TEXT:
				return R.drawable.ic_text;
			case FileItem.TYPE_ARCHIVE:
				return R.drawable.ic_archive;
			case FileItem.TYPE_APK:
				return R.drawable.ic_apk;
			case FileItem.TYPE_FONT:
				return R.drawable.ic_font;
			case FileItem.TYPE_BOOK:
				return R.drawable.ic_book;
			default:
				return R.drawable.ic_file;
		}
	}

	private static int pngIconFor(int type) {
		switch (type) {
			case FileItem.TYPE_ARCHIVE:
				return R.drawable.ic_type_archive;
			case FileItem.TYPE_DOC:
				return R.drawable.ic_type_word;
			case FileItem.TYPE_SHEET:
				return R.drawable.ic_type_excel;
			case FileItem.TYPE_TEXT:
				return R.drawable.ic_type_text;
			default:
				return 0;
		}
	}

	private static int colorFor(android.content.Context ctx, int type) {
		switch (type) {
			case FileItem.TYPE_DIR:
				return Skin.accent(ctx);
			case FileItem.TYPE_IMAGE:
				return 0xFF26A69A;
			case FileItem.TYPE_VIDEO:
				return 0xFFEF5350;
			case FileItem.TYPE_AUDIO:
				return 0xFFAB47BC;
			case FileItem.TYPE_PDF:
				return 0xFFE53935;
			case FileItem.TYPE_DOC:
				return 0xFF1E88E5;
			case FileItem.TYPE_SHEET:
				return 0xFF43A047;
			case FileItem.TYPE_SLIDE:
				return 0xFFF4511E;
			case FileItem.TYPE_WEB:
				return 0xFF00ACC1;
			case FileItem.TYPE_CODE:
				return 0xFF5C6BC0;
			case FileItem.TYPE_TEXT:
				return 0xFF78909C;
			case FileItem.TYPE_ARCHIVE:
				return 0xFFFB8C00;
			case FileItem.TYPE_APK:
				return 0xFF43A047;
			case FileItem.TYPE_FONT:
				return 0xFF8D6E63;
			case FileItem.TYPE_BOOK:
				return 0xFF00897B;
			default:
				return 0xFF90A4AE;
		}
	}

	@Override
	public int getItemCount() {
		return tab.items.size();
	}

	private void bindCount(Holder h, FileItem it) {
		if (h.tvCount == null) {
			return;
		}
		h.tvCount.setTextColor(Skin.textSecondary(ctx));
		if (it.isDir && it.childCount >= 0) {
			h.tvCount.setText(ctx.getString(R.string.folder_count, it.childCount));
			h.tvCount.setVisibility(View.VISIBLE);
		} else {
			h.tvCount.setText("");
			h.tvCount.setVisibility(View.GONE);
		}
	}

	@Override
	public void onBindViewHolder(Holder h, int position, List<Object> payloads) {
		if (payloads != null && !payloads.isEmpty() && payloads.contains(PAYLOAD_COUNT)) {
			bindCount(h, tab.items.get(position));
			return;
		}
		super.onBindViewHolder(h, position, payloads);
	}

	@Override
	public void onBindViewHolder(Holder h, int position) {
		final FileItem it = tab.items.get(position);
		h.tvName.setText(it.name);
		h.tvName.setTextColor(Skin.text(ctx));
		h.tvMeta.setTextColor(Skin.textSecondary(ctx));
		if (it.isDir) {
			h.tvMeta.setText(Codes.formatTime(it.lastModified));
		} else {

			String sizeText = it.size < 0 ? ctx.getString(R.string.archive_size_unknown) : Codes.formatSize(it.size);
			h.tvMeta.setText(sizeText + "  ·  " + Codes.formatTime(it.lastModified));
		}
		if (h.tvPath != null) {
			h.tvPath.setText(it.path);
			h.tvPath.setTextColor(Skin.textSecondary(ctx));
		}
		bindCount(h, it);

		boolean selected = tab.selected.contains(it.path);
		if (selected) {
			h.itemView.setBackgroundColor(Skin.selectedBg(ctx));
		} else if (it.path.equals(tab.highlightPath)) {
			h.itemView.setBackgroundColor(Skin.locateBg(ctx));
		} else {
			h.itemView.setBackgroundColor(0x00000000);
		}

		int pad = Codes.dp(ctx, 2);

		h.ivIcon.setTag(R.id.tag_thumb, null);
		h.ivIcon.setColorFilter(null);
		h.ivIcon.setPadding(pad, pad, pad, pad);
		h.ivIcon.setScaleType(ImageView.ScaleType.FIT_XY);
		int pngIcon = it.type == FileItem.TYPE_OTHER ? 0 : pngIconFor(it.type);
		if (pngIcon != 0) {

			h.ivIcon.setImageResource(pngIcon);
		} else if (it.type == FileItem.TYPE_OTHER && it.extLower().length() > 0) {

			h.ivIcon.setImageDrawable(new TextIconDrawable(it.extLower()));
		} else if (it.type == FileItem.TYPE_OTHER) {

			h.ivIcon.setImageDrawable(new TypeIconDrawable(ctx, FileItem.TYPE_OTHER, colorFor(ctx, FileItem.TYPE_OTHER)));
		} else {
			h.ivIcon.setImageDrawable(new TypeIconDrawable(ctx, it.type, colorFor(ctx, it.type)));
		}

		boolean virtual = ArchiveOps.isVirtual(it.path);
		boolean thumb = !it.isDir && !virtual && it.thumbEligible(Prefs.thumbImg(ctx), Prefs.thumbVid(ctx))
			&& ThumbLoader.get(ctx).supports(it.type);
		if (thumb) {
			h.ivIcon.setScaleType(ImageView.ScaleType.CENTER_CROP);
			ThumbLoader.get(ctx).request(it.path, it.type, h.ivIcon);
		}

		h.itemView.setOnClickListener(new View.OnClickListener() {
			@Override
			public void onClick(View x) {
				host.onFileClick(tab, it);
			}
		});
		h.itemView.setOnLongClickListener(new View.OnLongClickListener() {
			@Override
			public boolean onLongClick(View x) {
				host.onFileLongClick(tab, it);
				return true;
			}
		});
	}
}
