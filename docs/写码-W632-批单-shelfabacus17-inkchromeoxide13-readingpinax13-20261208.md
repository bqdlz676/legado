# W632 批单：shelfabacus17 / inkchromeoxide13 / readingpinax13 写码报告

日期：2026-12-08
范围：纯 JVM 的 core/host 状态机包，Kotlin；三包互不 import，不依赖其它 host 包；未本地编译。

## 一、判据全文

### 1.1 共同机制（双峰统计）

- 每次 Push 先按字段计算 `sampleMilli`：
  - `sampleMilli < 5000` 记 `lowCount + 1`；
  - `sampleMilli >= 5000` 记 `highCount + 1`（等于 5000 算高侧）。
- `total = lowCount + highCount`；`dominanceMilli = round(10000.0 * max(low, high) / total)`；`scoreMilli = dominanceMilli`。
- `Reset` 事件把 `lowCount`、`highCount` 两计数清零，字段归 0。
- 越界输入 clamp 到域内并累加 `<字段>ClampCount`，**用 clamp 后的值算 sampleMilli**。
- 快照键固定为五个：`sampleMilli`、`lowCount`、`highCount`、`dominanceMilli`、`scoreMilli`。

### 1.2 A 包 shelfabacus17

- 类：`BeadBimodalModel` / `BeadBimodalHost` / `BeadBimodalStats`；测试 `BeadBimodalHostTest`。
- 字段 `bead: Int`，域 [0, 24]；`sampleMilli = round(10000.0 * bead / 24.0)`。
- 权威基准序列 `[24, 12, 6, 0, 18]`，逐项 `(sampleMilli, lowCount, highCount, dominanceMilli)`：
  `(10000, 0, 1, 10000)`、`(5000, 0, 2, 10000)`、`(2500, 1, 2, 6667)`、`(0, 2, 2, 5000)`、`(7500, 2, 3, 6000)`。

### 1.3 B 包 inkchromeoxide13

- 类：`ChromeBimodalModel` / `ChromeBimodalHost` / `ChromeBimodalStats`；测试 `ChromeBimodalHostTest`。
- 字段 `chrome: Int`，域 [0, 10]；`sampleMilli = chrome * 1000`。
- 权威基准序列 `[10, 5, 4, 1, 9]`：
  `(10000, 0, 1, 10000)`、`(5000, 0, 2, 10000)`、`(4000, 1, 2, 6667)`、`(1000, 2, 2, 5000)`、`(9000, 2, 3, 6000)`。

### 1.4 C 包 readingpinax13

- 类：`SlipBimodalModel` / `SlipBimodalHost` / `SlipBimodalStats`；测试 `SlipBimodalHostTest`。
- 字段 `slips: Int`，域 [0, 36]；`sampleMilli = round(10000.0 * slips / 36.0)`。
- 权威基准序列 `[36, 18, 12, 4, 27]`：
  `(10000, 0, 1, 10000)`、`(5000, 0, 2, 10000)`、`(3333, 1, 2, 6667)`、`(1111, 2, 2, 5000)`、`(7500, 2, 3, 6000)`。

### 1.5 硬约束落实

- 纯 JVM：未引用 android / androidx / java.io / java.nio / java.time，未用系统时钟、Random、println。
- Stats 为 data class，未手写 copy / equals / hashCode / toString。
- companion object 仅放 `val Empty`；类体内无 `const val`，成员常量为 `private val`；顶层常量为 `private const val`。
- Double 字面量均带小数点；when 多语句带花括号；Int/Long 显式转换；未用 StringBuilder(Char)、IntRange.end；minByOrNull 未返回 Pair。
- 每包 18 条 @Test，共 54；测试类名与 Host 逐字对应；无占位断言、无 @Ignore。

## 二、四闸输出

自检脚本 `/tmp/w632_check.py`，仅接收 12 个显式路径（无 glob、无整树扫描）。末轮输出原文：

```
forbidden_import: 0
forbidden_body_token: 0
cross_host_import: 0
app_pkg_import: 0
ignore_total: 0
placeholder_assertions: 0
handwritten_override: 0
minByOrNull_pair: 0
Reset_paren: 0
test_total: 54
per_package_test: {'inkchromeoxide13': 18, 'readingpinax13': 18, 'shelfabacus17': 18}
test_class_match: 0
GATE: PASS（四闸全过）
```

闸口口径：

