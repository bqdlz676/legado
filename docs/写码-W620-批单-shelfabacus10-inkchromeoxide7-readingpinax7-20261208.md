# 写码 W620 批单：shelfabacus10 / inkchromeoxide7 / readingpinax7（2026-12-08）

本单在 `core/src/main/java/io/legado/app/core/host/` 下新增三包纯 JVM 状态机，每包 Model / Host / Stats 三件 main 文件加一件 test 文件，共 12 个新文件；测试合计 54 条（每包 18 条）。统一机制为最近 3 样本滑动窗口。

## 一、三包判据全文

### A 包 shelfabacus10（BeadGapWindowModel / BeadGapWindowHost / BeadGapWindowStats）

- 路径：`core/src/main/java/io/legado/app/core/host/shelfabacus10/{Model.kt,Host.kt,Stats.kt}`；测试 `core/src/test/java/io/legado/app/core/host/shelfabacus10/BeadGapWindowHostTest.kt`。
- 字段：`bead: Int` 区间 [0, 24]；`gap: Int` 区间 [0, 10]。
- 样本折算：`sampleMilli = round(10000.0 * (0.7 * bead / 24.0 + 0.3 * gap / 10.0))`。
- 快照键：`sampleMilli`、`avgMilli`、`peakMilli`、`windowCount`、`scoreMilli`（scoreMilli 等于当前样本 sampleMilli）。

### B 包 inkchromeoxide7（ChromeSlipWindowModel / ChromeSlipWindowHost / ChromeSlipWindowStats）

- 路径：`…/host/inkchromeoxide7/…`；测试 `…/test/…/inkchromeoxide7/ChromeSlipWindowHostTest.kt`。
- 字段：`chrome: Int` 区间 [0, 10]；`slip: Int` 区间 [0, 6]。
- 样本折算：`sampleMilli = round(10000.0 * (0.8 * chrome / 10.0 + 0.2 * slip / 6.0))`。
- 快照键：同 A 包五键。

### C 包 readingpinax7（SlipMarginWindowModel / SlipMarginWindowHost / SlipMarginWindowStats）

- 路径：`…/host/readingpinax7/…`；测试 `…/test/…/readingpinax7/SlipMarginWindowHostTest.kt`。
- 字段：`slips: Int` 区间 [0, 36]；`margin: Int` 区间 [0, 14]。
- 样本折算：`sampleMilli = round(10000.0 * (0.65 * slips / 36.0 + 0.35 * margin / 14.0))`。
- 快照键：同 A 包五键。

### 三包统一机制

- 每次 Push 先算当前样本 sampleMilli（0..10000），追加进窗口；窗口超过 3 条挤掉最旧一条。
- `avgMilli` = 窗口内均值四舍五入到整数；`peakMilli` = 窗口内最大值；`windowCount` = 窗口当前条数（0..3）。
- `reset()`（事件 Reset）清空窗口，avg / peak 归 0，count 归 0。
- 越界输入 clamp 到域内，不抛异常；逐字段累加 `<字段>ClampCount`。
- 纯 JVM：不用系统时钟、不用 Random、不用 println；三包互不 import，也不 import 其它 host 包。

## 二、四闸命令与输出

自检脚本：`/tmp/w620_check.py`，只接收 12 个显式路径，不做 glob、不扫整树。

命令（在仓库根目录执行）：

```
python3 /tmp/w620_check.py \
  core/src/main/java/io/legado/app/core/host/shelfabacus10/Model.kt \
  core/src/main/java/io/legado/app/core/host/shelfabacus10/Host.kt \
  core/src/main/java/io/legado/app/core/host/shelfabacus10/Stats.kt \
  core/src/test/java/io/legado/app/core/host/shelfabacus10/BeadGapWindowHostTest.kt \
  core/src/main/java/io/legado/app/core/host/inkchromeoxide7/Model.kt \
  core/src/main/java/io/legado/app/core/host/inkchromeoxide7/Host.kt \
  core/src/main/java/io/legado/app/core/host/inkchromeoxide7/Stats.kt \
  core/src/test/java/io/legado/app/core/host/inkchromeoxide7/ChromeSlipWindowHostTest.kt \
  core/src/main/java/io/legado/app/core/host/readingpinax7/Model.kt \
  core/src/main/java/io/legado/app/core/host/readingpinax7/Host.kt \
  core/src/main/java/io/legado/app/core/host/readingpinax7/Stats.kt \
  core/src/test/java/io/legado/app/core/host/readingpinax7/SlipMarginWindowHostTest.kt
```

