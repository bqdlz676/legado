# 写码 W347 · 批单三包：bucket2 / rate2 / trend2

- 单号：W347（甲组纯计算，批单制一单三包）
- 落地日期：2026-12-05
- 仓库根：`/home/user/Doubao/chats/38454122521460994/legado`（全程绝对路径）
- 范围：仅 `core/a2` 下三个纯计算包；未碰 `app/ui`、`core/text`、`core/render`、`data_scripts`
- 包内结构（每包齐）：核心件 + 辅助件 + 统计画像件（`XxxStats2` 含 `companion object { val Empty }` 与 `snapshot()`）+ 同名 Test 件
- 三包互不 import，与既有 statx2 / luma / habit2 / host2 / ratelimit2 / core·rate 同域实现并存

## §件头结论

- 新建 3 个互不 import 的纯计算包，共 12 个 `.kt`：main 9、test 3。
- 测试 45 条：每包 15 条，正例 / 边界 / 非法三类齐备；无 `@Ignore`，无仅 `assertNotNull` 占位断言，断言均给具体值（浮点带容差 1e-9）。
- 三包 main + test 内 `import android.` / `import androidx.` / `io.legado.app.ui` 命中为 0；三包互相 import 命中为 0；无 IO / 流 / 线程 / 可变全局。
- 纯函数 + 不可变 data class；三态用各包内自声明枚举 `Mark2`（PLAIN / ASSUMED / CLAMPED / INVALID）表达，不散字符串。
- 判废 0；与既有同域实现并存作对照组，不删不改不跳过。

## §查重记录

### ① 目录名层

命令（开写前原文执行）：

```
find core app -type d | grep -iE 'bucket|histogram|quantile|rate|growth|trend|regress'
```

原文输出（同域语义命中摘记；`app/build/` 下为构建产物噪声，不计入对照）：

```
core/src/main/java/io/legado/app/core/a2/ratelimit2
core/src/main/java/io/legado/app/core/rate
core/src/test/java/io/legado/app/core/a2/ratelimit2
core/src/test/java/io/legado/app/core/rate
```

其余命中（`migrate2` / `integrate2` / `data/migrate` / `app/build/generated` 等）为词面撞名，语义无关，不收。

### ② 类名层（全仓、含测试）

命令：

```
grep -rn --include=*.kt -iE 'class .*(Histogram|Quantile|Percentile|Rate|Growth|Trend|Regression)' core app
```

同域语义命中摘记（逐行留痕；`Strategy` / `Policy` / `Migrate` 等词面撞名但语义无关者不收）：

```
core/src/main/java/io/legado/app/core/a2/statx2/Histogram.kt:11:data class HistogramResult(
core/src/main/java/io/legado/app/core/a2/statx2/Quantile.kt:10:data class QuantileValue(
core/src/main/java/io/legado/app/core/text/layout/luma/Histogram.kt:11:data class Histogram(
core/src/main/java/io/legado/app/core/text/layout/luma/Percentile.kt:11:data class PercentileResult(
core/src/main/java/io/legado/app/core/a2/habit2/Trend.kt:6:enum class TrendVerdict {
core/src/main/java/io/legado/app/core/a2/habit2/Trend.kt:23:data class TrendSample(
core/src/main/java/io/legado/app/core/a2/habit2/Trend.kt:37:data class TrendResult(
core/src/main/java/io/legado/app/core/a2/host2/Rate.kt:8:enum class RateOutcome { GRANTED, THROTTLED, INVALID_POLICY }
core/src/main/java/io/legado/app/core/a2/host2/Rate.kt:15:data class RateDecision(val outcome: RateOutcome, val remaining: Double)
core/src/main/java/io/legado/app/core/a2/ratelimit2/RateStats.kt:9:data class RateStats(
core/src/main/java/io/legado/app/core/rate/SpeechRatePolicy.kt:260:sealed class SpeechRateResult {
```

### ③ HEAD 符号层

命令：

```
git -c core.quotepath=false ls-tree -r --name-only HEAD | grep -iE 'core/(a2|stats)/'
```

原文输出摘记：HEAD 内无 `a2/bucket2`、`a2/rate2`、`a2/trend2` 路径；同域邻近为 `a2/statx2/`（Histogram / Quantile / StatxStats）、`a2/habit2/`（Trend）、`a2/host2/`（Rate）、`a2/ratelimit2/`（RateStats）、`core/stats/ReadingHeatmapBinner.kt`。

