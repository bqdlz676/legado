# 写码-W517 批单：shelftorus / inkochre / readingpropylaeum

## §1 范围

- 派单 W517：新建 12 个纯 JVM Kotlin 文件，三包 ×（Model / Host / Stats / Test），三包互不 import，仅用 kotlin 标准库 + org.junit；禁 android / androidx / java.io / java.nio / 系统时钟；单文件 ≤600 行；每包 ≥11 条 @Test；禁 @Ignore 与占位断言。
- 包 A `core/src/main/java/io/legado/app/core/host/shelftorus/`：圆凸线脚（torus），按断面直径与分段数算体量节奏与是否错缝。
- 包 B `core/src/main/java/io/legado/app/core/host/inkochre/`：赭石墨，按含铁量与煅烧温度算暖调强度与是否发灰。
- 包 C `core/src/main/java/io/legado/app/core/host/readingpropylaeum/`：阅读门廊（propylaeum），按柱数与进深算仪式感与是否遮光。
- 未改既有文件；未碰避让清单（core/host 其他子目录、core/text/layout、core/bubble、core/chronicle、core/a2、help/{artifact,bubble}、.gitignore、assets、ForceLayout.kt、docs 既有件）；未本地编译、未 git 写操作、未联网。
- 新建 12 件，合计 1552 行；测试 45 条（A 15、B 15、C 15）。

### 件清单与物理行数

生产件：
1. `shelftorus/ShelftorusModel.kt`（72 行）：`TorusSpec` / `TorusState` / `ShelftorusEvent` / `ShelftorusMark` / `ShelftorusStage`。
2. `shelftorus/ShelftorusHost.kt`（248 行）：圆凸线脚状态机迁移器。
3. `shelftorus/ShelftorusStats.kt`（35 行）：计数只读快照 + `Empty` 兜底。
4. `inkochre/InkochreModel.kt`（72 行）：`OchreSpec` / `OchreState` / `InkochreEvent` / `InkochreMark` / `InkochreStage`。
5. `inkochre/InkochreHost.kt`（245 行）：赭石墨状态机迁移器。
6. `inkochre/InkochreStats.kt`（35 行）：计数只读快照 + `Empty` 兜底。
7. `readingpropylaeum/ReadingpropylaeumModel.kt`（72 行）：`PropylaeumSpec` / `PropylaeumState` / `ReadingpropylaeumEvent` / `ReadingpropylaeumMark` / `ReadingpropylaeumStage`。
8. `readingpropylaeum/ReadingpropylaeumHost.kt`（244 行）：门廊状态机迁移器。
9. `readingpropylaeum/ReadingpropylaeumStats.kt`（35 行）：计数只读快照 + `Empty` 兜底。

测试件：
10. `shelftorus/ShelftorusHostTest.kt`（165 行，15 @Test）。
11. `inkochre/InkochreHostTest.kt`（165 行，15 @Test）。
12. `readingpropylaeum/ReadingpropylaeumHostTest.kt`（164 行，15 @Test）。

## §2 契约（判据 ↔ 文件:行）

### 包 A shelftorus（Host：`core/src/main/java/io/legado/app/core/host/shelftorus/ShelftorusHost.kt`）

- ① diameterMm 钳到 [4, 80]，越界计 clamped：常量 `DIAM_MIN/DIAM_MAX` 见 Host.kt:21、24；钳制 Host.kt:128。
- ② segmentCount 钳到 [3, 64]，越界计 clamped：常量 `SEG_MIN/SEG_MAX` 见 Host.kt:27、30；钳制 Host.kt:170。
- ③ rhythm = min(1, 直径/80×0.5 + 分段数/64×0.5)，钳到 [0,1]：Host.kt:194-198 `recomputeRhythm()`。
- ④ segmentCount > 40 时 misaligned=true 计 misaligned：阈值 `MISALIGN_GATE` Host.kt:48；判定 Host.kt:133、174；快照置位 Host.kt:244。
- ⑤ 同直径同分段幂等计 idempotent：原始值留档 Host.kt:91、94；分支 Host.kt:120、162。
- ⑥ 四态 Ready / Degraded（clamped/misaligned）/ Empty（未设直径）/ Failed：`refreshStage()` Host.kt:216-221；Stage 枚举 Model.kt:67。
- 模型锚点：`TorusSpec` Model.kt:14；`TorusState` Model.kt:26；`ShelftorusEvent` Model.kt:33（`SetDiameter` :36、`SetSegments` :39、`Reset` data object :42）；`ShelftorusMark` Model.kt:46。
- 统计锚点：`snapshot()` Stats.kt:22；`companion object { val Empty }` Stats.kt:33。

