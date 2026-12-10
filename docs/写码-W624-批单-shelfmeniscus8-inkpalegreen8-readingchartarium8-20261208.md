# W624 批单：shelfmeniscus8 / inkpalegreen8 / readingchartarium8 写码报告

- 日期：2026-12-08
- 范围：纯 JVM core/host 状态机三包，Kotlin，每包 Model / Host / Stats / Test 四件，共 12 个新文件 + 本报告
- 统一机制：双侧闭区间命中率 + 连续段计数

## 一、三包判据全文

### A 包 shelfmeniscus8（SpanBandRatioModel / SpanBandRatioHost / SpanBandRatioStats）

- 字段：`span: Int`，有效域 [0, 20]；命中闭区间 [6, 14]（含两端）。
- 每次 Push(v)：若 `6 <= v <= 14`，则 `inBandCount+1`、`streakIn+1`、`streakOut=0`；否则 `outCount+1`、`streakOut+1`、`streakIn=0`。
- `ratioMilli = round(10000.0 * inBandCount / (inBandCount + outCount))`，总数为 0 时取 0；`scoreMilli = ratioMilli`。
- `reset()` 把两个计数与两个连续段全部清零，读数回零。
- 越界入参钳到域内并累加 `spanClampCount`，钳制值不算命中。
- snapshot 键：`inBandCount`、`outCount`、`ratioMilli`、`streakIn`、`streakOut`、`scoreMilli`。

### B 包 inkpalegreen8（ChalkBandRatioModel / ChalkBandRatioHost / ChalkBandRatioStats）

- 字段：`chalk: Int`，有效域 [0, 9]；命中闭区间 [2, 5]（含两端）。
- 计数、连续段、ratio/score、reset、钳制口径同 A 包；钳制计数字段为 `chalkClampCount`。
- snapshot 键同 A 包六个。

### C 包 readingchartarium8（SheetBandRatioModel / SheetBandRatioHost / SheetBandRatioStats）

- 字段：`sheets: Int`，有效域 [0, 40]；命中闭区间 [16, 36]（含两端）。
- 计数、连续段、ratio/score、reset、钳制口径同 A 包；钳制计数字段为 `sheetsClampCount`。
- snapshot 键同 A 包六个。

## 二、四闸命令与输出

自检脚本：`/tmp/w624_check.py`，只接收 12 个显式路径（禁 glob），静态闸 + 基准序列复算一并跑。

命令（在仓库根目录执行）：

```
python3 /tmp/w624_check.py \
core/src/main/java/io/legado/app/core/host/shelfmeniscus8/Model.kt \
core/src/main/java/io/legado/app/core/host/shelfmeniscus8/Host.kt \
core/src/main/java/io/legado/app/core/host/shelfmeniscus8/Stats.kt \
core/src/test/java/io/legado/app/core/host/shelfmeniscus8/SpanBandRatioHostTest.kt \
core/src/main/java/io/legado/app/core/host/inkpalegreen8/Model.kt \
core/src/main/java/io/legado/app/core/host/inkpalegreen8/Host.kt \
core/src/main/java/io/legado/app/core/host/inkpalegreen8/Stats.kt \
core/src/test/java/io/legado/app/core/host/inkpalegreen8/ChalkBandRatioHostTest.kt \
core/src/main/java/io/legado/app/core/host/readingchartarium8/Model.kt \
core/src/main/java/io/legado/app/core/host/readingchartarium8/Host.kt \
core/src/main/java/io/legado/app/core/host/readingchartarium8/Stats.kt \
core/src/test/java/io/legado/app/core/host/readingchartarium8/SheetBandRatioHostTest.kt
```

实际输出（逐字）：

```
forbidden_import: 0
forbidden_body_token: 0
cross_host_import: 0
app_pkg_import: 0
ignore_total: 0
placeholder_assertions: 0
test_total: 54（须 54）
test_per_pkg shelfmeniscus8: 18（须 18）
test_per_pkg inkpalegreen8: 18（须 18）
test_per_pkg readingchartarium8: 18（须 18）
test_class_match: True
handwritten_override: 0
minByOrNull_pair: 0
Reset_paren: 0
GATE: PASS（四闸全过）
```

四闸口径：

