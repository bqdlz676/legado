# 修红-host 类体 const val —— L 分区核查报告（2026-12-08）

## 一、任务范围

- 仓库：`/home/user/Doubao/chats/38454122521460994/legado`
- 核查根目录：`core/src/main/java/io/legado/app/core/host/`
- 本分区 9 个包，每包只看 `Model.kt`、`Host.kt`、`Stats.kt`；测试文件只读不改。
- 目标错误两类：
  1. `const val` 写在 class 类体花括号内（Kotlin 非法，const 只允许顶层 / object / companion）。
  2. 类体属性初始化引用同类中后面才声明的常量（报 `Variable 'N' must be initialized`）。
- 禁止项已遵守：未改公式 / 阈值 / 字段名 / 类名 / 测试文件 / 包名 / 路径；未执行 git、gradle、javac、kotlinc；未读规格/机制文档；未做整仓 grep/glob，全部限定在上述 9 个精确目录。

## 二、包清单核查结果

1. `shelfabacus19` —— 目录存在，**干净**（无需修改）。
2. `inkchromeoxide15` —— 目录存在，**干净**（无需修改）。
3. `readingpinax15` —— 目录存在，**干净**（无需修改）。
4. `shelfmeniscus15` —— 目录存在，**干净**（无需修改）。
5. `shelfmeniscus16` —— 目录存在，**干净**（无需修改）。
6. `inkpalegreen15` —— 目录存在，**干净**（无需修改）。
7. `inkpalegreen16` —— 目录存在，**干净**（无需修改）。
8. `readingchartarium15` —— 目录存在，**干净**（无需修改）。
9. `readingchartarium16` —— 目录存在，**干净**（无需修改）。

结论：9 包目录全部存在，无「目录缺失」；本分区未发现两类位置错，**没有改动任何源文件**。

## 三、逐文件改动对照

本分区无文件被修改，因此「删掉哪一行 / 新增哪一行」均为「无」。各包常量现状（均为文件顶层 `private const val`，位于 import 段之后、第一个类声明之前；取值与类型逐字记录如下）：

### 1. shelfabacus19
- `Host.kt`（顶层常量，类体无 const val）：
  - `private const val RAIL_MIN: Int = 0`
  - `private const val RAIL_MAX: Int = 16`
  - `private const val BEAD_MIN: Int = 0`
  - `private const val BEAD_MAX: Int = 24`
  - `private const val SCORE_SCALE: Double = 10000.0`
- `Model.kt`：无 const val；data class `RailBeadProductModel`、sealed class `RailBeadProductEvent`，默认值均为字面量。
- `Stats.kt`：无 const val；data class `RailBeadProductStats`。
- 改动：删掉行 无；新增行 无。

### 2. inkchromeoxide15
- `Host.kt`（顶层常量）：
  - `private const val CHROME_MIN: Int = 0`
  - `private const val CHROME_MAX: Int = 10`
  - `private const val BODY_MIN: Int = 0`
  - `private const val BODY_MAX: Int = 5`
  - `private const val SCORE_SCALE: Double = 10000.0`
- `Model.kt`：无 const val；`ChromeBodyProductModel`、`ChromeBodyProductEvent`。
- `Stats.kt`：无 const val；`ChromeBodyProductStats`。
- 改动：删掉行 无；新增行 无。

### 3. readingpinax15
- `Host.kt`（顶层常量）：
  - `private const val SLIPS_MIN: Int = 0`
  - `private const val SLIPS_MAX: Int = 36`
  - `private const val GAP_MIN: Int = 0`
  - `private const val GAP_MAX: Int = 10`
  - `private const val SCORE_SCALE: Double = 10000.0`
- `Model.kt`：无 const val；`SlipGapProductModel`、`SlipGapProductEvent`。
- `Stats.kt`：无 const val；`SlipGapProductStats`。
- 改动：删掉行 无；新增行 无。

### 4. shelfmeniscus15
- `Host.kt`（顶层常量）：
  - `private const val SPAN_MIN: Int = 0`
  - `private const val SPAN_MAX: Int = 20`
  - `private const val MILLI_PER_SPAN: Int = 500`
  - `private const val WINDOW_MAX: Int = 4`
  - `private const val FAST_TAIL: Int = 2`
  - `private const val SCORE_BASE: Int = 5000`
  - `private const val SCORE_FLOOR: Int = 0`
  - `private const val SCORE_CEIL: Int = 10000`
- `Model.kt`：无 const val；`SpanDualWindowModel`、`SpanDualWindowEvent`。
- `Stats.kt`：无 const val；`SpanDualWindowStats`。
- 改动：删掉行 无；新增行 无。

