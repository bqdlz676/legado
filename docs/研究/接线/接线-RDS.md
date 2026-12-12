# 接线回执 · RDS（阅读器缺失五类界面帧补齐）

## 1. 本线任务与父提交

- 任务：补齐阅读器缺失的 5 类界面帧——气泡、横排、统计、名物卡、分享卡；每类至少一帧，多状态各自一帧；帧内必须有真实文字 / 真实颜色 / 真实几何，不许白框。
- 父提交：`main` 实测 `0acdb5746fc86f519330008f8d5fe523a0cc4149`（`git rev-parse main`；任务时点记录的 `f1d1702e4`、接线途中观测到的 `faf182a72` 均为其祖先，接线以实测 HEAD 为准）。
- 出帧模块：`:screenshot` Paparazzi 测试集；帧 PNG 待 CI `recordPaparazziDebug` 落盘，本线不本地编译、不本地渲染。
- 新增文件两件：
  - `screenshot/src/test/java/io/legado/app/ci/screenshot/ReaderSurfacesSnapshotPartA.kt`
  - `docs/研究/接线/接线-RDS.md`（本回执）

## 2. 出帧清单（9 帧）

帧名按 Paparazzi 命名口径 `io_legado_app_ci_screenshot_<类名>_<方法名>.png` 生成，输出目录 `screenshot/src/test/snapshots/images/`。

1. 气泡 · 地名释义气泡（生产件入帧）：`io_legado_app_ci_screenshot_ReaderSurfacesSnapshotPartA_bubblePlaceDictionary.png`
2. 气泡 · 选区动作条（规格镜像）：`io_legado_app_ci_screenshot_ReaderSurfacesSnapshotPartA_selectionActionMenu.png`
3. 横排 · D20 横排整页（顶栏 + 正文 + 页码行 + 底栏 + 贴底进度条）：`io_legado_app_ci_screenshot_ReaderSurfacesSnapshotPartA_d20HorizontalReader.png`
4. 统计 · 有记录态 2×2 数据块 + 周柱图：`io_legado_app_ci_screenshot_ReaderSurfacesSnapshotPartA_statsWeekOverview.png`
5. 统计 · 空记录态（四格显 0 + 占位柱 + 文案位）：`io_legado_app_ci_screenshot_ReaderSurfacesSnapshotPartA_statsEmptyRecords.png`
6. 名物卡 · 条目行卡三枚（生产件入帧）：`io_legado_app_ci_screenshot_ReaderSurfacesSnapshotPartA_artifactRowEntries.png`
7. 名物卡 · 名物考半屏 Sheet（规格镜像）：`io_legado_app_ci_screenshot_ReaderSurfacesSnapshotPartA_artifactDetailSheet.png`
8. 分享卡 · 纸白底明档（生产件入帧）：`io_legado_app_ci_screenshot_ReaderSurfacesSnapshotPartA_shareCardPaper.png`
9. 分享卡 · 夜阑暗底暗档（生产件入帧）：`io_legado_app_ci_screenshot_ReaderSurfacesSnapshotPartA_shareCardDark.png`

## 3. 五类逐条盘点

### 3.1 气泡

- **现状**：
  - 生产释义气泡存在：`app/src/main/java/io/legado/app/ui/book/read/ink/InkBubble.kt`，公开 `fun InkBubble(content, anchor, onAction, onCandidateSelected, onDismiss, …)`，可脱离 View 链路注入 `BubbleContent` + `BubbleAnchor` + 空回调。
  - 选区动作菜单（复制 / 划线 / 笔记 / 分享）生产 Compose 未落地：现存旧链路仅 `app/src/main/java/io/legado/app/help/TextSelectMenuConfig.kt` 的键位 `copy / highlight / bookmark / share`；图标槽引用 `ic_popup_copy.xml`、`ic_popup_highlight.xml`。`core/host/selectionmenu` 目录在主源码树内不存在；`SelectHostState(range, handles)` 仅见契约族条目 R-C-462。
