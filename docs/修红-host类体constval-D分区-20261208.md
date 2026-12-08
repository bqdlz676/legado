# 修红报告：host 类体 const val / 前向引用 —— D 分区

- 日期：2026-12-08
- 仓库：`/home/user/Doubao/chats/38454122521460994/legado`
- 核查根目录：`core/src/main/java/io/legado/app/core/host/`
- 核查范围：每包仅看 `Model.kt`、`Host.kt`、`Stats.kt`；测试文件未读未改。
- 修法：类体内（类体尾部、companion object 之后，且类内方法在前面已引用）的 Int 常量提至 import 段之后、第一个类声明之前，写成顶层 `private const val <名>: Int = <原值>`，取值逐字不变；不改公式、阈值、字段名、类名、包名、路径。

## 一、包清单核查结果

1. `shelfmeniscus8` —— 目录存在，**已修**（Host.kt 类体尾部 4 个常量提至顶层）。
2. `shelfmeniscus9` —— 目录存在，**已修**（Host.kt 类体尾部 7 个常量提至顶层）。
3. `shelfmeniscus10` —— 目录存在，**干净**（常量已在顶层，类体内无 const val，无前向引用）。
4. `shelfmeniscus11` —— 目录存在，**干净**（`buf = IntArray(RING_SIZE)` 引用的 RING_SIZE 在顶层 line 5，声明先于初始化 line 21）。
5. `shelfmeniscus12` —— 目录存在，**干净**。
6. `shelfmeniscus13` —— 目录存在，**干净**。
7. `inkpalegreen6` —— 目录存在，**已修**（Host.kt 类体尾部 8 个常量提至顶层）。
8. `inkpalegreen7` —— 目录存在，**已修**（历史已把 `BUCKET_COUNT` 提为顶层；本次补齐同类体尾部残留的其余 4 个常量，口径统一为顶层 `private const val`）。
9. `inkpalegreen8` —— 目录存在，**已修**（Host.kt 类体尾部 4 个常量提至顶层）。
10. `inkpalegreen9` —— 目录存在，**已修**（Host.kt 类体尾部 7 个常量提至顶层）。
11. `inkpalegreen10` —— 目录存在，**干净**。

无「目录缺失」包。11 包 × 3 文件共 33 个源文件全部核查。

## 二、逐文件改动对照

### 1. shelfmeniscus8/Host.kt

绝对路径：`/home/user/Doubao/chats/38454122521460994/legado/core/src/main/java/io/legado/app/core/host/shelfmeniscus8/Host.kt`

**问题**：4 个 Int 常量以 `private val` 写在类体尾部（companion object 之后），类内方法在前面即引用，属类体常量位置错。

**删掉**（原类体尾部，companion object 之后的 4 行，连同其上方空行）：

```kotlin
    private val SPAN_MIN: Int = 0
    private val SPAN_MAX: Int = 20
    private val BAND_MIN: Int = 6
    private val BAND_MAX: Int = 14
```

**新增**（位于 `import kotlin.math.round` 之后、类 KDoc 之前，顶层）：

```kotlin
// 域界与命中带：const 只允许出现在顶层 / 命名对象 / companion，
// 不能挂在类实例作用域；这些常量仅此文件使用，故提为顶层 private const。
private const val SPAN_MIN: Int = 0
private const val SPAN_MAX: Int = 20
private const val BAND_MIN: Int = 6
private const val BAND_MAX: Int = 14
```

取值逐字对照：SPAN_MIN 0、SPAN_MAX 20、BAND_MIN 6、BAND_MAX 14，均与原值一致。
改后声明行号：7–10；使用行号：54（`coerceIn(SPAN_MIN, SPAN_MAX)`）、65（`BAND_MIN` / `BAND_MAX`）。声明行号均小于使用行号。

### 2. shelfmeniscus9/Host.kt

绝对路径：`/home/user/Doubao/chats/38454122521460994/legado/core/src/main/java/io/legado/app/core/host/shelfmeniscus9/Host.kt`

**问题**：7 个 Int 常量以 `private val` 写在类体尾部（companion object 之后），类内方法在前面即引用，同类体常量位置错。

**删掉**（原类体尾部，companion object 之后的 7 行，连同其上方空行）：

```kotlin
    private val SPAN_MIN: Int = 0
    private val SPAN_MAX: Int = 20
    private val DEADBAND: Int = 3
    private val SCORE_BASE: Int = 5000
    private val SCORE_PER_UNIT: Int = 100
    private val SCORE_MIN: Int = 0
    private val SCORE_MAX: Int = 10000
```

