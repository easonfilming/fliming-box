# 菲林档案（fliming-box）详细功能与代码架构文档

> 本文档基于项目最新源码（版本 `0.13.1` / `versionCode 20`，`applicationId: com.filmbox.archive`）梳理，完整覆盖应用的功能设计、真实胶片视觉引擎、混合架构、原生 11 个模块、前端分层、桥接协议、数据持久化与工程实践。

---

## 一、项目定位与核心理念

**菲林档案**是一款面向胶片摄影爱好者的**纯本地个人归档 Android App**，主打「观片台式的长条底片浏览体验」与「胶片/器材全生命周期记录」。

- **边界清晰**：纯个人归档工具 —— **无社交、无滤镜调色、完全不联网**。
- **单源双端架构**：全部 UI 与业务逻辑写在单一文件 `prototype/film-archive-app.html` 中，经 `build_assets.py` 打包进 Android `assets/index.html` 运行在 `WebView` 中；同时该 HTML 直接用桌面浏览器打开即为功能完整的 Web 原型（支持持久化、导入、导出与 JSON 备份）。
- **隐私与零权限**：Android 清单显式移除 `INTERNET` 与 `ACCESS_NETWORK_STATE` 权限，且不申请 `CAMERA`、`WRITE_EXTERNAL_STORAGE` 等运行时权限，所有数据仅存于应用私有目录或用户主动导出的系统相册/本地备份包中。
- **自由录入原则**：胶卷型号、机身/镜头型号、冲洗店、拍摄地点均为**自由文本**，内置预设与仓库联动仅作为快捷填入方式，不受任何白名单限制。

---

## 二、详细功能清单

应用采用底部 4 Tab 导航结构（**底片 / 日历 / 相机 / 胶卷**），辅以底部抽屉（Bottom Sheet）承载编辑、导入、导出、观片与设置等交互。

### 1. 底片档案（`film`）

- **双浏览模式 + 实时搜索**：
  - **按拍摄时间**：倒序卡片流，每张卡片内置缩略接触印相预览（最多 3 行，带型号片边边字与逼真齿孔）及左侧**模拟 135 金属暗盒 / 120 中画幅卷轴**，找片时一眼识别所用胶卷。
  - **按胶卷分类**：按胶卷型号聚合分组（按卷数降序），分组头附带对应胶卷暗盒 / 卷轴。
  - **全局实时搜索**：支持按胶卷型号、机身、镜头、冲洗店、导入设备、文件夹、拍摄日期及所有分段拍摄地点即时过滤，局部刷新列表不丢输入焦点。
- **自定义文件夹归档**：支持新建、筛选、重命名、删除文件夹（删除文件夹仅解除归属，不删胶卷；编辑/删卷时保留已建好的空文件夹）。
- **胶卷盒标签卡与真实胶片视觉系统**：
  - 胶卷型号（支持从 **7 大品牌共 59 款**预设一键填入，或自由输入）、规格（`135` / `120`）、ISO、机身/镜头（联动相机仓库）、拍摄/冲洗日期、冲洗店、导入来源（`扫描仪` / `相机翻拍` + 具体型号）。
  - **真实工艺片基与暗盒识别（`filmProfile`）**：自动识别主流品牌胶卷的真实工艺（`COLOR · C-41` 暖橙棕片基、`B&W MONO` 银灰炭片基、`SLIDE · E-6` 深黑片基、`CINE · ECN-2` 烟棕片基），以及对应的暗盒/卷轴配色与光学曝光片边边字。
  - **长条底片、逼真齿孔与分段地点**：
    - `135` 底片采用逼真 KS-1870 冲孔齿孔（外缘切口暗影 + 观片台乳白透光 + 内缘微倒角，每格约 8 孔），上片边重复印刷对应型号边字、批号与 DX 微码，下片边标注 `▲ 1 / 1A / 2 / 2A…`。
    - `120` 中画幅自动切换为**无齿孔光滑片边**，下片边使用经典中画幅帧号箭头 `◀ 1 ▶`。
    - 竖构图导入时顺时针转 90° 存为横向（记录 `rot: true`），铺满画框且零裁切。
    - 支持按格号切分多个连续分段独立标注拍摄地点，分段可增删且自动衔接。
- **单格观片与维护（`sheetFrame`）**：
  - 支持**上一格 / 下一格**直接翻页、展示 EXIF `takenAt` 拍摄时间、**手动旋转 90°**（`photo.angle` 同步生效于底片条、接触印相、边框预览与 Canvas 导出）以及**删除单格照片**（同步清理磁盘文件并重算分段）。
