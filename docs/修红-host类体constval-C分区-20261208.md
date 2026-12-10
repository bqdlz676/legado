# 修红报告 · host 类体 const val / 前向引用 · C 分区 · 20261208

- 仓库：`/home/user/Doubao/chats/38454122521460994/legado`
- 核查根目录（仅限下列精确包，未做整仓扫描/全树 glob）：`core/src/main/java/io/legado/app/core/host/`
- 每包仅看三件：`<包>/Model.kt`、`<包>/Host.kt`、`<包>/Stats.kt`；测试文件未读未改。
- 修法口径：类体内的常量一律上提到 import 段之后、文件第一个类声明之前，写成 `private const val <名>: <类型> = <原值>`，取值/类型/字段名逐字不变；公式、阈值、类名、包名、文件路径均未动。
- 禁项遵守：未跑 git、未跑 gradlew/gradle/javac/kotlinc、未读规格/机制文档、未改测试文件。编译面待云端 CI。

## 一、包清单核查结果（11 包逐条）

1. `readingpinax6` —— 已修。Host.kt 类体尾部 5 个实例常量上提为顶层 `private const val`；Model/Stats 干净。
2. `readingpinax7` —— 已修。Host.kt 类体尾部 7 个实例常量上提为顶层 `private const val`；Model/Stats 干净。
3. `readingpinax8` —— 已修。Host.kt 类体尾部 9 个实例常量上提为顶层 `private const val`；Model/Stats 干净。
4. `readingpinax9` —— 已修。Host.kt 类体尾部 6 个数值常量上提为顶层 `private const val`；`gates: List<Int>` 为列表字面量、非编译期常量，不能标 const，保留类体实例属性（仅方法内引用，无前向初始化依赖）；Model/Stats 干净。
5. `readingpinax10` —— 已修。Host.kt 类体尾部 4 个实例常量上提为顶层 `private const val`；Model/Stats 干净。
6. `readingpinax11` —— 干净（本单未改）。Host.kt 常量本就在顶层 `private const val`，类体内无 `const val`、无前向引用。
7. `readingpinax12` —— 干净（本单未改）。同上。
8. `readingpinax13` —— 干净（本单未改）。同上。
9. `readingpinax14` —— 干净（本单未改）。同上。
10. `shelfmeniscus6` —— 已修。Host.kt 类体尾部 9 个实例常量上提为顶层 `private const val`；Model/Stats 干净。
11. `shelfmeniscus7` —— 已修。Host.kt 残留 4 个类体实例常量上提为顶层 `private const val`；既有 `BUCKET_COUNT` 经核对已是顶层 `private const val`，与本单口径一致，未改动。Model/Stats 干净。

- 目录缺失：无。11 个包目录均存在，三件套齐备。

## 二、逐文件改动对照

### 1. `readingpinax6/Host.kt`
绝对路径：`/home/user/Doubao/chats/38454122521460994/legado/core/src/main/java/io/legado/app/core/host/readingpinax6/Host.kt`

- 删掉（类体尾部，原 companion 之后）：
  - `private val SLIPS_MIN: Int = 0`
  - `private val SLIPS_MAX: Int = 36`
  - `private val GAP_MIN: Int = 0`
  - `private val GAP_MAX: Int = 10`
  - `private val GAP_SPLIT: Int = 6`
- 新增（import `kotlin.math.round` 之后、类文档注释之前，现第 5–10 行）：
  - `/** 域内边界与分段阈值：const 只能放顶层（类体内 const val 非法、实例属性前向引用非法），仅此文件使用。 */`
  - `private const val SLIPS_MIN: Int = 0`
  - `private const val SLIPS_MAX: Int = 36`
  - `private const val GAP_MIN: Int = 0`
  - `private const val GAP_MAX: Int = 10`
  - `private const val GAP_SPLIT: Int = 6`

### 2. `readingpinax7/Host.kt`
绝对路径：`/home/user/Doubao/chats/38454122521460994/legado/core/src/main/java/io/legado/app/core/host/readingpinax7/Host.kt`

- 删掉（类体尾部）：
  - `private val SLIPS_MIN: Int = 0`
  - `private val SLIPS_MAX: Int = 36`
  - `private val MARGIN_MIN: Int = 0`
  - `private val MARGIN_MAX: Int = 14`
  - `private val WINDOW_SIZE: Int = 3`
  - `private val SLIPS_DENOM: Double = 36.0`
  - `private val MARGIN_DENOM: Double = 14.0`
