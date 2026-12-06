# 写码-W515 批单：shelfcavetto / inklapis / readingexedra

## §1 范围

- 派单 W515：新建 12 个纯 JVM Kotlin 文件，三包 ×（Model / Host / Stats / Test），三包互不 import，仅用 kotlin 标准库 + org.junit；禁 android / androidx / java.io / java.nio / 系统时钟；单文件 ≤600 行；每包 ≥11 条 @Test；禁 @Ignore 与占位断言。
- 包 A `core/src/main/java/io/legado/app/core/host/shelfcavetto/`：凹弧线脚（cavetto），按弧半径与出挑深度算阴影层次与是否啃边。
- 包 B `core/src/main/java/io/legado/app/core/host/inklapis/`：青金墨，按矿粉粒径与胶量比例算闪烁度与是否沉底。
- 包 C `core/src/main/java/io/legado/app/core/host/readingexedra/`：阅读半圆座谈室（exedra），按座位数与壁龛进深算交谈私密度与是否串音。
- 未改既有文件；未碰避让清单（core/host 其他子目录、core/text/layout、core/bubble、core/chronicle、core/a2、help/{artifact,bubble}、.gitignore、assets、ForceLayout.kt、docs 既有件）；未本地编译、未 git 写操作、未联网。
- 新建 12 件，合计 1656 行；测试 51 条（A 17、B 18、C 16）。

### 件清单与物理行数

生产件：
1. `shelfcavetto/ShelfcavettoModel.kt`（72 行）：`CavettoSpec` / `CavettoState` / `ShelfcavettoEvent` / `ShelfcavettoMark` / `ShelfcavettoStage`。
2. `shelfcavetto/ShelfcavettoHost.kt`（262 行）：凹弧线脚状态机迁移器。
3. `shelfcavetto/ShelfcavettoStats.kt`（35 行）：计数只读快照 + `Empty` 兜底。
4. `inklapis/InklapisModel.kt`（72 行）：`LapisSpec` / `LapisState` / `InklapisEvent` / `InklapisMark` / `InklapisStage`。
5. `inklapis/InklapisHost.kt`（257 行）：青金墨状态机迁移器。
6. `inklapis/InklapisStats.kt`（35 行）：计数只读快照 + `Empty` 兜底。
7. `readingexedra/ReadingexedraModel.kt`（72 行）：`ExedraSpec` / `ExedraState` / `ReadingexedraEvent` / `ReadingexedraMark` / `ReadingexedraStage`。
8. `readingexedra/ReadingexedraHost.kt`（251 行）：座谈室状态机迁移器。
9. `readingexedra/ReadingexedraStats.kt`（35 行）：计数只读快照 + `Empty` 兜底。

测试件：
10. `shelfcavetto/ShelfcavettoHostTest.kt`（189 行，17 @Test）。
11. `inklapis/InklapisHostTest.kt`（198 行，18 @Test）。
12. `readingexedra/ReadingexedraHostTest.kt`（178 行，16 @Test）。

## §2 契约（判据 ↔ 文件:行）

### 包 A shelfcavetto（Host：`core/src/main/java/io/legado/app/core/host/shelfcavetto/ShelfcavettoHost.kt`）

- ① radiusMm 钳到 [3, 60]，越界计 clamped：常量 `RADIUS_MIN/RADIUS_MAX` 见 Host.kt:27、30；钳制 Host.kt:137。
- ② projectionMm 钳到 [2, 40]，越界计 clamped：常量 `PROJ_MIN/PROJ_MAX` 见 Host.kt:33、36；钳制 Host.kt:183。
- ③ shading = min(1, 半径/60×0.5 + 出挑/40×0.5)，钳到 [0,1]：Host.kt:207-211 `recomputeShading()`。
- ④ projectionMm > radiusMm 时 nicked=true 计 nicked：判定 Host.kt:141、187；快照置位 Host.kt:258。
- ⑤ 同半径同出挑幂等计 idempotent：原始值留档 Host.kt:100、103；分支 Host.kt:129、175。
- ⑥ 四态 Ready / Degraded（clamped/nicked）/ Empty（未设弧半径）/ Failed：`refreshStage()` Host.kt:230-235；Stage 枚举 Model.kt:67。
- 模型锚点：`CavettoSpec` Model.kt:14；`CavettoState` Model.kt:26；`ShelfcavettoEvent` Model.kt:33（`SetRadius` :36、`SetProjection` :39、`Reset` data object :42）；`ShelfcavettoMark` Model.kt:46。
- 统计锚点：`snapshot()` Stats.kt:22；`companion object { val Empty }` Stats.kt:33。

