<div align="center">

# M 文件 · M File

**一个干净、够快、够稳的 Android 本地文件管理器**

Android 5.0+ ｜ 约 3 MB ｜ 无广告 ｜ 无账号 ｜ 数据不出手机

[![Download](https://img.shields.io/badge/Download-Release_v2.85-1976D2?logo=github&logoColor=white)](../../releases)
[![Android](https://img.shields.io/badge/Android-5.0%2B-3DDC84?logo=android&logoColor=white)](#)
[![Size](https://img.shields.io/badge/APK-~3%20MB-1976D2)](#)
[![Ads](https://img.shields.io/badge/ads-none-4CAF50)](#)
[![Offline](https://img.shields.io/badge/network-offline_by_default-607D8B)](#)

<br>

<img src="docs/screenshots/browser.png" width="300" alt="文件列表">
&nbsp;&nbsp;&nbsp;
<img src="docs/screenshots/drawer.png" width="300" alt="侧滑抽屉">

</div>

## 为什么是 M 文件

- **纯本地**：不注册、不登录、不上传。除了检查更新和打开官网，不访问网络。
- **轻**：安装包约 3 MB，界面全部用原生 View 手写，没有 Material 全家桶。
- **快**：目录扫描、缩略图、复制粘贴都在后台线程，界面不卡；顶部 2dp 细进度条告诉你后台在忙什么。
- **稳**：所有文件操作只认点击那一刻记下的绝对路径快照，列表刷新、排序、翻页都不会让操作对象错位。
- **好上手**：左侧抽屉、顶部多标签、列表式浏览，旧式文件管理器的手感，不用学习。

## 功能

**浏览**

- 多标签页，可以左右滑动切换，标签可新建、关闭
- 列表 / 网格 / 详情三种视图，按名称、大小、时间、类型排序
- 当前目录内搜索
- 抽屉书签，常用目录一点即达，实时显示存储空间占用

**文件操作**

- 复制、剪切、粘贴、重命名、删除、新建文件夹、新建文件
- 长按进入多选，支持整行拖选；批量复制、剪切、删除、分享、压缩
- 同名冲突由你决定：覆盖、跳过、自动重命名
- 关键路径（`/`、`/storage`、各存储卷根目录）禁止删除、重命名、移动，防止整个存储被误操作
- 跨卷移动自动退化为复制 + 删除，每一步都校验，失败如实报错

**回收站**

- 位于各存储卷根目录的 `.hm_recycle`，与用户文件同一分区：删除和还原都是瞬间 rename，不搬数据
- 清单记录原始路径与删除时间，可还原到原位置，也可永久清空
- 回收站内的删除一律永久删除，不会递归入站死循环

**压缩包**

- zip、rar、7z、tar、gz 等格式直接点开浏览内部结构
- 选择性解压、解压到当前目录、解压到指定目录、压缩成 zip
- 支持加密压缩包输入密码、分卷压缩包、完整性校验
- 多线程写盘，进度实时可见，可随时停止

**其他**

- 内置查看器：图片、视频、文本直接看，大图支持双指缩放；其余格式交给系统应用
- 分享：支持 Content URI / File URI / 路径三种方式，多选走系统分享面板
- 属性面板：名称、路径（长按复制）、类型、权限、时间、大小、文件数、CRC32 / MD5 / SHA-1 / SHA-256 一键计算
- 操作日志：所有文件操作实时留痕，出问题可按时间点排查
- 多语言：简体中文、繁体中文、英文、日文、韩文、俄文，跟随系统语言
- 浅色 / 深色主题与多种主题色

## 下载

到 [Releases](../../releases) 下载 v2.85 的 APK，直接安装即可。

## 自己编译

```bash
# 需要 JDK 8+、Android SDK（compileSdk 33）、Gradle 7.5
# 本仓库未附带 gradle wrapper，直接用本地 gradle
echo "sdk.dir=/path/to/android-sdk" > local.properties
gradle assembleRelease
```

仓库内没有附带签名文件：release 构建默认不签名，请用你自己的 keystore 签名后再安装。

## 第三方组件

| 组件 | 用途 | 许可证 |
| --- | --- | --- |
| Apache Commons Compress | tar / 7z 等归档格式 | Apache-2.0 |
| Apache Commons IO | 流与文件工具 | Apache-2.0 |
| XZ for Java | xz 解压 | 0BSD |
| zip4j | zip 加密与分卷 | Apache-2.0 |
| AndroidX Core / DrawerLayout / ViewPager2 / RecyclerView / Lifecycle | 基础组件 | Apache-2.0 |
| Subsampling Scale Image View | 大图分块解码 | Apache-2.0 |
| UnRAR | RAR 解压 | UnRAR freeware license |

完整的许可证与版权声明见 [licenses](licenses) 目录。

## 说明

本软件按“现状”提供，不对适销性、特定用途适用性、准确性、无中断、无错误及设计无瑕疵作任何明示或默示的担保。重要的数据请自行另外备份。

---

<div align="center">

## M File

**A clean, fast, dependable local file manager for Android**

Android 5.0+ ｜ ~3 MB ｜ no ads ｜ no account ｜ your data stays on your phone

</div>

## Why M File

- **Purely local**: no sign-up, no login, no uploads. It only touches the network for update checks and the official site.
- **Light**: about 3 MB, the whole UI is hand-written with plain Android Views, no Material bundle.
- **Fast**: directory scans, thumbnails and file copies run off the UI thread; a 2dp progress bar at the top tells you what is busy.
- **Safe**: every file operation works on the absolute-path snapshot captured at the moment you tapped, so refreshing, sorting or paging the list can never redirect an operation.
- **Easy to pick up**: left drawer, top tabs, list browsing — the familiar file manager feel, zero learning curve.

## Features

**Browsing**

- Multiple tabs with horizontal swiping; create and close tabs on the fly
- List / grid / detail views, sorted by name, size, time or type
- Search inside the current folder
- Drawer bookmarks for frequently used folders, with live storage usage

**File operations**

- Copy, cut, paste, rename, delete, create folder, create file
- Long-press multi-select with drag selection; batch copy, cut, delete, share, compress
- Name collisions are your call: overwrite, skip or auto-rename
- Critical roots (`/`, `/storage`, volume roots) refuse delete, rename and move
- Cross-volume moves fall back to copy + delete with per-step verification; failures are reported truthfully

**Recycle bin**

- Lives in `.hm_recycle` at the root of each volume, on the same filesystem as your data: deleting and restoring are instant renames
- The index keeps the original path and deletion time; restore in place or empty permanently
- Deleting inside the bin is always permanent, so entries can never be recycled recursively

**Archives**

- Open zip, rar, 7z, tar, gz and more in place
- Extract selected entries, extract here, extract to a folder, or create zip archives
- Password-protected and multi-volume archives, plus integrity testing
- Multi-threaded writing with live progress and a stop button

**More**

- Built-in viewer for images, videos and text, with pinch zoom for large images; other formats go to system apps
- Sharing through Content URI, File URI or plain path, multi-select via the system share sheet
- Properties: name, path (long press to copy), type, permissions, time, size, item counts and one-tap CRC32 / MD5 / SHA-1 / SHA-256
- Operation log: every file operation is recorded in real time for troubleshooting
- Languages: Simplified Chinese, Traditional Chinese, English, Japanese, Korean, Russian
- Light and dark themes with several accent colors

## Download

Grab the v2.85 APK from [Releases](../../releases) and install it directly.

## Build

```bash
# Requires JDK 8+, Android SDK (compileSdk 33) and Gradle 7.5
# No gradle wrapper is bundled, use your local gradle
echo "sdk.dir=/path/to/android-sdk" > local.properties
gradle assembleRelease
```

No signing material ships with this repository: release builds are unsigned by default, sign them with your own keystore before installing.

## Third-party components

| Component | Purpose | License |
| --- | --- | --- |
| Apache Commons Compress | tar / 7z and other archives | Apache-2.0 |
| Apache Commons IO | stream and file helpers | Apache-2.0 |
| XZ for Java | xz extraction | 0BSD |
| zip4j | encrypted and split zip | Apache-2.0 |
| AndroidX Core / DrawerLayout / ViewPager2 / RecyclerView / Lifecycle | UI foundations | Apache-2.0 |
| Subsampling Scale Image View | tiled decoding for large images | Apache-2.0 |
| UnRAR | RAR extraction | UnRAR freeware license |

Full license and copyright notices are in the [licenses](licenses) directory.

## Notice

The software is provided “as is”, without any express or implied warranty, including merchantability, fitness for a particular purpose, accuracy, uninterrupted or error-free operation, or freedom from design defects. Keep your own backups of important data.