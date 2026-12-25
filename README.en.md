<div align="center">
  <img src="images/banner_en.png" alt="M File — Android local file manager" width="100%">
</div>

<p align="center">
  <a href="README.md">简体中文</a> · <b>English</b>
</p>

<p align="center">
  <a href="../../releases/latest"><img src="https://img.shields.io/badge/version-2.85-1E7FE8" alt="version"></a>
  <img src="https://img.shields.io/badge/Android-5.0%2B-3DDC84?logo=android&logoColor=white" alt="Android 5.0+">
  <img src="https://img.shields.io/badge/APK-3%20MB-4CAF50" alt="APK 3 MB">
  <img src="https://img.shields.io/badge/language-Java-ED8B00" alt="Java">
  <img src="https://img.shields.io/badge/ads-none-brightgreen" alt="no ads">
  <img src="https://img.shields.io/badge/tracking-none-brightgreen" alt="no tracking">
</p>

> **M File** — a clean, fast, dependable local file manager for Android.
> Every screen is hand-built with native Views — no AppCompat, no Material. The APK is only 3 MB. No ads, no analytics, no data uploaded.
> Multi-tabs, all-in-one archives, a real Recycle Bin, an operation log and safe overwrite — the hard requirements, done properly.

<img src="images/features_en.png" alt="Why M File" width="100%">

---

## Highlights

### Tabs · swipe drawer · swipe between pages
- Unlimited path tabs, each header shows only the current folder name with the middle of long names ellipsized.
- Navigation drawer (DrawerLayout): open by swiping from the left edge, close by swiping left anywhere (including inside the drawer), fling supported; it hosts bookmarks, a storage usage bar, and entries to Recycle Bin / Settings / Operation Log / About.
- Swipe left or right on the list to flip to the neighbouring tab (native ViewPager2 fling). Slightly diagonal vertical scrolls still scroll the list.
- Each tab owns its own folder, list, selection set and history stack. Leaving a tab clears that tab's selection; bulk operations only ever touch the current tab.

### List / Grid / Detail — three views
- Switch with one tap and the choice is remembered.
- Detail view shows size, time, permissions and more; grid view is built for photos and thumbnails.
- The fast scroller only appears while flinging and can be dragged to jump.

### Bulk operations keyed by path
- Long-press to enter multi-select with full-row highlight; tap to toggle an item and set the anchor; **long-press another row = Shift-range select** (select row 1, long-press row 3 → rows 1, 2, 3 selected).
- Selection is stored as a **set of absolute paths**, and every row is bound to its own immutable `FileItem`; refreshes, sorting and deletions can never cause index mismatch or deleting the wrong file.
- Multi-select actions: copy, cut, rename, delete, select all, batch share (`ACTION_SEND_MULTIPLE`), multi-file properties (file count, folder count, total size, copy all paths).

### Archives, end to end
- Browse, extract, create and preview archives right inside the app; creating / editing outputs ZIP.
- Formats: **ZIP** (incl. `.zip.001` split volumes and `.jar`), **7Z** (incl. `.7z.001`), **RAR** (RARLAB official unrar 7.3.3 native library), **TAR**, `tar.gz` / `.tgz`, `tar.bz2` / `.tbz` / `.tbz2`, `tar.xz` / `.txz`, `gz`, `bz2`, `xz`.
- Encrypted and split archives, entry preview and integrity check.
- Multi-threaded extraction using **CPU cores − 1** threads; extraction is a single pass — no pre-scanning the whole archive twice.

### Recycle Bin — instant same-volume restore
- Lives in `.hm_recycle` at the root of every writable volume — same filesystem as your files, so deleting and restoring are **same-volume renames and finish instantly**.
- Flat layout `.hm_recycle/items/<id>/<original name>`: deleting a whole folder is one top-level rename, not moving every child.
- The index is stored per volume in the app's private `files/recycle_index/<volume>.tsv` (delete time, type, size, original absolute path). Rename first, then write the index; if writing the index fails, the rename is rolled back immediately and the failure is reported.
- Restore puts the item back to its original path (missing parent folders are recreated); on conflict you choose overwrite / auto-rename / skip.
- Deleting inside the recycle bin is always permanent, so entries can never be recycled into themselves. Any change to the bin (restore, permanent delete, empty) requires a confirmation dialog plus a simple addition captcha.