### 包 B inklapis（Host：`core/src/main/java/io/legado/app/core/host/inklapis/InklapisHost.kt`）

- ① particleMicron 钳到 [0.5, 60]，越界计 clamped：常量 `PARTICLE_MIN/PARTICLE_MAX` Host.kt:27、30；钳制 Host.kt:137。
- ② binderRatio 钳到 [0, 1]，越界计 clamped：常量 `BINDER_MIN/BINDER_MAX` Host.kt:39、42；钳制 Host.kt:178。
- ③ sparkle = min(1, (60-粒径)/59.5×0.6 + 胶量×0.4)，钳到 [0,1]：Host.kt:202-206 `recomputeSparkle()`。
- ④ binderRatio < 0.2 时 settled=true 计 settled：阈值 `SETTLE_GATE` Host.kt:54；判定 Host.kt:142、182；快照置位 Host.kt:253。
- ⑤ 同粒径同胶量幂等计 idempotent：原始值留档 Host.kt:100、103；分支 Host.kt:129、170。
- ⑥ 四态 Ready / Degraded（clamped/settled）/ Empty（未设粒径）/ Failed：`refreshStage()` Host.kt:225-230；Stage 枚举 Model.kt:67。
- 模型锚点：`LapisSpec` Model.kt:14；`LapisState` Model.kt:26；`InklapisEvent` Model.kt:33（`SetParticle` :36、`SetBinder` :39、`Reset` data object :42）；`InklapisMark` Model.kt:46。
- 统计锚点：`snapshot()` Stats.kt:22；`Empty` Stats.kt:33。

### 包 C readingexedra（Host：`core/src/main/java/io/legado/app/core/host/readingexedra/ReadingexedraHost.kt`）

- ① seatCount 钳到 [2, 24]，越界计 clamped：常量 `SEAT_MIN/SEAT_MAX` Host.kt:27、30；钳制 Host.kt:136。
- ② alcoveDepthMm 钳到 [300, 3000]，越界计 clamped：常量 `DEPTH_MIN/DEPTH_MAX` Host.kt:39、42；钳制 Host.kt:172。
- ③ privacy = min(1, 座位/24×0.4 + 进深/3000×0.6)，钳到 [0,1]：Host.kt:196-200 `recomputePrivacy()`。
- ④ alcoveDepthMm < 500 时 crosstalk=true 计 crosstalk：阈值 `CROSSTALK_GATE` Host.kt:57；判定 Host.kt:141、176；快照置位 Host.kt:247。
- ⑤ 同座位同进深幂等计 idempotent：原始值留档 Host.kt:103、106；分支 Host.kt:128、164。
- ⑥ 四态 Ready / Degraded（clamped/crosstalk）/ Empty（未设座位）/ Failed：`refreshStage()` Host.kt:219-224；Stage 枚举 Model.kt:67。
- 模型锚点：`ExedraSpec` Model.kt:14；`ExedraState` Model.kt:26；`ReadingexedraEvent` Model.kt:33（`SetSeats` :36、`SetDepth` :39、`Reset` data object :42）；`ReadingexedraMark` Model.kt:46。
- 统计锚点：`snapshot()` Stats.kt:22；`Empty` Stats.kt:33。

### 口径补充