**新增**（位于 package 声明之后、类 KDoc 之前，顶层；该文件无 import 段）：

```kotlin
// 域界、死区宽度与计分口径：const 只允许出现在顶层 / 命名对象 / companion，
// 不能挂在类实例作用域；这些常量仅此文件使用，故提为顶层 private const。
private const val SPAN_MIN: Int = 0
private const val SPAN_MAX: Int = 20
private const val DEADBAND: Int = 3
private const val SCORE_BASE: Int = 5000
private const val SCORE_PER_UNIT: Int = 100
private const val SCORE_MIN: Int = 0
private const val SCORE_MAX: Int = 10000
```

取值逐字对照：SPAN_MIN 0、SPAN_MAX 20、DEADBAND 3、SCORE_BASE 5000、SCORE_PER_UNIT 100、SCORE_MIN 0、SCORE_MAX 10000，均与原值一致。
改后声明行号：5–11；使用行号：32（DEADBAND）、61（SPAN_MIN/SPAN_MAX）、65（SCORE_BASE/SCORE_PER_UNIT）、91–92（DEADBAND）、96（SCORE_MIN/SCORE_MAX）。声明行号均小于使用行号。

### 3. inkpalegreen6/Host.kt

绝对路径：`/home/user/Doubao/chats/38454122521460994/legado/core/src/main/java/io/legado/app/core/host/inkpalegreen6/Host.kt`

**问题**：8 个 Int 常量以 `private val` 写在类体尾部（companion object 之后），类内方法在前面即引用，同类体常量位置错。

**删掉**（原类体尾部，companion object 之后的 8 行，连同其上方空行）：

```kotlin
    private val CHALK_MIN: Int = 0
    private val CHALK_MAX: Int = 9
    private val WASH_MIN: Int = 0
    private val WASH_MAX: Int = 2
    private val MATTE_ON: Int = 13
    private val MATTE_OFF: Int = 10
    private val RICH_ON: Int = 10
    private val RICH_OFF: Int = 7
```

**新增**（位于 `import kotlin.math.floor` 之后、类 KDoc 之前，顶层）：

```kotlin
// 粉痕/洗染域界与滞回阈值：const 只允许出现在顶层 / 命名对象 / companion，
// 不能挂在类实例作用域；这些常量仅此文件使用，故提为顶层 private const。
private const val CHALK_MIN: Int = 0
private const val CHALK_MAX: Int = 9
private const val WASH_MIN: Int = 0
private const val WASH_MAX: Int = 2
private const val MATTE_ON: Int = 13
private const val MATTE_OFF: Int = 10
private const val RICH_ON: Int = 10
private const val RICH_OFF: Int = 7
```

取值逐字对照：CHALK_MIN 0、CHALK_MAX 9、WASH_MIN 0、WASH_MAX 2、MATTE_ON 13、MATTE_OFF 10、RICH_ON 10、RICH_OFF 7，均与原值一致。
改后声明行号：7–14；使用行号：60（CHALK_MIN/CHALK_MAX）、61（WASH_MIN/WASH_MAX）、70–71（MATTE_ON/MATTE_OFF）、76–77（RICH_ON/RICH_OFF）。声明行号均小于使用行号。

### 4. inkpalegreen7/Host.kt

绝对路径：`/home/user/Doubao/chats/38454122521460994/legado/core/src/main/java/io/legado/app/core/host/inkpalegreen7/Host.kt`

**问题**：历史已把 `BUCKET_COUNT` 提为顶层 `private const val`（line 6，供 `bucketCounts = IntArray(BUCKET_COUNT)` 初始化使用，修法与本单口径一致，予以保留）；但同类体尾部仍残留 4 个 `private val` 常量未一并上提，本次补齐统一。

**删掉**（原类体尾部，companion object 之后的 4 行，连同其上方空行）：

```kotlin
    private val CHALK_MIN: Int = 0
    private val CHALK_MAX: Int = 9
    private val BUCKET_DIVISOR: Int = 2
    private val MAX_BUCKET_INDEX: Int = 4
```

**新增**（紧接既有顶层 `BUCKET_COUNT` 之后，顶层）：

```kotlin
// 粉痕域界、桶整除除数与最大桶下标：const 只允许顶层 / 命名对象 / companion，
// 不能挂在类实例作用域；这些常量仅此文件使用，故提为顶层 private const。
private const val CHALK_MIN: Int = 0
private const val CHALK_MAX: Int = 9
private const val BUCKET_DIVISOR: Int = 2
private const val MAX_BUCKET_INDEX: Int = 4
```

