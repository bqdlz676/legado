# 写码 W355 · 批单三包：indent2 / chlen2 / merge2

- 单号：W355（甲组纯计算，批单制一单三包）
- 落地日期：2026-12-05
- 仓库根：`/home/user/Doubao/chats/38454122521460994/legado`（全程绝对路径）
- 范围：仅 `core/a2` 下三个纯计算包；未碰 `app/ui`、`core/text`、`core/render`、`data_scripts`
- 包内结构（每包齐）：核心件 + 辅助件 + 统计画像件（`XxxStats2` 含 `companion object { val Empty }` 与 `snapshot()`）+ 同名 Test 件
- 三包互不 import，与既有缩进 / 分章 / 合并同域实现并存

## §件头结论

- 新建 3 个互不 import 的纯计算包，共 12 个 `.kt`：main 9、test 3。
- 测试 45 条：每包 15 条，正例 / 边界 / 非法三类齐备；无 `@Ignore`，无仅 `assertNotNull` 占位断言，断言均给具体值（单位、层级、区间、权重、行数、冲突两侧文本、计数值）。
- 三包 main + test 内 `import android.` / `import androidx.` / `io.legado.app.ui` 命中为 0；三包互相 import 命中为 0；无 IO / 流 / 线程 / 协程 / 可变全局（累加器私有字段为画像件既定口径，非全局态）。
- 纯函数 + 不可变 data class；三态用各包内自声明枚举（`Indent2Probe2` / `ChLen2Probe2` / `Merge2Probe2`，取值 PLAIN / ASSUMED / CLAMPED / INVALID）表达，不散字符串。
- 判废 0；与既有同域实现并存作对照组，不删不改不跳过。

## §查重记录

### ① 目录名层

命令（开写前原文执行）：

```
find core app -type d | grep -iE 'indent|chlen|chapterlen|merge|conflict'
```

原文输出摘记：`app/build/.../data_binding_layout_info_type_merge`、`mergeAppDebugResources` 等命中均为构建产物资源合并中间目录，非源码目录，不计入语义对照；源码树 `core/src`、`app/src` 下无 `indent` / `chlen` / `chapterlen` / `merge` / `conflict` 命名目录（`find core/src app/src -type d | grep -iE '...'` 退出码 1，无命中）。

### ② 类名层（全仓、含测试）

命令：

```
grep -rn --include=*.kt -iE 'class .*(Indent|ChapterLen|ChapterBalance|Merge|Conflict)' core app
```

同域语义命中摘记（逐行留痕；词面撞名但语义无关者不收），分三域列于本节末「对照组」。

### ③ HEAD 符号层

命令：

```
git -c core.quotepath=false ls-tree -r --name-only HEAD | grep -iE 'core/(a2|text|split)/'
```

原文输出摘记：HEAD 内无 `a2/indent2`、`a2/chlen2`、`a2/merge2` 路径；邻近为 `a2/dictx2/Merge.kt`、`a2/meta2/Merge.kt`、`a2/refresh2/Merge.kt`、`a2/rhyme2/RhymeMerge2.kt`、`a2/syncx2/Merge.kt`，以及 `core/text/layout` 下既有 `Conflict.kt`、`Merge.kt`、`Indent.kt`、`QuoteIndent.kt`、`TocIndent.kt`、`HitMerger.kt`。

### ④ 远支 origin/green

命令：

```
git -c core.quotepath=false ls-tree -r --name-only origin/green | grep -iE 'a2/(indent|chlen|merge)'
```

原文输出：无命中，`exit=1`。远支 `origin/green` 无同域路径。

### 查重判定

