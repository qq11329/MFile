<div align="center">
  <img src="images/banner_zh.png" alt="M 文件 · M File — Android 本地文件管理器" width="100%">
</div>

<p align="center">
  <b>简体中文</b> · <a href="README.en.md">English</a>
</p>

<p align="center">
  <a href="../../releases/latest"><img src="https://img.shields.io/badge/version-2.85-1E7FE8" alt="version"></a>
  <img src="https://img.shields.io/badge/Android-5.0%2B-3DDC84?logo=android&logoColor=white" alt="Android 5.0+">
  <img src="https://img.shields.io/badge/APK-3%20MB-4CAF50" alt="APK 3 MB">
  <img src="https://img.shields.io/badge/language-Java-ED8B00" alt="Java">
  <img src="https://img.shields.io/badge/ads-none-brightgreen" alt="no ads">
  <img src="https://img.shields.io/badge/tracking-none-brightgreen" alt="no tracking">
</p>

> **M 文件（M File）** —— 干净、够快、够稳的 Android 本地文件管理器。
> 界面全部用原生 View 手搓，不引入 AppCompat / Material；安装包只有 3 MB；无广告、不统计、不上传任何数据。
> 把多标签、全格式压缩包、回收站、操作日志、安全覆盖这些硬需求，一件件做扎实。

<img src="images/features_zh.png" alt="为什么选 M 文件" width="100%">

---

## 核心特性

### 多标签 · 侧滑抽屉 · 左右甩滑切页
- 多路径标签页随开随切，标签标题只显示当前文件夹名，过长自动省略中间。
- 侧滑抽屉（DrawerLayout）支持边缘右滑打开、任意位置左滑关闭、甩滑开合；抽屉里是书签 + 存储容量条 + 回收站 / 设置 / 操作日志 / 关于入口。
- 列表区域左右甩滑即可切换相邻标签页（ViewPager2 原生惯性滑动）；轻微歪斜的上下滑动优先滚动列表。
- 每个标签页独立维护目录、列表、选中集合与历史栈；切换标签时清空离开标签的选中状态，批量操作只作用于当前标签，绝不会误伤其他标签。

### 列表 / 网格 / 详情，三种视图
- 三种显示方式一键切换并记住选择。
- 详情视图展示大小、时间、权限等完整信息；网格视图适合看图看缩略图。
- 快速滚动条只在快滑时短暂出现，可按住拖动定位。

### 批量操作，只认路径
- 长按进入多选，整行高亮；短按切换选中并设锚点，**长按某行 = Shift 连选**（先选第 1 行再长按第 3 行，则 1、2、3 全选）。
- 选中状态以**绝对路径 Set** 记录，列表每一行绑定自己不可变的 `FileItem`；列表刷新、排序、删除都不会造成索引错位与误删。
- 多选操作栏：复制、剪切、重命名、删除、全选、批量分享（`ACTION_SEND_MULTIPLE`）、多文件属性（文件数 / 目录数 / 总大小 / 复制全部路径）。

### 压缩包，全流程
- 直接浏览、解压、压缩、预览；新建 / 编辑压缩包输出 ZIP。
- 支持格式：**ZIP**（含 `.zip.001` 分卷、`.jar`）、**7Z**（含 `.7z.001` 分卷）、**RAR**（RARLAB 官方 unrar 7.3.3 原生库）、**TAR**、`tar.gz` / `.tgz`、`tar.bz2` / `.tbz` / `.tbz2`、`tar.xz` / `.txz`、`gz`、`bz2`、`xz`。
- 支持加密压缩包、分卷压缩包、压缩包内条目预览与完整性检查。
- 多线程解压：线程数自动取 **CPU 核心数 − 1**；解压/读取单遍完成，不预先扫两遍目录。

### 回收站，同卷瞬时还原
- 位于每个可写存储卷根目录的 `.hm_recycle`，与用户文件同一分区，删除 / 还原都是**同卷 rename，瞬间完成**。
- 扁平结构 `.hm_recycle/items/<id>/<原文件名>`：删除整个文件夹只需一次顶层 rename，不逐条搬运内部文件。
- 清单按存储卷保存在应用私有目录 `files/recycle_index/<卷标识>.tsv`（记录删除时间、类型、大小、原始绝对路径）；先 rename 成功再写索引，索引写失败立即 rename 回滚并如实报错。
- 还原时按索引恢复回原路径，原目录不存在则自动重建；目标冲突弹窗选择覆盖 / 自动重命名 / 跳过。
- 在回收站内删除一律永久删除，杜绝“删回收站又进回收站”的死循环；任何修改回收站的操作（含还原、永久删除、清空）都要先二次确认、再做一道加法验证码。

