# 写码 W379 · 批单三包：rescope2 / overlapx2 / sweep2

- 单号：W379（甲组纯计算，批单制一单三包）
- 落地日期：2026-12-05
- 仓库根：`/home/user/Doubao/chats/38454122521460994/legado`（全程绝对路径）
- 范围：仅 `core/a2` 下三个纯计算包；未碰 `app/ui`、`core/text`、`core/render`、`data_scripts`
- 包内结构（每包齐）：核心件 + 辅助件（模型 / 三态）+ 统计画像件（`XxxStats2` 含 `companion object { val Empty }` 与 `snapshot()`）+ 同名 Test 件
- 三包互不 import，与既有区间几何 / 脏区 / 扫描线 / 重叠位移实现并存

## §件头结论

- 新建 3 个互不 import 的纯计算包，共 12 个 `.kt`：main 9、test 3。
- 测试 45 条：每包 15 条，正例 / 边界 / 非法三类齐备；无 `@Ignore`，无仅 `assertNotNull` 占位断言，断言均给具体值（精确整数 / 精确区间对列表 / 精确峰值时刻）。
- 三包 main + test 内 `import android.` / `import androidx.` / `io.legado.app.ui` 命中为 0；三包互相 import 命中为 0；无 IO / 流 / 线程 / 协程 / 可变全局（累加器私有字段为画像件既定口径，非全局态）。
- 纯函数 + 不可变 data class；三态用各包内自声明枚举（`Rescope2Probe2` / `OverlapX2Probe2` / `Sweep2Probe2`，取值 PLAIN / ASSUMED / CLAMPED / INVALID）表达，不散字符串。
- 判废 0；与既有同域实现并存作对照组，不删不改不跳过。

## §查重记录

### ① 目录名层

命令（开写前原文执行）：

```
find core app -type d | grep -iE 'interval|range|overlap|sweep|span'
```

开写前源码树命中：

```
core/src/main/java/io/legado/app/core/text/layout/columnsweep
core/src/main/java/io/legado/app/core/text/layout/dirtyrange
core/src/main/java/io/legado/app/core/text/layout/range
core/src/test/java/io/legado/app/core/text/layout/columnsweep
core/src/test/java/io/legado/app/core/text/layout/dirtyrange
core/src/test/java/io/legado/app/core/text/layout/range
```

均属禁碰区 `core/text/layout`；`a2` 下无 `rescope2` / `overlapx2` / `sweep2` 命名目录。复查时新出现的 `a2/rescope2`、`a2/overlapx2`、`a2/sweep2` 为本单开写后新增，不参与对照。

### ② 类名层（全仓、含测试）

命令：

```
grep -rn --include=*.kt -iE 'class .*(Interval|Range|Overlap|Sweep|Span)' core app
```

开写前邻近命中（节选，均为既有包内类型，语义无关或属禁碰区）：

```
core/src/main/java/io/legado/app/core/a2/annotate2/Span.kt:4:enum class SpanRelation {
core/src/main/java/io/legado/app/core/a2/duration2/Model.kt:20:data class HalfOpenSpan(
core/src/main/java/io/legado/app/core/a2/select2/Range.kt:16:data class RangeResult(
core/src/main/java/io/legado/app/core/text/layout/range/Range.kt:14:data class Range(
core/src/main/java/io/legado/app/core/text/layout/graph/OverlapShift.kt:15:data class OverlapResult(
core/src/main/java/io/legado/app/core/stats/EffectiveReadingAttributor.kt:280:    private class SweepResult(
```

既有 `SpanRelation` / `HalfOpenSpan` / `RangeResult` 等为各自包内标注 / 时长 / 选词类型；`Range` / `OverlapResult` / `SweepResult` 属禁碰区或统计对照件。本单新包类名一律带 `2` 后缀（`Rescope2Interval2` / `OverlapX2Interval2` / `Sweep2Interval2` 等），不与既有类同名。

### ③ HEAD 符号层

命令：

```
grep -rn --include=*.kt -iE 'fun .*(mergeIntervals|overlapLen|sweepLine)' core app
```

开写前命中：

```
core/src/main/java/io/legado/app/core/compute/NumericAggregates.kt:22:    fun mergeIntervals(intervals: List<TimeInterval>): List<TimeInterval> {
core/src/main/java/io/legado/app/core/compute/SearchSnippetBuilder.kt:283:    private fun mergeIntervals(cluster: List<SnippetHitRange>): List<MergedInterval> {
```

