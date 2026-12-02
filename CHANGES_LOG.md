# 本次修改记录

> 状态：**全部改造与验证已完成**。已通过 `python3 check_js.py`、`node --check` 语法检查、`build_assets.py` 解析检查与全视图 Node 冒烟测试。

---

## 一、变更文件总览

| 状态 | 文件路径 | 改动摘要 |
| :---: | :--- | :--- |
| 新增 | `app/src/main/java/com/filmbox/archive/BackupManager.java` | 本地整库 ZIP 备份导出与安全恢复（SAF，含防 zip-slip 校验） |
| 修改 | `app/src/main/java/com/filmbox/archive/MainActivity.java` | 挂载 `BackupManager`；`onBackPressed()` 托管返回键与侧滑手势给前端；`setWebContentsDebuggingEnabled` 改为按 `BuildConfig.DEBUG` 控制 |
| 修改 | `app/src/main/java/com/filmbox/archive/Bridge.java` | 新增 `exportBackup`/`importBackup`/`deleteGearPhoto`；`deletePhotos` 移至后台 `io` 线程并清空目录；`setGearPhoto` 返回缓存穿透版本号 `ver` 并清理 `tmp/` 临时原图 |
| 修改 | `app/src/main/java/com/filmbox/archive/PhotoStore.java` | `extensionOf` 后缀白名单补全 `jpe`、`jfif`，与 `ZipImporter.IMG_EXT` 对齐 |
| 修改 | `prototype/film-archive-app.html` | 胶片真实视觉升级（暗盒/卷轴、型号边字、KS-1870 逼真齿孔、120 无齿孔与片基色调）+ 全部 Bug 修复与新功能 |
| 修改 | `app/build.gradle` | 移除已废弃的 MediaPipe `noCompress += ['tflite', 'task']` |
| 修改 | `gradle.properties` | 移除写死本机 D 盘路径的 `org.gradle.java.home` |
| 修改 | `build_apk.ps1` | 自动探测 `python`、动态传递 `-Dorg.gradle.java.home`、打包前自动跑 `check_js.py` 门禁，已修正 UTF-8 BOM |
| 修改 | `README.md` | 修正预设数量 29 → 59，补充暗盒/卷轴、片边边字、逼真齿孔、搜索、单格操作与整库备份说明 |
| 新增 | `ARCHITECTURE.md` | 完整功能与代码架构文档（已同步最新代码与 `BackupManager`） |

---

## 二、胶片真实感与暗盒视觉升级

### 1. 真实胶片视觉档案引擎（`FILM_PROFILES` + `filmProfile()`）
- 覆盖 `FILM_BRANDS` 全部 **59 款预设胶卷**，逐款对照网络实拍暗盒照片建立 1 对 1 视觉档案（柯达 13 款、富士 10 款、伊尔福 11 款、柯尼卡 6 款、爱克发 9 款、乐凯 4 款、其他 6 款）；用户自由输入的非预设胶卷走独立的古铜工作室暗盒外观（`tpl: 'custom'`），与官方预设自然区分。
- 按真实工艺自动区分 **4 种片基色调**与探出片头色（`leader`）：C-41 彩负（暖橙棕）、B&W 黑白（银灰炭）、E-6 反转片（深黑橄榄）、ECN-2 电影卷（烟棕）。
- 胶卷详情页 `.boxlabel` 子标题自动显示真实工艺标签（`COLOR · C-41` / `B&W MONO` / `SLIDE · E-6` / `CINE · ECN-2`）。