### 安全与可靠性，我们最在意的地方

| 原则 | 做法 |
| --- | --- |
| 不静默替用户做决策 | 同名冲突、覆盖、删除、回收站、缩略图、权限全部弹窗交给用户；所见即所操作 |
| 允许真失败，不许假成功 | 复制成功 = 目标存在且长度与源一致，否则删掉半成品并报失败；删除 / 移动 / 重命名后都校验结果；跨卷移动 rename 失败自动回退为「复制 + 删除」，逐项校验并记日志 |
| 覆盖前先留后路 | 覆盖旧目标前先备份（`.hm_bak_` 备份 + `fsync` 落盘），确认写稳后再替换 |
| 防自包含 | 禁止把目录复制 / 移动到自身或自身子目录；禁止剪切到同一目录自身 |
| 受保护路径 | `/`、`/storage`、`/storage/emulated` 及各存储卷根目录一律拒绝删除、重命名、移动 |
| 操作快照 | 点击那一刻把路径拷贝成数组快照并写日志，后台线程只处理这份快照；弹窗、切标签、转屏都不会改变已提交的路径 |
| 剪贴板不串味 | 每次复制 / 剪切生成自增 token + 路径快照，悬浮「粘贴 N 项」按钮由同一对象驱动；粘贴结束自动清空，绝不会粘出上一次的内容 |
| 按路径加锁 | `PathLock` 以完整路径为锁，父子层级任一方被占用即拒绝冲突操作 |
| 界面不当假忙 | 所有后台任务统一计数上报，标签栏下方 2dp 细进度条实时指示忙碌状态，空闲自动隐藏 |

### 操作日志 LogDog
- 新建、重命名、复制、移动、删除、回收、还原、清空、打开、分享、设置变更、**所有异常（含堆栈）** 实时写入私有目录 `files/logs/fileops.log`。
- 日志超过 100 MB 自动裁剪最旧的一半，长期使用不失控。
- 抽屉 → 操作日志可查看、复制、清空；涉及文件安全的失败弹出不可取消的对话框，其他后台失败以应用内提示条 + 日志双通道呈现。

### 缩略图引擎
- 图片、视频、APK（应用图标）、音频（内嵌封面）缩略图，可在设置中分别开关。
- 固定 2 线程 + 优先队列：屏幕可见行永远先解码；内存 LRU + 磁盘 192px PNG 缓存（`files/thumb_cache`）。
- 缓存 key 含路径、大小、修改时间、ctime、inode：原图被编辑后自动换新缩略图；手动刷新强制当前目录重生成。
- 结果必须与 ImageView 的 tag 精确匹配才允许显示，不会把 A 的缩略图贴到 B 上；切目录 / 退后台即丢弃过期任务。

### 打开、分享与内置查看器
- 内置只读 ContentProvider 输出 `content://`（`query` 返回 `_data` 真实路径列，播放器可自动扫描同目录字幕），仅放行 `/storage` 与本应用目录。
- 设置里可选 File URI 或纯路径字符串，兼容只认文件路径的老应用。
- 内置查看器：图片用 SubsamplingScaleImageView（双指缩放 / 双击缩放 / 平移 / 旋转，大图分块解码不 OOM）；视频用系统 VideoView；文本只读前 512 KB 并可切换编码。
- 「以其他类型打开」：可选常见 MIME 或输入自定义 `type/subtype`，无匹配应用时明确提示，不假装成功。

### 多语言 · 多主题 · 轻量克制
- 界面语言：简体中文 / English / 日本語 / 한국어 / Русский / 繁體中文；**应用名也随系统语言本地化**：`M文件` / `M File` / `Mファイル` / `M 파일` / `M Файлы` / `M檔案`。
- 主题：跟随系统 / 浅色 / 深色；主题色：蓝 / 绿 / 紫 / 橙 / 青 / 玫红，状态栏同步变色。
- 依赖极简：AndroidX core / drawerlayout / viewpager2 / recyclerview / lifecycle-runtime + SubsamplingScaleImageView + 4 个压缩库，不引入 AppCompat / Material。
- 子项数量异步统计、排序按中文拼音（Collator zh_CN）、新建重名自动追加「（1）（2）」……这些细节都按 Windows 的使用习惯打磨。

---

## 界面截图

> 真机实拍（1240 × 2772）。

