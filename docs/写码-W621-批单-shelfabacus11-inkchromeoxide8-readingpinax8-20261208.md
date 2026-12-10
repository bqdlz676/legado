# 写码 W621 批单：shelfabacus11 / inkchromeoxide8 / readingpinax8（2026-12-08）

本批在 `core/host` 下新增三包纯 JVM Kotlin 状态机，每包 Model / Host / Stats / Test 四件，共 12 个新文件；外加本报告一份。三包互不 import，不引用其它 host 包，不接时钟、随机数与平台类型。

## 一、三包判据全文

### 统一机制（三包一致）

- 每次接受事件先由当前两字段计算 `sampleMilli`（取值域 0..10000）。
- EMA（N=4，整数）：`ema` 初始为空，首个样本直接 `ema = sample`；之后 `ema = (ema*3 + sample) / 4`，Int 除法向零截断（样本恒非负，等价向下取整）。
- 趋势 `trend`：首个样本为 0；之后样本与上一次样本比较，大 1、小 -1、相等 0。
- `reset()` 清空 `ema` 与 `prevSample`，`trend` 归 0。
- snapshot 键固定为 `"sampleMilli"`、`"emaMilli"`、`"trend"`、`"scoreMilli"`，其中 `scoreMilli = emaMilli`。
- 越界输入一律 clamp 到域内，按字段累加 `<字段>ClampCount`，不抛异常、不拒绝。

### A 包 shelfabacus11（BeadLiftEmaModel / BeadLiftEmaHost / BeadLiftEmaStats）

- 字段：`bead: Int 0..24`，`lift: Int 0..16`。
- 公式：`sampleMilli = round(7000.0*bead/24.0 + 3000.0*lift/16.0)`。
- 权威基准：
  - `[(24,16),(12,8),(0,0),(18,12)]` → `(10000,10000,0) (5000,8750,-1) (0,6562,-1) (7500,6796,1)`
  - `[(6,4),(12,8)]` → `(2500,2500,0) (5000,3125,1)`

### B 包 inkchromeoxide8（ChromeWashEmaModel / ChromeWashEmaHost / ChromeWashEmaStats）

- 字段：`chrome: Int 0..10`，`wash: Int 0..4`。
- 公式：`sampleMilli = round(10000.0*(0.75*chrome/10.0 + 0.25*wash/4.0))`。
- 权威基准：
  - `[(10,4),(5,2),(2,1),(8,3)]` → `(10000,10000,0) (5000,8750,-1) (2125,7093,-1) (7875,7288,1)`
  - `[(3,1),(9,4)]` → `(2875,2875,0) (9250,4468,1)`

### C 包 readingpinax8（SlipBandEmaModel / SlipBandEmaHost / SlipBandEmaStats）

- 字段：`slips: Int 0..36`，`band: Int 0..8`。
- 公式：`sampleMilli = round(10000.0*(0.7*slips/36.0 + 0.3*band/8.0))`。
- 权威基准：
  - `[(36,8),(18,4),(9,2),(27,6)]` → `(10000,10000,0) (5000,8750,-1) (2500,7187,-1) (7500,7265,1)`
  - `[(4,1),(30,7)]` → `(1153,1153,0) (8458,2979,1)`

## 二、四闸命令与输出

自检脚本：`/tmp/w621_check.py`，只接收 12 个显式路径，不做 glob、不做整树扫描。命令（仓库根目录执行）：

```
python3 /tmp/w621_check.py \
core/src/main/java/io/legado/app/core/host/shelfabacus11/Model.kt \
core/src/main/java/io/legado/app/core/host/shelfabacus11/Host.kt \
core/src/main/java/io/legado/app/core/host/shelfabacus11/Stats.kt \
core/src/test/java/io/legado/app/core/host/shelfabacus11/BeadLiftEmaHostTest.kt \
core/src/main/java/io/legado/app/core/host/inkchromeoxide8/Model.kt \
core/src/main/java/io/legado/app/core/host/inkchromeoxide8/Host.kt \
core/src/main/java/io/legado/app/core/host/inkchromeoxide8/Stats.kt \
core/src/test/java/io/legado/app/core/host/inkchromeoxide8/ChromeWashEmaHostTest.kt \
core/src/main/java/io/legado/app/core/host/readingpinax8/Model.kt \
core/src/main/java/io/legado/app/core/host/readingpinax8/Host.kt \
core/src/main/java/io/legado/app/core/host/readingpinax8/Stats.kt \
core/src/test/java/io/legado/app/core/host/readingpinax8/SlipBandEmaHostTest.kt
```