- **照片导入与调序**：
  - **相册多选导入**：优先 Android 13+ 系统照片选择器（`ACTION_PICK_IMAGES`），低版本回退 SAF（`ACTION_OPEN_DOCUMENT` / `ACTION_GET_CONTENT`），按勾选顺序追加。
  - **ZIP 冲扫包两阶段自然序导入**：先暂存拷贝并毫秒级扫描中央目录（支持 ZIP64 与 stored+data descriptor）→ 确认张数/解压体积/存储方式 → 按文件名自然序（`IMG_2` 在 `IMG_10` 之前）解压导入；自动跳过 `__MACOSX/`、`.DS_Store`、`Thumbs.db` 等。
  - **存储策略**：`仅压缩副本`（展示图 ≤ 2048px + 缩略图 ≤ 360px）或 `保留原片`（原样字节流拷贝至 `originals/`）。
  - **照片调序**：点击两格调整排列顺序。

### 2. 摄影日历（`cal`）

- 按胶卷 `shots` 拍摄日期月历索引，支持跨月翻页、按日/全月筛选、点击直达胶卷详情；展示当月卷数/画幅张数/出动机身数，以及全年 12 月柱状拍摄统计。

### 3. 相机仓库（`cam`）

- **分类与配图**：按「全部 / 机身 / 镜头」筛选；支持从相册选实物图（原生缩至 ≤ 1600px PNG，带版本号 `photoVer` 穿透强缓存）或 5 种手绘 SVG 线稿占位，删设备或切回线稿时自动清理磁盘 PNG。
- **机身内胶卷追踪（仅机身 `body`）**：记录装入的胶卷型号、规格、ISO、总张数、已拍张数与装卷日期；装卷提示仓库库存但不自动扣减库存；卸卷时支持「仅卸下」或「**卸下并新建胶卷档案**」（自动带入机身、胶卷型号、规格、ISO 与拍摄日期直达新卷）。
- **购入 / 出售与财务统计（`acq`）**：选填买卖时间与价格，实时计算单件陪伴时长与已实现盈亏，顶部汇总在册数、累计投入、已出售数与总盈亏。

### 4. 胶卷仓库（`stock`）

- 强制按过期年月由近到远排序（≤ 30 天红标、≤ 90 天琥珀标），每条库存左侧展示对应**模拟暗盒 / 卷轴**；区分常温/冷冻；同一型号不同过期时间或存储方式独立成批，四者全一致才累加数量；内置 **7 品牌 59 款**预设。

### 5. 导出能力（Export）

全部排版合成在前端 `<canvas>` 完成，原生仅负责经 `MediaStore` 无权限写入 `Pictures/菲林档案`。

- **整卷接触印相总览大图（`renderOverview`）**：
  - 片头绘制对应 **135 暗盒 / 120 卷轴** + 胶卷型号、相机、镜头、拍摄/冲洗日期、冲洗店、工艺与总张数。
  - 每行 8 格（末行不满截短），按真实工艺片基渲染，135 绘制逼真 KS-1870 冲孔齿孔与 DX 微条码，120 绘制光滑无齿孔片边，**每条片边均印有对应胶卷型号的曝光边字与批号**，页脚展示全卷分段地点。
- **单张水印边框（`renderBorder`）**：
  - 提供「白边（`cream`）」「黑边（`ink`）」「胶片边（`sprocket`）」3 种样式；胶片边按真实片基配色渲染，135 带两侧逼真齿孔，两侧纵向印有对应型号边字、批号、帧号、ISO 与规格；自动结合 `photo.rot` 与手动 `photo.angle` 还原构图方向，预览与成品像素级一致。

### 6. 主题、整库备份与数据管理

- **双主题切换**：暗房（`#15110D`）与米色（`#EFE6D6`），同步更新 Android 状态栏/导航栏底色与图标深浅。
- **整库本地备份与恢复**：设置页支持一键导出包含 `doc.json`、`photos/`、`thumbs/`、`gear/`、`originals/` 的完整 ZIP 归档包（浏览器模式降级为 `doc.json`），支持跨机离线一键恢复。
- **空白启动 / 示例数据 / 彻底清空 / 诊断面板**：首次启动为空白，支持载入示例数据、清空全部数据及底层媒体文件、查看前端捕获的错误日志与设备存储/API 信息。

---

## 三、整体代码架构

