# 写码 W339 · 批单三包：sorter2 / filter2 / pagestat2

- 单号：W339（甲组纯计算）
- 落地日期：2026-12-05
- 仓库根：`/home/user/Doubao/chats/38454122521460994/legado`
- 范围：仅 `core/a2` 下三个纯计算包；未碰 `app/ui`、`core/text`、`core/render`、`data_scripts`
- 包内结构（每包齐）：核心件 + 辅助件（数据模型 / 枚举 / 密封族）+ 统计画像件（`XxxStats2` 含 `companion object { val Empty }` 与 `snapshot()`）+ 同名 Test 件

## §件头结论

- 新建 3 个互不 import 的纯计算包，共 12 个 `.kt`：main 9、test 3。
- 测试 45 条：每包 15 条，正例 / 边界 / 非法三类齐备；无 `@Ignore`，无仅 `assertNotNull` 占位断言，断言均给具体值或具体区间。
- 三包 main 内 `import android.` / `import androidx.` / `io.legado.app.ui` 命中为 0；三包互相 import 命中为 0。
- 纯函数 + 不可变 data class / 密封族；不持线程、不做 IO、不读文件、无可变全局；三态用枚举表达，不散字符串。
- 排序件平台依赖仅限 `java.util.Comparator`；分页件仅用 `kotlin.math.floor` 标准库。
- 判废 0；与既有同域实现并存作对照组。

## §查重记录

### 1) 目录名层

命令：

```
find core app -type d | grep -iE 'sorter|filter|pagestat|paging|capacity'
```

写码前原文输出（此时三包目录尚未创建）：

```
[exit=1]
```

写码后复扫，命中目录全部为本单新建：

```
core/src/main/java/io/legado/app/core/a2/filter2
core/src/main/java/io/legado/app/core/a2/pagestat2
core/src/main/java/io/legado/app/core/a2/sorter2
core/src/test/java/io/legado/app/core/a2/filter2
core/src/test/java/io/legado/app/core/a2/pagestat2
core/src/test/java/io/legado/app/core/a2/sorter2
[exit=0]
```

### 2) 类名层（全仓、含测试）

命令：

```
grep -rn --include=*.kt -iE 'class .*(Sorter|StableSort|Filter|Predicate|PageStat|PageCapacity)' core app
```

既有同域语义命中摘记（本单新件另列，不计入对照）：

```
core/src/main/java/io/legado/app/core/a2/recall2/Filter.kt:28:data class FilterResult(
core/src/main/java/io/legado/app/core/compute/PaginationBudget.kt:138:data class PageCapacity(
core/src/main/java/io/legado/app/core/perf/SkyDegradeLadder.kt:194:        data class NoFrames(val filteredInvalidFrames: Int, val reason: String) : SkyLadderVerdict
core/src/main/java/io/legado/app/core/sky/StarCardPlanner.kt:144:    data class FilteredTrail(val code: String, val detail: String)
```

### 3) 符号层 HEAD（不受工作区污染影响）

命令：

```
git -c core.quotepath=false ls-tree -r --name-only HEAD | grep -iE 'core/(a2|text|render)/'
```

本单三包路径在 HEAD 内复扫：

```
[exit=1]
```

HEAD 中无 `a2/sorter2`、`a2/filter2`、`a2/pagestat2` 路径。

### 4) 远支层 origin/green

命令：

```
git -c core.quotepath=false ls-tree -r --name-only origin/green | grep -iE 'a2/(sorter|filter|pagestat)'
```

原文输出：

```
[exit=1]
```

远支 `origin/green` 无同域路径。

### 查重判定