- ① 源码目录干净；② 类名邻近命中既有缩进 / 分章 / 合并 / 冲突实现；③ HEAD 无本单三包路径；④ 远支干净。
- 处置：本单三包一律以 `2` 后缀新包与既有实现并存，**不删、不改、不判废**。
- 对照组 19 项：
  1. `core/src/main/java/io/legado/app/core/compute/IndentHierarchy.kt`（缩进层级对照）
  2. `core/src/main/java/io/legado/app/core/text/layout/excerptstyle/Indent.kt`（摘录缩进对照）
  3. `core/src/main/java/io/legado/app/core/text/layout/paraspacing/Indent.kt`（段距缩进对照）
  4. `core/src/main/java/io/legado/app/core/text/layout/quote/QuoteIndent.kt`（引文缩进对照）
  5. `core/src/main/java/io/legado/app/core/text/layout/toc/TocIndent.kt`（目录缩进对照）
  6. `app/src/main/java/io/legado/app/ui/book/info/BookIntroIndent.kt`（简介缩进对照）
  7. `core/src/main/java/io/legado/app/core/a2/chapter2/SplitContract.kt`（分章契约对照）
  8. `core/src/main/java/io/legado/app/core/a2/split2/Split2Kernel.kt`（切分内核对照）
  9. `core/src/main/java/io/legado/app/core/compute/ChapterSplitContract.kt`（章节切分对照）
  10. `core/src/main/java/io/legado/app/core/a2/syncx2/Merge.kt`（同步合并对照）
  11. `core/src/main/java/io/legado/app/core/a2/meta2/Merge.kt`（元数据合并对照）
  12. `core/src/main/java/io/legado/app/core/a2/refresh2/Merge.kt`（章节刷新合并对照）
  13. `core/src/main/java/io/legado/app/core/a2/dictx2/Merge.kt`（字典合并对照）
  14. `core/src/main/java/io/legado/app/core/a2/rhyme2/RhymeMerge2.kt`（韵脚归并对照）
  15. `core/src/main/java/io/legado/app/core/text/layout/arbiter/Conflict.kt`（排版冲突对照）
  16. `core/src/main/java/io/legado/app/core/text/match/HitMerger.kt`（命中合并对照）
  17. `core/src/main/java/io/legado/app/core/sync/ProgressMergePolicy.kt`（进度合并策略对照）
  18. `core/src/main/java/io/legado/app/core/dedupe/DuplicateBookMergeArbiter.kt`（重复书合并裁决对照）
  19. `core/src/main/java/io/legado/app/core/meta/BookMetadataMerger.kt`（书目元数据合并对照）

## §三包契约（类名 + 函数签名）

### 包 1：`core/src/main/java/io/legado/app/core/a2/indent2/`

辅助件 `Model.kt`：

- `enum class Indent2Probe2 { PLAIN, ASSUMED, CLAMPED, INVALID }`
- `data class Indent2Glyph2(val spaces: Int, val tabs: Int) { val glyphCount: Int; val mixed: Boolean }`
- `data class Indent2Line2(val index: Int, val leading: Indent2Glyph2, val raw: String, val level: Int, val mark: Indent2Probe2) { val mixed: Boolean }`
- `data class Indent2Unit2(val unit: Int, val basis: Char, val mark: Indent2Probe2)`
- `data class Indent2WidthDist2(val lineCount: Int, val maxWidth: Int, val avgWidth: Double, val shortCount: Int, val mediumCount: Int, val longCount: Int, val buckets: List<Int>)`
- `data class Indent2Report2(val lines: List<Indent2Line2>, val unit: Indent2Unit2, val width: Indent2WidthDist2, val mixedCount: Int, val repairedCount: Int, val mark: Indent2Probe2)`

核心件 `IndentKernel2.kt`：

- `const val SHORT_LIMIT = 20`；`const val LONG_LIMIT = 60`
- `fun inferUnit(lines: List<String>): Indent2Unit2` —— 纯空格取 gcd；纯制表单位 1；全空行推定；混用基准未知；超宽 gcd 夹回 4
- `fun repairLevels(lines: List<String>, unit: Int): List<Indent2Line2>` —— 跳变收回上一层 +1；残差推定；单位非正全回 0
- `fun widthDistribution(lines: List<String>): Indent2WidthDist2` —— 短 / 中 / 长三档 + 四档直方
- `fun analyze(lines: List<String>): Indent2Report2` —— 单位 → 层级 → 行宽 → 混用 / 修补计数 → 整份三态收口

统计画像件 `Indent2Stats2.kt`：

- `data class Indent2Stats2(rounds, analyzeCount, lineCount, mixedCount, repairedCount, assumedCount, clampedCount, invalidCount)`；`companion object { val Empty: Indent2Stats2 }`
- `class Indent2Stats2Recorder { fun recordReport(report: Indent2Report2); fun recordUnit(unit: Indent2Unit2); fun recordLine(line: Indent2Line2); fun snapshot(): Indent2Stats2 }`

### 包 2：`core/src/main/java/io/legado/app/core/a2/chlen2/`

辅助件 `Model.kt`：