### 1. 系统架构总览

```mermaid
flowchart TB
    subgraph Source["构建与单源开发"]
        Proto["prototype/film-archive-app.html<br/>(唯一 UI 与业务代码源)"]
        Scripts["check_js.py / build_apk.ps1 / fix_apk_paths.py / fix_bom.py"]
        Proto -->|"build_assets.py<br/>剥离外框 + 内嵌字体"| Assets["app/src/main/assets/index.html"]
    end

    subgraph WebViewLayer["前端运行层 (WebView · https://appassets.androidplatform.net)"]
        UI["声明式视图 & Bottom Sheet<br/>(底片+搜索 / 日历 / 相机 / 胶卷 / 设置)"]
        FilmEng["真实胶片视觉引擎<br/>(filmProfile / 暗盒卷轴 SVG / 片边边字)"]
        Canvas["Canvas 图像合成引擎<br/>(接触印相总览 / 水印边框 / 暗盒绘制)"]
        NativeAdapter["Native 双端适配层<br/>(原生 Bridge / 浏览器 localStorage+Blob)"]
        UI --> FilmEng
        UI --> NativeAdapter
        Canvas --> FilmEng
        Canvas --> NativeAdapter
    end

    subgraph AndroidNative["Android 原生层 (com.filmbox.archive)"]
        Main["MainActivity<br/>生命周期 / 系统栏 / onBackPressed 托管"]
        Loader["WebViewAssetLoader"]
        AssetH["AssetPathHandler<br/>/assets/ (显式 MIME 表)"]
        PhotoP["PhotoProvider<br/>/photos/ /thumbs/ /gear/ /tmp/"]
        Bridge["Bridge (@JavascriptInterface)<br/>线程调度 / JSON 序列化 / 回调分发"]
        DocS["DocStore<br/>500ms 防抖 + 原子写"]
        PhotoS["PhotoStore<br/>降采样 / EXIF 旋正 / 竖图转正"]
        Imp["Importer + ZipImporter<br/>PhotoPicker / SAF / ZIP64 自然序"]
        Cap["Capture<br/>FileProvider 拍照 / 单选"]
        Exp["Exporter<br/>MediaStore 无权限写相册"]
        Bak["BackupManager<br/>SAF 整库 ZIP 备份与安全恢复"]
    end

    subgraph Storage["本地持久化 & 系统服务"]
        FilesDir["App filesDir<br/>doc.json / photos / thumbs / originals / gear / tmp"]
        Album["系统相册<br/>Pictures/菲林档案"]
        SysPicker["系统相册 / SAF 文件器 / 系统相机"]
    end

    Assets --> Main
    Main --> Loader
    Loader --> AssetH
    Loader --> PhotoP
    Main --> Bridge
    NativeAdapter <-->|"AndroidBridge / __bridge"| Bridge
    Bridge --> DocS --> FilesDir
    Bridge --> PhotoS --> FilesDir
    Bridge --> Imp --> PhotoS
    Imp <--> SysPicker
    Bridge --> Cap <--> SysPicker
    Bridge --> Exp --> Album
    Bridge --> Bak <--> SysPicker
    Bak <--> FilesDir
    PhotoP --> FilesDir
```

### 2. 仓库目录结构