- 新增（import `kotlin.math.floor` 之后、类文档注释之前，现第 5–12 行）：
  - `/** 域内边界、窗口容量与折算分母：const 只能放顶层（类体内 const val 非法、实例属性前向引用非法），仅此文件使用。 */`
  - `private const val SLIPS_MIN: Int = 0`
  - `private const val SLIPS_MAX: Int = 36`
  - `private const val MARGIN_MIN: Int = 0`
  - `private const val MARGIN_MAX: Int = 14`
  - `private const val WINDOW_SIZE: Int = 3`
  - `private const val SLIPS_DENOM: Double = 36.0`
  - `private const val MARGIN_DENOM: Double = 14.0`

### 3. `readingpinax8/Host.kt`
绝对路径：`/home/user/Doubao/chats/38454122521460994/legado/core/src/main/java/io/legado/app/core/host/readingpinax8/Host.kt`

- 删掉（类体尾部）：
  - `private val SLIPS_MIN: Int = 0`
  - `private val SLIPS_MAX: Int = 36`
  - `private val BAND_MIN: Int = 0`
  - `private val BAND_MAX: Int = 8`
  - `private val SAMPLE_SCALE: Double = 10000.0`
  - `private val SLIPS_WEIGHT: Double = 0.7`
  - `private val BAND_WEIGHT: Double = 0.3`
  - `private val EMA_PREV_WEIGHT: Int = 3`
  - `private val EMA_DIVISOR: Int = 4`
- 新增（import `kotlin.math.round` 之后、类文档注释之前，现第 5–14 行）：
  - `/** 域内边界、样本系数与 EMA 权重：const 只能放顶层（类体内 const val 非法、实例属性前向引用非法），仅此文件使用。 */`
  - `private const val SLIPS_MIN: Int = 0`
  - `private const val SLIPS_MAX: Int = 36`
  - `private const val BAND_MIN: Int = 0`
  - `private const val BAND_MAX: Int = 8`
  - `private const val SAMPLE_SCALE: Double = 10000.0`
  - `private const val SLIPS_WEIGHT: Double = 0.7`
  - `private const val BAND_WEIGHT: Double = 0.3`
  - `private const val EMA_PREV_WEIGHT: Int = 3`
  - `private const val EMA_DIVISOR: Int = 4`

### 4. `readingpinax9/Host.kt`
绝对路径：`/home/user/Doubao/chats/38454122521460994/legado/core/src/main/java/io/legado/app/core/host/readingpinax9/Host.kt`

- 删掉（类体尾部）：
  - `private val SLIPS_MIN: Int = 0`
  - `private val SLIPS_MAX: Int = 36`
  - `private val COEFFICIENT: Int = 250`
  - `private val STAGE_FULL: Int = 3`
  - `private val STAGE_SCORE_BASE: Int = 1000`
  - `private val SCORE_DIVISOR: Int = 10`
- 新增（package 声明之后、类文档注释之前，现第 3–9 行；本文件无 import 段）：
  - `/** 域内边界、折算系数与得分基数：const 只能放顶层（类体内 const val 非法、实例属性前向引用非法），仅此文件使用。 */`
  - `private const val SLIPS_MIN: Int = 0`
  - `private const val SLIPS_MAX: Int = 36`
  - `private const val COEFFICIENT: Int = 250`
  - `private const val STAGE_FULL: Int = 3`
  - `private const val STAGE_SCORE_BASE: Int = 1000`
  - `private const val SCORE_DIVISOR: Int = 10`
- 保留未动：`private val gates: List<Int> = listOf(2000, 4000, 7000)`。列表字面量不是编译期常量，不能标 `const`；仅在方法 `onSubmit` 内按下标读取，无属性初始化期前向依赖。

### 5. `readingpinax10/Host.kt`
绝对路径：`/home/user/Doubao/chats/38454122521460994/legado/core/src/main/java/io/legado/app/core/host/readingpinax10/Host.kt`

- 删掉（类体尾部）：
  - `private val SLIPS_MIN: Int = 0`
  - `private val SLIPS_MAX: Int = 36`
  - `private val COEFFICIENT: Int = 150`
  - `private val OVERFLOW: Int = 10000`
