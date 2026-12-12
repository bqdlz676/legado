# 接线 RD：阅读页 Paparazzi 帧攻克 · 注入缝分析 · 纯数据预览入口 · 规格对照

## 概览

- 开工锚定：`git rev-parse main` 首测 = `5420f2fe306ca4a1eb6b85bd6b770f870d27a2c0`（父提交锚点 `38ebdf7ca` 已在 main 历史中，祖先关系实测通过）；组装期间 main 并发推进至 `d26b2a3f21c631836c1e7f25ceb9309818dca951`（= `integ/D2` 头），RD 提交父提交即该当前 main；本批路径与 D2/D3 弹窗批次不相交，差异面已按单树口径复核。
- 交付引用：`refs/heads/integ/RD`（父提交 `d26b2a3f21c631836c1e7f25ceb9309818dca951`，单父；提交哈希以 `update-ref` 结果为准）；本批无既有 theirs 引用，按 F3 口径单树单父提交（`commit-tree -p <main>`，只给一个父）。建树后 main 再推进至 `82e76034a`（SR 搜索浮层批次），本批四条路径与其不相交，RD 父提交保留建树时锚点 `d26b2a3f`。
- 收口对象：
  - `screenshot/src/test/java/io/legado/app/ci/screenshot/ReaderPreviewFixtures.kt`（阅读页预览纯数据模型 + 样例章节 / 目录夹具）
  - `screenshot/src/test/java/io/legado/app/ci/screenshot/ReaderPreviewSurface.kt`（正文页 / 目录态纯 Compose 预览组合体，only-for-preview）
  - `screenshot/src/test/java/io/legado/app/ci/screenshot/ReaderSnapshotPartA.kt`（三类帧：正文页 / 菜单唤起态 / 目录态）
  - `docs/研究/接线/接线-RD.md`（本回执）
- 结论先行：
  - 引擎页对象 `TextPage` 在 Paparazzi 单测环境**仍不可直接构造出帧**：构造默认值取 `appCtx.getString`，几何 / 画笔挂在全局 `ChapterProvider`，正文绘制绑 `Canvas` / `StaticLayout` / `CanvasRecorder`（RenderNode 录制）。本批**未改动** `page/provider/*`、`page/entities/*`、`page/api/*`、`page/delegate/*`、`vertical/*` 任何一行。
  - 三类可视帧经「纯数据预览镜像」出帧：正文页（页眉章名 / 书名、头部时间电量、正文标题 + 段落、尾部章序 / 页码 / 进度）、菜单唤起态（磨砂遮罩 + 底部工具条 + 更多半屏条目）、目录态（条目列 + 当前章标记）。底栏与更多菜单复用生产侧既有 Compose 件；正文与目录行是测试侧 Compose 镜像，运行时不接线。
  - 引擎自绘正文（竖排列布局、逐列命中、翻角掀影、骨架光带）本批不入帧，缺口与可执行改造方案见第三节台账。

## 一、注入缝分析（逐个依赖点：可注入 / 不可注入 / 理由）

判定口径：构造期碰 `Context / Resources / SP / 文件 / 单例` 记为「可注入候选」（把取值换成入参即可在 JVM 构造）；绘制期碰真 `Canvas / StaticLayout 度量 / RenderNode 录制 / assets 字典` 记为「Paparazzi 天然不支持」；排版算法（分章、分页、行高、断行）一律不动，只登记缝位不改函数。

### 1.1 `page/entities/TextPage.kt`（冻结包，本批零改动）