### 包 B inkochre（Host：`core/src/main/java/io/legado/app/core/host/inkochre/InkochreHost.kt`）

- ① ironRatio 钳到 [0, 1]，越界计 clamped：常量 `IRON_MIN/IRON_MAX` Host.kt:21、24；钳制 Host.kt:125。
- ② calcineTempC 钳到 [0, 900]，越界计 clamped：常量 `TEMP_MIN/TEMP_MAX` Host.kt:27、30；钳制 Host.kt:167。
- ③ warmth = min(1, 含铁×0.6 + 温度/900×0.4)，钳到 [0,1]：Host.kt:191-195 `recomputeWarmth()`。
- ④ calcineTempC > 700 时 dulled=true 计 dulled：阈值 `DULL_GATE` Host.kt:45；判定 Host.kt:130、171；快照置位 Host.kt:241。
- ⑤ 同含铁同温度幂等计 idempotent：原始值留档 Host.kt:88、91；分支 Host.kt:117、159。
- ⑥ 四态 Ready / Degraded（clamped/dulled）/ Empty（未设含铁）/ Failed：`refreshStage()` Host.kt:213-218；Stage 枚举 Model.kt:67。
- 模型锚点：`OchreSpec` Model.kt:14；`OchreState` Model.kt:26；`InkochreEvent` Model.kt:33（`SetIron` :36、`SetTemp` :39、`Reset` data object :42）；`InkochreMark` Model.kt:46。
- 统计锚点：`snapshot()` Stats.kt:22；`Empty` Stats.kt:33。

### 包 C readingpropylaeum（Host：`core/src/main/java/io/legado/app/core/host/readingpropylaeum/ReadingpropylaeumHost.kt`）

- ① columnCount 钳到 [2, 12]，越界计 clamped：常量 `COL_MIN/COL_MAX` Host.kt:21、24；钳制 Host.kt:124。
- ② depthMm 钳到 [600, 6000]，越界计 clamped：常量 `DEPTH_MIN/DEPTH_MAX` Host.kt:33、36；钳制 Host.kt:166。
- ③ ceremony = min(1, 柱数/12×0.5 + 进深/6000×0.5)，钳到 [0,1]：Host.kt:190-194 `recomputeCeremony()`。
- ④ depthMm > 4000 时 shadowed=true 计 shadowed：阈值 `SHADOW_GATE` Host.kt:48；判定 Host.kt:129、170；快照置位 Host.kt:240。
- ⑤ 同柱数同进深幂等计 idempotent：原始值留档 Host.kt:91、94；分支 Host.kt:116、158。
- ⑥ 四态 Ready / Degraded（clamped/shadowed）/ Empty（未设柱数）/ Failed：`refreshStage()` Host.kt:212-217；Stage 枚举 Model.kt:67。
- 模型锚点：`PropylaeumSpec` Model.kt:14；`PropylaeumState` Model.kt:26；`ReadingpropylaeumEvent` Model.kt:33（`SetColumns` :36、`SetDepth` :39、`Reset` data object :42）；`ReadingpropylaeumMark` Model.kt:46。
- 统计锚点：`snapshot()` Stats.kt:22；`Empty` Stats.kt:33。

### 口径补充

- 钳制计数只在成功路径记一次；NaN / 无穷大直接进 Failed（A `fail()` Host.kt:233、B Host.kt:230），不计 clamped；空态下第二字段动作被拒（`reject()` A Host.kt:227、B Host.kt:224、C Host.kt:223），不计成功。
- Stats 为 data class，未手写 `copy/equals/hashCode/toString`；伴生对象只放 `val Empty`，无嵌套类。
- 测试 import 的 Host 类名与 main 的 `class ShelftorusHost` / `class InkochreHost` / `class ReadingpropylaeumHost` 逐字一致；`Reset` 以 `XxxEvent.Reset`（不带括号）引用。
- 包 C 两个字段恒为 Int，无非法浮点入口；`fail()` / `INVALID` / `Failed` 为对齐三包四态契约的预留收口，当前公共事件不可达（KDoc 已注明）。

