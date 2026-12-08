# 修红报告：host 类体 const val / 前向引用 —— A 分区

- 日期：2026-12-08
- 仓库：`/home/user/Doubao/chats/38454122521460994/legado`
- 核查根目录：`core/src/main/java/io/legado/app/core/host/`
- 核查范围：每包仅看 `Model.kt`、`Host.kt`、`Stats.kt`；测试文件未读未改。
- 修法：类体尾部（companion object 之后）以 `private val` 放置、被前方方法引用的常量提至 import 段之后、第一个类声明之前，写成顶层 `private const val <名>: <原类型> = <原值>`，取值逐字不变；不改公式、阈值、字段名、类名、包名、路径。
- 口径对齐：同系列 E 分区报告 `修红-host类体constval-E分区-20261208.md`——类体尾部常量即同类位置错；容器（List）成员不能作 `const`，保留类体成员。

## 一、包清单核查结果

共 11 包 × 3 文件 = 33 个源文件，全部存在，无「目录缺失」。

- shelfabacus9：存在，已修（Host.kt 类体尾部 5 个 Int 常量提至顶层）；Model.kt / Stats.kt 干净。
- shelfabacus10：存在，已修（Host.kt 类体尾部 7 个常量提至顶层：5 Int + 2 Double）；Model.kt / Stats.kt 干净。
- shelfabacus11：存在，已修（Host.kt 类体尾部 8 个常量提至顶层：6 Int + 2 Double）；Model.kt / Stats.kt 干净。
- shelfabacus12：存在，已修（Host.kt 类体尾部 6 个 Int 常量提至顶层；`gates: List<Int>` 容器成员保留类体）；Model.kt / Stats.kt 干净。
- shelfabacus13：存在，已修（Host.kt 类体尾部 4 个 Int 常量提至顶层）；Model.kt / Stats.kt 干净。
- shelfabacus14：存在，干净（常量已在顶层，类体内无 const val，无前向引用）。
- shelfabacus15：存在，干净。
- shelfabacus16：存在，干净。
- shelfabacus17：存在，干净。
- shelfabacus18：存在，干净。
- shelfmeniscus5：存在，干净。

## 二、逐文件改动对照

### 1. shelfabacus9/Host.kt

绝对路径：`/home/user/Doubao/chats/38454122521460994/legado/core/src/main/java/io/legado/app/core/host/shelfabacus9/Host.kt`

问题：5 个 Int 常量以 `private val` 写在类体尾部（companion object 之后），类内方法在前面即引用，属类体常量位置错。

新增（位于 `import kotlin.math.round` 之后、类 KDoc 之前，顶层）：

```kotlin
/** 说明：类体属性初始化要用它，const 只能放顶层。 */
private const val RAIL_MIN: Int = 0
private const val RAIL_MAX: Int = 16
private const val BEAD_MIN: Int = 0
private const val BEAD_MAX: Int = 24
private const val BEAD_SPLIT: Int = 12
```

删掉（原类体尾部，companion object 之后的 5 行，连同其上方空行）：

```kotlin
    private val RAIL_MIN: Int = 0
    private val RAIL_MAX: Int = 16
    private val BEAD_MIN: Int = 0
    private val BEAD_MAX: Int = 24
    private val BEAD_SPLIT: Int = 12
```

取值逐字对照：RAIL_MIN 0、RAIL_MAX 16、BEAD_MIN 0、BEAD_MAX 24、BEAD_SPLIT 12，均与原值一致。

改后声明行号：6–10；使用行号：42（BEAD_SPLIT）、45（BEAD_SPLIT）、50（RAIL_MAX）、67（RAIL_MIN/RAIL_MAX）、68（BEAD_MIN/BEAD_MAX）、80（RAIL_MIN/RAIL_MAX）、90（BEAD_MIN/BEAD_MAX）、118（RAIL_MAX）。声明行号均小于使用行号。

### 2. shelfabacus10/Host.kt

绝对路径：`/home/user/Doubao/chats/38454122521460994/legado/core/src/main/java/io/legado/app/core/host/shelfabacus10/Host.kt`

问题：7 个常量以 `private val` 写在类体尾部（companion object 之后），类内方法在前面即引用。

新增（位于 `import kotlin.math.floor` 之后、类 KDoc 之前，顶层）：

