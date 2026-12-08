# 修红报告：host 类体 const val / 前向引用 —— B 分区

- 日期：2026-12-08
- 仓库：`/home/user/Doubao/chats/38454122521460994/legado`
- 核查根目录：`core/src/main/java/io/legado/app/core/host/`
- 核查范围：每包仅看 `Model.kt`、`Host.kt`、`Stats.kt`；测试文件未读未改。
- 修法：类体尾部（companion object 之后）、被前面方法/属性引用的字面量常量，提至 import 段之后、第一个类声明之前，写成顶层 `private const val <名>: <原类型> = <原值>`，取值与类型逐字不变；不改公式、阈值、字段名、类名、包名、路径。
- 口径参照：同批次 `修红-host类体constval-E分区-20261208.md`。

## 一、包清单核查结果

- `inkchromeoxide6`：目录存在，已修（Host.kt 类体尾部 4 个 Int 常量提至顶层）。
- `inkchromeoxide7`：目录存在，已修（Host.kt 类体尾部 5 个 Int、2 个 Double 常量提至顶层）。
- `inkchromeoxide8`：目录存在，已修（Host.kt 类体尾部 5 个 Int、3 个 Double 常量提至顶层）。
- `inkchromeoxide9`：目录存在，已修（Host.kt 类体尾部 6 个 Int 常量提至顶层；`gates: List<Int>` 为 List 类型，不能作 const，保留为类体成员）。
- `inkchromeoxide10`：目录存在，已修（Host.kt 类体尾部 4 个 Int 常量提至顶层）。
- `inkchromeoxide11`：目录存在，干净（常量已在顶层，类体内无 const val，无前向引用）。
- `inkchromeoxide12`：目录存在，干净。
- `inkchromeoxide13`：目录存在，干净。
- `inkchromeoxide14`：目录存在，干净。
- `readingchartarium6`：目录存在，已修（Host.kt 类体尾部 8 个 Int 常量提至顶层）。
- `readingchartarium7`：目录存在，已修（`BUCKET_COUNT` 原已顶层；另把类体尾部 4 个 Int 常量提至顶层）。

无「目录缺失」包。11 包 × 3 文件共 33 个源文件全部核查。

## 二、逐文件改动对照

### 1. inkchromeoxide6/Host.kt

绝对路径：`/home/user/Doubao/chats/38454122521460994/legado/core/src/main/java/io/legado/app/core/host/inkchromeoxide6/Host.kt`

问题：4 个 Int 常量以 `private val` 写在类体尾部（companion object 之后），类内方法在前面即引用，属类体常量位置错。

删除（原类体尾部，companion object 之后的 4 行，连同其上方空行）：

```kotlin
    private val CHROME_MIN: Int = 0
    private val CHROME_MAX: Int = 10
    private val BODY_MIN: Int = 0
    private val BODY_MAX: Int = 5
```

新增（位于 `import kotlin.math.round` 之后、类 KDoc 之前，顶层）：

```kotlin
/** 说明：类体属性初始化要用它，const 只能放顶层。 */
private const val CHROME_MIN: Int = 0
private const val CHROME_MAX: Int = 10
private const val BODY_MIN: Int = 0
private const val BODY_MAX: Int = 5
```

取值逐字核对：CHROME_MIN 0、CHROME_MAX 10、BODY_MIN 0、BODY_MAX 5，均与原值一致。
改后声明行号 6–9；使用行号 40、57、58、70、80、108、110，声明行号均小于使用行号。

### 2. inkchromeoxide7/Host.kt

绝对路径：`/home/user/Doubao/chats/38454122521460994/legado/core/src/main/java/io/legado/app/core/host/inkchromeoxide7/Host.kt`

问题：7 个字面量常量（5 Int、2 Double）以 `private val` 写在类体尾部，类内方法前面即引用。

删除（原类体尾部 7 行）：

```kotlin
    private val CHROME_MIN: Int = 0
    private val CHROME_MAX: Int = 10
    private val SLIP_MIN: Int = 0
    private val SLIP_MAX: Int = 6
    private val WINDOW_SIZE: Int = 3
    private val CHROME_DENOM: Double = 10.0
    private val SLIP_DENOM: Double = 6.0
```

新增（位于 `import kotlin.math.floor` 之后、类 KDoc 之前，顶层；Double 类型原样保留）：

```kotlin
/** 说明：类体属性初始化要用它，const 只能放顶层。 */
private const val CHROME_MIN: Int = 0
private const val CHROME_MAX: Int = 10
private const val SLIP_MIN: Int = 0
private const val SLIP_MAX: Int = 6
private const val WINDOW_SIZE: Int = 3
private const val CHROME_DENOM: Double = 10.0
private const val SLIP_DENOM: Double = 6.0
```

