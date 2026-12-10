# 写码 W633 批单：shelfabacus18 / inkchromeoxide14 / readingpinax14

- 批次：三包各出 Model / Host / Stats / Test 四件，共 12 个新文件，另加本报告 1 份。
- 形态：纯 JVM 的 core/host 状态机包，Kotlin；未本地编译，红绿以云端 CI 为准。
- 机制：单调递增长段检测——维护最多 5 条样本的窗口（放原始字段值），每步扫窗口求最长严格递增连续段长度 runLen（至少 1），scoreMilli = runLen * 2000；Reset 清窗口。

## 一、判据全文

### 1.1 公共口径

- 纯 JVM：禁 android / androidx / java.io / java.nio；禁系统时钟、Random、println。
- 三包互不 import，也不 import 其它 host 包。
- Stats 为 data class，不手写 copy / equals / hashCode / toString。
- companion object 只放 `val Empty`；类体内禁止 `const val`，成员常量一律 `private val`；顶层常量用 `private const val`。
- Double 字面量带小数点；when 多语句加花括号；Int/Long 显式转换；不用 StringBuilder(Char)、不用 IntRange.end；minByOrNull 的 lambda 不返回 Pair。
- 越界输入 clamp 到域内并累加 `<字段>ClampCount`，用 clamp 后的值入窗。
- 每包 18 条 @Test，共 54 条；测试类名与 Host 逐字对应；断言真实期望值，禁占位断言、禁 @Ignore；非基准用例期望值由 python3 按公式复算。
- 禁 git、禁 gradlew/gradle/javac/kotlinc、禁全仓 grep/glob/整树扫描。

### 1.2 三包字段与快照键

| 包 | 主类前缀 | 字段 | 域 | 钳制计数字段 | 快照键 |
| --- | --- | --- | --- | --- | --- |
| shelfabacus18 | BeadMonotonic | bead | [0, 24] | beadClampCount | lastValue、runLen、windowCount、scoreMilli |
| inkchromeoxide14 | ChromeMonotonic | chalk | [0, 9] | chalkClampCount | lastValue、runLen、windowCount、scoreMilli |
| readingpinax14 | SlipMonotonic | slips | [0, 36] | slipsClampCount | lastValue、runLen、windowCount、scoreMilli |

### 1.3 权威基准（测试逐条命中）

- A 包 [4,8,12,6,14,20] → (1,2000,1) (2,4000,2) (3,6000,3) (3,6000,4) (3,6000,5) (3,6000,5)
- B 包 [2,4,6,3,7,9] → (1,2000,1) (2,4000,2) (3,6000,3) (3,6000,4) (3,6000,5) (3,6000,5)
- C 包 [6,12,18,9,21,30] → (1,2000,1) (2,4000,2) (3,6000,3) (3,6000,4) (3,6000,5) (3,6000,5)

三元组口径：(runLen, scoreMilli, windowCount)。

## 二、四闸输出

自检脚本：`/tmp/w633_check.py`，接收 12 个显式路径，不做 glob。本次运行原文如下：

```
forbidden_import: 0
forbidden_body_token: 0
cross_host_import: 0
app_pkg_import: 0
ignore_total: 0
placeholder_assertions: 0
test_total: 54
package_tests: inkchromeoxide14=18, readingpinax14=18, shelfabacus18=18
test_class_match: 3/3
handwritten_override: 0
minByOrNull_pair: 0
Reset_paren: 0
class_body_const_val: 0
GATE: PASS（四闸全过）
```

四闸分组：

- 闸一 纯 JVM 禁入：forbidden_import、forbidden_body_token、class_body_const_val 全 0。
- 闸二 跨包隔离：cross_host_import、app_pkg_import 全 0。
- 闸三 测试质量：ignore_total 0、placeholder_assertions 0、test_total 54、每包 18、test_class_match 3/3。
- 闸四 代码规范：handwritten_override 0、minByOrNull_pair 0、Reset_paren 0。

## 三、五层查重

1. 目录名层：新目录 shelfabacus18、inkchromeoxide14、readingpinax14 在既有 host 目录清单中不存在，无目录重名。
2. 包名层：包名与目录同名，三包各自独立，未挂载到既有包路径下。
3. 主类名层：BeadMonotonicHost / BeadMonotonicModel / BeadMonotonicStats，ChromeMonotonic*，SlipMonotonic*；前缀互不相同，三包之间无类名冲突。
4. 事件类名层：BeadMonotonicEvent、ChromeMonotonicEvent、SlipMonotonicEvent，sealed 封闭，Push / Reset 分支不跨包引用。
5. 快照键与统计字段层：快照四键 lastValue / runLen / windowCount / scoreMilli 三包一致；钳制计数分别为 beadClampCount / chalkClampCount / slipsClampCount，统计基字段 eventTotal / idempotentCount / successCount 同名同义、各包自洽。

## 四、54 条测试清单

### 4.1 shelfabacus18 — BeadMonotonicHostTest（18 条）

