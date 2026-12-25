package com.hm.filemanager.base;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.media.MediaPlayer;
import android.net.Uri;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.MediaController;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.VideoView;

import com.hm.filemanager.R;
import com.davemorrissey.labs.subscaleview.ImageSource;
import com.davemorrissey.labs.subscaleview.SubsamplingScaleImageView;

import java.io.File;
import java.io.FileInputStream;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.Charset;
import java.nio.charset.CharsetDecoder;
import java.nio.charset.CodingErrorAction;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;

public class ViewerActivity extends Activity {

	public static final int MODE_IMAGE = 0;
	public static final int MODE_VIDEO = 1;
	public static final int MODE_TEXT = 2;

	public static final String EXTRA_PATH = "path";
	public static final String EXTRA_MODE = "mode";

	private static final int TEXT_LIMIT = 512 * 1024;

	private int mode;
	private String path;
	private SubsamplingScaleImageView imageView;
	private VideoView videoView;
	private TextView textView;
	private TextView titleView;
	private TextView counterView;
	private TextView btnInfo;
	private TextView btnRight;

	private byte[] textData;
	private boolean textTruncated = false;
	private String encoding = "UTF-8";
	private final ArrayList<String> imagePaths = new ArrayList<String>();
	private int imageIndex = 0;
	private int imageDegrees = 0;
	private boolean imageMirror = false;
	private boolean imageErrorReported = false;
	private boolean infoLoading = false;
	private BusyBarHelper busyBar;

