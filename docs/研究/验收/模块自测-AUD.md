# 模块自测验收回执 · AUD（验收单，只判不改）

## 〇、基线与口径

- 任务给定父提交：`3352072f3`；组装时实测 `git rev-parse main` = `16f52a82a41eb9deb6a83da0f768ea17ac1797d6`，`3352072f3` 经 `merge-base --is-ancestor` 验证为其祖先。本单代码取证一律对 main 树 blob，不读并发变动的工作区。
- 判据源：`docs/研究/视觉验收/视觉验收清单.tsv` 共 1965 条（表头 1 行）；判定方式分布 代码静态 965 / 帧比对 723 / 交互行为 277。规格回源：需求-视觉族 / 切片族 / 契约族 / 主规格 / 顶层族。
- main 快照帧目录 `screenshot/src/test/java/io/legado/app/ci/screenshot/`：38 个 kt（含夹具/表面件），另有 `zoom_frame_diff.py`。
- 证据等级（本单只做静态与帧清单核查，不出运行结论）：
  - **静态命中**：判据符号 / 定值在 main 源码（含 CardTokens / ComponentTokens / EasternTokens / InkTokens / GlobeTokens 等定义件）`git grep` 到实际行。
  - **帧挂载**：main 存在导入该组件的快照帧文件；帧内逐项色值 / 尺寸 / 构图像素比对未执行（Paparazzi 基线未出图、CI 未跑）。
  - **交互链**：静态核到 `onClick` / `onAction` 回调槽位与状态下发；运行时回弹、惯性、手势落帧未录帧验证。
- 归族口径：按 TSV「组件ID + 源码文件」列归入十模块；共享 token 基线条目随其引用屏计入，定值判定回到 token 定义件。
- 未纳入本单：716 条 UNMAPPED（图标集 / 全局基线 / 组件基线 / 发现页 / 字体系统 / 启动屏 / 首启引导 / 导航3Tab 等非十模块域），不计入下述过/不过。

## 一、模块逐条

### 模块：书架 / S1

相关条目数：53（代码静态 32 / 帧比对 19 / 交互行为 2）
初判支撑：47 条；未过 / 缺口：6 条
结论：**不过**

已核到的实现支撑（main 实证）：
- 栅格自适应：`BookshelfScreen.kt:621` `GridCells.Fixed(if (screenWidthDp >= 360) 3 else 2)`，骨架屏 `:1162` 同口径。
- 卡片间距：`:631-632` 横纵 `Arrangement.spacedBy(CardTokens.cardGap)`（12dp，`CardTokens.kt:92`）。
- 骨架：`:1168` `List(6)` 三列×两行；底色 `skeletonShade`、圆角 `cardRadius`、暖金光带周期 `skeletonBandPeriodMs`（`:1176-1196`）。
- 书名字号 `ShelfParams.TITLE_FONT_SIZE_SP=22.0`（`ShelfParams.kt:45`），作者 `AUTHOR_FONT_SIZE_SP=11.0`（`:54`）；书名竖排、无封面图（`ShelfBookCard.kt:332-345` 仅 `BasicText`，无 Image）。
- 按压 3D 前倾：`ShelfBookCard.kt:97-121` `tiltX/tiltY` spring，`:220-221` rotation 落层；朱砂进度竖线 `:357`、底部朱砂进度条 `:411`。
- 帧：`BookshelfSnapshotTest.kt` 四帧 `bookshelfContent / bookshelfLoading / bookshelfEmpty / bookshelfError` 挂载。