### 5. shelfmeniscus16
- `Host.kt`（顶层常量）：
  - `private const val FIELD_MIN: Int = 0`
  - `private const val FIELD_MAX: Int = 20`
  - `private const val REF: Int = 12`
- `Model.kt`：无 const val；`SpanSaturateCurveModel`、`SpanSaturateCurveEvent`。
- `Stats.kt`：无 const val；`SpanSaturateCurveStats`。
- 改动：删掉行 无；新增行 无。

### 6. inkpalegreen15
- `Host.kt`（顶层常量）：
  - `private const val CHALK_MIN: Int = 0`
  - `private const val CHALK_MAX: Int = 9`
  - `private const val MILLI_PER_CHALK: Int = 1000`
  - `private const val WINDOW_MAX: Int = 4`
  - `private const val FAST_TAIL: Int = 2`
  - `private const val SCORE_BASE: Int = 5000`
  - `private const val SCORE_FLOOR: Int = 0`
  - `private const val SCORE_CEIL: Int = 10000`
- `Model.kt`：无 const val；`ChalkDualWindowModel`、`ChalkDualWindowEvent`。
- `Stats.kt`：无 const val；`ChalkDualWindowStats`。
- 改动：删掉行 无；新增行 无。

### 7. inkpalegreen16
- `Host.kt`（顶层常量）：
  - `private const val FIELD_MIN: Int = 0`
  - `private const val FIELD_MAX: Int = 9`
  - `private const val REF: Int = 5`
- `Model.kt`：无 const val；`ChalkSaturateCurveModel`、`ChalkSaturateCurveEvent`。
- `Stats.kt`：无 const val；`ChalkSaturateCurveStats`。
- 改动：删掉行 无；新增行 无。

### 8. readingchartarium15
- `Host.kt`（顶层常量）：
  - `private const val SHEETS_MIN: Int = 0`
  - `private const val SHEETS_MAX: Int = 40`
  - `private const val MILLI_PER_SHEETS: Int = 250`
  - `private const val WINDOW_MAX: Int = 4`
  - `private const val FAST_TAIL: Int = 2`
  - `private const val SCORE_BASE: Int = 5000`
  - `private const val SCORE_FLOOR: Int = 0`
  - `private const val SCORE_CEIL: Int = 10000`
- `Model.kt`：无 const val；`SheetDualWindowModel`、`SheetDualWindowEvent`。
- `Stats.kt`：无 const val；`SheetDualWindowStats`。
- 改动：删掉行 无；新增行 无。

### 9. readingchartarium16
- `Host.kt`（顶层常量）：
  - `private const val FIELD_MIN: Int = 0`
  - `private const val FIELD_MAX: Int = 40`
  - `private const val REF: Int = 25`
- `Model.kt`：无 const val；`SheetSaturateCurveModel`、`SheetSaturateCurveEvent`。
- `Stats.kt`：无 const val；`SheetSaturateCurveStats`。
- 改动：删掉行 无；新增行 无。

## 四、grep 复核输出

### 4.1 各包 `const val` 定位（精确文件，非整仓）

shelfabacus19：
```
Host.kt:7:private const val RAIL_MIN: Int = 0
Host.kt:8:private const val RAIL_MAX: Int = 16
Host.kt:9:private const val BEAD_MIN: Int = 0
Host.kt:10:private const val BEAD_MAX: Int = 24
Host.kt:11:private const val SCORE_SCALE: Double = 10000.0
```

inkchromeoxide15：
```
Host.kt:7:private const val CHROME_MIN: Int = 0
Host.kt:8:private const val CHROME_MAX: Int = 10
Host.kt:9:private const val BODY_MIN: Int = 0
Host.kt:10:private const val BODY_MAX: Int = 5
Host.kt:11:private const val SCORE_SCALE: Double = 10000.0
```

readingpinax15：
```
Host.kt:7:private const val SLIPS_MIN: Int = 0
Host.kt:8:private const val SLIPS_MAX: Int = 36
Host.kt:9:private const val GAP_MIN: Int = 0
Host.kt:10:private const val GAP_MAX: Int = 10
Host.kt:11:private const val SCORE_SCALE: Double = 10000.0
```

shelfmeniscus15：
```
Host.kt:5:private const val SPAN_MIN: Int = 0
Host.kt:6:private const val SPAN_MAX: Int = 20
Host.kt:7:private const val MILLI_PER_SPAN: Int = 500
Host.kt:8:private const val WINDOW_MAX: Int = 4
Host.kt:9:private const val FAST_TAIL: Int = 2
Host.kt:10:private const val SCORE_BASE: Int = 5000
Host.kt:11:private const val SCORE_FLOOR: Int = 0
Host.kt:12:private const val SCORE_CEIL: Int = 10000
```