### Safety & reliability — what we care about most

| Principle | How it is done |
| --- | --- |
| Never decide silently for the user | Name conflicts, overwrite, delete, recycle bin, thumbnails and permissions all ask the user first. What you see is what you operate on. |
| Real failure allowed, fake success forbidden | A copy succeeds only when the destination exists and its length equals the source; otherwise the partial file is removed and the failure reported. Delete / move / rename verify their result. Cross-volume move falls back to copy + delete with per-item verification and logging. |
| Back up before overwriting | Before replacing an existing target the old one is backed up (`.hm_bak_` backup + `fsync`), and only then replaced. |
| No self-containment | Copying or moving a folder into itself or its own subtree is refused; cutting into the same folder is refused. |
| Protected paths | `/`, `/storage`, `/storage/emulated` and every volume root refuse delete, rename and move. |
| Path snapshots | At tap time the paths are copied into an array snapshot and logged; background threads only work on that snapshot. Dialogs, tab switches or rotation never change what was committed. |
| Clipboard cannot go stale | Every copy / cut creates an auto-increment token + path snapshot; the floating "Paste N items" button is driven by the same object; the clipboard is cleared when the paste ends, so you never paste a previous copy by accident. |
| Per-path locking | `PathLock` locks by full path and rejects conflicting operations when any parent or child path is already busy. |
| Honest UI | Every background task reports to a single busy counter; a 2 dp thin progress bar right under the tab bar shows activity and hides when idle. |

### Operation Log (LogDog)
- Create, rename, copy, move, delete, recycle, restore, empty, open, share, setting changes and **every exception with stack trace** are written in real time to the private `files/logs/fileops.log`.
- When the log exceeds 100 MB the oldest half is trimmed automatically.
- Drawer → Operation Log lets you view, copy and clear it. File-safety failures show a non-cancellable dialog; other background failures appear as an in-app toast plus log entries.

### Thumbnail engine
- Thumbnails for photos, videos, APKs (app icon) and audio (embedded cover), each toggleable in settings.
- Fixed 2 threads + priority queue: visible rows are always decoded first; memory LRU + disk cache of 192 px PNGs (`files/thumb_cache`).
- The cache key includes path, size, mtime, ctime and inode — edited images refresh automatically; the refresh button forces the current folder to regenerate.
- A result is shown only if it matches the ImageView's tag exactly, so A's thumbnail can never land on B's row. Stale jobs are dropped on folder change or when going to background.

### Opening, sharing & built-in viewer
- A built-in read-only ContentProvider serves `content://` URIs (`query` returns a `_data` column with the real path, so players can find sidecar subtitles), restricted to `/storage` and the app's own directories.
- Settings can switch to File URI or plain path strings for legacy apps.
- Built-in viewer: images via SubsamplingScaleImageView (pinch, double-tap zoom, pan, rotate — tiled decoding, no OOM on huge images); videos via the system VideoView; text read-only for the first 512 KB with selectable encoding.
- "Open as other type": pick a common MIME type or type a custom `type/subtype`; if no app handles it you get a clear message instead of a fake success.

### Multi-language · themes · lightweight
- UI languages: 简体中文 / English / 日本語 / 한국어 / Русский / 繁體中文. **The app name is localized too**: `M文件` / `M File` / `Mファイル` / `M 파일` / `M Файлы` / `M檔案`.
- Themes: follow system / light / dark; accent colors: blue / green / purple / orange / cyan / rose — the status bar follows.
- Tiny dependency list: AndroidX core / drawerlayout / viewpager2 / recyclerview / lifecycle-runtime + SubsamplingScaleImageView + 4 archive libraries. No AppCompat, no Material.
- Details polished to Windows habits: async child counts, pinyin-aware name sorting (Collator zh_CN), auto-numbered "New folder (1), (2)…" on conflicts.

---

## Screenshots

> Real device captures (1240 × 2772).

| Internal storage · List view | Navigation drawer |
| :---: | :---: |
| <img src="images/screenshot-1.jpg" width="320" alt="Internal storage list view"> | <img src="images/screenshot-2.jpg" width="320" alt="Navigation drawer"> |

