# 写码-W462 批单：shelfcorridor / inkvine / readingloggia

## §1 范围

- 派单 W462：新建 12 个纯 JVM Kotlin 文件，三包 ×（Model / Host / Stats / Test），三包互不 import，仅用 kotlin 标准库 + org.junit；禁 android / androidx / java.io / java.nio / 系统时钟；单文件 ≤600 行；每包 ≥11 条 @Test；禁 @Ignore 与占位断言。
- 包 A `core/src/main/java/io/legado/app/core/host/shelfcorridor/`：书架过道，按过道宽与双面书架高算取书便利度与是否逼仄。
- 包 B `core/src/main/java/io/legado/app/core/host/inkvine/`：墨藤，按藤蔓圈数与墨干度算盘曲生气与是否枯断。
- 包 C `core/src/main/java/io/legado/app/core/host/readingloggia/`：阅读凉廊，按廊开间与檐出挑算雨天可用度与是否飘雨。
- 未改既有文件；未碰避让清单（core/host 其他子目录、core/text/layout、core/bubble、core/chronicle、core/a2、help/{artifact,bubble}、.gitignore、assets、ForceLayout.kt、docs 既有件）；未本地编译、未 git 写操作、未联网。
- 新建 12 件，合计 1474 行；测试 39 条（每包 13 条）。

### 件清单与物理行数

生产件：
1. `shelfcorridor/ShelfcorridorModel.kt`（73 行）：`CorridorSpec` / `CorridorState` / `ShelfcorridorEvent` / `CorridorMark` / `CorridorStage`。
2. `shelfcorridor/ShelfcorridorHost.kt`（231 行）：过道状态机迁移器。
3. `shelfcorridor/ShelfcorridorStats.kt`（35 行）：计数只读快照 + `Empty` 兜底。
4. `inkvine/InkvineModel.kt`（72 行）：`VineSpec` / `VineState` / `InkvineEvent` / `VineMark` / `VineStage`。
5. `inkvine/InkvineHost.kt`（227 行）：墨藤状态机迁移器。
6. `inkvine/InkvineStats.kt`（35 行）：计数只读快照 + `Empty` 兜底。
7. `readingloggia/ReadingloggiaModel.kt`（73 行）：`LoggiaSpec` / `LoggiaState` / `ReadingloggiaEvent` / `LoggiaMark` / `LoggiaStage`。
8. `readingloggia/ReadingloggiaHost.kt`（231 行）：凉廊状态机迁移器。
9. `readingloggia/ReadingloggiaStats.kt`（35 行）：计数只读快照 + `Empty` 兜底。

测试件：
10. `shelfcorridor/ShelfcorridorHostTest.kt`（154 行，13 @Test）。
11. `inkvine/InkvineHostTest.kt`（154 行，13 @Test）。
12. `readingloggia/ReadingloggiaHostTest.kt`（154 行，13 @Test）。

## §2 契约（判据 ↔ 文件:行）

### 包 A shelfcorridor（Host：`core/src/main/java/io/legado/app/core/host/shelfcorridor/ShelfcorridorHost.kt`）

- ① aisleWidthMm 钳到 [500, 2000]，越界计 clamped：常量 `AISLE_MIN/AISLE_MAX` 见 Host.kt:27-30；钳制 Host.kt:107。
- ② shelfHeightMm 钳到 [900, 2400]，越界计 clamped：常量 `HEIGHT_MIN/HEIGHT_MAX` 见 Host.kt:33-36；钳制 Host.kt:150。
- ③ reachComfort = min(1, (宽−500)/1500×0.6 + (1 − 高/2400)×0.4)，钳到 [0,1]：Host.kt:226-229 `computeComfort()`。
- ④ reachComfort < 0.25 时 cramped=true 计 cramped：阈值 Host.kt:42；判定 Host.kt:120、162；快照置位 Host.kt:220。
- ⑤ 同 aisle+height 幂等计 idempotent：原始值留档 Host.kt:109-110、151-152；分支 Host.kt:125-127、167-169。
- ⑥ 四态 Ready / Degraded（clamped/cramped）/ Empty（未设过道宽）/ Failed：`refreshStage()` Host.kt:191-196；Stage 枚举 Model.kt:68。
- 模型锚点：`CorridorSpec` Model.kt:15；`CorridorState` Model.kt:27；`ShelfcorridorEvent` Model.kt:34（`SetAisle` :37、`SetHeight` :40、`Reset` data object :42）；`CorridorMark` Model.kt:47。
- 统计锚点：`snapshot()` Stats.kt:22；`companion object { val Empty }` Stats.kt:33。

### 包 B inkvine（Host：`core/src/main/java/io/legado/app/core/host/inkvine/InkvineHost.kt`）