闸口输出（原文）：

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
per_package: shelfabacus11=18 inkchromeoxide8=18 readingpinax8=18
test_class_match: OK
baseline_match: PASS
GATE: PASS（四闸全过）
```

闸口口径：

- `forbidden_import`：禁 `android.*` / `androidx.*` / `java.io.*` / `java.nio.*` 导入，命中 0。
- `forbidden_body_token`：类体禁 `const val`，禁 `println(`、`Random(`、`currentTimeMillis`、`nanoTime`、`StringBuilder(`、`Date(`，命中 0。
- `cross_host_import` / `app_pkg_import`：禁跨 host 包与其它 app 包导入，命中 0。
- `ignore_total`：`@Ignore` 计数 0；`placeholder_assertions`：占位断言（`assertTrue(true)` 等）计数 0。
- `handwritten_override`：Stats 未手写 `copy/equals/hashCode/toString`，命中 0。
- `minByOrNull_pair`：`minByOrNull` 回调未返回 Pair，命中 0；`Reset_paren`：事件单例引用未写成 `Reset()`，命中 0。
- `test_total` 54，每包 18；`test_class_match`：测试类名与 Host 类名逐字对应；`baseline_match`：六条基准序列 Python 复算逐条相等。

## 三、五层查重

1. **包名 / 目录层**：`shelfabacus11`、`inkchromeoxide8`、`readingpinax8`；与既有 `shelfabacus2..10`、`inkchromeoxide..7`、`readingpinax2..7` 序号不撞，目录一一对应。
2. **类名层**：A 包 `BeadLiftEmaModel / BeadLiftEmaEvent / BeadLiftEmaHost / BeadLiftEmaStats / BeadLiftEmaHostTest`；B 包 `ChromeWashEma*`；C 包 `SlipBandEma*`。Host 类名与 Test 类名逐字对应（`Host` ↔ `HostTest`）。
3. **字段名层**：A `bead/lift`，B `chrome/wash`，C `slips/band`；三包字段互不重名，测试断言只读本包状态。
4. **事件名层**：三包事件族各自封闭为 sealed class，事件 `Fit / Widen / Raise / Reset` 只在本包内引用，无跨包事件类型泄漏。
5. **快照键 / 统计键层**：快照键三包统一 `sampleMilli/emaMilli/trend/scoreMilli`；统计键 `eventTotal/successCount/idempotentCount/clampedCount` 加两字段独立钳制计数（A `beadClampCount/liftClampCount`，B `chromeClampCount/washClampCount`，C `slipsClampCount/bandClampCount`）。

## 四、54 条测试清单

每包 18 条，覆盖首样本初始化、连续上升、连续下降、持平 trend=0、reset() 归位、上下界钳制、越界 Fit、score 与 ema 相等、单字段增量、空态 Reset 幂等、eventTotal 不变式、下跌保权、多事件终态。

### A 包 BeadLiftEmaHostTest（18）

1. `ab11 empty state zero and keys`
2. `ab11 first sample initializes ema equal sample`
3. `ab11 baseline sequence four steps`
4. `ab11 baseline second sequence two steps`
5. `ab11 consecutive rising trend one`
6. `ab11 consecutive falling trend minus one`
7. `ab11 flat sample trend zero`
8. `ab11 reset clears ema prev and trend`
9. `ab11 clamp upper bounds`
10. `ab11 clamp lower bounds negative`
11. `ab11 fit out of range clamps both fields`
12. `ab11 score milli equals ema milli`
13. `ab11 widen adjusts bead only`
14. `ab11 raise adjusts lift only`
15. `ab11 empty reset is idempotent`
16. `ab11 invariant event total equals success idempotent`
17. `ab11 ema keeps previous three quarters on drop`
18. `ab11 multi event final snapshot`

### B 包 ChromeWashEmaHostTest（18）

1. `ic8 empty state zero and keys`
2. `ic8 first sample initializes ema equal sample`
3. `ic8 baseline sequence four steps`
4. `ic8 baseline second sequence two steps`
5. `ic8 consecutive rising trend one`
6. `ic8 consecutive falling trend minus one`
7. `ic8 flat sample trend zero`
8. `ic8 reset clears ema prev and trend`
9. `ic8 clamp upper bounds`
10. `ic8 clamp lower bounds negative`
11. `ic8 fit out of range clamps both fields`
12. `ic8 score milli equals ema milli`
13. `ic8 widen adjusts chrome only`
14. `ic8 raise adjusts wash only`
15. `ic8 empty reset is idempotent`
16. `ic8 invariant event total equals success idempotent`
17. `ic8 ema keeps previous three quarters on drop`
18. `ic8 multi event final snapshot`

### C 包 SlipBandEmaHostTest（18）

1. `rp8 empty state zero and keys`
2. `rp8 first sample initializes ema equal sample`
3. `rp8 baseline sequence four steps`
4. `rp8 baseline second sequence two steps`
5. `rp8 consecutive rising trend one`
6. `rp8 consecutive falling trend minus one`
7. `rp8 flat sample trend zero`
8. `rp8 reset clears ema prev and trend`
9. `rp8 clamp upper bounds`
10. `rp8 clamp lower bounds negative`
11. `rp8 fit out of range clamps both fields`
12. `rp8 score milli equals ema milli`
13. `rp8 widen adjusts slips only`
14. `rp8 raise adjusts band only`
15. `rp8 empty reset is idempotent`
16. `rp8 invariant event total equals success idempotent`
17. `rp8 ema keeps previous three quarters on drop`
18. `rp8 multi event final snapshot`

## 五、基准复算表（逐次 ema / trend 演化）

复算口径：`sample = round(公式值)`；`ema` 首样本等于 sample，其后 `(ema*3+sample)/4`；`trend` 与上一次 sample 比较。Python 复算与权威基准逐条相等（`baseline_match: PASS`）。

### A1：bead/lift = (24,16) → (12,8) → (0,0) → (18,12)

| 步 | 字段 | sampleMilli | emaMilli | trend | ema 算式 |
|---|---|---|---|---|---|
| 1 | (24,16) | 10000 | 10000 | 0 | 首样本 ema=sample |
| 2 | (12,8) | 5000 | 8750 | -1 | (10000*3+5000)/4 = 35000/4 |
| 3 | (0,0) | 0 | 6562 | -1 | (8750*3+0)/4 = 26250/4（6562.5 截断） |
| 4 | (18,12) | 7500 | 6796 | 1 | (6562*3+7500)/4 = 27186/4（6796.5 截断） |

### A2：(6,4) → (12,8)

| 步 | 字段 | sampleMilli | emaMilli | trend | ema 算式 |
|---|---|---|---|---|---|
| 1 | (6,4) | 2500 | 2500 | 0 | 首样本 ema=sample |
| 2 | (12,8) | 5000 | 3125 | 1 | (2500*3+5000)/4 = 12500/4 |

### B1：chrome/wash = (10,4) → (5,2) → (2,1) → (8,3)

| 步 | 字段 | sampleMilli | emaMilli | trend | ema 算式 |
|---|---|---|---|---|---|
| 1 | (10,4) | 10000 | 10000 | 0 | 首样本 ema=sample |
| 2 | (5,2) | 5000 | 8750 | -1 | (10000*3+5000)/4 = 35000/4 |
| 3 | (2,1) | 2125 | 7093 | -1 | (8750*3+2125)/4 = 28375/4（7093.75 截断） |
| 4 | (8,3) | 7875 | 7288 | 1 | (7093*3+7875)/4 = 29154/4（7288.5 截断） |

### B2：(3,1) → (9,4)

| 步 | 字段 | sampleMilli | emaMilli | trend | ema 算式 |
|---|---|---|---|---|---|
| 1 | (3,1) | 2875 | 2875 | 0 | 首样本 ema=sample |
| 2 | (9,4) | 9250 | 4468 | 1 | (2875*3+9250)/4 = 17875/4（4468.75 截断） |

### C1：slips/band = (36,8) → (18,4) → (9,2) → (27,6)

| 步 | 字段 | sampleMilli | emaMilli | trend | ema 算式 |
|---|---|---|---|---|---|
| 1 | (36,8) | 10000 | 10000 | 0 | 首样本 ema=sample |
| 2 | (18,4) | 5000 | 8750 | -1 | (10000*3+5000)/4 = 35000/4 |
| 3 | (9,2) | 2500 | 7187 | -1 | (8750*3+2500)/4 = 28750/4（7187.5 截断） |
| 4 | (27,6) | 7500 | 7265 | 1 | (7187*3+7500)/4 = 29061/4（7265.25 截断） |

### C2：(4,1) → (30,7)

| 步 | 字段 | sampleMilli | emaMilli | trend | ema 算式 |
|---|---|---|---|---|---|
| 1 | (4,1) | 1153 | 1153 | 0 | 首样本 ema=sample |
| 2 | (30,7) | 8458 | 2979 | 1 | (1153*3+8458)/4 = 11917/4（2979.25 截断） |

## 六、EMA 截断与取整口径

- **sample 取整**：`kotlin.math.round`，半值向正无穷入（Half-Up）。本批六条基准的样本值均不落在 `.5` 平局上，Kotlin 与 Python 复算一致。
- **ema 整数除法**：`(ema*3 + sample) / 4` 为 Int 除法，向零截断；样本与 ema 恒非负，向零截断等价向下取整。表中 6562.5→6562、6796.5→6796、7093.75→7093、7288.5→7288、4468.75→4468、7187.5→7187、7265.25→7265、2979.25→2979 均按此口径。
- **权重**：旧 ema 权重 3/4，新样本权重 1/4；N=4。下跌保权测试（10000→0）得 ema 7500，即旧值保留 3/4 的直接证据。
- **trend 比较基准**：比较的是相邻两次 `sampleMilli`，不是 ema；持平（sample 相等）trend=0，即使 ema 仍在被整数权重牵动。
- **reset 口径**：`prevSample` 置空、`hasEma` 置否、模型回到全零；Reset 后首个事件视同首样本，trend=0、ema=sample。
- **类型转换**：域上限参与除法时显式 `toDouble()`；权重字面量均带小数点；Int 与 Long 不混算。

## 七、与模板（shelfmeniscus5）差异

- **机理不同**：模板 `SpanRise` 是乘积 / 交叉相乘得出两个布尔 flag（broad/steep）再加权打分；本批改为整数 EMA + trend 滑动状态机，派生状态是 `emaMilli` 与 `trend`，不再有布尔 flag。
- **快照键不同**：模板 `span/rise/broad/steep/scorePermille`；本批 `sampleMilli/emaMilli/trend/scoreMilli`，`scoreMilli` 直接等于 `emaMilli`，不再单独算 permille。
- **拒绝路径不同**：模板 Fit 负值走 rejectedCount 拒绝；本批不拒绝、不抛异常，越界一律 clamp，并按字段累加独立钳制计数。
- **统计字段不同**：模板 `broadCount/steepCount` 替换为本批两字段 `<字段>ClampCount`；保留 `eventTotal/successCount/idempotentCount/clampedCount` 骨架。
- **常量口径**：类体内不写 `const val`，成员常量一律 `private val`（上一批类体 `const val` 曾造成 CI 33 条 e:）；本批无顶层常量。
- **结构保留**：仍为 Model 全 val 不可变 data class、sealed Event（Fit/Widen/Raise/Reset，Reset 为 object 单例）、Host 内部持有 Model 与 Stats、Stats 独立可变 data class；注释风格与「为什么这样设计」的行文对齐模板。

## 八、遗留风险

- **未本地编译**：按禁令未跑 gradlew/gradle/javac/kotlinc，编译红绿与单测通过情况待云端 CI；语法写法对齐模板同款，风险点主要在 CI 暴露。
- **round 半值口径**：`kotlin.math.round` 为 Half-Up；若后续样本出现 x.5 平局，与 Python banker's rounding 可能相差 1，当前基准无平局样本。
- **幂等口径**：仅在空态（无样本入列、无钳制、字段未变）计 `idempotentCount`；已有样本后重复同字段事件按 `successCount` 推进 EMA，属本批设计口径，不是缺陷。
- **无历史序列**：EMA 只保留上一状态与上一样本，不回溯历史；Reset 后不可恢复先前序列。
- **未接上层**：三包均为纯 JVM 状态机，无持久化、无并发包装、无 UI 绑定；后续接入书架 / 阅读层时需另做序列化与线程安全包装。
- **边界兜底**：增量可任意大或负，全部经 clamp 收口；空态、全零、满值、单字段变化均有测试覆盖。

---

域: core/host（纯 JVM 整数 EMA N=4 + trend 状态机）
未验证: 未本地编译（禁本地编译，红绿等 CI）
state: 待验
RECEIPT: 12 文件 + 1 报告

DUP: 三包与既有 host 包无复用；未保留旧格式兼容层。
CI: 云端 CI 绿红待回填；本单未本地编译，禁 gradlew/gradle/javac/kotlinc。
OUT: 9 生产件（Model/Host/Stats ×3）+ 3 测试件 + 本批单（合计 12 代码文件）。
