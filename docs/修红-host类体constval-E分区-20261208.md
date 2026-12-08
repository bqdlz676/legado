# 修红报告：host 类体 const val / 前向引用 —— E 分区

- 日期：2026-12-08
- 仓库：`/home/user/Doubao/chats/38454122521460994/legado`
- 核查根目录：`core/src/main/java/io/legado/app/core/host/`
- 核查范围：每包仅看 `Model.kt`、`Host.kt`、`Stats.kt`；测试文件未读未改。
- 修法：类体内（或类体尾部后于方法使用）的 Int 常量提至 import 段之后、第一个类声明之前，写成顶层 `private const val <名>: Int = <原值>`，取值逐字不变；不改公式、阈值、字段名、类名、包名、路径。

## 一、包清单核查结果

| 包名 | 目录 | 结果 |
| --- | --- | --- |
| inkpalegreen11 | 存在 | 干净（常量已在顶层，类体内无 const val，无前向引用） |
| inkpalegreen12 | 存在 | 干净 |
| inkpalegreen13 | 存在 | 干净 |
| inkpalegreen14 | 存在 | 干净 |
| readingchartarium8 | 存在 | 已修（Host.kt 类体尾部 4 个常量提至顶层） |
| readingchartarium9 | 存在 | 已修（Host.kt 类体尾部 7 个常量提至顶层） |
| readingchartarium10 | 存在 | 干净 |
| readingchartarium11 | 存在 | 干净 |
| readingchartarium12 | 存在 | 干净 |
| readingchartarium13 | 存在 | 干净 |
| readingchartarium14 | 存在 | 干净 |

无「目录缺失」包。11 包 × 3 文件共 33 个源文件全部核查。

## 二、逐文件改动对照

### 1. readingchartarium8/Host.kt

绝对路径：`/home/user/Doubao/chats/38454122521460994/legado/core/src/main/java/io/legado/app/core/host/readingchartarium8/Host.kt`

**问题**：4 个 Int 常量以 `private val` 写在类体尾部（companion object 之后），而类内方法在前面就引用了它们（同族 chartarium7 `BUCKET_COUNT` 前向引用写法），属类体常量位置错。

**新增**（位于 `import kotlin.math.round` 之后、类 KDoc 之前，顶层）：

```kotlin
/** 说明：类体属性初始化要用它，const 只能放顶层。 */
private const val SHEETS_MIN: Int = 0
private const val SHEETS_MAX: Int = 40
private const val BAND_MIN: Int = 16
private const val BAND_MAX: Int = 36
```

**删掉**（原类体尾部，companion object 之后的 4 行，连同其上方空行）：

```kotlin
    private val SHEETS_MIN: Int = 0
    private val SHEETS_MAX: Int = 40
    private val BAND_MIN: Int = 16
    private val BAND_MAX: Int = 36
```

取值逐字对照：SHEETS_MIN 0、SHEETS_MAX 40、BAND_MIN 16、BAND_MAX 36，均与原值一致。

改后声明行号：6–9；使用行号：53（`coerceIn(SHEETS_MIN, SHEETS_MAX)`）、64（`BAND_MIN` / `BAND_MAX`）。声明行号均小于使用行号。

### 2. readingchartarium9/Host.kt

绝对路径：`/home/user/Doubao/chats/38454122521460994/legado/core/src/main/java/io/legado/app/core/host/readingchartarium9/Host.kt`

**问题**：7 个 Int 常量以 `private val` 写在类体尾部（companion object 之后），类内方法在前面即引用，同类体常量位置错。

**新增**（位于 package 声明之后、类 KDoc 之前，顶层；该文件无 import 段）：

```kotlin
/** 说明：类体属性初始化要用它，const 只能放顶层。 */
private const val SHEETS_MIN: Int = 0
private const val SHEETS_MAX: Int = 40
private const val DEADBAND: Int = 4
private const val SCORE_BASE: Int = 5000
private const val SCORE_PER_UNIT: Int = 100
private const val SCORE_MIN: Int = 0
private const val SCORE_MAX: Int = 10000
```

**删掉**（原类体尾部，companion object 之后的 7 行，连同其上方空行）：

```kotlin
    private val SHEETS_MIN: Int = 0
    private val SHEETS_MAX: Int = 40
    private val DEADBAND: Int = 4
    private val SCORE_BASE: Int = 5000
    private val SCORE_PER_UNIT: Int = 100
    private val SCORE_MIN: Int = 0
    private val SCORE_MAX: Int = 10000
```

取值逐字对照：SHEETS_MIN 0、SHEETS_MAX 40、DEADBAND 4、SCORE_BASE 5000、SCORE_PER_UNIT 100、SCORE_MIN 0、SCORE_MAX 10000，均与原值一致。

改后声明行号：4–10；使用行号：31（DEADBAND）、60（SHEETS_MIN/SHEETS_MAX）、64（SCORE_BASE/SCORE_PER_UNIT）、90–91（DEADBAND）、95（SCORE_MIN/SCORE_MAX）。声明行号均小于使用行号。

### 未改动文件

其余 31 个文件（inkpalegreen11–14、readingchartarium10–14 的 Model.kt / Host.kt / Stats.kt，以及 readingchartarium8、9 的 Model.kt / Stats.kt）未做任何编辑。

## 三、grep 复核输出

### 已修包

readingchartarium8（`const val`，精确目录）：

```
readingchartarium8/Host.kt:6:private const val SHEETS_MIN: Int = 0
readingchartarium8/Host.kt:7:private const val SHEETS_MAX: Int = 40
readingchartarium8/Host.kt:8:private const val BAND_MIN: Int = 16
readingchartarium8/Host.kt:9:private const val BAND_MAX: Int = 36
```