取值逐字对照：BUCKET_COUNT 5（未动）、CHALK_MIN 0、CHALK_MAX 9、BUCKET_DIVISOR 2、MAX_BUCKET_INDEX 4，均与原值一致。
改后声明行号：BUCKET_COUNT 6；新增 10–13。使用行号：27（BUCKET_COUNT 初始化）、61（CHALK_MIN/CHALK_MAX）、66（BUCKET_DIVISOR）、95（MAX_BUCKET_INDEX）。声明行号均小于使用行号。

### 5. inkpalegreen8/Host.kt

绝对路径：`/home/user/Doubao/chats/38454122521460994/legado/core/src/main/java/io/legado/app/core/host/inkpalegreen8/Host.kt`

**问题**：4 个 Int 常量以 `private val` 写在类体尾部（companion object 之后），类内方法在前面即引用，同类体常量位置错。

**删掉**（原类体尾部，companion object 之后的 4 行，连同其上方空行）：

```kotlin
    private val CHALK_MIN: Int = 0
    private val CHALK_MAX: Int = 9
    private val BAND_MIN: Int = 2
    private val BAND_MAX: Int = 5
```

**新增**（位于 `import kotlin.math.round` 之后、类 KDoc 之前，顶层）：

```kotlin
// 粉痕域界与命中带：const 只允许出现在顶层 / 命名对象 / companion，
// 不能挂在类实例作用域；这些常量仅此文件使用，故提为顶层 private const。
private const val CHALK_MIN: Int = 0
private const val CHALK_MAX: Int = 9
private const val BAND_MIN: Int = 2
private const val BAND_MAX: Int = 5
```

取值逐字对照：CHALK_MIN 0、CHALK_MAX 9、BAND_MIN 2、BAND_MAX 5，均与原值一致。
改后声明行号：7–10；使用行号：54（CHALK_MIN/CHALK_MAX）、65（BAND_MIN/BAND_MAX）。声明行号均小于使用行号。

### 6. inkpalegreen9/Host.kt

绝对路径：`/home/user/Doubao/chats/38454122521460994/legado/core/src/main/java/io/legado/app/core/host/inkpalegreen9/Host.kt`

**问题**：7 个 Int 常量以 `private val` 写在类体尾部（companion object 之后），类内方法在前面即引用，同类体常量位置错。

**删掉**（原类体尾部，companion object 之后的 7 行，连同其上方空行）：

```kotlin
    private val CHALK_MIN: Int = 0
    private val CHALK_MAX: Int = 10
    private val DEADBAND: Int = 2
    private val SCORE_BASE: Int = 5000
    private val SCORE_PER_UNIT: Int = 100
    private val SCORE_MIN: Int = 0
    private val SCORE_MAX: Int = 10000
```

**新增**（位于 package 声明之后、类 KDoc 之前，顶层；该文件无 import 段）：

```kotlin
// 墨色域界、死区宽度与计分口径：const 只允许出现在顶层 / 命名对象 / companion，
// 不能挂在类实例作用域；这些常量仅此文件使用，故提为顶层 private const。
private const val CHALK_MIN: Int = 0
private const val CHALK_MAX: Int = 10
private const val DEADBAND: Int = 2
private const val SCORE_BASE: Int = 5000
private const val SCORE_PER_UNIT: Int = 100
private const val SCORE_MIN: Int = 0
private const val SCORE_MAX: Int = 10000
```

取值逐字对照：CHALK_MIN 0、CHALK_MAX 10、DEADBAND 2、SCORE_BASE 5000、SCORE_PER_UNIT 100、SCORE_MIN 0、SCORE_MAX 10000，均与原值一致。
改后声明行号：5–11；使用行号：32（DEADBAND）、61（CHALK_MIN/CHALK_MAX）、65（SCORE_BASE/SCORE_PER_UNIT）、91–92（DEADBAND）、96（SCORE_MIN/SCORE_MAX）。声明行号均小于使用行号。

### 未改动文件

其余 27 个文件（shelfmeniscus10–13、inkpalegreen10 的 Model.kt / Host.kt / Stats.kt，以及上述 6 个已修包各自的 Model.kt / Stats.kt）未做任何编辑。

## 三、grep 复核输出

### 已修包

shelfmeniscus8（`const val`，精确目录）：

