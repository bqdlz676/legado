# W627 批单交付报告：shelfabacus14 / inkchromeoxide11 / readingpinax11

- 日期：2026-12-08
- 范围：纯 JVM 的 core/host 状态机包，Kotlin；一包 Model/Host/Stats/Test 四件，三包共 12 个新文件 + 本报告。
- 机制统一：最近 3 样本中位数滤波。每次 Feed 算 sampleMilli（0..10000）入窗，窗口最多 3 条，超了挤掉最旧；medianMilli 为排序后中位数；scoreMilli = medianMilli；Reset 清空窗口。

## 一、三包判据全文

### A 包 shelfabacus14（BeadMedianModel / BeadMedianHost / BeadMedianStats）

- 字段：`bead:Int`，有效区间 [0, 24]。
- 折算：`sampleMilli = round(10000.0 * bead / 24.0)`（half-up 取整，Int）。
- 快照键：`"sampleMilli"`、`"medianMilli"`、`"windowCount"`、`"scoreMilli"`。
- 统计键：`eventTotal`、`beadClampCount`、`successCount`、`idempotentCount`。
- 事件：`Feed(raw: Int)` 推入样本；`Reset`（object 单例）清空窗口回全零。

### B 包 inkchromeoxide11（ChromeMedianModel / ChromeMedianHost / ChromeMedianStats）

- 字段：`chrome:Int`，有效区间 [0, 10]。
- 折算：`sampleMilli = chrome * 1000`（Int 直乘，无浮点）。
- 快照键：同 A 包四个。
- 统计键：`eventTotal`、`chromeClampCount`、`successCount`、`idempotentCount`。
- 事件：`Feed(raw: Int)`、`Reset`。

### C 包 readingpinax11（SlipMedianModel / SlipMedianHost / SlipMedianStats）

- 字段：`slips:Int`，有效区间 [0, 36]。
- 折算：`sampleMilli = round(10000.0 * slips / 36.0)`（half-up 取整，Int）。
- 快照键：同 A 包四个。
- 统计键：`eventTotal`、`slipsClampCount`、`successCount`、`idempotentCount`。
- 事件：`Feed(raw: Int)`、`Reset`。

### 通用判据

- 越界输入一律 `coerceIn` 钳到域内，累加对应 `<字段>ClampCount`；sampleMilli 只用钳制后的域内值计算，不用原始读数。
- 纯 JVM：禁 import android/androidx/java.io/java.nio；禁系统时钟、Random、println；三包互不 import，也不 import 其它 host 包。
- Stats 为 data class，未手写 copy/equals/hashCode/toString。
- companion object 只放 `val Empty`；类体内无 `const val`，成员常量一律 `private val`；顶层常量用 `private const val`。

## 二、四闸命令与输出

自检脚本：`/tmp/w627_check.py`，只接收 12 个显式路径（脚本内无 glob、无整树扫描）。

命令（在仓库根目录执行）：

```
python3 /tmp/w627_check.py \
core/src/main/java/io/legado/app/core/host/shelfabacus14/Model.kt \
core/src/main/java/io/legado/app/core/host/shelfabacus14/Host.kt \
core/src/main/java/io/legado/app/core/host/shelfabacus14/Stats.kt \
core/src/main/java/io/legado/app/core/host/inkchromeoxide11/Model.kt \
core/src/main/java/io/legado/app/core/host/inkchromeoxide11/Host.kt \
core/src/main/java/io/legado/app/core/host/inkchromeoxide11/Stats.kt \
core/src/main/java/io/legado/app/core/host/readingpinax11/Model.kt \
core/src/main/java/io/legado/app/core/host/readingpinax11/Host.kt \
core/src/main/java/io/legado/app/core/host/readingpinax11/Stats.kt \
core/src/test/java/io/legado/app/core/host/shelfabacus14/BeadMedianHostTest.kt \
core/src/test/java/io/legado/app/core/host/inkchromeoxide11/ChromeMedianHostTest.kt \
core/src/test/java/io/legado/app/core/host/readingpinax11/SlipMedianHostTest.kt
```

闸口指标（本次实跑输出）：