---

## Download & install

- Grab the latest APK from **[Releases](../../releases/latest)** (`MFile-2.85.apk`, about 3 MB).
- Requirements: **Android 5.0 (API 21) or newer**. The native RAR library ships for `arm64-v8a`.
- On first install you need to allow "Install unknown apps" for your file manager / browser.

---

## Build from source

Requirements: JDK 17, Android SDK (Platform 33, Build-Tools 33.0.2), Gradle 7.5 — or just open the project in Android Studio (AGP 7.4.2).

```bash
echo "sdk.dir=/path/to/android-sdk" > local.properties
gradle assembleRelease
```

Output: `app/build/outputs/apk/release/app-release.apk` (unsigned — sign it with your own keystore before installing).

- The prebuilt RAR native library `app/src/main/jniLibs/arm64-v8a/libunrar.so` is checked in, so no NDK is needed for a normal build.
- To rebuild the native library: `bash native/build_android.sh` (needs Android NDK r27; the script defaults to `/home/user/android-sdk/ndk/android-ndk-r27`, override with the `ANDROID_NDK` environment variable).

### Project layout

```
app/src/main/java/com/hm/filemanager/
├── MainActivity.java        Main screen: tabbed browsing, selection, copy/cut/paste, delete, new, sort, search...
└── base/
    ├── FileOps.java         Low-level file ops: copy, move, delete, rename, conflict handling, overwrite backup
    ├── ArchiveOps.java      Archives: format detection, browse, extract, create, encryption, split, integrity
    ├── RarNative.java       JNI wrapper for the RAR native library
    ├── RecycleBin.java      Recycle bin index, recycle / restore / permanent delete
    ├── PathLock.java        In-memory per-path lock (parent/child mutual exclusion)
    ├── Clip.java            Clipboard (path snapshot + auto-increment token)
    ├── LogDog.java          Operation log and exception persistence
    ├── ThumbLoader.java     2-thread priority thumbnail queue + RAM/disk cache
    ├── FileProvider.java    Read-only ContentProvider
    ├── MediaScan.java       MediaStore refresh
    ├── FileItem / FileTab / FileAdapter / OpProgress / BusyTracker ...
    └── AboutActivity / SettingsActivity / LogActivity / RecycleActivity / ViewerActivity
app/src/main/res/            Hand-written layouts, vector icons, 6 language resource sets
app/src/main/jniLibs/        arm64-v8a/libunrar.so
native/                      unrar_jni.cpp, RARLAB official unrar 7.3.3 sources, build_android.sh
licenses/                    Third-party license texts
images/                      README artwork
```

### Naming & versioning rules
- Package: `com.hm.filemanager`; `minSdk 21`, `targetSdk 33`, `compileSdk 33`.
- `versionCode` / `versionName` increase on every release and skip numbers containing 4 or 7 (currently `85` / `2.85`).

---

## Third-party components & licenses

| Component | License | Purpose |
| --- | --- | --- |
| RARLAB unrar 7.3.3 | [licenses/unrar-7.3.3-license.txt](licenses/unrar-7.3.3-license.txt) | Extract RAR only; never creates RAR archives |
| Apache Commons Compress 1.26.2 / IO 2.16.1 | Apache-2.0 (see [licenses/](licenses)) | 7z / tar / gz / bz2 and more |
| XZ for Java 1.9 | 0BSD ([licenses/xz-java-0BSD.txt](licenses/xz-java-0BSD.txt)) | xz extraction |
| zip4j 2.11.5 | Apache-2.0 | ZIP encryption |
| AndroidX: core / drawerlayout / viewpager2 / recyclerview / lifecycle-runtime | Apache-2.0 | Drawer, tabs, lists |
| SubsamplingScaleImageView 3.10.0 | Apache-2.0 | Tiled decoding & zoom for large images |

Full license texts are in [`licenses/`](licenses). The code in this repository itself is copyright the author.

---

## Contact

- Author: hman6@qq.com / ktvemy@gmail.com
- Website: <https://www.790161.xyz> (the in-app "Check for updates" and "About → Website" use the same domain)
- Feedback: feel free to open an Issue and paste the relevant lines from `files/logs/fileops.log`.