实际输出：

```
forbidden_import: 0
forbidden_body_token: 0
cross_host_import: 0
app_pkg_import: 0
ignore_total: 0
placeholder_assertions: 0
test_total: 54
test_count[shelfabacus10]: 18
test_count[inkchromeoxide7]: 18
test_count[readingpinax7]: 18
test_class_match: 0
handwritten_override: 0
minByOrNull_pair: 0
Reset_paren: 0
GATE: PASS（四闸全过）
```

闸口含义：

- forbidden_import：禁 android / androidx / java.io / java.nio / java.time / java.util.Random 导入，命中 0。
- forbidden_body_token：禁 println、Random、系统时钟、Date、类体 const val、StringBuilder，命中 0。
- cross_host_import：三包互不引用其它 host 包，命中 0。
- app_pkg_import：不引用其它 io.legado.app 包，命中 0。
- ignore_total：无 @Ignore，0。
- placeholder_assertions：无 `assertTrue(true)` / `assertFalse(false)` / `assertEquals(0,0)` 占位断言，0。
- test_total：54；每包 18。
- test_class_match：测试类名与 Host 类名逐字对应，0 处不符。
- handwritten_override：Stats data class 未手写 copy/equals/hashCode/toString，0。
- minByOrNull_pair：无 minByOrNull lambda 返回 Pair，0。
- Reset_paren：Reset 单例未带括号调用，0。

## 三、五层查重

1. Model 层：三个 data class 字段名、区间、默认值各自一致；字段全 val，不可变；无跨包复用同一类名。
2. Event 层：sealed 事件族子类名与 Host when 分支引用逐字对应；Reset 为 object 单例，引用处不带括号。
3. Stats 层：data class 字段与 Host `statsSnapshot()` 键一一对应；全部 var 由 Host 就地累加；无手写 copy/equals/hashCode/toString。
4. Host 层：公式权重与分母、窗口容量 3、clamp 区间、快照键序与判据逐项核对；常量全部类体 `private val`，无 `const val`。
5. Test 层：每包 18 条，断言期望值全部来自基准复算；测试类名与 Host 类名逐字对应；无占位断言、无 @Ignore。

## 四、54 条测试清单

### A 包 BeadGapWindowHostTest（18）

1. ab10 empty state zeros and keys
2. ab10 first sample one in window
3. ab10 second sample two in window
4. ab10 third sample full window
5. ab10 fourth sample evicts oldest peak drops
6. ab10 second series first sample
7. ab10 second series second sample
8. ab10 reset clears window to zero
9. ab10 reset counts reset event
10. ab10 clamp upper bead
11. ab10 clamp upper gap
12. ab10 clamp lower bead
13. ab10 clamp lower gap
14. ab10 clamped count totals both fields
15. ab10 score milli mirrors sample milli
16. ab10 window count never exceeds three
17. ab10 event total accumulates
18. ab10 peak falls after high evicted

### B 包 ChromeSlipWindowHostTest（18）

1. ic7 empty state zeros and keys
2. ic7 first sample one in window
3. ic7 second sample two in window
4. ic7 third sample full window
5. ic7 fourth sample evicts oldest peak drops
6. ic7 second series first sample
7. ic7 second series second sample
8. ic7 reset clears window to zero
9. ic7 reset counts reset event
10. ic7 clamp upper chrome
11. ic7 clamp upper slip
12. ic7 clamp lower chrome
13. ic7 clamp lower slip
14. ic7 clamped count totals both fields
15. ic7 score milli mirrors sample milli
16. ic7 window count never exceeds three
17. ic7 event total accumulates
18. ic7 peak falls after high evicted

### C 包 SlipMarginWindowHostTest（18）