```kotlin
/** 说明：类体属性初始化要用它，const 只能放顶层。 */
private const val BEAD_MIN: Int = 0
private const val BEAD_MAX: Int = 24
private const val GAP_MIN: Int = 0
private const val GAP_MAX: Int = 10
private const val WINDOW_SIZE: Int = 3
private const val BEAD_DENOM: Double = 24.0
private const val GAP_DENOM: Double = 10.0
```

删掉（原类体尾部，companion object 之后的 7 行，连同其上方空行）：

```kotlin
    private val BEAD_MIN: Int = 0
    private val BEAD_MAX: Int = 24
    private val GAP_MIN: Int = 0
    private val GAP_MAX: Int = 10
    private val WINDOW_SIZE: Int = 3
    private val BEAD_DENOM: Double = 24.0
    private val GAP_DENOM: Double = 10.0
```

取值逐字对照：BEAD_MIN 0、BEAD_MAX 24、GAP_MIN 0、GAP_MAX 10、WINDOW_SIZE 3、BEAD_DENOM 24.0、GAP_DENOM 10.0，均与原值一致。Double 可作 `const`（同分区 shelfabacus14/15 顶层 Double const 先例）。

改后声明行号：6–12；使用行号：60（BEAD_MIN/BEAD_MAX）、61（GAP_MIN/GAP_MAX）、76（WINDOW_SIZE）、99（BEAD_DENOM/GAP_DENOM）。声明行号均小于使用行号。

### 3. shelfabacus11/Host.kt

绝对路径：`/home/user/Doubao/chats/38454122521460994/legado/core/src/main/java/io/legado/app/core/host/shelfabacus11/Host.kt`

问题：8 个常量以 `private val` 写在类体尾部（companion object 之后），类内方法在前面即引用。

新增（位于 `import kotlin.math.round` 之后、类 KDoc 之前，顶层）：

```kotlin
/** 说明：类体属性初始化要用它，const 只能放顶层。 */
private const val BEAD_MIN: Int = 0
private const val BEAD_MAX: Int = 24
private const val LIFT_MIN: Int = 0
private const val LIFT_MAX: Int = 16
private const val BEAD_WEIGHT: Double = 7000.0
private const val LIFT_WEIGHT: Double = 3000.0
private const val EMA_PREV_WEIGHT: Int = 3
private const val EMA_DIVISOR: Int = 4
```

删掉（原类体尾部，companion object 之后的 8 行，连同其上方空行）：

```kotlin
    private val BEAD_MIN: Int = 0
    private val BEAD_MAX: Int = 24
    private val LIFT_MIN: Int = 0
    private val LIFT_MAX: Int = 16
    private val BEAD_WEIGHT: Double = 7000.0
    private val LIFT_WEIGHT: Double = 3000.0
    private val EMA_PREV_WEIGHT: Int = 3
    private val EMA_DIVISOR: Int = 4
```

取值逐字对照：BEAD_MIN 0、BEAD_MAX 24、LIFT_MIN 0、LIFT_MAX 16、BEAD_WEIGHT 7000.0、LIFT_WEIGHT 3000.0、EMA_PREV_WEIGHT 3、EMA_DIVISOR 4，均与原值一致。

改后声明行号：6–13；使用行号：63（BEAD_MIN/BEAD_MAX）、64（LIFT_MIN/LIFT_MAX）、74（BEAD_MIN/BEAD_MAX）、82（LIFT_MIN/LIFT_MAX）、100（EMA_PREV_WEIGHT/EMA_DIVISOR）、130（BEAD_WEIGHT/BEAD_MAX）、131（LIFT_WEIGHT/LIFT_MAX）。声明行号均小于使用行号。

### 4. shelfabacus12/Host.kt

绝对路径：`/home/user/Doubao/chats/38454122521460994/legado/core/src/main/java/io/legado/app/core/host/shelfabacus12/Host.kt`

问题：6 个 Int 常量以 `private val` 写在类体尾部（companion object 之后），类内方法在前面即引用。`gates` 为 `List<Int>` 容器，`const` 不可承载非原始类型，保留类体成员不动。

新增（位于 package 声明之后、类 KDoc 之前，顶层；该文件无 import 段）：