既有两处 `mergeIntervals` 分别为数值聚合与摘要构建内的私有 / 包内归并件（对照组）。本单内核方法名取 `merge` / `relation` / `overlapLen` / `cluster` / `peak` / `minColors` / `buildEvents`，不沿用 `mergeIntervals` / `sweepLine` 同名符号。

### ④ 远支 origin/green

命令：

```
git -c core.quotepath=false ls-tree -r --name-only origin/green | grep -iE 'a2/(rescope|overlapx|sweep)'
```

原文输出：无命中，`exit=1`。远支 `origin/green` 无同域路径。

### 查重判定

- ① 源码目录无本单三包命名；② 类名邻近命中均为既有包内类型，语义无关或属禁碰区；③ HEAD 无本单三包路径；④ 远支干净。
- 处置：本单三包一律以 `2` 后缀新包与既有实现并存，**不删、不改、不判废**。
- 对照组 7 项：
  1. `core/src/main/java/io/legado/app/core/text/layout/range/`（既有区间几何 `Range` / `RangeStats` 对照，禁碰区）
  2. `core/src/main/java/io/legado/app/core/text/layout/dirtyrange/`（既有脏区 `MergedRange` / `AffectedRange` 对照，禁碰区）
  3. `core/src/main/java/io/legado/app/core/text/layout/columnsweep/`（既有扫描线 `Sweep` / `SweepStats` 对照，禁碰区）
  4. `core/src/main/java/io/legado/app/core/compute/NumericAggregates.kt:22`（既有 `mergeIntervals` 时间区间归并对照）
  5. `core/src/main/java/io/legado/app/core/compute/SearchSnippetBuilder.kt:283`（既有私有 `mergeIntervals` 摘要段归并对照）
  6. `core/src/main/java/io/legado/app/core/text/layout/graph/OverlapShift.kt`（既有 `OverlapResult` 重叠位移对照，禁碰区）
  7. `core/src/main/java/io/legado/app/core/stats/EffectiveReadingAttributor.kt:280`（既有私有 `SweepResult` 阅读归因扫描对照）

## §三包契约（类名 + 函数签名）

### 包 1：`core/src/main/java/io/legado/app/core/a2/rescope2/`

辅助件 `Model.kt`：

- `enum class Rescope2Probe2 { PLAIN, ASSUMED, CLAMPED, INVALID }`
- `data class Rescope2Interval2(val start: Int, val end: Int)` —— 左闭右开；`length` / `isZero` / `isValid`
- `data class Rescope2Gap2(val start: Int, val end: Int)` —— 覆盖空洞段
- `data class Rescope2Result2(merged, gaps, invalid, zeroCount, assumedCount, mark)`

核心件 `RescopeKernel2.kt`：

- `fun lengthOf(iv: Rescope2Interval2): Int`
- `fun isValid(iv: Rescope2Interval2): Boolean`
- `fun isMonotonic(intervals: List<Rescope2Interval2>): Boolean` —— 端点合法且给定顺序起点 / 终点均非递减
- `fun findGaps(intervals, domainStart: Int, domainEnd: Int): List<Rescope2Gap2>` —— 域内未覆盖空洞逐段；域外区间忽略，越界按域边界收口；域端点反向返空
- `fun merge(raw: List<Rescope2Interval2>): Rescope2Result2` —— 反向区间留存为非法；零长钳制剔除；相交合并；端点相接推定并入；gaps 为原始合法区间两两之间的缝

统计画像件 `Rescope2Stats2.kt`：

- `data class Rescope2Stats2(rounds, intervalCount, mergedCount, gapCount, invalidCount, zeroCount, assumedCount, assumedBucket, clampedBucket, invalidBucket)`；`companion object { val Empty: Rescope2Stats2 }`
- `class Rescope2Stats2Recorder { fun recordResult(result: Rescope2Result2, rawSize: Int); fun snapshot(): Rescope2Stats2 }`

### 包 2：`core/src/main/java/io/legado/app/core/a2/overlapx2/`

辅助件 `Model.kt`：

- `enum class OverlapX2Probe2 { PLAIN, ASSUMED, CLAMPED, INVALID }`
- `enum class OverlapX2Relation2 { DISJOINT, ADJACENT, OVERLAP, CONTAINS, CONTAINED, EQUAL, INVALID }`
- `data class OverlapX2Interval2(val start: Int, val end: Int)`
- `data class OverlapX2Pair2(indexA, indexB, relation, overlapLen)`
- `data class OverlapX2Cluster2(members: List<Int>)`
- `data class OverlapX2Result2(pairs, clusters, invalid, zeroCount, adjacentCount, mark)`

