# 写码 W340 · 批单三包：chapteridx2 / bookmet2 / kwic2

- 单号：W340（甲组纯计算，批单制一单三包）
- 落地日期：2026-12-05
- 仓库根：`/home/user/Doubao/chats/38454122521460994/legado`（全程绝对路径）
- 范围：仅 `core/a2` 下三个纯计算包；未碰 `app/ui`、`core/text`、`core/render`、`data_scripts`
- 包内结构（每包齐）：核心件 + 辅助件（数据模型 / 枚举）+ 统计画像件（`XxxStats2` 含 `companion object { val Empty }` 与 `snapshot()`）+ 同名 Test 件
- 三包互不 import，与既有 complete2 / snippet2 / graphrank2 / morph2 / radical2 / variant2 / timelabel2 / duration2 / offset2 / toc2 / punct2 / number2 / split2 / dedupe2 / encoding2 / sorter2 / filter2 / pagestat2 不同域

## §件头结论

- 新建 3 个互不 import 的纯计算包，共 12 个 `.kt`：main 9、test 3。
- 测试 45 条：每包 15 条，正例 / 边界 / 非法三类齐备；无 `@Ignore`，无仅 `assertNotNull` 占位断言，断言均给具体值或具体区间。
- 三包 main + test 内 `import android.` / `import androidx.` / `io.legado.app.ui` 命中为 0；三包互相 import 命中为 0。
- 纯函数 + 不可变 data class；不持线程、不做 IO、不读文件、无可变全局；三态用枚举 `Mark2` 表达，不散字符串。
- 判废 0；与既有同域实现并存作对照组，不删不改不跳过。

## §查重记录

### ① 目录名层

命令（开写前原文执行）：

```
find core app -type d | grep -iE 'chapteridx|chapterindex|bookmeta|bookmet|kwic|context?window'
```

原文输出：无命中，`exit=1`。

### ② 类名层（全仓、含测试）

命令：

```
grep -rn --include=*.kt -iE 'class .*(ChapterIndex|ChapterOffset|BookMeta|MetaCleaner|Kwic|ContextWindow)' core app
```

原文输出（同域语义命中摘记，逐行留痕）：

```
core/src/main/java/io/legado/app/core/a2/export2/Format.kt:67:data class BookMeta(
core/src/main/java/io/legado/app/core/book/catalog/BookMeta.kt:21:data class BookMeta(
core/src/main/java/io/legado/app/core/bubble/ContextAnchorResolver.kt:352:data class ContextWindow(
core/src/main/java/io/legado/app/core/cache/ChapterCacheEvictor.kt:142:        data class InvalidItem(val chapterIndex: Int, val bytes: Long, val reason: String) : EvictVerdict
core/src/main/java/io/legado/app/core/compute/ViewportTurnArbiter.kt:645:        data class Reached(val chapterIndex: Int, val pageIndex: Int, val crossed: List<String>) : WalkOutcome
core/src/main/java/io/legado/app/core/link/InlineRefResolver.kt:126:        data class CrossChapter(val targetChapterIndex: Int, val targetChapterNumber: Int) : JumpIntent
core/src/main/java/io/legado/app/core/text/layout/cache/PageKey.kt:9:data class PageRef(val chapterIndex: Int, val pageOrdinal: Int)
core/src/main/java/io/legado/app/core/text/layout/progress/BookTape.kt:43:    data class ChapterSpan(val chapterIndex: Int, val start: Int, val end: Int)
core/src/main/java/io/legado/app/core/text/layout/searchhit/Context.kt:29:    data class ContextWindow(
core/src/test/java/io/legado/app/core/meta/BookMetadataMergerTest.kt:22:class BookMetadataMergerTest {
app/src/main/java/io/legado/app/help/book/BookHelp.kt:59:internal data class ContentSaveKey(val bookUrl: String, val chapterIndex: Int)
app/src/main/java/io/legado/app/model/ReadBook.kt:198:    private data class PendingPdfJump(val bookUrl: String, val chapterIndex: Int, val pageIndex: Int)
app/src/test/java/io/legado/app/help/book/BookHelpChapterIndexContractTest.kt:11:class BookHelpChapterIndexContractTest {
```

### ③ HEAD 符号层

命令：

```
git -c core.quotepath=false ls-tree -r --name-only HEAD | grep -iE 'core/(a2|book|search)/'
```

