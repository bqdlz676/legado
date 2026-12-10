# 写码 W623 批单：shelfabacus12 / inkchromeoxide9 / readingpinax9 三阶段闸门状态机

- 批次：W623
- 日期：2026-12-08
- 范围：core/host 下三包，每包 Model / Host / Stats / Test 四件，共 12 个新文件；纯 JVM Kotlin，未本地编译。
- 统一机制：三阶段闸门。每次 push 用字段值乘系数得 v（0..10000）；若 `v >= gates[stage]` 则 stage+1；若 stage 到 3 则 `completedCount+1` 且 stage=0（算一次贯通）。`scoreMilli = 1000 * stage + v / 10`（Int 整除）。`reset()` 把 stage、completedCount 归零。

## 一、三包判据全文

### A 包 shelfabacus12（SpanGateStageModel / SpanGateStageHost / SpanGateStageStats）

- 路径：`core/src/main/java/io/legado/app/core/host/shelfabacus12/{Model.kt, Host.kt, Stats.kt}`；测试 `core/src/test/java/io/legado/app/core/host/shelfabacus12/SpanGateStageHostTest.kt`。
- 字段：`span: Int`，有效区间 [0, 20]。
- 换算：`v = span * 500`。
- 闸门阈值：`gates = [2500, 5000, 7500]`，分别对应 stage 0 / 1 / 2。
- 快照键：`lastValueMilli`、`stageIndex`、`completedCount`、`scoreMilli`。
- 钳制：入参先 `coerceIn(0, 20)`，钳到边界且事件被接受记一次 `spanClampCount`，钳制后再算 v。

### B 包 inkchromeoxide9（ChalkGateStageModel / ChalkGateStageHost / ChalkGateStageStats）

- 路径：`…/host/inkchromeoxide9/…`；测试 `…/test/…/inkchromeoxide9/ChalkGateStageHostTest.kt`。
- 字段：`chalk: Int`，有效区间 [0, 9]。
- 换算：`v = chalk * 1000`。
- 闸门阈值：`gates = [3000, 6000, 8000]`。
- 快照键：同 A 包四个。
- 钳制：`coerceIn(0, 9)`，记 `chalkClampCount`。

### C 包 readingpinax9（SlipGateStageModel / SlipGateStageHost / SlipGateStageStats）

- 路径：`…/host/readingpinax9/…`；测试 `…/test/…/readingpinax9/SlipGateStageHostTest.kt`。
- 字段：`slips: Int`，有效区间 [0, 36]。
- 换算：`v = slips * 250`。
- 闸门阈值：`gates = [2000, 4000, 7000]`。
- 快照键：同 A 包四个。
- 钳制：`coerceIn(0, 36)`，记 `slipsClampCount`。

### 通用判定口径

- 每次提交只做一级判定：达标进一级，不达标保持当前 stage；不做连环晋级。
- 进级后若 `nextStage == 3`：`completedCount += 1`，`nextStage = 0`，本次贯通同时计入 advanceCount 与 completionCount。
- `scoreMilli = STAGE_SCORE_BASE * nextStage + v / SCORE_DIVISOR`，`STAGE_SCORE_BASE = 1000`，`SCORE_DIVISOR = 10`，整除截断，不取四舍五入。
- `Reset` 为 sealed object 单例，投递 `XxxEvent.Reset`（不带括号）；复位只清 Model 与 lastValue，累计统计计数保留。
- 硬约束落地：禁 import android / androidx / java.io / java.nio；禁系统时钟、Random、println；三包互不 import、不 import 其它 host 包；Stats 为 data class，不手写 copy/equals/hashCode/toString；companion object 内只放 `val Empty`；类体内无 `const val`，成员常量一律 `private val`。

## 二、四闸命令与输出

自检脚本：`/tmp/w623_check.py`，只接收 12 个显式路径，内部不使用 glob、不做整树扫描。

命令（在仓库根目录执行）：