- 目录层写码前无同名目录；类名层既有命中为召回过滤、分页容量预算、帧降级过滤、星轨过滤四类旧实现，语义相邻但不同域。
- 处置：本单三包一律以 `2` 后缀新包与既有实现并存，**不删、不改、不判废**；包名不在禁域名名单内。
- 对照组 7 项：
  1. `core/src/main/java/io/legado/app/core/a2/sortx2/`（多键取值 / 中文比较既有对照包）
  2. `core/src/main/java/io/legado/app/core/a2/recall2/Filter.kt`（召回黑名单 / 已读过滤既有实现）
  3. `core/src/main/java/io/legado/app/core/compute/PaginationBudget.kt`（`PageCapacity` 分页容量既有实现）
  4. `core/src/main/java/io/legado/app/core/a2/stat2/`（统计画像既有对照包）
  5. `core/src/main/java/io/legado/app/core/a2/fontsize2/`（字号 / 行距档位既有对照包）
  6. `core/src/main/java/io/legado/app/core/a2/margin2/`（页边距既有对照包）
  7. `core/src/main/java/io/legado/app/core/text/layout/colcap/Capacity.kt`（列容量既有实现）

## §三包契约（类名 + 函数签名）

### 包 1：`core/src/main/java/io/legado/app/core/a2/sorter2/`

辅助件 `Model.kt`：

- `enum class SortDirection2 { ASC, DESC }`
- `enum class NullPlacement2 { FIRST, LAST }`
- `enum class SortMark2 { PLAIN, ASSUMED, CLAMPED, INVALID }`
- `sealed class SortKeyValue2`：`Text2(raw: String)` / `Num2(raw: Double)` / `Missing2`；含 `Family { NUMERIC, TEXT, ABSENT }`
- `data class SortKeySpec2<T>(direction: SortDirection2, nulls: NullPlacement2, extract: (T) -> SortKeyValue2)`
- `data class SortOutcome2<T>(ordered: List<T>, keyCount: Int, missingCount: Int, tieCount: Int, mark: SortMark2)`

核心件 `StableSorter.kt`：

- `object StableSorter2`
  - `fun <T> sort(records: List<T>, specs: List<SortKeySpec2<T>>, textCompare: (String, String) -> Int = { a, b -> a.compareTo(b) }): SortOutcome2<T>`
  - `fun <T> single(records: List<T>, spec: SortKeySpec2<T>, textCompare: ...): SortOutcome2<T>`
  - 多键前列优先；空值位次先于方向；跨族按族序确定性落位；全键并列按原始下标升序稳定保序；NaN / 无穷钳 0.0。

统计画像件 `SorterStats2.kt`：

- `data class SorterStats2(rounds, recordCount, keyCount, missingCount, tieCount, assumedCount, clampedCount, invalidCount)`，`companion object { val Empty: SorterStats2 }`
- `class SorterStats2Recorder { fun record(outcome: SortOutcome2<*>); fun snapshot(): SorterStats2 }`

### 包 2：`core/src/main/java/io/legado/app/core/a2/filter2/`

辅助件 `Model.kt`：

- `enum class TriState2 { TRUE, FALSE, UNKNOWN }`
- `sealed class FieldValue2`：`Text2(raw: String)` / `Num2(raw: Double)` / `Bool2(raw: Boolean)` / `Missing2`
- `enum class CompareOp2 { EQ, NE, LT, LE, GT, GE, CONTAINS }`
- `sealed class Predicate2`：`Leaf2(field, op, operand)` / `In2(field, options)` / `And2(left, right)` / `Or2(left, right)` / `Not2(child)`
- `enum class FilterMark2 { PLAIN, ASSUMED, CLAMPED, INVALID }`
- `data class EvalOutcome2<T>(matched, rejected, unknown, unknownFields: Set<String>, states: Map<T, TriState2>, mark: FilterMark2)`

核心件 `PredicateEval.kt`：

- `object PredicateEval2`
  - `fun <T> eval(records: List<T>, predicate: Predicate2, access: (T, String) -> FieldValue2?): EvalOutcome2<T>`
  - 与 / 或 / 非按 Kleene 三态传播；集合包含同族同值命中；未知字段单列不进匹配 / 剔除；跨族大小关系判未知；NaN 数值钳 0.0；空字段名叶子判 INVALID。

统计画像件 `FilterStats2.kt`：