未过 / 缺口条目：
- [TSV L12] 「顶部封面区高 240dp，封面 3:4 竖版居中，宽 132dp；封面下 sp_16 起书名」→ `BookInfoInkScreen.kt` 全文 grep 无 `240.dp` / `132.dp` 封面区定值 → 缺实现。
- [TSV L13] 「正文区边距 sp_16；简介段与元信息段之间 sp_24；按钮行高 48dp，两枚按钮间距 sp_12」→ 上述定值在书详情屏未命中 → 不符。
- [TSV L16] 「无简介：保留小标题与 48dp 留白，居中 type_12 文案位；封面缺失走 shelf_cover_default 兜底」→ 未见 48dp 留白位与首字兜底件 → 缺实现。
- [TSV L19] 「封面兜底：纯色块 + 书名首字」→ 代码无首字封面兜底分支 → 缺实现。
- [TSV L22] 「长书名截断按 03-文本规则 R-01/R-02」→ 截断规则未见挂接 → 不符。
- [TSV L426] 「宣纸颗粒 noiseAlpha 0.03 + noiseGrid」→ `CardTokens.kt:97` 注释载 noiseGrid / noiseProbability / noiseSeed 已清退，仅 `noiseAlpha=0.03f`（`:103`）留存 → 颗粒三件套不符。

### 模块：搜索 / SR

相关条目数：19（代码静态 13 / 帧比对 5 / 交互行为 1）
初判支撑：13 条；未过 / 缺口：6 条
结论：**不过**

已核到的实现支撑：
- 结果行间距 `SearchResultList.kt:122` `Spacer(Modifier.height(4.dp))`；命中片段高亮 `SearchHighlight.kt:80` + `SearchResultList.kt:149-152` 分段着色。
- 帧：`SearchSnapshotPartA.kt` 四帧 `historyHotPanel / resultContent / emptyFallback / inputBarIdle`，导入 `SearchResultList / SearchInputBar / SearchHistoryPanel / SearchFallbackBody`。

未过 / 缺口条目：
- [TSV L211] 「结果行高 56dp，行间距 sp_4」→ `SearchResultList.kt` 未见 56dp 行高（行内为 `vertical = 14.dp`，`:217/:241`）→ 行高不符。
- [TSV L210] 「浮层左右边距 sp_16，顶部距状态栏 sp_12」→ 边距定值在搜索作用域未命中 → 不符。
- [TSV L218] 「浮层底色 GlobeTokens.bgSurface」/ [TSV L221] 「分隔线 GlobeTokens.colorDivider」→ `GlobeTokens` 仅被 `map/astro`、`map/globe` 引用，搜索域未接该令牌 → 令牌引用错位 / 未命中。
- [TSV L1773] 「热门词区：无历史时整块不绘制，不留空框」→ 未见空态整块不绘制闸 → 不符。
- [TSV L209] 「纯文本列表，不配图」→ 结果行无封面 Image（已核 `SearchResultList.kt`），负规则成立，记支撑。

### 模块：阅读器 / RD2

相关条目数：322（代码静态 161 / 帧比对 130 / 交互行为 31）
初判支撑：78 条；未过 / 缺口：244 条
结论：**不过**

已核到的实现支撑：
- 引擎投影帧：`ReaderEngineSnapshotPartA.kt` 三帧 `engineFirstPage / engineMiddlePage / engineChapterEndPage`，经 `ReaderEngineFixtures.checkIntegrity` 跑分页完整性断言（页数≥3、逐行拼接与原文一字不差、页锚点单调、末页覆盖原文末尾）。
- 阅读壳帧：`ReaderSnapshotPartA.kt` 三帧 `readerBodyPage / readerMenuOverlay / readerCatalog`。
- 气泡件：`InkBubble.kt` 含 `BubbleCard(placement)`、`ActionChip(onClick)`、`PersonSummaryRow`、`ArrowRow` 等结构。

未过 / 缺口条目：
- 引擎自绘正文帧仍未拍出：`ReaderSnapshotPartA.kt:18` 文件头注释明示正文与目录走 `ReaderPreviewBody / ReaderPreviewCatalog` 纯 Compose 镜像，非引擎真实渲染输出；G1 引擎自绘正文帧在 main 仍不可构造出帧。
- 阅读气泡 14 条：组件骨架在，但拼音 / 部首 / 笔画、说文释文 / 反切、异体字注、常见词条等条目交互链未逐条核到，且无气泡专属快照帧。
- 横排阅读 15 条、阅读统计页 4 条、名物卡 Sheet 9 条、分享卡与导出 20 条：main 无对应渲染帧；分享卡仅 `SheetsPagesSnapshotPartA.kt` 挂 `InkShareCardSheet` 一帧。
- 归入阅读域的全局 token 基线 128 条：部分字阶 / 色值定值未在阅读作用域命中，需回到 token 定义件逐条对账。