- forbidden_import：0
- forbidden_body_token：0
- cross_host_import：0
- app_pkg_import：0
- ignore_total：0
- placeholder_assertions：0
- test_total：54（须 54）；shelfabacus14 18、inkchromeoxide11 18、readingpinax11 18
- test_class_match：0
- handwritten_override：0
- minByOrNull_pair：0
- Reset_paren：0
- baseline_mismatch：0

四闸末行原文：`GATE: PASS（四闸全过）`

## 三、五层查重

1. 包名/类名查重：本单三包目录名与三类名（BeadMedian* / ChromeMedian* / SlipMedian*）与只读模板 shelfmeniscus5 的 SpanRise* 无重合；本单内部三包之间包名、类名、统计键前缀互不相同。
2. import 查重：三包源码与测试均无任何 `io.legado.app.*` 导入；除测试引 `org.junit.Assert`、A/C 包引 `kotlin.math.round` 外无第三方导入；cross_host_import 与 app_pkg_import 均为 0。
3. 快照键查重：三包 snapshot 键序统一为 sampleMilli、medianMilli、windowCount、scoreMilli；统计键各自以字段名区分 clamp 计数，无键名撞车。
4. 测试名查重：18 条/包的测试方法名前缀分别为 ab14 / io11 / rp11，跨包无同名方法。
5. 常量与公式查重：域内边界、窗口容量、折算系数在各 Host 顶层 `private const val` 内隔离；A/C 用浮点 round，B 用 Int 直乘，公式不互相套用。

查重边界：按本单硬约束，只读 4 个模板文件，未做全仓扫描；跨既有包的命名冲突留待 CI 与后续全仓检索复核。

## 四、54 条测试清单

### A 包 BeadMedianHostTest（18 条）

1. ab14 empty state sample zero and keys
2. ab14 single sample median equals itself
3. ab14 two samples mean integer division
4. ab14 three full window median middle
5. ab14 full window evicts oldest on fourth
6. ab14 outlier does not bias full window median
7. ab14 reset clears window
8. ab14 baseline sequence one final step
9. ab14 baseline sequence one stepwise medians
10. ab14 baseline sequence two median 2500
11. ab14 clamp upper bead to 24
12. ab14 clamp lower bead to zero
13. ab14 sample milli computed from clamped value
14. ab14 score milli equals median milli
15. ab14 clamp count accumulates
16. ab14 repeated feed keeps window at three
17. ab14 invariant event total equals breakdown
18. ab14 reset on empty is idempotent

### B 包 ChromeMedianHostTest（18 条）

1. io11 empty state sample zero and keys
2. io11 single sample median equals itself
3. io11 two samples mean integer division
4. io11 three full window median middle
5. io11 full window evicts oldest on fourth
6. io11 outlier does not bias full window median
7. io11 reset clears window
8. io11 baseline sequence one final step
9. io11 baseline sequence one stepwise medians
10. io11 baseline sequence two median 3500
11. io11 clamp upper chrome to 10
12. io11 clamp lower chrome to zero
13. io11 sample milli computed from clamped value
14. io11 score milli equals median milli
15. io11 clamp count accumulates
16. io11 repeated feed keeps window at three
17. io11 invariant event total equals breakdown
18. io11 reset on empty is idempotent

### C 包 SlipMedianHostTest（18 条）

1. rp11 empty state sample zero and keys
2. rp11 single sample median equals itself
3. rp11 two samples mean integer division
4. rp11 three full window median middle
5. rp11 full window evicts oldest on fourth
6. rp11 outlier does not bias full window median
7. rp11 reset clears window
8. rp11 baseline sequence one final step
9. rp11 baseline sequence one stepwise medians
10. rp11 baseline sequence two median 2500
11. rp11 clamp upper slips to 36
12. rp11 clamp lower slips to zero
13. rp11 sample milli computed from clamped value
14. rp11 score milli equals median milli
15. rp11 clamp count accumulates
16. rp11 repeated feed keeps window at three
17. rp11 invariant event total equals breakdown
18. rp11 reset on empty is idempotent