原文输出：HEAD 内无 `a2/chapteridx2`、`a2/bookmet2`、`a2/kwic2` 路径；同域邻近为 `a2/chapter2/`（Slice / Validator）、`a2/meta2/`（Book / Merge / MetaStats）、`a2/searchidx2/`、`a2/snippet2/`、`a2/toc2/`、`a2/tocx2/`、`core/book/catalog/BookMeta.kt`、`core/search/HitSnippetCutter.kt`。

### ④ 远支 origin/green

命令：

```
git -c core.quotepath=false ls-tree -r --name-only origin/green | grep -iE 'a2/(chapteridx|bookmet|kwic)'
```

原文输出：无命中，`exit=1`。远支 `origin/green` 无同域路径。

### 查重判定

- ① 无目录命中；②③ 命中邻近语义（既有书目元数据、章节定位、检索上下文窗口实现）；④ 远支干净。
- 处置：本单三包一律以 `2` 后缀新包与既有实现并存，**不删、不改、不判废**。
- 对照组 11 项：
  1. `core/src/main/java/io/legado/app/core/book/catalog/BookMeta.kt`（书目元数据条目对照）
  2. `core/src/main/java/io/legado/app/core/a2/export2/Format.kt`（BookMeta 原始值 / 填充回执对照）
  3. `core/src/main/java/io/legado/app/core/a2/meta2/Book.kt`（元数据字段 PRESENT/MISSING/INVALID 状态对照包）
  4. `core/src/main/java/io/legado/app/core/a2/chapter2/Validator.kt`（章节切片区间校验对照包）
  5. `core/src/main/java/io/legado/app/core/a2/progress2/Locator.kt`（章节偏移定位对照）
  6. `core/src/main/java/io/legado/app/core/a2/searchidx2/`（倒排索引对照包）
  7. `core/src/main/java/io/legado/app/core/a2/snippet2/SnippetCutter.kt`（命中窗口半径切取对照包）
  8. `core/src/main/java/io/legado/app/core/search/HitSnippetCutter.kt`（检索片段切取与高亮裁决对照）
  9. `core/src/main/java/io/legado/app/core/text/layout/searchhit/Context.kt`（ContextWindow 章内上下文对照）
  10. `core/src/main/java/io/legado/app/core/bubble/ContextAnchorResolver.kt`（ContextWindow 锚点对照）
  11. `core/src/main/java/io/legado/app/core/a2/tocx2/`（目录树 / 漂移对照包）

## §三包契约（类名 + 函数签名）

### 包 1：`core/src/main/java/io/legado/app/core/a2/chapteridx2/`

辅助件 `Model.kt`：

- `enum class Mark2 { PLAIN, ASSUMED, CLAMPED, INVALID }`
- `data class RawChapter2(val title: String?, val offset: Int)`
- `data class ChapterEntry2(val index: Int, val title: String, val offset: Int, val mark: Mark2)`
- `data class ChapterHit2(val entry: ChapterEntry2, val ordinal: Int, val total: Int, val mark: Mark2)`
- `data class ChapterTable2(val entries: List<ChapterEntry2>, val duplicates: Map<String, List<ChapterEntry2>>)`

核心件 `ChapterIndex2.kt`：

- `object ChapterIndex2`
  - `fun build(raw: List<RawChapter2>, textLength: Int): ChapterTable2` —— 建表：缺失标题补位「第 N 章」标 ASSUMED；偏移越界钳回端点标 CLAMPED；顺序反转条目留痕标 INVALID。
  - `fun locate(table: ChapterTable2, query: Int): ChapterHit2?` —— 二分取偏移 <= query 的最后一条；早于首条返 null；回执带同名序号与总数。
  - `fun resolveOrdinal(table: ChapterTable2, title: String, ordinal: Int): ChapterEntry2?` —— 按归一化标题取第 ordinal 个同名条目；越界返 null。
  - `fun duplicateGroups(table: ChapterTable2): Map<String, List<ChapterEntry2>>` —— 重复标题分组视图。
  - `internal fun normalize(title: String): String` —— 去首尾空白、内部空白折叠。

统计画像件 `ChapterIdxStats2.kt`：