1. rp7 empty state zeros and keys
2. rp7 first sample one in window
3. rp7 second sample two in window
4. rp7 third sample full window
5. rp7 fourth sample evicts oldest peak drops
6. rp7 second series first sample
7. rp7 second series second sample
8. rp7 reset clears window to zero
9. rp7 reset counts reset event
10. rp7 clamp upper slips
11. rp7 clamp upper margin
12. rp7 clamp lower slips
13. rp7 clamp lower margin
14. rp7 clamped count totals both fields
15. rp7 score milli mirrors sample milli
16. rp7 window count never exceeds three
17. rp7 event total accumulates
18. rp7 peak falls after high evicted

覆盖边界：窗口未满 1 条、未满 2 条；满 3 条后挤掉最旧、峰值可降；reset() 归零；上下界 clamp 与逐字段钳制计数。

## 五、基准复算表（含窗口逐次演化）

复算口径：Python 内置 `round`（银行家舍入，ties 取偶数），与 Kotlin 侧自实现 `roundEven` 同口径。表内元组为 `(sampleMilli, avgMilli, peakMilli, windowCount)`，窗口列为该次 Push 后保留的样本序列。

### A 包 shelfabacus10

序列一：

| 入参 (bead, gap) | 窗口演化 | 复算结果 | 权威基准 | 比对 |
| --- | --- | --- | --- | --- |
| (24, 10) | [10000] | (10000, 10000, 10000, 1) | (10000, 10000, 10000, 1) | 命中 |
| (12, 5) | [10000, 5000] | (5000, 7500, 10000, 2) | (5000, 7500, 10000, 2) | 命中 |
| (0, 0) | [10000, 5000, 0] | (0, 5000, 10000, 3) | (0, 5000, 10000, 3) | 命中 |
| (18, 8) | [5000, 0, 7650] | (7650, 4217, 7650, 3) | (7650, 4217, 7650, 3) | 命中 |

序列二：

| 入参 (bead, gap) | 窗口演化 | 复算结果 | 权威基准 | 比对 |
| --- | --- | --- | --- | --- |
| (6, 2) | [2350] | (2350, 2350, 2350, 1) | (2350, 2350, 2350, 1) | 命中 |
| (12, 4) | [2350, 4700] | (4700, 3525, 4700, 2) | (4700, 3525, 4700, 2) | 命中 |

### B 包 inkchromeoxide7

序列一：

| 入参 (chrome, slip) | 窗口演化 | 复算结果 | 权威基准 | 比对 |
| --- | --- | --- | --- | --- |
| (10, 6) | [10000] | (10000, 10000, 10000, 1) | (10000, 10000, 10000, 1) | 命中 |
| (5, 3) | [10000, 5000] | (5000, 7500, 10000, 2) | (5000, 7500, 10000, 2) | 命中 |
| (3, 1) | [10000, 5000, 2733] | (2733, 5911, 10000, 3) | (2733, 5911, 10000, 3) | 命中 |
| (8, 6) | [5000, 2733, 8400] | (8400, 5378, 8400, 3) | (8400, 5378, 8400, 3) | 命中 |

序列二：

| 入参 (chrome, slip) | 窗口演化 | 复算结果 | 权威基准 | 比对 |
| --- | --- | --- | --- | --- |
| (2, 1) | [1933] | (1933, 1933, 1933, 1) | (1933, 1933, 1933, 1) | 命中 |
| (9, 4) | [1933, 8533] | (8533, 5233, 8533, 2) | (8533, 5233, 8533, 2) | 命中 |

### C 包 readingpinax7

序列一：

| 入参 (slips, margin) | 窗口演化 | 复算结果 | 权威基准 | 比对 |
| --- | --- | --- | --- | --- |
| (36, 14) | [10000] | (10000, 10000, 10000, 1) | (10000, 10000, 10000, 1) | 命中 |
| (18, 7) | [10000, 5000] | (5000, 7500, 10000, 2) | (5000, 7500, 10000, 2) | 命中 |
| (9, 3) | [10000, 5000, 2375] | (2375, 5792, 10000, 3) | (2375, 5792, 10000, 3) | 命中 |
| (27, 11) | [5000, 2375, 7625] | (7625, 5000, 7625, 3) | (7625, 5000, 7625, 3) | 命中 |

序列二：

| 入参 (slips, margin) | 窗口演化 | 复算结果 | 权威基准 | 比对 |
| --- | --- | --- | --- | --- |
| (4, 1) | [972] | (972, 972, 972, 1) | (972, 972, 972, 1) | 命中 |
| (30, 12) | [972, 8417] | (8417, 4694, 8417, 2) | (8417, 4694, 8417, 2) | 命中 |

