# 写码-W518 批单：shelfnecking / inkmadder / readingstoa

## §1 范围

- 派单 W518：新建 12 个纯 JVM Kotlin 文件，三包 ×（Model / Host / Stats / Test），三包互不 import，仅用 kotlin 标准库 + org.junit；禁 android / androidx / java.io / java.nio / 系统时钟；单文件 ≤600 行；每包 ≥11 条 @Test；禁 @Ignore 与占位断言。
- 包 A `core/src/main/java/io/legado/app/core/host/shelfnecking/`：柱颈箍（necking），按颈高与箍数算收分过渡与是否脱箍。
- 包 B `core/src/main/java/io/legado/app/core/host/inkmadder/`：茜草墨，按根龄与浸提遍数算红调纯度与是否发暗。
- 包 C `core/src/main/java/io/legado/app/core/host/readingstoa/`：阅读柱廊（stoa），按开间数与檐高算遮阳游走与是否闷热。
- 未改既有文件；未碰避让清单（core/host 其他子目录、core/text/layout、core/bubble、core/chronicle、core/a2、help/{artifact,bubble}、.gitignore、assets、ForceLayout.kt、docs 既有件）；未本地编译、未 git 写操作、未联网。
- 新建 12 件，合计 1627 行；测试 48 条（A 16、B 16、C 16）。

### 件清单与物理行数

生产件：
1. `shelfnecking/ShelfneckingModel.kt`（72 行）：`NeckingSpec` / `NeckingState` / `ShelfneckingEvent` / `ShelfneckingMark` / `ShelfneckingStage`。
2. `shelfnecking/ShelfneckingHost.kt`（257 行）：柱颈箍状态机迁移器。
3. `shelfnecking/ShelfneckingStats.kt`（35 行）：计数只读快照 + `Empty` 兜底。
4. `inkmadder/InkmadderModel.kt`（72 行）：`MadderSpec` / `MadderState` / `InkmadderEvent` / `InkmadderMark` / `InkmadderStage`。
5. `inkmadder/InkmadderHost.kt`（256 行）：茜草墨状态机迁移器。
6. `inkmadder/InkmadderStats.kt`（35 行）：计数只读快照 + `Empty` 兜底。
7. `readingstoa/ReadingstoaModel.kt`（72 行）：`StoaSpec` / `StoaState` / `ReadingstoaEvent` / `ReadingstoaMark` / `ReadingstoaStage`。
8. `readingstoa/ReadingstoaHost.kt`（253 行）：柱廊状态机迁移器。
9. `readingstoa/ReadingstoaStats.kt`（35 行）：计数只读快照 + `Empty` 兜底。

测试件：
10. `shelfnecking/ShelfneckingHostTest.kt`（180 行，16 @Test）。
11. `inkmadder/InkmadderHostTest.kt`（180 行，16 @Test）。
12. `readingstoa/ReadingstoaHostTest.kt`（180 行，16 @Test）。

## §2 契约（判据 ↔ 文件:行）

### 包 A shelfnecking（Host：`core/src/main/java/io/legado/app/core/host/shelfnecking/ShelfneckingHost.kt`）

- ① neckHeightMm 钳到 [8, 120]，越界计 clamped：常量 `HEIGHT_MIN/HEIGHT_MAX` 见 Host.kt:27、30；钳制 Host.kt:137。
- ② bandCount 钳到 [1, 6]，越界计 clamped：常量 `BAND_MIN/BAND_MAX` 见 Host.kt:39、42；钳制 Host.kt:179。
- ③ taper = min(1, 颈高/120×0.6 + 箍数/6×0.4)，钳到 [0,1]：Host.kt:203-207 `recomputeTaper()`。
- ④ neckHeightMm < 20f 时 slipped=true 计 slipped：阈值 `SLIP_GATE` Host.kt:57；判定 Host.kt:142、183；快照置位 Host.kt:253。
- ⑤ 同高同箍幂等计 idempotent：原始值留档 Host.kt:138、180；分支 Host.kt:129、171。
- ⑥ 四态 Ready / Degraded（clamped/slipped）/ Empty（未设颈高）/ Failed：`refreshStage()` Host.kt:225-230；Stage 枚举 Model.kt:67。
- 模型锚点：`NeckingSpec` Model.kt:14；`NeckingState` Model.kt:26；`ShelfneckingEvent` Model.kt:33（`SetHeight` :36、`SetBands` :39、`Reset` data object :42）；`ShelfneckingMark` Model.kt:46。
- 统计锚点：`snapshot()` Stats.kt:22；`companion object { val Empty }` Stats.kt:33。

