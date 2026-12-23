# 接线 MPS：地图/军图六类界面补帧（地表 / 图层图例 / 纪年 / 地球仪宿主 / 专题 / 画板）

## 概览

- 交付引用：`refs/heads/integ/MPS`；开工 `git rev-parse main` 实测锚定 `faf182a72fa7df4e6bbcccf96b21a3222d7388fd`（main HEAD 实测一致；任务线索基线 `f1d1702e4`，开工期间 main 已由并行接线推进到 `faf182a72`）。
- 父提交口径：`commit-tree -p faf182a72`，**唯一父**（不挂第二父、不做 merge commit）。
- 文件域（只碰快照测试源集 + 本回执，收口精确路径）：
  - 新增 `screenshot/src/test/java/io/legado/app/ci/screenshot/MapSurfacesSnapshotPartA.kt`
  - 本回执 `docs/研究/接线/接线-MPS.md`
- 判定口径（任务给定）：每类先 `git grep` 找现有实现，分「能拍 / 不能拍（缺注入缝）/ 不存在」；能拍就拍，缺缝补最小注入缝，不存在按规格新建。本批未新增 main 源 Composable，六类全部挂既有公开组件。
- 硬约束：3D 地形 mesh（`SandboxTerrainMesh` / `SandboxTerrainPass`，三角预算 HIGH 1458 / MID 722 / LOW 338）一个字节未改；本单只补帧与界面层。

## 一、六类逐条（名 / 现状 / 规格原文 / 实现 / 帧名）

### 1. 地表（绢帛底 + 等高线 + 墨线山脊）

- **现状判定**：能拍。`CrossingCampaignShell`（`ui/map/crossing/shell/CrossingShell.kt`）已织入 `MapSilkWeave.drawLightSilkBase()` 明绢程序化底纹、地形栅格墨线山脊（`drawInkRidge`）、石青水系与渡口金柱；MP 回执 B1/B2 已接。此前没有独立地表帧，既有沙盘帧与本帧同壳不同口径：本帧锁定「地表材质 + 水系 + 城寨落点」。
- **规格原文**：
  - R-V-087（`需求-视觉族.md:109`）：`` `map_terrain`：目录 `filesDir/user_skin/map_terrain/`；命名 `terrain_<层名>.png`（层名与地表七色同名，如 `terrain_forest.png`）；尺寸 512×512 平铺；格式 PNG；兜底 纯色地形 + 线框（用 `GlobeSpecSurface` 对应常量）；回归：切到 2D 视图，确认七类地表都上色、且暗态下不会把字压没。``
  - R-V-1268（`需求-视觉族.md:1409`）：`` 地表七色 ｜ 定值：`GlobeSpecSurface` FOREST/GRASS/SOIL/DESERT/SNOW/WATER/URBAN ｜ 溯源：切片-17:11–17 ``
  - R-S-432（`需求-切片族.md:459`）：`` 地形主色：深沉的绢帛底色（`#1C1A14` 偏暖黑），山顶受光面偏米褐（`#B8A88A`），谷底阴影面偏青灰（`#3A4048`） ``
  - R-S-436（`需求-切片族.md:463`）：`` 等高线：不显示线，只在地形较缓处有极淡的纹理叠加——像帛布本身的纹理，不是地图标记 ``
  - R-S-437（`需求-切片族.md:464`）：`` 颗粒噪点：画面整体覆盖一张 2px 的 noise overlay（CSS `background-image` 或 shader），模拟绢帛的织物纹理 ``
- **实现**：挂 `CrossingCampaignShell(controller = CampaignController.demo())`，种子控制器为内置四渡赤水战役；绢帛底 / 山脊 / 水系 / 渡口 / 城池 / 路线全部来自内置种子，帧内可见真实地理要素，不是空白绢底。
- **帧名**：`地表绢帛 山脊墨线与石青水系`。

### 2. 图层图例（水系 / 城池 / 路线 / 营寨 / 星象 / 等高线 + 势力色点）

