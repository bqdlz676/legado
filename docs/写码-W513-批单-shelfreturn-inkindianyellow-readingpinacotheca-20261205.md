# 写码-W513 批单：shelfreturn / inkindianyellow / readingpinacotheca

## §1 范围

- 派单 W513：新建 12 个纯 JVM Kotlin 文件，三包 ×（Model / Host / Stats / Test），三包互不 import，仅用 kotlin 标准库 + org.junit；禁 android / androidx / java.io / java.nio / 系统时钟；单文件 ≤600 行；每包 ≥11 条 @Test；禁 @Ignore 与占位断言。
- 包 A `core/src/main/java/io/legado/app/core/host/shelfreturn/`：书架回纹边饰，按回环数与线宽算往复节律与是否断线。
- 包 B `core/src/main/java/io/legado/app/core/host/inkindianyellow/`：印度黄墨，按牛尿浓缩度与蒸发时长算亮黄澄澈与是否结皮。
- 包 C `core/src/main/java/io/legado/app/core/host/readingpinacotheca/`：阅读图画陈列廊，按画框数与顶灯排数算观览动线与是否眩光。
- 未改既有文件；未碰避让清单（core/host 其他子目录、core/text/layout、core/bubble、core/chronicle、core/a2、help/{artifact,bubble}、.gitignore、assets、ForceLayout.kt、docs 既有件）；未本地编译、未 git 写操作、未联网。
- 新建 12 件，合计 1616 行；测试 49 条（A 17、B 17、C 15）。

### 件清单与物理行数

生产件：
1. `shelfreturn/ShelfreturnModel.kt`（72 行）：`ReturnSpec` / `ReturnState` / `ShelfreturnEvent` / `ShelfreturnMark` / `ShelfreturnStage`。
2. `shelfreturn/ShelfreturnHost.kt`（257 行）：回纹边饰状态机迁移器。
3. `shelfreturn/ShelfreturnStats.kt`（35 行）：计数只读快照 + `Empty` 兜底。
4. `inkindianyellow/InkindianyellowModel.kt`（72 行）：`IndianyellowSpec` / `IndianyellowState` / `InkindianyellowEvent` / `InkindianyellowMark` / `InkindianyellowStage`。
5. `inkindianyellow/InkindianyellowHost.kt`（254 行）：印度黄墨状态机迁移器。
6. `inkindianyellow/InkindianyellowStats.kt`（35 行）：计数只读快照 + `Empty` 兜底。
7. `readingpinacotheca/ReadingpinacothecaModel.kt`（72 行）：`PinacothecaSpec` / `PinacothecaState` / `ReadingpinacothecaEvent` / `ReadingpinacothecaMark` / `ReadingpinacothecaStage`。
8. `readingpinacotheca/ReadingpinacothecaHost.kt`（253 行）：陈列廊状态机迁移器。
9. `readingpinacotheca/ReadingpinacothecaStats.kt`（35 行）：计数只读快照 + `Empty` 兜底。

测试件：
10. `shelfreturn/ShelfreturnHostTest.kt`（184 行，17 @Test）。
11. `inkindianyellow/InkindianyellowHostTest.kt`（184 行，17 @Test）。
12. `readingpinacotheca/ReadingpinacothecaHostTest.kt`（163 行，15 @Test）。

## §2 契约（判据 ↔ 文件:行）

### 包 A shelfreturn（Host：`core/src/main/java/io/legado/app/core/host/shelfreturn/ShelfreturnHost.kt`）