```
python3 /tmp/w623_check.py \
core/src/main/java/io/legado/app/core/host/shelfabacus12/Model.kt \
core/src/main/java/io/legado/app/core/host/shelfabacus12/Host.kt \
core/src/main/java/io/legado/app/core/host/shelfabacus12/Stats.kt \
core/src/main/java/io/legado/app/core/host/inkchromeoxide9/Model.kt \
core/src/main/java/io/legado/app/core/host/inkchromeoxide9/Host.kt \
core/src/main/java/io/legado/app/core/host/inkchromeoxide9/Stats.kt \
core/src/main/java/io/legado/app/core/host/readingpinax9/Model.kt \
core/src/main/java/io/legado/app/core/host/readingpinax9/Host.kt \
core/src/main/java/io/legado/app/core/host/readingpinax9/Stats.kt \
core/src/test/java/io/legado/app/core/host/shelfabacus12/SpanGateStageHostTest.kt \
core/src/test/java/io/legado/app/core/host/inkchromeoxide9/ChalkGateStageHostTest.kt \
core/src/test/java/io/legado/app/core/host/readingpinax9/SlipGateStageHostTest.kt
```

实际输出（末行原文）：

```
forbidden_import: 0
forbidden_body_token: 0
cross_host_import: 0
app_pkg_import: 0
ignore_total: 0
placeholder_assertions: 0
test_total: 54
test_total[shelfabacus12]: 18
test_total[inkchromeoxide9]: 18
test_total[readingpinax9]: 18
test_class_match: 1
handwritten_override: 0
minByOrNull_pair: 0
Reset_paren: 0
runtime_forbidden: 0
GATE: PASS（四闸全过）
```

闸口含义：forbidden_import 为平台/IO 违禁 import；forbidden_body_token 为类体内 `const val`；cross_host_import 为跨 host 包 import；app_pkg_import 为其它 io.legado.app 包 import；ignore_total 为 `@Ignore`；placeholder_assertions 为占位断言（`assertTrue(true)` / `TODO` / `@Disabled` 等）；test_total 须 54、每包 18；test_class_match 为测试类名与 Host 类名逐字对应；handwritten_override 为手写 data class 四件套；minByOrNull_pair 为比较器返回 Pair；Reset_paren 为 `Reset()` 带括号调用；runtime_forbidden 为 println / Random / 系统时钟。

## 三、五层查重

1. 包名层：`shelfabacus12`、`inkchromeoxide9`、`readingpinax9` 三者互不相同，亦不与只读模板 `shelfmeniscus5` 撞名；脚本 cross_host_import=0、app_pkg_import=0 佐证无跨包引用。
2. 类名层：三套前缀 `SpanGateStage*` / `ChalkGateStage*` / `SlipGateStage*` 互不重复；Host、Model、Stats、Event 命名一一对应，测试类名 = Host 类名 + `Test`（test_class_match=1）。
3. 快照键层：三包共用 `lastValueMilli`、`stageIndex`、`completedCount`、`scoreMilli` 四键，键序一致，便于上层按同一契约消费。
4. 统计字段层：钳制计数各自绑定本包字段（`spanClampCount` / `chalkClampCount` / `slipsClampCount`，口径见 Stats 注释）；`eventTotal`、`advanceCount`、`completionCount`、`successCount` 语义三包共用，命名不冲突。
5. 事件层：`Submit` / `Reset` 为同构命名，但分别封闭在各自 sealed class 内，外部只能经 `XxxEvent.Submit(...)`、`XxxEvent.Reset` 引用，不存在事件类型串包。

## 四、54 条测试清单（每包 18 条）

### A 包 shelfabacus12 — SpanGateStageHostTest（18）