```
shelfmeniscus8/Host.kt:7:private const val SPAN_MIN: Int = 0
shelfmeniscus8/Host.kt:8:private const val SPAN_MAX: Int = 20
shelfmeniscus8/Host.kt:9:private const val BAND_MIN: Int = 6
shelfmeniscus8/Host.kt:10:private const val BAND_MAX: Int = 14
```

类体内 `private val/var` 复核（仅剩合法实例属性，无残留常量）：

```
shelfmeniscus8/Host.kt:22:    private var model: SpanBandRatioModel = SpanBandRatioModel()
shelfmeniscus8/Host.kt:23:    private val stats: SpanBandRatioStats = SpanBandRatioStats()
```

shelfmeniscus9（`const val`，精确目录）：

```
shelfmeniscus9/Host.kt:5:private const val SPAN_MIN: Int = 0
shelfmeniscus9/Host.kt:6:private const val SPAN_MAX: Int = 20
shelfmeniscus9/Host.kt:7:private const val DEADBAND: Int = 3
shelfmeniscus9/Host.kt:8:private const val SCORE_BASE: Int = 5000
shelfmeniscus9/Host.kt:9:private const val SCORE_PER_UNIT: Int = 100
shelfmeniscus9/Host.kt:10:private const val SCORE_MIN: Int = 0
shelfmeniscus9/Host.kt:11:private const val SCORE_MAX: Int = 10000
```

类体内 `private val/var` 复核：

```
shelfmeniscus9/Host.kt:23:    private var model: SpanDeadbandModel = SpanDeadbandModel()
shelfmeniscus9/Host.kt:24:    private var prev: Int? = null
shelfmeniscus9/Host.kt:25:    private val stats: SpanDeadbandStats = SpanDeadbandStats()
```

inkpalegreen6（`const val`，精确目录）：

```
inkpalegreen6/Host.kt:7:private const val CHALK_MIN: Int = 0
inkpalegreen6/Host.kt:8:private const val CHALK_MAX: Int = 9
inkpalegreen6/Host.kt:9:private const val WASH_MIN: Int = 0
inkpalegreen6/Host.kt:10:private const val WASH_MAX: Int = 2
inkpalegreen6/Host.kt:11:private const val MATTE_ON: Int = 13
inkpalegreen6/Host.kt:12:private const val MATTE_OFF: Int = 10
inkpalegreen6/Host.kt:13:private const val RICH_ON: Int = 10
inkpalegreen6/Host.kt:14:private const val RICH_OFF: Int = 7
```

类体内 `private val/var` 复核：

```
inkpalegreen6/Host.kt:25:    private var model: ChalkWashHysteresisModel = ChalkWashHysteresisModel()
inkpalegreen6/Host.kt:26:    private val stats: ChalkWashHysteresisStats = ChalkWashHysteresisStats()
```

inkpalegreen7（`const val`，精确目录）：

```
inkpalegreen7/Host.kt:5:/** 桶数量：类体属性初始化要用它，必须顶层 const（类体内 const val 非法、实例属性前向引用非法）。 */
inkpalegreen7/Host.kt:6:private const val BUCKET_COUNT: Int = 5
inkpalegreen7/Host.kt:10:private const val CHALK_MIN: Int = 0
inkpalegreen7/Host.kt:11:private const val CHALK_MAX: Int = 9
inkpalegreen7/Host.kt:12:private const val BUCKET_DIVISOR: Int = 2
inkpalegreen7/Host.kt:13:private const val MAX_BUCKET_INDEX: Int = 4
```

类体内 `private val/var` 复核：

```
inkpalegreen7/Host.kt:25:    private var model: ChalkBucketHistogramModel = ChalkBucketHistogramModel()
inkpalegreen7/Host.kt:26:    private val stats: ChalkBucketHistogramStats = ChalkBucketHistogramStats()
inkpalegreen7/Host.kt:27:    private val bucketCounts: IntArray = IntArray(BUCKET_COUNT)
```

inkpalegreen8（`const val`，精确目录）：

```
inkpalegreen8/Host.kt:7:private const val CHALK_MIN: Int = 0
inkpalegreen8/Host.kt:8:private const val CHALK_MAX: Int = 9
inkpalegreen8/Host.kt:9:private const val BAND_MIN: Int = 2
inkpalegreen8/Host.kt:10:private const val BAND_MAX: Int = 5
```

类体内 `private val/var` 复核：