```text
fliming-box/
├── prototype/
│   └── film-archive-app.html          # 前端唯一源码（CSS + HTML + Native 垫片 + SPA + 胶片视觉/导出引擎）
├── app/
│   ├── build.gradle                   # Android 应用构建配置（compileSdk 34, minSdk 29, 依赖钉死）
│   └── src/main/
│       ├── AndroidManifest.xml        # 清单（移除 INTERNET/遥测，queries 声明，FileProvider）
│       ├── res/
│       │   ├── xml/file_paths.xml     # FileProvider 路径配置（仅暴露 tmp/）
│       │   ├── values/strings.xml     # 应用名
│       │   └── drawable/ & mipmap*/   # 启动图标资源
│       └── java/com/filmbox/archive/  # 原生层（11 个 Java 类）
│           ├── MainActivity.java      # Activity 壳、WebView 配置、AssetLoader、onBackPressed 托管
│           ├── Bridge.java            # JS <-> Java 桥接层（同步/异步方法与回调分发）
│           ├── DocStore.java          # doc.json 防抖、fsync 原子写与 .bak 崩溃恢复
│           ├── PhotoStore.java        # 图片解码流水线（降采样、EXIF、竖图转正、缩略图、原片）
│           ├── Importer.java          # 相册多选（3 线程并发）与 ZIP 导入编排
│           ├── ZipImporter.java       # ZIP 暂存、魔数嗅探、中央目录扫描、自然序提取
│           ├── Capture.java           # 委托系统相机拍照与单图选取
│           ├── Exporter.java          # Base64 DataURL 解码并经 MediaStore 写入系统相册
│           ├── BackupManager.java     # SAF 整库 ZIP 备份导出与安全校验恢复
│           ├── AssetPathHandler.java  # /assets/ 映射（显式 MIME 表，修复 woff2 静默回退）
│           └── PhotoProvider.java     # 私有图片目录映射（防目录穿越 + immutable 强缓存）
├── build.gradle                       # 根 Gradle 仓库与 AGP 插件配置（阿里云镜像）
├── settings.gradle / gradle.properties# Gradle 工程与 JVM/AndroidX 参数
├── build_assets.py                    # 原型 HTML → app/src/main/assets/index.html 转换与字体拉取
├── build_apk.ps1                      # Windows 一键构建入口（check_js → build_assets → Gradle → fix_apk_paths）
├── setup_toolchain.ps1                # Windows 便携工具链安装脚本（JDK 17 + SDK 34）
├── check_js.py                        # 前端 5 项静态检查（括号、data-act、图标、Native 垫片、桥接一致性）
├── fix_apk_paths.py                   # APK 内 ZIP 路径反斜杠断言/修复脚本
├── fix_bom.py                         # PowerShell 脚本 UTF-8 BOM 修正工具
├── docs/                              # README 展示截图
├── README.md                          # 项目说明文档
└── ARCHITECTURE.md                    # 本文档
```

---

## 四、原生层（Android Java）模块架构

原生层共 11 个类，均位于 `com.filmbox.archive` 包下：

| 类名 | 核心职责 | 线程与并发模型 |
| :--- | :--- | :--- |
| `MainActivity` | 初始化全部原生组件与 `WebViewAssetLoader`；配置最小权限 `WebView`（`setWebContentsDebuggingEnabled(BuildConfig.DEBUG)`）；跟随主题改系统栏；`onBackPressed()` 回调 JS `window.__onBack()` 实现 Sheet→列表→退出三级返回；`onPause()` 强制 `DocStore.flush()`。 | UI 主线程 |
| `Bridge` | 暴露 `window.AndroidBridge`；实现 `Importer.Callback`、`Capture.Callback`、`BackupManager.Callback`；以 `JSONObject.quote()` 安全转义回调参数；文件清理与导出均投递至后台线程。 | 同步快方法跑在 `JavaBridge`；`saveToAlbum`/`setGearPhoto`/`deletePhotos`/`deleteGearPhoto`/`wipeFiles` 跑在单线程 `bridge-io` |
| `DocStore` | `doc.json` 持久化：500ms 防抖 + `tmp → fsync → .bak 轮换 → rename` 原子写；缺失时自动从 `.bak` 恢复。 | 单线程 `ScheduledExecutorService`（`docstore`）；`onPause` 同步 `flush()` |
| `PhotoStore` | 统一抽象 `Source`（`UriSource` / `FileSource`）；降采样解码 → EXIF 旋正与读取 `takenAt` → 缩至 `displayPx` → 竖图顺时针转 90° → 写展示图与缩略图 → 可选零拷贝保留原片（后缀白名单与 `ZipImporter` 对齐）。 | 由调用方在后台工作线程执行 |
| `Importer` | 相册多选优先 `ACTION_PICK_IMAGES`（API 33+），回退 `ACTION_OPEN_DOCUMENT` / `ACTION_GET_CONTENT`；预分配槽位保序；编排 ZIP 导入两阶段与取消控制。 | 相册导入用临时 3 线程固定池 + 收尾线程；ZIP 准备与解压各自独立后台线程 |
| `ZipImporter` | `content://` 流暂存为本地文件（校验剩余空间），嗅探 ZIP/RAR/7Z 魔数，`ZipFile` 读中央目录支持 ZIP64 与 stored+data descriptor，过滤系统垃圾并按自然序排序提取。 | 同步工具类，由 `Importer` / `BackupManager` 后台线程调用 |
| `Capture` | 通过 `FileProvider` 委托系统相机拍照，并提供 SAF 单图选取。 | UI 主线程发起与接收 `onActivityResult` |
| `Exporter` | 解码 Base64 DataURL，利用 Android 10+ `MediaStore` 的 `RELATIVE_PATH` + `IS_PENDING` 无权限写入 `Pictures/菲林档案`。 | 由 `Bridge` 的 `bridge-io` 线程调用 |
| `BackupManager` | 通过 `ACTION_CREATE_DOCUMENT` / `ACTION_OPEN_DOCUMENT` 实现整库 ZIP 导出与恢复；导出前同步 `store.flush()`；恢复前预检 `doc.json` 存在性并用 `getCanonicalPath()` 防 zip-slip。 | 独立后台线程（`backup-export` / `backup-import`） |
| `AssetPathHandler` | `/assets/` 映射，显式维护含 `.woff2` 的 MIME 表，`index.html` 设 `no-cache`，字体设 `immutable`。 | WebView IO 线程 |
| `PhotoProvider` | `/photos/`、`/thumbs/`、`/gear/`、`/tmp/` 映射，字符串 + `getCanonicalPath()` 双重防路径穿越，返回 `immutable` 强缓存。 | WebView IO 线程 |