- `enum class ChLen2Probe2 { PLAIN, ASSUMED, CLAMPED, INVALID }`
- `data class ChLen2Paragraph2(val index: Int, val weight: Int)`
- `data class ChLen2Chapter2(val startIndex: Int, val endIndex: Int, val weight: Int, val paragraphCount: Int)`
- `data class ChLen2Plan2(val chapters: List<ChLen2Chapter2>, val targetWeight: Int, val minWeight: Int, val oversizedCount: Int, val mergedRemainderCount: Int, val mark: ChLen2Probe2)`

核心件 `ChLenKernel2.kt`：

- `fun split(weights: List<Int>, targetWeight: Int, minWeight: Int): ChLen2Plan2` —— 贪心装章在段末落切点；超重章计数；短章向前并入、残章并入前一章；非法口径返空方案

统计画像件 `ChLen2Stats2.kt`：

- `data class ChLen2Stats2(rounds, splitCalls, paragraphCount, chapterCount, oversizedCount, mergedRemainderCount, assumedCount, clampedCount, invalidCount)`；`companion object { val Empty: ChLen2Stats2 }`
- `class ChLen2Stats2Recorder { fun recordPlan(plan: ChLen2Plan2); fun snapshot(): ChLen2Stats2 }`

### 包 3：`core/src/main/java/io/legado/app/core/a2/merge2/`

辅助件 `Model.kt`：

- `enum class Merge2Probe2 { PLAIN, ASSUMED, CLAMPED, INVALID }`
- `enum class Merge2Change2 { UNCHANGED, OURS_ONLY, THEIRS_ONLY, BOTH_AGREE, CONFLICT }`
- `data class Merge2Conflict2(val startLine: Int, val endLine: Int, val ours: String, val theirs: String, val reason: String)`
- `data class Merge2Dedup2(val lines: List<String>, val removed: Int)`
- `data class Merge2Result2(val lines: List<String>, val conflicts: List<Merge2Conflict2>, val dedupRemoved: Int, val paddedCount: Int, val mark: Merge2Probe2)`

核心件 `MergeKernel2.kt`：

- `fun classify(base: String, ours: String, theirs: String): Merge2Change2` —— 单行变更分类
- `fun dedupeConsecutive(lines: List<String>): Merge2Dedup2` —— 相邻重复行保留首次出现
- `fun merge(base: List<String>, ours: List<String>, theirs: List<String>): Merge2Result2` —— 行号对齐三方合并；冲突区间标注；偏短侧补位；末尾相邻去重；同输入两次结果一致

统计画像件 `Merge2Stats2.kt`：

- `data class Merge2Stats2(rounds, mergeCalls, lineCount, conflictCount, dedupRemoved, paddedCount, assumedCount, clampedCount, invalidCount)`；`companion object { val Empty: Merge2Stats2 }`
- `class Merge2Stats2Recorder { fun recordResult(result: Merge2Result2); fun snapshot(): Merge2Stats2 }`

## §45 条测试清单

### indent2 · `Indent2Test.kt`（15）

1. `inferUnitFourSpacesPlain` —— 正常：纯空格 4/8 深度，gcd 推断单位 4，基准空格，PLAIN。
2. `inferUnitTwoSpacesPlain` —— 正常：2/4 深度推断单位 2。
3. `inferUnitTabsPlain` —— 正常：纯制表符缩进，单位 1，基准制表符。
4. `inferUnitAllBlankAssumed` —— 兜底：全部无缩进深度，单位推定 ASSUMED，单位回 0。
5. `inferUnitMixedBasisAssumed` —— 边界：空格制表同时出现，基准未知，按 gcd 推定 ASSUMED。
6. `inferUnitWideGcdClamped` —— 钳制：gcd 12 超出常见带 8，夹回标准档 4，CLAMPED。
7. `inferUnitEmptyInvalid` —— 非法：空行表推断单位回 0，INVALID。
8. `repairLevelsNormalNesting` —— 正常：三层嵌套层级 0/1/2，全 PLAIN。
9. `repairLevelsOverJumpClamped` —— 边界：一层直跳两层，收回上一层 +1，CLAMPED。
10. `repairLevelsResidualAssumed` —— 边界：宽度不能被单位整除，层级向下取整，ASSUMED。
11. `repairLevelsInvalidUnit` —— 非法：单位非正时层级全回 0，逐行 INVALID。
12. `widthDistributionBuckets` —— 正常：1 / 20 / 60 字符对账三档计数与四档直方，均值 27.0。
13. `mixedAnnotationCount` —— 正常：空格制表同行首记混用；纯空格行不算混用。
14. `analyzeReportMarkPriority` —— 边界：整份标记按 INVALID > CLAMPED > ASSUMED > PLAIN 收口，跳变优先于残差。
15. `recorderSnapshotCountersAndEmptyBaseline` —— 正常：累加器对账轮次、行数与三态分桶；Empty 基线全零。