1. `ab12 empty state zeros and keys`：空态四键全零，键序固定，eventTotal 0。
2. `ab12 first gate not reached stays stage zero`：首级不达标，stage 留 0，scoreMilli 100。
3. `ab12 first gate reached advances to stage one`：首级达标进 stage 1，scoreMilli 1250。
4. `ab12 second gate reached advances to stage two`：逐级推进到 stage 2，scoreMilli 2500。
5. `ab12 third gate completion resets stage and counts`：三级贯通归零，completedCount 1，scoreMilli 750。
6. `ab12 after completion reclimbs from stage zero`：贯通后从 0 级重新爬升，completedCount 保持 1。
7. `ab12 reset restores empty state`：reset() 把 stage、completedCount、scoreMilli、lastValue 归零。
8. `ab12 clamp upper bound counts`：上界钳制到 20，spanClampCount +1。
9. `ab12 clamp lower bound counts`：下界钳制到 0，spanClampCount +1。
10. `ab12 benchmark sequence one stepwise`：基准序列一逐条命中五组期望值。
11. `ab12 benchmark sequence two stepwise`：基准序列二逐条命中三组期望值。
12. `ab12 score stage base contributes two thousand`：stage 2 阶段基数贡献 2000。
13. `ab12 score uses integer division`：v/10 整除截断口径。
14. `ab12 event total counts every dispatch`：每次提交与重置都记 eventTotal。
15. `ab12 advance count records promotions`：晋级计数含贯通那一级。
16. `ab12 completion count records full passages`：仅贯通时 completionCount +1。
17. `ab12 success count records accepted submits`：接受的提交记 successCount。
18. `ab12 repeated low readings stay at zero`：连续低读数 stage 始终留 0。

### B 包 inkchromeoxide9 — ChalkGateStageHostTest（18）

1. `ic9 empty state zeros and keys`
2. `ic9 first gate not reached stays stage zero`（scoreMilli 200）
3. `ic9 first gate reached advances to stage one`（scoreMilli 1300）
4. `ic9 second gate reached advances to stage two`（scoreMilli 2600）
5. `ic9 third gate completion resets stage and counts`（completedCount 1，scoreMilli 800）
6. `ic9 after completion reclimbs from stage zero`（scoreMilli 1900）
7. `ic9 reset restores empty state`
8. `ic9 clamp upper bound counts`（钳到 9，chalkClampCount +1）
9. `ic9 clamp lower bound counts`（钳到 0）
10. `ic9 benchmark sequence one stepwise`
11. `ic9 benchmark sequence two stepwise`
12. `ic9 score stage base contributes two thousand`
13. `ic9 score uses integer division`
14. `ic9 event total counts every dispatch`
15. `ic9 advance count records promotions`
16. `ic9 completion count records full passages`
17. `ic9 success count records accepted submits`
18. `ic9 repeated low readings stay at zero`

### C 包 readingpinax9 — SlipGateStageHostTest（18）

1. `rp9 empty state zeros and keys`
2. `rp9 first gate not reached stays stage zero`（scoreMilli 25）
3. `rp9 first gate reached advances to stage one`（scoreMilli 1200）
4. `rp9 second gate reached advances to stage two`（scoreMilli 2400）
5. `rp9 third gate completion resets stage and counts`（completedCount 1，scoreMilli 700）
6. `rp9 after completion reclimbs from stage zero`（scoreMilli 1800）
7. `rp9 reset restores empty state`
8. `rp9 clamp upper bound counts`（钳到 36，slipsClampCount +1）
9. `rp9 clamp lower bound counts`（钳到 0）
10. `rp9 benchmark sequence one stepwise`
11. `rp9 benchmark sequence two stepwise`
12. `rp9 score stage base contributes two thousand`
13. `rp9 score uses integer division`
14. `rp9 event total counts every dispatch`
15. `rp9 advance count records promotions`
16. `rp9 completion count records full passages`
17. `rp9 success count records accepted submits`
18. `rp9 repeated low readings stay at zero`

## 五、基准复算表（逐次 stage 迁移与贯通计数）

复算方式：Python 按公式 `v = field * coeff`；若 `v >= gates[stage]` 则 stage+1；stage 到 3 时 completedCount+1、stage 归 0；`scoreMilli = 1000 * stage + v // 10`。六条序列全部与权威基准逐条一致，差异为 0。