### 包 B inkmadder（Host：`core/src/main/java/io/legado/app/core/host/inkmadder/InkmadderHost.kt`）

- ① rootAgeYears 钳到 [1, 15]，越界计 clamped：常量 `AGE_MIN/AGE_MAX` Host.kt:27、30；钳制 Host.kt:136。
- ② extractPasses 钳到 [1, 12]，越界计 clamped：常量 `PASS_MIN/PASS_MAX` Host.kt:42、45；钳制 Host.kt:178。
- ③ purity = min(1, (15-根龄)/14×0.5 + 遍数/12×0.5)，钳到 [0,1]：Host.kt:202-206 `recomputePurity()`。
- ④ rootAgeYears > 8 时 darkened=true 计 darkened：阈值 `DARKEN_GATE` Host.kt:60；判定 Host.kt:141、182；快照置位 Host.kt:252。
- ⑤ 同龄同遍幂等计 idempotent：原始值留档 Host.kt:137、179；分支 Host.kt:128、170。
- ⑥ 四态 Ready / Degraded（clamped/darkened）/ Empty（未设根龄）/ Failed：`refreshStage()` Host.kt:224-229；Stage 枚举 Model.kt:67。
- 模型锚点：`MadderSpec` Model.kt:14；`MadderState` Model.kt:26；`InkmadderEvent` Model.kt:33（`SetAge` :36、`SetPasses` :39、`Reset` data object :42）；`InkmadderMark` Model.kt:46。
- 统计锚点：`snapshot()` Stats.kt:22；`Empty` Stats.kt:33。

### 包 C readingstoa（Host：`core/src/main/java/io/legado/app/core/host/readingstoa/ReadingstoaHost.kt`）

- ① bayCount 钳到 [3, 40]，越界计 clamped：常量 `BAY_MIN/BAY_MAX` Host.kt:27、30；钳制 Host.kt:133。
- ② eaveHeightMm 钳到 [2000, 8000]，越界计 clamped：常量 `EAVE_MIN/EAVE_MAX` Host.kt:39、42；钳制 Host.kt:175。
- ③ shadeWalk = min(1, 开间/40×0.4 + 檐高/8000×0.6)，钳到 [0,1]：Host.kt:199-203 `recomputeShadeWalk()`。
- ④ eaveHeightMm < 2500 时 stuffy=true 计 stuffy：阈值 `STUFFY_GATE` Host.kt:57；判定 Host.kt:138、179；快照置位 Host.kt:249。
- ⑤ 连同开间檐高幂等计 idempotent：原始值留档 Host.kt:134、176；分支 Host.kt:125、167。
- ⑥ 四态 Ready / Degraded（clamped/stuffy）/ Empty（未设开间）/ Failed：`refreshStage()` Host.kt:221-226；Stage 枚举 Model.kt:67。
- 模型锚点：`StoaSpec` Model.kt:14；`StoaState` Model.kt:26；`ReadingstoaEvent` Model.kt:33（`SetBays` :36、`SetEave` :39、`Reset` data object :42）；`ReadingstoaMark` Model.kt:46。
- 统计锚点：`snapshot()` Stats.kt:22；`Empty` Stats.kt:33。

### 口径补充

