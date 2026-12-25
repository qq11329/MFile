package com.hm.filemanager.base;

import android.widget.FrameLayout;
import android.widget.TextView;

import androidx.recyclerview.widget.RecyclerView;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public class FileTab {

	public final long id;
	public String dir;
	public List<FileItem> allItems = new ArrayList<FileItem>();
	public List<FileItem> items = new ArrayList<FileItem>();
	public final Set<String> selected = new HashSet<String>();
	public final List<String> history = new ArrayList<String>();

	public final List<ScrollState> historyScroll = new ArrayList<ScrollState>();

	public String anchorPath;

	public String filter = "";

	public volatile long loadGen = 0;

	public String highlightPath;

	public int highlightSeq = 0;

	public String archivePath = null;

	public int archiveFormat = 0;

	public ArchiveOps.Index archiveIndex = null;

	public String archiveInner = "";

	public FrameLayout page;
	public RecyclerView list;
	public RecyclerView.LayoutManager layoutManager;
	public RecyclerFastScroller fastScroller;
	public TextView empty;
	public FileAdapter adapter;

	public FileTab(long id) {
		this.id = id;
	}

	public static class ScrollState {
		public final String anchorPath;
		public final int index;
		public final int offset;

		public ScrollState(String anchorPath, int index, int offset) {
			this.anchorPath = anchorPath;
			this.index = index;
			this.offset = offset;
		}
	}
}