### A 包 shelfabacus12（coeff 500，gates 2500 / 5000 / 7500）

序列一 `[5, 10, 15, 20, 3]`：

| 入参 span | v | 迁移前 stage | 判定 | 迁移后 stage | completedCount | scoreMilli |
| --- | --- | --- | --- | --- | --- | --- |
| 5 | 2500 | 0 | 2500 ≥ 2500，晋级 | 1 | 0 | 1250 |
| 10 | 5000 | 1 | 5000 ≥ 5000，晋级 | 2 | 0 | 2500 |
| 15 | 7500 | 2 | 7500 ≥ 7500，三级贯通归零 | 0 | 1 | 750 |
| 20 | 10000 | 0 | 10000 ≥ 2500，晋级 | 1 | 1 | 2000 |
| 3 | 1500 | 1 | 1500 < 5000，保持 | 1 | 1 | 1150 |

序列二 `[2, 6, 9]`：

| 入参 span | v | 迁移前 stage | 判定 | 迁移后 stage | completedCount | scoreMilli |
| --- | --- | --- | --- | --- | --- | --- |
| 2 | 1000 | 0 | 1000 < 2500，保持 | 0 | 0 | 100 |
| 6 | 3000 | 0 | 3000 ≥ 2500，晋级 | 1 | 0 | 1300 |
| 9 | 4500 | 1 | 4500 < 5000，保持 | 1 | 0 | 1450 |

### B 包 inkchromeoxide9（coeff 1000，gates 3000 / 6000 / 8000）

序列一 `[3, 6, 8, 1, 9]`：

| 入参 chalk | v | 迁移前 stage | 判定 | 迁移后 stage | completedCount | scoreMilli |
| --- | --- | --- | --- | --- | --- | --- |
| 3 | 3000 | 0 | 3000 ≥ 3000，晋级 | 1 | 0 | 1300 |
| 6 | 6000 | 1 | 6000 ≥ 6000，晋级 | 2 | 0 | 2600 |
| 8 | 8000 | 2 | 8000 ≥ 8000，三级贯通归零 | 0 | 1 | 800 |
| 1 | 1000 | 0 | 1000 < 3000，保持 | 0 | 1 | 100 |
| 9 | 9000 | 0 | 9000 ≥ 3000，晋级 | 1 | 1 | 1900 |

序列二 `[2, 4, 9]`：

| 入参 chalk | v | 迁移前 stage | 判定 | 迁移后 stage | completedCount | scoreMilli |
| --- | --- | --- | --- | --- | --- | --- |
| 2 | 2000 | 0 | 2000 < 3000，保持 | 0 | 0 | 200 |
| 4 | 4000 | 0 | 4000 ≥ 3000，晋级 | 1 | 0 | 1400 |
| 9 | 9000 | 1 | 9000 ≥ 6000，晋级 | 2 | 0 | 2900 |

### C 包 readingpinax9（coeff 250，gates 2000 / 4000 / 7000）

序列一 `[8, 16, 28, 4, 32]`：

| 入参 slips | v | 迁移前 stage | 判定 | 迁移后 stage | completedCount | scoreMilli |
| --- | --- | --- | --- | --- | --- | --- |
| 8 | 2000 | 0 | 2000 ≥ 2000，晋级 | 1 | 0 | 1200 |
| 16 | 4000 | 1 | 4000 ≥ 4000，晋级 | 2 | 0 | 2400 |
| 28 | 7000 | 2 | 7000 ≥ 7000，三级贯通归零 | 0 | 1 | 700 |
| 4 | 1000 | 0 | 1000 < 2000，保持 | 0 | 1 | 100 |
| 32 | 8000 | 0 | 8000 ≥ 2000，晋级 | 1 | 1 | 1800 |

序列二 `[1, 3, 32]`：

