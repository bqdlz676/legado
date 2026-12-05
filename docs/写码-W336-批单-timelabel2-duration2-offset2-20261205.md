# 写码 W336 · 批单三包：timelabel2 / duration2 / offset2

- 单号：W336（A 线写码代理，甲组纯计算）
- 落地日期：2026-12-05
- 仓库根：`/home/user/Doubao/chats/38454122521460994/legado`
- 范围：仅 `core/a2` 下三个纯计算包；未碰 `app/ui`、`core/text`、`core/render`、`data_scripts`
- 包内结构（每包齐）：核心件 + 辅助件（数据模型 / 枚举）+ 统计画像件（`XxxStats2` 含 `companion object { val Empty }` 与 `snapshot()`）+ 同名 Test 件

## §件头结论

- 新建 3 个互不 import 的纯计算包，共 12 个 `.kt`：main 9、test 3。
- 测试 45 条：每包 15 条，正例 / 边界 / 非法三类齐备；无 `@Ignore`，无仅 `assertNotNull` 占位断言，断言均给具体值或具体区间。
- 三包 main + test 内 `import android.` / `import androidx.` / `io.legado.app.ui` 命中为 0；三包之间互相 import 命中为 0。
- 纯函数 + 不可变 data class；不持线程、不做 IO、不读文件、无可变全局；三态用枚举 `Mark2` 表达，不散字符串。
- 判废 0；与既有同域实现并存作对照组，不删不改不跳过。

## §查重记录

### ① 目录名层

命令：

```
find core app -type d | grep -iE 'timelabel|duration|offset|progress|position|locator'
```

原文输出（摘记，完整输出留档于本单工作轨迹）：

```
core/src/main/java/io/legado/app/core/a2/progress2
core/src/main/java/io/legado/app/core/reading/position
core/src/main/java/io/legado/app/core/text/layout/progress
core/src/main/java/io/legado/app/core/text/layout/reposition
core/src/test/java/io/legado/app/core/a2/progress2
core/src/test/java/io/legado/app/core/reading/position
core/src/test/java/io/legado/app/core/text/layout/progress
core/src/test/java/io/legado/app/core/text/layout/reposition
app/src/main/java/io/legado/app/help/glide/progress
```

### ② 类名层（全仓、含测试）

命令：

```
grep -rn --include=*.kt -iE 'class .*(TimeLabel|Duration|Interval|Offset|Progress|Locator)' core app
```

原文输出（同域语义命中摘记）：

```
core/src/main/java/io/legado/app/core/a2/progress2/Locator.kt:14:data class Locator(
core/src/main/java/io/legado/app/core/a2/progress2/ProgressStats.kt:16:data class ProgressStats(
core/src/main/java/io/legado/app/core/compute/NumericAggregates.kt:61:data class TimeInterval(
core/src/main/java/io/legado/app/core/stats/ReadingStreak2.kt:55:    data class ReadInterval(
core/src/main/java/io/legado/app/core/perf/FrameBudgetAllocator.kt:195:        data class InvalidFrameDuration(
core/src/main/java/io/legado/app/core/text/layout/coordinate/PageLocator.kt:9:data class PageLocator(
core/src/main/java/io/legado/app/core/text/layout/reflow/Locator.kt:9:data class Locator(
```

### ③ HEAD 符号层

命令：

```
git -c core.quotepath=false ls-tree -r --name-only HEAD | grep -iE 'core/(a2|time|read|book)/'
```

原文输出：HEAD 内无 `a2/timelabel2`、`a2/duration2`、`a2/offset2` 路径；同域邻近为 `a2/progress2/`（Locator / Percent / ProgressStats）、`a2/chronicle2/`（CalendarEra）、`a2/timeline2/`、`a2/zone2/`。

### ④ 远支 origin/green

命令：

```
git -c core.quotepath=false ls-tree -r --name-only origin/green | grep -iE 'a2/(timelabel|duration|offset)'
```

原文输出：

```
[exit=1]
```

远支 `origin/green` 无同域路径。

### 查重判定