- forbidden_import：禁 android / androidx / java.io / java.nio / java.util.Random / java.time 导入。
- forbidden_body_token：禁 println、System.currentTimeMillis、Random(、StringBuilder(、IntRange.end 等本体 token。
- cross_host_import / app_pkg_import：禁 import 其它 host 包与本包之外的 io.legado 包。
- ignore_total：@Ignore 计数，须为 0。
- placeholder_assertions：禁 assertTrue(true)、assertFalse(false)、assertEquals(0,0)、TODO。
- handwritten_override：禁手写 copy/equals/hashCode/toString。
- minByOrNull_pair：禁 minByOrNull lambda 返回 Pair。
- Reset_paren：事件单例 Reset 引用不带括号，禁 `.Reset()`。
- test_total：须 54；每包须 18；test_class_match：测试类名须与 Host 类名逐字对应。

## 三、五层查重

- 第一层 包名查重：`shelfabacus17`、`inkchromeoxide13`、`readingpinax13` 与模板 `shelfmeniscus5` 及既有 host 目录不重名；三包之间包名互不包含。
- 第二层 类名查重：`Bead/Chrome/Slip` 前缀分别贯穿 Model/Host/Stats/Event/Test，三包类名互不冲突；未沿用模板的 SpanRise 命名。
- 第三层 字段名查重：`bead`、`chrome`、`slips` 互不相同；统计字段 `lowCount`、`highCount`、`<字段>ClampCount`、`eventTotal`、`successCount` 语义一致、前缀隔离。
- 第四层 快照键查重：三包均为 `sampleMilli`、`lowCount`、`highCount`、`dominanceMilli`、`scoreMilli` 五个键，顺序一致；未残留模板的 span/rise/broad/steep/scorePermille 键。
- 第五层 测试名查重：用例前缀 `ab17` / `io13` / `rp13` 隔离，方法名三包一一同构但不重名；与模板测试 `sm5` 前缀无碰撞。

## 四、54 条测试清单

### A 包 BeadBimodalHostTest（18）

1. `ab17 empty state zeros and keys` —— 空态全零与五键键序。
2. `ab17 baseline step one bead 24` —— 基准第 1 步。
3. `ab17 baseline step two bead 12` —— 基准第 2 步，5000 算高。
4. `ab17 baseline step three bead 6` —— 基准第 3 步，优势度 6667。
5. `ab17 baseline step four bead 0` —— 基准第 4 步，两侧相等 5000。
6. `ab17 baseline step five bead 18` —— 基准第 5 步，优势度 6000。
7. `ab17 all high side dominance ten thousand` —— 全落高侧 10000。
8. `ab17 all low side dominance ten thousand` —— 全落低侧 10000（样本 2500/0/4583）。
9. `ab17 side reversal drops dominance to 6667` —— 反超时优势度由 10000 掉 6667。
10. `ab17 equal sides dominance 5000` —— 两边相等 5000。
11. `ab17 reset clears both counts` —— Reset 清两计数、字段归 0。
12. `ab17 reset on empty` —— 空态 Reset 计入 eventTotal。
13. `ab17 clamp upper bound` —— 上界钳制 200→24。
14. `ab17 clamp lower bound` —— 下界钳制 -5→0。
15. `ab17 clamp uses clamped value for sample` —— 钳后值落侧，高低各一。
16. `ab17 score milli equals dominance` —— scoreMilli 恒等于 dominanceMilli。
17. `ab17 snapshot key order` —— 快照五键顺序在册。
18. `ab17 event total equals side breakdown` —— eventTotal == low + high（仅 Push）。

### B 包 ChromeBimodalHostTest（18）

1. `io13 empty state zeros and keys`
2. `io13 baseline step one chrome 10`
3. `io13 baseline step two chrome 5`
4. `io13 baseline step three chrome 4`
5. `io13 baseline step four chrome 1`
6. `io13 baseline step five chrome 9`
7. `io13 all high side dominance ten thousand`
8. `io13 all low side dominance ten thousand`（样本 4000/1000/0）
9. `io13 side reversal drops dominance to 6667`
10. `io13 equal sides dominance 5000`
11. `io13 reset clears both counts`
12. `io13 reset on empty`
13. `io13 clamp upper bound`（20→10）
14. `io13 clamp lower bound`（-3→0）
15. `io13 clamp uses clamped value for sample`
16. `io13 score milli equals dominance`
17. `io13 snapshot key order`
18. `io13 event total equals side breakdown`

### C 包 SlipBimodalHostTest（18）

1. `rp13 empty state zeros and keys`
2. `rp13 baseline step one slips 36`
3. `rp13 baseline step two slips 18`
4. `rp13 baseline step three slips 12`
5. `rp13 baseline step four slips 4`
6. `rp13 baseline step five slips 27`
7. `rp13 all high side dominance ten thousand`
8. `rp13 all low side dominance ten thousand`（样本 3333/1111/4722）
9. `rp13 side reversal drops dominance to 6667`
10. `rp13 equal sides dominance 5000`
11. `rp13 reset clears both counts`
12. `rp13 reset on empty`
13. `rp13 clamp upper bound`（100→36）
14. `rp13 clamp lower bound`（-7→0）
15. `rp13 clamp uses clamped value for sample`
16. `rp13 score milli equals dominance`
17. `rp13 snapshot key order`
18. `rp13 event total equals side breakdown`

## 五、基准复算表（含两侧计数演化）

复算工具：python3；取整口径 `round`（四舍五入，半值远离零），与 Kotlin `roundToInt` 一致。

### A 包序列 [24, 12, 6, 0, 18]

| 步 | 入参 bead | sampleMilli | lowCount | highCount | total | dominanceMilli |
|---|---|---|---|---|---|---|
| 1 | 24 | 10000 | 0 | 1 | 1 | 10000 |
| 2 | 12 | 5000 | 0 | 2 | 2 | 10000 |
| 3 | 6 | 2500 | 1 | 2 | 3 | 6667 |
| 4 | 0 | 0 | 2 | 2 | 4 | 5000 |
| 5 | 18 | 7500 | 2 | 3 | 5 | 6000 |

### B 包序列 [10, 5, 4, 1, 9]

| 步 | 入参 chrome | sampleMilli | lowCount | highCount | total | dominanceMilli |
|---|---|---|---|---|---|---|
| 1 | 10 | 10000 | 0 | 1 | 1 | 10000 |
| 2 | 5 | 5000 | 0 | 2 | 2 | 10000 |
| 3 | 4 | 4000 | 1 | 2 | 3 | 6667 |
| 4 | 1 | 1000 | 2 | 2 | 4 | 5000 |
| 5 | 9 | 9000 | 2 | 3 | 5 | 6000 |

### C 包序列 [36, 18, 12, 4, 27]

| 步 | 入参 slips | sampleMilli | lowCount | highCount | total | dominanceMilli |
|---|---|---|---|---|---|---|
| 1 | 36 | 10000 | 0 | 1 | 1 | 10000 |
| 2 | 18 | 5000 | 0 | 2 | 2 | 10000 |
| 3 | 12 | 3333 | 1 | 2 | 3 | 6667 |
| 4 | 4 | 1111 | 2 | 2 | 4 | 5000 |
| 5 | 27 | 7500 | 2 | 3 | 5 | 6000 |

### 补充用例复算（非基准，python3 计算）

- A 全低侧：bead 6→2500、0→0、11→4583，low 3 / high 0，dominance 10000。
- B 全低侧：chrome 4→4000、1→1000、0→0，low 3 / high 0，dominance 10000。
- C 全低侧：slips 12→3333、4→1111、17→4722，low 3 / high 0，dominance 10000。
- 三包反超路径：先 high 2 再补 low 1，low 1 / high 2，dominance 6667。
- 三包相等路径：low 2 / high 2，dominance 5000。

## 六、5000 分界与取整口径

- 分界判定：`sampleMilli < 5000` 进低侧；`sampleMilli >= 5000` 进高侧。样本恰为 5000（A bead 12、B chrome 5、C slips 18）归高侧，基准第 2 步即按此口径落 highCount。
- sampleMilli 取整：
  - A：`round(10000.0 * bead / 24.0)`；
  - B：`chrome * 1000`，整数直乘，无小数；
  - C：`round(10000.0 * slips / 36.0)`。
- dominanceMilli 取整：`round(10000.0 * max(low, high) / total)`；total 为 0 时 dominanceMilli 记 0（空态保护，避免除零）。
- 实现用 `kotlin.math.roundToInt`，半值远离零；本批基准与补充用例均无 .5 半值边界，取整方向不影响期望值。

## 七、与模板差异

- 模板 `shelfmeniscus5` 是双字段乘积/交叉相乘 flag 状态机（broad、steep），本批三包是双峰计数状态机，派生量只有 sampleMilli / dominanceMilli / scoreMilli，无布尔 flag。
- 模板存在拒绝路径（负入参 rejectedCount）与幂等计数；本批不拒绝任何入参，越界一律 clamp 后接受，统计字段为 `<字段>ClampCount` 与 `successCount`，未设 rejectedCount / idempotentCount / broadCount / steepCount。
- 模板快照含 span、rise、broad、steep、scorePermille；本批快照固定 sampleMilli、lowCount、highCount、dominanceMilli、scoreMilli 五键。
- 模板事件族 Fit/Widen/Raise；本批事件族仅 Push / Reset 两类，dispatch 的 when 分支穷尽。
- 结构与注释风格沿用模板：Model 全 val 不可变、Stats 独立 data class、Host 私有可变内部 + 只读快照、顶层 private const 常量、companion 仅 `Empty`。

## 八、遗留风险

- 未本地编译：按硬约束禁跑 gradlew/gradle/javac/kotlinc，编译与单测红绿以云端 CI 为准；本批仅过静态四闸。
- `successCount` 的幂等口径（同值重复 Push 是否计数）未被基准断言锁定，当前实现为「状态变化或发生钳制才 +1」；若后续规格调整需同步回改。
- Reset 按规格只清 low/high 两计数，不清 eventTotal 与 clampCount；若验收要求 Reset 全量复原，需追加口径。
- roundToInt 半值方向在本批用例未触发；若未来入参产生 .5 样本，需复核四舍五入预期。
- 三包统计结构同构，后续若扩字段建议抽取公共双峰骨架，避免三处并行维护。

域: core/host 纯 JVM 双峰状态机（shelfabacus17、inkchromeoxide13、readingpinax13）
未验证: 未本地编译（禁本地编译，红绿等 CI）
state: 待验
RECEIPT: 12 文件 + 1 报告

DUP: 三包与既有 host 包无复用；未保留旧格式兼容层。
CI: 云端 CI 绿红待回填；本单未本地编译，禁 gradlew/gradle/javac/kotlinc。
OUT: 9 生产件（Model/Host/Stats ×3）+ 3 测试件 + 本批单（合计 12 代码文件）。