### 模块：弹窗 / D1D2D3

相关条目数：36（代码静态 13 / 帧比对 10 / 交互行为 13）
初判支撑：33 条；未过 / 缺口：3 条
结论：**不过**

已核到的实现支撑：
- 共用骨架 `components/dialog/DialogScaffold.kt`；A 批 18 件、B 批 17 件、C 批 15 件 Compose 弹窗组件在 main（`DialogRewriteSnapshotPartA/B/C.kt` 对应 18+17+15 帧）。
- 半屏壳 `InkHalfSheet.kt`：最大高 = 屏高 × 60%（`:233` `SHEET_DETENT_MID`），跟手下拉关闭、遮罩独立时长（`:116/:273-274`）。
- Sheet 帧：`SheetsPagesSnapshotPartA.kt` 7 帧、`PartB.kt` 3 帧，挂 `InkHalfSheet / InkBottomSheet / InkMoreMenuSheet / InkShareCardSheet / HandleFileSheet / SkySheet / YuelingSheet`。

未过 / 缺口条目：
- [TSV L131] 「内容区居中 type_14 文案位 + type_12 次级位，上方 32dp 线性图标」→ 空态图标位定值未命中 → 不符。
- [TSV L535] 「Sheet 背景 = 纸白 #F7F1E6 + 金色边框 1px」→ 未见该 hex 与 1px 金边实现 → 不符。
- 人物 Sheet 四段（L1665-1668：即时信息 / 迷你时间轴 / 基础档案 / 同名提示）、字词 Sheet（L124、L1669-1671：拼音部首 / 说文反切 / 常见词）、纪年 Sheet（L125）：静态未见完整「点击 → 状态 → Sheet 重绘」回调链，需交互录帧复核。

### 模块：列表 / IT

相关条目数：0（TSV 无专属条目；代码静态 0 / 帧比对 0 / 交互行为 0）
结论：**不过（验收条目缺口）**

- 代码：`ui/components/list/` 12 件（PlainTextRow / ChoiceRow / ChipRow / InfoRow / ChapterRow / CoverCell / GroupHeaderRow / SourceEditRow / MangaPageRow / RssArticleRow / TextCard / RowGlyph）。
- 帧：`ListItemsSnapshotPartA.kt` 14 帧、`PartB.kt` 13 帧。
- 缺口：TSV 清单未给列表项族逐条判据锚点，本单无法按条目对账；59 件旧 `item_*.xml` 归族是否全覆盖需另立条目验收。

### 模块：设置 / ST

相关条目数：15（代码静态 10 / 帧比对 4 / 交互行为 1）
初判支撑：11 条；未过 / 缺口：4 条
结论：**不过**

已核到的实现支撑：
- `B3SettingScreen(state, onAction, ...)` 纯屏签名在 main，状态 / 动作契约上提完成；`SettingsSnapshotPartA.kt` 三帧 `settingsDefault / settingsEink / settingsDark`，纯状态构造 + 空动作回调。

未过 / 缺口条目：
- [TSV L346] 「页面边距 sp_16；分组间距 sp_24；设置行高 56dp（触控 ≥48dp），行内左右内边距」→ 行高 / 间距定值未命中 → 不符。
- [TSV L347] 「分组标题与首行之间 sp_8；行右侧值距右边缘 sp_16」→ 未命中 → 不符。
- [TSV L352] 「行分隔线 GlobeTokens.colorDivider」→ 设置域未接 GlobeTokens 分隔线令牌 → 不符。
- [TSV L1927] 「长文案截断按 R-01」→ 截断规则未见挂接 → 不符。
- 另：异步骨架三行、单项读取失败 40dp 提示块、危险行朱砂标题（L350/L351/L714/L715）在 B3 屏内未核到对应分支。

### 模块：地图沙盘 / MP