- 钳制计数只在成功路径记一次；A 包 NaN / 无穷大直接进 Failed（`fail()` Host.kt:242），不计 clamped；空态下第二字段动作被拒（`reject()` A Host.kt:236、B Host.kt:235、C Host.kt:232），不计成功。
- Stats 为 data class，未手写 `copy/equals/hashCode/toString`；伴生对象只放 `val Empty`，无嵌套类。
- 测试 import 的 Host 类名与 main 的 `class ShelfneckingHost` / `class InkmadderHost` / `class ReadingstoaHost` 逐字一致；`Reset` 以 `XxxEvent.Reset`（不带括号）引用。
- B/C 两字段恒为 Int，`fail()` / `INVALID` / `Failed` 为对齐三包四态契约的预留收口，当前公共事件不可达（KDoc 已注明）；A 包颈高为 Float，NaN / 无穷大入口可达并有两条用例锁定。

## §3 查重五层（命令原文 + 输出）

1. 目录层：`find core app -type d | grep -iE 'shelfnecking|inkmadder|readingstoa'`

```
core/src/main/java/io/legado/app/core/host/inkmadder
core/src/main/java/io/legado/app/core/host/readingstoa
core/src/main/java/io/legado/app/core/host/shelfnecking
core/src/test/java/io/legado/app/core/host/inkmadder
core/src/test/java/io/legado/app/core/host/readingstoa
core/src/test/java/io/legado/app/core/host/shelfnecking
```

均为本单新建 main/test 目录，无同名既有目录。

2. 类名层：`grep -rn 'class ShelfneckingHost\|class InkmadderHost\|class ReadingstoaHost\|class NeckingSpec\|class MadderSpec\|class StoaSpec' core/src app/src`

```
core/src/main/java/io/legado/app/core/host/inkmadder/InkmadderHost.kt:23:class InkmadderHost {
core/src/main/java/io/legado/app/core/host/inkmadder/InkmadderModel.kt:14:data class MadderSpec(
core/src/main/java/io/legado/app/core/host/readingstoa/ReadingstoaHost.kt:23:class ReadingstoaHost {
core/src/main/java/io/legado/app/core/host/readingstoa/ReadingstoaModel.kt:14:data class StoaSpec(
core/src/main/java/io/legado/app/core/host/shelfnecking/ShelfneckingHost.kt:23:class ShelfneckingHost {
core/src/main/java/io/legado/app/core/host/shelfnecking/ShelfneckingModel.kt:14:data class NeckingSpec(
core/src/test/java/io/legado/app/core/host/inkmadder/InkmadderHostTest.kt:16:class InkmadderHostTest {
core/src/test/java/io/legado/app/core/host/readingstoa/ReadingstoaHostTest.kt:16:class ReadingstoaHostTest {
core/src/test/java/io/legado/app/core/host/shelfnecking/ShelfneckingHostTest.kt:16:class ShelfneckingHostTest {
```

命中全部落在本单 12 文件内。

3. 公开符号层：`grep -rn 'ShelfneckingHost\|InkmadderHost\|ReadingstoaHost\|NeckingSpec\|NeckingState\|MadderSpec\|MadderState\|StoaSpec\|StoaState\|ShelfneckingEvent\|InkmadderEvent\|ReadingstoaEvent\|ShelfneckingMark\|InkmadderMark\|ReadingstoaMark\|ShelfneckingStage\|InkmadderStage\|ReadingstoaStage\|ShelfneckingStats\|InkmadderStats\|ReadingstoaStats' core/src app/src | grep -v 'host/shelfnecking/\|host/inkmadder/\|host/readingstoa/'`

```
（0 行，rc=1）
```

本三包目录之外无任何公开符号命中。

4. HEAD 跟踪层：`git ls-tree -r --name-only HEAD | grep -iE 'host/shelfnecking|host/inkmadder|host/readingstoa|Shelfnecking|Inkmadder|Readingstoa'`

```
（0 行，rc=1）
```

5. green 分支层：`git ls-tree -r --name-only origin/green | grep -iE 'host/shelfnecking|host/inkmadder|host/readingstoa|Shelfnecking|Inkmadder|Readingstoa'`