取值逐字核对：CHROME_MIN 0、CHROME_MAX 10、SLIP_MIN 0、SLIP_MAX 6、WINDOW_SIZE 3、CHROME_DENOM 10.0、SLIP_DENOM 6.0，均与原值一致。
改后声明行号 6–12；使用行号 60、61、76、99，声明行号均小于使用行号。

### 3. inkchromeoxide8/Host.kt

绝对路径：`/home/user/Doubao/chats/38454122521460994/legado/core/src/main/java/io/legado/app/core/host/inkchromeoxide8/Host.kt`

问题：9 个字面量常量（6 Int、3 Double）以 `private val` 写在类体尾部，类内方法前面即引用。

删除（原类体尾部 9 行）：

```kotlin
    private val CHROME_MIN: Int = 0
    private val CHROME_MAX: Int = 10
    private val WASH_MIN: Int = 0
    private val WASH_MAX: Int = 4
    private val SAMPLE_SCALE: Double = 10000.0
    private val CHROME_WEIGHT: Double = 0.75
    private val WASH_WEIGHT: Double = 0.25
    private val EMA_PREV_WEIGHT: Int = 3
    private val EMA_DIVISOR: Int = 4
```

新增（位于 `import kotlin.math.round` 之后、类 KDoc 之前，顶层；Double 类型原样保留）：

```kotlin
/** 说明：类体属性初始化要用它，const 只能放顶层。 */
private const val CHROME_MIN: Int = 0
private const val CHROME_MAX: Int = 10
private const val WASH_MIN: Int = 0
private const val WASH_MAX: Int = 4
private const val SAMPLE_SCALE: Double = 10000.0
private const val CHROME_WEIGHT: Double = 0.75
private const val WASH_WEIGHT: Double = 0.25
private const val EMA_PREV_WEIGHT: Int = 3
private const val EMA_DIVISOR: Int = 4
```

取值逐字核对：CHROME_MIN 0、CHROME_MAX 10、WASH_MIN 0、WASH_MAX 4、SAMPLE_SCALE 10000.0、CHROME_WEIGHT 0.75、WASH_WEIGHT 0.25、EMA_PREV_WEIGHT 3、EMA_DIVISOR 4，均与原值一致。
改后声明行号 6–14；使用行号 64、65、75、83、101、131、132、133，声明行号均小于使用行号。

### 4. inkchromeoxide9/Host.kt

绝对路径：`/home/user/Doubao/chats/38454122521460994/legado/core/src/main/java/io/legado/app/core/host/inkchromeoxide9/Host.kt`

问题：6 个 Int 常量以 `private val` 写在类体尾部，类内方法前面即引用。`gates: List<Int>` 是 List 类型，Kotlin `const val` 不能承载 List，按规则保留为类体成员，未提顶层。

删除（原类体尾部 6 个 Int 行；`gates` 行保留）：

```kotlin
    private val CHALK_MIN: Int = 0
    private val CHALK_MAX: Int = 9
    private val COEFFICIENT: Int = 1000
    private val STAGE_FULL: Int = 3
    private val STAGE_SCORE_BASE: Int = 1000
    private val SCORE_DIVISOR: Int = 10
```

新增（位于 package 声明之后、类 KDoc 之前，顶层；该文件无 import 段）：

```kotlin
/** 说明：类体属性初始化要用它，const 只能放顶层。 */
private const val CHALK_MIN: Int = 0
private const val CHALK_MAX: Int = 9
private const val COEFFICIENT: Int = 1000
private const val STAGE_FULL: Int = 3
private const val STAGE_SCORE_BASE: Int = 1000
private const val SCORE_DIVISOR: Int = 10
```

取值逐字核对：CHALK_MIN 0、CHALK_MAX 9、COEFFICIENT 1000、STAGE_FULL 3、STAGE_SCORE_BASE 1000、SCORE_DIVISOR 10，均与原值一致。
保留的类体成员：`private val gates: List<Int> = listOf(3000, 6000, 8000)`，原值未改。
改后 const 声明行号 4–9；使用行号 54、58、64、70，声明行号均小于使用行号；`gates` 使用行号 61，成员声明行号 86（方法体引用，非属性初始化器前向引用，合法）。

### 5. inkchromeoxide10/Host.kt

绝对路径：`/home/user/Doubao/chats/38454122521460994/legado/core/src/main/java/io/legado/app/core/host/inkchromeoxide10/Host.kt`

问题：4 个 Int 常量以 `private val` 写在类体尾部，类内方法前面即引用。

删除（原类体尾部 4 行）：

```kotlin
    private val CHROME_MIN: Int = 0
    private val CHROME_MAX: Int = 10
    private val COEFFICIENT: Int = 600
    private val OVERFLOW: Int = 10000
```