| 入参 slips | v | 迁移前 stage | 判定 | 迁移后 stage | completedCount | scoreMilli |
| --- | --- | --- | --- | --- | --- | --- |
| 1 | 250 | 0 | 250 < 2000，保持 | 0 | 0 | 25 |
| 3 | 750 | 0 | 750 < 2000，保持 | 0 | 0 | 75 |
| 32 | 8000 | 0 | 8000 ≥ 2000，晋级 | 1 | 0 | 1800 |

## 六、闸门阈值与整除口径

- 阈值比较为 `>=`（含等值）：v 恰好等于 gates[stage] 算达标晋级。
- 每次提交仅判定当前 stage 一道闸，达标只进一级；下一道闸留待后续提交。
- 贯通口径：stage 由 2 进至 3 的瞬间，completedCount+1，stage 立即归 0；本次提交的 scoreMilli 按归 0 后的 stage 计算（即 `scoreMilli = 0 + v/10`）。
- 整除口径：`v / 10` 为 Int 整除，余数直接丢弃，不做四舍五入、不进位；stage 基数 `1000 * stage` 在整除之前先算。
- v 的域：字段先钳制到本包区间，再乘系数；三包上界乘积分别为 10000 / 9000 / 9000，均落在 0..10000 内，无需二次截断。
- 分数不含 Double：本单 scoreMilli 全为 Int，无浮点字面量与精度取舍问题。

## 七、与模板（shelfmeniscus5）差异

- 模型骨架照模板：Model 全 val 不可变、事件 sealed 封闭、Stats 独立 data class、Host 持有私有 model 与 stats、companion 只放 `val Empty`、成员常量 `private val`、注释先写「为什么」再写口径。
- 判定模型不同：模板是双字段乘积/交叉相乘的两个布尔 flag（span/rise，Fit/Widen/Raise 三事件，score 为 Double 再取 permille）；本单是单字段三阶段闸门（字段 + stage/completedCount/scoreMilli，Submit/Reset 两事件，scoreMilli 全 Int）。
- Stats 字段不同：模板为 rejectedCount / clampedCount / broadCount / steepCount / idempotentCount / successCount；本单为 `字段ClampCount` / advanceCount / completionCount / successCount，另加 eventTotal；无拒绝路径（越界一律钳制接受），无幂等判定。
- 快照不同：模板快照为 span/rise/broad/steep/scorePermille；本单快照为 lastValueMilli/stageIndex/completedCount/scoreMilli。
- 未沿用模板的 `kotlin.math.floor` 与 Double 分数路径；本单无数学库 import。

## 八、遗留风险

- 未本地编译：按禁令未跑 gradlew / gradle / javac / kotlinc，编译红绿与单测实际通过情况等待云端 CI 反馈；四闸静态自检已过，但不替代编译期类型检查。
- gates 下标依赖 stage 恒在 [0, 2]：当前迁移路径（达标进一级、贯通归 0）保证该不变量；若后续扩展出直接写 stage 的入口，需补下标守卫。
- Reset 不清累计统计：eventTotal、各类计数在复位后保留，与模板口径一致；若上层需要「复位即清账」，需另加独立事件并补测试。
- 整除余数丢弃：scoreMilli 的 v/10 余数不入分，跨包对齐分数时需沿用同一整除口径，避免一方四舍五入导致偏差。
- 快照 Map 由 `mapOf` 工厂产出为只读拷贝，但 Host 内 lastValue / model 仍为私有可变字段，外部只能经 snapshot/state 读取。

---

域: core/host 三阶段闸门纯 JVM 状态机（shelfabacus12、inkchromeoxide9、readingpinax9）
未验证: 未本地编译（禁本地编译，红绿等 CI）
state: 待验
RECEIPT: 12 文件 + 1 报告

DUP: 三包与既有 host 包无复用；未保留旧格式兼容层。
CI: 云端 CI 绿红待回填；本单未本地编译，禁 gradlew/gradle/javac/kotlinc。
OUT: 9 生产件（Model/Host/Stats ×3）+ 3 测试件 + 本批单（合计 12 代码文件）。