- 钳制计数只在成功路径记一次；NaN / 无穷大直接进 Failed（`fail()` A Host.kt:247、B Host.kt:242），不计 clamped；空态下第二字段动作被拒（`reject()` A Host.kt:241、B Host.kt:236、C Host.kt:230），不计成功。
- Stats 为 data class，未手写 `copy/equals/hashCode/toString`；伴生对象只放 `val Empty`，无嵌套类。
- 测试 import 的 Host 类名与 main 的 `class ShelfcavettoHost` / `class InklapisHost` / `class ReadingexedraHost` 逐字一致；`Reset` 以 `XxxEvent.Reset`（不带括号）引用。
- 包 C 两个字段恒为 Int，无非法浮点入口；`fail()` / `INVALID` / `Failed` 为对齐三包四态契约的预留收口，当前公共事件不可达（KDoc 已注明）。
- 归因口径：A 啃边由半径、出挑两维度共同决定，两个事件分支建立标记时均计 nickedCount；B 沉底只归胶量维度、C 串音只归进深维度，第一字段事件只回读快照标记，不重复累计计数。

## §3 查重五层（命令原文 + 输出）

1. 目录层：`find core app -type d | grep -iE 'shelfcavetto|inklapis|readingexedra'`

```
core/src/main/java/io/legado/app/core/host/inklapis
core/src/main/java/io/legado/app/core/host/readingexedra
core/src/main/java/io/legado/app/core/host/shelfcavetto
core/src/test/java/io/legado/app/core/host/inklapis
core/src/test/java/io/legado/app/core/host/readingexedra
core/src/test/java/io/legado/app/core/host/shelfcavetto
```

均为本单新建 main/test 目录，无同名既有目录。

2. 类名层：`grep -rn 'class ShelfcavettoHost\|class InklapisHost\|class ReadingexedraHost\|class CavettoSpec\|class LapisSpec\|class ExedraSpec' core/src app/src`

```
core/src/main/java/io/legado/app/core/host/inklapis/InklapisHost.kt:23:class InklapisHost {
core/src/main/java/io/legado/app/core/host/inklapis/InklapisModel.kt:14:data class LapisSpec(
core/src/main/java/io/legado/app/core/host/readingexedra/ReadingexedraHost.kt:23:class ReadingexedraHost {
core/src/main/java/io/legado/app/core/host/readingexedra/ReadingexedraModel.kt:14:data class ExedraSpec(
core/src/main/java/io/legado/app/core/host/shelfcavetto/ShelfcavettoHost.kt:23:class ShelfcavettoHost {
core/src/main/java/io/legado/app/core/host/shelfcavetto/ShelfcavettoModel.kt:14:data class CavettoSpec(
core/src/test/java/io/legado/app/core/host/inklapis/InklapisHostTest.kt:16:class InklapisHostTest {
core/src/test/java/io/legado/app/core/host/readingexedra/ReadingexedraHostTest.kt:16:class ReadingexedraHostTest {
core/src/test/java/io/legado/app/core/host/shelfcavetto/ShelfcavettoHostTest.kt:16:class ShelfcavettoHostTest {
```

命中全部落在本单 12 文件内。

3. 公开符号层：`grep -rn 'ShelfcavettoHost\|InklapisHost\|ReadingexedraHost\|CavettoSpec\|CavettoState\|LapisSpec\|LapisState\|ExedraSpec\|ExedraState\|ShelfcavettoEvent\|InklapisEvent\|ReadingexedraEvent\|ShelfcavettoMark\|InklapisMark\|ReadingexedraMark\|ShelfcavettoStage\|InklapisStage\|ReadingexedraStage\|ShelfcavettoStats\|InklapisStats\|ReadingexedraStats' core/src app/src | grep -v 'host/shelfcavetto/\|host/inklapis/\|host/readingexedra/'`

```
（0 行，rc=1）
```

本三包目录之外无任何公开符号命中。

4. HEAD 跟踪层：`git ls-tree -r --name-only HEAD | grep -iE 'host/shelfcavetto|host/inklapis|host/readingexedra|Shelfcavetto|Inklapis|Readingexedra'`

```
（0 行，rc=1）
```

5. green 分支层：`git ls-tree -r --name-only origin/green | grep -iE 'host/shelfcavetto|host/inklapis|host/readingexedra|Shelfcavetto|Inklapis|Readingexedra'`