- 新增（package 声明之后、类文档注释之前，现第 3–7 行；本文件无 import 段）：
  - `/** 域内边界、折算系数与溢出阈值：const 只能放顶层（类体内 const val 非法、实例属性前向引用非法），仅此文件使用。 */`
  - `private const val SLIPS_MIN: Int = 0`
  - `private const val SLIPS_MAX: Int = 36`
  - `private const val COEFFICIENT: Int = 150`
  - `private const val OVERFLOW: Int = 10000`

### 6. `shelfmeniscus6/Host.kt`
绝对路径：`/home/user/Doubao/chats/38454122521460994/legado/core/src/main/java/io/legado/app/core/host/shelfmeniscus6/Host.kt`

- 删掉（类体尾部）：
  - `private val SPAN_MIN: Int = 0`
  - `private val SPAN_MAX: Int = 20`
  - `private val RISE_MIN: Int = 0`
  - `private val RISE_MAX: Int = 14`
  - `private val BROAD_ON: Int = 180`
  - `private val BROAD_OFF: Int = 120`
  - `private val STEEP_RISE_FACTOR: Int = 5`
  - `private val STEEP_SPAN_ON_FACTOR: Int = 3`
  - `private val STEEP_SPAN_OFF_FACTOR: Int = 2`
- 新增（import `kotlin.math.floor` 之后、类文档注释之前，现第 5–14 行）：
  - `/** 域内边界与滞回阈值/系数：const 只能放顶层（类体内 const val 非法、实例属性前向引用非法），仅此文件使用。 */`
  - `private const val SPAN_MIN: Int = 0`
  - `private const val SPAN_MAX: Int = 20`
  - `private const val RISE_MIN: Int = 0`
  - `private const val RISE_MAX: Int = 14`
  - `private const val BROAD_ON: Int = 180`
  - `private const val BROAD_OFF: Int = 120`
  - `private const val STEEP_RISE_FACTOR: Int = 5`
  - `private const val STEEP_SPAN_ON_FACTOR: Int = 3`
  - `private const val STEEP_SPAN_OFF_FACTOR: Int = 2`

### 7. `shelfmeniscus7/Host.kt`
绝对路径：`/home/user/Doubao/chats/38454122521460994/legado/core/src/main/java/io/legado/app/core/host/shelfmeniscus7/Host.kt`

- 删掉（类体尾部）：
  - `private val SPAN_MIN: Int = 0`
  - `private val SPAN_MAX: Int = 20`
  - `private val BUCKET_DIVISOR: Int = 4`
  - `private val MAX_BUCKET_INDEX: Int = 5`
- 新增（紧接既有顶层 `BUCKET_COUNT` 之后，现第 7–10 行）：
  - `private const val SPAN_MIN: Int = 0`
  - `private const val SPAN_MAX: Int = 20`
  - `private const val BUCKET_DIVISOR: Int = 4`
  - `private const val MAX_BUCKET_INDEX: Int = 5`
- 既有项核对：`private const val BUCKET_COUNT: Int = 6`（现第 6 行）上一版已按顶层 const 修过，本单确认口径一致，未改；类体属性 `private val bucketCounts: IntArray = IntArray(BUCKET_COUNT)`（现第 24 行）引用的常量声明行（第 6 行）早于使用行（第 24 行），无前向初始化错误。

### 未改动文件说明

- `readingpinax11`、`readingpinax12`、`readingpinax13`、`readingpinax14`：Host.kt 常量本就在顶层 `private const val`，Model.kt / Stats.kt 无常量、无前向引用，本单一行未改。
- 全部 11 包的 `Model.kt`、`Stats.kt`：均为 data class / sealed class 声明，无 `const val`，无属性初始化期前向引用，未改。

## 三、grep 复核输出

### 3.1 各包 `const val` 落点（顶层，类声明之前）