- ① tendrilTurns 钳到 [2, 10]，越界计 clamped：常量 `TURNS_MIN/TURNS_MAX` Host.kt:27-30；钳制 Host.kt:103。
- ② inkDryness 钳到 [0, 1]，越界计 clamped：常量 `DRY_MIN/DRY_MAX` Host.kt:33-36；钳制 Host.kt:146。
- ③ vitality = min(1, 圈数/10×0.5 + (1 − 干度)×0.5)，钳到 [0,1]：Host.kt:222-225 `computeVitality()`。
- ④ vitality < 0.3 时 brittle=true 计 brittle：阈值 Host.kt:42；判定 Host.kt:116、158；快照置位 Host.kt:216。
- ⑤ 同 turns+dryness 幂等计 idempotent：原始值留档 Host.kt:105-106、147-148；分支 Host.kt:121-123、163-165。
- ⑥ 四态 Ready / Degraded（clamped/brittle）/ Empty（未设圈数）/ Failed：`refreshStage()` Host.kt:187-192；Stage 枚举 Model.kt:67。
- 模型锚点：`VineSpec` Model.kt:14；`VineState` Model.kt:26；`InkvineEvent` Model.kt:33（`SetTurns` :36、`SetDryness` :39、`Reset` data object :41）；`VineMark` Model.kt:46。
- 统计锚点：`snapshot()` Stats.kt:22；`Empty` Stats.kt:33。

### 包 C readingloggia（Host：`core/src/main/java/io/legado/app/core/host/readingloggia/ReadingloggiaHost.kt`）

- ① bayWidthDp 钳到 [300, 1200]，越界计 clamped：常量 `BAY_MIN/BAY_MAX` Host.kt:27-30；钳制 Host.kt:107。
- ② eaveOverhangDp 钳到 [0, 500]，越界计 clamped：常量 `EAVE_MIN/EAVE_MAX` Host.kt:33-36；钳制 Host.kt:150。
- ③ rainReady = min(1, 出挑/500×0.8 + (1 − 开间/1200)×0.2)，钳到 [0,1]：Host.kt:226-229 `computeRainReady()`。
- ④ rainReady < 0.3 时 splashed=true 计 splashed：阈值 Host.kt:42；判定 Host.kt:120、162；快照置位 Host.kt:220。
- ⑤ 同 bay+eave 幂等计 idempotent：原始值留档 Host.kt:109-110、151-152；分支 Host.kt:125-127、167-169。
- ⑥ 四态 Ready / Degraded（clamped/splashed）/ Empty（未设开间）/ Failed：`refreshStage()` Host.kt:191-196；Stage 枚举 Model.kt:68。
- 模型锚点：`LoggiaSpec` Model.kt:15；`LoggiaState` Model.kt:27；`ReadingloggiaEvent` Model.kt:34（`SetBay` :37、`SetEave` :40、`Reset` data object :42）；`LoggiaMark` Model.kt:47。
- 统计锚点：`snapshot()` Stats.kt:22；`Empty` Stats.kt:33。

### 口径补充

- 钳制计数只在成功路径记一次；NaN / 无穷大直接进 Failed（`fail()` Host.kt:208），不计 clamped；空态下第二字段动作被拒（`reject()` Host.kt:202），不计成功。
- Stats 为 data class，未手写 `copy/equals/hashCode/toString`；伴生对象只放 `val Empty`，无嵌套类。
- 测试 import 的 Host 类名与 main 的 `class ShelfcorridorHost` / `class InkvineHost` / `class ReadingloggiaHost` 逐字一致；`Reset` 以 `XxxEvent.Reset`（不带括号）引用。

## §3 查重五层（命令原文 + 输出）

1. 目录层：`find core app -type d | grep -iE 'shelfcorridor|inkvine|readingloggia'`

```
core/src/main/java/io/legado/app/core/host/inkvine
core/src/main/java/io/legado/app/core/host/readingloggia
core/src/main/java/io/legado/app/core/host/shelfcorridor
core/src/test/java/io/legado/app/core/host/inkvine
core/src/test/java/io/legado/app/core/host/readingloggia
core/src/test/java/io/legado/app/core/host/shelfcorridor
```

均为本单新建 main/test 目录，无同名既有目录。

2. 类名层：`grep -rn 'class ShelfcorridorHost\|class InkvineHost\|class ReadingloggiaHost\|class CorridorSpec\|class VineSpec\|class LoggiaSpec' core/src app/src`