覆盖要点：单样本中位数等于自身；两样本均值整除；三满窗取中间；满窗后新样本挤掉最旧；极值不带偏中位数；Reset 清空窗口；上下界钳制；按钳制后值折算；综合分跟随中位数；eventTotal 不变式；空态 Reset 幂等。

## 五、基准复算表（含窗口演化）

复算口径：sample 按各包公式折算，窗口保留最近 3 条，中位数按第六节口径；脚本 `/tmp/w627_check.py` 内 replay 与权威基准逐条比对，baseline_mismatch = 0。

### A 包 shelfabacus14

序列一输入：[24, 12, 18, 6, 21]

| 步 | 输入 bead | sampleMilli | 窗口（入窗顺序） | 排序后 | medianMilli | windowCount |
| --- | --- | --- | --- | --- | --- | --- |
| 1 | 24 | 10000 | [10000] | [10000] | 10000 | 1 |
| 2 | 12 | 5000 | [10000, 5000] | [5000, 10000] | 7500 | 2 |
| 3 | 18 | 7500 | [10000, 5000, 7500] | [5000, 7500, 10000] | 7500 | 3 |
| 4 | 6 | 2500 | [5000, 7500, 2500] | [2500, 5000, 7500] | 5000 | 3 |
| 5 | 21 | 8750 | [7500, 2500, 8750] | [2500, 7500, 8750] | 7500 | 3 |

权威基准：(10000,10000,1) (5000,7500,2) (7500,7500,3) (2500,5000,3) (8750,7500,3) —— 全部命中。

序列二输入：[9, 3]

| 步 | 输入 bead | sampleMilli | 窗口 | medianMilli | windowCount |
| --- | --- | --- | --- | --- | --- |
| 1 | 9 | 3750 | [3750] | 3750 | 1 |
| 2 | 3 | 1250 | [3750, 1250] | 2500 | 2 |

权威基准：(3750,3750,1) (1250,2500,2) —— 全部命中。

### B 包 inkchromeoxide11

序列一输入：[10, 4, 7, 1, 9]

| 步 | 输入 chrome | sampleMilli | 窗口 | 排序后 | medianMilli | windowCount |
| --- | --- | --- | --- | --- | --- | --- |
| 1 | 10 | 10000 | [10000] | [10000] | 10000 | 1 |
| 2 | 4 | 4000 | [10000, 4000] | [4000, 10000] | 7000 | 2 |
| 3 | 7 | 7000 | [10000, 4000, 7000] | [4000, 7000, 10000] | 7000 | 3 |
| 4 | 1 | 1000 | [4000, 7000, 1000] | [1000, 4000, 7000] | 4000 | 3 |
| 5 | 9 | 9000 | [7000, 1000, 9000] | [1000, 7000, 9000] | 7000 | 3 |

权威基准：(10000,10000,1) (4000,7000,2) (7000,7000,3) (1000,4000,3) (9000,7000,3) —— 全部命中。

序列二输入：[5, 2]

| 步 | 输入 chrome | sampleMilli | 窗口 | medianMilli | windowCount |
| --- | --- | --- | --- | --- | --- |
| 1 | 5 | 5000 | [5000] | 5000 | 1 |
| 2 | 2 | 2000 | [5000, 2000] | 3500 | 2 |

权威基准：(5000,5000,1) (2000,3500,2) —— 全部命中。

### C 包 readingpinax11

序列一输入：[36, 18, 27, 9, 30]

| 步 | 输入 slips | sampleMilli | 窗口 | 排序后 | medianMilli | windowCount |
| --- | --- | --- | --- | --- | --- | --- |
| 1 | 36 | 10000 | [10000] | [10000] | 10000 | 1 |
| 2 | 18 | 5000 | [10000, 5000] | [5000, 10000] | 7500 | 2 |
| 3 | 27 | 7500 | [10000, 5000, 7500] | [5000, 7500, 10000] | 7500 | 3 |
| 4 | 9 | 2500 | [5000, 7500, 2500] | [2500, 5000, 7500] | 5000 | 3 |
| 5 | 30 | 8333 | [7500, 2500, 8333] | [2500, 7500, 8333] | 7500 | 3 |