## §3 查重五层（命令原文 + 输出）

1. 目录层：`find core app -type d | grep -iE 'shelftorus|inkochre|readingpropylaeum'`

```
core/src/main/java/io/legado/app/core/host/inkochre
core/src/main/java/io/legado/app/core/host/readingpropylaeum
core/src/main/java/io/legado/app/core/host/shelftorus
core/src/test/java/io/legado/app/core/host/inkochre
core/src/test/java/io/legado/app/core/host/readingpropylaeum
core/src/test/java/io/legado/app/core/host/shelftorus
```

均为本单新建 main/test 目录，无同名既有目录。

2. 类名层：`grep -rn 'class ShelftorusHost\|class InkochreHost\|class ReadingpropylaeumHost\|TorusSpec\|OchreSpec\|PropylaeumSpec' core/src`

```
core/src/main/java/io/legado/app/core/host/inkochre/InkochreHost.kt:17:class InkochreHost {
core/src/main/java/io/legado/app/core/host/inkochre/InkochreHost.kt:50:        spec = OchreSpec(ironRatio = 0f, calcineTempC = 0),
core/src/main/java/io/legado/app/core/host/inkochre/InkochreHost.kt:239:            spec = OchreSpec(ironRatio = iron, calcineTempC = temp),
core/src/main/java/io/legado/app/core/host/inkochre/InkochreModel.kt:14:data class OchreSpec(
core/src/main/java/io/legado/app/core/host/inkochre/InkochreModel.kt:27:    val spec: OchreSpec,
core/src/main/java/io/legado/app/core/host/readingpropylaeum/ReadingpropylaeumHost.kt:17:class ReadingpropylaeumHost {
core/src/main/java/io/legado/app/core/host/readingpropylaeum/ReadingpropylaeumHost.kt:53:        spec = PropylaeumSpec(columnCount = 0, depthMm = 0),
core/src/main/java/io/legado/app/core/host/readingpropylaeum/ReadingpropylaeumHost.kt:238:            spec = PropylaeumSpec(columnCount = columns, depthMm = depth),
core/src/main/java/io/legado/app/core/host/readingpropylaeum/ReadingpropylaeumModel.kt:14:data class PropylaeumSpec(
core/src/main/java/io/legado/app/core/host/readingpropylaeum/ReadingpropylaeumModel.kt:27:    val spec: PropylaeumSpec,
core/src/main/java/io/legado/app/core/host/shelftorus/ShelftorusHost.kt:17:class ShelftorusHost {
core/src/main/java/io/legado/app/core/host/shelftorus/ShelftorusHost.kt:53:        spec = TorusSpec(diameterMm = 0f, segmentCount = 0),
core/src/main/java/io/legado/app/core/host/shelftorus/ShelftorusHost.kt:242:            spec = TorusSpec(diameterMm = diameter, segmentCount = segments),
core/src/main/java/io/legado/app/core/host/shelftorus/ShelftorusModel.kt:14:data class TorusSpec(
core/src/main/java/io/legado/app/core/host/shelftorus/ShelftorusModel.kt:27:    val spec: TorusSpec,
core/src/test/java/io/legado/app/core/host/inkochre/InkochreHostTest.kt:11:class InkochreHostTest {
core/src/test/java/io/legado/app/core/host/readingpropylaeum/ReadingpropylaeumHostTest.kt:11:class ReadingpropylaeumHostTest {
core/src/test/java/io/legado/app/core/host/shelftorus/ShelftorusHostTest.kt:11:class ShelftorusHostTest {
```

命中全部落在本单 12 文件内。

3. 公开符号层：`grep -rn 'ShelftorusHost\|InkochreHost\|ReadingpropylaeumHost\|TorusSpec\|TorusState\|OchreSpec\|OchreState\|PropylaeumSpec\|PropylaeumState\|ShelftorusEvent\|InkochreEvent\|ReadingpropylaeumEvent\|ShelftorusMark\|InkochreMark\|ReadingpropylaeumMark\|ShelftorusStage\|InkochreStage\|ReadingpropylaeumStage\|ShelftorusStats\|InkochreStats\|ReadingpropylaeumStats' core/src | grep -v 'host/shelftorus/\|host/inkochre/\|host/readingpropylaeum/'`

