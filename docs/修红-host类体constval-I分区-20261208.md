# 修红报告 · host 类体 const val · I 分区（2026-12-08）

- 仓库：/home/user/Doubao/chats/38454122521460994/legado
- 扫描精确根目录：core/src/main/java/io/legado/app/core/host/
- 修错类型：
  1. `const val` 写在 class 类体 / class 内 companion object 中，被类体方法消费；统一提为 import 段之后、第一个类声明之前的顶层 `private const val`，名 / 类型 / 取值逐字不变。
  2. 类体属性初始化引用同类中后面才声明的属性（must be initialized）——本分区未发现该类型。
- 未改：公式、阈值取值、字段名、类名、测试文件、包名、文件路径；未执行 git / 编译。

## 一、包清单核查结果

| 序号 | 包名 | 结果 |
| --- | --- | --- |
| 1 | inkpalegreen1 | 目录缺失（未新建） |
| 2 | inkpalegreen2 | 干净 |
| 3 | inkpalegreen3 | 干净 |
| 4 | inkpalegreen4 | 已修（Host.kt） |
| 5 | inkpalegreen5 | 已修（Host.kt） |
| 6 | readingchartarium1 | 目录缺失（未新建） |
| 7 | readingchartarium2 | 干净 |
| 8 | readingchartarium3 | 干净 |
| 9 | readingchartarium4 | 已修（Host.kt） |
| 10 | readingchartarium5 | 已修（Host.kt） |

干净包核查方式：Model.kt / Host.kt / Stats.kt 三文件 grep `const val` 均无命中；属性声明仅 `private var model = XxxModel()`、`private val stats = XxxStats()`，初始化表达式不引用同类后声明属性。

## 二、逐文件改动对照

### 1. inkpalegreen4/Host.kt（已修）

绝对路径：/home/user/Doubao/chats/38454122521460994/legado/core/src/main/java/io/legado/app/core/host/inkpalegreen4/Host.kt

删除（companion object 内常量块，原 178–197 行）：

```kotlin
        // 为什么放在 companion：const 只允许顶层/命名对象/companion，类体实例属性不能加 const；
        // 这些是编译期边界常量，不随实例变化，收敛到 companion 既合法又不重复建字段。
        /** 白垩分量区间下界。 */
        private const val CHALK_MIN: Double = 0.0
        /** 白垩分量区间上界。 */
        private const val CHALK_MAX: Double = 10.0
        /** 水洗分量区间下界。 */
        private const val WASH_MIN: Double = 0.0
        /** 水洗分量区间上界。 */
        private const val WASH_MAX: Double = 2.0
        /** 罩色分量区间下界。 */
        private const val TINT_MIN: Double = 0.0
        /** 罩色分量区间上界。 */
        private const val TINT_MAX: Double = 1.0
        /** 哑光判定线：chalk >= 7.5 置 matte。 */
        private const val MATTE_FLAG: Double = 7.5
        /** 流釉判定线：wash >= 1.5 置 fluid。 */
        private const val FLUID_FLAG: Double = 1.5
        /** 罩色判定线：tint >= 0.6 置 tinted。 */
        private const val TINTED_FLAG: Double = 0.6
```

新增（import 之后、类 KDoc 之前，现 5–15 行）：

```kotlin
// 边界与判定阈值：const 只允许出现在顶层 / 命名对象 / companion，不能挂在类实例作用域；
// 这些常量仅此文件使用，故提为顶层 private const。
private const val CHALK_MIN: Double = 0.0
private const val CHALK_MAX: Double = 10.0
private const val WASH_MIN: Double = 0.0
private const val WASH_MAX: Double = 2.0
private const val TINT_MIN: Double = 0.0
private const val TINT_MAX: Double = 1.0
private const val MATTE_FLAG: Double = 7.5
private const val FLUID_FLAG: Double = 1.5
private const val TINTED_FLAG: Double = 0.6
```

companion object 仅保留：

```kotlin
    companion object {
        /** 空基线宿主。 */
        val Empty = ChalkTintHost()
    }
```

### 2. inkpalegreen5/Host.kt（已修）

绝对路径：/home/user/Doubao/chats/38454122521460994/legado/core/src/main/java/io/legado/app/core/host/inkpalegreen5/Host.kt

删除（companion object 内常量块，原 148–161 行）：