核心件 `OverlapXKernel2.kt`：

- `fun relation(a: OverlapX2Interval2, b: OverlapX2Interval2): OverlapX2Relation2` —— 相等 → 包含 → 被包含 → 真相交 → 相邻 → 相离；任一非法返 INVALID
- `fun overlapLen(a, b): Int` —— `max(0, min(ea,eb) - max(sa,sb))`；非法为 0
- `fun pairRelations(intervals): List<OverlapX2Pair2>` —— 全量 i < j 逐对回执
- `fun cluster(intervals): List<OverlapX2Cluster2>` —— 相交 / 相邻 / 包含 / 相等连边成簇；非法与零长不连边；成员升序，簇按首成员升序
- `fun analyze(intervals: List<OverlapX2Interval2>): OverlapX2Result2` —— 逐对关系 + 簇划分 + 非法 / 零长标注

统计画像件 `OverlapX2Stats2.kt`：

- `data class OverlapX2Stats2(rounds, intervalCount, pairCount, clusterCount, invalidCount, zeroCount, adjacentCount, assumedBucket, clampedBucket, invalidBucket)`；`companion object { val Empty: OverlapX2Stats2 }`
- `class OverlapX2Stats2Recorder { fun recordResult(result: OverlapX2Result2, rawSize: Int); fun snapshot(): OverlapX2Stats2 }`

### 包 3：`core/src/main/java/io/legado/app/core/a2/sweep2/`

辅助件 `Model.kt`：

- `enum class Sweep2Probe2 { PLAIN, ASSUMED, CLAMPED, INVALID }`
- `enum class Sweep2EventKind2 { END, START }`
- `data class Sweep2Interval2(val start: Int, val end: Int)`
- `data class Sweep2Event2(point, kind, intervalIndex)`
- `data class Sweep2Peak2(depth, atPoints: List<Int>)`
- `data class Sweep2Color2(colors: List<Int>, minColors: Int)`
- `data class Sweep2Result2(events, distinctPoints, peak, coloring, zeroCount, invalid, mark)`

核心件 `SweepKernel2.kt`：

- `fun buildEvents(intervals): List<Sweep2Event2>` —— 合法非零长区间各产 START / END；非法与零长不产事件
- `fun sortEvents(events): List<Sweep2Event2>` —— point 升序 → 同点 END 先于 START → 同类按下标升序（稳定确定）
- `fun distinctPoints(events): List<Int>` —— 事件点去重升序
- `fun peak(intervals): Sweep2Peak2` —— 逐事件点结算并发深度；记录最大深度与达到峰值的全部时刻；并列时刻全留存，最早居首
- `fun minColors(intervals): Sweep2Color2` —— 贪心着色：释放已结束区间后分配未被活跃占用的最小颜色；相接不冲突；颜色从 1 起；最少颜色数等于最大并发深度
- `fun analyze(intervals: List<Sweep2Interval2>): Sweep2Result2` —— 事件 / 峰值 / 着色 / 非法与零长标注一并回执

统计画像件 `Sweep2Stats2.kt`：

- `data class Sweep2Stats2(rounds, intervalCount, eventCount, pointCount, peakDepthSum, minColorsMax, zeroCount, invalidCount, assumedBucket, clampedBucket, invalidBucket)`；`companion object { val Empty: Sweep2Stats2 }`
- `class Sweep2Stats2Recorder { fun recordResult(result: Sweep2Result2, rawSize: Int); fun snapshot(): Sweep2Stats2 }`

## §45 条测试清单

### rescope2 · `Rescope2Test.kt`（15）