新增（位于 package 声明之后、类 KDoc 之前，顶层；该文件无 import 段）：

```kotlin
/** 说明：类体属性初始化要用它，const 只能放顶层。 */
private const val CHROME_MIN: Int = 0
private const val CHROME_MAX: Int = 10
private const val COEFFICIENT: Int = 600
private const val OVERFLOW: Int = 10000
```

取值逐字核对：CHROME_MIN 0、CHROME_MAX 10、COEFFICIENT 600、OVERFLOW 10000，均与原值一致。
改后声明行号 4–7；使用行号 50、54、57、58，声明行号均小于使用行号。

### 6. readingchartarium6/Host.kt

绝对路径：`/home/user/Doubao/chats/38454122521460994/legado/core/src/main/java/io/legado/app/core/host/readingchartarium6/Host.kt`

问题：8 个 Int 常量以 `private val` 写在类体尾部，类内方法前面即引用。

删除（原类体尾部 8 行）：

```kotlin
    private val SHEETS_MIN: Int = 0
    private val SHEETS_MAX: Int = 40
    private val MARGIN_MIN: Int = 0
    private val MARGIN_MAX: Int = 14
    private val PACKED_ON: Int = 30
    private val PACKED_OFF: Int = 24
    private val DENSE_ON: Int = 320
    private val DENSE_OFF: Int = 260
```

新增（位于 `import kotlin.math.floor` 之后、类 KDoc 之前，顶层）：

```kotlin
/** 说明：类体属性初始化要用它，const 只能放顶层。 */
private const val SHEETS_MIN: Int = 0
private const val SHEETS_MAX: Int = 40
private const val MARGIN_MIN: Int = 0
private const val MARGIN_MAX: Int = 14
private const val PACKED_ON: Int = 30
private const val PACKED_OFF: Int = 24
private const val DENSE_ON: Int = 320
private const val DENSE_OFF: Int = 260
```

取值逐字核对：SHEETS_MIN 0、SHEETS_MAX 40、MARGIN_MIN 0、MARGIN_MAX 14、PACKED_ON 30、PACKED_OFF 24、DENSE_ON 320、DENSE_OFF 260，均与原值一致。
改后声明行号 6–13；使用行号 59、60、69、70、75、76，声明行号均小于使用行号。

### 7. readingchartarium7/Host.kt

绝对路径：`/home/user/Doubao/chats/38454122521460994/legado/core/src/main/java/io/legado/app/core/host/readingchartarium7/Host.kt`

问题：`BUCKET_COUNT` 原已位于顶层（桶计数数组 `IntArray(BUCKET_COUNT)` 的初始化器引用它，声明行号 6 早于属性初始化行号 26，前向引用已合法）；另有 4 个 Int 常量以 `private val` 写在类体尾部，类内方法前面即引用，本次一并提顶层。

删除（原类体尾部 4 行；`BUCKET_COUNT` 顶层行未动）：

```kotlin
    private val SHEETS_MIN: Int = 0
    private val SHEETS_MAX: Int = 40
    private val BUCKET_DIVISOR: Int = 8
    private val MAX_BUCKET_INDEX: Int = 5
```

新增（紧接 `BUCKET_COUNT` 顶层声明之后、类 KDoc 之前）：

```kotlin
/** 说明：类体属性初始化要用它，const 只能放顶层。 */
private const val SHEETS_MIN: Int = 0
private const val SHEETS_MAX: Int = 40
private const val BUCKET_DIVISOR: Int = 8
private const val MAX_BUCKET_INDEX: Int = 5
```

取值逐字核对：BUCKET_COUNT 6（原样保留）、SHEETS_MIN 0、SHEETS_MAX 40、BUCKET_DIVISOR 8、MAX_BUCKET_INDEX 5，均与原值一致。
改后声明行号 6、9–12；使用行号 26（BUCKET_COUNT）、61、66、95，声明行号均小于使用行号。

### 未改动文件

inkchromeoxide11、12、13、14 的 `Model.kt` / `Host.kt` / `Stats.kt`，以及上述 7 个已修包的 `Model.kt` / `Stats.kt`，未做任何编辑。

## 三、grep 复核输出

### 已修包 `const val`（精确目录，顶层、类声明之前）

inkchromeoxide6/Host.kt：

```
6:private const val CHROME_MIN: Int = 0
7:private const val CHROME_MAX: Int = 10
8:private const val BODY_MIN: Int = 0
9:private const val BODY_MAX: Int = 5
```

inkchromeoxide7/Host.kt：

```
6:private const val CHROME_MIN: Int = 0
7:private const val CHROME_MAX: Int = 10
8:private const val SLIP_MIN: Int = 0
9:private const val SLIP_MAX: Int = 6
10:private const val WINDOW_SIZE: Int = 3
11:private const val CHROME_DENOM: Double = 10.0
12:private const val SLIP_DENOM: Double = 6.0
```