1. 平台依赖闸：禁 `android.*` / `androidx.*` / `java.io.*` / `java.nio.*` import，禁系统时钟、Random、println 等身体令牌。
2. 包间隔离闸：三包互不 import，也不引用其它 host 包与应用层 `io.legado.app` 非本包代码。
3. 测试真实闸：无 `@Ignore`、无占位断言（`assertTrue(true)` 等）、测试类名与 Host 类名逐字对应、每包 18 条共 54 条。
4. 写法合规闸：Stats 不手写 copy/equals/hashCode/toString；无 minByOrNull 返回 Pair；Reset 单例不带括号调用；类体无 `const val`。

## 三、五层查重

1. **包间引用查重**：12 个文件内 `io.legado.app.core.host.*` import 仅指向本包自身，跨 host 包引用计数为 0。
2. **应用层依赖查重**：除本包外无任何 `io.legado.app.*` import，未耦合书架、目录、阅读器等上层模块。
3. **覆写查重**：三个 Stats 均为纯 data class，未出现 `fun copy(` / `fun equals(` / `fun hashCode(` / `fun toString(`，编译器生成覆写。
4. **断言查重**：无 `@Ignore`、无 `TODO`/`XXX`、无恒真恒假占位断言；每条断言均绑定真实期望值。
5. **禁用写法查重**：无 `StringBuilder(Char)`、无 `IntRange.end`、无 minByOrNull 返回 Pair、无 `Reset(` 括号调用；Double 字面量 `10000.0` 带小数点；Int/Long 转换显式 `toInt()`。

## 四、54 条测试清单

### A 包 SpanBandRatioHostTest（18 条，前缀 sm8）

1. `sm8 empty state zero and keys` — 空态六键全零、键序固定。
2. `sm8 lower band boundary hit` — 下界 6 命中，streakIn=1。
3. `sm8 upper band boundary hit` — 上界 14 命中，streakIn=1。
4. `sm8 above band within domain miss` — 域内 15 落区间外，streakOut=1。
5. `sm8 below band within domain miss` — 域内 5 落区间外，streakOut=1。
6. `sm8 clamp upper domain` — 200 钳到 20，clampCount=1，不算命中。
7. `sm8 clamp lower domain` — -7 钳到 0，clampCount=1，按不命中入账。
8. `sm8 consecutive hits streak in` — 8、12 连中，streakIn=2。
9. `sm8 consecutive misses streak out` — 2、3 连失，streakOut=2，ratio=0。
10. `sm8 alternating streak resets` — 中→失→中，streakIn=1、streakOut=0。
11. `sm8 all miss ratio zero` — 1、2、3 全失，ratioMilli=0。
12. `sm8 baseline main sequence` — 主序列逐步比对计数、千分比、连续段。
13. `sm8 baseline tail sequence` — 尾序列两步全失。
14. `sm8 score milli equals ratio milli` — scoreMilli 与 ratioMilli 同值。
15. `sm8 snapshot keys order` — 六键顺序逐字比对。
16. `sm8 clamp count accumulates` — 越上下界各一次，clampCount=2。
17. `sm8 reset clears all` — Reset 后两计数两连续段全零、读数回零。
18. `sm8 invariant event total equals breakdown` — eventTotal = inBandCount + outCount。

### B 包 ChalkBandRatioHostTest（18 条，前缀 ig8）

1. `ig8 empty state zero and keys`
2. `ig8 lower band boundary hit`（下界 2 命中）
3. `ig8 upper band boundary hit`（上界 5 命中）
4. `ig8 above band within domain miss`（6 落区间外）
5. `ig8 below band within domain miss`（1 落区间外）
6. `ig8 clamp upper domain`（20 钳到 9）
7. `ig8 clamp lower domain`（-3 钳到 0）
8. `ig8 consecutive hits streak in`（5、4 连中）
9. `ig8 consecutive misses streak out`（9、9 连失）
10. `ig8 alternating streak resets`
11. `ig8 all miss ratio zero`
12. `ig8 baseline main sequence`
13. `ig8 baseline tail sequence`
14. `ig8 score milli equals ratio milli`
15. `ig8 snapshot keys order`
16. `ig8 clamp count accumulates`
17. `ig8 reset clears all`
18. `ig8 invariant event total equals breakdown`

### C 包 SheetBandRatioHostTest（18 条，前缀 rc8）