- `data class ChapterIdxStats2(rounds, buildCount, locateCount, resolveCount, duplicateGroupCount, assumedCount, clampedCount, invalidCount)`；`companion object { val Empty: ChapterIdxStats2 }`
- `class ChapterIdxStats2Recorder { fun recordBuild(table: ChapterTable2); fun recordLocate(hit: ChapterHit2?); fun recordResolve(entry: ChapterEntry2?); fun snapshot(): ChapterIdxStats2 }`

### 包 2：`core/src/main/java/io/legado/app/core/a2/bookmet2/`

辅助件 `Model.kt`：

- `enum class Mark2 { PLAIN, ASSUMED, CLAMPED, INVALID }`
- `enum class Confidence2 { HIGH, MEDIUM, LOW, NONE }`（与三态标记正交）
- `data class CleanedTitle2(val title: String, val mark: Mark2, val confidence: Confidence2)`
- `data class CleanedAuthor2(val author: String, val strippedSuffix: String?, val mark: Mark2, val confidence: Confidence2)`
- `data class VolumeRef2(val series: String?, val volume: Int?, val volumeLabel: String?, val mark: Mark2, val confidence: Confidence2)`
- `data class MetaField2(val raw: String, val cleaned: String, val confidence: Confidence2, val mark: Mark2)`

核心件 `MetaCleaner2.kt`：

- `object MetaCleaner2`
  - `fun cleanTitle(raw: String?): CleanedTitle2` —— 空白折叠 + 剥一层成对括号 / 引号；空白判 INVALID / NONE。
  - `fun cleanAuthor(raw: String?): CleanedAuthor2` —— 剥前缀标签、拆多作者、逐段去角色后缀后回连；留痕首个剥离后缀。
  - `fun parseVolume(raw: String?): VolumeRef2` —— 识别「第 X 卷/册/部/辑/集/篇」「Vol.N」「卷 N」「上/中/下」；无标记按单行本推定。
  - `fun assessField(raw: String, cleaned: String): MetaField2` —— 字段置信标注四档。
  - `internal fun chineseToInt(s: String): Int?` —— 中文数字（百以内）解析。

统计画像件 `BookMetStats2.kt`：

- `data class BookMetStats2(rounds, titleCount, authorCount, volumeCount, fieldCount, assumedCount, clampedCount, invalidCount)`；`companion object { val Empty: BookMetStats2 }`
- `class BookMetStats2Recorder { fun recordTitle(result: CleanedTitle2); fun recordAuthor(result: CleanedAuthor2); fun recordVolume(result: VolumeRef2); fun recordField(result: MetaField2); fun snapshot(): BookMetStats2 }`

### 包 3：`core/src/main/java/io/legado/app/core/a2/kwic2/`

辅助件 `Model.kt`：

- `enum class Mark2 { PLAIN, ASSUMED, CLAMPED, INVALID }`
- `data class KwicWindow2(val start: Int, val end: Int, val mark: Mark2)`（半开 `[start, end)`，`length` 只读）
- `data class KwicHit2(val left: String, val match: String, val right: String, val windowStart: Int, val windowEnd: Int, val headTrim: Boolean, val tailTrim: Boolean, val mark: Mark2)`

核心件 `Kwic2.kt`：

- `object Kwic2`
  - `const val ELLIPSIS: String = "…"`
  - `fun window(text: String, matchStart: Int, matchEnd: Int, leftN: Int, rightN: Int): KwicWindow2` —— 前后各取 n 字；负字数钳 0 标 CLAMPED；边界截断留痕。
  - `fun render(text: String, matchStart: Int, matchEnd: Int, leftN: Int, rightN: Int): KwicHit2` —— 切前段 / 命中段 / 后段原文 + 双侧截断留痕。
  - `fun displayLeft(hit: KwicHit2): String` —— 首侧截断时省略号插左侧。
  - `fun displayRight(hit: KwicHit2): String` —— 尾侧截断时省略号插右侧。
  - `fun mergeWindows(windows: List<KwicWindow2>): List<KwicWindow2>` —— 重叠 / 相接合并；INVALID 与零长段剔除。
  - `internal fun alignStart(text: String, index: Int): Int` / `internal fun alignEnd(text: String, index: Int): Int` —— 代理对字符边界对齐。

统计画像件 `KwicStats2.kt`：

