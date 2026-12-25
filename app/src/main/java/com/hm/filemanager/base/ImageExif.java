package com.hm.filemanager.base;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Matrix;
import android.media.ExifInterface;

import com.hm.filemanager.R;

import java.io.File;
import java.util.ArrayList;
import java.util.Locale;

public class ImageExif {

	private ImageExif() {
	}

	public static int readOrientation(String path) {
		try {
			ExifInterface ex = new ExifInterface(path);
			String v = clean(ex.getAttribute(ExifInterface.TAG_ORIENTATION));
			if (v != null) {
				int o = Integer.parseInt(v);
				if (o >= 1 && o <= 8) {
					return o;
				}
			}
		} catch (Throwable t) {

		}
		return 1;
	}

	public static int rotationDegrees(int orientation) {
		switch (normalize(orientation)) {
			case 3:
			case 4:
				return 180;
			case 5:
			case 6:
				return 90;
			case 7:
			case 8:
				return 270;
			default:
				return 0;
		}
	}

	public static boolean isMirror(int orientation) {
		int o = normalize(orientation);
		return o == 2 || o == 4 || o == 5 || o == 7;
	}

	private static int normalize(int orientation) {
		return orientation >= 1 && orientation <= 8 ? orientation : 1;
	}

	public static Bitmap applyOrientation(Bitmap src, int orientation) {
		int o = normalize(orientation);
		if (src == null || o == 1) {
			return src;
		}
		try {
			Matrix m = new Matrix();
			switch (o) {
				case 2:
					m.setScale(-1, 1);
					break;
				case 3:
					m.setRotate(180);
					break;
				case 4:
					m.setScale(1, -1);
					break;
				case 5:
					m.setRotate(90);
					m.postScale(-1, 1);
					break;
				case 6:
					m.setRotate(90);
					break;
				case 7:
					m.setRotate(270);
					m.postScale(-1, 1);
					break;
				case 8:
					m.setRotate(270);
					break;
				default:
					return src;
			}
			Bitmap out = Bitmap.createBitmap(src, 0, 0, src.getWidth(), src.getHeight(), m, true);
			if (out != src) {
				try {
					src.recycle();
				} catch (Throwable ignored) {
				}
			}
			return out;
		} catch (Throwable t) {
			LogDog.e("ImageExif.applyOrientation", new RuntimeException(t.toString()));
			return src;
		}
	}