```
core/src/main/java/io/legado/app/core/host/inkvine/InkvineHost.kt:23:class InkvineHost {
core/src/main/java/io/legado/app/core/host/inkvine/InkvineModel.kt:14:data class VineSpec(
core/src/main/java/io/legado/app/core/host/readingloggia/ReadingloggiaHost.kt:23:class ReadingloggiaHost {
core/src/main/java/io/legado/app/core/host/readingloggia/ReadingloggiaModel.kt:15:data class LoggiaSpec(
core/src/main/java/io/legado/app/core/host/shelfcorridor/ShelfcorridorHost.kt:23:class ShelfcorridorHost {
core/src/main/java/io/legado/app/core/host/shelfcorridor/ShelfcorridorModel.kt:15:data class CorridorSpec(
core/src/test/java/io/legado/app/core/host/inkvine/InkvineHostTest.kt:16:class InkvineHostTest {
core/src/test/java/io/legado/app/core/host/readingloggia/ReadingloggiaHostTest.kt:16:class ReadingloggiaHostTest {
core/src/test/java/io/legado/app/core/host/shelfcorridor/ShelfcorridorHostTest.kt:16:class ShelfcorridorHostTest {
```

命中全部落在本单 12 文件内。

3. 公开符号层：`grep -rn 'ShelfcorridorHost\|InkvineHost\|ReadingloggiaHost\|CorridorSpec\|CorridorState\|VineSpec\|VineState\|LoggiaSpec\|LoggiaState\|ShelfcorridorEvent\|InkvineEvent\|ReadingloggiaEvent\|CorridorMark\|VineMark\|LoggiaMark\|CorridorStage\|VineStage\|LoggiaStage\|ShelfcorridorStats\|InkvineStats\|ReadingloggiaStats' core/src app/src | grep -v 'host/shelfcorridor/\|host/inkvine/\|host/readingloggia/'`

```
（0 行，rc=1）
```

本三包目录之外无任何公开符号命中。

4. HEAD 跟踪层：`git ls-tree -r --name-only HEAD | grep -iE 'host/shelfcorridor|host/inkvine|host/readingloggia|Shelfcorridor|Inkvine|Readingloggia'`

```
（0 行，rc=1）
```

5. green 分支层：`git ls-tree -r --name-only origin/green | grep -iE 'host/shelfcorridor|host/inkvine|host/readingloggia|Shelfcorridor|Inkvine|Readingloggia'`

```
（0 行，rc=1）
```

## §4 四闸末行原文

1. `python3 data_scripts/kotlin-syntax-lint.py <12 文件>`

```
KOTLIN-LINT: PASS（12 个文件）
LINT_RC=0
```

取证说明：本仓满槽并发下 lint 需全仓建声明表，单次前台跑曾撞 110s 超时（rc=124）；改为后台延长窗口复跑，末行为真实输出，12 文件无 FAIL 行。

2. `python3 data_scripts/check-core-purity.py`

```
✓ core 纯净：3109 个 .kt 无平台/androidx 与 ui 反向依赖
PURITY_RC=0
```

3. `python3 data_scripts/check-orphan-entries.py --list`

```
扫描声明 19 个；无外部引用 0 个：
ORPHAN_RC=0
```

口径点明：该脚本默认根为 astro/ 与 host/Sky*，本三包不在其扫描范围，此 PASS 近乎空判；本单公开符号外部 0 命中已由 §3 第 3 层自核（未接线里程碑状态）。

4. `python3 data_scripts/check-line-budget.py <12 文件>`

```
LINE-BUDGET: DONE（12 件，超档 0；只报不拦，档位以派单 R 为准）
BUDGET_RC=0
```

12 件全部 IN-BAND（Host 有效行 163-167、物理 227-231；Model 物理 72-73；Stats 物理 35；Test 物理 152-154）。

## §5 二阶三阶影响、反例边界与认知成本

### 二阶三阶影响

- 降级锁存粘性：clamped / cramped / brittle / splashed 一旦发生，`degraded` 置位后保持，须 `Reset` 才清；后续参数回到良好区间，阶段仍为 Degraded。这与仓内既有 host 三包（inkrock / inkplum / readingbower）同一模型，避免各包阶段语义分叉。二阶影响：上层若把 Degraded 当「当前仍坏」展示，会看到恢复后仍挂降级标；接线单需以 Reset 或显式恢复事件清锁存。
- 幂等比对用钳制前原始值：重交一个被钳回的原始值（如越界下限两次），优先记 clamped 而不是 idempotent；避免「钳制后相等」被误读成无操作。三阶影响：统计口径里 clamped 与 idempotent 互斥，观测打点不可相加解读为两类独立事件。
- 非有限输入进 Failed 后不再接收动作：NaN / 无穷大直接 `fail()`，后续事件一律 REJECTED；防止脏浮点参与归一计算产出 NaN 便利度污染快照。二阶影响：Failed 是终态，只能靠 Reset 回到 Empty，接线侧需提供复位入口。
- 空态闸门：第一字段（过道宽 / 圈数 / 开间）未设时，第二字段动作被拒并保持 Empty；防止半套参数算出无意义归一值。

### 反例边界（≥3）