```
## readingpinax6
readingpinax6/Host.kt:5:/** 域内边界与分段阈值：const 只能放顶层（类体内 const val 非法、实例属性前向引用非法），仅此文件使用。 */
readingpinax6/Host.kt:6:private const val SLIPS_MIN: Int = 0
readingpinax6/Host.kt:7:private const val SLIPS_MAX: Int = 36
readingpinax6/Host.kt:8:private const val GAP_MIN: Int = 0
readingpinax6/Host.kt:9:private const val GAP_MAX: Int = 10
readingpinax6/Host.kt:10:private const val GAP_SPLIT: Int = 6
## readingpinax7
readingpinax7/Host.kt:5:/** 域内边界、窗口容量与折算分母：const 只能放顶层（类体内 const val 非法、实例属性前向引用非法），仅此文件使用。 */
readingpinax7/Host.kt:6:private const val SLIPS_MIN: Int = 0
readingpinax7/Host.kt:7:private const val SLIPS_MAX: Int = 36
readingpinax7/Host.kt:8:private const val MARGIN_MIN: Int = 0
readingpinax7/Host.kt:9:private const val MARGIN_MAX: Int = 14
readingpinax7/Host.kt:10:private const val WINDOW_SIZE: Int = 3
readingpinax7/Host.kt:11:private const val SLIPS_DENOM: Double = 36.0
readingpinax7/Host.kt:12:private const val MARGIN_DENOM: Double = 14.0
## readingpinax8
readingpinax8/Host.kt:5:/** 域内边界、样本系数与 EMA 权重：const 只能放顶层（类体内 const val 非法、实例属性前向引用非法），仅此文件使用。 */
readingpinax8/Host.kt:6:private const val SLIPS_MIN: Int = 0
readingpinax8/Host.kt:7:private const val SLIPS_MAX: Int = 36
readingpinax8/Host.kt:8:private const val BAND_MIN: Int = 0
readingpinax8/Host.kt:9:private const val BAND_MAX: Int = 8
readingpinax8/Host.kt:10:private const val SAMPLE_SCALE: Double = 10000.0
readingpinax8/Host.kt:11:private const val SLIPS_WEIGHT: Double = 0.7
readingpinax8/Host.kt:12:private const val BAND_WEIGHT: Double = 0.3
readingpinax8/Host.kt:13:private const val EMA_PREV_WEIGHT: Int = 3
readingpinax8/Host.kt:14:private const val EMA_DIVISOR: Int = 4
## readingpinax9
readingpinax9/Host.kt:3:/** 域内边界、折算系数与得分基数：const 只能放顶层（类体内 const val 非法、实例属性前向引用非法），仅此文件使用。 */
readingpinax9/Host.kt:4:private const val SLIPS_MIN: Int = 0
readingpinax9/Host.kt:5:private const val SLIPS_MAX: Int = 36
readingpinax9/Host.kt:6:private const val COEFFICIENT: Int = 250
readingpinax9/Host.kt:7:private const val STAGE_FULL: Int = 3
readingpinax9/Host.kt:8:private const val STAGE_SCORE_BASE: Int = 1000
readingpinax9/Host.kt:9:private const val SCORE_DIVISOR: Int = 10
## readingpinax10
readingpinax10/Host.kt:3:/** 域内边界、折算系数与溢出阈值：const 只能放顶层（类体内 const val 非法、实例属性前向引用非法），仅此文件使用。 */
readingpinax10/Host.kt:4:private const val SLIPS_MIN: Int = 0
readingpinax10/Host.kt:5:private const val SLIPS_MAX: Int = 36
readingpinax10/Host.kt:6:private const val COEFFICIENT: Int = 150
readingpinax10/Host.kt:7:private const val OVERFLOW: Int = 10000
## readingpinax11
readingpinax11/Host.kt:7:private const val SLIPS_MIN: Int = 0
readingpinax11/Host.kt:8:private const val SLIPS_MAX: Int = 36
readingpinax11/Host.kt:9:private const val WINDOW_MAX: Int = 3
readingpinax11/Host.kt:10:private const val SAMPLE_FULL: Double = 10000.0
readingpinax11/Host.kt:11:private const val SLIPS_RANGE: Double = 36.0
## readingpinax12
readingpinax12/Host.kt:8:private const val SLIPS_MIN: Int = 0
readingpinax12/Host.kt:9:private const val SLIPS_MAX: Int = 36
readingpinax12/Host.kt:10:private const val WINDOW_SIZE: Int = 3
## readingpinax13
readingpinax13/Host.kt:7:private const val SLIPS_MIN: Int = 0
readingpinax13/Host.kt:8:private const val SLIPS_MAX: Int = 36
readingpinax13/Host.kt:9:private const val LOW_BOUNDARY: Int = 5000
readingpinax13/Host.kt:10:private const val SCALE: Int = 10000
## readingpinax14
readingpinax14/Host.kt:5:private const val SLIPS_MIN: Int = 0
readingpinax14/Host.kt:6:private const val SLIPS_MAX: Int = 36
readingpinax14/Host.kt:7:private const val WINDOW_MAX: Int = 5
readingpinax14/Host.kt:8:private const val SCORE_UNIT: Int = 2000
## shelfmeniscus6
shelfmeniscus6/Host.kt:5:/** 域内边界与滞回阈值/系数：const 只能放顶层（类体内 const val 非法、实例属性前向引用非法），仅此文件使用。 */
shelfmeniscus6/Host.kt:6:private const val SPAN_MIN: Int = 0
shelfmeniscus6/Host.kt:7:private const val SPAN_MAX: Int = 20
shelfmeniscus6/Host.kt:8:private const val RISE_MIN: Int = 0
shelfmeniscus6/Host.kt:9:private const val RISE_MAX: Int = 14
shelfmeniscus6/Host.kt:10:private const val BROAD_ON: Int = 180
shelfmeniscus6/Host.kt:11:private const val BROAD_OFF: Int = 120
shelfmeniscus6/Host.kt:12:private const val STEEP_RISE_FACTOR: Int = 5
shelfmeniscus6/Host.kt:13:private const val STEEP_SPAN_ON_FACTOR: Int = 3
shelfmeniscus6/Host.kt:14:private const val STEEP_SPAN_OFF_FACTOR: Int = 2
## shelfmeniscus7
shelfmeniscus7/Host.kt:5:/** 桶数量：类体属性初始化要用它，必须顶层 const（类体内 const val 非法、实例属性前向引用非法）。 */
shelfmeniscus7/Host.kt:6:private const val BUCKET_COUNT: Int = 6
shelfmeniscus7/Host.kt:7:private const val SPAN_MIN: Int = 0
shelfmeniscus7/Host.kt:8:private const val SPAN_MAX: Int = 20
shelfmeniscus7/Host.kt:9:private const val BUCKET_DIVISOR: Int = 4
shelfmeniscus7/Host.kt:10:private const val MAX_BUCKET_INDEX: Int = 5
```