1. `mergeDisjointKeepsTwoSegments` —— 正例：两段互不相交，归并后仍两段，中间留缝 `[2,3)`，PLAIN。
2. `mergeOverlapCombines` —— 正例：两段真相交，归并为 `[0,5)`，assumedCount=0，PLAIN。
3. `mergeAdjacentTouchingAssumed` —— 推定：端点相接 `[0,2)` 与 `[2,4)` 推定并入 `[0,4)`，assumedCount=1，ASSUMED。
4. `mergeNestedIntoOuter` —— 正例：内层被外层包含，归并保留外层边界 `[0,10)`。
5. `mergeZeroLengthClamped` —— 钳制：零长 `[1,1)` 按空段剔除，zeroCount=1，CLAMPED。
6. `mergeReversedInvalid` —— 非法：`[5,2)` 反向区间留存为非法，不归并，INVALID。
7. `mergeEmptyInvalidBaseline` —— 边界：空输入归 INVALID，三段回执全空、计数归零。
8. `lengthOfExact` —— 长度：左闭右开长度精确为 `end - start`（4 / 0）。
9. `gapsBetweenSeparateIntervals` —— 空洞：两条分离区间之间的缝精确为 `[2,5)`，长度 3。
10. `gapsWithinDomainExact` —— 域内空洞：域 `[0,10)` 被 `[2,4)`、`[6,8)` 覆盖，三段缝 `[0,2)`、`[4,6)`、`[8,10)`。
11. `isMonotonicTrue` —— 单调：起点、终点均非递减判为单调。
12. `isMonotonicFalseOnBacktrack` —— 非单调：起点回退判为不单调。
13. `isValidFalseForReversed` —— 合法性：反向区间判非法，正向判合法。
14. `mergeReproducibleTwoRuns` —— 可复现：同一输入两次归并，分段 / 缝 / 非法留存逐段一致。
15. `recorderSnapshotCountersAndEmptyBaseline` —— 统计：PLAIN / ASSUMED / CLAMPED / INVALID 四条回执分项对账；Empty 全零。

### overlapx2 · `OverlapX2Test.kt`（15）

1. `relationDisjoint` —— 相离：`[0,1)` 与 `[2,3)` 无重叠、端点不相接，重叠长度 0。
2. `relationAdjacent` —— 相邻：`[0,2)` 与 `[2,4)` 端点相接，重叠长度 0。
3. `relationOverlap` —— 真相交：`[0,3)` 与 `[2,5)` 交 `[2,3)`，长度 1。
4. `relationContains` —— 包含：外层 `[0,10)` 包含内层 `[3,5)`，重叠长度 2。
5. `relationContained` —— 被包含：内层 `[3,5)` 落于外层 `[0,10)` 内。
6. `relationEqual` —— 相等：两端点完全相同，重叠长度等于区间长度 4。
7. `relationInvalidReversed` —— 非法：任一端点反向，关系 INVALID，重叠长度 0。
8. `overlapLenExact` —— 重叠长度：`[1,6)` 与 `[3,8)` 交 `[3,6)`，长度 3。
9. `overlapLenZeroAdjacent` —— 相邻重叠长度为 0。
10. `overlapLenZeroDisjoint` —— 相离重叠长度为 0。
11. `clusterSingleConnected` —— 单簇：三段依次相交，全部并入下标 `[0,1,2]` 一簇。
12. `clusterTwoSeparateGroups` —— 两簇：左右各两段相离，划分 `[0,1]` 与 `[2,3]` 两簇。
13. `clusterAdjacentConnected` —— 相邻连通：端点相接两段并入同一簇 `[0,1]`。
14. `analyzeInvalidAnnotated` —— 非法标注：反向区间留存于 invalid，analyze 标 INVALID，簇空。
15. `recorderSnapshotCountersAndEmptyBaseline` —— 统计：PLAIN / ASSUMED / CLAMPED / INVALID 分项对账；Empty 全零；逐对 / 逐簇可复现。

### sweep2 · `Sweep2Test.kt`（15）

1. `sortEventsOrderStartEnd` —— 排序：point 升序，同点 END 先于 START，同类按下标升序。
2. `distinctEventPoints` —— 去重：事件点升序且无重复 `[0,1,2,3]`。
3. `peakDepthSingle` —— 峰值：单区间并发峰值 1，峰值时刻为起点 0。
4. `peakDepthOverlapTwo` —— 峰值：两段真相交，并发峰值 2，峰值时刻为后段起点 2。
5. `peakTieEarliestAssumed` —— 推定：峰值 2 在时刻 1 与 3 并列，两时刻均留存，ASSUMED。
6. `adjacentNoDoubleCount` —— 相接不重复计数：`[0,2)` 与 `[2,4)` 端点相接，峰值仍为 1。
7. `minColorsOneDisjoint` —— 着色：互不相交区间共用 1 种颜色，colors `[1,1]`。
8. `minColorsTwoOverlap` —— 着色：两段相交需 2 种颜色。
9. `minColorsThreeTriple` —— 着色：三重重叠需 3 种颜色。
10. `colorsPreserveOriginalIndex` —— 着色结果按原区间下标回填，不随扫描重排错位。
11. `zeroLengthClamped` —— 钳制：零长按空段收口，不计事件不计并发，CLAMPED。
12. `invalidMarked` —— 非法：反向区间留存于 invalid，analyze 标 INVALID，最少颜色 0。
13. `emptyInvalidBaseline` —— 边界：空输入归 INVALID，事件 / 峰值 / 着色全空归零。
14. `stabilitySamePointOrdering` —— 稳定性：同端点两个 START 按下标升序，两次排序逐事件一致。
15. `recorderSnapshotCountersAndEmptyBaseline` —— 统计：PLAIN / ASSUMED / CLAMPED / INVALID 分项对账；Empty 全零；事件 / 峰值可复现。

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