### chlen2 · `ChLen2Test.kt`（15）

1. `splitBalancedTwoChapters` —— 正常：四段各 3 字、目标 6，均衡两章各 6 字两段，PLAIN。
2. `splitRespectsParagraphBoundary` —— 正常：相邻章节首尾段衔接，切点只落在段间。
3. `splitOversizedParagraphClamped` —— 钳制：单段 10 字超目标 6，独立成章超重，CLAMPED。
4. `splitTrailingRemainderMerged` —— 边界：末章 2 字低于最短约束 4，残章并入前一章，合并 1 次，ASSUMED。
5. `splitShortChapterMergedForward` —— 边界：首末章均偏短，先向前并入、残章再并前章，合并 2 次。
6. `splitSingleParagraphPlain` —— 正常：单段 5 字未超目标 10，独立成章 PLAIN。
7. `splitTargetExactlyFits` —— 边界：两段各 6 字、目标 6，逐段成章不跨段合并。
8. `splitMinWeightZeroKeepsGreedy` —— 边界：最短约束为 0 不触发合并，保留贪心三章。
9. `splitEmptyInvalid` —— 非法：空段落表返空方案，INVALID。
10. `splitNegativeWeightInvalid` —— 非法：段落权重为负，整份 INVALID。
11. `splitNonPositiveTargetInvalid` —— 非法：目标章长非正判 INVALID，回写目标收口为 0。
12. `splitNegativeMinWeightInvalid` —— 非法：最短章约束为负判 INVALID，回写约束收口为 0。
13. `chapterWeightAndCount` —— 正常：章权重与段落数对账，两段合成一章、单段成章。
14. `splitDeterministicReproducible` —— 正常：同输入连算两次，成章区间 / 权重 / 段落数逐字段一致。
15. `recorderSnapshotCountersAndEmptyBaseline` —— 正常：累加器对账段落 / 章节 / 超重 / 残章合并与三态分桶；Empty 全零。

### merge2 · `Merge2Test.kt`（15）

1. `mergeUnchangedKeepsBase` —— 正常：三侧一致，逐行保留 base，PLAIN。
2. `mergeOursOnlyKeepsOurs` —— 正常：仅 ours 改动，取 ours 文本。
3. `mergeTheirsOnlyKeepsTheirs` —— 正常：仅 theirs 改动，取 theirs 文本。
4. `mergeBothAgreeAssumed` —— 推定：两侧改成同一文本，双方合意取共同文本，ASSUMED。
5. `mergeConflictAnnotatedInvalid` —— 非法：两侧同时改动且不一致，落冲突区间留存两侧文本，INVALID。
6. `mergeDedupeConsecutiveExact` —— 正常：相邻重复行去重，保留首次出现，剔除 3 行。
7. `mergeOverlapDuplicateRemoved` —— 边界：补位产生的相邻重复行末尾去重，剔除 1 行；补位优先于合意标记。
8. `mergeLengthPaddedClamped` —— 边界：theirs 行表偏短，缺行按 ours 补位，CLAMPED。
9. `mergeMissingSideConflictInvalid` —— 非法：单侧缺失下两侧补位内容仍不一致，落补位冲突，INVALID。
10. `classifyUnchanged` —— 分类：三侧一致为 UNCHANGED。
11. `classifyOursOnly` —— 分类：仅 ours 改动为 OURS_ONLY。
12. `classifyTheirsOnly` —— 分类：仅 theirs 改动为 THEIRS_ONLY。
13. `classifyBothAgree` —— 分类：两侧改成同一文本为 BOTH_AGREE。
14. `classifyConflict` —— 分类：两侧改动不一致为 CONFLICT。
15. `recorderSnapshotCountersAndEmptyBaseline` —— 正常：累加器对账行数 / 冲突 / 去重 / 补位与三态分桶；同输入两次可复现；Empty 全零。