### 3.2 类体内残留 `const val` 扫描（应 0 命中）

- 命令口径：逐文件在类声明之后的类体范围内匹配 `const val`。
- 结果：11 包 × 3 文件，0 命中。类体内已无 `const val`。

### 3.3 取值逐字一致性复核

- 上提前后每个常量名、类型、字面量取值逐字比对：与原类体尾部声明一致，无阈值改动、无字段改名。
- 被常量引用的属性初始化行号：均晚于对应顶层常量声明行（唯一数组初始化 `bucketCounts = IntArray(BUCKET_COUNT)`，常量第 6 行、使用第 24 行）。

### 3.4 括号配平机检（仅改动的 7 个 Host.kt）

- `readingpinax6/Host.kt`：`{` 14 / `}` 14，`(` 56 / `)` 56。
- `readingpinax7/Host.kt`：`{` 23 / `}` 23，`(` 55 / `)` 55。
- `readingpinax8/Host.kt`：`{` 16 / `}` 16，`(` 46 / `)` 46。
- `readingpinax9/Host.kt`：`{` 9 / `}` 9，`(` 21 / `)` 21。
- `readingpinax10/Host.kt`：`{` 10 / `}` 10，`(` 25 / `)` 25。
- `shelfmeniscus6/Host.kt`：`{` 11 / `}` 11，`(` 38 / `)` 38。
- `shelfmeniscus7/Host.kt`：`{` 16 / `}` 16，`(` 42 / `)` 42。

## 四、边界与遗留

- 本单未本地编译；类型解析、重载、密封 `when` 穷尽性以云端 CI 为准。
- `readingpinax9/Host.kt` 的 `gates: List<Int>` 保留为类体实例属性：列表字面量不属于 Kotlin `const` 允许的编译期常量，强行标 const 反而非法；它不参与任何属性初始化期前向依赖。
- 测试文件未读未改；公开快照/状态接口签名未变。