- L35 `text: String = appCtx.getString(R.string.data_loading)` —— 构造期 `appCtx` / Resources。**可注入**：构造形参补一个 `loadingText: String? = null`，缺省回落原默认串即可；属文案槽，不碰分页算法。当前未落地：`entities` 包在规格 362 行冻结面内，留作后续批次可选缝。
- L36 `title: String = appCtx.getString(R.string.data_loading)` —— 同上，**可注入**（标题文案槽）。
- L49 `recordPadding = maxOf(21, 10.dpToPx())` —— companion 类初始化期读密度（`appCtx` Resources）。**可注入**：改纯数值常量或由入参带密度；当前未落地。
- L63 `canvasRecorder = CanvasRecorderFactory.create(true)` —— 构造期平台录制器。**不可注入**：Api29 实现走 `RenderNode`，Paparazzi layoutlib 无硬件加速录制链路；预览路径绕过 recorder，纯 Compose 自绘。
- L65 `paddingTop = ChapterProvider.paddingTop` —— 构造期读全局 provider 几何。**可注入**：几何参数由宿主显式灌入；provider 字段槽位已存在，预览不复用该全局对象。
- L105–158 `upLinesPosition()` —— 读 `ReadBookConfig.textBottomJustify`（SP），几何回摆走 `ChapterProvider`。配置读取**可注入**（配置对象入参）；函数本体是排版几何，**一行不改**。
- L164–208 `format()` —— `StaticLayout` 断行 / 基线度量 + `ChapterProvider` 可视区 + `contentPaint`。**不可注入（绘制 / 度量层）**：layoutlib 下中文字形与未注入字体的度量不可信；这是引擎排版链路本身，冻结不动。
- L313–327 `draw(view, canvas, relativeOffset)` —— `Canvas` 平移 + recorder 上屏。**不可注入**：真 Canvas 硬件加速绘制。
- L345–364 `drawPage()` —— `canvas.quickReject`、`line.draw(view, this)`。**不可注入**：View 自绘链路。
- L370–380 `recordIfCompleted()` —— recorder 尺寸 + `drawPage`。**不可注入**：同 recorder。

### 1.2 `page/entities/TextLine.kt`（冻结包，本批零改动）

- L117–119 颜色取 `ReadBookConfig.titleNumberTextColor / titleTextColor / textColor`（SP）—— **可注入**：颜色槽由配置入参带；本批未落地。
- L134 `canvasRecorder = CanvasRecorderFactory.create()` —— **不可注入**，同 TextPage recorder。
- L241 起 `draw(view, canvas)` / `fastDrawTextLine` / `drawUnderline` —— Canvas 绘制、下划线 `dpToPx`、`AppConfig.isEInkMode`、`ReadBookConfig.underline*`。绘制层**不可注入**；SP 槽位理论上**可注入**；绘制函数本体冻结。
- 列（`TextColumn` / 图片列）的字形与图片度量同属绘制层，**不可注入**。

### 1.3 `page/entities/TextChapter.kt`（冻结包，本批零改动）

- 构造即携带 `BookChapter`（Room 实体）、`ReplaceRule` 列表、`CoroutineScope` 与 `TextChapterLayout`。Room 实体与协程作用域属**构造期可注入**（数据对象入参），但章节装配是排版链路入口，冻结不动。
- 分页列表 `textPages`、`getPage` / `getPageByReadPos` / `lastPage` 等页序函数是分页算法本体，**零改动**。

### 1.4 `page/provider/ChapterProvider.kt`（冻结包，本批零改动）

- L190–199 四枚全局 `TextPaint`（title / titleNumber / content / review）—— 平台画笔对象；**不可注入**到 JVM 纯算，但画笔参数（字号 / 字色 / 字距）**可注入**为纯数据排版参数。
- L282–322 `upStyle()` —— 读 `ReadBookConfig.textFont / textSize / lineSpacingExtra / paragraphSpacing / paragraphIndent / letterSpacing` 与 `AppConfig.isNightTheme`；`spToPx / dpToPx` 走密度；`StaticLayout.getDesiredWidth` 量缩进。配置读取与密度换算**可注入**；度量调用挂在引擎排版链上，冻结。
- L609–642 `getTypeface()` —— `contentResolver.openFileDescriptor` / `Typeface.createFromFile` 打开字体文件。**不可注入**：文件 / resolved 路径在单测环境无来源。
- L763 `appCtx.isPad` —— 设备形态读取，**可注入**为布尔入参。
- 行高 / 列宽 / 标点挤压 / 悬挂缩进等 provider 计算函数（`lineSpacingFor`、`HangingLineWidth`、`PunctuationCompress`、`ZhLayout` 等）属排版算法本体，**零改动**。

### 1.5 `page/ContentTextView.kt`（引擎自绘 View，本批零改动）

