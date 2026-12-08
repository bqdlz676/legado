# 写码 W625 批单：shelfabacus13 / inkchromeoxide10 / readingpinax10

日期：2026-12-08
范围：纯 JVM 的 core/host 状态机包，Kotlin；三包各 Model / Host / Stats / Test 四件，共 12 个新文件 + 本报告。
模板只读参照：`shelfmeniscus5` 的 Model.kt / Host.kt / Stats.kt / SpanRiseHostTest.kt（仅照抄结构、注释风格与类命名关系，字段全部换成本单）。

## 一、三包判据全文

统一机制：积分器 + 溢出结转。每次 push：`v = 字段值 × 系数`；`acc += v`；`while (acc >= 10000) { acc -= 10000; spillCount++ }`。`scoreMilli = acc`（0..9999）。`reset()` 把 acc、spillCount 归零。快照键三包统一为 `lastValueMilli`、`accMilli`、`spillCount`、`scoreMilli`。

### A 包 shelfabacus13

- 类：`BeadAccumulateModel` / `BeadAccumulateHost` / `BeadAccumulateStats`
- 字段：`bead: Int`，域 [0, 24]；系数 250（v 0..6000）
- 事件：`Push(bead: Int)`、`Reset`（object 单例）
- 计数键：`eventTotal`、`beadClampCount`、`successCount`
- 权威基准：
  - `[5,20,15,40,3] → (1250,1250,0,1250) (5000,6250,0,6250) (3750,0,1,0) (10000,0,2,0) (750,750,2,750)`
  - `[10,10] → (2500,2500,0,2500) (2500,5000,0,5000)`

### B 包 inkchromeoxide10

- 类：`ChromeAccumulateModel` / `ChromeAccumulateHost` / `ChromeAccumulateStats`
- 字段：`chrome: Int`，域 [0, 10]；系数 600（v 0..6000）
- 事件：`Push(chrome: Int)`、`Reset`
- 计数键：`eventTotal`、`chromeClampCount`、`successCount`
- 权威基准：
  - `[3,9,7,10,4] → (1800,1800,0,1800) (5400,7200,0,7200) (4200,1400,1,1400) (6000,7400,1,7400) (2400,9800,1,9800)`
  - `[2,8] → (1200,1200,0,1200) (4800,6000,0,6000)`

### C 包 readingpinax10

- 类：`SlipAccumulateModel` / `SlipAccumulateHost` / `SlipAccumulateStats`
- 字段：`slips: Int`，域 [0, 36]；系数 150（v 0..5400）
- 事件：`Push(slips: Int)`、`Reset`
- 计数键：`eventTotal`、`slipsClampCount`、`successCount`
- 权威基准：
  - `[9,25,18,36,4] → (1350,1350,0,1350) (3750,5100,0,5100) (2700,7800,0,7800) (5400,3200,1,3200) (600,3800,1,3800)`
  - `[10,30] → (1500,1500,0,1500) (4500,6000,0,6000)`

## 二、四闸命令与输出

命令：`python3 /tmp/w625_check.py`（脚本只接收 12 个显式路径，无 glob、无整树扫描）。