- **规格原文**（逐字摘自 `docs/研究/规格需求/`）：
  - R-S-079（切片-02-气泡协议.md:L21）：「气泡显示在原文上方 8dp，箭头对准原字水平中心；上方超界自动翻到下方。」
  - R-S-080（切片-02-气泡协议.md:L21）：「不遮当前句：气泡永远盖在已读行之上，遮住的是上方行。」
  - R-V-818（视觉族）：「bubble-radius-dp … 值：12 … 气泡圆角 12dp」
  - R-V-822（视觉族）：「bubble-gap-dp … 值：8 … 气泡与原字间距 8dp（交互铁律：原文上方 8dp）。」
  - R-V-824 / R-V-825（视觉族）：「气泡尖角宽 12dp」「气泡尖角高 8dp」。
  - R-V-370：「`ic_popup_copy.xml` ｜ 语义：复制 ｜ 使用屏：U5 · U6 … 缺失兜底：绘 24×24dp 圆角方框（tagRadius 4dp、1.5px 云灰 @40%）+ 中央 4dp 圆点；禁空白、禁 Material Icons」
  - R-V-371：「`ic_popup_highlight.xml` ｜ 语义：划线 …」同兜底口径。
  - R-S-848（切片-24-功能图标全集.md:L37）：「复制 `ic_popup_copy.xml`：两个重叠细线方块。上层 x=6 y=5→16，下层 x=8 y=9→20。」
  - R-S-849（切片-24-功能图标全集.md:L38）：「划线 `ic_popup_highlight.xml`：一条横线 x=5→19 y=12，两端各小圆点 r=1。线正上方一个极小的倒三角（画笔尖暗示）。」
  - R-V-1088（禁令）：「图标资源缺失：绘 24×24dp 圆角方框（`CardTokens.tagRadius`、1.5px `CardTokens.cloudGray` @40%）+ 中央 4dp 圆点；禁止空白位、禁止回落到 Material Icons。」
- **实现**：
  - 帧 1 直接复用生产 `InkBubble`：夹具取 `BubbleKind.PLACE` 地名分支（绕开人物出场表 / `ReadBook.book` 读表链路）；动作仅一枚 `Action.OpenMap`；`candidates` 空列表；三枚回调全空 lambda；锚点 px 由测试侧灌入，上下翻转 / 越界夹取仍走生产 `BubblePlacer`。
  - 帧 2 为测试模块内纯 Compose 镜像选区动作条：纸底上一行被选正文（暖金 18% 底，字不改色，R-V-1035 高亮口径）；悬浮条四枚「复制 / 划线 / 笔记 / 分享」，每枚 24dp 图标兜底位 + 12sp 古铜标签；条体 1px 暖金边、12dp 圆角、底部 12×8dp 尖角居中。复制 / 划线图标形位按 R-S-848/849 自绘；笔记 / 分享图标槽未接通，按 R-V-1088 中心圆点兜底，不留空白位。
- **帧名**：见清单第 1、2 行。

### 3.2 横排（D20）

- **现状**：
  - 生产壳件存在但绑定宿主状态：`InkReaderShell.kt`、`D20ThemePanel.kt`、`InkBottomBar.kt` 等；顶栏 / 底栏读取 `ReadBook` / `AppConfig`，未起旧引擎 View 链路前无法独立入帧。
  - 引擎横排合成计划已由测试夹具 `ReaderEngineFixtures.composeBook()` 产出（RD2 三帧复用同一计划）；本批之前没有「横排整页 + 顶栏 + 底栏 + 进度条」组合帧。