- **现状判定**：不能独立拍（缺注入缝），随宿主帧同框可见。图例组件现有两处，均为壳内私有：`GlobeScreenHost.kt` 内 `LayerChipRow`（六类图层位）；`ReplayConsole.kt` 内 `PowerLegend`（己方 / 敌方 / 盟友 / 中立势力色点）。无独立公开图例面板 Composable。本批不新增 main 源面板（最小注入缝：宿主内既有图层位 + 势力图例已满足帧内可见；独立面板属后续切片）。
- **规格原文**：
  - R-V-1256（`需求-视觉族.md:1397`）：`` 图例条满宽、高 40dp，圆角 `CardTokens.cardRadius`，内边距 `sp_12`，距底 `sp_16`；图例项间距 `sp_12`。 ``
  - R-V-1258（`需求-视觉族.md:1399`）：`` 图例文字：`CardTokens.text11`／`CardTokens.cardPaper`（浮在地图上，用纸白 17.37:1 保证可读）。 ``
  - R-V-1261（`需求-视觉族.md:1402`）：`` 无可用图层：图例条保留底与边界，项区显示 `type_11` 一行文案位（`CardTokens.cardPaper`），不隐藏整条。 ``
  - R-V-1262（`需求-视觉族.md:1403`）：`` 图层贴图载入：图例项前绘 12dp 骨架圆（`CardTokens.skeletonShade`），项文字照常显示；地图本体以纯色地形兜底，不等贴图。 ``
  - R-V-1270（`需求-视觉族.md:1411`）：`` 图例底 ｜ 定值：`GlobeTokens.bgOverlay` ｜ 溯源：切片-03:261 ``
  - R-V-1271（`需求-视觉族.md:1412`）：`` 图例文字 ｜ 定值：`CardTokens.cardPaper`（深底 17.37:1） ｜ 溯源：06-暗态与深底 ``
- **实现**：挂 `GlobeScreenHost()` 默认宿主，六类图层位与势力色点图例在宿主面板同框入帧；不另起 Activity、不触平台服务。
- **帧名**：`图层图例 六类图层与势力色点`。

### 3. 纪年（时间轴 / 干支 / 诸侯对照）

- **现状判定**：能拍。`ChronoScreen` 公开可挂；既有快照帧只有 `chronoMissingRows`（世系缺失兜底态，`ScreensSnapshotPartA.kt:360`），没有种子世系行入帧的纪年帧。
- **规格原文**：
  - R-V-072（`需求-视觉族.md:91`）：`` 视觉 ｜ R-10 ｜ 场景：数字与年份（纪年、时间轴） ｜ 阈值：年份 4 位、月份 1–2 位 ｜ 溢出行为：年份永不换行、永不省略；「公元前」这类前缀允许缩为「前」并保留在年份同侧 ｜ 依据：年份被截断等于信息错，宁可不显示也不能显示错的年份。 ``
  - R-S-190（`需求-切片族.md:205`）：`` 纪年时间轴页材质：gradient mesh 暗底暖光渐变 ``
  - R-S-191（`需求-切片族.md:206`）：`` 纪年时间轴页动效：scroll snap 年份吸附切换、spring 年份数字金粉粒子重组 ``
  - R-S-192（`需求-切片族.md:207`）：`` 纪年时间轴页空间：particle field 金色粒子环 + 流动粒子数字 ``
  - R-S-193（`需求-切片族.md:208`）：`` 纪年时间轴页组件：Timeline 组件（政权行+年份节点+左右箭头） ``
  - R-V-1291（`需求-视觉族.md:1438`）：`` 中央纪年盘直径 = 屏宽 × 0.72，盘外留 `sp_32`；盘下干支行高 44dp，与盘间距 `sp_24`。 ``
  - R-C-084（`需求-契约族.md:101`）：`` C1 时空锚定+纪年；help/chrono/；切片-05；D2·D3；ContextAnchor / Chronology；C2·U5；已完成；v1 ``
- **实现**：种子 `ChronoViewState`（年干支「辛酉」+ 年份标签 + 两条诸侯在位对照行：周平王 四十九年 前 770–前 476、郑庄公 二十二年 前 743–前 701），`onShiftYear = {}`；不接 `Chronology` 装配、不读 assets、不触发年份翻页协程。
- **帧名**：`纪年时间轴 干支诸侯对照行`。

### 4. 地球仪宿主（三维地球宿主界面）

