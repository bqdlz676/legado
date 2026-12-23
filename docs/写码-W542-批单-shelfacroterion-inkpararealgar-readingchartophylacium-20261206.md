# 写码-W542 批单：shelfacroterion / inkpararealgar / readingchartophylacium

## §1 范围

- 派单 W542：新建 12 个纯 JVM Kotlin 文件，三包 ×（Model / Host / Stats / Test），三包互不 import，仅用 kotlin 标准库 + org.junit；禁 android / androidx / java.io / java.nio / 系统时钟；每包 ≥11 条 @Test；禁 @Ignore 与占位断言。
- 包 A `core/src/main/java/io/legado/app/core/host/shelfacroterion/`：山花顶饰（acroterion），按顶饰高度与基座宽度算檐口收束力与是否失衡。
- 包 B `core/src/main/java/io/legado/app/core/host/inkpararealgar/`：雌黄（pararealgar），按矿粉比例与日照时数算明黄显色与是否转橙。
- 包 C `core/src/main/java/io/legado/app/core/host/readingchartophylacium/`：文书库（chartophylacium），按卷盒数与编目深度算查检效率与是否遗漏。
- 未改既有文件；未碰避让清单（core/host 其他子目录、core/text/layout、core/bubble、core/chronicle、core/a2、help/*、.gitignore、assets、docs 既有件）；未本地编译、未 git 写操作、未联网。
- 开工前已 `git ls-files "core/src/*/java/io/legado/app/core/host/<包名>/*"` 三包各查一遍，0 命中；磁盘目录亦不存在，无撞名覆盖。
- 新建 12 件，合计 1603 物理行；测试 48 条（A 17、B 16、C 15）。

### 件清单与物理行数

生产件：
1. `shelfacroterion/ShelfacroterionModel.kt`（73 行）：`AcroterionSpec` / `AcroterionState` / `ShelfacroterionEvent` / `ShelfacroterionMark` / `ShelfacroterionStage`。
2. `shelfacroterion/ShelfacroterionHost.kt`（248 行）：山花顶饰状态机迁移器。
3. `shelfacroterion/ShelfacroterionStats.kt`（35 行）：计数只读快照 + `Empty` 兜底。
4. `inkpararealgar/InkpararealgarModel.kt`（73 行）：`PararealgarSpec` / `PararealgarState` / `InkpararealgarEvent` / `InkpararealgarMark` / `InkpararealgarStage`。
5. `inkpararealgar/InkpararealgarHost.kt`（250 行）：雌黄状态机迁移器。
6. `inkpararealgar/InkpararealgarStats.kt`（35 行）：计数只读快照 + `Empty` 兜底。
7. `readingchartophylacium/ReadingchartophylaciumModel.kt`（73 行）：`ChartophylaciumSpec` / `ChartophylaciumState` / `ReadingchartophylaciumEvent` / `ReadingchartophylaciumMark` / `ReadingchartophylaciumStage`。
8. `readingchartophylacium/ReadingchartophylaciumHost.kt`（248 行）：文书库状态机迁移器。
9. `readingchartophylacium/ReadingchartophylaciumStats.kt`（35 行）：计数只读快照 + `Empty` 兜底。

测试件：
10. `shelfacroterion/ShelfacroterionHostTest.kt`（188 行，17 @Test）。
11. `inkpararealgar/InkpararealgarHostTest.kt`（178 行，16 @Test）。
12. `readingchartophylacium/ReadingchartophylaciumHostTest.kt`（167 行，15 @Test）。

## §2 契约（判据 ↔ 文件:行）

### 包 A shelfacroterion（Host：`core/src/main/java/io/legado/app/core/host/shelfacroterion/ShelfacroterionHost.kt`）

- ① heightMm 钳到 [20, 600]，越界计 clamped：常量 `HEIGHT_MIN/HEIGHT_MAX` Host.kt:22、25；钳制判定 Host.kt:127、`coerceIn` Host.kt:128。
- ② baseWidthMm 钳到 [10, 300]，越界计 clamped：常量 `BASE_MIN/BASE_MAX` Host.kt:34、37；钳制判定 Host.kt:168、`coerceIn` Host.kt:169。
- ③ closure = min(1, 高度/600×0.45 + 宽度/300×0.55)，钳到 [0,1]：Host.kt:193-197 `recomputeClosure()`（基准 HEIGHT_BASE:28、BASE_BASE:40，权重 HEIGHT_WEIGHT:31 / BASE_WEIGHT:43；收束力回写 Host.kt:197）。
- ④ heightMm > baseWidthMm×2 时 unbalanced=true 计 unbalanced：倍数 `UNBALANCE_BASE_MULT` Host.kt:49；判定 Host.kt:173（宽度事件主判）、Host.kt:133（高度事件回读）；快照置位 Host.kt:244。
- ⑤ 同高同宽幂等计 idempotent：原始值留档 Host.kt:128、169；分支 Host.kt:120、161。
- ⑥ 四态 Ready / Degraded（clamped/unbalanced）/ Empty（未设高度）/ Failed：`refreshStage()` Host.kt:216-223；Stage 枚举 Model.kt:68。
- 模型锚点：`AcroterionSpec` Model.kt:15；`AcroterionState` Model.kt:27；`ShelfacroterionEvent` Model.kt:34（`SetHeight` :37、`SetBase` :40、`Reset` data object :43）；`ShelfacroterionMark` Model.kt:47。
- 统计锚点：`snapshot()` Stats.kt:22；`companion object { val Empty }` Stats.kt:33。

### 包 B inkpararealgar（Host：`core/src/main/java/io/legado/app/core/host/inkpararealgar/InkpararealgarHost.kt`）

- ① powderRatio 钳到 [0, 1]，越界计 clamped：常量 `POWDER_MIN/POWDER_MAX` Host.kt:22、25；钳制判定 Host.kt:128、`coerceIn` Host.kt:129。
- ② sunlightHours 钳到 [0, 24]，越界计 clamped：常量 `SUN_MIN/SUN_MAX` Host.kt:28、31；钳制判定 Host.kt:170、`coerceIn` Host.kt:171。
- ③ yellow = min(1, 矿粉×0.75 + (24-日照)/24×0.25)，钳到 [0,1]：Host.kt:195-199 `recomputeYellow()`（基准 SUN_BASE:34，权重 POWDER_WEIGHT:37 / SUN_WEIGHT:40；显色回写 Host.kt:199）。
- ④ sunlightHours > 16 时 orangeShift=true 计 orangeShift：阈值 `ORANGE_SUN_GATE` Host.kt:46；判定 Host.kt:175（日照事件主判）、Host.kt:134（矿粉事件回读）；快照置位 Host.kt:246。
- ⑤ 同粉同日幂等计 idempotent：原始值留档 Host.kt:129、171；分支 Host.kt:121、163。
- ⑥ 四态 Ready / Degraded（clamped/orangeShift）/ Empty（未设矿粉）/ Failed：`refreshStage()` Host.kt:218-225；Stage 枚举 Model.kt:68。
- 模型锚点：`PararealgarSpec` Model.kt:15；`PararealgarState` Model.kt:27；`InkpararealgarEvent` Model.kt:34（`SetPowder` :37、`SetSun` :40、`Reset` :43）；`InkpararealgarMark` Model.kt:47。
- 统计锚点：`snapshot()` Stats.kt:22；`Empty` Stats.kt:33。

### 包 C readingchartophylacium（Host：`core/src/main/java/io/legado/app/core/host/readingchartophylacium/ReadingchartophylaciumHost.kt`）

- ① capsae 钳到 [1, 240]，越界计 clamped：常量 `CAPSA_MIN/CAPSA_MAX` Host.kt:25、28；钳制判定 Host.kt:130、`coerceIn` Host.kt:131。
- ② catalogDepth 钳到 [1, 6]，越界计 clamped：常量 `DEPTH_MIN/DEPTH_MAX` Host.kt:34、37；钳制判定 Host.kt:168、`coerceIn` Host.kt:169。
- ③ retrieval = min(1, 卷盒/240×0.4 + 深度/6×0.6)，钳到 [0,1]：Host.kt:193-197 `recomputeRetrieval()`（基准 CAPSA_BASE:31、DEPTH_BASE:40，权重 CAPSA_WEIGHT:43 / DEPTH_WEIGHT:46；效率回写 Host.kt:197）。
- ④ catalogDepth < 2 时 missing=true 计 missing：闸门 `MISSING_DEPTH_MAX` Host.kt:52（深度 ≤ 1 等价于 < 2）；判定 Host.kt:173（深度事件主判）、Host.kt:137（卷盒事件回读）；快照置位 Host.kt:244。
- ⑤ 同盒同深幂等计 idempotent：原始值留档 Host.kt:131、169；分支 Host.kt:123、161。
- ⑥ 四态 Ready / Degraded（clamped/missing）/ Empty（未设卷盒）/ Failed：`refreshStage()` Host.kt:216-223；Stage 枚举 Model.kt:68。
- 模型锚点：`ChartophylaciumSpec` Model.kt:15；`ChartophylaciumState` Model.kt:27；`ReadingchartophylaciumEvent` Model.kt:34（`SetCapsae` :37、`SetDepth` :40、`Reset` :43）；`ReadingchartophylaciumMark` Model.kt:47。
- 统计锚点：`snapshot()` Stats.kt:22；`Empty` Stats.kt:33。

### 口径补充

- 钳制计数只在成功路径记一次；A/B 各有一个浮点入口（A 宽度、B 矿粉），NaN / 无穷大在该入口直接进 Failed（`fail()` A Host.kt:233、B Host.kt:235），不计 clamped；空态下第二字段动作被拒（A Host.kt:157、B Host.kt:157、C Host.kt:157），不计成功。
- C 包两字段恒为 Int，`fail()` / `INVALID` / `Failed` 为对齐三包四态契约的预留收口，当前公共事件不可达（KDoc 已注明，Host.kt:17-19）。
- Stats 为 data class，未手写 `copy/equals/hashCode/toString`；伴生对象只放 `val Empty`，无嵌套类。
- 测试 import 的 Host 类名与 main 的 `class ShelfacroterionHost` / `class InkpararealgarHost` / `class ReadingchartophylaciumHost` 逐字一致；`Reset` 以 `XxxEvent.Reset`（不带括号）引用。
- B 日照、C 卷盒 / 深度为 Int，归一折算前显式 `toFloat()`（B Host.kt:197、C Host.kt:195-196），无 Int×Long 混算；浮点常量统一 `f` 后缀。

## §3 查重五层（命令原文 + 输出）

1. 目录层：`ls -d core/src/main/java/io/legado/app/core/host/shelfacroterion core/src/main/java/io/legado/app/core/host/inkpararealgar core/src/main/java/io/legado/app/core/host/readingchartophylacium core/src/test/java/io/legado/app/core/host/shelfacroterion core/src/test/java/io/legado/app/core/host/inkpararealgar core/src/test/java/io/legado/app/core/host/readingchartophylacium`；近名目录复核 `ls core/src/main/java/io/legado/app/core/host/ | grep -Ei 'acroter|parareal|chartoph'`

```
core/src/main/java/io/legado/app/core/host/inkpararealgar
core/src/main/java/io/legado/app/core/host/readingchartophylacium
core/src/main/java/io/legado/app/core/host/shelfacroterion
core/src/test/java/io/legado/app/core/host/inkpararealgar
core/src/test/java/io/legado/app/core/host/readingchartophylacium
core/src/test/java/io/legado/app/core/host/shelfacroterion
```

近名既有目录仅 `shelfacroter`（角饰）、`inkrealgar`（雄黄）、`readingchartophylax`（掌守处），与本单三包目录名逐字不同，非前缀包含关系。

2. 类名层：`grep -rEn '\b(class|interface|object|enum class)\s+(Shelfacroterion|Inkpararealgar|Readingchartophylacium|Acroterion|Pararealgar|Chartophylacium)\w*' core/src app/src`

```
core/src/main/java/io/legado/app/core/host/inkpararealgar/InkpararealgarHost.kt:18:class InkpararealgarHost {
core/src/main/java/io/legado/app/core/host/inkpararealgar/InkpararealgarModel.kt:15:data class PararealgarSpec(
core/src/main/java/io/legado/app/core/host/inkpararealgar/InkpararealgarModel.kt:27:data class PararealgarState(
core/src/main/java/io/legado/app/core/host/inkpararealgar/InkpararealgarModel.kt:34:sealed interface InkpararealgarEvent {
core/src/main/java/io/legado/app/core/host/inkpararealgar/InkpararealgarModel.kt:47:enum class InkpararealgarMark {
core/src/main/java/io/legado/app/core/host/inkpararealgar/InkpararealgarModel.kt:68:enum class InkpararealgarStage {
core/src/main/java/io/legado/app/core/host/inkpararealgar/InkpararealgarStats.kt:12:data class InkpararealgarStats(
core/src/main/java/io/legado/app/core/host/readingchartophylacium/ReadingchartophylaciumHost.kt:21:class ReadingchartophylaciumHost {
core/src/main/java/io/legado/app/core/host/readingchartophylacium/ReadingchartophylaciumModel.kt:15:data class ChartophylaciumSpec(
core/src/main/java/io/legado/app/core/host/readingchartophylacium/ReadingchartophylaciumModel.kt:27:data class ChartophylaciumState(
core/src/main/java/io/legado/app/core/host/readingchartophylacium/ReadingchartophylaciumModel.kt:34:sealed interface ReadingchartophylaciumEvent {
core/src/main/java/io/legado/app/core/host/readingchartophylacium/ReadingchartophylaciumModel.kt:47:enum class ReadingchartophylaciumMark {
core/src/main/java/io/legado/app/core/host/readingchartophylacium/ReadingchartophylaciumModel.kt:68:enum class ReadingchartophylaciumStage {
core/src/main/java/io/legado/app/core/host/readingchartophylacium/ReadingchartophylaciumStats.kt:12:data class ReadingchartophylaciumStats(
core/src/main/java/io/legado/app/core/host/shelfacroterion/ShelfacroterionHost.kt:18:class ShelfacroterionHost {
core/src/main/java/io/legado/app/core/host/shelfacroterion/ShelfacroterionModel.kt:15:data class AcroterionSpec(
core/src/main/java/io/legado/app/core/host/shelfacroterion/ShelfacroterionModel.kt:27:data class AcroterionState(
core/src/main/java/io/legado/app/core/host/shelfacroterion/ShelfacroterionModel.kt:34:sealed interface ShelfacroterionEvent {
core/src/main/java/io/legado/app/core/host/shelfacroterion/ShelfacroterionModel.kt:47:enum class ShelfacroterionMark {
core/src/main/java/io/legado/app/core/host/shelfacroterion/ShelfacroterionModel.kt:68:enum class ShelfacroterionStage {
core/src/main/java/io/legado/app/core/host/shelfacroterion/ShelfacroterionStats.kt:12:data class ShelfacroterionStats(
core/src/test/java/io/legado/app/core/host/inkpararealgar/InkpararealgarHostTest.kt:16:class InkpararealgarHostTest {
core/src/test/java/io/legado/app/core/host/readingchartophylacium/ReadingchartophylaciumHostTest.kt:16:class ReadingchartophylaciumHostTest {
core/src/test/java/io/legado/app/core/host/shelfacroterion/ShelfacroterionHostTest.kt:16:class ShelfacroterionHostTest {
```

命中全部落在本单 12 文件内。

3. 公开符号层：`grep -rEn '\b(AcroterionSpec|AcroterionState|PararealgarSpec|PararealgarState|ChartophylaciumSpec|ChartophylaciumState)\b' core/src app/src | grep -vE 'host/(shelfacroterion|inkpararealgar|readingchartophylacium)/'`

```
（0 行，rc=1）
```

本三包目录之外无任何 Spec / State 公开符号命中。

4. HEAD 跟踪层：`git ls-files "core/src/*/java/io/legado/app/core/host/shelfacroterion/*" "core/src/*/java/io/legado/app/core/host/inkpararealgar/*" "core/src/*/java/io/legado/app/core/host/readingchartophylacium/*"`

```
（0 行，rc=0）
```

新文件尚未入跟踪索引，无在册同名件。

5. green 分支层：`git ls-tree -r --name-only origin/wip/q549-q553-20261129 -- core/src/main/java/io/legado/app/core/host/shelfacroterion core/src/main/java/io/legado/app/core/host/inkpararealgar core/src/main/java/io/legado/app/core/host/readingchartophylacium core/src/test/java/io/legado/app/core/host/shelfacroterion core/src/test/java/io/legado/app/core/host/inkpararealgar core/src/test/java/io/legado/app/core/host/readingchartophylacium`

```
（0 行，rc=0）
```

`origin/wip/q549-q553-20261129` 分支存在（rev-parse = 70cf69731c58803fbdbde6a879ec6dc1198c0fbc），命中为 0 属真无重复，非分支缺失空判。

## §4 闸末行原文

1. `python3 data_scripts/kotlin-syntax-lint.py <12 文件逐文件同批驱动>`

```
KOTLIN-LINT: PASS（12 个文件）
LINT-RC=0
```

取证说明：本轮 12 文件同批驱动未撞超时（未出现前科的 rc=124）；S1 括号配平、S2 条件尾逗号、S3 fontFamily 误挂、S4 模板粘连汉字 / 超档、S5 包归属、S6 internal import、S7 可见性、S8 符号出处均由脚本一次跑完，无 FAIL 行。另人工补扫：无 android / androidx / java.io / java.nio import，无 `System.currentTimeMillis` / `nanoTime` / `Date` 等系统时钟入口；代码内浮点常量统一 `f` 后缀，无 `/ 1.0`、`* 0.5`、`min(1.0, x)` 形态；无后缀小数仅出现在 KDoc 与行内注释。

2. `python3 data_scripts/check-line-budget.py <12 文件>`

```
ShelfacroterionModel.kt                                    light    R=3   有效=29   物理=73   注释密度=103% 溢出=0.09×  IN-BAND
ShelfacroterionHost.kt                                     light    R=1   有效=163  物理=248  注释密度=27% 溢出=0.51×  IN-BAND
ShelfacroterionStats.kt                                    light    R=1   有效=21   物理=35   注释密度=52% 溢出=0.07×  IN-BAND
ShelfacroterionHostTest.kt                                 test     R=1   有效=162  物理=188  注释密度=4% 溢出=0.39×  IN-BAND
InkpararealgarModel.kt                                     light    R=3   有效=29   物理=73   注释密度=103% 溢出=0.09×  IN-BAND
InkpararealgarHost.kt                                      light    R=1   有效=167  物理=250  注释密度=26% 溢出=0.52×  IN-BAND
InkpararealgarStats.kt                                     light    R=1   有效=21   物理=35   注释密度=52% 溢出=0.07×  IN-BAND
InkpararealgarHostTest.kt                                  test     R=1   有效=153  物理=178  注释密度=5% 溢出=0.36×  IN-BAND
ReadingchartophylaciumModel.kt                             light    R=3   有效=29   物理=73   注释密度=103% 溢出=0.09×  IN-BAND
ReadingchartophylaciumHost.kt                              light    R=1   有效=160  物理=248  注释密度=29% 溢出=0.50×  IN-BAND
ReadingchartophylaciumStats.kt                             light    R=1   有效=21   物理=35   注释密度=52% 溢出=0.07×  IN-BAND
ReadingchartophylaciumHostTest.kt                          test     R=1   有效=143  物理=167  注释密度=5% 溢出=0.34×  IN-BAND
LINE-BUDGET: DONE（12 件，超档 0；只报不拦，档位以派单 R 为准）
BUDGET-RC=0
```

12 件全部 IN-BAND，无超档、无 OVER-HARD；有效行 Host 160-167、Test 143-162，均落在 light / test 档内。

3. `python3 data_scripts/check-core-purity.py`

```
✓ core 纯净：4093 个 .kt 无平台/androidx 与 ui 反向依赖
PURITY-RC=0
```

## §5 二阶三阶影响、反例边界与认知成本

### 二阶三阶影响

- 降级锁存粘性：clamped / unbalanced / orangeShift / missing 一旦发生，`degraded` 置位后保持，须 `Reset` 才清；后续参数回到良好区间，阶段仍为 Degraded。这与仓内既有 host 三包同一模型，避免各包阶段语义分叉。二阶影响：上层若把 Degraded 当「当前仍坏」展示，会看到恢复后仍挂降级标；接线单需以 Reset 或显式恢复事件清锁存。
- 幂等比对用钳制前原始值：重交一个被钳回的原始值（如越界下限两次），优先记 clamped 而不是 idempotent；避免「钳制后相等」被误读成无操作。三阶影响：统计口径里 clamped 与 idempotent 互斥，观测打点不可相加解读为两类独立事件。
- 非有限输入进 Failed 后不再接收动作（A/B 浮点入口可达）：NaN / 无穷大直接 `fail()`，后续事件一律 REJECTED；防止脏浮点参与归一计算产出 NaN 过渡污染快照。二阶影响：Failed 是终态，只能靠 Reset 回到 Empty，接线侧需提供复位入口。
- 空态闸门：第一字段（高度 / 矿粉 / 卷盒）未设时，第二字段动作被拒并保持 Empty；防止半套参数算出无意义归一值。
- A 高度为 Int、宽度为 Float；B 矿粉为 Float、日照为 Int；C 两字段全 Int：有限值校验只挂在浮点 setter。三阶影响是后续若给 Int 字段补浮点入口，须先补有限值校验再激活 `fail()`，不要直接复用浮点分支的 NaN 语义。
- C 预留 Failed 分支：Int 输入恒有限，当前无触发路径；三阶影响是若后续在 C 包新增浮点事件，须先补有限值校验再激活 `fail()`。

### 反例边界（≥3）

1. 阈值严格不等：失衡 `高 > 宽×2`、转橙 `日照 > 16`、遗漏 `深度 < 2`，贴边值（宽×2 恰等于高、日照 16、深度 2）不判坏；另一侧高 100/宽 30、日照 20、深度 1 翻态。测试分别锁定 A `60 对 30 不失衡`、B `16 不转橙`、C `2 不遗漏`；A `100 对 30 失衡`、B `20 转橙`、C `1 遗漏` 锁翻态。若未来把比较改成 `≥` / `≤` / 不等号翻转，这六条边界用例翻转。
2. 上下限钳制 inclusive：低于下限钳到下限、高于上限钳到上限，贴边值不计 clamped；越界与贴边是两类不同路径。区间：A 高度 [20,600] / 宽度 [10,300]，B 矿粉 [0,1] / 日照 [0,24]，C 卷盒 [1,240] / 深度 [1,6]。
3. 空态先设第二字段：未设第一字段时发第二字段事件，快照保持 Empty、计 rejected，不写默认规格之外的值（A SetBase、B SetSun、C SetDepth 各一条用例锁定）。
4. Failed 后事件（A/B 浮点入口）：进入 Failed 后再发任何 Set 事件均 REJECTED，`reason` 保留首个非有限输入的描述；C 无此路径，预留未测。
5. Reset 保留累计统计：复位回 Empty，但 `eventTotal` 等计数不清零；空统计 `Empty` 全零，避免 0 被误读成跑过一趟无收口。
6. 上限仍判坏：B 日照钳到 24 仍 > 16，判转橙；钳制归钳制、转橙归转橙，两条判定独立，不因被钳回就豁免坏标记；A 高度钳到 600 仍可能 > 宽×2 失衡，同构。
7. 浮点等值：同参幂等用原始值 `==` 比对；归一后的 closure / yellow / retrieval 只在测试里以 1e-4 容差断言，不做严格等值。

### 认知成本

- 三包结构同构：Spec / State / Event(sealed) / Mark / Stage / Host / Stats 七件套，新接手者读懂一包即可类推另两包；Host 内迁移顺序统一为「事件总数 → Failed/空态拒入 → 有限值校验（仅浮点入口）→ 钳制 → 幂等比对 → 分支计数 → 刷新阶段 → 发布快照」。
- 命名前缀不同形：目录前缀为 `shelfacroterion / inkpararealgar / readingchartophylacium`，包内领域前缀为 `Acroterion / Pararealgar / Chartophylacium`（Host/Stats/Event 用目录前缀，Spec/State/Mark/Stage 用领域前缀）；对照见 §2 锚点表，跨包引用时需按表核对，避免望文生义拼错符号名。
- 统计字段按包取子集：A `unbalancedCount`、B `orangeShiftCount`、C `missingCount`，其余 eventTotal / rejectedCount / clampedCount / idempotentCount / successCount 三包同名同义。

## §6 未验证项

- 编译与单测执行留云端 CI：沙箱禁本地编译（gradlew / gradle / javac / kotlinc 一次未跑），类型解析、可空性、sealed `when` 穷尽性、JUnit 运行期红绿与 48 条断言期望值待测试轮验。
- 静态闸覆盖不到：真类型推断、重载绑定、泛型约束、符号来源表与包归属，只有云端 clean 编译 + 单测能判。
- 接线另单：本层尚无 app/main 生产调用方；接线后回扫静态引用与 orphan 清单。

## §7 交接

1. 三包 Host 尚未接线；后续视觉层 / 装配单接入时分别订阅 `ShelfacroterionHost` / `InkpararealgarHost` / `ReadingchartophylaciumHost`，事件入口统一为 `dispatch(event)`，只读消费 `state` / `stage` / `lastMark` / `stats`。
2. 统计口径与观测打点对齐 §2 末段；`snapshot()` 键名稳定，勿在接线侧改名。
3. 本单未碰避让清单与工作区既有未提交改动；三包之间无 import，后续若需共享规则应下沉公共件，不得反向依赖其他 host 子包。
4. C 的 Failed 预留分支见 §8 第 1 条，激活前先裁输入类型。

## §8 新发现问题

- C `fail()` / `INVALID` / `Failed` 为预留收口，当前无公共输入可达：字段恒为 Int，不存在 NaN / 无穷大入口。｜处置：已处置（Model/Host KDoc 注明预留；与仓内 readingchartophylax 同一做法；后续若接入浮点事件再补有限值校验）。
- 三包含义阈值分散在各 Host 私有伴生常量（失衡倍数 2、转橙 16、遗漏深度 1 与各区间边界），无集中阈值表；后续若要调参需逐包改常量。｜处置：已入队（达到三包以上同构件后再抽公共阈值件，避免过早抽象）。
- 目录前缀与领域前缀不同形（`shelfacroterion` vs `Acroterion`、`inkpararealgar` vs `Pararealgar`、`readingchartophylacium` vs `Chartophylacium`），跨包拼接符号名有拼错风险。｜处置：已处置（§2 锚点表 + §5 认知成本段已写明对照；后续新包沿用同一约定并在派单里注明）。
- A/B 各有一个浮点入口、另一个为 Int，C 全包 Int，有限值校验只落在浮点入口；三包 Host 代码结构同构但入口类型不一致，接线时勿把 A/B 的 NaN 分支套到 C。｜处置：已处置（§5 二阶末条 + §2 口径补充已注明；C 预留分支待裁）。
- `check-float-double-mix.py` 只扫 app 契约层，core/host 三包不在其守卫范围；Float/Double 混算本轮靠人工逐条核对常量 `f` 后缀与 §4 lint 兜底。｜处置：已入队（后续可评估把守卫根扩到 core/host，或在编译闸补一条混算规则）。
- 本单三包目录名互不构成前缀包含，目录层 / HEAD 层 grep 未出现子串误命中；近名既有 `shelfacroter` / `inkrealgar` / `readingchartophylax` 仍在仓内，后续派单命名继续避开词根缩写重叠。｜处置：已处置（§3 第 1/4/5 层已注明本单无过滤口径；命名规则沉淀入派单检查项）。

域: core/host/{shelfacroterion,inkpararealgar,readingchartophylacium}
未验证: 编译+单测，待云端 CI
state: 待验
RECEIPT: W542 | 新建 12 | 测试 48 条 | 判废 0 | 对照组 0