```kotlin
        // 为什么放在 companion：const 只允许顶层/命名对象/companion，类体实例属性不能加 const；
        // 这些是编译期边界常量，不随实例变化，收敛到 companion 既合法又不重复建字段。
        /** 粉坯分量区间下界。 */
        private const val CHALK_MIN: Double = 0.0
        /** 粉坯分量区间上界。 */
        private const val CHALK_MAX: Double = 9.0
        /** 釉水分量区间下界。 */
        private const val WASH_MIN: Double = 0.0
        /** 釉水分量区间上界。 */
        private const val WASH_MAX: Double = 1.8
        /** 哑光判定线：chalk >= 6.0 置 matte。 */
        private const val MATTE_THRESHOLD: Double = 6.0
        /** 腴润判定线：chalk * wash >= 4.5 置 rich。 */
        private const val RICH_THRESHOLD: Double = 4.5
```

新增（import 之后、类 KDoc 之前，现 5–12 行）：

```kotlin
// 边界与判定阈值：const 只允许出现在顶层 / 命名对象 / companion，不能挂在类实例作用域；
// 这些常量仅此文件使用，故提为顶层 private const。
private const val CHALK_MIN: Double = 0.0
private const val CHALK_MAX: Double = 9.0
private const val WASH_MIN: Double = 0.0
private const val WASH_MAX: Double = 1.8
private const val MATTE_THRESHOLD: Double = 6.0
private const val RICH_THRESHOLD: Double = 4.5
```

companion object 仅保留：

```kotlin
    companion object {
        /** 空基线宿主。 */
        val Empty = ChalkWashHost()
    }
```

### 3. readingchartarium4/Host.kt（已修）

绝对路径：/home/user/Doubao/chats/38454122521460994/legado/core/src/main/java/io/legado/app/core/host/readingchartarium4/Host.kt

删除（companion object 内常量块，原 164–174 行）：

```kotlin
        // 区间与判定阈值：Kotlin 只允许 const val 出现在顶层/命名对象/companion，
        // 类实例成员不能挂 const；这些均为不可变整数字面量，仅本类内部消费。
        private const val SHEETS_MIN: Int = 0
        private const val SHEETS_MAX: Int = 42
        private const val MARGIN_MIN: Int = 0
        private const val MARGIN_MAX: Int = 14
        private const val SEAL_MIN: Int = 0
        private const val SEAL_MAX: Int = 6
        private const val PACKED_FLAG: Int = 34
        private const val WIDE_MARGIN_FLAG: Int = 10
        private const val SEALED_FLAG: Int = 4
```

新增（import 之后、类 KDoc 之前，现 5–15 行）：

```kotlin
// 区间与判定阈值：const 只允许出现在顶层 / 命名对象 / companion，类实例成员不能挂 const；
// 这些均为不可变整数字面量，仅本文件内部消费，故提为顶层 private const。
private const val SHEETS_MIN: Int = 0
private const val SHEETS_MAX: Int = 42
private const val MARGIN_MIN: Int = 0
private const val MARGIN_MAX: Int = 14
private const val SEAL_MIN: Int = 0
private const val SEAL_MAX: Int = 6
private const val PACKED_FLAG: Int = 34
private const val WIDE_MARGIN_FLAG: Int = 10
private const val SEALED_FLAG: Int = 4
```

companion object 仅保留：

```kotlin
    companion object {
        /** 空基线宿主。 */
        val Empty = SheetSealHost()
    }
```

### 4. readingchartarium5/Host.kt（已修）

绝对路径：/home/user/Doubao/chats/38454122521460994/legado/core/src/main/java/io/legado/app/core/host/readingchartarium5/Host.kt

删除（companion object 内常量块，原 138–151 行）：

```kotlin
        // 为什么放在 companion：const 只允许顶层/命名对象/companion，类体实例属性不能加 const；
        // 这些是编译期边界常量，不随实例变化，收敛到 companion 既合法又不重复建字段。
        /** 图版读数区间下界。 */
        private const val SHEETS_MIN: Int = 0
        /** 图版读数区间上界。 */
        private const val SHEETS_MAX: Int = 40
        /** 边距读数区间下界。 */
        private const val MARGIN_MIN: Int = 0
        /** 边距读数区间上界。 */
        private const val MARGIN_MAX: Int = 12
        /** 满版判定线：sheets >= 30 置 packed（latch）。 */
        private const val PACKED_THRESHOLD: Int = 30
        /** 密排判定线：sheets * margin >= 300 置 dense（乘积，可回落）。 */
        private const val DENSE_THRESHOLD: Int = 300
```

新增（import 之后、类 KDoc 之前，现 5–12 行）：