	public static String buildDetails(Context ctx, String path) {
		File f = new File(path);
		StringBuilder sb = new StringBuilder();
		sb.append(ctx.getString(R.string.prop_name)).append(": ").append(f.getName()).append('\n');
		sb.append(ctx.getString(R.string.prop_path)).append(": ").append(f.getAbsolutePath()).append('\n');
		sb.append(ctx.getString(R.string.prop_size)).append(": ").append(Codes.formatSize(f.length()))
			.append(" (").append(f.length()).append(" B)\n");
		sb.append(ctx.getString(R.string.prop_time)).append(": ").append(Codes.formatTime(f.lastModified())).append('\n');
		String ext = Codes.extOf(f.getName());
		String mime = Codes.mimeOf(path);
		String type = ext.length() == 0 ? mime : (mime.length() == 0 ? ext.toUpperCase(Locale.US)
			: ext.toUpperCase(Locale.US) + " (" + mime + ")");
		sb.append(ctx.getString(R.string.img_info_type)).append(": ").append(type).append('\n');

		int orient = readOrientation(path);
		try {
			BitmapFactory.Options opts = new BitmapFactory.Options();
			opts.inJustDecodeBounds = true;
			BitmapFactory.decodeFile(path, opts);
			int ow = opts.outWidth;
			int oh = opts.outHeight;
			if (ow > 0 && oh > 0) {
				sb.append(ctx.getString(R.string.img_info_resolution)).append(": ")
					.append(ow).append(" × ").append(oh).append('\n');
				int deg = rotationDegrees(orient);
				if (deg == 90 || deg == 270) {
					sb.append(ctx.getString(R.string.img_info_display_size)).append(": ")
						.append(oh).append(" × ").append(ow).append('\n');
				}
			}
		} catch (Throwable t) {
			LogDog.e("ImageExif.details.bounds", new RuntimeException(t.toString()));
		}

		sb.append('\n').append(ctx.getString(R.string.img_info_exif)).append('\n');
		ArrayList<String> lines = new ArrayList<String>();
		try {
			ExifInterface ex = new ExifInterface(path);
			String or = clean(ex.getAttribute(ExifInterface.TAG_ORIENTATION));
			if (or != null) {
				int code;
				try {
					code = Integer.parseInt(or);
				} catch (Exception e) {
					code = 1;
				}
				String desc = or;
				if (code >= 1 && code <= 8) {
					desc = code + " (" + rotationDegrees(code) + "°"
						+ (isMirror(code) ? ", " + ctx.getString(R.string.img_info_mirror) : "") + ")";
				}
				addLine(lines, ctx.getString(R.string.img_info_orientation), desc);
			}
			String make = clean(ex.getAttribute(ExifInterface.TAG_MAKE));
			addLine(lines, ctx.getString(R.string.img_info_make), make);
			String model = clean(ex.getAttribute(ExifInterface.TAG_MODEL));
			addLine(lines, ctx.getString(R.string.img_info_model), model);
			String lens = clean(ex.getAttribute("LensModel"));
			if (lens == null) {
				lens = clean(ex.getAttribute("LensMake"));
			}
			addLine(lines, ctx.getString(R.string.img_info_lens), lens);
			String time = clean(ex.getAttribute(ExifInterface.TAG_DATETIME_ORIGINAL));
			if (time == null) {
				time = clean(ex.getAttribute(ExifInterface.TAG_DATETIME));
			}
			addLine(lines, ctx.getString(R.string.img_info_time), time);
			String focal = clean(ex.getAttribute(ExifInterface.TAG_FOCAL_LENGTH));
			if (focal != null) {
				addLine(lines, ctx.getString(R.string.img_info_focal), focal + " mm");
			}
			String fnum = clean(ex.getAttribute(ExifInterface.TAG_F_NUMBER));
			if (fnum != null) {
				addLine(lines, ctx.getString(R.string.img_info_aperture), "f/" + fnum);
			}
			String exposure = clean(ex.getAttribute("ExposureTime"));
			if (exposure != null) {
				addLine(lines, ctx.getString(R.string.img_info_shutter), exposure + " s");
			}
			String iso = clean(ex.getAttribute("ISOSpeedRatings"));
			addLine(lines, ctx.getString(R.string.img_info_iso), iso);
			String bias = clean(ex.getAttribute("ExposureBiasValue"));
			if (bias != null) {
				addLine(lines, ctx.getString(R.string.img_info_exposure_bias), bias + " EV");
			}
			String wb = clean(ex.getAttribute("WhiteBalance"));
			if (wb != null) {
				String wbText = wb;
				if ("0".equals(wb)) {
					wbText = ctx.getString(R.string.img_info_auto);
				} else if ("1".equals(wb)) {
					wbText = ctx.getString(R.string.img_info_manual);
				}
				addLine(lines, ctx.getString(R.string.img_info_white_balance), wbText);
			}
			String flash = clean(ex.getAttribute("Flash"));
			if (flash != null) {
				String flashText = flash;
				try {
					int fv = Integer.parseInt(flash);
					flashText = (fv & 1) != 0 ? ctx.getString(R.string.img_info_flash_yes)
						: ctx.getString(R.string.img_info_flash_no);
				} catch (Exception ignored) {
				}
				addLine(lines, ctx.getString(R.string.img_info_flash), flashText);
			}
			try {
				float[] latLong = new float[2];
				if (ex.getLatLong(latLong)) {
					String gps = String.format(Locale.US, "%.6f, %.6f", latLong[0], latLong[1]);
					addLine(lines, ctx.getString(R.string.img_info_gps), gps);
				}
			} catch (Throwable ignored) {
			}
			String alt = clean(ex.getAttribute("GPSAltitude"));
			if (alt != null) {
				String ref = clean(ex.getAttribute("GPSAltitudeRef"));
				if ("1".equals(ref) && !alt.startsWith("-")) {
					alt = "-" + alt;
				}
				addLine(lines, ctx.getString(R.string.img_info_altitude), alt + " m");
			}
		} catch (Throwable t) {

		}
		if (lines.isEmpty()) {
			sb.append(ctx.getString(R.string.img_info_exif_none));
		} else {
			for (int i = 0; i < lines.size(); i++) {
				if (i > 0) {
					sb.append('\n');
				}
				sb.append(lines.get(i));
			}
		}
		return sb.toString();
	}

	private static void addLine(ArrayList<String> lines, String label, String value) {
		if (value != null && value.length() > 0) {
			lines.add(label + ": " + value);
		}
	}

	private static String clean(String s) {
		if (s == null) {
			return null;
		}
		s = s.trim();
		return s.length() == 0 ? null : s;
	}
}