### 2. 现实 135 金属暗盒 & 120 中画幅卷轴模拟（`filmCanisterSVG()` & `drawCanisterCanvas()`）
- **11 套品牌专属实拍版式模板**：
  - **柯达**：`kodak-pro`（Portra 160/400/800 与 Ektar 黑身+竖排柯达黄 NOTES 框；Tri-X / T-Max 100 紫字 / T-Max 400 黑字 / T-Max P3200 黄灰分栏 NOTES）、`kodak-gold`（Gold 200 / ColorPlus 200 描边 / UltraMax 400 经典全黄竖排大字）、`kodak-proimg`（Pro Image 100 蓝字黄身、Ektachrome E100 钴蓝主体+黄条）。
  - **富士**：`fuji-split` / `fuji-xtra` / `fuji-c200`（标志性左侧白条 `36` + 底部绿底 `DX` + 右侧品牌横条/竖白块，完整区分 Pro 400H、Provia 100F/400X、Velvia 50/100、Acros II、Superia X-TRA 400、Superia Premium 400、C200、Eterna 500T）。
  - **伊尔福**：`ilford-vert`（标志性左侧色条 + 竖排大号品牌与型号色字，精确区分 HP5 绿、FP4 蓝、Pan F 橙、Delta 100/400/3200 条纹蓝/绿/紫、XP2 红橙、SFX 黑底品红、Ortho 深红、Pan 100 黑底黄、Pan 400 黑底玫红）。
  - **柯尼卡 / 爱克发 / 乐凯 / CineStill / Lomo / Kentmere / 国产 120**：Centuria 四色 ISO 标、VX 200/400 蓝底黑框橙/品红字、Vista 红身蓝/黄/绿标、CT Precisa、APX 银灰+红点、Ultra/RSX II、乐凯 SHD 与彩韵金红斜切、CineStill 800T 黑红 & 50D 黑蓝分屏、Lomo 黑底白条、Kentmere 蓝字红数、上海 GP3 与公元 ERA 120 卷轴。
- **物理细节与全场景覆盖**：金属渐变上下压盖、顶部传动轴芯、黑色植绒出片口、上部带真实双齿孔与片基色的弧形片头、圆柱 3D 高光阴影；120 卷轴含上下黑胶轮缘、品牌背纸与虚线白封纸条。应用于**底片列表、胶卷分组、详情页、胶卷仓库、热门预设选择 chip、总览预览与 Canvas 导出大图**，100% 纯离线渲染。

### 3. 逼真齿孔、120 无齿孔片边与对应型号边字
- **逼真 KS-1870 冲孔齿孔**：带外圈切口暗影、观片台透光乳白底与内缘微倒角（每格约 8 孔），覆盖长条底片、接触印相、单张边框与 Canvas 导出。
- **120 中画幅无齿孔**：`spec === '120'` 自动切换光滑无齿孔片边 + 经典 `◀ 1 ▶` 帧号箭头。
- **全场景对应型号片边边字**：长条底片、接触印相预览、Canvas 总览大图每条底片及单张「胶片边」水印边框均印有对应胶卷型号边字、批号与 DX 微码。

---

## 三、Bug 修复与边界隐患清理

1. **Android 返回键与侧滑手势修复**：`MainActivity.onBackPressed()` 回调 `window.__onBack()`，逐级消费「关闭 Sheet → 详情退回列表 → 退出 App」。
2. **器材照片缓存穿透与临时图清理**：`Bridge.setGearPhoto` 返回 `ver` 时间戳（`Native.gearUrl` 拼 `?t=` 穿透 `immutable` 缓存）并清理 `tmp/` 临时原图。
3. **JS 300ms 防抖切后台兜底**：`visibilitychange`/`pagehide` 触发 `flushSaveDoc()`，与 `MainActivity.onPause()` 形成闭环。
4. **孤儿文件与线程修复**：`Bridge.deletePhotos` 迁至后台 `io` 线程并清理空目录；新增 `Bridge.deleteGearPhoto` 清理删设备/换线稿后的残留 PNG；`editSave`/`rollDelete` 保留空文件夹；`PhotoStore.extensionOf` 补全 `jpe`/`jfif`。
5. **旋转预览一致性修复**：`borderPhoto` 联动 `photo.rot` + 手动 `photo.angle`，`.framebig` 90°/270° 旋转零裁切零溢出；备份恢复前取消挂起的 `_saveTimer`。
6. **文案与安全配置**：修正 `viewGear` 残留抠图文案；`setWebContentsDebuggingEnabled` 改为 `BuildConfig.DEBUG`。

---

## 四、新增产品功能

1. **整库本地 ZIP 备份与跨机恢复**（`BackupManager.java` + 设置页「备份与迁移」+ 浏览器 JSON 降级）。
2. **底片列表实时搜索**（`#filmSearch` 支持搜胶卷、机身、镜头、冲洗店、导入设备、文件夹、日期及全部拍摄地点）。
3. **单格观片增强（`sheetFrame`）**：上下格翻页、展示 EXIF `takenAt`、手动旋转 90°、删除单格照片。
4. **机身卸卷一键建档**（`sheetLoadDrop`「卸下并新建胶卷档案」自动带入机身、型号、规格、ISO、增感/画幅、单价与逐张拍摄日志）。

---