```
（0 行，rc=1）
```

## §4 四闸末行原文

1. `python3 data_scripts/kotlin-syntax-lint.py <12 文件>`

```
KOTLIN-LINT: PASS（12 个文件）
LINT_RC=0
```

取证说明：本仓满槽并发下 lint 需全仓建声明表，前台单次易撞超时（rc=124 前科）；本次 12 文件在后台窗口内返回 PASS，无 FAIL 行。另补跑 `check-float-double-mix.py`（12 文件）：`FLOAT-DOUBLE-MIX: PASS（契约层 0 个文件无 Float/Double 混算返回）`，FDM_RC=0。

2. `python3 data_scripts/check-core-purity.py`

```
✓ core 纯净：3748 个 .kt 无平台/androidx 与 ui 反向依赖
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

12 件全部 IN-BAND（Host 物理 253-257；Model 物理 72；Stats 物理 35；Test 物理 180）。

## §5 二阶三阶影响、反例边界与认知成本

### 二阶三阶影响

- 降级锁存粘性：clamped / slipped / darkened / stuffy 一旦发生，`degraded` 置位后保持，须 `Reset` 才清；后续参数回到良好区间，阶段仍为 Degraded。这与仓内既有 host 三包同一模型，避免各包阶段语义分叉。二阶影响：上层若把 Degraded 当「当前仍坏」展示，会看到恢复后仍挂降级标；接线单需以 Reset 或显式恢复事件清锁存。
- 幂等比对用钳制前原始值：重交一个被钳回的原始值（如越界下限两次），优先记 clamped 而不是 idempotent；避免「钳制后相等」被误读成无操作。三阶影响：统计口径里 clamped 与 idempotent 互斥，观测打点不可相加解读为两类独立事件。
- 非有限输入进 Failed 后不再接收动作（仅 A 包可达）：NaN / 无穷大直接 `fail()`，后续事件一律 REJECTED；防止脏浮点参与归一计算产出 NaN 过渡污染快照。二阶影响：Failed 是终态，只能靠 Reset 回到 Empty，接线侧需提供复位入口。
- 空态闸门：第一字段（颈高 / 根龄 / 开间）未设时，第二字段动作被拒并保持 Empty；防止半套参数算出无意义归一值。
- B/C 预留 Failed 分支：Int 输入恒有限，当前无触发路径；三阶影响是若后续在 B/C 包新增浮点事件，须先补有限值校验再激活 `fail()`，不要直接复用 A 包的 NaN 分支语义。

### 反例边界（≥3）

1. 阈值严格不等：脱箍 `颈高 < 20f`、发暗 `根龄 > 8`、闷热 `檐高 < 2500`，贴边值（20mm / 8 年 / 2500mm）不判坏；测试分别锁定 A `20mm,3 箍→不 slipped`、B `8 年,6 遍→不 darkened`、C `10 开间,2500mm→不 stuffy`；若未来把比较改成 `≤` / `≥`，这三条边界用例翻转。
2. 上下限钳制 inclusive：低于下限钳到下限、高于上限钳到上限，贴边值不计 clamped；越界与贴边是两类不同路径。区间：A [8,120] / [1,6]，B [1,15] / [1,12]，C [3,40] / [2000,8000]。
3. 空态先设第二字段：未设第一字段时发第二字段事件，快照保持 Empty、计 rejected，不写默认规格之外的值（A SetBands、B SetPasses、C SetEave 各一条用例锁定）。
4. Failed 后事件（仅 A）：进入 Failed 后再发任何 Set 事件均 REJECTED，`reason` 保留首个非有限输入的描述；B/C 无此路径，预留未测。
5. Reset 保留累计统计：复位回 Empty，但 `eventTotal` 等计数不清零；空统计 `Empty` 全零，避免 0 被误读成跑过一趟无收口。
6. 浮点等值：同参幂等用原始值 `==` 比对；归一后的过渡 / 纯度 / 游走只在测试里以 1e-3 / 1e-4 容差断言，不做严格等值。

### 认知成本

- 三包结构同构：Spec / State / Event(sealed) / Mark / Stage / Host / Stats 七件套，新接手者读懂一包即可类推另两包；Host 内迁移顺序统一为「事件总数 → Failed/空态拒入 → 有限值校验（仅浮点包）→ 钳制 → 幂等比对 → 分支计数 → 刷新阶段 → 发布快照」。
- 命名前缀不同形：目录前缀为 `shelfnecking / inkmadder / readingstoa`，包内领域前缀为 `Necking / Madder / Stoa`（Host/Stats/Event 用目录前缀，Spec/State/Mark/Stage 用领域前缀）；对照见 §2 锚点表，跨包引用时需按表核对，避免望文生义拼错符号名。
- 统计字段按包取子集：A `slippedCount`、B `darkenedCount`、C `stuffyCount`，其余 eventTotal / rejectedCount / clampedCount / idempotentCount / successCount 三包同名同义。

## §6 未验证项

- 编译与单测执行留云端 CI：沙箱禁本地编译（gradlew / gradle / javac / kotlinc 一次未跑），类型解析、可空性、JUnit 运行期红绿与 48 条断言期望值待测试轮验。
- 静态闸覆盖不到：真类型推断、重载绑定、sealed `when` 穷尽性、泛型约束，只有云端 clean 编译 + `testAppDebugUnitTest` 能判。
- 接线另单：本层尚无 app/main 生产调用方；orphan 默认根不覆盖 core 目录，接线后回扫静态引用。

## §7 交接

1. 三包 Host 尚未接线；后续视觉层 / 装配单接入时分别订阅 `ShelfneckingHost` / `InkmadderHost` / `ReadingstoaHost`，事件入口统一为 `dispatch(event)`，只读消费 `state` / `stage` / `lastMark` / `stats`。
2. 统计口径与观测打点对齐 §2 末段；`snapshot()` 键名稳定，勿在接线侧改名。
3. 本单未碰避让清单与工作区既有未提交改动；三包之间无 import，后续若需共享规则应下沉公共件，不得反向依赖其他 host 子包。
4. B/C 的 Failed 预留分支见 §8 第 1 条，激活前先裁输入类型。

## §8 新发现问题

- B/C `fail()` / `INVALID` / `Failed` 为预留收口，当前无公共输入可达：两包字段恒为 Int，不存在 NaN / 无穷大入口。｜处置：已处置（Model/Host KDoc 注明预留；与仓内 readingpinacotheca 同一做法；后续若接入浮点事件再补有限值校验）。
- lint 脚本全仓建声明表在满槽并发下前台易超时（rc=124 前科）：本次 12 文件后台窗口内返回 PASS，未撞超时；逐文件驱动同样重复建表，省不掉冷启动成本。｜处置：已入队（后续可考虑声明表落盘缓存，避免每次进程重建）。
- 三包含义阈值分散在各 Host 私有伴生常量（20mm / 8 年 / 2500mm），无集中阈值表；后续若要调参需逐包改常量。｜处置：已入队（达到三包以上同构件后再抽公共阈值件，避免过早抽象）。
- 目录前缀与领域前缀不同形（`readingstoa` vs `Stoa`），跨包拼接符号名有拼错风险。｜处置：已处置（§2 锚点表 + §5 认知成本段已写明对照；后续新包沿用同一约定并在派单里注明）。
- A 包颈高为 Float、B/C 全为 Int，有限值校验只落在 A 的 `onSetHeight`；三包 Host 代码结构同构但入口类型不一致，接线时勿把 A 的 NaN 分支套到 B/C。｜处置：已处置（§5 二阶末条 + §2 口径补充已注明；B/C 预留分支待裁）。

域: core/host/{shelfnecking,inkmadder,readingstoa}
未验证: 编译+单测，待 green-next
state: 待验
RECEIPT: W518 | 新建 12 | 测试 48 条 | 判废 0 | 对照组 0