1. `rc8 empty state zero and keys`
2. `rc8 lower band boundary hit`（下界 16 命中）
3. `rc8 upper band boundary hit`（上界 36 命中）
4. `rc8 above band within domain miss`（37 落区间外）
5. `rc8 below band within domain miss`（15 落区间外）
6. `rc8 clamp upper domain`（60 钳到 40）
7. `rc8 clamp lower domain`（-5 钳到 0）
8. `rc8 consecutive hits streak in`（20、30 连中）
9. `rc8 consecutive misses streak out`（5、5 连失）
10. `rc8 alternating streak resets`
11. `rc8 all miss ratio zero`
12. `rc8 baseline main sequence`（45 钳到 40，clampCount=1）
13. `rc8 baseline tail sequence`
14. `rc8 score milli equals ratio milli`
15. `rc8 snapshot keys order`
16. `rc8 clamp count accumulates`
17. `rc8 reset clears all`
18. `rc8 invariant event total equals breakdown`

覆盖项核对：两端边界命中、越上界不命中、越下界不命中、连续段交替、全不命中 ratio=0、reset() 全清，三包均已覆盖。

## 五、基准复算表（含每步计数与连续段演化）

复算口径：Python 按公式逐步模拟，钳制值不算命中；ratio = floor(10000.0 * in / total + 0.5)，与 Kotlin `round` 半上取整一致。复算结果与权威基准逐条相等，无差异。

### A 包主序列 [8, 12, 3, 10, 20, 9]（域 [0,20]，区间 [6,14]）

| 步 | v | 判定 | inBandCount | outCount | ratioMilli | streakIn | streakOut |
|---|---|---|---|---|---|---|---|
| 1 | 8 | 命中 | 1 | 0 | 10000 | 1 | 0 |
| 2 | 12 | 命中 | 2 | 0 | 10000 | 2 | 0 |
| 3 | 3 | 不命中 | 2 | 1 | 6667 | 0 | 1 |
| 4 | 10 | 命中 | 3 | 1 | 7500 | 1 | 0 |
| 5 | 20 | 不命中 | 3 | 2 | 6000 | 0 | 1 |
| 6 | 9 | 命中 | 4 | 2 | 6667 | 1 | 0 |

A 包尾序列 [2, 3]：

| 步 | v | 判定 | inBandCount | outCount | ratioMilli | streakIn | streakOut |
|---|---|---|---|---|---|---|---|
| 1 | 2 | 不命中 | 0 | 1 | 0 | 0 | 1 |
| 2 | 3 | 不命中 | 0 | 2 | 0 | 0 | 2 |

### B 包主序列 [5, 1, 4, 7, 2]（域 [0,9]，区间 [2,5]）

| 步 | v | 判定 | inBandCount | outCount | ratioMilli | streakIn | streakOut |
|---|---|---|---|---|---|---|---|
| 1 | 5 | 命中 | 1 | 0 | 10000 | 1 | 0 |
| 2 | 1 | 不命中 | 1 | 1 | 5000 | 0 | 1 |
| 3 | 4 | 命中 | 2 | 1 | 6667 | 1 | 0 |
| 4 | 7 | 不命中 | 2 | 2 | 5000 | 0 | 1 |
| 5 | 2 | 命中 | 3 | 2 | 6000 | 1 | 0 |

B 包尾序列 [9, 9]：

| 步 | v | 判定 | inBandCount | outCount | ratioMilli | streakIn | streakOut |
|---|---|---|---|---|---|---|---|
| 1 | 9 | 不命中 | 0 | 1 | 0 | 0 | 1 |
| 2 | 9 | 不命中 | 0 | 2 | 0 | 0 | 2 |

### C 包主序列 [20, 30, 45, 12, 38]（域 [0,40]，区间 [16,36]）

| 步 | v | 判定 | inBandCount | outCount | ratioMilli | streakIn | streakOut |
|---|---|---|---|---|---|---|---|
| 1 | 20 | 命中 | 1 | 0 | 10000 | 1 | 0 |
| 2 | 30 | 命中 | 2 | 0 | 10000 | 2 | 0 |
| 3 | 45 | 越界钳到 40，不命中 | 2 | 1 | 6667 | 0 | 1 |
| 4 | 12 | 不命中 | 2 | 2 | 5000 | 0 | 2 |
| 5 | 38 | 不命中 | 2 | 3 | 4000 | 0 | 3 |