汇总输出：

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
per_package_test[shelfabacus13]: 18
per_package_test[inkchromeoxide10]: 18
per_package_test[readingpinax10]: 18
test_class_match: PASS
baseline_diff: 0
GATE: PASS（四闸全过）
```

四闸口径：
- 闸一 纯 JVM：禁 `android` / `androidx` / `java.io` / `java.nio` import；无系统时钟、Random、println。
- 闸二 结构契约：Stats 为 data class，无手写 copy/equals/hashCode/toString；companion 仅 `val Empty`；类体无 `const val`，成员常量一律 `private val`。
- 闸三 隔离：三包互不 import，不 import 其它 host 包，不回引 `io.legado.app` 其它包。
- 闸四 测试：54 条 @Test（每包 18），无 @Ignore、无占位断言；测试类名与 Host 类名逐字对应。

## 三、五层查重

1. 包名层：`shelfabacus13` / `inkchromeoxide10` / `readingpinax10` 与模板 `shelfmeniscus5` 及存量包名不重名。
2. 类名层：`Bead` / `Chrome` / `Slip` 三套 `AccumulateModel`、`AccumulateHost`、`AccumulateStats`、`AccumulateEvent` 前缀独立，无碰撞。
3. 字段层：`bead` / `chrome` / `slips` 互不重名；计数键 `beadClampCount` / `chromeClampCount` / `slipsClampCount` 各自独立。
4. 快照键层：三包统一 `lastValueMilli` / `accMilli` / `spillCount` / `scoreMilli`，键序一致，跨包不互引。
5. 测试层：测试类名与 Host 逐字对应；方法名前缀 `ab13` / `ic10` / `rp10` 区分包次，无同名用例串包。

## 四、54 条测试清单

### A 包 BeadAccumulateHostTest（18）

1. `ab13 empty state zero and keys`
2. `ab13 baseline sequence one stepwise`
3. `ab13 baseline sequence two`
4. `ab13 no overflow below threshold`
5. `ab13 overflow exactly ten thousand zeroes acc`
6. `ab13 single push double spill`
7. `ab13 continue accumulating after overflow`
8. `ab13 reset clears acc and spill`
9. `ab13 clamp upper bound stores max`
10. `ab13 clamp lower bound stores min`
11. `ab13 clamp count accumulates`
12. `ab13 last value milli snapshot`
13. `ab13 score milli equals acc`
14. `ab13 event total counts every push`
15. `ab13 push zero leaves acc unchanged`
16. `ab13 reset on empty no success`
17. `ab13 multi event final snapshot`
18. `ab13 spill count persists after overflow`

### B 包 ChromeAccumulateHostTest（18）

1. `ic10 empty state zero and keys`
2. `ic10 baseline sequence one stepwise`
3. `ic10 baseline sequence two`
4. `ic10 no overflow below threshold`
5. `ic10 cross threshold spills remainder`
6. `ic10 single push double spill`
7. `ic10 continue accumulating after overflow`
8. `ic10 reset clears acc and spill`
9. `ic10 clamp upper bound stores max`
10. `ic10 clamp lower bound stores min`
11. `ic10 clamp count accumulates`
12. `ic10 last value milli snapshot`
13. `ic10 score milli equals acc`
14. `ic10 event total counts every push`
15. `ic10 push zero leaves acc unchanged`
16. `ic10 reset on empty no success`
17. `ic10 multi event final snapshot`
18. `ic10 spill count persists after overflow`

### C 包 SlipAccumulateHostTest（18）

1. `rp10 empty state zero and keys`
2. `rp10 baseline sequence one stepwise`
3. `rp10 baseline sequence two`
4. `rp10 no overflow below threshold`
5. `rp10 cross threshold spills remainder`
6. `rp10 single push double spill`
7. `rp10 continue accumulating after overflow`
8. `rp10 reset clears acc and spill`
9. `rp10 clamp upper bound stores max`
10. `rp10 clamp lower bound stores min`
11. `rp10 clamp count accumulates`
12. `rp10 last value milli snapshot`
13. `rp10 score milli equals acc`
14. `rp10 event total counts every push`
15. `rp10 push zero leaves acc unchanged`
16. `rp10 reset on empty no success`
17. `rp10 multi event final snapshot`
18. `rp10 spill count persists after overflow`

覆盖点：未达阈值不溢出；恰好等于 10000 溢出归零（A 包）；单次 push 连溢两次；溢出后从剩余额继续累加；`reset()` 清零 acc 与 spillCount；上界/下界钳制与 clampCount 累计；空态、零读数、事件总数、快照键序、scoreMilli 与 accMilli 同值。

## 五、基准复算表（逐次 acc / spill 演化）

复算口径：`v = 原始读数 × 系数`；`acc += v`；`while acc >= 10000` 扣减 10000 且 spillCount +1；`scoreMilli = acc`。脚本 `baseline_diff: 0`，六段序列逐条命中。

### A 包 shelfabacus13（系数 250，域 [0,24]）

序列一 `[5,20,15,40,3]`：

| 次序 | 输入 | v | acc 入 | acc 出 | spill 出 | scoreMilli | 落库字段 |
| --- | --- | --- | --- | --- | --- | --- | --- |
| 1 | 5 | 1250 | 0 | 1250 | 0 | 1250 | 5 |
| 2 | 20 | 5000 | 1250 | 6250 | 0 | 6250 | 20 |
| 3 | 15 | 3750 | 6250 | 0 | 1 | 0 | 15 |
| 4 | 40 | 10000 | 0 | 0 | 2 | 0 | 24（钳上界） |
| 5 | 3 | 750 | 0 | 750 | 2 | 750 | 3 |

序列二 `[10,10]`：

| 次序 | 输入 | v | acc 入 | acc 出 | spill 出 | scoreMilli |
| --- | --- | --- | --- | --- | --- | --- |
| 1 | 10 | 2500 | 0 | 2500 | 0 | 2500 |
| 2 | 10 | 2500 | 2500 | 5000 | 0 | 5000 |

### B 包 inkchromeoxide10（系数 600，域 [0,10]）

序列一 `[3,9,7,10,4]`：

| 次序 | 输入 | v | acc 入 | acc 出 | spill 出 | scoreMilli |
| --- | --- | --- | --- | --- | --- | --- |
| 1 | 3 | 1800 | 0 | 1800 | 0 | 1800 |
| 2 | 9 | 5400 | 1800 | 7200 | 0 | 7200 |
| 3 | 7 | 4200 | 7200 | 1400 | 1 | 1400 |
| 4 | 10 | 6000 | 1400 | 7400 | 1 | 7400 |
| 5 | 4 | 2400 | 7400 | 9800 | 1 | 9800 |

序列二 `[2,8]`：

| 次序 | 输入 | v | acc 入 | acc 出 | spill 出 | scoreMilli |
| --- | --- | --- | --- | --- | --- | --- |
| 1 | 2 | 1200 | 0 | 1200 | 0 | 1200 |
| 2 | 8 | 4800 | 1200 | 6000 | 0 | 6000 |

### C 包 readingpinax10（系数 150，域 [0,36]）

序列一 `[9,25,18,36,4]`：

| 次序 | 输入 | v | acc 入 | acc 出 | spill 出 | scoreMilli |
| --- | --- | --- | --- | --- | --- | --- |
| 1 | 9 | 1350 | 0 | 1350 | 0 | 1350 |
| 2 | 25 | 3750 | 1350 | 5100 | 0 | 5100 |
| 3 | 18 | 2700 | 5100 | 7800 | 0 | 7800 |
| 4 | 36 | 5400 | 7800 | 3200 | 1 | 3200 |
| 5 | 4 | 600 | 3200 | 3800 | 1 | 3800 |

序列二 `[10,30]`：

| 次序 | 输入 | v | acc 入 | acc 出 | spill 出 | scoreMilli |
| --- | --- | --- | --- | --- | --- | --- |
| 1 | 10 | 1500 | 0 | 1500 | 0 | 1500 |
| 2 | 30 | 4500 | 1500 | 6000 | 0 | 6000 |

## 六、溢出循环与边界口径

- 溢出循环：`while (acc >= OVERFLOW)` 逐轮扣减 10000，每扣一轮 `spillCount +1`；同一轮 push 可连溢多次（A：`80×250=20000` 连溢两轮；B：`34×600=20400` 余 400 连溢两轮；C：`140×150=21000` 余 1000 连溢两轮）。
- 结转余额：循环结束后 `acc` 必然落在 0..9999，`scoreMilli` 直接取该余额。
- 钳制口径：越界读数先 `coerceIn(MIN, MAX)`，落库字段取域内值；与原始值不等时累加对应 `<字段>ClampCount`。增量 `v` 按权威基准复算口径取**原始读数 × 系数**：A 包序列一第 4 项输入 40（上界 24），落库字段为 24 并计一次 clamp，但 v=40×250=10000，据此命中基准 `(10000,0,2,0)`；若改按钳后值 24×250=6000 计算，该步会得 `(6000,6000,1,6000)`，与权威基准不符，故从基准。
- 恰好等于 10000：A 包两次 20（各 5000）累计恰为 10000，溢出一轮后 acc 归 0、spillCount=1。B、C 系数与阈值不构成整除关系，基准内不出现恰好等值，用例以越过阈值结转余数覆盖。
- reset：`Reset` 把 `bead/chrome/slips`、`accMilli`、`spillCount`、`lastValueMilli` 一并回到全零。

## 七、与模板差异

- 模板 `SpanRiseModel` 为双字段（span/rise）加两个布尔派生 flag；本单三包为单数值字段加积分器余额 `accMilli` 与 `spillCount`，无派生 flag。
- 模板事件族为 `Fit` / `Widen` / `Raise` / `Reset`，含拒绝路径与幂等判定；本单事件族仅 `Push` / `Reset`，无拒绝分支，统计键由 rejected/idempotent/broad/steep 换为 `<字段>ClampCount` 与 `successCount`。
- 模板快照末位为 `scorePermille`（由 Double score 地板取整）；本单快照为 `lastValueMilli`、`accMilli`、`spillCount`、`scoreMilli`，全程 Int，无 Double 参与。
- 模板常量散布在 Host 类体；本单延续类体 `private val` 成员常量写法，未引入 `const val`，避免上一批类体 `const val` 导致的 CI 编译错误。
- 注释体例、sealed 事件封闭、data class 不可变、companion `val Empty` 等结构与模板保持一致。

## 八、遗留风险

- 负向读数：基准序列未覆盖负数路径。当前实现把负输入落库到下界 0 并计 clamp，增量仍按原始读数乘系数计入 acc；若后续要求负向输入不计增量或 acc 下界守卫，需在 CI 验收后补判定。
- 未本地编译：本单按禁令未跑 gradlew / gradle / javac / kotlinc，编译与单测红绿以云端 CI 为准。
- 整除边界：B、C 系数下 10000 不可由整步增量恰好凑出，恰好等值溢出仅在 A 包用例覆盖；若后续系数调整需补等值用例。
- 统计口径：`successCount` 采用「状态发生变化才计数」的模板口径；零读数 push 在空态视为无变化，未计入 success。

---

域: core/host 纯 JVM 状态机（积分器 + 溢出结转）
未验证: 未本地编译（禁本地编译，红绿等 CI）
state: 待验
RECEIPT: 12 文件 + 1 报告

DUP: 三包与既有 host 包无复用；未保留旧格式兼容层。
CI: 云端 CI 绿红待回填；本单未本地编译，禁 gradlew/gradle/javac/kotlinc。
OUT: 9 生产件（Model/Host/Stats ×3）+ 3 测试件 + 本批单（合计 12 代码文件）。