- L74 `View(context, attrs)` —— View 子类构造，**不可注入**到无 Activity 上下文的纯 JVM 帧；Paparazzi 可挂 AndroidView 壳，但内部自绘仍走 layoutlib Canvas。
- L78 / L85 / L154–155 构造期 `Paint`、`AppConfig.textSelectAble`、`AppConfig.useAntiAlias` —— SP 槽位**可注入**；Paint 对象**不可注入**。
- L185 起 `onDraw(canvas)` 全链路 —— **不可注入**：真 Canvas 自绘。
- L1447 `BubbleView`（内部 View）、L1570 `StaticLayout.Builder`、L1906–1940 `assets.open("char_pinyin.txt" / "char_dict.txt")` —— **不可注入**：assets 字典与 View 内部布局。

### 1.6 `page/provider/TextPageFactory.kt`（冻结包，本批零改动）

- L12 `appCtx.getString(R.string.keep_swipe_tip)` —— **可注入**：文案入参。
- L15 `ReadBook.msg` —— 单例状态，**可注入**为消息文本入参。
- L90–169 `curPage / nextPage / prevPage / nextPlusPage` —— 经 `ReadBook` 单例取章 / 页，再 `TextPage(...).format()`；单例读取**可注入**（数据源接口入参，`DataSource` 抽象已存在），`format()` 排版链冻结。

### 1.7 Compose 壳层（`ui/book/read/ink/`，本批仅读不改成生产路径）

- `InkReaderShell` —— `engineView: View` 入参、`ReadBook.curTextChapter / book / durPageIndex` 现读、`D20PrefKeys` 读偏好键、`HostSignals.readerTurn`、`InkPaceBridge` 语速桥。View 与单例耦合深，**整体不可直接拍**；纯 Compose 子件（栏 / 条目）可摘出灌入数据。
- `InkReadTopBar` —— `ReadBook` 单例 + `AppConfig` + `alert` 对话框 + `startActivity<WebViewActivity>`。**不可直接拍**；章名 / 地址槽位**可注入**为字符串入参（本批预览镜像按此口径自绘顶栏行）。
- `InkTipBar`（头 / 尾提示行）—— `ReadBook` + `ReadTipConfig` 模板 + `context.sysBattery` + 半分钟时钟节拍。**不可直接拍**；六槽位文案**可注入**为三对字符串入参。
- `InkBottomBar` —— `LocalContext` 注册 SP 监听、`InkSoundPool.bindModeStore`、`SfxModeToast.show`。组合主体可拍（既有 `CatalogCardsSnapshotTest.inkBottomBar` 已出帧为证）；音效 / SP 副作用在预览帧容忍，回调全空。
- `InkTextPageSurface` —— `AndroidView(ContentTextView)` + `ChapterProvider` 四向 padding + `host.currentTextPage()`。**不可直接拍**：AndroidView 内引擎页不可构造；空态文案层（`InkEmptyStates.hintFor`）是纯逻辑，可单测。
- `InkMoreMenuSheet` —— 仅 `visible` + 五个回调，复用 `InkHalfSheet`；**可直接拍**（既有 `SheetsPagesSnapshotPartA` 已出帧为证）。

### 1.8 缝位汇总（可注入 vs 天然不支持）

- 可注入（换入参即可在 JVM 构造，后续批次按需落地，本批未动冻结包）：各类 `appCtx.getString` 文案槽、`ReadBookConfig / AppConfig` 配置读数、`ReadBook.msg` 单例消息、设备形态布尔、顶栏 / 提示行槽位文案、`DataSource` 数据源接口。
- Paparazzi 天然不支持：真 Canvas 自绘、`RenderNode / Picture` recorder 录制、`StaticLayout` 中文字形度量、字体文件 / assets 字典打开、View 子类 `onDraw` 链路、Room 实体装配。
- 冻结不动：分章、分页、行高计算、断行、标点挤压、悬挂缩进、竖排列宽等全部排版算法与 `vertical/*` 公开签名。

## 二、预览入口设计

### 2.1 形态：测试侧纯数据入口，only-for-preview，不进运行时

