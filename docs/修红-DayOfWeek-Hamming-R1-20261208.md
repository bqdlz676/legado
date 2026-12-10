# 修红 R1：DayOfWeek 返回类型 / Hamming bitCount 未解析

日期：2026-12-08
范围：core 模块两处纯 JVM 编译错；未改语义、阈值、其它模块、测试、包名、文件路径；未执行 git / gradlew / gradle / javac / kotlinc / 本地编译 / 整仓扫描。

## 一、CI 原文（run 48047386396，pure JVM job）

1. `core/src/main/java/io/legado/app/core/heatcal/day/DayOfWeek.kt:19:16` — Return type mismatch: expected 'Int', actual 'Long'.
2. `core/src/main/java/io/legado/app/core/textsim/hash/Hamming.kt:6:48` — Unresolved reference 'bitCount'.

## 二、查证过程

### 1. DayOfWeek.kt（改前全文上下文）

改前关键行：

```kotlin
// 16
fun of(dayIndex: Long): Int {
    // 17
    val r = ((dayIndex % 7) + 7) % 7
    // 19
    return (((r + ANCHOR_DOW - 1) % 7) + 7) % 7 + 1
}
```

类型链：
- 入参 `dayIndex: Long`；`dayIndex % 7` 为 Long，故 `r` 推导为 `Long`。
- `r + ANCHOR_DOW - 1`（Long + Int）为 Long；后续两次取模与 `+ 1` 全程 Long，第 19 行表达式静态类型为 `Long`，而函数返回类型声明 `Int` → 触发类型不匹配。

值域论证（二选一判断依据）：
- `r = ((dayIndex % 7) + 7) % 7` 恒落在 `0..6`；`ANCHOR_DOW = 4`。
- 外层表达式 `((r + 4 - 1) % 7 + 7) % 7 + 1` 的值域为 `1..7`（周一到周日的星期编号），是有界小整数，远小于 Int 上界 2³¹-1，不存在溢出 Int 的可能。
- 备选方案是把函数返回类型改为 `Long` 并同步调用点；但 `of(dayIndex: Long): Int` 是公开签名，改返回类型会波及文件外调用点，属禁改范围。因此选**显式 `.toInt()` 收起**，保持对外签名不变，值域上安全。

### 2. Hamming.kt（改前全文）

```kotlin
package io.legado.app.core.textsim.hash

object Hamming {
    // 汉明距离：异或后置位即不同位；该度量对称，供查重做阈值比较
    fun distance(a: Long, b: Long): Int = Long.bitCount(a xor b)
}
```

接收者与语义：`a`、`b` 为 `Long`，`a xor b` 为 `Long`；汉明距离 = 两数异或后二进制 1 的个数，返回 `Int`。

未解析原因：Kotlin/JVM 把 `java.lang.Long` 映射为 `kotlin.Long`，代码里写 `Long.bitCount(...)` 时编译器在 `kotlin.Long` 及其 companion 上查找 `bitCount` 成员——该成员不存在（`bitCount` 是 JDK `java.lang.Long` 的静态方法，不是 Kotlin 类型成员），故报 Unresolved reference。

### 3. 项目既有写法排查（限定 textsim 目录，另扩 core/main/java 定点 grep）

- `core/src/main/java/io/legado/app/core/textsim/` 下 grep `bitCount|countOneBits|Integer.bitCount`：仅命中 Hamming.kt 自身那一行，无既有位计数工具可对齐。
- `core/src/main/java` 下同一组关键词：除 Hamming.kt 外无其它命中。
- 版本上下文（定点读 `gradle/libs.versions.toml`）：`kotlin = "2.4.20"`。

候选写法：
- `java.lang.Long.bitCount(a xor b)`：JDK 静态方法，自 JDK 1.5 起存在，返回 `int`（Kotlin 视图为 `Int`），不依赖 Kotlin stdlib 版本。
- `(a xor b).countOneBits()`：Kotlin stdlib 扩展（1.5+ 稳定），本仓 2.4.20 可用。

结论：项目内无既有风格可对齐；按任务兜底原则取**不依赖 Kotlin 版本的 JDK 静态调用**。注意接收者是 Long，任务示例的 `java.lang.Integer.bitCount(x)` 仅对 Int 有效，故对应采用 `java.lang.Long.bitCount(...)`。异或后计数的口径、参数类型、返回类型均未改动。

## 三、改动前后对照（含行号）

### DayOfWeek.kt

改前：

```
16    fun of(dayIndex: Long): Int {
17        // 先把日序折到 0..6 的非负余数，再按锚点偏移；两次取模兜底，避免偏移后越界。
18        val r = ((dayIndex % 7) + 7) % 7
19        return (((r + ANCHOR_DOW - 1) % 7) + 7) % 7 + 1
20    }
```

改后：

```
16    fun of(dayIndex: Long): Int {
17        // 先把日序折到 0..6 的非负余数，再按锚点偏移；两次取模兜底，避免偏移后越界。
18        val r = ((dayIndex % 7) + 7) % 7
19        // 结果值域 1..7（星期编号），显式收起为 Int；不把返回类型改 Long，避免波及文件外调用点
20        return ((((r + ANCHOR_DOW - 1) % 7) + 7) % 7 + 1).toInt()
21    }
```

改动点：第 19 行（原报错行）表达式补全括号后尾部加 `.toInt()`；新增一行说明注释。函数签名 `of(dayIndex: Long): Int` 未变。

### Hamming.kt

改前：

```
5    // 汉明距离：异或后置位即不同位；该度量对称，供查重做阈值比较
6    fun distance(a: Long, b: Long): Int = Long.bitCount(a xor b)
```

改后：

```
5    // 汉明距离：异或后置位即不同位；该度量对称，供查重做阈值比较
6    // Kotlin 的 kotlin.Long 无 bitCount 成员，调 JDK Long 静态位计数；异或再计数口径不变
7    fun distance(a: Long, b: Long): Int = java.lang.Long.bitCount(a xor b)
```

改动点：`Long.bitCount(...)` → `java.lang.Long.bitCount(...)`；新增一行说明注释。`distance(a: Long, b: Long): Int` 签名、异或表达式、位计数口径均未变。

## 四、grep 复核

- textsim 目录 `bitCount|countOneBits` 复核结果：
  - Hamming.kt:6 注释文字；
  - Hamming.kt:7 唯一调用点 `java.lang.Long.bitCount(a xor b)`；
  - 无 `countOneBits`，无残留裸 `Long.bitCount`，同目录只出现这一种可解析写法。
- DayOfWeek.kt 复核：
  - 第 16 行返回类型 `Int`；第 20 行表达式尾部 `.toInt()`，表达式类型 Long 已显式收起为 Int，与返回类型一致；
  - 文件内无其它返回类型或调用点需要同步。

## 五、边界与遗留

- 未执行本地编译，编译结论以云端 CI 复跑为准；本次仅做定点类型/引用修复，未触碰阈值、测试、包名与路径。
- 二阶推演：`.toInt()` 只作用于 `1..7` 的星期编号，不影响排序、比较与下游序列化；`java.lang.Long.bitCount` 与 `Long.countOneBits()` 在二进制 1 的个数口径上等价，汉明距离数值不变，查重阈值比较结果不受影响。