相关条目数：425（代码静态 240 / 帧比对 115 / 交互行为 70）
初判支撑：90 条；未过 / 缺口：335 条
结论：**不过**

已核到的实现支撑：
- 关系图：`RelationGraphSnapshotTest.kt` 一帧覆盖 `RelationGraphCanvas / RelationView`。
- 战役回放：`ScreensSnapshotPartB.kt` 挂 `ReplayScreenHost` 一帧；`ui/map/replay/` 22 件源在 main。
- 星象：`SkyEightStatesSnapshotTest / SkyZoomSequenceSnapshotTest / SkyOnDrawBenchSnapshotTest` 出星图渲染器 / 控制器态帧。
- 地形：`TerrainGlobeView.kt` 为 DEM 真高度场径向隆起 + 三角网格 + 晕渲光照（MP 接线记录：投影为正交，非透视）。

未过 / 缺口条目：
- 地球仪 26 条：无 `GlobeActivity / GlobeScreenHost` 宿主渲染帧；Sky 三帧只出星图渲染器与控制器，不是地球仪本体。
- 地图壳 20、地图图层与图例 14、地图地表 9、纪年页 8、纪年/天象 53、画板 12、画板导出 6、马克思专题时间线 12、党史专题 5：main 无对应快照帧。
- 3D 沙盘 85 条：仅 `Sandbox3DSnapshotPartA.kt` 2 帧 + `MapSandboxSnapshotPartA.kt` 3 帧；MP 接线记录软光栅后端仍是占位，水系真实现、星象真实现。
- 人物关系 Canvas 11 条中 2 条帧外条目未核到交互落帧。

### 模块：view 层 / VC

相关条目数：0（TSV 无专属条目；代码静态 0 / 帧比对 0 / 交互行为 0）
结论：**不过（验收条目缺口）**

- 代码：`ui/components/viewlayer/` 5 件（InkActionGrid / InkDynamicSlot / InkChoiceListSheet / ChapterListScreen / BookmarkListScreen / InkFloatingController / InkVideoControllerBar 等落入 viewlayer 目录）。
- 帧：`ViewLayerSnapshotPartA.kt` 22 帧、`PartB.kt` 9 帧。
- 缺口：TSV 未单列 viewlayer 条目；36 件 AV 保留布局的重写 / 替换 / 冻结 / 删除处置是否逐项达标，需另立条目对账。

### 模块：列表适配 / ADP

相关条目数：0（TSV 无专属条目；代码静态 0 / 帧比对 0 / 交互行为 0）
结论：**不过（验收条目缺口）**

- 代码：`base/adapter/ComposeRowAdapter.kt` 过桥通道在 main；老 6 个 Diff 子类与 42 个 RecyclerAdapter 站点零改动，新 Compose 行可进同一 RecyclerView 混排。
- 帧：`AdapterComposeRowSnapshot.kt` 一帧 `composeRowsInRealList`，过桥件挂真实 RecyclerView。
- 缺口：TSV 未给适配器契约条目；混排 Diff、占位 / 加载更多、选中态一致性未做条目级验收。

### 模块：效果层 / E1E2E3（墨爆 + spring + 材质）

相关条目数：379（代码静态 153 / 帧比对 105 / 交互行为 121）
初判支撑：88 条；未过 / 缺口：291 条
结论：**不过**

已核到的实现支撑：
- E1 墨爆：`InkExplosion.kt` 默认 52 粒（墨斑 7 + 墨晕 3 + 碎点 34 + 金点 8），总量钳 60 以内；`durationMs=650`（硬线 1..700），固定种子 `4102517L`；接入书架 `onImport`（`BookshelfScreen.kt` 2 处引用）；`InkExplosionSnapshotPartA.kt` 三帧（起爆初期 / 扩散峰值 / 消散末尾）。
- E2 spring：`InkMotion.kt` 具名弹簧档接 `MotionSpec`（PRESS / LIFT / REVEAL / SHEET / PAGE / GLOW），reduceMotion 退化近瞬时；书架卡片、搜索进场、阅读底栏三处已收口；`MotionSnapshotPartA.kt` 两中段帧。
- E3 材质：`GlowMaterial.kt` 三层径向衰减（外柔光 / 中暖雾 / 内亮芯）；`PaperGrain.kt` 按种子 `Random` 逐像素现场生成平铺块；`MaterialSnapshotPartA.kt` 三帧（磨砂 / 辉光 / 纸面近景）。