inkchromeoxide8/Host.kt：

```
6:private const val CHROME_MIN: Int = 0
7:private const val CHROME_MAX: Int = 10
8:private const val WASH_MIN: Int = 0
9:private const val WASH_MAX: Int = 4
10:private const val SAMPLE_SCALE: Double = 10000.0
11:private const val CHROME_WEIGHT: Double = 0.75
12:private const val WASH_WEIGHT: Double = 0.25
13:private const val EMA_PREV_WEIGHT: Int = 3
14:private const val EMA_DIVISOR: Int = 4
```

inkchromeoxide9/Host.kt：

```
4:private const val CHALK_MIN: Int = 0
5:private const val CHALK_MAX: Int = 9
6:private const val COEFFICIENT: Int = 1000
7:private const val STAGE_FULL: Int = 3
8:private const val STAGE_SCORE_BASE: Int = 1000
9:private const val SCORE_DIVISOR: Int = 10
```

inkchromeoxide10/Host.kt：

```
4:private const val CHROME_MIN: Int = 0
5:private const val CHROME_MAX: Int = 10
6:private const val COEFFICIENT: Int = 600
7:private const val OVERFLOW: Int = 10000
```

readingchartarium6/Host.kt：

```
6:private const val SHEETS_MIN: Int = 0
7:private const val SHEETS_MAX: Int = 40
8:private const val MARGIN_MIN: Int = 0
9:private const val MARGIN_MAX: Int = 14
10:private const val PACKED_ON: Int = 30
11:private const val PACKED_OFF: Int = 24
12:private const val DENSE_ON: Int = 320
13:private const val DENSE_OFF: Int = 260
```

readingchartarium7/Host.kt：

```
6:private const val BUCKET_COUNT: Int = 6
9:private const val SHEETS_MIN: Int = 0
10:private const val SHEETS_MAX: Int = 40
11:private const val BUCKET_DIVISOR: Int = 8
12:private const val MAX_BUCKET_INDEX: Int = 5
```

### 干净包 `const val`（均在顶层、类声明之前）

inkchromeoxide11/Host.kt：

```
5:private const val CHROME_MIN: Int = 0
6:private const val CHROME_MAX: Int = 10
7:private const val WINDOW_MAX: Int = 3
8:private const val CHROME_FACTOR: Int = 1000
```

inkchromeoxide12/Host.kt：

```
7:private const val CHROME_MIN: Int = 0
8:private const val CHROME_MAX: Int = 10
9:private const val WINDOW_SIZE: Int = 3
10:private const val SAMPLE_PER_UNIT: Int = 1000
```

inkchromeoxide13/Host.kt：

```
7:private const val CHROME_MIN: Int = 0
8:private const val CHROME_MAX: Int = 10
9:private const val SAMPLE_STEP: Int = 1000
10:private const val LOW_BOUNDARY: Int = 5000
11:private const val SCALE: Int = 10000
```

inkchromeoxide14/Host.kt：

```
5:private const val CHALK_MIN: Int = 0
6:private const val CHALK_MAX: Int = 9
7:private const val WINDOW_MAX: Int = 5
8:private const val SCORE_UNIT: Int = 2000
```

### 类体残留成员复核（已修包）

改后各类体内仅剩合法的实例状态属性（`model`、`stats`、`window`、`prevSample`、`hasEma`、`lastValue`、`lastValueMilli`、`bucketCounts`）与不能作 const 的 `gates: List<Int>`；类体内已无 `const val`。

### Model.kt / Stats.kt 复核

11 包全部 `Model.kt` / `Stats.kt` 均为 data class / sealed class，构造参数带默认值，无 `const val`、无跨属性初始化器前向引用；grep `const val` 零命中。

## 四、自检结论

- 7 个已修文件：顶层 `private const val` 存在，取值与类型与原值逐字一致；类体内已无 `const val`；被引用常量声明行号均小于使用行号。
- 4 个干净包：`const val` 全部位于顶层、第一个类声明之前；类体内无 `const val`；Model.kt / Stats.kt 无常量声明、无前向引用。
- 花括号配平：33 个文件 `{` 与 `}` 数量逐一核对相等，无括号失配。
- 未触碰测试文件、包名、文件路径、公式、阈值、字段名、类名；未执行 git、gradle/gradle/javac/kotlinc 等本地编译动作。
- 边界记录：`inkchromeoxide9` 的 `gates: List<Int>` 因 List 不能作 `const val`，按规则保留为类体成员；如后续需要统一为顶层非 const 成员，可另行处理，本次未改其取值与口径。