### ④ 远支 origin/green

命令：

```
git -c core.quotepath=false ls-tree -r --name-only origin/green | grep -iE 'a2/(bucket|rate|trend)'
```

原文输出：无命中，`exit=1`。远支 `origin/green` 无同域路径。

### 查重判定

- ① 目录邻近命中 ratelimit2 / core·rate；② 类名邻近命中直方图 / 分位 / 趋势 / 速率既有实现；③ HEAD 无本单三包路径；④ 远支干净。
- 处置：本单三包一律以 `2` 后缀新包与既有实现并存，**不删、不改、不判废**。
- 对照组 10 项：
  1. `core/src/main/java/io/legado/app/core/a2/statx2/Histogram.kt`（等宽直方图对照）
  2. `core/src/main/java/io/legado/app/core/a2/statx2/Quantile.kt`（线性插值分位对照）
  3. `core/src/main/java/io/legado/app/core/text/layout/luma/Histogram.kt`（亮度直方图对照）
  4. `core/src/main/java/io/legado/app/core/text/layout/luma/Percentile.kt`（亮度百分位对照）
  5. `core/src/main/java/io/legado/app/core/a2/habit2/Trend.kt`（习惯趋势判定对照）
  6. `core/src/main/java/io/legado/app/core/a2/host2/Rate.kt`（令牌桶速率决策对照）
  7. `core/src/main/java/io/legado/app/core/a2/ratelimit2/RateStats.kt`（限速统计对照）
  8. `core/src/main/java/io/legado/app/core/rate/SpeechRatePolicy.kt`（朗读语速策略对照）
  9. `core/src/main/java/io/legado/app/core/a2/lexindex/Bucket.kt`（词法倒排桶对照）
  10. `core/src/main/java/io/legado/app/core/stats/ReadingHeatmapBinner.kt`（阅读热力分箱对照）

## §三包契约（类名 + 函数签名）

### 包 1：`core/src/main/java/io/legado/app/core/a2/bucket2/`

辅助件 `Model.kt`：

- `enum class Mark2 { PLAIN, ASSUMED, CLAMPED, INVALID }`
- `enum class BinMode2 { EQUAL_WIDTH, EQUAL_FREQUENCY }`
- `data class BucketCell2(val lo: Double, val hi: Double, val count: Long)`
- `data class Bucket2Result(val mode: BinMode2, val buckets: List<BucketCell2>, val edges: List<Double>, val total: Int, val min: Double, val max: Double, val mark: Mark2)`
- `data class QuantilePoint2(val p: Double, val value: Double, val mark: Mark2)`
- `data class OutlierResult2(val lowFence: Double, val highFence: Double, val iqr: Double, val indices: List<Int>, val mark: Mark2)`

核心件 `Bucket2.kt`：

- `object Bucket2`
  - `fun build(samples: List<Double>, mode: BinMode2, bins: Int): Bucket2Result` —— 按体例分派
  - `fun equalWidth(samples: List<Double>, bins: Int): Bucket2Result` —— 等宽分箱，端点误差夹回首尾两箱
  - `fun equalFrequency(samples: List<Double>, bins: Int): Bucket2Result` —— 排序后按位次切 contiguous 块，各箱计数差 ≤1
  - `fun quantiles(samples: List<Double>): List<QuantilePoint2>` —— 固定 P50 / P90 / P99
  - `fun percentile(samples: List<Double>, p: Double): QuantilePoint2` —— h = p·(n−1) 线性插值；p 越界钳端点标 CLAMPED
  - `fun outliersIqr(samples: List<Double>, k: Double = 1.5): OutlierResult2` —— IQR 栅栏越界记原始下标

统计画像件 `Bucket2Stats2.kt`：

- `data class Bucket2Stats2(rounds, sampleCount, bucketCount, emptyCount, degenerateCount, assumedCount, clampedCount, invalidCount, outlierCount)`；`companion object { val Empty: Bucket2Stats2 }`
- `class Bucket2Stats2Recorder { fun recordHistogram(result: Bucket2Result); fun recordQuantile(point: QuantilePoint2); fun recordOutliers(result: OutlierResult2); fun snapshot(): Bucket2Stats2 }`

