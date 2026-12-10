# W636 批单交付报告：shelfabacus19 / inkchromeoxide15 / readingpinax15

- 交付日期：2026-12-08
- 形态：纯 JVM 的 core/host 状态机包，Kotlin；三包互不 import，不依赖其它 host 包。
- 产物：12 个代码文件（每包 Model / Host / Stats / Test 四件）+ 本报告。

## 一、判据全文

机制为双因子乘积：每次 Push 两个字段，a、b 各自 clamp 到域内；

```
scoreMilli = round(10000.0 * (a.toDouble() / maxA) * (b.toDouble() / maxB))
```

并累加 pushCount；`reset()` 把计数与最近值清零。越界输入 clamp 到域内并累加 `<字段>ClampCount`，用 clamp 后的值参与乘积。

### A 包 shelfabacus19

- 类：RailBeadProductModel / RailBeadProductHost / RailBeadProductStats
- 路径：`core/src/main/java/io/legado/app/core/host/shelfabacus19/…`；测试 `core/src/test/java/io/legado/app/core/host/shelfabacus19/RailBeadProductHostTest.kt`
- 字段：rail:Int 0..16，bead:Int 0..24
- 权威基准：`[(16,24),(8,12),(4,6),(0,24),(16,0)] → 10000, 2500, 625, 0, 0`
- snapshot 键：`"scoreMilli"`、`"pushCount"`、`"lastRailClamped"`、`"lastBeadClamped"`

### B 包 inkchromeoxide15

- 类：ChromeBodyProductModel / ChromeBodyProductHost / ChromeBodyProductStats
- 路径：`…/host/inkchromeoxide15/…`；测试 `…/test/…/inkchromeoxide15/ChromeBodyProductHostTest.kt`
- 字段：chrome:Int 0..10，body:Int 0..5
- 权威基准：`[(10,5),(5,3),(2,1),(0,5),(10,0)] → 10000, 3000, 400, 0, 0`
- snapshot 键同上四个。

### C 包 readingpinax15

- 类：SlipGapProductModel / SlipGapProductHost / SlipGapProductStats
- 路径：`…/host/readingpinax15/…`；测试 `…/test/…/readingpinax15/SlipGapProductHostTest.kt`
- 字段：slips:Int 0..36，gap:Int 0..10
- 权威基准：`[(36,10),(18,5),(9,3),(0,10),(36,0)] → 10000, 2500, 750, 0, 0`
- snapshot 键同上四个。

### 硬约束落实

- 纯 JVM：未引入 android / androidx / java.io / java.nio，未用系统时钟、Random、println。
- Stats 均为 data class，未手写 copy / equals / hashCode / toString。
- companion object 仅放 `val Empty`；类体无 `const val`，成员常量为 `private val`；初始化用常量提为顶层 `private const val`，类体属性初始化不引用后声明属性（规避上一批 `IntArray(BUCKET_COUNT)` 前向引用报 must be initialized 的问题）。
- Double 字面量带小数点；when 多语句加花括号；Int/Long 显式转换；未用 StringBuilder(Char)、未取 IntRange.end；minByOrNull lambda 未返回 Pair。
- 测试共 54 条（每包 18），测试类名与 Host 逐字对应；无占位断言、无 @Ignore；非基准期望值经 python3 复算。

## 二、四闸输出

自检脚本 `/tmp/w636_check.py` 只接收 12 个显式路径（无 glob），本次运行原始输出：

```
forbidden_import: 0 []
forbidden_body_token: 0 []
cross_host_import: 0 []
app_pkg_import: 0 []
ignore_total: 0
placeholder_assertions: 0 []
test_total: 54 (须 54)
  per_pkg inkchromeoxide15: 18 (须 18)
  per_pkg readingpinax15: 18 (须 18)
  per_pkg shelfabacus19: 18 (须 18)
test_class_match: 0 []
handwritten_override: 0 []
minByOrNull_pair: 0 []
Reset_paren: 0 []
forward_ref: 0 []
GATE: PASS（四闸全过）
```

闸口划分：

- 闸一（违禁依赖/运行时令牌）：forbidden_import、forbidden_body_token 均为 0。
- 闸二（模型与统计契约）：handwritten_override、minByOrNull_pair、Reset_paren、forward_ref 均为 0。
- 闸三（包边界）：cross_host_import、app_pkg_import 均为 0，三包互不 import。
- 闸四（测试完备性）：test_total 54，每包 18，test_class_match 0，ignore_total 0，placeholder_assertions 0。

## 三、五层查重

