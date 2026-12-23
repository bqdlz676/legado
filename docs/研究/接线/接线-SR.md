# 接线 SR：搜索浮层规格对照 → 修改 → 帧验证闭环

## 概览

- 开工锚定：`git rev-parse main` 首测 = `d26b2a3f21c631836c1e7f25ceb9309818dca951`（父提交锚点 `d26b2a3f2` 已在 main 历史中）。
- 交付引用：`refs/heads/integ/SR`；无既有 theirs 引用，按单父提交口径 `commit-tree -p main`。
- 收口对象：`app/src/main/java/io/legado/app/ui/main/search/` 下全部源码；规格取 `docs/研究/规格需求/需求-视觉族.md` U8 段（R-V-1467～1488）与 `docs/研究/视觉验收/视觉验收清单.tsv` 搜索浮层各行。
- 未碰边界：`ui/main/bookshelf/BookshelfScreen.kt`（书架槽）、`ui/components/list/`、`ui/components/dialog/`；旧 `ui/book/searchContent/` 旧壳不在本域。
- 结论先行：U8 条目 18 条，已符合 11 条、本批改不符合 4 条、缺口登记 7 项（含跨条归并）；结果列表 / 历史面板 / 输入栏 / 兜底体全部回调逐个复核仍被可点元素触发；新增快照帧 4 件（历史热门、有结果、空态、输入栏），其中任务要求的空态 / 有结果态 / 历史态三帧齐备。

> 基线说明：本地工作树为 rescue 快照（HEAD `be945c3c`），与 main 在搜索域存在新旧差异；本批所有改动均以 **main 基线文件**为底本落补丁，未携带工作树里的半成品删改（如被误删的 token 成员、被回退的换源半屏参数），SR 树不回退 main 任何既有能力。

---

## 一、规格对照表（U8 搜索浮层 + TSV 搜索行）

判定口径：**已符合** = main 基线现状满足规格判据；**不符合** = 现状偏离规格，本批修改；**缺口** = 规格有判据但现状未落地，登记台账与方案，不在本批造无宿主死件；**规格未覆盖** = 规格未提及，不判偏离。