- 入口三件全部落在 `screenshot/src/test/java/io/legado/app/ci/screenshot/`，不进 `:app` 主源、不参与运行时装配；生产正文上屏仍是 `ContentTextView` + 引擎页对象链路，**没有为可拍改出第二轨生产路径**。
- 形参只收纯数据：章节文本行、章名 / 书名 / 槽位文案、进度浮点、目录条目；回调为空 lambda。无 `Context / View / ViewModel / SP / Room / Bitmap / File / Uri` 持有。
- 色值取组件单源 `ComponentPalette`（经 `CardTokens` 转发），字阶 / 圆角 / 间距取 `CardTokens`；预览组合体不写裸 hex。

### 2.2 数据模型（`ReaderPreviewFixtures.kt`）

- `PreviewBodyLine(text, isTitle, indent)`：一行正文 / 标题，段首缩进标记。
- `ReaderPreviewPage(bookTitle, chapterTitle, headerLeft/Middle/Right, footerLeft/Middle/Right, progress, lines)`：页眉 / 页脚 / 电量 / 进度槽位全由调用方灌字符串。
- `ReaderPreviewTocEntry(title, index, isCurrent)`：目录条目 + 当前章标记。
- 夹具：正文样例取《左传·庄公十年》曹刿论战节选；目录条目经生产纯逻辑 `InkTocBuilder.build / currentIndex` 消歧与定位，再转预览模型——目录的同名消歧 / 当前章口径复用生产件，不另造规则。

### 2.3 组合体（`ReaderPreviewSurface.kt`）

- `ReaderPreviewBody(page)`：纸底 + 页眉行（章名 15sp 墨色 / 书名 10sp 次阶）+ 头部提示行 + 正文列（标题 `text18` SemiBold、正文 `text16`、行距 1.8 倍字高、段首两字全角缩进、段距 12dp / 标题距 24dp）+ 尾部提示行 + 收口金线。
- `ReaderPreviewCatalog(entries)`：「目录」标题 + 条目列；序号 `composeNumberFamily` 12sp（当前章暖金，其余云灰），题名 15sp（当前章朱砂，其余墨色）。
- 本件不引用 `TextPage / ChapterProvider / TextChapterLayout`，不分章分页不算断行；行宽 / 行高是规格字阶的组合层近似，仅供观感帧比对，不回写生产排版口径。

### 2.4 三类帧（`ReaderSnapshotPartA.kt`）

- `readerBodyPage()`：正文页。页眉章名 / 书名可见，头部左书名 / 中时间 `21:30` / 右电量 `78%`，尾部左章序 / 中页码 / 右进度 `35%`，正文标题 + 五段文字。
- `readerMenuOverlay()`：菜单唤起态。底栏 `InkBottomBar(visible = true, progress = 0.35f)` 在下；`InkMoreMenuSheet(visible = true)` 在上，磨砂遮罩由其复用的 `InkHalfSheet` 遮罩层承担；条目「内容编辑 / 正文样式 / 加书签 / 分享书摘」，回调全空。
- `readerCatalog()`：目录态。八条《左传》章节条目，第三条（庄公十年）为当前章，暖金序号 + 朱砂题名。

## 三、出帧结果与缺口台账

### 3.1 已出帧（待云端 CI Paparazzi record/verify 落基线）

- 正文页帧：`readerBodyPage`——文字、页眉、页脚、电量、进度槽位齐全。
- 菜单唤起态帧：`readerMenuOverlay`——磨砂遮罩 + 底部工具条 + 更多菜单条目。
- 目录态帧：`readerCatalog`——条目列 + 当前章标记。

### 3.2 缺口台账（卡在哪一层 / 可执行改造方案）