```
（0 行，rc=1）
```

## §4 四闸末行原文

1. `python3 data_scripts/kotlin-syntax-lint.py <12 文件>`

```
KOTLIN-LINT: PASS（12 个文件）
LINT_RC=0
```

取证说明：本仓满槽并发下 lint 需全仓建声明表，前台曾撞超时（rc=124）前科；本次 12 文件在后台窗口内返回 PASS，无 FAIL 行、未撞 124。

2. `python3 data_scripts/check-core-purity.py`

```
✓ core 纯净：3754 个 .kt 无平台/androidx 与 ui 反向依赖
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

12 件全部 IN-BAND（Host 物理 251-262；Model 物理 72；Stats 物理 35；Test 物理 178-198）。

## §5 二阶三阶影响、反例边界与认知成本

### 二阶三阶影响

- 降级锁存粘性：clamped / nicked / settled / crosstalk 一旦发生，`degraded` 置位后保持，须 `Reset` 才清；后续参数回到良好区间，阶段仍为 Degraded。这与仓内既有 host 三包同一模型，避免各包阶段语义分叉。二阶影响：上层若把 Degraded 当「当前仍坏」展示，会看到恢复后仍挂降级标；接线单需以 Reset 或显式恢复事件清锁存。
- 幂等比对用钳制前原始值：重交一个被钳回的原始值（如越界下限两次），优先记 clamped 而不是 idempotent；避免「钳制后相等」被误读成无操作。三阶影响：统计口径里 clamped 与 idempotent 互斥，观测打点不可相加解读为两类独立事件。
- 非有限输入进 Failed 后不再接收动作（A/B 包）：NaN / 无穷大直接 `fail()`，后续事件一律 REJECTED；防止脏浮点参与归一计算产出 NaN 层次污染快照。二阶影响：Failed 是终态，只能靠 Reset 回到 Empty，接线侧需提供复位入口。
- 空态闸门：第一字段（弧半径 / 粒径 / 座位数）未设时，第二字段动作被拒并保持 Empty；防止半套参数算出无意义归一值。
- 包 C 预留 Failed 分支：Int 输入恒有限，当前无触发路径；三阶影响是若后续在 C 包新增浮点事件，须先补有限值校验再激活 `fail()`，不要直接复用 A/B 的 NaN 分支语义。
- 归一权重拆分：A 半径/出挑各 0.5，B 粒径 0.6 / 胶量 0.4，C 座位 0.4 / 进深 0.6；权重常量收口在各 Host 私有伴生件，接线侧不可从外部改权重，调参需改本包常量。

### 反例边界（≥3）

1. 阈值严格不等：啃边 `projection > radius`、沉底 `binder < 0.2`、串音 `depth < 500`，贴边值（出挑等于半径、胶量 0.2、进深 500）不判坏；测试分别锁定 A `20,20→不 nicked`、B `0.5 粒径,0.2 胶量→不 settled`、C `12 座,500mm→不 crosstalk`；若未来把比较改成 `≥` / `≤`，这三条边界用例翻转。
2. 上下限钳制 inclusive：低于下限钳到下限、高于上限钳到上限，贴边值不计 clamped；越界与贴边是两类不同路径。区间：A [3,60] / [2,40]，B [0.5,60] / [0,1]，C [2,24] / [300,3000]。
3. 空态先设第二字段：未设第一字段时发第二字段事件，快照保持 Empty、计 rejected，不写默认规格之外的值（A SetProjection、B SetBinder、C SetDepth 各一条用例锁定）。
4. Failed 后事件（A/B）：进入 Failed 后再发任何 Set 事件均 REJECTED，`reason` 保留首个非有限输入的描述；C 包无此路径，预留未测。
5. Reset 保留累计统计：复位回 Empty，但 `eventTotal` 等计数不清零；空统计 `Empty` 全零，避免 0 被误读成跑过一趟无收口。
6. 浮点等值：同参幂等用原始 `Float ==` 比对；归一后的层次 / 闪烁度 / 私密度只在测试里以 1e-4（边界用例 1e-3）容差断言，不做严格等值。

### 认知成本

- 三包结构同构：Spec / State / Event(sealed) / Mark / Stage / Host / Stats 七件套，新接手者读懂一包即可类推另两包；Host 内迁移顺序统一为「事件总数 → Failed/空态拒入 → 有限值校验 → 钳制 → 幂等比对 → 分支计数 → 刷新阶段 → 发布快照」。
- 命名前缀不同形：目录前缀为 `shelfcavetto / inklapis / readingexedra`，包内领域前缀为 `Cavetto / Lapis / Exedra`（Host/Stats/Event 用目录前缀，Spec/State/Mark/Stage 用领域前缀）；对照见 §2 锚点表，跨包引用时需按表核对，避免望文生义拼错符号名。
- 统计字段按包取子集：A `nickedCount`、B `settledCount`、C `crosstalkCount`，其余 eventTotal / rejectedCount / clampedCount / idempotentCount / successCount 三包同名同义。

## §6 未验证项

- 编译与单测执行留云端 CI：沙箱禁本地编译（gradlew / gradle / javac / kotlinc 一次未跑），类型解析、可空性、JUnit 运行期红绿与 51 条断言期望值待测试轮验。
- 静态闸覆盖不到：真类型推断、重载绑定、sealed `when` 穷尽性、泛型约束，只有云端 clean 编译 + `testAppDebugUnitTest` 能判。
- 接线另单：本层尚无 app/main 生产调用方；orphan 默认根不覆盖 core 目录，接线后回扫静态引用。

## §7 交接

1. 三包 Host 尚未接线；后续视觉层 / 装配单接入时分别订阅 `ShelfcavettoHost` / `InklapisHost` / `ReadingexedraHost`，事件入口统一为 `dispatch(event)`，只读消费 `state` / `stage` / `lastMark` / `stats`。
2. 统计口径与观测打点对齐 §2 末段；`snapshot()` 键名稳定，勿在接线侧改名。
3. 本单未碰避让清单与工作区既有未提交改动；三包之间无 import，后续若需共享规则应下沉公共件，不得反向依赖其他 host 子包。
4. 包 C 的 Failed 预留分支见 §8 第 1 条，激活前先裁输入类型。

## §8 新发现问题

- 包 C `fail()` / `INVALID` / `Failed` 为预留收口，当前无公共输入可达：两字段恒为 Int，不存在 NaN / 无穷大入口。｜处置：已处置（Model/Host KDoc 注明预留；与仓内 readingpinacotheca 同一做法；后续若接入浮点事件再补有限值校验）。
- lint 脚本全仓建声明表在满槽并发下前台易超时（rc=124 前科）：本次 12 文件后台窗口内返回 PASS，未撞超时；逐文件驱动同样重复建表，省不掉冷启动成本。｜处置：已入队（后续可考虑声明表落盘缓存，避免每次进程重建）。
- 三包含义阈值分散在各 Host 私有伴生常量（啃边出挑>半径、沉底 0.2、串音 500mm），无集中阈值表；后续若要调参需逐包改常量。｜处置：已入队（达到三包以上同构件后再抽公共阈值件，避免过早抽象）。
- 目录前缀与领域前缀不同形（`readingexedra` vs `Exedra`），跨包拼接符号名有拼错风险。｜处置：已处置（§2 锚点表 + §5 认知成本段已写明对照；后续新包沿用同一约定并在派单里注明）。
- 啃边/沉底/串音计数归因口径三包不完全一致：A 啃边受两维度共同影响、两分支都计数；B/C 坏标记只归第二维度事件计数。｜处置：待裁（若观测打点要按「坏标记事件数」统一口径，需另单明确归因规则；本单按既有仓内两种参考做法分别落地）。

域: core/host/{shelfcavetto,inklapis,readingexedra}
未验证: 编译+单测，待 green-next
state: 待验
RECEIPT: W515 | 新建 12 | 测试 51 条 | 判废 0 | 对照组 0