## 五、10 项高价值增强功能（最新迭代）

1. **机身拍片逐张日志 → 卸卷自动建档（`sheetLoadShot` + `loadDropArchive`）**：机身装卷面板新增「+1 记详情」，逐张记录地点、镜头、光圈、快门、日期与备忘；卸卷一键建档时自动将连续地点归并为 `segs` 分段，自动带入镜头、多日拍摄日期、增感/画幅/单价及每格曝光笔记（`frameMeta` 并在导入真图后自动合并）。
2. **暗房红笔圈选（`framePick` / `lbPick` / `greaseCircleSVG` / `drawGreaseCircleCanvas`）**：还原暗房红腊笔手绘圆圈，实时标注在长条底片、接触印相、单格详情与 Canvas 总览大图上；底片详情支持一键「只看红笔精选」筛选。
3. **单格曝光笔记（`frameNoteSave` / `getFrameMeta`）**：单格详情内联记录光圈、快门与一句话备忘，底片条右下角显示琥珀色记录点，支持搜索与边框印出。
4. **增感/减感（Push/Pull）与画幅标注（`PUSH_OPTS` / `FORMAT_OPTS` / `pushInfo`）**：编辑胶卷与装卷均可选 `-2 ~ +3` 档增减感（自动换算实际 EI 感光度，如 `PUSH +2 · EI 1600`）及画幅（`135 半格`、`XPan 24×65`、`6×4.5`、`6×6`、`6×7`、`6×9`），列表、详情、总览与边框同步展示。
5. **全屏观片台 Lightbox（`renderLightbox` + 触控手势）**：点击单格大图进入全屏观片台，支持左右滑动切帧、双击 `2.2×` 放大/双指捏合缩放与单指平移、暗房黑 / 5000K 暖白观片台背光一键切换、红笔圈选、旋转与返回键优先关闭。
6. **我的自定义胶卷预设（`sheetCustomPreset` + `CUSTOM_PRESETS`）**：支持为小众卷/电影分装卷自定义名称、规格、ISO、片基工艺与 8 套专属暗盒配色，持久化到 `doc.json`，并在「我的预设」栏与全局暗盒渲染中生效。
7. **3–6 格电影感底片长条拼图导出（`sheetStripExport` + `renderStripExport`）**：自由挑选 2–6 格（支持一键选红笔精选或前 4 格），切换横向/竖向长条，Canvas 导出带真实片基、KS-1870 齿孔、型号边字、红笔圈选与微型暗盒落款的高清长图。
8. **水印边框进阶与批量导出精选（`gallery` 画廊白 + `wmCanister` + `wmNote` + `exportPickedBordersToAlbum`）**：新增「画廊白」留白艺术边框；支持自由开关右下角微型真实暗盒印章与单格曝光参数；支持按当前样式一键批量导出整卷全部红笔精选照片。
9. **离线拍摄档案统计 & 年度暗盒墙海报（`sheetStats` + `renderStatsPoster`）**：按年份/全部统计卷数、格数、135/120 占比、总投入与均价、Top 5 最常拍胶卷（带真实暗盒与进度条）、Top 3 机身/冲扫店及 1–12 月柱状图；一键 Canvas 生成高清《年度胶片暗盒墙》海报保存至相册。
10. **胶卷仓库冰箱三分区、临期预警与成本记账（`STORE_WAYS` + `viewStock` + `filmCost`/`devCost`）**：存储方式扩展为「常温 / 冷藏 / 冷冻」并新增顶部 90 天内临期预警横幅与分区筛选 chip；库存与胶卷均支持可选单价/冲扫费记录，自动汇总仓库总价值与单卷投入。

---

## 六、收尾与验证结果

- [x] `python3 fix_bom.py build_apk.ps1`（`BOM=True`）
- [x] `python3 check_js.py prototype/film-archive-app.html`（122 `data-act` / 23 `Native` / 31 `icons` / 13 `bridge` 全部通过）
- [x] `node --check` 两段 `<script>` 语法校验通过
- [x] `python3 build_assets.py` 成功生成 `app/src/main/assets/index.html`（408.9 KB）
- [x] Headless Chrome 端到端全功能冒烟测试通过（0 runtime errors），并对冰箱筛选、红笔圈选、暖白观片台、画廊白+暗盒印章边框、底片长条拼图、自定义预设、统计看板逐屏完成视觉截图复核
- [x] `CHANGES_LOG.md` 已同步更新