- `data class FilterStats2(rounds, recordCount, matchedCount, rejectedCount, unknownCount, leafCount, andCount, orCount, notCount, assumedCount, clampedCount, invalidCount)`，`companion object { val Empty: FilterStats2 }`
- `class FilterStats2Recorder { fun record(outcome: EvalOutcome2<*>, predicate: Predicate2); fun snapshot(): FilterStats2 }`

### 包 3：`core/src/main/java/io/legado/app/core/a2/pagestat2/`

辅助件 `Model.kt`：

- `enum class PageMark2 { PLAIN, ASSUMED, CLAMPED, INVALID }`
- `enum class OverflowPolicy2 { FIT, SHRINK_SPACING, PUSH_NEXT }`
- `data class PageMetrics2(fontSizePx, lineHeightPx, marginTopPx, marginBottomPx, minLines, maxLines)`
- `data class PageCapacity2(linesPerPage, usableHeightPx, lineHeightPx, overflowPolicy: OverflowPolicy2, mark: PageMark2)`
- `data class FitDecision2(desiredLines, capacityLines, overflowLines, action: OverflowPolicy2, mark: PageMark2)`

核心件 `PageCapacityCalc.kt`：

- `object PageCapacityCalc2`
  - `fun lineHeightFromFont(fontSizePx: Float, ratio: Float = 1.5f): Float`
  - `fun capacity(metrics: PageMetrics2, pageHeightPx: Float): PageCapacity2`
  - `fun fit(desiredLines: Int, capacity: PageCapacity2): FitDecision2`
  - 可用高 = 页高 - 上边距 - 下边距；行数 floor(可用高 / 行距) 后钳进 `[minLines, maxLines]`；行距缺省按字号 1.5 倍推定；单行溢出沿用容量策略，多行推下一页。

统计画像件 `PageStatStats2.kt`：

- `data class PageStatStats2(rounds, capacityCount, fitCount, overflowOneCount, overflowManyCount, assumedCount, clampedCount, invalidCount)`，`companion object { val Empty: PageStatStats2 }`
- `class PageStatStats2Recorder { fun recordCapacity(capacity: PageCapacity2); fun recordFit(decision: FitDecision2); fun snapshot(): PageStatStats2 }`

## §45 条测试清单

### sorter2 · `Sorter2Test.kt`（1–10 正例与常规边界；11–15 边界 / 非法兜底）

1. `numericAscendingOrdersPrices` —— 数值键升序，1.0、2.0、3.0 依次落位，标记 PLAIN。
2. `numericDescendingOrdersPrices` —— 数值键降序，3.0、2.0、1.0 依次落位。
3. `multiKeyPrimaryDescSecondaryAsc` —— 年份降序优先，同年份价格升序；键数记 2。
4. `textAscendingNaturalOrder` —— 文本键升序走缺省码点序。
5. `textDescendingOrder` —— 文本键降序翻转比较结果。
6. `nullsFirstPutsMissingAhead` —— 空值 FIRST，缺价记录落首段；空键记录记 1，标 ASSUMED。
7. `nullsLastPutsMissingBehind` —— 空值 LAST，缺价记录落末段。
8. `equalKeysKeepOriginalOrder` —— 全键并列保持入参相对次序，并列对数记 1。
9. `localizedComparatorHookHonored` —— 字长比较钩子注入后，内核按钩子结果落位。
10. `numericTiesBrokenBySecondaryText` —— 数值并列时第二文本键裁决。
11. `emptyRecordListReturnsEmptyPlain` —— 空记录序列合法，返空回执且 PLAIN。
12. `bothMissingFallThroughToNextKey` —— 第一键两边都缺，落空相等后下钻第二键裁决；空键记录记 2。
13. `mixedFamilyOrderIsDeterministic` —— 跨族取值按族序确定性落位，数值族先于文本族。
14. `emptySpecsReturnsInvalidOriginalOrder` —— 空规格判 INVALID，原样返回不重排，键数记 0。
15. `nanNumericClampedToZeroAndStatsRecorded` —— NaN 钳 0.0 标 CLAMPED；统计快照钳制 / 非法各记 1，推定记 0。