| # | 规格条目（原文锚点） | 现状（main 基线） | 判定 | 差在哪 / 处置 |
| --- | --- | --- | --- | --- |
| 1 | R-V-1467 浮层左右边距 `sp_16`，顶部距状态栏 `sp_12` | 宿主 `ShelfSearchOverlay` `padding(horizontal = 16.dp, vertical = 12.dp)`；搜索域 `PAGE_PADDING = 16.dp` | 已符合 | 左右 16 / 顶 12 由书架浮层宿主承接，本域边距常量一致 |
| 2 | R-V-1468 输入框高 48dp（tap_min），圆角 `r_12`，内边距 `sp_12` | `INPUT_HEIGHT = 48.dp`；圆角 `ComponentTokens.bubbleRadius = 12dp`；行内左 44dp 放大镜槽位 + 右 16dp | 部分符合 | 高度 / 圆角符合；内边距规格 sp_12，现状图标槽 44 + 右 16。放大镜槽位是图标定位需要，未在本批挪动几何；输入栏现役宿主为书架浮层内联 `BasicTextField`，本构件作参照 / 预览缝保留 |
| 3 | R-V-1469 结果行高 56dp，行间距 `sp_4` | 行无最小高度；`ROW_GAP = 8.dp` | **不符合 → 已改** | 补 `RESULT_ROW_MIN_HEIGHT = 56.dp` 并挂 `heightIn`；`ROW_GAP` 8→4dp |
| 4 | R-V-1470 输入文字 `CardTokens.text16`，`CardTokens.ink` | 输入框 16.sp / `TEXT_PRIMARY`（墨色） | 已符合 | text16 + ink 一致 |
| 5 | R-V-1471 结果标题 `CardTokens.text14`，`CardTokens.ink` | 书名 16.sp 硬编码 / `TEXT_PRIMARY` | **不符合 → 已改** | 补 `RESULT_TITLE_FONT_SIZE_SP = 14`，书名改取该值；墨色不变 |
| 6 | R-V-1472 结果上下文 `CardTokens.text12`，`ComponentPalette.TEXT_SECONDARY` | 副行 12.sp / `TEXT_SECONDARY` | 已符合 | text12 + 茶褐一致 |
| 7 | R-V-1473 命中高亮：同字号，底色 `warmGold` 30% 透明，圆角 `tagRadius` | 高亮段仅朱砂文字，无底色 | **不符合 → 已改（底色）/ 缺口（圆角）** | 底色补 `COLOR_GLOW`（= `ComponentPalette.COLOR_GLOW`，暖金 @.302）；片段级圆角 `tagRadius`(4dp) Compose `SpanStyle` 不支持，见缺口 G-5 |
| 8 | R-V-1474 空态：48dp 线性放大镜（`cloudGray`），下方 type_14「无匹配结果」+ type_12 建议位 | `SearchFallbackBody` 图标 56dp 绢帛圆 + 暖金点；正文 14sp；无 type_12 建议副行 | 缺口 G-1 | 实时空态宿主走书架槽 `EmptyStateCard`（本域不碰）；兜底体图标 / 副行对齐方案见台账 |
| 9 | R-V-1475 热门词区：无历史时整块不绘制，不留空框 | `HotSection` 仅在 `hot.isNotEmpty()` 时挂载；双空回落引导文案 | 已符合 | 空热门不绘块；SEED 精选档是历史全空时的末档兜底，与「不留空框」不冲突 |
| 10 | R-V-1476 结果区 6 行骨架：24dp 图标位 + 60%/40% 两条文字条，`skeletonShade` | Loading 态为三点 `SearchLoadingDots`；无骨架行 | 缺口 G-2 | 骨架屏未落地；方案见台账，本批不造无宿主死件 |
| 11 | R-V-1477 浮层顶部 40dp 提示条：底 `shadowPressed`，字 `cinnabar`，type_12；右端 48dp 触控位 | 搜索域无此提示条 | 缺口 G-3 | 属宿主横幅层，方案见台账 |
| 12 | R-V-1481 浮层底色 `GlobeTokens.bgSurface` | `BG_SURFACE = Color(ComponentPalette.BG_SURFACE)` | 已符合 | 绢帛面同值转发 |
| 13 | R-V-1482 遮罩 `GlobeTokens.bgOverlay` | `BG_OVERLAY = Color(ComponentPalette.BG_OVERLAY)` | 已符合 | 茶玻遮罩同值转发 |
| 14 | R-V-1483 主文字 `CardTokens.ink` | `TEXT_PRIMARY` 转发 `ComponentPalette.TEXT_PRIMARY` | 已符合 | 墨色 |
| 15 | R-V-1484 次文字 `ComponentPalette.TEXT_SECONDARY` | `TEXT_SECONDARY` 转发 `ComponentPalette.TEXT_SECONDARY` | 已符合 | 茶褐 |
| 16 | R-V-1485 强调 `CardTokens.cinnabar` | `TEXT_ACCENT` 转发 `ComponentPalette.TEXT_ACCENT` | 已符合 | 朱砂 |
| 17 | R-V-1486 高亮底 `warmGold` @30% | 现状无高亮底色 | **不符合 → 已改** | 同 #7，高亮段背景 `COLOR_GLOW`（暖金 30%） |
| 18 | R-V-1487 分隔线 `GlobeTokens.colorDivider` | `COLOR_DIVIDER` 转发 `ComponentPalette.COLOR_DIVIDER`；条目底线自绘取此值 | 已符合 | 墨色细线 |
| 19 | R-V-1488 点触反馈 `tokens.duration.d_120` | `DURATION_MICRO = 120L` | 已符合 | 微交互 120ms |
| 20 | R-V-836 `duration-card-ms` = 250（真值源 `ComponentPalette.DURATION_CARD = 250`） | `SearchTokens.DURATION_CARD = 350L`（同名漂移） | **不符合 → 已改** | 350→250ms，对齐组件单源；`DURATION_PAGE = 350L` 受契约测试钉住，不动 |
| 21 | TSV-652 输入框下方引导字云灰 12sp「搜书名、作者、或正文中的任意一句」 | `HINT_GUIDE` 逐字一致；引导行 12.sp / `TEXT_TERTIARY` | 已符合 | 文案逐字入契约测试 `spec hint copy is verbatim` |
| 22 | TSV-653 输入时下方渐显结果列表，匹配片段朱砂高亮 | stagger 浮入 + 朱砂字；底色见 #7 | 已符合（底色本批补齐） | 高亮文字朱砂口径未变 |
| 23 | R-V-247 2.0x 下结果行高 56→72dp，两行折一行 | 无静态字号 / 行高成员；属运行期无障碍缩放 | 缺口 G-4 | 随字号缩放批次真机 / 大字体帧验证 |
| 24 | R-V-106 圆角 `r_8 / r_12` 成员 | 组件 palette 现有 `tagRadius 4 / cardRadius 16 / buttonRadius 20`；r_12 由 `bubbleRadius` 承接，r_8 无落点 | 缺口 G-6 | 审计条目，规格未指定 r_8 具体落点，本域不新增圆角度色 |
| 25 | R-V-424 / R-V-484 `ic_state_notfound.xml` / `ic_search.xml` 图标槽 | `app/src/main/res/drawable/` 两图标均在位；搜索域 Canvas 自绘放大镜 / 兜底点 | 已符合（图标槽归资源侧） | 本批不改图标资源；自绘件颜色仍只取 token |