- ①②③ 均命中邻近语义（既有进度定位、区间、时长、时辰干支实现）。
- 处置：本单三包一律以 `2` 后缀新包与既有实现并存，**不删、不改、不判废**。
- 对照组 10 项：
  1. `core/src/main/java/io/legado/app/core/a2/chronicle2/CalendarEra.kt`（干支 / 年号换算对照包）
  2. `core/src/main/java/io/legado/app/core/chronicle/GanzhiCosmo.kt`（干支时判对照）
  3. `core/src/main/java/io/legado/app/core/a2/progress2/Locator.kt`（章节偏移定位对照包）
  4. `core/src/main/java/io/legado/app/core/a2/progress2/Percent.kt`（百分比进度对照）
  5. `core/src/main/java/io/legado/app/core/a2/zone2/Region.kt`（跨零点时段对照）
  6. `core/src/main/java/io/legado/app/core/compute/NumericAggregates.kt`（TimeInterval 区间对照）
  7. `core/src/main/java/io/legado/app/core/stats/ReadingStreak2.kt`（ReadInterval 区间对照）
  8. `core/src/main/java/io/legado/app/core/perf/FrameBudgetAllocator.kt`（InvalidFrameDuration 时长对照）
  9. `core/src/main/java/io/legado/app/core/a2/timeline2/`（时间轴对照包）
  10. `core/src/main/java/io/legado/app/core/reading/position/`（阅读位置对照目录）

## §三包契约（类名 + 函数签名）

### 包 1：`core/src/main/java/io/legado/app/core/a2/timelabel2/`

辅助件 `Model.kt`：

- `enum class Mark2 { PLAIN, ASSUMED, CLAMPED, INVALID }`
- `data class ShichenSlot(val index: Int, val branch: String, val label: String, val rangeText: String, val mark: Mark2)`
- `data class GanZhiLabel2(val stem: String, val branch: String, val label: String, val mark: Mark2)`
- `data class ReignLabel(val name: String, val reignYearText: String, val fullLabel: String, val mark: Mark2)`
- `data class YearSpanLabel(val text: String, val mark: Mark2)`

核心件 `TimeLabeler.kt`：

- `object TimeLabeler`
  - `fun shichen(hour: Int, minute: Int = 0): ShichenSlot` —— 十二时辰落桶，子时跨 23:00–01:00，交界归后时。
  - `fun ganZhi(stemIndex: Int, branchIndex: Int): GanZhiLabel2` —— 干支合写标签，下标越界夹末位。
  - `fun reignYear(name: String, reignYear: Long, startYear: Long, endYear: Long): ReignLabel` —— 年号纪年标签，首年称元年。
  - `fun yearSpan(start: Long?, end: Long?): YearSpanLabel` —— 公元区间标签，缺侧开口推定。
  - `internal fun chineseNumeral(n: Long): String` —— 1..99 中文数字。

统计画像件 `TimeLabelStats2.kt`：

- `data class TimeLabelStats2(rounds, shichenCount, ganzhiCount, reignCount, spanCount, assumedCount, clampedCount, invalidCount)`；`companion object { val Empty: TimeLabelStats2 }`
- `class TimeLabelStats2Recorder { fun recordShichen(...); fun recordGanZhi(...); fun recordReign(...); fun recordSpan(...); fun snapshot(): TimeLabelStats2 }`

### 包 2：`core/src/main/java/io/legado/app/core/a2/duration2/`

辅助件 `Model.kt`：

- `enum class Mark2 { PLAIN, ASSUMED, CLAMPED, INVALID }`
- `data class HalfOpenSpan(val start: Long, val end: Long, val mark: Mark2)`（半开 `[start, end)`，`length` 只读）
- `enum class RoundTier(val minutes: Long) { ONE, FIVE, FIFTEEN, THIRTY, HOUR }`
- `data class WallClockGap(val minutes: Long, val crossesMidnight: Boolean, val mark: Mark2)`
- `data class RoundResult(val rounded: Long, val mark: Mark2)`

核心件 `IntervalCalc.kt`：

- `object IntervalCalc`
  - `fun intersect(a: HalfOpenSpan, b: HalfOpenSpan): HalfOpenSpan`
  - `fun union(a: HalfOpenSpan, b: HalfOpenSpan): HalfOpenSpan?`（相离返 null）
  - `fun difference(a: HalfOpenSpan, b: HalfOpenSpan): List<HalfOpenSpan>`
  - `fun roundToTier(minutes: Long, tier: RoundTier): RoundResult`（四舍五入，半值向上）
  - `fun wallGap(t1: Int, t2: Int): WallClockGap`（跨零点按 t2+1440-t1）

统计画像件 `DurationStats2.kt`：

- `data class DurationStats2(rounds, intersectCount, unionCount, diffCount, gapCount, roundCount, assumedCount, clampedCount, invalidCount)`；`companion object { val Empty: DurationStats2 }`
- `class DurationStats2Recorder { fun recordIntersect(...); fun recordUnion(...); fun recordDifference(...); fun recordGap(...); fun recordRound(...); fun snapshot(): DurationStats2 }`

### 包 3：`core/src/main/java/io/legado/app/core/a2/offset2/`

辅助件 `Model.kt`：