- 缺口 G1：引擎自绘正文帧拍不出。卡点：`TextPage` 构造默认值 `appCtx.getString`（TextPage.kt L35–36），`ChapterProvider` 全局画笔 / 几何未在单测初始化，`ContentTextView.onDraw` 走真 Canvas，`CanvasRecorder` Api29 走 RenderNode。改造方案（后续批次，不碰排版函数）：① `TextPage` 构造补可选文案形参 `loadingText: String?`，默认回落原 `appCtx` 兜底串；② `ChapterProvider` 增加纯数据 `previewConfigure(geometry, paints)` 入口，与 `upStyle` 同口径灌字号 / 边距 / 行距，不复制断行算法；③ 字体 / 度量槽位在 layoutlib 注入子集字体后再挂 AndroidView 引擎帧；recorder 链在预览态短路为直接 Canvas 绘制。
- 缺口 G2：竖排列布局 / 注音小字列 / 竖排标题未出帧。卡点：`vertical/*` 引擎自绘 View 与列宽参数（列宽 0.82、左 18% 注音槽）未进 Compose 镜像。改造方案：预览镜像补竖排列排版的纯数据行列模型，或待 G1 引擎帧链路打通后直接截引擎竖排页。
- 缺口 G3：目录生产壳仍是旧 `TocActivity / ChapterListFragment / ChapterListAdapter`（Room `BookChapter` + `TocListItem`），无 Compose 目录宿主；本批 `ReaderPreviewCatalog` 是镜像。改造方案：以 `InkTocBuilder` 输出为数据源，接一个 Compose `InkTocSheet`（条目行复用本批镜像形态），宿主 Activity 切换后退役 Fragment / Adapter。
- 缺口 G4：空章 / 排版失败 / 无书 / 无章四态只有纯文案（`InkEmptyStates`），未出空态帧；骨架屏（9 行 / 8 行等高条 + 光带）阅读页侧未实现（`read/ink` 内零 `skeletonShade` 引用）。改造方案：预览镜像补空态行（`type_14` 文案 + `type_12` 说明）；骨架条组件复用 `InkProgress` / 卡片骨架口径后接入阅读首屏。
- 缺口 G5：夜读墨黑 / 青灯石青 / 宣纸旧黄三套预设未出帧；本批正文 / 目录帧仅默认绢帛暖白。改造方案：帧参数化遍历 `D20ThemePresets.ALL`，经 `CompositionLocalProvider(LocalD20Palette provides ...)` 灌色板。
- 缺口 G6：对照阅读选择器、人物足迹、竖排 PDF 导出、生字本 4×3、字体设置实时预览等规格条目无对应实现（详见第四节对照）；不属本批帧攻克范围，登记回产品 / 后续批次。

## 四、规格对照（对照 `docs/研究/视觉验收/视觉验收清单.tsv` 阅读相关行）

判定档：**已符合**（代码 / 帧口径对齐规格）、**部分符合**（机制或槽位在，度量 / 取色 / 帧未对齐或未验证）、**不符合**（现状与规格有明确差距）、**缺实现**（无对应代码）、**规格未覆盖**（本批帧范围外 / 归其他批次或机械脚本核查）。

### 4.1 D20 横排阅读（TSV 232–242，落点 `page/entities/TextPage.kt`）

- 232 左右边距 `sp_16`、上下留白 `sp_24`、段距 `sp_12`：**部分符合**。预览镜像横距 16dp、段距 12dp；引擎真实边距由 `ChapterProvider` 几何 + `ReadBookConfig` 驱动，未出引擎帧复核。
- 233 首行缩进 2 字宽、按字号量算不写死 dp：**不符合（预览层）**。预览用两个全角空格近似，未按当前字号量字宽；引擎侧 `paragraphIndent` + `StaticLayout.getDesiredWidth` 机制在，但冻结未帧验。
- 234 行距 1.8 倍字高、字距 0.02em：**部分符合**。预览行距 1.8；字距未设。引擎 `lineSpacingExtra / letterSpacing` 配置槽在，默认值待对齐（见 374）。
- 235 章节标题 `text18`／`ink`，单行，上下各 `sp_24`：**已符合（预览层）**。预览标题行 `text18` SemiBold 墨色、上下 24dp。
- 236 顶栏书名 `text14`／`TEXT_SECONDARY`：**不符合**。生产 `InkReadTopBar` 右槽是源地址 10sp 次阶色，书名在尾提示行；槽位与字阶均与规格有差。
- 237 章内无正文：保留标题位 + 居中 `type_14` 文案 + `type_12` 说明 + 进度 0 位，不留白屏：**缺帧**。`InkEmptyStates` 四态文案纯逻辑在，预览未出空章帧。
- 238 首屏骨架 9 行等高条 + 光带周期：**缺实现**。阅读页侧无骨架条 / 光带代码。
- 239 正文色 `CardTokens.ink`（16.22:1）：**部分符合**。预览正文取 `CardTokens.ink`；引擎正文色取 `ReadBookConfig.textColor`，未做令牌收口。
- 240 辅助文字 `TEXT_SECONDARY`（7.09:1）：**不符合**。预览提示行取 `cloudGray`（`TEXT_TERTIARY` #9B9687），档位偏高一级。
- 241 进度条槽底 `GlobeTokens.colorDivider`：**不符合**。`InkBottomBar.ProgressTrack` 轨道走金线 50% 透明，未走 divider 槽底色。
- 242 纯黑底白字 21:1 反纸主题：**规格未覆盖**。`D20ThemePresets.NIGHT_INK_BLACK` 预设存在，本批未出夜档帧（G5）。