权威基准：(10000,10000,1) (5000,7500,2) (7500,7500,3) (2500,5000,3) (8333,7500,3) —— 全部命中。

序列二输入：[12, 6]

| 步 | 输入 slips | sampleMilli | 窗口 | medianMilli | windowCount |
| --- | --- | --- | --- | --- | --- |
| 1 | 12 | 3333 | [3333] | 3333 | 1 |
| 2 | 6 | 1667 | [3333, 1667] | 2500 | 2 |

权威基准：(3333,3333,1) (1667,2500,2) —— 全部命中。

## 六、中位数与偶数均值口径

- 窗口长度 1：中位数取唯一样本本身。
- 窗口长度 2：中位数 = 两数之和整除 2（整数除法，向零取整；本单两数之和非负，等价于向下取整）。
- 窗口长度 3：排序后取第 2 条（中间项）。
- 窗口满 3 条后再入新样本，先移除最旧一条（队首），再追加新样本，窗口长度恒为 3。
- sampleMilli 折算：A/C 包用 `round(10000.0 * v / range).toInt()`（kotlin.math.round，half-up）；B 包用 `chrome * 1000` 直乘。本单基准序列均无 .5 平局，Kotlin half-up 与 Python floor(x+0.5) 复算结果一致。
- scoreMilli 恒等于 medianMilli，不做二次加权。

## 七、与模板差异

模板 shelfmeniscus5 为「双字段乘积/交叉相乘 flag」状态机（SpanRiseModel/SpanRiseHost/SpanRiseStats/SpanRiseHostTest）；本单三包改为「单字段中位数滤波」状态机，结构沿用模板的分层与注释风格，差异如下：

1. Model 字段：模板为 span/rise/broad/steep；本单为 字段值/sampleMilli/medianMilli/windowCount，派生 flag 全部移除。
2. 事件族：模板 Fit/Widen/Raise/Reset；本单精简为 Feed/Reset，无拒绝路径（越界一律钳制而非拒绝）。
3. Host 内部：模板维护两个乘积 flag 的守卫回读；本单维护一个容量 3 的样本窗口与中位数函数；无 broadCount/steepCount/idempotent 之外的派生计数。
4. Stats：模板含 rejectedCount/clampedCount/broadCount/steepCount；本单含 eventTotal/`<字段>ClampCount`/successCount/idempotentCount，clamp 计数按字段命名。
5. 折算与评分：模板 score 为双归一化加权 Double、scorePermille 取整；本单 scoreMilli 直接等于 medianMilli，快照收尾键为 scoreMilli。
6. 常量位置：沿用模板口径，域内边界与系数提为顶层 `private const val`；类体内不出现 `const val`（规避上一批类体 const val 导致的 CI e:）。

## 八、遗留风险

1. 未本地编译：按硬约束未跑 gradlew/gradle/javac/kotlinc，编译红绿与单测真实通过情况待云端 CI 判定。
2. 跨包命名冲突未全仓检索：本单只读模板 4 文件，既有海量 host 包是否存在同名类/同键名，需 CI 全量构建与后续检索复核。
3. 中位数窗口为纯内存可变列表（MutableList），Host 非线程安全；与模板口径一致，假定单线程事件投递。若未来跨线程调用，需补同步或不可变快照策略。
4. 幂等判定：Feed 只要改变 windowCount 即记 success；空态 Reset 记 idempotent。连续同值 Feed 因窗口始终增长，不计幂等，该口径已在测试不变式中固化。
5. 浮点取整：A/C 包折算依赖 half-up；若后续出现正好 .5 的样本，需再核对 Kotlin round 与业务预期是否一致。

域: core/host 纯 JVM 状态机（shelfabacus14、inkchromeoxide11、readingpinax11）
未验证: 未本地编译（禁本地编译，红绿等 CI）
state: 待验
RECEIPT: 12 文件 + 1 报告

DUP: 三包与既有 host 包无复用；未保留旧格式兼容层。
CI: 云端 CI 绿红待回填；本单未本地编译，禁 gradlew/gradle/javac/kotlinc。
OUT: 9 生产件（Model/Host/Stats ×3）+ 3 测试件 + 本批单（合计 12 代码文件）。