```kotlin
/** 说明：类体属性初始化要用它，const 只能放顶层。 */
private const val SPAN_MIN: Int = 0
private const val SPAN_MAX: Int = 20
private const val COEFFICIENT: Int = 500
private const val STAGE_FULL: Int = 3
private const val STAGE_SCORE_BASE: Int = 1000
private const val SCORE_DIVISOR: Int = 10
```

删掉（原类体尾部 6 行 Int 常量）：

```kotlin
    private val SPAN_MIN: Int = 0
    private val SPAN_MAX: Int = 20
    private val COEFFICIENT: Int = 500
    private val STAGE_FULL: Int = 3
    private val STAGE_SCORE_BASE: Int = 1000
    private val SCORE_DIVISOR: Int = 10
```

保留未动（类体尾部容器成员，字面量初始化，无前向引用）：

```kotlin
    private val gates: List<Int> = listOf(2500, 5000, 7500)
```

取值逐字对照：SPAN_MIN 0、SPAN_MAX 20、COEFFICIENT 500、STAGE_FULL 3、STAGE_SCORE_BASE 1000、SCORE_DIVISOR 10；gates 列表 `[2500, 5000, 7500]` 原样保留，均与原值一致。

改后常量声明行号：4–9；使用行号：54（SPAN_MIN/SPAN_MAX）、58（COEFFICIENT）、64（STAGE_FULL）、70（STAGE_SCORE_BASE/SCORE_DIVISOR）。声明行号均小于使用行号。`gates` 声明行号 86，使用行号 61——成员属性在方法体内引用，非属性初始化器前向引用，Kotlin 合法，不属本分区两类位置错。

### 5. shelfabacus13/Host.kt

绝对路径：`/home/user/Doubao/chats/38454122521460994/legado/core/src/main/java/io/legado/app/core/host/shelfabacus13/Host.kt`

问题：4 个 Int 常量以 `private val` 写在类体尾部（companion object 之后），类内方法在前面即引用。

新增（位于 package 声明之后、类 KDoc 之前，顶层；该文件无 import 段）：

```kotlin
/** 说明：类体属性初始化要用它，const 只能放顶层。 */
private const val BEAD_MIN: Int = 0
private const val BEAD_MAX: Int = 24
private const val COEFFICIENT: Int = 250
private const val OVERFLOW: Int = 10000
```

删掉（原类体尾部，companion object 之后的 4 行，连同其上方空行）：

```kotlin
    private val BEAD_MIN: Int = 0
    private val BEAD_MAX: Int = 24
    private val COEFFICIENT: Int = 250
    private val OVERFLOW: Int = 10000
```

取值逐字对照：BEAD_MIN 0、BEAD_MAX 24、COEFFICIENT 250、OVERFLOW 10000，均与原值一致。

改后声明行号：4–7；使用行号：50（BEAD_MIN/BEAD_MAX）、54（COEFFICIENT）、57（OVERFLOW）、58（OVERFLOW）。声明行号均小于使用行号。

### 未改动文件

其余 28 个文件（shelfabacus14–18、shelfmeniscus5 全部 Model.kt / Host.kt / Stats.kt，以及 shelfabacus9–13 的 Model.kt / Stats.kt）未做任何编辑。

## 三、grep 复核输出

### 已修包（`const val` 均在顶层、类声明之前）

shelfabacus9/Host.kt：

```
6:private const val RAIL_MIN: Int = 0
7:private const val RAIL_MAX: Int = 16
8:private const val BEAD_MIN: Int = 0
9:private const val BEAD_MAX: Int = 24
10:private const val BEAD_SPLIT: Int = 12
```

类体剩余成员属性（合法实例属性，无残留常量）：`21: private var model`、`22: private val stats`。

shelfabacus10/Host.kt：

```
6:private const val BEAD_MIN: Int = 0
7:private const val BEAD_MAX: Int = 24
8:private const val GAP_MIN: Int = 0
9:private const val GAP_MAX: Int = 10
10:private const val WINDOW_SIZE: Int = 3
11:private const val BEAD_DENOM: Double = 24.0
12:private const val GAP_DENOM: Double = 10.0
```

类体剩余成员属性：`24: private var model`、`25: private val stats`、`26: private val window: ArrayList<Int> = ArrayList()`。