1. **基准序列层**：三包五条基准逐项与规格给定期望值比对；python3 按半值远离零口径复算，与规格基准完全一致（见第五节复算表），测试中另设序列用例逐条命中。
2. **钳制边界层**：每包两条钳制用例——上界超界（200,200）钳到各自上界，下界负向（-5,-3 / -1,-1）钳回 0,0；校验钳后取值与两个字段各自的钳制计数。
3. **乘积口径层**：钳后值参与乘积；单字段钳制用例验证只记被钳字段一次计数，另一字段沿用域内值，乘积按钳后双因子计算。
4. **归零层**：置高后 Reset，最近值、pushCount、两个钳制计数全部清零；空态 Reset 不增 pushCount，状态保持全零全 false。
5. **快照契约层**：snapshot 四键序固定为 scoreMilli、pushCount、两个最近钳制标记；statsSnapshot 三计数；测试类名与对应 Host 逐字对应（Host + Test 后缀）。

## 四、54 条测试清单

### A 包 RailBeadProductHostTest（18）

1. ra19 empty state score zero and keys
2. ra19 baseline full gives ten thousand
3. ra19 baseline half gives two thousand five hundred
4. ra19 baseline third gives six hundred twenty five
5. ra19 baseline rail zero gives zero
6. ra19 baseline bead zero gives zero
7. ra19 baseline sequence scores in order
8. ra19 push count accumulates
9. ra19 clamp upper bounds both fields
10. ra19 clamp lower bounds both fields
11. ra19 clamped value feeds product
12. ra19 one field clamps other in domain
13. ra19 reset restores empty and clears counts
14. ra19 reset on empty keeps zero
15. ra19 clamped flags true after upper clamp
16. ra19 in domain push flags false
17. ra19 rounding small factors gives twenty six
18. ra19 multi event final state

### B 包 ChromeBodyProductHostTest（18）

1. ic15 empty state score zero and keys
2. ic15 baseline full gives ten thousand
3. ic15 baseline second gives three thousand
4. ic15 baseline third gives four hundred
5. ic15 baseline chrome zero gives zero
6. ic15 baseline body zero gives zero
7. ic15 baseline sequence scores in order
8. ic15 push count accumulates
9. ic15 clamp upper bounds both fields
10. ic15 clamp lower bounds both fields
11. ic15 clamped value feeds product
12. ic15 one field clamps other in domain
13. ic15 reset restores empty and clears counts
14. ic15 reset on empty keeps zero
15. ic15 clamped flags true after upper clamp
16. ic15 in domain push flags false
17. ic15 rounding small factors gives two hundred
18. ic15 multi event final state

### C 包 SlipGapProductHostTest（18）

1. rp15 empty state score zero and keys
2. rp15 baseline full gives ten thousand
3. rp15 baseline half gives two thousand five hundred
4. rp15 baseline third gives seven hundred fifty
5. rp15 baseline slips zero gives zero
6. rp15 baseline gap zero gives zero
7. rp15 baseline sequence scores in order
8. rp15 push count accumulates
9. rp15 clamp upper bounds both fields
10. rp15 clamp lower bounds both fields
11. rp15 clamped value feeds product
12. rp15 one field clamps other in domain
13. rp15 reset restores empty and clears counts
14. rp15 reset on empty keeps zero
15. rp15 clamped flags true after upper clamp
16. rp15 in domain push flags false
17. rp15 rounding small factors gives twenty eight
18. rp15 multi event final state

## 五、基准复算表

复算口径：`scoreMilli = round(10000.0 * (a/maxA) * (b/maxB))`，round 采用四舍五入（半值远离零）。

### A 包（rail 上界 16，bead 上界 24）

| 输入 (rail, bead) | 比值乘积 | 复算 scoreMilli | 规格基准 |
| --- | --- | --- | --- |
| (16, 24) | 1.0 × 1.0 | 10000 | 10000 |
| (8, 12) | 0.5 × 0.5 | 2500 | 2500 |
| (4, 6) | 0.25 × 0.25 | 625 | 625 |
| (0, 24) | 0.0 × 1.0 | 0 | 0 |
| (16, 0) | 1.0 × 0.0 | 0 | 0 |

### B 包（chrome 上界 10，body 上界 5）

| 输入 (chrome, body) | 比值乘积 | 复算 scoreMilli | 规格基准 |
| --- | --- | --- | --- |
| (10, 5) | 1.0 × 1.0 | 10000 | 10000 |
| (5, 3) | 0.5 × 0.6 | 3000 | 3000 |
| (2, 1) | 0.2 × 0.2 | 400 | 400 |
| (0, 5) | 0.0 × 1.0 | 0 | 0 |
| (10, 0) | 1.0 × 0.0 | 0 | 0 |

### C 包（slips 上界 36，gap 上界 10）