---

## 二、改动明细（规格原文 → 现状 → 改法 → 改后值）

### 2.1 `SearchTokens.kt`

**改动 A：卡片 / 条目浮入时长对齐单源**
- 规格原文：R-V-836「duration-card-ms｜符号 DURATION_CARD｜值 250（spec 250）｜来源 ComponentPalette.kt:85」。
- 现状：`const val DURATION_CARD: Long = 350L`，与组件单源 250ms 同名漂移。
- 改法：值改 250L；KDoc 注明真值源 `ComponentPalette.DURATION_CARD`，并区分 stagger 错开步长另见 `STAGGER_STEP_MS`。
- 改后值：`DURATION_CARD: Long = 250L`；`DURATION_PAGE: Long = 350L` 保持不动（契约测试源码文本断言钉住）。

**改动 B：结果行间距对齐 sp_4**
- 规格原文：R-V-1469「结果行高 56dp，行间距 `sp_4`」。
- 现状：`ROW_GAP = 8.dp`。
- 改法：`ROW_GAP` 8.dp → 4.dp。
- 改后值：`ROW_GAP = 4.dp`。

**改动 C：结果条 56dp 高度下限与 14sp 标题字号入 token**
- 规格原文：R-V-1469「结果行高 56dp」；R-V-1471「结果标题 `CardTokens.text14`」。
- 现状：行无高度下限；书名字号在列表内硬编码 16.sp，无对应 token 成员。
- 改法：新增 `RESULT_ROW_MIN_HEIGHT = 56.dp`（下限非定高，单行书名也保触控热区）；新增 `const val RESULT_TITLE_FONT_SIZE_SP: Int = 14`。
- 改后值：行高下限 56dp；标题 14sp 墨色。

### 2.2 `SearchResultList.kt`

**改动 D：结果条挂 56dp 高度下限**
- 规格原文：R-V-1469「结果行高 56dp」。
- 现状：`SearchResultRow` 仅 `padding(vertical = 10.dp, …)`，无高度下限。
- 改法：Modifier 链在 `searchInkClickable` 前加 `.heightIn(min = SearchTokens.RESULT_ROW_MIN_HEIGHT)`；补 `heightIn` import。
- 改后值：条目触控热区下限 56dp；两行内容不被挤贴边。

**改动 E：结果标题改 text14**
- 规格原文：R-V-1471「结果标题 `CardTokens.text14`，`CardTokens.ink`」。
- 现状：`fontSize = 16.sp`。
- 改法：`fontSize = SearchTokens.RESULT_TITLE_FONT_SIZE_SP.sp`；色值仍 `TEXT_PRIMARY`。
- 改后值：标题 14sp 墨色。

**改动 F：命中片段补暖金 30% 高亮底**
- 规格原文：R-V-1473「命中高亮：同字号，底色 `CardTokens.warmGold` 的 30% 透明，圆角 `CardTokens.tagRadius`」；R-V-1486「高亮底 ｜ 定值：`CardTokens.warmGold` @30%」。
- 现状：`highlightedTitle` 高亮段仅 `SpanStyle(color = TEXT_ACCENT)`，无背景。
- 改法：高亮段 `SpanStyle` 增 `background = SearchTokens.COLOR_GLOW`（= `ComponentPalette.COLOR_GLOW`，暖金 rgba(212,165,74,.302)）；未命中段保持墨色；文字朱砂不变。
- 改后值：命中段朱砂字 + 暖金 30% 底；圆角见缺口 G-5。

**改动 G：快照 / 预览缝 `revealEnabled`（加法，不改现役行为）**
- 规格背景：快照帧需首帧落定，避免 stagger 浮入初帧 alpha=0 把条目拍没。
- 现状：`rememberSearchRevealState(index)` 恒传默认 `enabled = true`。
- 改法：`SearchResultList` 增形参 `revealEnabled: Boolean = true`，透传 `rememberSearchRevealState(index, enabled = revealEnabled)`；现役宿主不传该参，行为与 main 一致。
- 改后值：默认 true（现役 stagger 渐显不变）；快照传 false 首帧全显。

### 2.3 新增快照 `screenshot/src/test/java/io/legado/app/ci/screenshot/SearchSnapshotPartA.kt`