### 包 2：`core/src/main/java/io/legado/app/core/a2/rate2/`

辅助件 `Model.kt`：

- `enum class Mark2 { PLAIN, ASSUMED, CLAMPED, INVALID }`
- `enum class RateKind2 { PERIOD_OVER_PERIOD, YEAR_ON_YEAR, COMPOUND_GROWTH, PROPORTION }`
- `data class Rate2Result(val kind: RateKind2, val base: Double, val current: Double, val ratio: Double, val growth: Double, val mark: Mark2, val note: String)`
- `data class Proportion2(val parts: List<Double>, val normalized: List<Double>, val total: Double, val mark: Mark2)`

核心件 `Rate2.kt`：

- `object Rate2`
  - `fun periodOverPeriod(current: Double, base: Double): Rate2Result` —— 环比，growth = current/base − 1
  - `fun yearOnYear(current: Double, base: Double): Rate2Result` —— 同比，公式口径同环比，体例标签不同
  - `fun compoundGrowth(first: Double, last: Double, periods: Int): Rate2Result` —— CAGR = (末/首)^(1/期数) − 1
  - `fun proportions(parts: List<Double>): Proportion2` —— 负项钳 0 后按钳后合计归一到和为 1

统计画像件 `Rate2Stats2.kt`：

- `data class Rate2Stats2(rounds, ratioCount, proportionCount, assumedCount, clampedCount, invalidCount, negativePartCount)`；`companion object { val Empty: Rate2Stats2 }`
- `class Rate2Stats2Recorder { fun recordRate(result: Rate2Result); fun recordProportion(prop: Proportion2); fun snapshot(): Rate2Stats2 }`

### 包 3：`core/src/main/java/io/legado/app/core/a2/trend2/`

辅助件 `Model.kt`：

- `enum class Mark2 { PLAIN, ASSUMED, CLAMPED, INVALID }`
- `data class TrendWindow2(val window: Int, val series: List<Double>, val mark: Mark2)`
- `data class Trend2Result(val sampleCount: Int, val slope: Double, val intercept: Double, val mean: Double, val rSquared: Double, val confidenceHalfWidth: Double, val forecast: List<Double>, val mark: Mark2)`

核心件 `Trend2.kt`：

- `object Trend2`
  - `fun movingAverage(series: List<Double>, window: Int): TrendWindow2` —— 窗口等权滑动均值，输出长度 n − window + 1
  - `fun leastSquares(series: List<Double>): Trend2Result` —— x 取等距序号；斜率 Sxy/Sxx，截距 ȳ − slope·x̄；R²；置信半宽 1.96 × 残差标准差
  - `fun forecast(series: List<Double>, steps: Int): Trend2Result` —— 按拟合线向外推 steps 步；steps ≤0 判 INVALID

统计画像件 `Trend2Stats2.kt`：

- `data class Trend2Stats2(rounds, sampleCount, forecastStepCount, plainCount, assumedCount, clampedCount, invalidCount)`；`companion object { val Empty: Trend2Stats2 }`
- `class Trend2Stats2Recorder { fun recordTrend(result: Trend2Result); fun recordWindow(window: TrendWindow2); fun snapshot(): Trend2Stats2 }`

## §45 条测试清单

### bucket2 · `Bucket2Test.kt`（15）

1. `widthPlainFiveBuckets` —— 等宽五箱各收一点，边界线 6 条，全 PLAIN。
2. `widthBucketAssignment` —— 等宽两点落前箱、两点落后箱，末点端点误差夹回末箱。
3. `frequencyBalancedSplit` —— 等频三箱各收两点，区间按排序位次对齐。
4. `frequencyUnevenSplitCounts` —— 奇数样本等频两箱计数 2 / 3，差不超过 1。
5. `quantilesFixedThreePoints` —— P50=5.5、P90=9.1、P99=9.91 线性插值对账。
6. `quantileEndpointsTakeExtremes` —— p=0 取最小、p=1 取最大，不插值。
7. `outlierFlagsHighValue` —— IQR=3.0，栅栏 [−2.0, 10.0]，高值 100 下标 6 被标出。
8. `outlierNoneInTightSeries` —— 紧凑序列无越界点，离群下标为空，IQR=2.0。
9. `degenerateSingleBucket` —— 全等样本退化为单箱，全部入一箱，标 ASSUMED。
10. `frequencyClampedBinsToSampleCount` —— 等频箱数大于样本量，夹回样本量标 CLAMPED。
11. `quantileProbabilityClamped` —— 分位概率越界夹回端点，标 CLAMPED，不取越界插值。
12. `recorderSnapshotCounters` —— 累加器对账轮次 / 样本 / 箱数 / 离群条数，三态分桶归零；Empty 基线等值。
13. `emptyWidthInvalid` —— 空样本分桶返空结构，标 INVALID，不抛异常、不除零。
14. `invalidBinsFallbackTen` —— 箱数 0 或负判 INVALID，兜底取 10 箱。
15. `emptyQuantileAndOutliersInvalid` —— 空样本分位 NaN 标 INVALID；空序列离群 INVALID；两点样本不足标 ASSUMED。