### 4.2 U5 阅读页（TSV 362–395）

- 362 只保留 Legado 排版引擎，`page/provider/*`、`page/entities/*`、`page/api/*`、`page/delegate/*` 一行不动：**已符合**。本批差异面仅测试源 + 回执，冻结目录零改动（见第五节证明）。
- 363 输出竖排 PDF：**缺实现**。
- 364 每章首页一个竖排章标题：**规格未覆盖**。竖排引擎链路在 `vertical/*`，未出帧复核。
- 365 正文竖排、字义横排小字注右侧：**规格未覆盖**。注音列未入帧（G2）。
- 366 全屏竖排长卷数据屏（大号数字 + 一句话点评）：**缺实现**。属阅读统计 / 点评屏，非阅读页本体。
- 367 4×3 生字本 + 最近 5 个生字竖排：**缺实现**。
- 368 「阅读字体」三选项 + 《左传》竖排实时预览：**缺实现**。
- 369 对照阅读顶部选择器（史记 / 国语 / 公羊 / 谷梁）：**规格未覆盖**。`ParallelReadingActivity / Panel` 入口件存在，本批未出帧。
- 370 人物足迹「全部地名」按钮 + 竖排列表飞位置：**缺实现**。
- 371 发现页：战役横滑卡 / 典籍竖排栅格 / 典故专题通栏：**缺实现**（规格自述未做）。
- 372 设置页：竖排标题行 + 分组：**缺实现**（规格自述未做）。
- 373 竖排列宽 = 屏宽 × 0.82，左 18% 注音 / 批注：**规格未覆盖**。参数在 vertical 引擎，未帧验（G2）。
- 374 字号 18sp、行距 = 字号 ×1.8、列距 = 字号 ×2.5：**不符合**。`ReadBookConfig` 默认 `textSize=20`、`lineSpacingExtra=12`、`letterSpacing=0.1`，与规格 18sp / 1.8 / 0.02em 口径不一致；配置值对齐另立批次，本批不改配置默认。
- 375 正文 Noto Serif SC，注音小字无衬线 10sp：**部分符合**。`InkFonts` 五族槽位在（composeFamily / composeSansFamily / composeTitleFamily / composeNumberFamily / composeMonoFamily），字体 swap 子集未帧验。
- 376 章节标题右侧竖排、比正文大 2sp 加粗、间距 24dp：**规格未覆盖**。竖排标题未入帧。
- 377 翻角真实物理阴影：**部分符合**。`InkTokens.PEEL_SHADOW_ALPHA / PEEL_CORNER_FRACTION` 与 `PeelSpring` 参数在，翻角帧未出。
- 378 字阶只用 type 组六档，更小字号走 font 组例外登记：**部分符合**。预览目录行 15sp 为直写特例，已在代码注释登记；应收口进例外登记表。
- 379 字族按角色绑定 font 组五枚，同一语义只用一枚：**部分符合**。`InkFonts` 五族槽位在；正文 / 标题 / 注音 / 数字 / 等宽的全书绑定待核查。
- 380 截断 / 缩放 / 混排 / 标点挤压 / 竖排标点规则表：**规格未覆盖**。归 `check-visual-text.py` 机械核查，非本批帧范围。
- 381 页边距 `sp_16`、段距 `sp_24`、页脚留白 `sp_32`：**部分符合**。预览横距 16dp；竖排段距 / 页脚留白未帧验。
- 382 正文行距 1.8 倍、字距 0.02em：**部分符合**。同 234。
- 383 竖排为默认版式，横排见 D20；分页算法不定义（归 V1）：**规格未覆盖**。默认版式走向未在本批核查。
- 384 正文 `type_16`、`CardTokens.ink`、Noto Serif SC：**部分符合**。预览正文 text16 + ink；引擎默认字号 20（见 374）。
- 385 章节标题 `text18`、思源宋体 SemiBold：**已符合（预览层）**。
- 386 注音小字 `text10`、Noto Sans SC Light：**规格未覆盖**。注音列未入帧。
- 387 骨架 8 行等高条、条间 `sp_12`、条宽 100/92/96/88 循环：**缺实现**。
- 388 骨架光带透明度 / 周期：**缺实现**。
- 389 加载态不遮挡页眉书名位：**规格未覆盖**。未出加载态帧。
- 390 页面底色 `CardTokens.cardPaper`：**已符合（预览层）**。预览纸底取 `CardTokens.cardPaper`。
- 391 正文色 `CardTokens.ink`：**部分符合**。同 239。
- 392 副文色 `TEXT_SECONDARY`（#5C4F3A）：**不符合**。预览取 tertiary，同 240。
- 393 分隔线 `GlobeTokens.colorDivider`：**不符合**。预览收口金线走暖金 50% 透明，未走 divider。
- 394 / 395 文本规则（书名双行上限、字号 1.3x 行 / 列兜底）：**规格未覆盖**。机械规则核查项。