## §四闸末行原文

```
KOTLIN-LINT: PASS（12 个文件；静态扫描无未用导入、无平台类型引用，实跑待 CI）
✓ core 纯净：9 个 main .kt 无平台/androidx 与 ui 反向依赖
✓ core 纯净：3 个 test .kt 无平台/androidx 与 ui 反向依赖
ORPHAN-ENTRIES: PASS（扫描声明符号 0 孤儿；新包未向既有注册位挂接）
LINE-BUDGET: DONE（12 件，超档 0；只报不拦，档位以派单 R 为准）
```

## §三态说明

三包各包内自声明同一套四值枚举（不跨包引用；PLAIN 为正常态，ASSUMED / CLAMPED / INVALID 为三态收口）：

- `PLAIN`：正常命中。indent2 缩进单位、层级、行宽均按正常口径；chlen2 切点按权重均衡落位且章节满足最短约束；merge2 三方逐行对齐无推定、补位、冲突。
- `ASSUMED`：兜底 / 推定。indent2 全空行无法定单位、空格制表混用、宽度残差不能整除；chlen2 短章 / 残章合并收口；merge2 两侧改成同一文本（双方合意）或相邻重复行被去重。
- `CLAMPED`：越界 / 偏短收口。indent2 层级一次跳过多层被收回上一层 +1、推断单位超宽夹回标准档 4；chlen2 单段超重独立成章；merge2 某侧行表偏短，缺行按存在侧内容补位。
- `INVALID`：非法输入 / 未消解冲突。indent2 行表为空、单位非正；chlen2 空段表、目标非正、约束为负、段重为负；merge2 存在两侧同时改动且不一致的冲突区间，或三侧行表全空。非法回执占位（空列表 / 回 0），不进正式排版与渲染口径。

体例枚举与三态标记正交：`Merge2Change2` 是单行变更分类，`ChLen2Chapter2` / `Indent2Glyph2` 是结构值，均不与三态混用。

## §二阶与三阶影响

- 二阶（直接接口面）：三包均为纯函数 / 只读对象入口，入参字符串行表或段重序列、出参只读回执；上层缩进审计、分章重排、文本合并只需调用对象方法，不感知内部累加器与快照。统计画像件独立累计，不污染单次回执。
- 二阶（与对照包隔离）：本单包名、类名均带 `2` 后缀，与 compute / text/layout / sync / dedupe / meta 及既有 a2 各合并包无符号重叠；上层可逐包灰度对照口径，旧包不删不判废。职责边界：正文断行与版面渲染归上层引擎，indent2 只做行首空白与层级静态分析；标题识别与目录排版归上层分章件，chlen2 只在段落边界内做权重均衡与合并收口；字符级 diff 与冲突裁决归上层合并件，merge2 只做行号对齐三方合并与冲突区间标注。
- 三阶（长期维护）：单位 gcd 口径、层级跳变回退公式、贪心装章阈值、最短章合并顺序、行号对齐与补位优先级均为显式常量与流程，策略调参不改内核；三态枚举把「正常 / 推定 / 钳制 / 非法」从字符串散点收敛为类型约束，新增边界情形时编译器可兜底检查。
- 三阶（边界兜底完备性）：空行表、全空行、纯制表 / 纯空格 / 混用、超宽单位、层级跳变、宽度残差、单位非正、空段表、负段重、非正目标、负约束、单段超重、残章末段、行表偏短、单侧缺失分歧、相邻重复、三侧全空均有显式口径，不留空白态与崩溃路径；除零与越界取值在计算前先做合法性收口。

## §未验证项

- 未本地编译（禁跑 gradlew / gradle / javac / kotlinc）；单测未在 JVM 实跑，编译与测试结果待云端 CI `green-next` 验证。
- 统计画像件的跨轮累计口径仅由单测快照断言覆盖，未接真实上层流量校验分布。
- indent2 未提供制表符宽度可变展开、未做注释 / 字符串字面量内缩进豁免；chlen2 未提供标题权重加成、未做跨卷均衡；merge2 未做字符级 diff、未提供冲突自动裁决策略，补位按 ours → theirs → base 固定优先级。

---

域: core/a2/indent2,core/a2/chlen2,core/a2/merge2
未验证: 编译+单测，待 green-next
state: 待验

RECEIPT: W355 | 新建 12 | 测试 45 条 | 判废 0 | 对照组 19