---

## 五、前端层（Single-File SPA）架构

`prototype/film-archive-app.html` 采用**零框架、零运行时构建依赖的单文件 SPA 架构**：

1. **视觉与主题 CSS 系统**：基于 CSS Variables 实现 `darkroom` / `paper` 双主题；支持 `.base-c41/bw/e6/ecn2` 四套片基配色、`.spec-120` 无齿孔光滑片边、逼真 KS-1870 冲孔齿孔 SVG 背景、暗盒布局与离屏 Canvas 颗粒噪点纹理。
2. **`Native` 双端适配层**：统一封装 23 个原生接口（含 `gearUrl(name, ver)` 缓存穿透、`deleteGearPhoto`、`exportBackup`/`importBackup`），在浏览器中自动降级到 `localStorage`、`<input type="file">`、Blob URL 与文件下载。
3. **真实胶片视觉引擎（`filmProfile` & `filmCanisterSVG`）**：将胶卷名称映射为工艺类型、片基配色、真实曝光片边边字与品牌暗盒/卷轴配色，统一服务于 SVG 界面渲染与 Canvas 导出。
4. **程序化矢量图形引擎**：`sceneSVG(kind, seed)`（确定性 PRNG 生成 7 类胶片风景占位）、`deviceSVG(kind)`（5 种器材线稿）、`I`（26 个内联 SVG 图标）。
5. **状态管理、局部更新与统一事件委托**：内存模型 `ROLLS`/`GEAR`/`STOCK`/`FOLDERS`/`SETTINGS` + UI 状态 `state`；根容器单点委托 85 个 `data-act` 动作；搜索框、装卷提示与器材盈亏通过 `input` 事件局部更新 DOM 不丢焦点；`window.__onBack` 承接原生返回键与手势。
6. **Canvas 图像合成引擎**：`drawFit` 统一处理竖图还原 `rot` 与用户手动旋转 `angle`；`drawSprocketHole` 绘制立体冲孔；`drawCanisterCanvas` 在总览片头绘制暗盒/卷轴；`borderLayout` 保证单张边框预览与导出完全一致。
7. **双层防抖与退后台兜底**：JS 侧 `saveDoc()` 300ms 防抖 + `visibilitychange`/`pagehide` 触发 `flushSaveDoc()`，配合原生 `DocStore` 500ms 防抖与 `onPause()` 同步 `flush()`，消除切后台丢编辑窗口。

---

## 六、JS ↔ Android 桥接协议规范

### 1. JS → Android（`window.AndroidBridge`）

| 方法签名 | 类型 | 说明 |
| :--- | :---: | :--- |
| `appInfo(): String` | 同步 | 返回 `{mode, versionName, versionCode, sdk, abi, freeBytes}` |
| `docLoad(): String` | 同步 | 读取 `doc.json` 原文，不存在返回 `"null"` |
| `docSave(json)` | 同步（非阻塞） | 投递新文档给 `DocStore` 后台 500ms 防抖落盘 |
| `setTheme(theme)` | 同步 | 同步更新状态栏/导航栏颜色与图标深浅 |
| `log(level, msg)` | 同步 | 转发前端日志至 Android `Logcat` |
| `importPhotos(reqJson)` | 异步 | 拉起系统照片选择器多选导入 |
| `pickZip()` / `importZip(reqJson)` | 异步 | 两阶段 ZIP 冲扫包扫描与自然序解压导入 |
| `discardZip()` / `cancelImport()` | 异步 | 清理暂存 ZIP 包 / 取消正在进行的导入 |
| `saveToAlbum(reqJson)` | 异步 | 解码 Canvas DataURL 写入 `Pictures/菲林档案` |
| `capturePhoto(reqJson)` / `pickPhoto(reqJson)` | 异步 | 调起系统相机或 SAF 单选器材图片 |
| `setGearPhoto(reqJson)` | 异步 | 缩至 ≤ 1600px 保存 `/gear/<gearId>.png`，清理 `tmp/` 原图并返回 `ver` |
| `deletePhotos(reqJson)` / `deleteGearPhoto(reqJson)` / `wipeFiles()` | 异步 | 后台 `io` 线程删除卷照片（含空目录）、器材 PNG 或清空全部私有媒体 |
| `exportBackup()` / `importBackup()` | 异步 | 经 SAF 导出或恢复整库 ZIP 备份包 |