```kotlin
// 区间与判定阈值：const 只允许出现在顶层 / 命名对象 / companion，不能挂在类实例作用域；
// 这些常量仅此文件使用，故提为顶层 private const。
private const val SHEETS_MIN: Int = 0
private const val SHEETS_MAX: Int = 40
private const val MARGIN_MIN: Int = 0
private const val MARGIN_MAX: Int = 12
private const val PACKED_THRESHOLD: Int = 30
private const val DENSE_THRESHOLD: Int = 300
```

companion object 仅保留：

```kotlin
    companion object {
        /** 空基线宿主。 */
        val Empty = SheetDensityHost()
    }
```

## 三、grep 复核输出

复核命令：对每个现存包的 Model.kt / Host.kt / Stats.kt 执行 `grep -n "const val"`。

```
=== inkpalegreen2/Model.kt ===
(none)
=== inkpalegreen2/Host.kt ===
(none)
=== inkpalegreen2/Stats.kt ===
(none)
=== inkpalegreen3/Model.kt ===
(none)
=== inkpalegreen3/Host.kt ===
(none)
=== inkpalegreen3/Stats.kt ===
(none)
=== inkpalegreen4/Model.kt ===
(none)
=== inkpalegreen4/Host.kt ===
7:private const val CHALK_MIN: Double = 0.0
8:private const val CHALK_MAX: Double = 10.0
9:private const val WASH_MIN: Double = 0.0
10:private const val WASH_MAX: Double = 2.0
11:private const val TINT_MIN: Double = 0.0
12:private const val TINT_MAX: Double = 1.0
13:private const val MATTE_FLAG: Double = 7.5
14:private const val FLUID_FLAG: Double = 1.5
15:private const val TINTED_FLAG: Double = 0.6
=== inkpalegreen4/Stats.kt ===
(none)
=== inkpalegreen5/Model.kt ===
(none)
=== inkpalegreen5/Host.kt ===
7:private const val CHALK_MIN: Double = 0.0
8:private const val CHALK_MAX: Double = 9.0
9:private const val WASH_MIN: Double = 0.0
10:private const val WASH_MAX: Double = 1.8
11:private const val MATTE_THRESHOLD: Double = 6.0
12:private const val RICH_THRESHOLD: Double = 4.5
=== inkpalegreen5/Stats.kt ===
(none)
=== readingchartarium2/Model.kt ===
(none)
=== readingchartarium2/Host.kt ===
(none)
=== readingchartarium2/Stats.kt ===
(none)
=== readingchartarium3/Model.kt ===
(none)
=== readingchartarium3/Host.kt ===
(none)
=== readingchartarium3/Stats.kt ===
(none)
=== readingchartarium4/Model.kt ===
(none)
=== readingchartarium4/Host.kt ===
7:private const val SHEETS_MIN: Int = 0
8:private const val SHEETS_MAX: Int = 42
9:private const val MARGIN_MIN: Int = 0
10:private const val MARGIN_MAX: Int = 14
11:private const val SEAL_MIN: Int = 0
12:private const val SEAL_MAX: Int = 6
13:private const val PACKED_FLAG: Int = 34
14:private const val WIDE_MARGIN_FLAG: Int = 10
15:private const val SEALED_FLAG: Int = 4
=== readingchartarium4/Stats.kt ===
(none)
=== readingchartarium5/Model.kt ===
(none)
=== readingchartarium5/Host.kt ===
7:private const val SHEETS_MIN: Int = 0
8:private const val SHEETS_MAX: Int = 40
9:private const val MARGIN_MIN: Int = 0
10:private const val MARGIN_MAX: Int = 12
11:private const val PACKED_THRESHOLD: Int = 30
12:private const val DENSE_THRESHOLD: Int = 300
=== readingchartarium5/Stats.kt ===
(none)
```

行号校验（声明行号 < 类声明行号 < 首次使用行号）：

- inkpalegreen4/Host.kt：常量 7–15 行；class 23 行；首次使用 76 行。
- inkpalegreen5/Host.kt：常量 7–12 行；class 21 行；首次使用 70 行。
- readingchartarium4/Host.kt：常量 7–15 行；class 23 行；首次使用 75 行。
- readingchartarium5/Host.kt：常量 7–12 行；class 21 行；首次使用 69 行。

四个已修文件的 companion object 内已无 `const val`，仅保留 `val Empty`；常量名、类型、取值与原 companion 内逐字一致（Double 保留小数点形式，Int 保持字面量）。

## 四、遗留与边界

- inkpalegreen1、readingchartarium1 目录在精确根目录下不存在，按要求记为「目录缺失」，未新建目录或文件。
- 本分区未发现类型 2（属性初始化引用后声明属性）错误。
- 未做本地编译；编译验证走云端 CI。