第 3 步 `sheetsClampCount=1`；钳制事件计入 outCount，不计命中。

C 包尾序列 [5, 5]：

| 步 | v | 判定 | inBandCount | outCount | ratioMilli | streakIn | streakOut |
|---|---|---|---|---|---|---|---|
| 1 | 5 | 不命中 | 0 | 1 | 0 | 0 | 1 |
| 2 | 5 | 不命中 | 0 | 2 | 0 | 0 | 2 |

## 六、闭区间与取整口径

- **闭区间**：命中判定为 `lo <= v <= hi`，两端边界值均算命中；区间外（含域内低于 lo、高于 hi）算不命中。
- **钳制与命中分离**：入参先钳到域 [dmin, dmax]；钳制事件单独累加 `<字段>ClampCount`，并按不命中入账，禁止把越界值当命中。
- **连续段**：命中时 `streakIn+1`、`streakOut=0`；不命中时 `streakOut+1`、`streakIn=0`；两侧互斥归零，交替时当前段重新起算。
- **取整**：`ratioMilli = round(10000.0 * inBandCount / total)`，total 为 0 时取 0；采用半上取整（Kotlin `kotlin.math.round`），复算用 `floor(x + 0.5)` 对齐。`scoreMilli` 直接等于 `ratioMilli`，不另加权。
- **reset**：仅清两个计数与两个连续段、读数回零；`eventTotal` 为事件流水计数，不在 reset 清零范围内。

## 七、与模板（shelfmeniscus5）差异

1. **状态机语义不同**：模板是双字段乘积/交叉相乘派生 flag 状态机（Fit/Widen/Raise 三事件，broad/steep 标记，success/idempotent/rejected/clamped 计数）；本单三包是单字段闭区间命中率状态机（Push/Reset 两事件，命中/不命中双计数 + 双连续段，clampCount）。
2. **快照键不同**：模板 snapshot 为 `span/rise/broad/steep/scorePermille`；本单为 `inBandCount/outCount/ratioMilli/streakIn/streakOut/scoreMilli` 六键。
3. **得分口径不同**：模板 score 是 Double 加权分再乘 10000 取整；本单 `scoreMilli` 直接等于 `ratioMilli`（Int 千分比）。
4. **保留的模板结构**：`data class Model` + `sealed class Event`（Reset 为 object 单例）+ `data class Stats` + `class Host`；companion object 仅放 `val Empty`；成员常量一律 `private val`；注释沿用「为什么全 val / 为什么 sealed / 为什么独立 data class」的解释风格。
5. **拒绝路径改为钳制路径**：模板对负入参拒绝并记 rejectedCount；本单无拒绝分支，越界一律钳制并记 clampCount，钳制值不算命中。

## 八、遗留风险

- **未本地编译**：本单遵守禁本地编译约束，未跑 gradlew/gradle/javac/kotlinc；类型与语法正确性以云端 CI 红绿为准，若 CI 报红按最小改动修复并复测。
- **钳制入账口径**：当前钳制事件并入 outCount；若后续需求要求钳制单独成列或单独成段，需扩展 Stats 字段与快照键，属二阶改动。
- **取整边界**：基准序列未出现恰好 `.5` 的半值；半上取整在极端比例下若与预期不符，需回到本报告第六节口径复核。
- **空态兜底**：总数为 0 时 ratioMilli=0；状态机无网络、无时钟、无随机依赖，断网/空数据场景不会崩溃或空白。
- **跨模块观察项**：三包与既有 host 包无引用耦合；后续若有上层模块接入，需另行核对快照键名与计数口径。

---

域：core/host 纯 JVM 闭区间命中率状态机（shelfmeniscus8 / inkpalegreen8 / readingchartarium8）
未验证: 未本地编译（禁本地编译，红绿等 CI）
state: 待验
RECEIPT: 12 文件 + 1 报告

DUP: 三包与既有 host 包无复用；未保留旧格式兼容层。
CI: 云端 CI 绿红待回填；本单未本地编译，禁 gradlew/gradle/javac/kotlinc。
OUT: 9 生产件（Model/Host/Stats ×3）+ 3 测试件 + 本批单（合计 12 代码文件）。