```
inkpalegreen8/Host.kt:22:    private var model: ChalkBandRatioModel = ChalkBandRatioModel()
inkpalegreen8/Host.kt:23:    private val stats: ChalkBandRatioStats = ChalkBandRatioStats()
```

inkpalegreen9（`const val`，精确目录）：

```
inkpalegreen9/Host.kt:5:private const val CHALK_MIN: Int = 0
inkpalegreen9/Host.kt:6:private const val CHALK_MAX: Int = 10
inkpalegreen9/Host.kt:7:private const val DEADBAND: Int = 2
inkpalegreen9/Host.kt:8:private const val SCORE_BASE: Int = 5000
inkpalegreen9/Host.kt:9:private const val SCORE_PER_UNIT: Int = 100
inkpalegreen9/Host.kt:10:private const val SCORE_MIN: Int = 0
inkpalegreen9/Host.kt:11:private const val SCORE_MAX: Int = 10000
```

类体内 `private val/var` 复核：

```
inkpalegreen9/Host.kt:23:    private var model: ChalkDeadbandModel = ChalkDeadbandModel()
inkpalegreen9/Host.kt:24:    private var prev: Int? = null
inkpalegreen9/Host.kt:25:    private val stats: ChalkDeadbandStats = ChalkDeadbandStats()
```

### 干净包（`const val` 均在顶层、类声明之前；Model.kt / Stats.kt 无匹配）

shelfmeniscus10：

```
shelfmeniscus10/Host.kt:5:private const val LOW_MIN: Int = 0
shelfmeniscus10/Host.kt:6:private const val LOW_MAX: Int = 20
shelfmeniscus10/Host.kt:7:private const val HIGH_MIN: Int = 0
shelfmeniscus10/Host.kt:8:private const val HIGH_MAX: Int = 20
shelfmeniscus10/Host.kt:9:private const val COEFF: Int = 500
```

shelfmeniscus11：

```
shelfmeniscus11/Host.kt:5:private const val RING_SIZE: Int = 4
shelfmeniscus11/Host.kt:6:private const val SPAN_MIN: Int = 0
shelfmeniscus11/Host.kt:7:private const val SPAN_MAX: Int = 20
shelfmeniscus11/Host.kt:8:private const val MILLIS_PER_SPAN: Int = 500
```

shelfmeniscus12：

```
shelfmeniscus12/Host.kt:8:private const val SPAN_MIN: Int = 0
shelfmeniscus12/Host.kt:9:private const val SPAN_MAX: Int = 20
shelfmeniscus12/Host.kt:10:private const val SAMPLE_FULL: Int = 10000
shelfmeniscus12/Host.kt:11:private const val SAMPLE_DENOMINATOR: Int = 20
shelfmeniscus12/Host.kt:12:private const val SCORE_STEP: Int = 1000
```

shelfmeniscus13：

```
shelfmeniscus13/Host.kt:5:private const val SPAN_MIN: Int = 0
shelfmeniscus13/Host.kt:6:private const val SPAN_MAX: Int = 20
shelfmeniscus13/Host.kt:7:private const val WINDOW_SIZE: Int = 3
shelfmeniscus13/Host.kt:8:private const val FLIP_POINT: Int = 2500
shelfmeniscus13/Host.kt:9:private const val SCORE_CAP: Int = 10000
```

inkpalegreen10：

```
inkpalegreen10/Host.kt:6:private const val LOW_MIN: Int = 0
inkpalegreen10/Host.kt:7:private const val LOW_MAX: Int = 9
inkpalegreen10/Host.kt:8:private const val HIGH_MIN: Int = 0
inkpalegreen10/Host.kt:9:private const val HIGH_MAX: Int = 9
inkpalegreen10/Host.kt:10:private const val COEFF: Int = 500
```

### 类体内缩进 `const val` 扫描

对 11 包全部 `.kt` 执行 `grep -nP '^\s+(private\s+)?const\s+val'`，无任何匹配（exit 1），即类体花括号内已不存在 `const val`。

## 四、自检结论

1. 六个已修文件：顶层 `private const val` 存在，取值与原值逐字一致；类体内已无 `const val`，也无残留的类体常量 `private val`；被引用常量声明行号均小于使用它的属性 / 方法行号。
2. 五个干净包：`const val` 全部位于顶层、第一个类声明之前；类体内无 `const val`；Model.kt / Stats.kt 无常量声明、无跨属性初始化前向引用。
3. 未触碰测试文件、包名、文件路径、公式、阈值、字段名、类名；未执行 git、gradle/gradle/javac/kotlinc 等本地编译动作。