1. ab18 empty state baseline and keys
2. ab18 single sample runLen one
3. ab18 two rising runLen two
4. ab18 three rising runLen three
5. ab18 baseline sequence per step
6. ab18 fall back runLen one
7. ab18 window caps at five
8. ab18 runLen bounded by window five
9. ab18 clamp upper bound
10. ab18 clamp lower bound
11. ab18 clamped value enters window
12. ab18 equal values not strict
13. ab18 reset clears window
14. ab18 reset on empty idempotent
15. ab18 reset then push fresh
16. ab18 invariant event total equals breakdown
17. ab18 sliding drop oldest
18. ab18 multi event final snapshot

### 4.2 inkchromeoxide14 — ChromeMonotonicHostTest（18 条）

1. co14 empty state baseline and keys
2. co14 single sample runLen one
3. co14 two rising runLen two
4. co14 three rising runLen three
5. co14 baseline sequence per step
6. co14 fall back runLen one
7. co14 window caps at five
8. co14 runLen bounded by window five
9. co14 clamp upper bound
10. co14 clamp lower bound
11. co14 clamped value enters window
12. co14 equal values not strict
13. co14 reset clears window
14. co14 reset on empty idempotent
15. co14 reset then push fresh
16. co14 invariant event total equals breakdown
17. co14 sliding drop oldest
18. co14 multi event final snapshot

### 4.3 readingpinax14 — SlipMonotonicHostTest（18 条）

1. rp14 empty state baseline and keys
2. rp14 single sample runLen one
3. rp14 two rising runLen two
4. rp14 three rising runLen three
5. rp14 baseline sequence per step
6. rp14 fall back runLen one
7. rp14 window caps at five
8. rp14 runLen bounded by window five
9. rp14 clamp upper bound
10. rp14 clamp lower bound
11. rp14 clamped value enters window
12. rp14 equal values not strict
13. rp14 reset clears window
14. rp14 reset on empty idempotent
15. rp14 reset then push fresh
16. rp14 invariant event total equals breakdown
17. rp14 sliding drop oldest
18. rp14 multi event final snapshot

覆盖维度：单样本 runLen=1、两次递增=2、三次递增=3、回落断段回 1、窗口上限 5、runLen 受窗口长度约束、上下界钳制、钳制值入窗、等值非严格、Reset 清窗、空态 Reset 幂等、Reset 后新窗、事件总数不变式、滑窗挤出最旧、多事件终态。

## 五、基准复算表（含窗口与 runLen 演化）

复算脚本口径：窗口最多 5 条；新样本入窗后若超长剔除最旧；相邻样本严格 `>` 才续段，否则断段重计 1；best 为窗口内最长段；scoreMilli = best * 2000。

### 5.1 A 包 shelfabacus18，序列 [4, 8, 12, 6, 14, 20]

| 步 | 入窗值 | 当前窗口 | runLen | scoreMilli | windowCount |
| --- | --- | --- | --- | --- | --- |
| 1 | 4 | [4] | 1 | 2000 | 1 |
| 2 | 8 | [4, 8] | 2 | 4000 | 2 |
| 3 | 12 | [4, 8, 12] | 3 | 6000 | 3 |
| 4 | 6 | [4, 8, 12, 6] | 3 | 6000 | 4 |
| 5 | 14 | [4, 8, 12, 6, 14] | 3 | 6000 | 5 |
| 6 | 20 | [8, 12, 6, 14, 20] | 3 | 6000 | 5 |

第 4 步回落：12>6 断段，前段 4<8<12 长 3，6 单段长 1，best 3。第 6 步滑窗挤出 4：8<12 长 2，6<14<20 长 3，best 3。

### 5.2 B 包 inkchromeoxide14，序列 [2, 4, 6, 3, 7, 9]

| 步 | 入窗值 | 当前窗口 | runLen | scoreMilli | windowCount |
| --- | --- | --- | --- | --- | --- |
| 1 | 2 | [2] | 1 | 2000 | 1 |
| 2 | 4 | [2, 4] | 2 | 4000 | 2 |
| 3 | 6 | [2, 4, 6] | 3 | 6000 | 3 |
| 4 | 3 | [2, 4, 6, 3] | 3 | 6000 | 4 |
| 5 | 7 | [2, 4, 6, 3, 7] | 3 | 6000 | 5 |
| 6 | 9 | [4, 6, 3, 7, 9] | 3 | 6000 | 5 |

第 4 步 6>3 断段；第 6 步挤出 2：4<6 长 2，3<7<9 长 3，best 3。

### 5.3 C 包 readingpinax14，序列 [6, 12, 18, 9, 21, 30]

| 步 | 入窗值 | 当前窗口 | runLen | scoreMilli | windowCount |
| --- | --- | --- | --- | --- | --- |
| 1 | 6 | [6] | 1 | 2000 | 1 |
| 2 | 12 | [6, 12] | 2 | 4000 | 2 |
| 3 | 18 | [6, 12, 18] | 3 | 6000 | 3 |
| 4 | 9 | [6, 12, 18, 9] | 3 | 6000 | 4 |
| 5 | 21 | [6, 12, 18, 9, 21] | 3 | 6000 | 5 |
| 6 | 30 | [12, 18, 9, 21, 30] | 3 | 6000 | 5 |