### 4.3 基线令牌行（TSV 38–85、156–163 等映射 `InkTokens.kt`）

- 色值 / 字阶 / 圆角 / 弹簧令牌在 `ComponentPalette` 单源与 `CardTokens` / `InkTokens` 转发层已登记；`InkTokens` 仍是阅读页 Compose 侧副本，TODO(D23) 收口为转发单源后删副本。本批不重复逐行判定，随组件基线批次验收。

## 五、排版算法零改动证明

- 本批新增 / 修改文件清单（差异面）：
  - `screenshot/src/test/java/io/legado/app/ci/screenshot/ReaderPreviewFixtures.kt`（新增，测试源）
  - `screenshot/src/test/java/io/legado/app/ci/screenshot/ReaderPreviewSurface.kt`（新增，测试源）
  - `screenshot/src/test/java/io/legado/app/ci/screenshot/ReaderSnapshotPartA.kt`（新增，测试源）
  - `docs/研究/接线/接线-RD.md`（新增，回执）
- 冻结目录零触碰：`app/src/main/java/io/legado/app/ui/book/read/page/provider/`、`.../page/entities/`、`.../page/api/`、`.../page/delegate/`、`app/src/main/java/io/legado/app/ui/book/read/vertical/` 在本批 diff 面内**无任何文件**。
- 分页 / 断行函数未被引用或改写：预览组合体不 import `TextPage` / `TextChapter` / `TextChapterLayout` / `ChapterProvider` / `VerticalPaginator`；目录消歧复用的 `InkTocBuilder` 是纯逻辑目录工具，不碰排版。
- 主源 `:app` 零改动：本批未编辑任何 `app/src/main` 文件；构造缝位（1.1–1.6）只登记未落地，避免在冻结包内动刀。

## 六、纪律自证

- 未跑 `gradlew / gradle / javac / kotlinc`，编译只走云端 CI；本批代码签名逐项对齐主源既有公开接口，未本地编译验证。
- 未 `checkout / worktree / merge / reset`；`rm -f` 仅按口径清理临时索引文件 `idx-RD` 与其 lock。
- 未动 `refs/heads/main`，未 `push`；`integ/RD` 由 `commit-tree` 单父提交后 `update-ref` 建立。
- 未改任何测试断言值、未加 `@Ignore`、未删既有测试；新增三帧均为独立测试方法，不修改既有快照基线文件。
- 未改 `build.gradle` / `settings.gradle` / 清单；测试依赖沿用 `:screenshot` 既有 Compose / Paparazzi 配置。
- 排版引擎（Legado 唯一保留件）一行未改；所有平台缝位只做分析登记，预览路径绕行不双轨。
- 并行批次遗留的其他未跟踪截图测试件（Dialog/ListItems/Screens/Sheets 等）未纳入本批索引，`update-index` 只显式添加上述四件路径。