- ① loopCount 钳到 [2, 60]，越界计 clamped：常量 `LOOP_MIN/LOOP_MAX` 见 Host.kt:27、30；钳制 Host.kt:133。
- ② lineWidthMm 钳到 [0.5, 6]，越界计 clamped：常量 `WIDTH_MIN/WIDTH_MAX` 见 Host.kt:36、39；钳制 Host.kt:179。
- ③ cadence = min(1, 回环数/60×0.6 + 线宽/6×0.4)，钳到 [0,1]：Host.kt:203-207 `recomputeCadence()`。
- ④ lineWidthMm < 1f 时 broken=true 计 broken：阈值 `BROKEN_GATE` Host.kt:57；判定 Host.kt:138、183；快照置位 Host.kt:253。
- ⑤ 同环同宽幂等计 idempotent：原始值留档 Host.kt:134、180；分支 Host.kt:125、171。
- ⑥ 四态 Ready / Degraded（clamped/broken）/ Empty（未设回环）/ Failed：`refreshStage()` Host.kt:225-230；Stage 枚举 Model.kt:67。
- 模型锚点：`ReturnSpec` Model.kt:14；`ReturnState` Model.kt:26；`ShelfreturnEvent` Model.kt:33（`SetLoops` :36、`SetWidth` :39、`Reset` data object :42）；`ShelfreturnMark` Model.kt:46。
- 统计锚点：`snapshot()` Stats.kt:22；`companion object { val Empty }` Stats.kt:33。

### 包 B inkindianyellow（Host：`core/src/main/java/io/legado/app/core/host/inkindianyellow/InkindianyellowHost.kt`）

- ① concentrateRatio 钳到 [0, 1]，越界计 clamped：常量 `RATIO_MIN/RATIO_MAX` Host.kt:27、30；钳制 Host.kt:134。
- ② evaporateMinutes 钳到 [0, 240]，越界计 clamped：常量 `MIN_MIN/MIN_MAX` Host.kt:36、39；钳制 Host.kt:176。
- ③ radiance = min(1, 浓缩度×0.6 + 时长/240×0.4)，钳到 [0,1]：Host.kt:200-204 `recomputeRadiance()`。
- ④ evaporateMinutes < 60 时 skinned=true 计 skinned：阈值 `SKIN_GATE` Host.kt:54；判定 Host.kt:139、180；快照置位 Host.kt:250。
- ⑤ 同浓同时长幂等计 idempotent：原始值留档 Host.kt:135、177；分支 Host.kt:126、168。
- ⑥ 四态 Ready / Degraded（clamped/skinned）/ Empty（未设浓缩）/ Failed：`refreshStage()` Host.kt:222-227；Stage 枚举 Model.kt:67。
- 模型锚点：`IndianyellowSpec` Model.kt:14；`IndianyellowState` Model.kt:26；`InkindianyellowEvent` Model.kt:33（`SetConcentrate` :36、`SetMinutes` :39、`Reset` data object :42）；`InkindianyellowMark` Model.kt:46。
- 统计锚点：`snapshot()` Stats.kt:22；`Empty` Stats.kt:33。

### 包 C readingpinacotheca（Host：`core/src/main/java/io/legado/app/core/host/readingpinacotheca/ReadingpinacothecaHost.kt`）

- ① frameCount 钳到 [4, 120]，越界计 clamped：常量 `FRAME_MIN/FRAME_MAX` Host.kt:27、30；钳制 Host.kt:133。
- ② trackLightRows 钳到 [1, 8]，越界计 clamped：常量 `LIGHT_MIN/LIGHT_MAX` Host.kt:39、42；钳制 Host.kt:175。
- ③ circulation = min(1, 画框数/120×0.5 + 顶灯排数/8×0.5)，钳到 [0,1]：Host.kt:199-203 `recomputeCirculation()`。
- ④ trackLightRows > 6 时 glaring=true 计 glaring：阈值 `GLARE_GATE` Host.kt:57；判定 Host.kt:138、179；快照置位 Host.kt:249。
- ⑤ 同框同灯幂等计 idempotent：原始值留档 Host.kt:134、176；分支 Host.kt:125、167。
- ⑥ 四态 Ready / Degraded（clamped/glaring）/ Empty（未设画框）/ Failed：`refreshStage()` Host.kt:221-226；Stage 枚举 Model.kt:67。
- 模型锚点：`PinacothecaSpec` Model.kt:14；`PinacothecaState` Model.kt:26；`ReadingpinacothecaEvent` Model.kt:33（`SetFrames` :36、`SetLights` :39、`Reset` data object :42）；`ReadingpinacothecaMark` Model.kt:46。
- 统计锚点：`snapshot()` Stats.kt:22；`Empty` Stats.kt:33。