- 4 件离线夹具帧：`historyHotPanel`（历史 + 热门）、`resultContent`（三条文本结果，命中「洛」）、`emptyFallback`（无匹配兜底）、`inputBarIdle`（输入栏空闲态）。
- 只喂展示模型与空回调；不起 ViewModel / Room / 网络 / 路由；签名逐项对齐主源。

---

## 三、回调保活核对

逐项核对「可点元素 → 回调 → 检索栈出口」，本批改动未删改任何回调签名；宿主接线属书架槽，只读复核如下。

| 回调 | 可点元素 / 触发位 | 检索栈出口（VM） | 核对结论 |
| --- | --- | --- | --- |
| 输入 `onQueryChange` | 输入栏 `BasicTextField.onValueChange`（组词态另经 `onCompositionChange` 上报） | `InkSearchViewModel.dispatch(QueryChange)`；宿主按 `SearchQueryCap` 截断后透传 | 仍触发；输入链路未动 |
| 提交 `onSubmit` | IME Search 键 `keyboardActions.onSearch` | `InkSearchViewModel.submit()` | 仍触发；未动 |
| 自动检索 | 宿主 `LaunchedEffect` 300ms 去抖 + `SearchComposition.shouldAutoSearch`（组词中不发、组词结束重起窗口） | `InkSearchViewModel.submitTyping()`（不落历史） | 仍触发；闸门纯函数未动 |
| 点历史 / 热门 `onPick` | `HistoryChip` / `HotChip` 点击 | `InkSearchViewModel.pickHistory(key)` | 仍触发；面板形参未动 |
| 删单条历史 `onRemove` | 历史条右侧 `ChipCross` 14dp 热区 | `InkSearchViewModel.removeHistory(key)` | 仍触发 |
| 清历史 `onClearHistory` | 历史区标题行右侧「清空历史」 | `InkSearchViewModel.clearHistory()` | 仍触发 |
| 点结果 `onItemClick` | 结果条 `searchInkClickable(enabled = !blocking)` | 宿主 `onOpenSearchItem(item)` 后收浮层 | 仍触发；阻塞态禁用口径未变 |
| 长按换源 `onOpenCompare` | 结果条 `pointerInput` 长按 | 换源半屏 `openCompare` 链路 | 仍触发；形参保留 |
| 加载更多 `onLoadMore` | 列表 `snapshotFlow` 贴底判定 `bottomReached` | `InkSearchViewModel.loadMore()`（编排器守卫 / 去抖 / 在途并发保护） | 仍触发；未动 |
| 分页失败重试 `onRetryLoadMore` | 分页错态脚注「重试」可点盒 | `InkSearchViewModel.retryLoadMore()` | 仍触发 |
| 整页失败 / 离线重试 `onAction` | `SearchFallbackBody` 重试按钮 | `InkSearchViewModel.retry()` | 仍触发；兜底体形参未动 |
| 清空输入 `onClear` | 输入栏清除叉 28dp 热区 | 宿主 `onClearQuery` → 归约 `ClearQuery` | 仍触发 |

二阶 / 三阶影响推演：
1. `DURATION_CARD` 350→250 只影响单条浮入时长，stagger 步长 `STAGGER_STEP_MS = 45` 与最大错条数 `STAGGER_MAX_INDEX = 8` 未变；列表总入场时长缩短，不影响滚动与点击响应。
2. `ROW_GAP` 8→4 收紧条目间距，56dp 行高下限兜底单行触控热区；副行两行时条目总高略增，LazyColumn 内部滚动，不压首屏条目数。
3. 标题 16→14sp 后条目首行变窄，与副行 12sp 层级差更清晰；长书名折行行数不变（无最大行数约束的仍是原口径）。
4. 高亮底色只加在命中片段 `SpanStyle.background`，不改写匹配 / 切分纯函数 `SearchHighlight`；查询为空时整段墨色，无底色泄漏。
5. `revealEnabled` 默认 true，现役宿主零感知；仅快照 / 预览缝关闭动画，不引入新状态持久化。

---

## 四、缺实现项台账（不在本批硬改，附方案与归属）