shelfabacus11/Host.kt：

```
6:private const val BEAD_MIN: Int = 0
7:private const val BEAD_MAX: Int = 24
8:private const val LIFT_MIN: Int = 0
9:private const val LIFT_MAX: Int = 16
10:private const val BEAD_WEIGHT: Double = 7000.0
11:private const val LIFT_WEIGHT: Double = 3000.0
12:private const val EMA_PREV_WEIGHT: Int = 3
13:private const val EMA_DIVISOR: Int = 4
```

类体剩余成员属性：`25: private var model`、`26: private val stats`、`27: private var prevSample: Int? = null`、`28: private var hasEma: Boolean = false`。

shelfabacus12/Host.kt：

```
4:private const val SPAN_MIN: Int = 0
5:private const val SPAN_MAX: Int = 20
6:private const val COEFFICIENT: Int = 500
7:private const val STAGE_FULL: Int = 3
8:private const val STAGE_SCORE_BASE: Int = 1000
9:private const val SCORE_DIVISOR: Int = 10
```

类体剩余成员属性：`20: private var model`、`21: private val stats`、`22: private var lastValue: Int = 0`、`86: private val gates: List<Int> = listOf(2500, 5000, 7500)`（容器成员，保留）。

shelfabacus13/Host.kt：

```
4:private const val BEAD_MIN: Int = 0
5:private const val BEAD_MAX: Int = 24
6:private const val COEFFICIENT: Int = 250
7:private const val OVERFLOW: Int = 10000
```

类体剩余成员属性：`18: private var model`、`19: private val stats`、`20: private var lastValueMilli: Int = 0`。

### 干净包（`const val` 均在顶层、类声明之前；Model.kt / Stats.kt 无匹配）

shelfabacus14/Host.kt：

```
7:private const val BEAD_MIN: Int = 0
8:private const val BEAD_MAX: Int = 24
9:private const val WINDOW_MAX: Int = 3
10:private const val SAMPLE_FULL: Double = 10000.0
11:private const val BEAD_RANGE: Double = 24.0
```

shelfabacus15/Host.kt：

```
8:private const val BEAD_MIN: Int = 0
9:private const val BEAD_MAX: Int = 24
10:private const val SAMPLE_FACTOR: Double = 10000.0
11:private const val BEAD_DOMAIN: Double = 24.0
12:private const val GATE_MILLI: Int = 1500
```

shelfabacus16/Host.kt：

```
8:private const val BEAD_MIN: Int = 0
9:private const val BEAD_MAX: Int = 24
10:private const val WINDOW_SIZE: Int = 3
```

shelfabacus17/Host.kt：

```
7:private const val BEAD_MIN: Int = 0
8:private const val BEAD_MAX: Int = 24
9:private const val LOW_BOUNDARY: Int = 5000
10:private const val SCALE: Int = 10000
```

shelfabacus18/Host.kt：

```
5:private const val BEAD_MIN: Int = 0
6:private const val BEAD_MAX: Int = 24
7:private const val WINDOW_MAX: Int = 5
8:private const val SCORE_UNIT: Int = 2000
```

shelfmeniscus5/Host.kt：

```
7:private const val SPAN_MIN: Int = 0
8:private const val SPAN_MAX: Int = 24
9:private const val RISE_MIN: Int = 0
10:private const val RISE_MAX: Int = 16
11:private const val BROAD_THRESHOLD: Int = 240
12:private const val STEEP_RISE_FACTOR: Int = 5
13:private const val STEEP_SPAN_FACTOR: Int = 3
```

## 四、自检结论

- 5 个已修文件：顶层 `private const val` 存在，取值与原值逐字一致；类体内已无常量 `const val`；被引用常量声明行号均小于使用行号。
- 6 个干净包：`const val` 全部位于顶层、第一个类声明之前；类体内无 `const val`；Model.kt / Stats.kt 无常量声明、无跨属性初始化前向引用。
- 未发现「类体属性初始化器引用同类后声明属性」的前向引用错；所有属性初始化器均为字面量、`null`、兄弟 Model/Stats 构造调用或字面量容器。
- 未触碰测试文件、包名、文件路径、公式、阈值、字段名、类名；未执行 git、gradle/gradle/javac/kotlinc 等本地编译动作。