未过 / 缺口条目：
- 磨砂毛玻璃边界：`FrostMaterial.kt:31-32` 自注 RenderEffect / `Modifier.blur` 模糊的是图层自身内容，不做窗口级 backdrop 采样；真背景截获模糊待窗口层统一 mediate。
- E2 收口不全：E2 接线盘点全站仍存裸 `spring(` 27 行、`tween(` 51 行、`animateFloat/DpAsState` 91 行、`AnimatedVisibility` 12 行；合同层 `springSpecFor` 未被全面引用。
- 归在效果层分组下的启动屏 55、组件基线 24、图标集 12、全局基线 13+11、导航3Tab 5 等条目，实现归属对应屏 / 组件域，不在本层判通过，需回到各自模块对账。

## 二、总表（文字行）

- 书架 S1：条目 53（静态 32 / 帧 19 / 交互 2）；初判支撑 47 / 缺口 6；结论 不过。
- 搜索 SR：条目 19（静态 13 / 帧 5 / 交互 1）；初判支撑 13 / 缺口 6；结论 不过。
- 阅读器 RD2：条目 322（静态 161 / 帧 130 / 交互 31）；初判支撑 78 / 缺口 244；结论 不过。
- 弹窗 D1D2D3：条目 36（静态 13 / 帧 10 / 交互 13）；初判支撑 33 / 缺口 3；结论 不过。
- 列表 IT：条目 0（TSV 无专属条目）；代码 12 件 / 帧 27；结论 不过（验收条目缺口）。
- 设置 ST：条目 15（静态 10 / 帧 4 / 交互 1）；初判支撑 11 / 缺口 4；结论 不过。
- 地图沙盘 MP：条目 425（静态 240 / 帧 115 / 交互 70）；初判支撑 90 / 缺口 335；结论 不过。
- view 层 VC：条目 0（TSV 无专属条目）；代码 5 件 / 帧 31；结论 不过（验收条目缺口）。
- 列表适配 ADP：条目 0（TSV 无专属条目）；过桥 1 件 / 帧 1；结论 不过（验收条目缺口）。
- 效果层 E1E2E3：条目 379（静态 153 / 帧 105 / 交互 121）；初判支撑 88 / 缺口 291；结论 不过。

## 三、结论统计

- 十模块：过 0 / 不过 10。
- 归入十模块的 TSV 条目合计 1249；未归域 716 条（本单不判）。
- 已核支撑项均为「静态符号命中」或「帧已挂载」级别；帧内色值 / 尺寸 / 构图未做像素比对，交互回弹与手势未落运行帧，编译与单测只认云端 CI——以上均不构成模块通过。
- 主要共性缺口：① 多屏快照帧未覆盖到具体状态（气泡 / 横排 / 统计 / 名物卡 / 地球仪宿主 / 图层图例 / 地表 / 纪年 / 画板 / 专题）；② 叙述性定值（行高、边距、骨架块、失败提示块、空态兜底）在源码未命中；③ 跨屏令牌引用错位（搜索 / 设置引用 GlobeTokens）；④ 效果层调用站点未全面收口；⑤ IT / VC / ADP 三模块在 TSV 缺条目锚点，无法逐条对账。

## 四、纪律自证

- 未跑 `gradlew / gradle / javac / kotlinc`，编译与单测结论一律待云端 CI。
- 未 `checkout / worktree / merge / reset / rm` 工作树；`rm -f` 仅用于清理本单临时索引文件。
- 未动 `refs/heads/main`，未 `push`；本单为验收单，未改任何实现代码、未改测试断言。
- 取证对 main 树 blob（`git grep main --` / `git show main:<path>`），不采信并发变动的工作区文件。
- 判据回源：TSV 行号可定位组件 / 源码文件 / 规格出处；本单记录的缺口不修，修复归下一单。