```
（0 行，rc=1）
```

补扫 app/src：`grep -rn 'Shelftorus\|Inkochre\|Readingpropylaeum\|TorusSpec\|OchreSpec\|PropylaeumSpec' app/src`

```
（0 行，rc=1）
```

本三包目录之外无任何公开符号命中。

4. HEAD 跟踪层：`git ls-tree -r --name-only HEAD | grep -iE 'host/shelftorus|host/inkochre|host/readingpropylaeum|Shelftorus|Inkochre|Readingpropylaeum'`

```
（0 行，rc=1）
```

5. green 分支层：`git ls-tree -r --name-only origin/green | grep -iE 'host/shelftorus|host/inkochre|host/readingpropylaeum|Shelftorus|Inkochre|Readingpropylaeum'`

```
（0 行，rc=1）
```

## §4 四闸末行原文

1. `python3 data_scripts/kotlin-syntax-lint.py <12 文件>`

```
KOTLIN-LINT: PASS（12 个文件）
LINT_RC=0
```

取证说明：本仓满槽并发下 lint 需全仓建声明表，单次前台跑曾撞 110s 超时（rc=124）前科；本次按显式 12 文件传入、后台窗口内返回 PASS，无 FAIL 行，进程退出码 0。

2. `python3 data_scripts/check-core-purity.py`