- **现状判定**：能拍。`GlobeScreenHost`（`ui/map/globe/host/GlobeScreenHost.kt`，契约 U13 / D17）公开可挂；此前快照目录无宿主帧（既有星图帧只挂 `SkyCanvasRenderer` / `SkyRenderView`，不挂宿主）。
- **规格原文**：
  - R-C-100（`需求-契约族.md:117`）：`` U13 3D 地球仪（已归档 D17）；ui/map/globe/；切片-17/18/19/20；—；球面几何/大圆寻路/LOD/势力/回放/离线兜底（纯 JVM 门面 GlobeController）；旧 GLES 包 ui/globe/ 已拆除；host/ 下 GlobeActivity + GlobeScreenHost + GlobeHostController + GlobeProjection 已接门面，MyInkFragment 入口已接线；地图页；已归档 D17；宿主本地已接，待云端编译/真机验收；GLES 底层渲染留后续切片；v1 ``
  - R-V-559（`需求-视觉族.md:624`）：`` #55 ｜ 外圈光晕 半径104 透明度0.08 ｜ 定值落点：D17 地球仪节定值 ｜ 件号：D17 ｜ 溯源：切片-19:17 ``
  - R-V-561（`需求-视觉族.md:626`）：`` #57 ｜ 球面深蓝 0x1B3A5C ｜ 定值落点：GlobeSpecSurface.OCEAN_DEEP ｜ 件号：D17,D18 ｜ 溯源：切片-19:31 ``
  - R-V-562（`需求-视觉族.md:627`）：`` #58 ｜ 浅海 0x3A7A8A ｜ 定值落点：GlobeSpecSurface.OCEAN_SHALLOW ｜ 件号：D17 ｜ 溯源：切片-19:33 ``
  - R-V-565（`需求-视觉族.md:630`）：`` #61 ｜ 地轴倾角 23.5° ｜ 定值落点：D17 地球仪节定值 ｜ 件号：D17 ｜ 溯源：切片-19:49 ``
  - R-V-566（`需求-视觉族.md:631`）：`` #62 ｜ 惯性滑行 0.8s ｜ 定值落点：D17 地球仪节定值 ｜ 件号：D17,D18,D19 ｜ 溯源：切片-19:61 ``
- **实现**：挂 `GlobeScreenHost()` 默认装配；宿主内定位缺失回落长安示意、星表缺件回落程序化散点，均走既有兜底链，不触发网络 / Room / 权限墙。
- **帧名**：`地球仪宿主 球面舆图装配`。

### 5. 专题（战役复盘 / 人物足迹专题）

- **现状判定**：能拍（D19 党史专题，内置名册种子）。`PartyTopicCard`（`ui/tool/party/PartyCard.kt`）公开可挂；`PartyTopicModel.resolve` + `PartyChishuiRoster.nodes()` 内置四渡赤水名册节点，不读数据包。D18 马克思侧 `MarxTopicData.load` 经 `DataAssets` 取 `appCtx`，Paparazzi 环境 `appCtx` 未初始化（既有夹具备注同口径），本批不挂马克思帧，留后续切片补注入缝。
- **规格原文**：
  - R-V-251（`需求-视觉族.md:294`）：`` D19 党史专题：双线时间轴 2.0x 下改为两条独立纵向轨，年份居左。 ``
  - R-C-107（`需求-契约族.md:124`）：`` D19 党史（仅四渡赤水反事实）；ui/tool/party/（新建）；N-008；D14 力导向 Canvas（core:ui）；百年双线时间轴 / 根据地逐年多边形 / 长征 17 段 / 关键会议 / 人物关系；**推演仅四渡赤水反事实**（A*+规则意图+兰彻斯特结算，结论显式标「非史实」），其余长征段只展示不反事实（F-25）；合规只用公开出版物+公版信息+标注出处；D21 党史卡片；已立项 🔴；组装：L1-C 专题组装；v1 ``
  - R-V-250（`需求-视觉族.md:293`，D18 对照留档）：`` D18 马克思专题：时间轴 2.0x 下改为单列纵向，节点标签两行；概念地图节点标签超 4 字截断（R-03）。 ``
  - R-C-106（`需求-契约族.md:123`，D18 对照留档）：`` D18 马克思；ui/tool/marx/（新建）；N-007；D14 力导向 Canvas（入 core:ui 共享层，只换数据不改渲染）；生平时间轴+著作年表 / 概念地图力导向 / 全球行迹 3D 地球三件套；公版著作 + CC0/CC BY-SA 标注，不用内部涉密数据；D21 马克思卡片；已立项 🔴；组装：L1-C 专题组装；v1 ``
- **实现**：`PartyTopicModel.resolve(CHISHUI_COUNTERFACTUAL, PartyChishuiRoster.nodes(), license = null)` → `PartyTopicCard`；名册节点（一渡…四渡）+ 时间线示意行入帧，`onNodeClick = {}`；反事实分支结论位 null（未推演，不按史实展示），与名册口径一致。
- **帧名**：`专题党史 四渡赤水节点卡`。

### 6. 画板（地图上画路线 / 标记的画板工具）