### 口径补充

- 钳制计数只在成功路径记一次；NaN / 无穷大直接进 Failed（`fail()` A Host.kt:242、B Host.kt:239），不计 clamped；空态下第二字段动作被拒（`reject()` A Host.kt:236、B Host.kt:233、C Host.kt:232），不计成功。
- Stats 为 data class，未手写 `copy/equals/hashCode/toString`；伴生对象只放 `val Empty`，无嵌套类。
- 测试 import 的 Host 类名与 main 的 `class ShelfreturnHost` / `class InkindianyellowHost` / `class ReadingpinacothecaHost` 逐字一致；`Reset` 以 `XxxEvent.Reset`（不带括号）引用。
- 包 C 两个字段恒为 Int，无非法浮点入口；`fail()` / `INVALID` / `Failed` 为对齐三包四态契约的预留收口，当前公共事件不可达（KDoc 已注明）。

## §3 查重五层（命令原文 + 输出）

1. 目录层：`find core app -type d | grep -iE 'shelfreturn|inkindianyellow|readingpinacotheca'`

```
core/src/main/java/io/legado/app/core/host/inkindianyellow
core/src/main/java/io/legado/app/core/host/readingpinacotheca
core/src/main/java/io/legado/app/core/host/shelfreturn
core/src/test/java/io/legado/app/core/host/inkindianyellow
core/src/test/java/io/legado/app/core/host/readingpinacotheca
core/src/test/java/io/legado/app/core/host/shelfreturn
```

均为本单新建 main/test 目录，无同名既有目录。

2. 类名层：`grep -rn 'class ShelfreturnHost\|class InkindianyellowHost\|class ReadingpinacothecaHost\|class ReturnSpec\|class IndianyellowSpec\|class PinacothecaSpec' core/src app/src`

```
core/src/main/java/io/legado/app/core/host/inkindianyellow/InkindianyellowHost.kt:23:class InkindianyellowHost {
core/src/main/java/io/legado/app/core/host/inkindianyellow/InkindianyellowModel.kt:14:data class IndianyellowSpec(
core/src/main/java/io/legado/app/core/host/readingpinacotheca/ReadingpinacothecaHost.kt:23:class ReadingpinacothecaHost {
core/src/main/java/io/legado/app/core/host/readingpinacotheca/ReadingpinacothecaModel.kt:14:data class PinacothecaSpec(
core/src/main/java/io/legado/app/core/host/shelfreturn/ShelfreturnHost.kt:23:class ShelfreturnHost {
core/src/main/java/io/legado/app/core/host/shelfreturn/ShelfreturnModel.kt:14:data class ReturnSpec(
core/src/test/java/io/legado/app/core/host/inkindianyellow/InkindianyellowHostTest.kt:16:class InkindianyellowHostTest {
core/src/test/java/io/legado/app/core/host/readingpinacotheca/ReadingpinacothecaHostTest.kt:16:class ReadingpinacothecaHostTest {
core/src/test/java/io/legado/app/core/host/shelfreturn/ShelfreturnHostTest.kt:16:class ShelfreturnHostTest {
```

命中全部落在本单 12 文件内。

3. 公开符号层：`grep -rn 'ShelfreturnHost\|InkindianyellowHost\|ReadingpinacothecaHost\|ReturnSpec\|ReturnState\|IndianyellowSpec\|IndianyellowState\|PinacothecaSpec\|PinacothecaState\|ShelfreturnEvent\|InkindianyellowEvent\|ReadingpinacothecaEvent\|ShelfreturnMark\|InkindianyellowMark\|ReadingpinacothecaMark\|ShelfreturnStage\|InkindianyellowStage\|ReadingpinacothecaStage\|ShelfreturnStats\|InkindianyellowStats\|ReadingpinacothecaStats' core/src app/src | grep -v 'host/shelfreturn/\|host/inkindianyellow/\|host/readingpinacotheca/'`