	public static void start(Activity from, String path, int mode) {
		Intent i = new Intent(from, ViewerActivity.class);
		i.putExtra(EXTRA_PATH, path);
		i.putExtra(EXTRA_MODE, mode);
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
		path = getIntent().getStringExtra(EXTRA_PATH);
		mode = getIntent().getIntExtra(EXTRA_MODE, MODE_TEXT);
		if (path == null) {
			finish();
			return;
		}
		if (mode == MODE_IMAGE) {
			initGalleryImages();
		}
		final boolean media = mode != MODE_TEXT;

		LinearLayout root = new LinearLayout(this);
		root.setOrientation(LinearLayout.VERTICAL);
		root.setBackgroundColor(media ? Color.BLACK : Skin.bg(this));

		LinearLayout header = new LinearLayout(this);
		header.setOrientation(LinearLayout.HORIZONTAL);
		header.setGravity(Gravity.CENTER_VERTICAL);
		header.setBackgroundColor(media ? 0x99000000 : Skin.accent(this));
		header.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Codes.dp(this, 56)));
		int pad = Codes.dp(this, 10);
		ImageView back = new ImageView(this);
		back.setImageResource(R.drawable.ic_arrow_back);
		back.setColorFilter(Color.WHITE);
		back.setPadding(pad, pad, pad, pad);
		back.setOnClickListener(new View.OnClickListener() {
			@Override
			public void onClick(View v) {
				finish();
			}
		});
		LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(Codes.dp(this, 44), Codes.dp(this, 44));
		blp.leftMargin = Codes.dp(this, 4);
		header.addView(back, blp);
		titleView = new TextView(this);
		titleView.setText(new File(path).getName());
		titleView.setTextColor(Color.WHITE);
		titleView.setTextSize(16);
		titleView.setSingleLine(true);
		titleView.setEllipsize(TextUtils.TruncateAt.MIDDLE);
		LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
		tlp.leftMargin = Codes.dp(this, 4);
		header.addView(titleView, tlp);
		counterView = new TextView(this);
		counterView.setTextColor(0xCCFFFFFF);
		counterView.setTextSize(13);
		counterView.setGravity(Gravity.CENTER);
		counterView.setPadding(Codes.dp(this, 4), 0, Codes.dp(this, 4), 0);
		counterView.setVisibility(View.GONE);
		header.addView(counterView, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT));
		btnInfo = new TextView(this);
		btnInfo.setText(R.string.viewer_info);
		btnInfo.setTextColor(Color.WHITE);
		btnInfo.setTextSize(14);
		btnInfo.setGravity(Gravity.CENTER);
		int ip = Codes.dp(this, 10);
		btnInfo.setPadding(ip, 0, ip, 0);
		btnInfo.setClickable(true);
		btnInfo.setVisibility(View.GONE);
		Ui.ripple(btnInfo);
		header.addView(btnInfo, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT));
		btnRight = new TextView(this);
		btnRight.setTextColor(Color.WHITE);
		btnRight.setTextSize(14);
		btnRight.setGravity(Gravity.CENTER);
		int hp = Codes.dp(this, 14);
		btnRight.setPadding(hp, 0, hp, 0);
		btnRight.setClickable(true);
		Ui.ripple(btnRight);
		header.addView(btnRight, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT));
		root.addView(header);
		busyBar = new BusyBarHelper(this, Skin.accent(this));
		root.addView(busyBar.bar, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Codes.dp(this, 2)));

		FrameLayout body = new FrameLayout(this);
		root.addView(body, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

		if (mode == MODE_IMAGE) {

			SwipeLayout imageBody = new SwipeLayout(this);
			imageBody.setBackgroundColor(Color.BLACK);
			imageView = new SubsamplingScaleImageView(this);
			imageView.setBackgroundColor(Color.BLACK);
			imageView.setMinimumScaleType(SubsamplingScaleImageView.SCALE_TYPE_CENTER_INSIDE);
			imageView.setDoubleTapZoomStyle(SubsamplingScaleImageView.ZOOM_FOCUS_FIXED);
			imageView.setQuickScaleEnabled(true);
			imageView.setPanEnabled(true);
			imageView.setZoomEnabled(true);
			imageBody.addView(imageView, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
			body.addView(imageBody, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
			btnInfo.setVisibility(View.VISIBLE);
			btnInfo.setOnClickListener(new View.OnClickListener() {
				@Override
				public void onClick(View v) {
					showImageDetails();
				}
			});
			btnRight.setText(R.string.viewer_rotate);
			btnRight.setOnClickListener(new View.OnClickListener() {
				@Override
				public void onClick(View v) {
					try {
						imageDegrees = (imageDegrees + (imageMirror ? 270 : 90)) % 360;
						applyImageTransform();
						imageView.resetScaleAndCenter();
						LogDog.op("VIEW-ROTATE", "degrees=" + imageDegrees + " mirror=" + imageMirror + " " + path);
					} catch (Exception e) {
						LogDog.e("Viewer.rotate", e);
					}
				}
			});
			updateImageHeader();
			loadImage();
		} else if (mode == MODE_VIDEO) {
			videoView = new VideoView(this);
			body.addView(videoView, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
			btnRight.setVisibility(View.GONE);
			playVideo();
		} else {
			ScrollView sv = new ScrollView(this);
			textView = new TextView(this);
			textView.setTextSize(14);
			textView.setTextColor(Skin.text(this));
			textView.setTextIsSelectable(true);
			int p = Codes.dp(this, 12);
			textView.setPadding(p, p, p, p);
			sv.addView(textView, new ScrollView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
			body.addView(sv, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
			btnRight.setText(encoding);
			btnRight.setOnClickListener(new View.OnClickListener() {
				@Override
				public void onClick(View v) {
					cycleEncoding();
				}
			});
			loadText();
		}

		setContentView(root);
		LogDog.op("VIEW", "mode=" + mode + " path=" + path);
	}

	@Override
	protected void onDestroy() {
		super.onDestroy();
		if (busyBar != null) {
			busyBar.detach();
		}
		if (videoView != null) {
			try {
				videoView.stopPlayback();
			} catch (Exception e) {
				LogDog.e("Viewer.stopVideo", e);
			}
		}
	}

	private void initGalleryImages() {
		ArrayList<String> list = new ArrayList<String>();
		try {
			File f = new File(path);
			File dir = f.getParentFile();
			File[] fs = dir == null ? null : dir.listFiles();
			if (fs != null) {
				ArrayList<File> imgs = new ArrayList<File>();
				boolean showHidden = Prefs.hidden(this);
				for (int i = 0; i < fs.length; i++) {
					File x = fs[i];
					if (x == null) {
						continue;
					}
					String n = x.getName();
					if (!showHidden && n.startsWith(".")) {
						continue;
					}
					try {
						if (!x.isFile()) {
							continue;
						}
					} catch (Throwable t) {
						continue;
					}
					if (FileItem.typeOf(n, false) == FileItem.TYPE_IMAGE) {
						imgs.add(x);
					}
				}
				Collections.sort(imgs, new Comparator<File>() {
					@Override
					public int compare(File a, File b) {
						return String.CASE_INSENSITIVE_ORDER.compare(a.getName(), b.getName());
					}
				});
				for (int i = 0; i < imgs.size(); i++) {
					list.add(imgs.get(i).getAbsolutePath());
				}
			}
		} catch (Throwable t) {
			LogDog.e("Viewer.scanGallery", new RuntimeException(t.toString()));
		}
		if (list.isEmpty()) {
			list.add(path);
		}
		int idx = list.indexOf(path);
		if (idx < 0) {
			list.add(path);
			idx = list.size() - 1;
		}
		imagePaths.clear();
		imagePaths.addAll(list);
		imageIndex = idx;
		path = imagePaths.get(imageIndex);
	}

	private void updateImageHeader() {
		if (titleView != null) {
			titleView.setText(new File(path).getName());
		}
		if (counterView != null) {
			if (imagePaths.size() > 1) {
				counterView.setText((imageIndex + 1) + " / " + imagePaths.size());
				counterView.setVisibility(View.VISIBLE);
			} else {
				counterView.setVisibility(View.GONE);
			}
		}
	}

	private void applyImageTransform() {
		imageView.setOrientation(imageDegrees % 360);
		imageView.setScaleX(imageMirror ? -1f : 1f);
	}

	private boolean canSwipeImage() {
		if (imageView == null || imagePaths.size() < 2) {
			return false;
		}
		try {
			if (!imageView.isReady()) {
				return true;
			}
			float min = imageView.getMinScale();
			return min <= 0 || imageView.getScale() <= min * 1.05f;
		} catch (Throwable t) {
			return true;
		}
	}

	private void switchImage(int index) {
		if (index < 0 || index >= imagePaths.size() || index == imageIndex) {
			return;
		}
		imageIndex = index;
		path = imagePaths.get(imageIndex);
		imageErrorReported = false;
		updateImageHeader();
		loadImage();
		LogDog.op("VIEW-SWIPE", "index=" + (imageIndex + 1) + "/" + imagePaths.size() + " " + path);
	}

	private void showImageDetails() {
		if (infoLoading || path == null) {
			return;
		}
		infoLoading = true;
		final String targetPath = path;
		new Thread(new Runnable() {
			@Override
			public void run() {
				String text;
				try {
					text = ImageExif.buildDetails(ViewerActivity.this, targetPath);
				} catch (Throwable t) {
					LogDog.e("Viewer.details", new RuntimeException(t.toString()));
					text = getString(R.string.viewer_info_failed);
				}
				final String result = text;
				runOnUiThread(new Runnable() {
					@Override
					public void run() {
						infoLoading = false;
						if (isFinishing() || isDestroyed()) {
							return;
						}
						try {
							new AlertDialog.Builder(ViewerActivity.this)
								.setTitle(R.string.viewer_info_title)
								.setMessage(result)
								.setPositiveButton(R.string.ok, null)
								.show();
						} catch (Exception e) {
							LogDog.e("Viewer.detailsDialog", e);
						}
					}
				});
			}
		}).start();
	}

	private class SwipeLayout extends FrameLayout {
		private float downX;
		private float downY;
		private boolean tracking;
		private boolean multi;

		SwipeLayout(Context c) {
			super(c);
		}

		@Override
		public boolean dispatchTouchEvent(MotionEvent ev) {
			int action = ev.getActionMasked();
			if (action == MotionEvent.ACTION_DOWN) {
				downX = ev.getX();
				downY = ev.getY();
				tracking = true;
				multi = false;
			} else if (action == MotionEvent.ACTION_POINTER_DOWN) {
				multi = true;
				tracking = false;
			} else if (action == MotionEvent.ACTION_CANCEL) {
				tracking = false;
			}
			boolean handled = super.dispatchTouchEvent(ev);
			if (mode == MODE_IMAGE && action == MotionEvent.ACTION_UP && tracking && !multi) {
				tracking = false;
				if (canSwipeImage()) {
					float dx = ev.getX() - downX;
					float dy = ev.getY() - downY;
					float threshold = Math.max(Codes.dp(ViewerActivity.this, 64), getWidth() * 0.14f);
					if (Math.abs(dx) > threshold && Math.abs(dx) > Math.abs(dy) * 1.4f) {
						int target = dx < 0 ? imageIndex + 1 : imageIndex - 1;
						if (target >= 0 && target < imagePaths.size()) {
							switchImage(target);
						}
					}
				}
			}
			return handled;
		}
	}

	private void reportImageOnce(String detail) {
		if (imageErrorReported) {
			return;
		}
		imageErrorReported = true;
		reportAfterAttach(imageView, getString(R.string.task_viewer_image), detail);
	}

	private void reportAfterAttach(final View anchor, final String task, final String detail) {
		final String shortMsg = getString(R.string.task_failed_short, task);
		if (anchor == null) {
			TaskError.notice(this, shortMsg, task + ": " + detail);
			return;
		}
		anchor.post(new Runnable() {
			@Override
			public void run() {
				TaskError.notice(ViewerActivity.this, shortMsg, task + ": " + detail);
			}
		});
	}

	private void reportNotice(String task, String detail) {
		String shortMsg = getString(R.string.task_failed_short, task);
		String full = task + ": " + (detail == null ? "" : detail);
		TaskError.notice(ViewerActivity.this, shortMsg, full);
	}

	private void loadImage() {
		try {
			File f = new File(path);
			if (!f.exists() || f.length() <= 0) {
				reportAfterAttach(imageView, getString(R.string.task_viewer_image), getString(R.string.viewer_text_fail));
				return;
			}
			imageView.setOnImageEventListener(new SubsamplingScaleImageView.OnImageEventListener() {
				@Override
				public void onReady() {
				}

				@Override
				public void onImageLoaded() {
					LogDog.op("VIEW-IMG", "loaded " + path + " orientation=" + imageView.getAppliedOrientation()
						+ " mirror=" + imageMirror + " exifOrientation=" + ImageExif.readOrientation(path));
				}

				@Override
				public void onPreviewLoadError(Exception e) {
					LogDog.e("Viewer.previewLoad", e);
				}

				@Override
				public void onImageLoadError(Exception e) {
					LogDog.e("Viewer.imageLoad", e);
					reportImageOnce(e != null ? TaskError.describe(e) : getString(R.string.viewer_text_fail));
				}

				@Override
				public void onTileLoadError(Exception e) {
					LogDog.e("Viewer.tileLoad", e);
					reportImageOnce(e != null ? TaskError.describe(e) : getString(R.string.viewer_text_fail));
				}

				@Override
				public void onPreviewReleased() {
				}
			});
			int orientation = ImageExif.readOrientation(path);
			imageDegrees = ImageExif.rotationDegrees(orientation);
			imageMirror = ImageExif.isMirror(orientation);
			applyImageTransform();
			imageView.setImage(ImageSource.uri(Uri.fromFile(f)));
		} catch (Exception e) {
			LogDog.e("Viewer.loadImage", e);
			reportAfterAttach(imageView, getString(R.string.task_viewer_image), TaskError.describe(e));
		} catch (OutOfMemoryError oom) {
			LogDog.e("Viewer.loadImage.oom", new RuntimeException(oom.toString()));
			reportAfterAttach(imageView, getString(R.string.task_viewer_image), TaskError.describe(oom));
		}
	}

	private void playVideo() {
		try {
			videoView.setVideoPath(path);
			MediaController mc = new MediaController(this);
			mc.setAnchorView(videoView);
			videoView.setMediaController(mc);
			videoView.setOnPreparedListener(new MediaPlayer.OnPreparedListener() {
				@Override
				public void onPrepared(MediaPlayer mp) {
					try {
						videoView.start();
					} catch (Exception e) {
						LogDog.e("Viewer.videoStart", e);
						reportNotice(getString(R.string.task_viewer_video), TaskError.describe(e));
					}
				}
			});
			videoView.setOnErrorListener(new MediaPlayer.OnErrorListener() {
				@Override
				public boolean onError(MediaPlayer mp, int what, int extra) {
					LogDog.op("VIEW-FAIL", "视频播放失败 " + path + " what=" + what + " extra=" + extra);
					reportNotice(getString(R.string.task_viewer_video), "what=" + what + ", extra=" + extra);
					return true;
				}
			});
			videoView.requestFocus();
		} catch (Exception e) {
			LogDog.e("Viewer.playVideo", e);
			reportAfterAttach(videoView, getString(R.string.task_viewer_video), TaskError.describe(e));
		}
	}

	private void loadText() {
		BusyTracker.begin("viewer-text");
		try {
			new Thread(new Runnable() {
				@Override
				public void run() {
					try {
						byte[] data = null;
						boolean truncated = false;
						String errMsg = null;
						FileInputStream in = null;
						try {
							File f = new File(path);
							long len = f.length();
							truncated = len > TEXT_LIMIT;
							in = new FileInputStream(f);
							int toRead = (int) Math.min(len, TEXT_LIMIT);
							data = new byte[toRead];
							int off = 0;
							while (off < toRead) {
								int n = in.read(data, off, toRead - off);
								if (n <= 0) {
									break;
								}
								off += n;
							}
						} catch (Throwable e) {
							LogDog.e("Viewer.loadText", e);
							data = null;
							errMsg = TaskError.describe(e);
						} finally {
							if (in != null) {
								try {
									in.close();
								} catch (Exception e) {
									LogDog.e("Viewer.closeText", e);
								}
							}
						}
						final byte[] fdata = data;
						final boolean ftrunc = truncated;
						final String ferr = errMsg;
						runOnUiThread(new Runnable() {
							@Override
							public void run() {
								if (isFinishing() || isDestroyed()) {
									return;
								}
								if (fdata == null) {
									textView.setText(R.string.viewer_text_fail);
									reportNotice(getString(R.string.task_viewer_text),
										ferr != null && ferr.length() > 0 ? ferr : getString(R.string.viewer_text_fail));
									return;
								}
								textData = fdata;
								textTruncated = ftrunc;
								encoding = detectEncoding(fdata);
								btnRight.setText(encoding);
								showDecoded();
								if (textTruncated) {
									Codes.toast(ViewerActivity.this, getString(R.string.viewer_too_large));
								}
							}
						});
					} catch (final Throwable outer) {
						LogDog.e("Viewer.loadText.outer", outer);
						final String ferr = TaskError.describe(outer);
						runOnUiThread(new Runnable() {
							@Override
							public void run() {
								if (isFinishing() || isDestroyed()) {
									return;
								}
								textView.setText(R.string.viewer_text_fail);
								reportNotice(getString(R.string.task_viewer_text),
									ferr.length() > 0 ? ferr : getString(R.string.viewer_text_fail));
							}
						});
					} finally {
						BusyTracker.end("viewer-text");
					}
				}
			}, "viewer-text").start();
		} catch (Exception e) {
			BusyTracker.end("viewer-text");
			LogDog.e("Viewer.startText", e);
			reportNotice(getString(R.string.task_viewer_text), TaskError.describe(e));
		}
	}

	private String detectEncoding(byte[] d) {
		try {
			if (d.length >= 3 && (d[0] & 0xFF) == 0xEF && (d[1] & 0xFF) == 0xBB && (d[2] & 0xFF) == 0xBF) {
				return "UTF-8";
			}
			if (d.length >= 2 && (d[0] & 0xFF) == 0xFF && (d[1] & 0xFF) == 0xFE) {
				return "UTF-16LE";
			}
			if (d.length >= 2 && (d[0] & 0xFF) == 0xFE && (d[1] & 0xFF) == 0xFF) {
				return "UTF-16BE";
			}
			CharsetDecoder dec = Charset.forName("UTF-8").newDecoder()
				.onMalformedInput(CodingErrorAction.REPORT)
				.onUnmappableCharacter(CodingErrorAction.REPORT);
			dec.decode(ByteBuffer.wrap(d));
			return "UTF-8";
		} catch (CharacterCodingException cce) {
			LogDog.e("Viewer.detectEncoding.utf8", cce);
			return "GBK";
		} catch (Exception e) {
			LogDog.e("Viewer.detectEncoding", e);
			return "UTF-8";
		}
	}

	private void showDecoded() {
		if (textData == null) {
			return;
		}
		try {
			String s = new String(textData, encoding);
			if (s.length() > 0 && s.charAt(0) == '\uFEFF') {
				s = s.substring(1);
			}
			textView.setText(s);
			textView.scrollTo(0, 0);
		} catch (Exception e) {
			LogDog.e("Viewer.showDecoded", e);
			textView.setText(R.string.viewer_text_fail);
			reportNotice(getString(R.string.task_viewer_text), TaskError.describe(e));
		}
	}

	private void cycleEncoding() {
		if ("UTF-8".equals(encoding)) {
			encoding = "GBK";
		} else if ("GBK".equals(encoding)) {
			encoding = "UTF-16LE";
		} else if ("UTF-16LE".equals(encoding)) {
			encoding = "UTF-16BE";
		} else {
			encoding = "UTF-8";
		}
		btnRight.setText(encoding);
		showDecoded();
	}
}