### 2. Android → JS（`window.__bridge` & `window.__onBack`）

| 回调方法 | 触发时机与载荷 |
| :--- | :--- |
| `onImportProgress(json)` | `phase` 为 `prepare` / `scan` / `decode` 的实时进度 |
| `onZipScanned(json)` | ZIP 扫描结果：`{count, bytes, skipped, cancelled, error}` |
| `onImportDone(json)` / `onImportError(json)` | 批量导入完成或启动失败 |
| `onExportDone(json)` / `onExportError(json)` | 写入系统相册成功或失败 |
| `onCaptureDone(json)` / `onCaptureError(json)` | 拍照/选图完成或失败 |
| `onGearPhotoSet(json)` / `onGearPhotoError(json)` | 器材照片落盘成功（含 `{gearId, ver, url}`）或失败 |
| `onPhotosDeleted(json)` | 照片或全部文件删除完成 |
| `onBackupDone(json)` / `onBackupError(json)` | 备份导出/恢复完成（`{action, fileName, files, bytes, cancelled}`）或失败 |
| `window.__onBack()` | `MainActivity.onBackPressed()` 主动调用，返回 `true` 表示前端已消费返回事件 |

---

## 七、数据模型与本地存储架构

### 1. 文件系统布局（`<filesDir>`）

```text
/data/user/0/com.filmbox.archive/files/
├── doc.json                        # 全部业务元数据（单一聚合文档，schema: 2）
├── doc.json.bak                    # 上一次成功落盘的备份（崩溃恢复用）
├── doc.json.tmp                    # 原子写临时文件（fsync 后 rename）
├── photos/<rollId>/<pid>.jpg       # 展示副本（长边 ≤ 2048px，q85，竖图已顺时针转 90°）
├── thumbs/<rollId>/<pid>.jpg       # 缩略图（长边 ≤ 360px，q80）
├── originals/<rollId>/<pid>.<ext>  # 原片副本（仅勾选「保留原片」时存在）
├── gear/<gearId>.png               # 器材实物照片（长边 ≤ 1600px PNG）
└── tmp/                            # 临时拍照/选图/ZIP 暂存（用完即删 + 启动清理残留 zip_*）
```

### 2. 关键增量字段（`schema: 2` 兼容）

- `rolls[].photos[].angle`（可选）：用户手动旋转校正角度（`0 / 90 / 180 / 270`）。
- `gear[].photoVer`（可选）：器材实物照片落盘时间戳，用于穿透 `/gear/` 的 `immutable` 强缓存。

---

## 八、工程质量保障与构建门禁

- **依赖与工具链**：AGP `8.7.3` + Gradle `8.9` + `compileSdk 34` + `minSdk 29` + `androidx.core:1.13.1`，走阿里云镜像；`build_apk.ps1` 自动探测本机 `python` 并通过 `-Dorg.gradle.java.home` 传入便携 JDK 17，彻底消除硬编码路径。
- **构建前门禁（`check_js.py`）**：`build_apk.ps1` 在打包前强制运行 5 项静态检查（括号平衡、`data-act` 覆盖、`Native` 垫片实现、`I.xxx` 图标定义、Java↔JS 回调双向匹配）。
- **构建后断言（`fix_apk_paths.py --assert`）**：校验 APK 内所有 ZIP 条目名均不含反斜杠，杜绝 Windows `aapt2` 引发的静默资源丢失。
- **脚本编码规范（`fix_bom.py`）**：保证 `.ps1` 文件为 UTF-8 with BOM，兼容 Windows PowerShell 5.1 中文输出。