- **规格原文**：
  - R-V-1028（D20.md:L7）：「页面左右边距 `sp_16`，正文区上下留白 `sp_24`；段间距 `sp_12`（比竖排的 `sp_24` 紧一档，横排段落视觉重量更大）。」
  - R-V-1029（D20.md:L8）：「首行缩进 2 个字宽（按当前字号算，不写死 dp …）。」
  - R-V-1030（D20.md:L9）：「底部进度条：贴屏底，高 2dp，两端不留圆角；进度条上方 8dp 是页码文字的安全区。」
  - R-V-1031（D20.md:L10）：「行距 1.8 倍字高，字距 0.02em（与 U5 竖排同源，横竖只在走向上不同）。」
  - R-V-1032（D20.md:L14）：「正文：`CardTokens.text16`／`CardTokens.ink`（纸白 16.22:1）。」
  - R-V-1033（D20.md:L15）：「章节标题：`CardTokens.text18`／`CardTokens.ink`，单独一行，上下各 `sp_24`。」
  - R-V-1034（D20.md:L16）：「页码与进度百分比：`CardTokens.text11`／`ComponentPalette.TEXT_SECONDARY`（7.09:1；云灰 2.63 不许承载文字）。」
  - R-V-1036（D20.md:L18）：「顶栏书名：`CardTokens.text14`／`ComponentPalette.TEXT_SECONDARY`。」
  - R-V-1049（D20.md:L48）：「进度条 ｜ 定值：高 2dp，填充 `CardTokens.warmGold`（装饰，不承载文字）。」
  - R-V-1050（D20.md:L49）：「进度条槽底 ｜ 定值：`GlobeTokens.colorDivider`。」
- **实现**：测试模块内 D20 整页镜像。顶栏左章名、右书名 text14 次级；正文列复用引擎夹具行顶 y / 首字 x 几何，text16 墨色、行距 28.8sp（1.8 倍）；页码行三槽 text11 次级，距进度条 8dp；底栏直接复用生产 `InkBottomBar(visible = true, progress = 0.35f, …空回调)`；贴底 2dp 进度条槽底 `colorDivider`、填充 `warmGold`、无圆角。未引用 `TextPage` / `ChapterProvider` / `TextChapterLayout`。
- **帧名**：清单第 3 行。
- **待补缝**：章节标题 text18 独占行上下 sp_24（R-V-1033）由引擎计划投影承担；夹具当前页未带标题行，标题行几何待引擎标题切片入夹具后补一帧。

### 3.3 阅读统计（S05）

- **现状**：
  - 主源码树内无 Compose 统计屏。`MyProfileScreen.kt` 的 `READ_STATS` 入口 `launchProfileIntent(Intent(this, ReadStatsActivity::class.java))`；`grep "class ReadStatsActivity"` 在 `app/src/main` 无类体命中，属旧 Activity 链路桩，不在本批可注入缝内。
  - 纯逻辑已在 `app/src/main/java/io/legado/app/data/entities/ReadRecordWeek.kt`（自然周分组 / 分钟取整 / 周目标），UI 未接。
- **规格原文**：
  - R-V-1207（S05.md:L7）：「页面边距 `sp_16`；顶部四格数据块为 2×2，块间距 `sp_12`，块高 88dp，圆角 `CardTokens.cardRadius`。」
  - R-V-1208（S05.md:L8）：「周柱图区高 160dp，柱宽 12dp，柱间距 `sp_8`，基准线 1px `GlobeTokens.colorDivider`。」
  - R-V-1209（S05.md:L12）：「数据块数值：`CardTokens.text22`／`CardTokens.ink`；块标签：`CardTokens.text11`／`ComponentPalette.TEXT_SECONDARY`。」
  - R-V-1210（S05.md:L13）：「柱图轴标：`CardTokens.text10`／`ComponentPalette.TEXT_SECONDARY`；柱体填充 `CardTokens.warmGold`（装饰，不承载文字）。」
  - R-V-1211（S05.md:L14）：「今日数值：`CardTokens.text14`／`ComponentPalette.BRAND_COPPER`（金色文字用古铜）。」
  - R-V-1212（S05.md:L18）：「无阅读记录：四格数据块显示 0 而不是隐藏；柱图区绘基准线与 7 个 2dp 高占位柱（`CardTokens.skeletonShade`），下方 `type_12` 文案位。」
  - R-V-1218（S05.md:L38）：「数据块底色 ｜ 定值：`CardTokens.cardPaper` + `CardTokens.shadowDefault`。」