- `PLAIN`：正常命中。rescope2 合法非零长区间归并直出；overlapx2 全量关系判定与簇划分直出；sweep2 事件排序、峰值与着色直出且峰值时刻唯一。
- `ASSUMED`：兜底 / 推定。rescope2 端点相接区间被推定并入同一覆盖段；overlapx2 端点相接相邻对被推定纳入同一连通簇；sweep2 峰值在多个时刻并列达到，回执取最早时刻为代表。
- `CLAMPED`：越界 / 偏短收口。rescope2 零长区间按空段剔除不参与归并；overlapx2 零长区间按空段收口、不计真相交；sweep2 零长区间不进入并发计数与着色。
- `INVALID`：非法输入 / 不可算口径。rescope2 存在 `end < start` 反向区间，或空输入；overlapx2 存在反向区间，或空输入；sweep2 存在反向区间，或空输入。非法回执占位（空表 / 零值），不进正式归并、簇划分与着色口径。

体例枚举与三态标记正交：`OverlapX2Relation2` 是两区间几何关系选择，`Sweep2EventKind2` 是扫描线进出方向，均不与三态混用。

## §二阶与三阶影响

- 二阶（直接接口面）：三包均为纯函数 / 只读对象入口，入参区间列表 / 域端点，出参只读回执；上层版面分段、选区重叠判定、调度着色只需调用对象方法，不感知内部累加器与快照。统计画像件独立累计，不污染单次回执。
- 二阶（与对照包隔离）：本单包名、类名均带 `2` 后缀，与 `core/text/layout` 下 range / dirtyrange / columnsweep / graph 既有件及 compute 下两处 `mergeIntervals` 无符号重叠；上层可逐包灰度对照口径，旧包不删不判废。职责边界：正文断行与版面渲染归上层引擎，rescope2 只做区间归并、空洞检测与单调性校验；选区高亮位移归对照包 OverlapShift，overlapx2 只做关系判定、重叠长度与连通簇划分；阅读归因扫描归对照包 EffectiveReadingAttributor，sweep2 只做事件排序、并发峰值与最少颜色贪心。
- 三阶（长期维护）：相接判定口径、零长 / 反向收口阈值、同点事件次序、颜色编号起点、并列峰值取首规则均为显式流程，策略调参不改内核；三态枚举把「正常 / 推定 / 钳制 / 非法」从字符串散点收敛为类型约束，新增边界情形时编译器可兜底检查。
- 三阶（边界兜底完备性）：空列表 / 单区间 / 零长 / 反向 / 嵌套 / 包含 / 相等 / 相邻相接 / 相离 / 域端点反向 / 区间越界 / 峰值并列 / 同刻多事件 / 不相交着色 / 多重叠着色 / 原索引回填均有显式口径，不留空白态与崩溃路径；越界取值与空集在计算前先做合法性收口。

## §未验证项

- 未本地编译（禁跑 gradlew / gradle / javac / kotlinc）；单测未在 JVM 实跑，编译与测试结果待云端 CI `green-next` 验证。
- 统计画像件的跨轮累计口径仅由单测快照断言覆盖，未接真实上层流量校验分布。
- rescope2 未提供区间在连续整数域上的补集运算与区间集合布尔代数（交 / 差 / 并的集合表达式）；overlapx2 未提供加权重叠与区间覆盖度排序；sweep2 未提供事件回调流与增量重扫（区间增删后的局部更新）通路。

---

域: core/a2/rescope2,core/a2/overlapx2,core/a2/sweep2
未验证: 编译+单测，待 green-next
state: 待验

RECEIPT: W379 | 新建 12 | 测试 45 条 | 判废 0 | 对照组 7