```
（0 行，rc=1）
```

本三包目录之外无任何公开符号命中。

4. HEAD 跟踪层：`git ls-tree -r --name-only HEAD | grep -iE 'host/shelfreturn|host/inkindianyellow|host/readingpinacotheca|Shelfreturn|Inkindianyellow|Readingpinacotheca'`

```
（0 行，rc=1）
```

5. green 分支层：`git ls-tree -r --name-only origin/green | grep -iE 'host/shelfreturn|host/inkindianyellow|host/readingpinacotheca|Shelfreturn|Inkindianyellow|Readingpinacotheca'`

```
（0 行，rc=1）
```

## §4 四闸末行原文

1. `python3 data_scripts/kotlin-syntax-lint.py <12 文件>`

```
KOTLIN-LINT: PASS（12 个文件）
LINT_RC=0
```

取证说明：本仓满槽并发下 lint 需全仓建声明表，单次前台跑曾撞 110s 超时（rc=124）；本次 12 文件在 280s 后台窗口内返回 PASS，无 FAIL 行。

2. `python3 data_scripts/check-core-purity.py`

```
✓ core 纯净：3697 个 .kt 无平台/androidx 与 ui 反向依赖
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

12 件全部 IN-BAND（Host 物理 253-257；Model 物理 72；Stats 物理 35；Test 物理 163-184）。

## §5 二阶三阶影响、反例边界与认知成本

### 二阶三阶影响

- 降级锁存粘性：clamped / broken / skinned / glaring 一旦发生，`degraded` 置位后保持，须 `Reset` 才清；后续参数回到良好区间，阶段仍为 Degraded。这与仓内既有 host 三包同一模型，避免各包阶段语义分叉。二阶影响：上层若把 Degraded 当「当前仍坏」展示，会看到恢复后仍挂降级标；接线单需以 Reset 或显式恢复事件清锁存。
- 幂等比对用钳制前原始值：重交一个被钳回的原始值（如越界下限两次），优先记 clamped 而不是 idempotent；避免「钳制后相等」被误读成无操作。三阶影响：统计口径里 clamped 与 idempotent 互斥，观测打点不可相加解读为两类独立事件。
- 非有限输入进 Failed 后不再接收动作（A/B 包）：NaN / 无穷大直接 `fail()`，后续事件一律 REJECTED；防止脏浮点参与归一计算产出 NaN 节律污染快照。二阶影响：Failed 是终态，只能靠 Reset 回到 Empty，接线侧需提供复位入口。
- 空态闸门：第一字段（回环数 / 浓缩度 / 画框数）未设时，第二字段动作被拒并保持 Empty；防止半套参数算出无意义归一值。
- 包 C 预留 Failed 分支：Int 输入恒有限，当前无触发路径；三阶影响是若后续在 C 包新增浮点事件，须先补有限值校验再激活 `fail()`，不要直接复用 A/B 的 NaN 分支语义。

### 反例边界（≥3）

1. 阈值严格不等：断线 `lineWidthMm < 1f`、结皮 `minutes < 60`、眩光 `lights > 6`，贴边值（1mm / 60 分 / 6 排）不判坏；测试分别锁定 A `30 环,1f→不 broken`、B `0.5,60→不 skinned`、C `60 框,6 排→不 glaring`；若未来把比较改成 `≤` / `≥`，这三条边界用例翻转。
2. 上下限钳制 inclusive：低于下限钳到下限、高于上限钳到上限，贴边值不计 clamped；越界与贴边是两类不同路径。区间：A [2,60] / [0.5,6]，B [0,1] / [0,240]，C [4,120] / [1,8]。
3. 空态先设第二字段：未设第一字段时发第二字段事件，快照保持 Empty、计 rejected，不写默认规格之外的值（A SetWidth、B SetMinutes、C SetLights 各一条用例锁定）。
4. Failed 后事件（A/B）：进入 Failed 后再发任何 Set 事件均 REJECTED，`reason` 保留首个非有限输入的描述；C 包无此路径，预留未测。
5. Reset 保留累计统计：复位回 Empty，但 `eventTotal` 等计数不清零；空统计 `Empty` 全零，避免 0 被误读成跑过一趟无收口。
6. 浮点等值：同参幂等用原始 `Float ==` 比对；归一后的节律 / 澄澈度 / 顺畅度只在测试里以 1e-4 容差断言，不做严格等值。

### 认知成本

- 三包结构同构：Spec / State / Event(sealed) / Mark / Stage / Host / Stats 七件套，新接手者读懂一包即可类推另两包；Host 内迁移顺序统一为「事件总数 → Failed/空态拒入 → 有限值校验 → 钳制 → 幂等比对 → 分支计数 → 刷新阶段 → 发布快照」。
- 命名前缀不同形：目录前缀为 `shelfreturn / inkindianyellow / readingpinacotheca`，包内领域前缀为 `Return / Indianyellow / Pinacotheca`（Host/Stats/Event 用目录前缀，Spec/State/Mark/Stage 用领域前缀）；对照见 §2 锚点表，跨包引用时需按表核对，避免望文生义拼错符号名。
- 统计字段按包取子集：A `brokenCount`、B `skinnedCount`、C `glaringCount`，其余 eventTotal / rejectedCount / clampedCount / idempotentCount / successCount 三包同名同义。

## §6 未验证项

- 编译与单测执行留云端 CI：沙箱禁本地编译（gradlew / gradle / javac / kotlinc 一次未跑），类型解析、可空性、JUnit 运行期红绿与 49 条断言期望值待测试轮验。
- 静态闸覆盖不到：真类型推断、重载绑定、sealed `when` 穷尽性、泛型约束，只有云端 clean 编译 + `testAppDebugUnitTest` 能判。
- 接线另单：本层尚无 app/main 生产调用方；orphan 默认根不覆盖 core 目录，接线后回扫静态引用。

## §7 交接

1. 三包 Host 尚未接线；后续视觉层 / 装配单接入时分别订阅 `ShelfreturnHost` / `InkindianyellowHost` / `ReadingpinacothecaHost`，事件入口统一为 `dispatch(event)`，只读消费 `state` / `stage` / `lastMark` / `stats`。
2. 统计口径与观测打点对齐 §2 末段；`snapshot()` 键名稳定，勿在接线侧改名。
3. 本单未碰避让清单与工作区既有未提交改动；三包之间无 import，后续若需共享规则应下沉公共件，不得反向依赖其他 host 子包。
4. 包 C 的 Failed 预留分支见 §8 第 1 条，激活前先裁输入类型。

## §8 新发现问题

- 包 C `fail()` / `INVALID` / `Failed` 为预留收口，当前无公共输入可达：两字段恒为 Int，不存在 NaN / 无穷大入口。｜处置：已处置（Model/Host KDoc 注明预留；与仓内 readingfold 同一做法；后续若接入浮点事件再补有限值校验）。
- lint 脚本全仓建声明表在满槽并发下前台易超时（rc=124 前科）：本次 12 文件 280s 窗口内返回 PASS，未撞超时；逐文件驱动同样重复建表，省不掉冷启动成本。｜处置：已入队（后续可考虑声明表落盘缓存，避免每次进程重建）。
- 三包含义阈值分散在各 Host 私有伴生常量（1mm / 60 分 / 6 排），无集中阈值表；后续若要调参需逐包改常量。｜处置：已入队（达到三包以上同构件后再抽公共阈值件，避免过早抽象）。
- 目录前缀与领域前缀不同形（`readingpinacotheca` vs `Pinacotheca`），跨包拼接符号名有拼错风险。｜处置：已处置（§2 锚点表 + §5 认知成本段已写明对照；后续新包沿用同一约定并在派单里注明）。

域: core/host/{shelfreturn,inkindianyellow,readingpinacotheca}
未验证: 编译+单测，待 green-next
state: 待验
RECEIPT: W513 | 新建 12 | 测试 49 条 | 判废 0 | 对照组 0