- **G-1 空态图标 / 建议副行（R-V-1474）**：现状 `FallbackIcon` 56dp 绢帛圆 + 暖金点，无 type_12 建议位。方案：空态组件归搜索域后，图标改 48dp 线性放大镜（`CardTokens.cloudGray` 环 + 斜柄），正文 type_14「无匹配结果」，下补 type_12 可改检索条件建议位；实时空态现由书架槽 `EmptyStateCard` 承接，本批不重复造壳。
- **G-2 结果骨架屏（R-V-1476）**：现状 Loading 为三点 dots。方案：搜索域新增 `SearchSkeletonList`（6 行，24dp 图标位 + 60%/40% 文字条，`CardTokens.skeletonShade`），宿主 `LOADING` 分区由 dots 切骨架；需宿主接线后再落地，避免无宿主死件。
- **G-3 顶部 40dp 提示条（R-V-1477）**：搜索域无横幅构件。方案：宿主错误 / 通知横幅层落地，底 `shadowPressed`、字 `cinnabar`、type_12，右端 48dp 触控位；归书架浮层宿主批次。
- **G-4 2.0x 大字体行高 72dp（R-V-247）**：运行期无障碍缩放口径，无静态成员可改；方案：大字体帧纳入后续可访问性快照批次验证（56→72dp、两行折一行）。
- **G-5 高亮底圆角 tagRadius（R-V-1473）**：Compose `AnnotatedString` / `SpanStyle` 不支持片段级圆角背景；方案：命中段用 `drawBehind` 逐条绘 4dp 圆角暖金底，需配合行内文本布局测量，列二期。
- **G-6 r_8 / r_12 圆角成员（R-V-106）**：`ComponentPalette` 现有 4/16/20 三档；r_12 已由 `bubbleRadius` 承接，r_8 规格未指定落点，登记审计缺口，本域不新增圆角常量。
- **G-7 `SearchInputBar.kt` 无现役调用点**：宿主 `ShelfSearchOverlay` 内联 `BasicTextField`；本构件保留为规格参照 / 快照预览缝，待宿主回填时按同一签名接线。输入框内边距 sp_12（R-V-1468）随该回填一并对齐。

---

## 五、帧说明

- 文件：`screenshot/src/test/java/io/legado/app/ci/screenshot/SearchSnapshotPartA.kt`，Paparazzi `DeviceConfig.NEXUS_5`。
- 帧清单：
  1. `historyHotPanel`：历史 3 条（春秋 / 左传 / 庄子）+ 热门 3 条（论语 / 诗经 / 楚辞），`USAGE` 档暖金前置点；回调全空。
  2. `resultContent`：3 条文本结果（洛神赋 / 洛阳伽蓝记 / 陶渊明集），查询「洛」，命中段朱砂字 + 暖金 30% 底；`revealEnabled = false` 首帧落定；分页 `Idle` 脚注不渲染。
  3. `emptyFallback`：`SearchFallbackBody` 挂 `EMPTY_MESSAGE`，无动作按钮；空态兜底文案在位，不留白。
  4. `inputBarIdle`：输入栏空闲态，空词不绘清除叉；引导小字 12sp 云灰。
- 状态化口径：四个构件均为「展示模型 + lambda 回调」纯 Compose 形参，不依赖 ViewModel / Context / Room / 网络，注入缝直接可拍；无需为搜索屏另起 Application 桩。
- 出帧限制：本批禁本地编译，未跑 Paparazzi record / verify；帧画面以 CI 截图任务为准，基线图待首次 record 落库。

---

## 六、纪律自证

- 本地编译禁令：未执行 `gradlew` / `gradle` / `javac` / `kotlinc`；编译与单测结果以云端 CI 为准。
- 仓库操作禁令：未 checkout / worktree / merge / reset / 仓库内 `rm`（`rm -f` 仅按口径清临时索引 `idx-SR`）；未动 `refs/heads/main`；未 push 远端。
- 批次边界：未碰 `BookshelfScreen.kt`、`ui/components/list/`、`ui/components/dialog/`；未改既有测试期望、未放宽断言、未加 `@Ignore`、未删测试；`build.gradle` / 截图模块配置未改。
- 索引组装口径：`GIT_INDEX_FILE=docs/研究/接线/工作区/idx-SR` → `rm -f` 索引 → `git read-tree main` → 改动 / 新增件 `git hash-object -w` 后 `update-index --add --cacheinfo 100644,<blob>,<path>` → `git write-tree` → `git commit-tree $T -p main -m "..."`（单父）→ `git update-ref refs/heads/integ/SR $C`。
- 复扫命令：`git -c core.quotePath=false diff --name-only main refs/heads/integ/SR`。
- 色值 / 时长来源：改动色值转发 `ComponentPalette`（`COLOR_GLOW` 暖金 30%、`TEXT_PRIMARY/SECONDARY/ACCENT`、`COLOR_DIVIDER`）；时长 `DURATION_CARD` 对齐 `ComponentPalette.DURATION_CARD = 250`；未在搜索目录另造 hex 色值。