`private val` 复核（类体内仅剩合法的 stats 实例属性，无残留常量）：

```
22:    private val stats: SheetBandRatioStats = SheetBandRatioStats()
```

readingchartarium9（`const val`，精确目录）：

```
readingchartarium9/Host.kt:4:private const val SHEETS_MIN: Int = 0
readingchartarium9/Host.kt:5:private const val SHEETS_MAX: Int = 40
readingchartarium9/Host.kt:6:private const val DEADBAND: Int = 4
readingchartarium9/Host.kt:7:private const val SCORE_BASE: Int = 5000
readingchartarium9/Host.kt:8:private const val SCORE_PER_UNIT: Int = 100
readingchartarium9/Host.kt:9:private const val SCORE_MIN: Int = 0
readingchartarium9/Host.kt:10:private const val SCORE_MAX: Int = 10000
```

`private val` 复核（类体内仅剩合法的 stats 实例属性）：

```
24:    private val stats: SheetDeadbandStats = SheetDeadbandStats()
```

### 干净包（`const val` 均在顶层、类声明之前；Model.kt / Stats.kt 无匹配）

inkpalegreen11：

```
inkpalegreen11/Host.kt:7:private const val CHALK_MIN: Int = 0
inkpalegreen11/Host.kt:8:private const val CHALK_MAX: Int = 9
inkpalegreen11/Host.kt:9:private const val SAMPLE_FACTOR: Int = 1000
inkpalegreen11/Host.kt:10:private const val GATE_MILLI: Int = 2000
```

inkpalegreen12：

```
inkpalegreen12/Host.kt:5:private const val RING_SIZE: Int = 4
inkpalegreen12/Host.kt:6:private const val CHALK_MIN: Int = 0
inkpalegreen12/Host.kt:7:private const val CHALK_MAX: Int = 9
inkpalegreen12/Host.kt:8:private const val MILLIS_PER_CHALK: Int = 1000
```

inkpalegreen13：

```
inkpalegreen13/Host.kt:7:private const val CHALK_MIN: Int = 0
inkpalegreen13/Host.kt:8:private const val CHALK_MAX: Int = 10
inkpalegreen13/Host.kt:9:private const val SAMPLE_FULL: Int = 10000
inkpalegreen13/Host.kt:10:private const val SAMPLE_MULTIPLIER: Int = 1000
inkpalegreen13/Host.kt:11:private const val SCORE_STEP: Int = 1000
```

inkpalegreen14：

```
inkpalegreen14/Host.kt:5:private const val CHALK_MIN: Int = 0
inkpalegreen14/Host.kt:6:private const val CHALK_MAX: Int = 9
inkpalegreen14/Host.kt:7:private const val WINDOW_SIZE: Int = 3
inkpalegreen14/Host.kt:8:private const val FLIP_POINT: Int = 2500
inkpalegreen14/Host.kt:9:private const val SCORE_CAP: Int = 10000
```

readingchartarium10：

```
readingchartarium10/Host.kt:5:private const val LOW_MIN: Int = 0
readingchartarium10/Host.kt:6:private const val LOW_MAX: Int = 40
readingchartarium10/Host.kt:7:private const val HIGH_MIN: Int = 0
readingchartarium10/Host.kt:8:private const val HIGH_MAX: Int = 40
readingchartarium10/Host.kt:9:private const val COEFF: Int = 250
```

readingchartarium11：

```
readingchartarium11/Host.kt:7:private const val SHEETS_MIN: Int = 0
readingchartarium11/Host.kt:8:private const val SHEETS_MAX: Int = 40
readingchartarium11/Host.kt:9:private const val SAMPLE_FACTOR: Int = 250
readingchartarium11/Host.kt:10:private const val GATE_MILLI: Int = 1000
```

readingchartarium12：

```
readingchartarium12/Host.kt:5:private const val RING_SIZE: Int = 4
readingchartarium12/Host.kt:6:private const val SHEETS_MIN: Int = 0
readingchartarium12/Host.kt:7:private const val SHEETS_MAX: Int = 40
readingchartarium12/Host.kt:8:private const val MILLIS_PER_SHEET: Int = 250
```

readingchartarium13：

```
readingchartarium13/Host.kt:7:private const val SHEETS_MIN: Int = 0
readingchartarium13/Host.kt:8:private const val SHEETS_MAX: Int = 40
readingchartarium13/Host.kt:9:private const val SAMPLE_FULL: Int = 10000
readingchartarium13/Host.kt:10:private const val SAMPLE_MULTIPLIER: Int = 250
readingchartarium13/Host.kt:11:private const val SCORE_STEP: Int = 1000
```

readingchartarium14：

```
readingchartarium14/Host.kt:5:private const val SHEETS_MIN: Int = 0
readingchartarium14/Host.kt:6:private const val SHEETS_MAX: Int = 40
readingchartarium14/Host.kt:7:private const val WINDOW_SIZE: Int = 3
readingchartarium14/Host.kt:8:private const val FLIP_POINT: Int = 2500
readingchartarium14/Host.kt:9:private const val SCORE_CAP: Int = 10000
```

## 四、自检结论

- 两个已修文件：顶层 `private const val` 存在，取值与原值逐字一致；类体内已无 `const val`；被引用常量声明行号均小于使用行号。
- 九个干净包：`const val` 全部位于顶层、第一个类声明之前；类体内无 `const val`；Model.kt / Stats.kt 无常量声明、无跨属性初始化前向引用。
- 未触碰测试文件、包名、文件路径、公式、阈值、字段名、类名；未执行 git、gradle/javac/kotlinc 等本地编译动作。