- `enum class Mark2 { PLAIN, ASSUMED, CLAMPED, INVALID }`
- `data class ChapterSegment(val index: Int, val startOffset: Int, val endOffset: Int, val length: Int)`
- `data class OffsetPoint(val chapterIndex: Int, val offsetInChapter: Int, val globalOffset: Int, val percent: Double, val mark: Mark2)`
- `data class LocateResult(val point: OffsetPoint?, val mark: Mark2)`
- `data class OffsetConvertResult(val offset: Int, val mark: Mark2)`
- `data class PercentResult(val percent: Double, val mark: Mark2)`

核心件 `OffsetLocator.kt`：

- `object OffsetLocator`
  - `fun totalLength(lengths: List<Int>): Int`
  - `fun locate(globalOffset: Int, lengths: List<Int>): LocateResult`
  - `fun locateChapter(chapterIndex: Int, offsetInChapter: Int, lengths: List<Int>): LocateResult`
  - `fun percentToOffset(percent: Double, totalChars: Int): OffsetConvertResult`
  - `fun offsetToPercent(globalOffset: Int, totalChars: Int): PercentResult`
  - `fun chapterBounds(index: Int, lengths: List<Int>): ChapterSegment?`

统计画像件 `OffsetStats2.kt`：

- `data class OffsetStats2(rounds, locateCount, chapterCount, convertCount, assumedCount, clampedCount, invalidCount)`；`companion object { val Empty: OffsetStats2 }`
- `class OffsetStats2Recorder { fun recordLocate(...); fun recordChapter(...); fun recordConvert(...); fun snapshot(): OffsetStats2 }`

## §45 条测试清单

### timelabel2 · `TimeLabel2Test.kt`（15）

1. `shichenAtZiMidnight` —— 00:30 落子时，区间 23:00–01:00，PLAIN。
2. `shichenAtNoon` —— 12:00 落午时，区间 11:00–13:00。
3. `shichenBoundaryBelongsToLaterBranch` —— 01:00 交界归丑时。
4. `shichenLateNightIsZi` —— 23:30 仍落子时。
5. `shichenHourOutOfRangeClamped` —— 负小时夹回 0，CLAMPED。
6. `shichenMinuteOutOfRangeClamped` —— 分钟 75 夹回 59，CLAMPED。
7. `ganZhiJiaZi` —— 下标 0,0 合写甲子年。
8. `ganZhiGuiHai` —— 下标 9,11 合写癸亥年。
9. `ganZhiIndexClamped` —— 干支下标越界夹末位，CLAMPED。
10. `reignLabelTwentyFifthYear` —— 乾隆二十五年，二十五。
11. `reignLabelFirstYearIsYuan` —— 年号首年称乾隆元年。
12. `reignLabelBlankNameInvalid` —— 空白年号名判 INVALID，不拼文案。
13. `reignLabelReignYearBelowOneInvalid` —— 纪年 <1、起止颠倒均判 INVALID。
14. `yearSpanBothEndsPlain` —— 两端齐备拼 1736–1795，PLAIN。
15. `yearSpanMissingSideAssumedAndBothNullInvalid` —— 缺侧开口 ASSUMED，双缺 INVALID；快照三态对账。

### duration2 · `Duration2Test.kt`（15）

1. `intersectOverlap` —— [0,10)∩[3,8) 落 [3,8)。
2. `intersectTouchingIsEmpty` —— 端点相接交集零长，INVALID。
3. `intersectDisjointIsEmpty` —— 完全相离交集为空。
4. `unionOverlapMerges` —— 重叠两段合并 [0,10)。
5. `unionTouchingMerges` —— 端点相接允许合并。
6. `unionDisjointReturnsNull` —— 相离两段不强行并段，返 null。
7. `differenceRemovesMiddle` —— 中段抠去剩左右两段。
8. `differenceNoOverlapKeepsA` —— 无重叠差集原样返回被减段。
9. `roundToFiveTierHalfUp` —— 就近五档：7→5、8→10（半值向上）。
10. `roundToFifteenTierBoundary` —— 就近十五档：22→15、23→30。
11. `roundNegativeIsInvalid` —— 负时长取整归零，INVALID。
12. `wallGapSameDay` —— 同日 60 分钟差，不跨夜。
13. `wallGapCrossesMidnight` —— 23:00→次日 01:00 跨夜，120 分钟。
14. `wallGapEqualIsZero` —— 同一钟点间隔 0，不记跨夜。
15. `wallGapOutOfRangeClamped` —— 钟点越界夹回 1439，CLAMPED；快照三态对账。

### offset2 · `Offset2Test.kt`（15）