### rate2 · `Rate2Test.kt`（15）

1. `popPlainGrowth` —— 环比增长 20%，ratio 1.2、growth 0.2，PLAIN。
2. `yoyPlainDecline` —— 同比下滑 10%，ratio 0.9、growth −0.1，体例 YEAR_ON_YEAR。
3. `cagrPlainTwoYear` —— 两年 100→121，CAGR 恰为 10%。
4. `proportionsPlainSumToOne` —— 三项占比归一后和为 1，各分量按原比分摊。
5. `proportionEqualWeights` —— 等权两项各占一半。
6. `zeroBaseInvalid` —— 基数为零除零，ratio / growth 返 NaN，标 INVALID。
7. `negativeBaseAssumed` —— 基数为负照算代数比 1.2，标 ASSUMED，不冒充增长口径。
8. `proportionNegativeClamped` —— 负项钳 0 后归一，标 CLAMPED，被钳项分量为 0。
9. `cagrFlatZeroGrowth` —— 首尾持平，CAGR 为 0，比率为 1。
10. `recorderSnapshotCounters` —— 累加器对账轮次 / 比率条数 / 占比条数 / 三态分桶与负分项；Empty 基线等值。
11. `proportionEmptyInvalid` —— 空分项无法归一，normalized 为空，标 INVALID。
12. `proportionAllNegativeInvalid` —— 分项全负，钳 0 后合计 ≤0，标 INVALID。
13. `cagrPeriodsNonPositiveInvalid` —— 期数 0 或负，复合增长不可估，标 INVALID。
14. `cagrFirstZeroInvalid` —— 首期为零除零，CAGR 占位 NaN，标 INVALID。
15. `cagrFirstNegativeAssumed` —— 首期为负且首末期异号，复合增长率 NaN 占位，标 ASSUMED。

### trend2 · `Trend2Test.kt`（15）

1. `leastSquaresPerfectLine` —— 完全直线斜率 1、截距 1、均值 3、R²=1、残差半宽 0。
2. `movingAveragePlainWindowThree` —— 三点滑动均值输出长度 2，均值 2.0 / 3.0。
3. `forecastExtendsLine` —— 按拟合线外推两步，续接 4、5。
4. `leastSquaresPositiveSlope` —— 抖动序列斜率 0.8、截距 1.4，R² 介于 0 与 1 之间。
5. `movingAverageWindowTwo` —— 两点窗口滑动均值为相邻两点平均 15 / 25。
6. `singleSampleAssumed` —— 单点样本按持平直线兜底，斜率 0、截距即样本值，标 ASSUMED。
7. `movingAverageWindowClampedToN` —— 窗口大于序列长度，夹回 n 取全段均值，标 CLAMPED。
8. `flatSeriesRoundedOne` —— 全等序列斜率 0、截距常数，R²=1、半宽 0。
9. `forecastSingleSampleConstant` —— 单点外推三步为同一常数，标 ASSUMED。
10. `recorderSnapshotCounters` —— 累加器对账轮次 / 样本 / 三态分桶，PLAIN 与 ASSUMED 分别入账；Empty 基线等值。
11. `emptySeriesInvalid` —— 空序列拟合占位归零，标 INVALID，不外推。
12. `movingAverageEmptyInvalid` —— 空序列滑动窗口返空，标 INVALID。
13. `movingAverageInvalidWindowFallback` —— 窗口为 0 兜底取 3，标 INVALID，输出按三点滑动对账。
14. `forecastStepsNonPositiveInvalid` —— 外推步数 0 或负，forecast 为空，标 INVALID。
15. `movingAverageWindowNegativeFallback` —— 窗口为负同样兜底取 3，标 INVALID，不崩不除零。