第 4 步 18>9 断段；第 6 步挤出 6：12<18 长 2，9<21<30 长 3，best 3。

### 5.4 非基准用例复算摘录（python3 按同一公式）

| 包 | 序列 | 终窗 | runLen | scoreMilli | windowCount |
| --- | --- | --- | --- | --- | --- |
| A | [1,2,3,4,5,0] | [2,3,4,5,0] | 4 | 8000 | 5 |
| A | [3,7,11,5,9] | [3,7,11,5,9] | 3 | 6000 | 5 |
| A | [-10,1,2,3,4] | [0,1,2,3,4] | 5 | 10000 | 5 |
| B | [1,3,5,7,9,2] | [3,5,7,9,2] | 4 | 8000 | 5 |
| B | [2,5,8,3,6] | [2,5,8,3,6] | 3 | 6000 | 5 |
| B | [-1,1,2,3,4] | [0,1,2,3,4] | 5 | 10000 | 5 |
| C | [6,12,18,24,30,3] | [12,18,24,30,3] | 4 | 8000 | 5 |
| C | [9,18,27,12,21] | [9,18,27,12,21] | 3 | 6000 | 5 |
| C | [-3,6,12,18,24] | [0,6,12,18,24] | 5 | 10000 | 5 |

## 六、严格递增与窗口上限口径

- 严格递增：相邻样本必须满足 `right > left`；`right == left` 断段，`right < left` 断段。等值不续段。
- 连续段：只在相邻位置比较，不回溯非相邻元素；一段断开后从当前位置重新计 1。
- 空窗口：runLen 口径至少 1；空态 Model 默认 runLen=1、scoreMilli=2000、windowCount=0、lastValue=0。
- 窗口上限：最多保留 5 条样本；第 6 条入窗时剔除最旧一条，windowCount 恒不超过 5。
- 滑窗比较：被挤出的样本不再参与后续 runLen 计算；窗口内最长段只在当前 5 条内求。
- 钳制口径：原始值先 coerceIn 到域内；仅当钳制结果与原值不同才累加钳制计数；入窗与后续比较一律使用钳制后的值。
- 得分口径：scoreMilli 为 Int，runLen * 2000，不做浮点归一化；本批不产出 Double 评分字段。

## 七、与模板差异

- 模板 shelfmeniscus5 是 span / rise 双字段乘积与交叉相乘 flag；本批是单字段滑动窗口的单调段长度，无乘积 flag。
- 模板事件为 Fit / Widen / Raise / Reset；本批事件为 Push（推入样本）/ Reset（清窗），无增量事件。
- 模板统计含 rejectedCount、broadCount、steepCount；本批无拒绝路径（越界一律钳制接受），统计为 eventTotal、`<字段>ClampCount`、idempotentCount、successCount。
- 模板评分是 Double score() 与整型 scorePermille；本批评分是整型 scoreMilli = runLen * 2000，无 Double 评分、无 permille 换算。
- 模板快照键 span / rise / broad / steep / scorePermille；本批快照键 lastValue / runLen / windowCount / scoreMilli。
- 结构沿用模板：Model 全 val 不可变、sealed Event 封闭分发、Stats 独立 data class 就地 var 累加、Host 内私有处理函数、companion 仅 Empty、顶层 private const 常量。

## 八、遗留风险

- 未本地编译：按约束禁跑 gradle / kotlinc，编译红绿与单测结果待云端 CI 回填；本批状态留「待验」。
- 内存态：窗口仅存于 Host 实例，无持久化；进程重建或 Reset 后历史样本不可恢复。
- 单线程假设：Host 内部 window 为可变列表，未加并发锁；按单线程顺序投递事件使用，多线程并发投递需要外层串行化。
- 断段粒度：只认相邻严格递增；平台型缓升、先平后升等形态不会被合并成一段。
- 滑窗损失：样本超过 5 后最旧样本被挤出，长程趋势不再反映在 runLen 上；如需长程单调指标需另立窗口策略。
- 钳制边界：超出上界/下界一律贴边，贴边值之间等值比较会断段；与「越界拒绝」类口径不同，接用时注意语义。

域: core/host 纯 JVM 单调段状态机（shelfabacus18 / inkchromeoxide14 / readingpinax14）
未验证: 未本地编译（禁本地编译，红绿等 CI）
state: 待验
RECEIPT: 12 文件 + 1 报告

DUP: 三包与既有 host 包无复用；未保留旧格式兼容层。
CI: 云端 CI 绿红待回填；本单未本地编译，禁 gradlew/gradle/javac/kotlinc。
OUT: 9 生产件（Model/Host/Stats ×3）+ 3 测试件 + 本批单（合计 12 代码文件）。