- **实现**：测试模块内统计页镜像 `StatsScreen`。数据块走生产 `CardBase(Default)`（cardPaper 底 + shadowDefault 抬升），数值 text22 / 标签 text11，数字走 `InkFonts.composeNumberFamily`；周柱图区高 160dp、柱宽 12dp、`warmGold` 柱体、1px `colorDivider` 基准线、轴标 text10 次级，今日值 text14 古铜。空记录态四格显 0，7 枚 2dp `skeletonShade` 占位柱，下方 text12 文案位。数据为离线夹具，不读 `ReadRecord` DAO / 进度缓存 / 气泡点击日志。
- **帧名**：清单第 4、5 行。
- **待补缝**：R-V-1213 聚合中骨架条 / 柱图 stagger 动画、R-V-1214 聚合失败提示块，本批未出帧；待统计屏生产承接面落地后按 RD2 口径回退生产件入帧。

### 3.4 名物卡（S04 / 条目行）

- **现状**：
  - 生产条目行卡存在且可注入：`app/src/main/java/io/legado/app/ui/card/EntityRowCard.kt`，公开 `fun EntityRowCard(name, meta, desc, source, onClick, state, modifier)`。
  - S04 名物考半屏 Sheet 无 Compose 承接面。`InkLexiconCard.kt`（查典释义卡）三件 `internal` 组件（`LexiconLookupPanel` / `LexiconResultCard` / `QuoteAttributionRow`），跨 `:screenshot` 模块不可引用；不绕行 internal。
  - 验收清单 `docs/研究/视觉验收/视觉验收清单.tsv` 第 156–163 行把 S04 Sheet 条目索引到 `InkShareCardSheet.kt`，经核该文件内只有分享半屏一件 + 私有动作行，S04 Sheet 实体未落，属索引偏差，本线不据该索引判定已覆盖。
- **规格原文**：
  - R-S-942（切片-25-卡片设计规格.md:L42）：「名物条目卡片（详情列表行）：名称 14sp 墨色 Bold；年代·国别·类别 10sp 石青；一句话描述 11sp 云灰；出处 9sp 石青斜体；高自适应 60-80dp；点击半屏 Sheet 展开完整描述。」
  - R-V-1191（S04.md:L7）：「Sheet 顶圆角 `CardTokens.cardRadius`，内容区内边距 `sp_24`；首行名物名与类目标签同行，标签距名 `sp_8`。」
  - R-V-1192（S04.md:L8）：「条目区每行高 44dp，行间 `sp_8`；底部出处行距底 `sp_16`。」
  - R-V-1193（S04.md:L12）：「名物名：`CardTokens.text18`／`CardTokens.ink`；类目标签：`CardTokens.text10`／`ComponentPalette.BRAND_COPPER`（不用暖金，10sp 太小）。」
  - R-V-1194（S04.md:L13）：「释义正文：`CardTokens.text14`／`CardTokens.ink`；出处与坐标：`CardTokens.text11`／`ComponentPalette.TEXT_SECONDARY`。」
  - R-V-1201（S04.md:L37）：「遮罩 ｜ 定值：`GlobeTokens.bgOverlay`（45% 茶玻）。」
  - R-V-1202（S04.md:L38）：「Sheet 底色 ｜ 定值：`CardTokens.cardPaper`。」
- **实现**：
  - 帧 6 直接复用生产 `EntityRowCard` 三枚（干将 / 莫邪 / 赤霄），`onClick` 空 lambda，`state = Default`。
  - 帧 7 为 S04 Sheet 镜像：45% `bgOverlay` 茶玻遮罩垫底；底部 cardPaper Sheet 内边距 24dp；首行名物名 text18 SemiBold + 8dp 间距 + 类目标签 text10 古铜；释义两段 text14 墨色行距 22sp；出处 text11 次级。
- **帧名**：清单第 6、7 行。
- **待补缝**：R-V-1195 骨架条目态、R-V-1196 三条骨架条保底 40% 屏高、R-V-1197 查询失败 1px 朱砂顶线 + 48dp 重试位，本批未出帧；Sheet 顶圆角在镜像内取 `cardRadius`，与生产 `InkHalfSheet` 的衔接待生产 Sheet 落地后对齐。