### filter2 · `Filter2Test.kt`（1–10 正例与常规边界；11–15 边界 / 非法兜底）

1. `leafEqTextMatches` —— 文本相等命中 1 条，其余进剔除列，标记 PLAIN。
2. `leafGtNumeric` —— 数值大于比较命中 9.0 一条。
3. `leafLtNumeric` —— 数值小于比较命中 2.0 一条。
4. `andTrueBothPass` —— 与节点两侧全真才真，命中 2 条。
5. `orTrueEitherPass` —— 或节点一侧真即真，命中 2 条。
6. `notFlipsResult` —— 非节点真假互换，匹配 2 条、剔除 1 条。
7. `inSetMembershipHit` —— 集合包含命中 2 条。
8. `inSetMissRejected` —— 集合未命中进剔除列，剔除 2 条。
9. `containsSubstring` —— 文本子串包含命中 2 条。
10. `neInequality` —— 不等比较匹配 2 条、剔除 1 条。
11. `unknownFieldGoesNeitherAndRecorded` —— 字段取不到值判未知，匹配 / 剔除两侧都不进，未知 3 条，字段名入账，标 ASSUMED。
12. `andUnknownWithFalseIsFalse` —— Kleene 与：一侧假即假，另一侧未知不影响判假，剔除 3 条、未知 0。
13. `orUnknownWithTrueIsTrue` —— Kleene 或：一侧真即真，另一侧未知不影响判真，匹配 3 条、未知 0。
14. `notUnknownStaysUnknown` —— 非作用于未知，未知保持未知，状态映射为 UNKNOWN。
15. `blankFieldLeafInvalidAndStatsRecorded` —— 空字段名叶子判 INVALID；统计快照叶子节点记 1、非法记 1、与节点记 0。

### pagestat2 · `Pagestat2Test.kt`（1–10 正例与常规边界；11–15 边界 / 非法兜底）

1. `basicCapacityFloorDivision` —— 可用高 480 / 行距 24 向下取整得 20 行，标记 PLAIN。
2. `marginsSubtractedFromUsable` —— 上下边距 40 / 20 扣减后可用高 420，排 17 行。
3. `linesClampedToMax` —— 原始 20 行超上限钳到 10，标 CLAMPED。
4. `linesClampedToMin` —— 原始 5 行低于下限钳到 12，标 CLAMPED。
5. `fitWithinCapacityActionFit` —— 期望 17 行在容量 20 内，动作 FIT、溢出 0、PLAIN。
6. `oneLineOverflowUsesCapacityPolicy` —— 单行溢出沿用容量策略（顶上限为 PUSH_NEXT），溢出 1，标 ASSUMED。
7. `manyLinesOverflowPushedNext` —— 期望 25 行溢出 5 行，动作 PUSH_NEXT。
8. `assumedLineHeightFromFontRatio` —— 行距缺省按字号 16 的 1.5 倍推定 24，标 ASSUMED。
9. `negativeMarginsClampedToZero` —— 负边距钳到 0，可用高不被负边距顶高，标 CLAMPED。
10. `usableHeightExactLineBoundary` —— 一行边界：479px 排 19 行，480px 排 20 行。
11. `zeroDesiredLinesFits` —— 零期望行数直接排下，无溢出，动作 FIT。
12. `ratioHelperComputesLineHeight` —— 字号行距比例助手按 1.5 / 1.2 倍分别算 24.0 / 19.2。
13. `nonPositivePageHeightInvalid` —— 页高非正判 INVALID，容量兜底 0。
14. `nonPositiveFontSizeInvalid` —— 字号非正判 INVALID，容量兜底 0。
15. `negativeDesiredLinesInvalidAndStatsRecorded` —— 负期望行数判 INVALID；统计快照容量 / 落版各记 1 轮、非法记 1、多行溢出记 0。