| 输入 (slips, gap) | 比值乘积 | 复算 scoreMilli | 规格基准 |
| --- | --- | --- | --- |
| (36, 10) | 1.0 × 1.0 | 10000 | 10000 |
| (18, 5) | 0.5 × 0.5 | 2500 | 2500 |
| (9, 3) | 0.25 × 0.3 | 750 | 750 |
| (0, 10) | 0.0 × 1.0 | 0 | 0 |
| (36, 0) | 1.0 × 0.0 | 0 | 0 |

### 非基准用例复算（python3）

| 包 | 输入（钳后参与乘积） | 复算 scoreMilli | 测试断言 |
| --- | --- | --- | --- |
| A | (16, 12) | 5000 | ra19 clamped value feeds product |
| A | (16, 6) | 2500 | ra19 one field clamps other in domain |
| A | (1, 1) | 26（26.0417 四舍五入） | ra19 rounding small factors gives twenty six |
| B | (10, 3) | 6000 | ic15 clamped value feeds product |
| B | (10, 2) | 4000 | ic15 one field clamps other in domain |
| B | (1, 1) | 200 | ic15 rounding small factors gives two hundred |
| C | (36, 5) | 5000 | rp15 clamped value feeds product |
| C | (36, 3) | 3000 | rp15 one field clamps other in domain |
| C | (1, 1) | 28（27.7778 四舍五入） | rp15 rounding small factors gives twenty eight |

## 六、乘积与取整口径

1. **归一化**：每个字段先除以自身上界，得到 0..1 的比值；下界恒为 0，负向与超上界入参均由 `coerceIn(min, max)` 钳到域内。
2. **相乘量纲**：两比值相乘后乘 10000.0，得到毫分制分值；任一因子为 0 时乘积恒为 0。
3. **取整**：使用 `kotlin.math.roundToInt()`，即四舍五入、半值远离零；Double 运算两侧均显式 `toDouble()`，避免整型除法截断。
4. **计数**：每次接受的 Push 累加 pushCount；被钳字段各自累加对应 ClampCount（一次 Push 同一字段至多一次）；Reset 清零 pushCount 与两个 ClampCount，并把最近值与钳制标记复原为初始态。
5. **快照**：`snapshot()` 对外只读，键序固定；`statsSnapshot()` 上报累计计数；`state()` 返回不可变 Model。

## 七、与模板差异

参照模板为 `shelfmeniscus5`（Model / Host / Stats / SpanRiseHostTest）。保持一致的部分：sealed 事件族、事件穷尽 when、companion 仅放 Empty、纯 JVM 无时钟无随机无 println、Stats 独立 data class、注释中写明「为什么」与适用口径。

主要差异：

- **判定机制**：模板是和差 / 交叉相乘的双 flag 状态机（broad、steep）；本批三包是双因子乘积毫分状态机，输出 scoreMilli 整数。
- **事件族**：模板为 Fit / Widen / Raise；本批统一为 Push（双字段同投）/ Reset。
- **统计字段**：模板 Stats 七字段（eventTotal、rejectedCount、clampedCount、broadCount、steepCount、idempotentCount、successCount）；本批 Stats 三字段（pushCount、两个字段各自的钳制计数），无拒绝路径、无幂等计数。
- **分值接口**：模板同时暴露 Double 综合分 score() 与 scorePermille；本批只暴露 scoreMilli() 整数毫分。
- **常量位置**：与模板一致，域界常量提为顶层 `private const val`，类体不挂 const val，杜绝前向引用。

## 八、遗留风险

1. **未本地编译**：按约束禁跑 gradlew / gradle / javac / kotlinc，语法与类型正确性待云端 CI 红绿验证；本批未接入仓库既有 SheetHostContract 等契约测试，仅含独立 JUnit。
2. **取整口径**：当前采用 roundToInt（半值远离零）；若后续 CI 或规格要求银行家舍入，需复核取整函数与边界用例。
3. **极端输入未穷尽**：Int.MIN_VALUE、Int.MAX_VALUE 等极端整数经 coerceIn 的行为未在单测中逐条覆盖；当前钳制逻辑对正负越界对称处理。
4. **契约对接**：本批三包为独立状态机，尚未与书架 / 阅读器主链路接线；后续接线时需确认快照键名与上游消费方一致。

---

域: core/host 纯 JVM 双因子乘积状态机（shelfabacus19、inkchromeoxide15、readingpinax15）
未验证: 未本地编译（禁本地编译，红绿等 CI）
state: 待验
RECEIPT: 12 文件 + 1 报告

DUP: 三包与既有 host 包无复用；未保留旧格式兼容层。
CI: 云端 CI 绿红待回填；本单未本地编译，禁 gradlew/gradle/javac/kotlinc。
OUT: 9 生产件（Model/Host/Stats ×3）+ 3 测试件 + 本批单（合计 12 代码文件）。