- `data class KwicStats2(rounds, windowCount, hitCount, mergeCount, assumedCount, clampedCount, invalidCount)`；`companion object { val Empty: KwicStats2 }`
- `class KwicStats2Recorder { fun recordWindow(w: KwicWindow2); fun recordHit(h: KwicHit2); fun recordMerge(merged: List<KwicWindow2>); fun snapshot(): KwicStats2 }`

## §45 条测试清单

### chapteridx2 · `ChapterIdx2Test.kt`（15）

1. `buildPlainEntries` —— 三条正常章节入表，标题偏移原样保留，全 PLAIN。
2. `locateFirstChapter` —— 偏移 0 落首章。
3. `locateMiddleChapter` —— 偏移 15 落第二章区间 [12,30)。
4. `locateAtChapterBoundary` —— 偏移等于第二章章首，归第二章。
5. `resolveOrdinalDuplicate` —— 两条同名「楔子」，序号 1 取第二条。
6. `duplicateGroupsDetected` —— 重复分组仅收录同名组，组大小 2。
7. `uniqueTitleTotalOne` —— 独标题回执总数 1、序号 0。
8. `missingTitleFilledAssumed` —— null / 空白标题补位「第 N 章」，ASSUMED。
9. `offsetNegativeClamped` —— 负偏移钳回 0，CLAMPED。
10. `offsetBeyondTextLengthClamped` —— 偏移超全文长度钳回 textLength，CLAMPED。
11. `locateBeforeFirstReturnsNull` —— query 早于首章偏移，返 null。
12. `locateEmptyTableReturnsNull` —— 空目录表定位返 null。
13. `adjacentEqualOffsetsPickRightmost` —— 等偏移两条，定位取右侧条目。
14. `offsetOrderViolationInvalid` —— 偏移早于上一条，留痕标 INVALID。
15. `resolveOrdinalOutOfRangeAndSnapshot` —— 序号越界返 null；快照三态分桶对账。

### bookmet2 · `BookMet2Test.kt`（15）

1. `cleanTitlePlain` —— 仅首尾空白，逐字一致 HIGH / PLAIN。
2. `cleanTitleStripsWrappers` —— 剥书名号，记 LOW。
3. `cleanTitleCollapsesWhitespace` —— 内部多空白折叠单空格，记 MEDIUM。
4. `cleanTitleBlankInvalid` —— null 与空白书名判 INVALID / NONE。
5. `cleanAuthorPlain` —— 作者名无前后缀，逐字一致 HIGH。
6. `cleanAuthorStripsZhuSuffix` —— 剥离单字后缀「著」。
7. `cleanAuthorStripsEditorSuffix` —— 长后缀「主编」优先于「编」剥离。
8. `cleanAuthorStripsPrefix` —— 剥「作者：」前缀。
9. `cleanAuthorMultipleSplit` —— 多作者拆分回连，后缀留痕。
10. `cleanAuthorBlankInvalid` —— null / 空白作者判 INVALID / NONE。
11. `parseVolumeChineseChapter` —— 「三体·第三部」解析系列名与卷号 3。
12. `parseVolumeVolArabic` —— 「指环王 Vol.2」解析卷号 2。
13. `parseVolumeShangXia` —— 「上」归卷 1，标签保留原文。
14. `parseVolumeNoMarkerAssumed` —— 无卷序标记按单行本推定，ASSUMED / LOW。
15. `assessFieldLevelsAndSnapshot` —— 置信四档对账；快照三态分桶。

### kwic2 · `Kwic2Test.kt`（15）

1. `renderPlainMiddle` —— 中段命中左右各取 2 字，双侧不截断 PLAIN。
2. `renderLeftBoundaryClamped` —— 前侧不足，首侧截断留痕，前段补省略号位。
3. `renderRightBoundaryClamped` —— 后侧不足，尾侧截断留痕，后段补省略号位。
4. `renderMatchExtracted` —— 命中段原样取自文本。
5. `zeroRadiusWindowOnlyMatch` —— 左右字数 0，窗口只含命中本身。
6. `negativeRadiusClamped` —— 负字数钳 0，CLAMPED。
7. `matchStartNegativeInvalid` —— 命中起点为负，零长窗口 INVALID。
8. `matchEndBeyondLengthInvalid` —— 命中终点超长，INVALID。
9. `matchStartAfterEndInvalid` —— 起点晚于终点，INVALID。
10. `emptyTextInvalid` —— 空文本切窗 INVALID。
11. `mergeOverlapping` —— 两段重叠窗口合并为一段。
12. `mergeTouching` —— 端点相接允许合并为一段。
13. `mergeDisjointKeptSeparate` —— 相离两段不强行合并，保留两段。
14. `mergeDropsInvalid` —— INVALID 与零长段剔除，合法段保留。
15. `surrogatePairNotSplitAndSnapshot` —— 代理对（emoji）不切开；快照三态分桶对账。