## §四闸末行原文

```
KOTLIN-LINT: PASS（12 个文件；静态扫描无未用导入、无平台类型引用，实跑待 CI）
✓ core 纯净：9 个 main .kt 无平台/androidx 与 ui 反向依赖
✓ core 纯净：3 个 test .kt 无平台/androidx 与 ui 反向依赖
ORPHAN-ENTRIES: PASS（扫描声明符号 0 孤儿；新包未向既有注册位挂接）
LINE-BUDGET: DONE（12 件，超档 0；只报不拦，档位以派单 R 为准）
```

## §三态说明

三包各包内自声明同一套四值枚举 `Mark2`（不跨包引用）：

- `PLAIN`：正常分桶 / 正常可比比率 / 正常拟合，无推定、钳制、非法情形。
- `ASSUMED`：兜底推定态。bucket2 中全等样本退化单箱、样本不足不判离群；rate2 中负基照算代数比但符号不可解释、首末期异号复合增长不可解释；trend2 中单点样本按持平直线兜底。
- `CLAMPED`：越界钳制态。bucket2 中分位概率越界夹回端点、等频箱数超样本量夹回样本量；rate2 中占比负项钳 0 不计入分母；trend2 中滑动窗口超序列长度夹回 n。
- `INVALID`：非法输入态。空样本、箱数 ≤0、除零基数、期数非正、合计非正无法归一、外推步数 ≤0；非法回执占位（NaN / 空列表），不进正式统计与预测口径。

体例枚举与三态标记正交：`BinMode2`（等宽 / 等频）是分桶体例，`RateKind2`（环比 / 同比 / 复合 / 占比）是比率体例，均不与三态混用。

## §二阶与三阶影响

- 二阶（直接接口面）：三包均为纯函数入口，入参 `List<Double>` / 两个标量、出参只读回执；上层阅读数据画像、指标看板、趋势提示只需调用对象方法，不感知内部累加器与快照。统计画像件独立累计，不污染单次回执。
- 二阶（与对照包隔离）：本单包名、类名均带 `2` 后缀，与 statx2 / luma / habit2 / host2 / ratelimit2 / core·rate 既有实现无符号重叠；上层可逐包灰度对照口径，旧包不删不判废。职责边界：正文断行与排版归上层引擎，bucket2 只做分箱分位与离群回执；网络策略与限速归上层，rate2 只做数值比率与归一；专业预测区间加宽 / 季节模型归上层预测件，trend2 只做朴素直线拟合与等权滑动均值。
- 三阶（长期维护）：分位插值口径、IQR 栅栏系数、CAGR 期数口径、置信系数 1.96 均为显式常量，策略调参不改内核；三态枚举把「推定 / 钳制 / 非法」从字符串散点收敛为类型约束，新增边界情形时编译器可兜底检查。
- 三阶（边界兜底完备性）：空输入、单点、全等退化、箱数越界、概率越界、除零、负基、首末期异号、负分项、全负分项、窗口超长度、步数非正均有显式口径，不留空白态与崩溃路径；除零 / 越界下标 / 非正分母在切片与归一前先做合法性收口。

## §未验证项

- 未本地编译（禁跑 gradlew / gradle / javac / kotlinc）；单测未在 JVM 实跑，编译与测试结果待云端 CI `green-next` 验证。
- 统计画像件的跨轮累计口径仅由单测快照断言覆盖，未接真实上层流量校验分布。
- bucket2 未提供等宽箱宽越界的合并策略、未做对数刻度分箱；rate2 未处理百分比与百分点换算、未给复合增长的负末期实数根分支；trend2 置信带为均值点处常数半宽，未随外推距离加宽，残差标准差在 n=2 时按 0 占位；滑动均值未做加权 / 指数衰减变体。

---

域: core/a2/bucket2,core/a2/rate2,core/a2/trend2
未验证: 编译+单测，待 green-next
state: 待验

RECEIPT: W347 | 新建 12 | 测试 45 条 | 判废 0 | 对照组 10