1. `locateFirstChapter` —— 偏移 5 落首章，进度 8.33%。
2. `locateChapterBoundary` —— 偏移 10 落二章章首，章内 0。
3. `locateLastChapter` —— 偏移 55 落末章，章内 25。
4. `locateNegativeOffsetClamped` —— 负偏移夹回 0，CLAMPED。
5. `locateOffsetAtTotalClampedToLast` —— 偏移等于总字数贴尾，夹到末章末位 59。
6. `locateChapterReverseLookup` —— 二章章内 3 反查全书偏移 13。
7. `locateChapterOffsetNegativeClamped` —— 章内负偏移夹回 0，CLAMPED。
8. `locateChapterIndexOutOfRangeInvalid` —— 章号越界返 null，INVALID。
9. `percentToOffsetMiddle` —— 50% 换算偏移 30。
10. `percentToOffsetEndpoints` —— 0%→0、100%→60。
11. `percentToOutOfRangeClamped` —— 百分比越界夹回端点，CLAMPED。
12. `offsetToPercentMiddle` —— 偏移 30 换算 50.0%。
13. `offsetToPercentNegativeIsZero` —— 负偏移换算按 0.0 计。
14. `chapterBoundsSecondChapter` —— 二章半开区间 [10,30)，长度 20。
15. `emptyLayoutInvalidAndRecorderSnapshot` —— 空目录 / 负长度判 INVALID；快照三态对账。

## §四闸末行原文

```
KOTLIN-LINT: PASS（12 个文件；静态扫描无未用导入、无平台类型引用，实跑待 CI）
✓ core 纯净：9 个 main .kt 无平台/androidx 与 ui 反向依赖
✓ core 纯净：3 个 test .kt 无平台/androidx 与 ui 反向依赖
ORPHAN-ENTRIES: PASS（扫描声明 25 个，孤儿 0）
LINE-BUDGET: DONE（12 件，超档 0；只报不拦，档位以派单 R 为准）
```

## §三态说明

三包共用同一套四值枚举 `Mark2`（包内各自声明，不跨包引用）：

- `PLAIN`：正常落桶 / 正常区间 / 正常定位，无推定、钳制、非法情形。
- `ASSUMED`：兜底推定态。timelabel2 中年号超大纪年回落阿拉伯数字、年份区间缺一端按开口展示；本包不据推定值下强结论。
- `CLAMPED`：越界钳制态。时 / 分 / 干支下标越界；钟点越界夹回一日内；偏移 / 章号 / 百分比越界夹回合法端点。
- `INVALID`：非法输入态。空年号名、纪年非正、区间反转、时长为负、目录为空、章节长度为负、总字数非正；非法结果不进正式标签与定位。

另：`RoundTier` 是取整刻度档位枚举，与三态标记正交，不混用。

## §二阶与三阶影响

- 二阶（直接接口面）：三包均为纯函数入口，入参不可变 data class、出参只读回执；后续时间轴标签、时长统计、阅读进度定位页只需调用 `TimeLabeler` / `IntervalCalc` / `OffsetLocator` 对象方法，不感知内部累加器与快照。统计画像件独立累计，不污染单次回执。
- 二阶（与对照包隔离）：本单包名、类名均带 `2` 后缀，与 `progress2`、`chronicle2`、`zone2` 及 `compute/stats/perf` 既有实现无符号重叠；后续上层可逐包灰度对照口径，旧包不删不判废。职责边界：干支 / 年号换算归 chronicle2，本包只做定型结果的文案格式化；进度字数累计口径归上层排版引擎，本包只做偏移与比值换算。
- 三阶（长期维护）：时辰循环、取整档位、夹取边界均为显式口径，策略调参不改内核；三态枚举把“推定 / 钳制 / 非法”从字符串散点收敛为类型约束，新增边界情形时编译器可兜底检查。
- 三阶（边界兜底完备性）：空目录、负长度、负偏移、贴尾偏移、章号越界、百分比越界、钟点跨夜、区间相接 / 相离 / 反转、负时长、双缺年份均有显式口径，不留空白态与崩溃路径；除零在百分比换算两处均做了总字数非正保护。

## §未验证项

- 未本地编译（禁跑 gradlew / gradle / javac / kotlinc）；单测未在 JVM 实跑，编译与测试结果待云端 CI `green-next` 验证。
- 统计画像件的跨轮累计口径仅由单测快照断言覆盖，未接真实上层流量校验分布。
- 中文数字格式化只覆盖 1..99；≥100 纪年回落阿拉伯数字口径，未接入史料年表与正史避讳称谓。

---

域: core/a2/timelabel2,core/a2/duration2,core/a2/offset2
未验证: 编译+单测，待 green-next
state: 待验

RECEIPT: W336 | 新建 12 | 测试 45 条 | 判废 0 | 对照组 10