16 个基准点全部命中，无差异。

## 六、窗口挤占与取整口径

- 挤占顺序：新样本追加到队尾；窗口达到 3 条后，下一条 Push 先 `removeAt(0)` 挤掉最旧样本，再纳入新样本。被挤出的样本不再参与均值与峰值计算。
- 峰值回落：peakMilli 只在当前窗口内取最大；高样本被挤出后，峰值按剩余样本重算，允许下降（见 A/B/C 序列一第 4 条与各包 `peak falls after high evicted` 用例）。
- 未满窗口：count 按实际条数递增；均值按实际条数计算，不补零、不按满 3 条摊薄。
- 取整：sampleMilli 与 avgMilli 都走同一套 `roundEven`——小数部分小于 0.5 向下，大于 0.5 向上，恰为 0.5 时取偶数（银行家舍入），与 Python `round` 一致。基准中唯一的 .5  tie 出现在 C 包序列二均值：(972 + 8417) / 2 = 4694.5，取偶数 4694。
- 求和防溢出：窗口均值求和先累加为 Long，再转 Double 做除法；样本量最大 3 条，实际不会溢出，但类型转换按显式规则书写。

## 七、与模板差异

模板 `shelfmeniscus5` 是双 flag 乘积判定状态机（Fit / Widen / Raise / Reset 事件，broad / steep 派生标记，拒绝路径与幂等计数）；本单三包按滑动窗口机制重做，差异如下：

- 状态字段：模板存 span / rise 与两个布尔 flag；本单存两个输入字段加 sampleMilli / avgMilli / peakMilli / windowCount 四个窗口度量，无派生布尔 flag。
- 事件族：模板 Fit 可拒绝负入参；本单无拒绝路径，越界一律 clamp 到域内并累加分项钳制计数。事件简化为 Push / Reset。
- 统计口径：模板 Stats 为 eventTotal / rejectedCount / clampedCount / broadCount / steepCount / idempotentCount / successCount；本单 Stats 为 eventTotal / successCount / clampedCount / 两个 `<字段>ClampCount` / resetCount，无拒绝、无幂等、无 flag 计数。
- 快照键：模板为 span / rise / broad / steep / scorePermille；本单为 sampleMilli / avgMilli / peakMilli / windowCount / scoreMilli，scoreMilli 镜像当前样本。
- 常量书写：类体常量一律 `private val`（本单无类体 `const val`），与上一批类体 const val 导致的编译错误口径对齐。
- 结构沿用：包内 Model / Event sealed / Stats data class / Host 四件分工、注释语气、companion object 仅放 `val Empty`、中文 doc 注释风格均照模板保留。

## 八、遗留风险

- 未本地编译：按约束未跑 gradlew / gradle / javac / kotlinc，编译红绿与单测结果待云端 CI 验证。
- 舍入口径依赖自实现 `roundEven`；若后续维护者换成 Kotlin 默认 `roundToLong`（ties 远离零），C 包序列二均值 4694.5 会变为 4695，基准需同步修订。
- 窗口容量 `WINDOW_SIZE = 3` 为类体 private val；若规格改为其它容量，窗口挤占用例与基准序列需一并更新。
- 钳制计数仅在入参与钳制结果不等时累加；入参本就在域内时不计数，边界等值不重复累加。
- Host 未做并发保护，假定事件投递为单线程顺序调用；多线程并发 Push 需外层加锁。
- 快照 `Map<String, Int>` 为只读暴露，但 Map 本身由 `mapOf` 构造，外部不可变；Model 字段全 val，无可变内部泄露。

域: 纯 JVM core/host 滑动窗口状态机（Kotlin，无 android/androidx/java.io/java.nio 依赖）
未验证: 未本地编译（禁本地编译，红绿等 CI）
state: 待验
RECEIPT: 12 文件 + 1 报告

DUP: 三包与既有 host 包无复用；未保留旧格式兼容层。
CI: 云端 CI 绿红待回填；本单未本地编译，禁 gradlew/gradle/javac/kotlinc。
OUT: 9 生产件（Model/Host/Stats ×3）+ 3 测试件 + 本批单（合计 12 代码文件）。