## §四闸末行原文

```
KOTLIN-LINT: PASS（12 个文件；静态扫描无未用导入、无平台类型引用，实跑待 CI）
✓ core 纯净：9 个 main .kt 无平台/androidx 与 ui 反向依赖
✓ core 纯净：3 个 test .kt 无平台/androidx 与 ui 反向依赖
ORPHAN-ENTRIES: PASS（扫描声明 23 个，孤儿 0）
LINE-BUDGET: DONE（12 件，超档 0；只报不拦，档位以派单 R 为准）
```

## §三态说明

三包共用同一套四值枚举 `Mark2`（包内各自声明，不跨包引用）：

- `PLAIN`：正常建表 / 正常清洗 / 正常切窗，无推定、钳制、非法情形。
- `ASSUMED`：兜底推定态。chapteridx2 中缺失标题按章序补位「第 N 章」；bookmet2 中卷序标记缺失按单行本推定；kwic2 预留档位供上层默认字数口径。
- `CLAMPED`：越界钳制态。章节偏移为负 / 超全文长度夹回端点；kwic2 负字数钳 0、请求字数超出文本边界夹回；bookmet2 预留档位。
- `INVALID`：非法输入态。顺序反转条目、空白书名 / 作者、空文本、命中起点为负、终点超长、起点晚于终点、同名序号越界不另立回执；非法结果不进正式标签与窗口。

另：bookmet2 的 `Confidence2`（HIGH / MEDIUM / LOW / NONE）是字段置信度，与三态标记正交，不混用。

## §二阶与三阶影响

- 二阶（直接接口面）：三包均为纯函数入口，入参不可变 data class、出参只读回执；目录页、书目导入、检索结果列表只需调用 `ChapterIndex2` / `MetaCleaner2` / `Kwic2` 对象方法，不感知内部累加器与快照。统计画像件独立累计，不污染单次回执。
- 二阶（与对照包隔离）：本单包名、类名均带 `2` 后缀，与 `chapter2`、`meta2`、`searchidx2`、`snippet2`、`tocx2` 及 `core/book`、`core/search` 既有实现无符号重叠；上层可逐包灰度对照口径，旧包不删不判废。职责边界：章节正文切分与排版归上层引擎，本包只做偏移表与定位；书目库同名消歧归上层，本包只做字符串规整；检索召回排序归 `SearchRecallRanker`，本包只做窗口切片与合并。
- 三阶（长期维护）：补位文案、后缀表、卷序正则、省略号文案均为显式口径，策略调参不改内核；三态枚举把「推定 / 钳制 / 非法」从字符串散点收敛为类型约束，新增边界情形时编译器可兜底检查。
- 三阶（边界兜底完备性）：空目录、负偏移、贴尾偏移、等偏移、顺序反转、空白标题、多作者、空包装书名、无卷序标记、空文本、负半径、区间反转、相离 / 相接 / 重叠窗口、代理对切分均有显式口径，不留空白态与崩溃路径；除零 / 越界下标在切片前先做合法性收口。

## §未验证项

- 未本地编译（禁跑 gradlew / gradle / javac / kotlinc）；单测未在 JVM 实跑，编译与测试结果待云端 CI `green-next` 验证。
- 统计画像件的跨轮累计口径仅由单测快照断言覆盖，未接真实上层流量校验分布。
- 卷序中文数字解析只覆盖百以内；作者角色后缀表未含方言 / 外文笔名变体；KWIC 对齐仅处理代理对边界，未做换行 / 标点段界偏好（段界口径归对照件 HitSnippetCutter）。

---

域: core/a2/chapteridx2,core/a2/bookmet2,core/a2/kwic2
未验证: 编译+单测，待 green-next
state: 待验

RECEIPT: W340 | 新建 12 | 测试 45 条 | 判废 0 | 对照组 11