1. 阈值严格小于：便利度 / 生气 / 可用度恰好等于阈值（0.25 / 0.3 / 0.3）时不判坏，测试分别锁定 A `1125f,2400f→0.25`、B `2,0.6f→0.3`、C `1200f,187.5f→0.3`；若未来把比较改成 `≤`，这三条边界用例翻转。
2. 上下限钳制：低于下限钳到下限、高于上限钳到上限，边界 inclusive（500/2000、900/2400、2/10、0/1、300/1200、0/500）；越界与贴边是两类不同路径，贴边不计 clamped。
3. 空态先设第二字段：未设第一字段时发第二字段事件，快照保持 Empty、计 rejected，不写默认规格之外的值。
4. Failed 后事件：进入 Failed 后再发任何 Set 事件均 REJECTED，`reason` 保留首个非有限输入的描述。
5. Reset 保留累计统计：复位回 Empty，但 `eventTotal` 等计数不清零；空统计 `Empty` 全零，避免 0 被误读成跑过一趟无收口。
6. 浮点等值：同参幂等用原始 `Float ==` 比对；归一后的便利度 / 生气 / 可用度只在测试里以 1e-4 容差断言，不做严格等值。

### 认知成本

- 三包结构同构：Spec / State / Event(sealed) / Mark / Stage / Host / Stats 七件套，新接手者读懂一包即可类推另两包；Host 内迁移顺序统一为「事件总数 → Failed/空态拒入 → 有限值校验 → 钳制 → 幂等比对 → 分支计数 → 刷新阶段 → 发布快照」。
- 命名前缀不同形：目录前缀为 `shelfcorridor / inkvine / readingloggia`，包内领域前缀为 `Corridor / Vine / Loggia`（Host/Stats/Event 用目录前缀，Spec/State/Mark/Stage 用领域前缀）；对照见 §2 锚点表，跨包引用时需按表核对，避免望文生义拼错符号名。
- 统计字段按包取子集：A `crampedCount`、B `brittleCount`、C `splashedCount`，其余 eventTotal / rejectedCount / clampedCount / idempotentCount / successCount 三包同名同义。

## §6 未验证项

- 编译与单测执行留云端 CI：沙箱禁本地编译（gradlew / gradle / javac / kotlinc 一次未跑），类型解析、可空性、JUnit 运行期红绿与 39 条断言期望值待测试轮验。
- 静态闸覆盖不到：真类型推断、重载绑定、sealed `when` 穷尽性、泛型约束，只有云端 clean 编译 + `testAppDebugUnitTest` 能判。
- 接线另单：本层尚无 app/main 生产调用方；orphan 默认根不覆盖 core 目录，接线后回扫静态引用。

## §7 交接

1. 三包 Host 尚未接线；后续视觉层 / 装配单接入时分别订阅 `ShelfcorridorHost` / `InkvineHost` / `ReadingloggiaHost`，事件入口统一为 `dispatch(event)`，只读消费 `state` / `stage` / `lastMark` / `stats`。
2. 统计口径与观测打点对齐 §2 末段；`snapshot()` 键名稳定，勿在接线侧改名。
3. 本单未碰避让清单与工作区既有未提交改动；三包之间无 import，后续若需共享规则应下沉公共件，不得反向依赖其他 host 子包。
4. 凉廊 Ready 可达性问题见 §8 第 1 条，接线前需先裁锁存模型。

## §8 新发现问题

- 凉廊 Ready 阶段在粘性降级锁存 + 默认出挑 0 下不可达：首条 `SetBay` 事件在出挑默认 0 时可用度 ≤0.15，必然判 splashed 置 degraded；此后即使出挑补满，锁存不清，阶段停在 Degraded。A/B 两包默认第二字段 favorable（墨积 0 / 干度 0）无此问题。｜处置：待裁（候选：条件重算 Degraded，或默认出挑取上限，或接线侧 Reset 后再喂参数）。
- lint 脚本全仓建声明表在满槽并发下前台易超时（rc=124）：本次 12 文件需后台延长窗口约 3 分钟才返回；逐文件驱动同样重复建表，未省掉冷启动成本。｜处置：已入队（后续可考虑声明表落盘缓存，避免每次进程重建）。
- 目录前缀与领域前缀不同形（`readingloggia` vs `Loggia`），跨包拼接符号名有拼错风险。｜处置：已处置（§2 锚点表 + §5 认知成本段已写明对照；后续新包沿用同一约定并在派单里注明）。
- 三包含义阈值分散在 Host 私有伴生常量（0.25 / 0.3 / 0.3），无集中阈值表；后续若要调参需逐包改常量。｜处置：已入队（达到三包以上同构件后再抽公共阈值件，避免过早抽象）。

域: core/host/{shelfcorridor,inkvine,readingloggia}
未验证: 编译+单测，待 green-next
state: 待验
RECEIPT: W462 | 新建 12 | 测试 39 条 | 判废 0 | 对照组 0