```
✓ core 纯净：3756 个 .kt 无平台/androidx 与 ui 反向依赖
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

12 件全部 IN-BAND（Host 物理 244-248；Model 物理 72；Stats 物理 35；Test 物理 164-165）。

## §5 二阶三阶影响、反例边界与认知成本

### 二阶三阶影响

- 降级锁存粘性：clamped / misaligned / dulled / shadowed 一旦发生，`degraded` 置位后保持，须 `Reset` 才清；后续参数回到良好区间，阶段仍为 Degraded。这与仓内既有 host 三包同一模型，避免各包阶段语义分叉。二阶影响：上层若把 Degraded 当「当前仍坏」展示，会看到恢复后仍挂降级标；接线单需以 Reset 或显式恢复事件清锁存。
- 幂等比对用钳制前原始值：重交一个被钳回的原始值（如越界下限两次），优先记 clamped 而不是 idempotent；避免「钳制后相等」被误读成无操作。三阶影响：统计口径里 clamped 与 idempotent 互斥，观测打点不可相加解读为两类独立事件。
- 非有限输入进 Failed 后不再接收动作（A/B 包）：NaN / 无穷大直接 `fail()`，后续事件一律 REJECTED；防止脏浮点参与归一计算产出 NaN 节律污染快照。二阶影响：Failed 是终态，只能靠 Reset 回到 Empty，接线侧需提供复位入口。
- 空态闸门：第一字段（直径 / 含铁 / 柱数）未设时，第二字段动作被拒并保持 Empty；防止半套参数算出无意义归一值。
- 包 C 预留 Failed 分支：Int 输入恒有限，当前无触发路径；三阶影响是若后续在 C 包新增浮点事件，须先补有限值校验再激活 `fail()`，不要直接复用 A/B 的 NaN 分支语义。

### 反例边界（≥3）

1. 阈值严格不等：错缝 `segments > 40`、发灰 `temp > 700`、遮光 `depth > 4000`，贴边值（40 段 / 700℃ / 4000mm）不判坏；测试分别锁定 A `40 段→不 misaligned`、B `700℃→不 dulled`、C `4000mm→不 shadowed`；若未来把比较改成 `≥` / `≤`，这三条边界用例翻转。
2. 上下限钳制 inclusive：低于下限钳到下限、高于上限钳到上限，贴边值不计 clamped；越界与贴边是两类不同路径。区间：A [4,80] / [3,64]，B [0,1] / [0,900]，C [2,12] / [600,6000]。
3. 空态先设第二字段：未设第一字段时发第二字段事件，快照保持 Empty、计 rejected，不写默认规格之外的值（A SetSegments、B SetTemp、C SetDepth 各一条用例锁定）。
4. Failed 后事件（A/B）：进入 Failed 后再发任何 Set 事件均 REJECTED，`reason` 保留首个非有限输入的描述；C 包无此路径，预留未测。
5. Reset 保留累计统计：复位回 Empty，但 `eventTotal` 等计数不清零；空统计 `Empty` 全零，避免 0 被误读成跑过一趟无收口。
6. 浮点等值：同参幂等用原始 `Float ==` 比对；归一后的节奏 / 暖调 / 仪式感只在测试里以 1e-4 容差断言，不做严格等值。

### 认知成本

- 三包结构同构：Spec / State / Event(sealed) / Mark / Stage / Host / Stats 七件套，新接手者读懂一包即可类推另两包；Host 内迁移顺序统一为「事件总数 → Failed/空态拒入 → 有限值校验 → 钳制 → 幂等比对 → 分支计数 → 刷新阶段 → 发布快照」。
- 命名前缀不同形：目录前缀为 `shelftorus / inkochre / readingpropylaeum`，包内领域前缀为 `Torus / Ochre / Propylaeum`（Host/Stats/Event 用目录前缀，Spec/State/Mark/Stage 用领域前缀）；对照见 §2 锚点表，跨包引用时需按表核对，避免望文生义拼错符号名。
- 统计字段按包取子集：A `misalignedCount`、B `dulledCount`、C `shadowedCount`，其余 eventTotal / rejectedCount / clampedCount / idempotentCount / successCount 三包同名同义。

## §6 未验证项

- 编译与单测执行留云端 CI：沙箱禁本地编译（gradlew / gradle / javac / kotlinc 一次未跑），类型解析、可空性、JUnit 运行期红绿与 45 条断言期望值待测试轮验。
- 静态闸覆盖不到：真类型推断、重载绑定、sealed `when` 穷尽性、泛型约束，只有云端 clean 编译 + `testAppDebugUnitTest` 能判。
- 接线另单：本层尚无 app/main 生产调用方；orphan 默认根不覆盖 core 目录，接线后回扫静态引用。

## §7 交接

1. 三包 Host 尚未接线；后续视觉层 / 装配单接入时分别订阅 `ShelftorusHost` / `InkochreHost` / `ReadingpropylaeumHost`，事件入口统一为 `dispatch(event)`，只读消费 `state` / `stage` / `lastMark` / `stats`。
2. 统计口径与观测打点对齐 §2 末段；`snapshot()` 键名稳定，勿在接线侧改名。
3. 本单未碰避让清单与工作区既有未提交改动；三包之间无 import，后续若需共享规则应下沉公共件，不得反向依赖其他 host 子包。
4. 包 C 的 Failed 预留分支见 §8 第 1 条，激活前先裁输入类型。

## §8 新发现问题

- 包 C `fail()` / `INVALID` / `Failed` 为预留收口，当前无公共输入可达：两字段恒为 Int，不存在 NaN / 无穷大入口。｜处置：已处置（Model/Host KDoc 注明预留；与仓内 readingpinacotheca 同一做法；后续若接入浮点事件再补有限值校验）。
- lint 脚本全仓建声明表在满槽并发下前台易超时（rc=124 前科）：本次显式 12 文件、后台窗口内返回 PASS，未撞超时；逐文件驱动同样重复建表，省不掉冷启动成本。｜处置：已入队（后续可考虑声明表落盘缓存，避免每次进程重建）。
- 三包含义阈值分散在各 Host 私有伴生常量（40 段 / 700℃ / 4000mm），无集中阈值表；后续若要调参需逐包改常量。｜处置：已入队（达到三包以上同构件后再抽公共阈值件，避免过早抽象）。
- 目录前缀与领域前缀不同形（`readingpropylaeum` vs `Propylaeum`），跨包拼接符号名有拼错风险。｜处置：已处置（§2 锚点表 + §5 认知成本段已写明对照；后续新包沿用同一约定并在派单里注明）。

域: core/host/{shelftorus,inkochre,readingpropylaeum}
未验证: 编译+单测，待 green-next
state: 待验
RECEIPT: W517 | 新建 12 | 测试 45 条 | 判废 0 | 对照组 0