- **现状判定**：能拍。`InkSlateTopBar` / `InkSlateCanvas` / `InkSlateBottomBar`（`ui/components/inkslate/`，契约 U7）公开可挂；Activity 装配（`PaintActivity.kt:759-805`）未在快照层复用，本帧按同口径在测试装配内拼顶栏 + 画布 + 底栏。
- **规格原文**：
  - R-S-543（`需求-切片族.md:585`）：`` 保留：画笔 · 直线 · 箭头 · 矩形 · 圆 · 文字 · 橡皮 · 撤销/重做 · 图层（底图+墨迹两层）· PNG/SVG 导出 ``
  - R-S-545（`需求-切片族.md:587`）：`` 顶部一行：✏️画笔 📏直线 ➡️箭头 ⬜矩形 ⭕圆形 🔤文字 🧹橡皮 ``
  - R-S-546（`需求-切片族.md:588`）：`` 底部一行：六色圆点 · 线宽 · 撤销 · 重做 · 图层切换 · 导出分享 ``
  - R-S-548（`需求-切片族.md:590`）：`` 颜色预设：朱砂 · 墨灰 · 花青 · 藤黄 · 暖金 · 石青 ``
  - R-V-1455（`需求-视觉族.md:1626`）：`` 未落笔：只绘纸面 + 极淡的十字基准线（`CardTokens.cloudGray` @15%，线宽 1dp，长 24dp），四角各一组；中央不写文案、不放插画（画板空态即白纸，这是画板本身的语义）。 ``
  - R-C-095（`需求-契约族.md:112`）：`` U7 画板 InkSlate；ui/components/inkslate/ + ui/main/PaintActivity.kt；切片-12；—；画板（整页 Compose 自绘，WebView/Excalidraw 与 `assets/www` 整包已删；新增原生位图渲染 `InkSlateBitmap`，PNG/SVG 导出链路待真机验）；阅读批注；已提交 `bd0cd36`（未验收）；v2 ``
- **实现**：种子 `InkSlateState`（朱砂画笔一条四点样条、暖金箭头一条首末两点），顶栏七工具位、底栏六色 / 线宽 / 撤销重做 / 图层 / 导出位；`onState = {}`，所有动作回调空挂；底图位 `baseAvailable = false`，图层位降级不可用（自由画板口径，不留伪可点）。
- **帧名**：`画板 InkSlate 工具位六色底栏与笔迹`。

## 二、二阶影响评估

- **帧文件作用面**：新件只在 `screenshot/` 测试源集，不进主 APK 运行路径；不新增 main 源 Composable，不改既有组件签名 / 状态模型。
- **宿主帧兜底链**：`GlobeScreenHost` 两帧（图例 / 宿主）在 Paparazzi 下走既有占位兜底——星表缺件回落程序化散点、定位缺失回落长安示意、`DataAssets` 缺件返 null 不抛；不触发网络 IO、Room DAO 或权限申请。`appDb` 取用全程 `runCatching` 包裹，取库失败回落 null。
- **画板种子笔迹**：只经模型层不可变状态构造，不改 `InkSlateGeometry` 几何单源、不改画布手势 / 抽稀 / 压感链路；种子色值全部走 `InkDerivedColors.resolvedColor` 六色预设，不内联裸 hex。
- **纪年种子行**：泛称世系（周平王 / 郑庄公），不命中人物语料种子；不接 `Chronology.ensureLoaded`，不读 assets 与 SP；相邻年兜底按既有 `getOrElse` 回落当前态。
- **专题名册**：节点事实位取内置名册（与包内 `assets/topics/cpc/chishui_phases.json` 同口径），反事实分支结论位保持 null；不写死推演结果，不按史实展示未结论分支。
- **共用宿主的连带面**：图例帧与宿主帧共用同一 `GlobeScreenHost` 装配；后续宿主槽位回调（`onOpenSky` / `onOpenReplay` 等）若改签名，两处需同步。本批回调全空，未挂跳转。
- **未触碰面**：`SandboxTerrainMesh` / `SandboxTerrainPass` / 三角预算 / 高程采样链一字未动；既有沙盘 / 关系图 / 复盘宿主 / 星图渲染器帧未改。
- **留档风险（后续切片）**：D18 马克思专题帧未出；后续要挂 `MarxTopicData.load`，需先在快照夹具补 `appCtx` 初始化缝，或改直读 `paprazzi.context.assets` 注入缝。独立图例面板（S08 图层面板 280dp）目前仍是宿主内私有组合，未抽公开组件。

## 三、纪律自证

- 未跑 `gradle` / `gradlew` / `javac` / `kotlinc`；编译只走云端 CI。
- 未 `checkout` / `worktree` / `merge` / `reset`；未 `rm` 跟踪文件；临时索引按单树口径重建（`GIT_INDEX_FILE=docs/研究/接线/工作区/idx-MPS`）。
- 未动 `refs/heads/main`，未 `push`；提交只挂 main 一个父。
- 未改 `verify.yml` / `build.gradle` / 资源文件；未删测试、未加 `@Ignore`。
- 未碰 3D 地形 mesh / pass 与高程采样链；未裹挟其他接线 WIP，本提交只收录本件清单内 2 条路径。