| 内部存储 · 列表视图 | 侧滑抽屉 |
| :---: | :---: |
| <img src="images/screenshot-1.jpg" width="320" alt="内部存储列表视图"> | <img src="images/screenshot-2.jpg" width="320" alt="侧滑抽屉"> |

---

## 下载与安装

- 前往 **[Releases](../../releases/latest)** 下载最新版 APK（文件名 `MFile-2.85.apk`，约 3 MB）。
- 系统要求：**Android 5.0（API 21）及以上**；RAR 解压原生库提供 `arm64-v8a`。
- 首次安装需在系统里允许「安装未知来源应用」。

---

## 从源码构建

环境：JDK 17、Android SDK（Platform 33、Build-Tools 33.0.2）、Gradle 7.5（或直接用 Android Studio 打开，AGP 7.4.2）。

```bash
echo "sdk.dir=/path/to/android-sdk" > local.properties
gradle assembleRelease
```

产物：`app/build/outputs/apk/release/app-release.apk`（未签名，需用你自己的 keystore 签名后再安装）。

- 预编译的 RAR 原生库 `app/src/main/jniLibs/arm64-v8a/libunrar.so` 已随仓库提供，无需 NDK 即可构建。
- 如需重新编译原生库：`bash native/build_android.sh`（需要 Android NDK r27，脚本默认路径 `/home/user/android-sdk/ndk/android-ndk-r27`，可用环境变量 `ANDROID_NDK` 覆盖）。

### 工程结构

```
app/src/main/java/com/hm/filemanager/
├── MainActivity.java        主界面：多标签浏览、选择、复制/剪切/粘贴、删除、新建、排序、搜索等
└── base/
    ├── FileOps.java         文件操作底层：复制、移动、删除、重命名、冲突处理、覆盖备份
    ├── ArchiveOps.java      压缩包：格式识别、浏览、解压、压缩、加密、分卷、完整性检查
    ├── RarNative.java       RAR 原生库 JNI 封装
    ├── RecycleBin.java      回收站索引与移入 / 还原 / 永久删除
    ├── PathLock.java        按路径内存锁（父子层级互斥）
    ├── Clip.java            剪贴板（路径快照 + 自增 token）
    ├── LogDog.java          操作日志与异常落盘
    ├── ThumbLoader.java     缩略图双线程优先队列 + 内存/磁盘缓存
    ├── FileProvider.java    只读 ContentProvider
    ├── MediaScan.java       媒体库刷新
    ├── FileItem / FileTab / FileAdapter / OpProgress / BusyTracker ...
    └── AboutActivity / SettingsActivity / LogActivity / RecycleActivity / ViewerActivity
app/src/main/res/            手写布局、矢量图标、6 套多语言资源
app/src/main/jniLibs/        arm64-v8a/libunrar.so
native/                      unrar_jni.cpp、RARLAB 官方 unrar 7.3.3 源码、build_android.sh
licenses/                    第三方组件许可文本
images/                      README 配图
```

### 命名与版本规则
- 包名：`com.hm.filemanager`；`minSdk 21`、`targetSdk 33`、`compileSdk 33`。
- `versionCode` / `versionName` 每次发布递增，并跳过含 4、7 的编号（当前 `85` / `2.85`）。

---

## 第三方组件与许可

| 组件 | 许可 | 说明 |
| --- | --- | --- |
| RARLAB unrar 7.3.3 | [licenses/unrar-7.3.3-license.txt](licenses/unrar-7.3.3-license.txt) | 仅用于解压 RAR，不用于生成 RAR 压缩包 |
| Apache Commons Compress 1.26.2 / IO 2.16.1 | Apache-2.0（见 [licenses/](licenses)） | 7z / tar / gz / bz2 等格式 |
| XZ for Java 1.9 | 0BSD（[licenses/xz-java-0BSD.txt](licenses/xz-java-0BSD.txt)） | xz 解压 |
| zip4j 2.11.5 | Apache-2.0 | ZIP 加密 |
| AndroidX：core / drawerlayout / viewpager2 / recyclerview / lifecycle-runtime | Apache-2.0 | 抽屉、标签页、列表 |
| SubsamplingScaleImageView 3.10.0 | Apache-2.0 | 大图分块解码与缩放 |

各第三方许可原文见 [`licenses/`](licenses) 目录。本仓库自身代码版权归作者所有。

---

## 联系作者

- 作者邮箱：hman6@qq.com / ktvemy@gmail.com
- 官网：<https://www.790161.xyz>（应用内「检查更新」与「关于 → 网站」访问同一域名）
- 问题反馈：欢迎在 Issues 里贴出 `files/logs/fileops.log` 中的相关记录。