### 3.5 分享卡（S06 / D29）

- **现状**：
  - 生产导出图本体存在：`app/src/main/java/io/legado/app/ui/card/ShareCard.kt`，公开 `fun ShareCard(text, source, vertical, bg, sheetName, date, state, modifier)`，`ShareBg` 四枚举 `Paper / Dark / EyeCare / Rice`。
  - 生产编辑半屏存在两件：`ink/InkShareCardSheet.kt`（已有帧 `SheetsPagesSnapshotPartA`）；`sharecard/ShareCardPreviewSheet.kt`（离屏位图预览，走 `ShareCardLayoutBridge.plan → ShareCardRenderer.render`，内持水印态并读 `ShareCardSettings.inscription()`）。后者离屏 Android Bitmap + 设置读取链路在 Paparazzi JVM 缝内不可注入，本批不拍，登记为 DEFER（需真机 / 离屏位图链路证据）。
- **规格原文**：
  - R-S-944（切片-25-卡片设计规格.md:L48）：「分享卡片（书摘生成图片）：选中文段竖排或横排 18sp 墨色（用户可切方向）；出处 10sp 石青横排；右下落文金点 8dp；背景四套可选（纸白/暗色/护眼/宣纸纹理）+ 极淡暖金渐变 opacity 0.05；导出 PNG 到 `/sdcard/Download/落文卡片/`；文件名 `书名_日期.png`。」
  - R-V-308（13-导出与分享矩阵.md:L10）：「分享书摘（阅读页气泡／正文片段）：PNG 1080×1350（4:5），正文墨色、出处行暖金，不含排版边框。」
  - R-V-1224（S06.md:L7）：「预览卡按 1:1 显示，最大边不超过屏宽减 2×`sp_16`；四背景选择条高 56dp，每枚 40×40dp 圆角 `CardTokens.tagRadius`，间距 `sp_12`。」
  - R-V-1226（S06.md:L12）：「预览内标题：`CardTokens.text18`／`CardTokens.ink`；正文：`CardTokens.text14`／`CardTokens.ink`；出处：`CardTokens.text10`／`ComponentPalette.BRAND_COPPER`。」
  - R-V-1227（禁令，S06.md:L13）：「深色背景（夜阑）上的文字改用 `CardTokens.cloudGray`（深底 6.61:1），禁用 `CardTokens.ink`（深底 1.07:1）。」
  - R-V-1234（S06.md:L37）：「纸底背景 ｜ 定值：`CardTokens.cardPaper`。」
  - R-V-1235（S06.md:L38）：「夜阑背景 ｜ 定值：`LuowenSplashTokens.splashBg`。」
- **实现**：帧 8 / 9 复用生产 `ShareCard`，横排 `vertical = false`，4:5 比例托 280×350dp 卡面。明档 `Paper`：正文墨色、出处石青；暗档 `Dark`：生产件内既有翻色裁定——正文翻 `cardPaper` 纸白、出处翻 `cloudGray`（R-V-1227 口径）。
- **帧名**：清单第 8、9 行。
- **口径偏差登记**：
  - R-V-1235 夜阑底规格指向 `LuowenSplashTokens.splashBg`，生产 `ShareCard.kt` 内既有裁定取 `CardTokens.ink`（文件顶部注释：纯黑属禁色，墨色即最深档，不向黑派生）；本帧跟随生产件，不另造深色。
  - 任务描述提到的「二维码位」在两份规格族文件内 grep `二维码 / 扫码 / QR` 0 命中，规格未登记该槽位；本批不自造二维码占位元素。书名行在生产 `ShareCard` 内未渲染（`sheetName` 仅参与导出文件名），与 R-V-1226「预览内标题 text18」存在落差，登记给分享卡生产承接面补齐。

## 4. 二阶 / 三阶影响推演