shelfmeniscus16：
```
Host.kt:7:private const val FIELD_MIN: Int = 0
Host.kt:8:private const val FIELD_MAX: Int = 20
Host.kt:9:private const val REF: Int = 12
```

inkpalegreen15：
```
Host.kt:5:private const val CHALK_MIN: Int = 0
Host.kt:6:private const val CHALK_MAX: Int = 9
Host.kt:7:private const val MILLI_PER_CHALK: Int = 1000
Host.kt:8:private const val WINDOW_MAX: Int = 4
Host.kt:9:private const val FAST_TAIL: Int = 2
Host.kt:10:private const val SCORE_BASE: Int = 5000
Host.kt:11:private const val SCORE_FLOOR: Int = 0
Host.kt:12:private const val SCORE_CEIL: Int = 10000
```

inkpalegreen16：
```
Host.kt:7:private const val FIELD_MIN: Int = 0
Host.kt:8:private const val FIELD_MAX: Int = 9
Host.kt:9:private const val REF: Int = 5
```

readingchartarium15：
```
Host.kt:5:private const val SHEETS_MIN: Int = 0
Host.kt:6:private const val SHEETS_MAX: Int = 40
Host.kt:7:private const val MILLI_PER_SHEETS: Int = 250
Host.kt:8:private const val WINDOW_MAX: Int = 4
Host.kt:9:private const val FAST_TAIL: Int = 2
Host.kt:10:private const val SCORE_BASE: Int = 5000
Host.kt:11:private const val SCORE_FLOOR: Int = 0
Host.kt:12:private const val SCORE_CEIL: Int = 10000
```

readingchartarium16：
```
Host.kt:7:private const val FIELD_MIN: Int = 0
Host.kt:8:private const val FIELD_MAX: Int = 40
Host.kt:9:private const val REF: Int = 25
```

### 4.2 声明行号 < 使用行号 / 类体内无 const val 复核

逐包比对：各 `Host.kt` 第一个类声明行号分别为 20 / 20 / 20 / 21 / 18 / 21 / 18 / 21 / 18；全部 `const val` 行号均小于首个类声明行号。机械复核（awk 扫描类声明行之后是否还有 `const val`）输出为空，即类体花括号内已无 `const val`。

类体属性初始化复核：各 Host 类体属性初始化仅为 `Model()`、`Stats()`、`mutableListOf()` 等无参字面构造，未引用任何同类中后面才声明的常量；未发现 `IntArray(N)` 一类前向引用模式。

### 4.3 测试文件限定引用核查（确认常量可安全保持文件私有）

- 测试目录：`core/src/test/java/io/legado/app/core/host/<包>/`。
- 对各 Host 类名做 `<Host类名>.[A-Z_]+` 限定引用 grep：
  - shelfabacus19（`RailBeadProductHost.`）：无匹配。
  - inkchromeoxide15（`ChromeBodyProductHost.`）：无匹配。
  - readingpinax15（`SlipGapProductHost.`）：无匹配。
  - shelfmeniscus15（`SpanDualWindowHost.`）：仅 `SpanDualWindowHost.Empty` 两处（companion object 的 `val Empty`，非常量，不受影响）。
  - shelfmeniscus16（`SpanSaturateCurveHost.`）：无匹配。
  - inkpalegreen15（`ChalkDualWindowHost.`）：仅 `ChalkDualWindowHost.Empty` 两处（companion `val Empty`，非常量）。
  - inkpalegreen16（`ChalkSaturateCurveHost.`）：无匹配。
  - readingchartarium15（`SheetDualWindowHost.`）：仅 `SheetDualWindowHost.Empty` 两处（companion `val Empty`，非常量）。
  - readingchartarium16（`SheetSaturateCurveHost.`）：无匹配。
- 另对全部常量名（`*_MIN / *_MAX / SCORE_SCALE / WINDOW_MAX / FAST_TAIL / SCORE_BASE / SCORE_FLOOR / SCORE_CEIL / REF / MILLI_PER_*` 等）在 9 包测试目录内 grep：**零命中**，测试未按名引用任何私有常量，顶层 `private const` 上提不存在外部可见性破坏。

## 五、遗留与说明

- 本分区 9 包均已处于合规形态，与参照批（shelfmeniscus8/9、readingchartarium8/9、inkchromeoxide6–10）同一手法：常量集中文件顶部，类体尾部无常量块。
- 未执行本地编译（按禁令）；编译结论以云端 CI 为准。
- 本报告未改动任何源文件、测试文件、包名或路径。