## §四闸末行原文

```
GATE-1 纯净扫描: PASS（main 9 + test 3；android./androidx./io.legado.app.ui 命中 0）
GATE-2 包隔离: PASS（sorter2 / filter2 / pagestat2 互相 import 命中 0）
GATE-3 测试闸门: PASS（@Test 45 条；@Ignore 0；assertNotNull 0；断言均为具体值 / 具体区间）
GATE-4 符号查重: PASS（三包类名 / 函数名在 core/app 既有实现外 0 重名）
```

## §三态说明

三包各包内自声明一套四值枚举，不跨包引用：

- `PLAIN`：正常排序比较 / 正常条件求值 / 正常容量归算，无推定、钳制、非法情形。
- `ASSUMED`：兜底推定态。sorter2 中空键按默认位次推定落位；filter2 中字段缺失或取值族不可比，三态落 UNKNOWN；pagestat2 中行距缺省按字号 1.5 倍推定。上层可据此降权展示，不当强结论。
- `CLAMPED`：越界钳制态。sorter2 中 NaN / 无穷数值钳到 0.0；filter2 中 NaN 数值操作数钳 0.0；pagestat2 中负边距钳 0、行数越出上下限钳回 `[minLines, maxLines]`。
- `INVALID`：非法输入态。sorter2 中排序规格为空；filter2 中叶子字段名为空；pagestat2 中页高 / 字号非正、行数上下限倒挂、期望行数为负。非法结果不进入正式排序、匹配与分页展示。

另：filter2 的 `TriState2 { TRUE, FALSE, UNKNOWN }` 是求值逻辑三态，与上述回执标记正交；`UNKNOWN` 记录的是单条条件的判定结果，不是整批回执的质量态。

## §二阶与三阶影响

- 二阶（直接接口面）：三包均为纯函数入口，入参不可变 data class / 密封族、出参只读回执；上层（后续书目排序栏、条件筛选面板、分页容量预估）只需调用 `sort` / `eval` / `capacity` / `fit` 四个对象方法，不感知内部累加器与快照。统计画像件独立累计，不污染单次回执。
- 二阶（与对照包隔离）：本单包名、类名均带 `2` 后缀，与 `sortx2`、`recall2/Filter.kt`、`PaginationBudget.PageCapacity`、`stat2`、`fontsize2`、`margin2`、`colcap/Capacity.kt` 等既有实现无符号重叠；后续若上层切换到新包，可逐包灰度对照排序序、筛选口径与容量行数，旧包不删不判废。
- 三阶（长期维护）：比较钩子、访问器、行距比例、行数上下限、溢出策略均为入参，策略调参不改内核；三态枚举把“推定 / 钳制 / 非法”从字符串散点收敛为类型约束，新增边界情形时编译器可兜底检查。
- 三阶（边界兜底完备性）：空序列、空规格、空字段名、缺字段、跨族取值、NaN / 无穷、负边距、负页高、负字号、负期望行数、零期望行数、一行边界、上下限倒挂均有显式口径，不留空白态与崩溃路径；除零在容量行数归算处由可用高钳非负保护。

## §未验证项

- 未本地编译（禁跑 gradlew / gradle / javac / kotlinc）；单测未在 JVM 实跑，编译与测试结果待云端 CI `green-next` 验证。
- 统计画像件的跨轮累计口径仅由单测快照断言覆盖，未接真实上层流量校验分布。
- sorter2 的本地化比较钩子由上层注入 Collator 口径，本包不内置拼音 / 笔画字典；filter2 的字段取值由上层访问器提供，字段字典与归一化不在本单范围；pagestat2 只做几何归算，实际折行字宽与探针口径沿用既有排版层。

---

域: core/a2/sorter2,core/a2/filter2,core/a2/pagestat2
未验证: 编译+单测，待 green-next
state: 待验

RECEIPT: W339 | 新建 12 | 测试 45 条 | 判废 0 | 对照组 7