- **模块边界**：新增代码全部在 `:screenshot` 测试模块，不进 `:app` 主源码；运行时 APK 行为零改动。复用的生产件（`InkBubble` / `InkBottomBar` / `EntityRowCard` / `ShareCard` / `CardBase`）签名后续若变更，测试夹具需同步——已在各帧 KDoc 标注生产件归属。
- **镜像件回退路径**：选区动作条、D20 横排壳、S05 统计屏、S04 Sheet 四件镜像均为测试模块内私有 `@Composable`；对应生产承接面落地后，按 RD2 引擎帧口径把镜像替换为生产件入帧，镜像件随之下线，不留并行 UI。
- **数据面**：统计镜像四格数据为离线夹具；后续接 `ReadRecord` DAO 聚合时，只替换 `StatsBlock` / 柱高数据源，UI 结构与字阶不变。柱高比例 0.20–0.90 为演示值，不代表真实周分布。
- **跨模块冲突交接（手势 / 选择子模块）**：R-T-153 裁定「长按 ≥0.4s → 放大镜（不是选中文字，旧口径作废）」；R-C-462 契约仍登记 `FU-302 长按选字 SelectHostState(range, handles)`；R-V-370/371 与 R-V-658 又把复制 / 划线图标挂在 U5·U6 选区菜单槽。三处口径未收口。本帧按契约 + 图标槽条目出选区动作条镜像，手势归属与选字状态机裁决属手势 / 选择子模块职责，交接登记，本线不擅自改手势分发。
- **排版引擎隔离**：镜像件未引用 `TextPage` / `ChapterProvider` / `TextChapterLayout` / 分页 View；横排行几何只消费 `ReaderEngineFixtures` 合成计划投影，组合层不二次断行。引擎后续改分页算法，夹具计划随之重算，镜像件行落点自动跟随。
- **验收清单回填**：本批 9 帧落盘后，`docs/研究/视觉验收/视觉验收清单.tsv` 中气泡度量行（72/75/76/77/78）、D20 横排行（232/233 等）、S05 行、S04 行、S06 行的「无帧」状态需按 CI 帧哈希回填；本线不改动验收清单。

## 5. 纪律自证

- 禁本地编译：未运行 `gradlew` / `gradle` / `javac` / `kotlinc`；未本地渲染帧 PNG；帧哈希 / 尺寸 / 字节留空待 CI record 回填。
- 未 `checkout` / `worktree` / `merge` / `reset`；未 `rm` 工作树源码；仅按接线口径 `rm -f` 临时索引文件 `docs/研究/接线/工作区/idx-RDS`。
- 未动 `main`：树以 `main` 为唯一父提交；未 `push`；未创建 / 修改其他分支对象。
- 未改排版引擎：`page/`、`vertical/`、`typography/` 引擎目录零触碰；新增文件路径仅 `screenshot/` 测试集与本回执。
- 工作树内其他未跟踪 / 改动件（其他子线产物）未纳入本线索引；本线索引只写入上述两件新文件。
- 色值 / 字阶 / 几何全部取 `CardTokens` / `InkTokens` / `ComponentPalette` / `GlobeTokens` 单源；镜像件内不写裸 hex；图标缺失走 R-V-1088 兜底形，不留空白位、不回落 Material Icons。
- 规格引用逐条回源到 R-V / R-S / R-C / R-T 编号与源文件行号；规格未登记项（二维码位、书名行、夜阑底令牌）在第 3.5 节口径偏差登记，不凭猜补。

## 6. 接线口径（单树并入 `refs/heads/integ/RDS`）

- 临时索引：`GIT_INDEX_FILE=docs/研究/接线/工作区/idx-RDS`。
- `rm -f` 临时索引 → `git read-tree main`（`0acdb5746fc86f519330008f8d5fe523a0cc4149`）。
- 本线两件新文件取 blob 写入索引：`git hash-object -w` 工作树文件 → `git update-index --add --cacheinfo 100644,<blob>,"<path>"`。
- `git write-tree` → `git commit-tree $T -p main -m "..."`（只给一个父）→ `git update-ref refs/heads/integ/RDS $C`。
- 不产生 merge commit；不并其他子线树。
