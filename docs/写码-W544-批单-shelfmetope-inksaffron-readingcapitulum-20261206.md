# 写码-W544 批单：shelfmetope / inksaffron / readingcapitulum

## §1 范围

- 派单 W544：新建 12 个纯 JVM Kotlin 文件，三包 ×（Model / Host / Stats / Test），三包互不 import，仅用 kotlin 标准库 + org.junit；禁 android / androidx / java.io / java.nio / 系统时钟；每包 ≥11 条 @Test；禁 @Ignore 与占位断言。
- 包 A `core/src/main/java/io/legado/app/core/host/shelfmetope/`：间板（metope），按板宽与浮雕深度算立面节奏与是否空洞。
- 包 B `core/src/main/java/io/legado/app/core/host/inksaffron/`：番红花（saffron），按花丝占比与浸提温度算金黄明度与是否褐变。
- 包 C `core/src/main/java/io/legado/app/core/host/readingcapitulum/`：议事厅（capitulum），按座次环数与议事时长算定议效率与是否僵持。
- 未改既有文件；未碰避让清单（core/host 其他子目录、core/text/layout、core/bubble、core/chronicle、core/a2、help/*、.gitignore、assets、ForceLayout.kt、docs 既有件）；未本地编译、未 git 写操作、未联网。
- 开工前已 `git ls-files "core/src/*/java/io/legado/app/core/host/<包名>/*"` 三包各查一遍，0 命中；磁盘目录亦不存在，无撞名覆盖。
- 新建 12 件，合计 1681 物理行；测试 56 条（A 20、B 19、C 17）。

### 件清单与物理行数

生产件：
1. `shelfmetope/ShelfmetopeModel.kt`（72 行）：`MetopeSpec` / `MetopeState` / `ShelfmetopeEvent` / `ShelfmetopeMark` / `ShelfmetopeStage`。
2. `shelfmetope/ShelfmetopeHost.kt`（265 行）：间板状态机迁移器。
3. `shelfmetope/ShelfmetopeStats.kt`（35 行）：计数只读快照 + `Empty` 兜底。
4. `inksaffron/InksaffronModel.kt`（72 行）：`SaffronSpec` / `SaffronState` / `InksaffronEvent` / `InksaffronMark` / `InksaffronStage`。
5. `inksaffron/InksaffronHost.kt`（261 行）：番红花状态机迁移器。
6. `inksaffron/InksaffronStats.kt`（35 行）：计数只读快照 + `Empty` 兜底。
7. `readingcapitulum/ReadingcapitulumModel.kt`（72 行）：`CapitulumSpec` / `CapitulumState` / `ReadingcapitulumEvent` / `ReadingcapitulumMark` / `ReadingcapitulumStage`。
8. `readingcapitulum/ReadingcapitulumHost.kt`（263 行）：议事厅状态机迁移器。
9. `readingcapitulum/ReadingcapitulumStats.kt`（35 行）：计数只读快照 + `Empty` 兜底。

测试件：
10. `shelfmetope/ShelfmetopeHostTest.kt`（202 行，20 @Test）。
11. `inksaffron/InksaffronHostTest.kt`（191 行，19 @Test）。
12. `readingcapitulum/ReadingcapitulumHostTest.kt`（178 行，17 @Test）。

## §2 契约（判据 ↔ 文件:行）

### 包 A shelfmetope（Host：`core/src/main/java/io/legado/app/core/host/shelfmetope/ShelfmetopeHost.kt`）

- ① panelWidthMm 钳到 [40, 900]，越界计 clamped：常量 `WIDTH_MIN/WIDTH_MAX` Host.kt:27、30；钳制判定 Host.kt:139、`coerceIn` Host.kt:140。
- ② reliefDepthMm 钳到 [0, 60]，越界计 clamped：常量 `DEPTH_MIN/DEPTH_MAX` Host.kt:39、42；钳制判定 Host.kt:187、`coerceIn` Host.kt:188。
- ③ rhythm = min(1, 宽/900×0.55 + 深/60×0.45)，钳到 [0,1]：Host.kt:210-214 `recomputeRhythm()`（基准 WIDTH_BASE:33、DEPTH_BASE:45，权重 WIDTH_WEIGHT:36 / DEPTH_WEIGHT:48；节奏回写 Host.kt:214）。
- ④ reliefDepthMm < 5f 时 hollow=true 计 hollow：阈值 `HOLLOW_GATE` Host.kt:57；判定 Host.kt:192（深度事件主判）、Host.kt:146（板宽事件回读）；快照置位 Host.kt:261。
- ⑤ 同宽同深幂等计 idempotent：原始值留档 Host.kt:141-142、189；分支 Host.kt:132、180。
- ⑥ 四态 Ready / Degraded（clamped/hollow）/ Empty（未设板宽）/ Failed：`refreshStage()` Host.kt:233-239；Stage 枚举 Model.kt:67。
- 模型锚点：`MetopeSpec` Model.kt:14；`MetopeState` Model.kt:26；`ShelfmetopeEvent` Model.kt:33（`SetWidth` :36、`SetDepth` :39、`Reset` data object :42）；`ShelfmetopeMark` Model.kt:46。
- 统计锚点：`snapshot()` Stats.kt:22；`companion object { val Empty }` Stats.kt:33。

### 包 B inksaffron（Host：`core/src/main/java/io/legado/app/core/host/inksaffron/InksaffronHost.kt`）

- ① threadRatio 钳到 [0, 1]，越界计 clamped：常量 `RATIO_MIN/RATIO_MAX` Host.kt:27、30；钳制判定 Host.kt:139、`coerceIn` Host.kt:140。
- ② steepTempC 钳到 [30, 100]，越界计 clamped：常量 `TEMP_MIN/TEMP_MAX` Host.kt:36、39；钳制判定 Host.kt:183、`coerceIn` Host.kt:184。
- ③ golden = min(1, 花丝×0.7 + (100-温)/70×0.3)，钳到 [0,1]：Host.kt:206-210 `recomputeGolden()`（权重 RATIO_WEIGHT:33、TEMP_FULL:42、TEMP_SPAN:45、TEMP_WEIGHT:48；金黄回写 Host.kt:210）。
- ④ steepTempC > 85 时 browned=true 计 browned：阈值 `BROWN_GATE` Host.kt:57；判定 Host.kt:188（温度事件主判）、Host.kt:146（占比事件回读）；快照置位 Host.kt:257。
- ⑤ 同比同温幂等计 idempotent：原始值留档 Host.kt:141-142、189；分支 Host.kt:132、176。
- ⑥ 四态 Ready / Degraded（clamped/browned）/ Empty（未设花丝）/ Failed：`refreshStage()` Host.kt:229-235；Stage 枚举 Model.kt:67。
- 模型锚点：`SaffronSpec` Model.kt:14；`SaffronState` Model.kt:26；`InksaffronEvent` Model.kt:33（`SetRatio` :36、`SetTemp` :39、`Reset` :42）；`InksaffronMark` Model.kt:46。
- 统计锚点：`snapshot()` Stats.kt:22；`Empty` Stats.kt:33。

### 包 C readingcapitulum（Host：`core/src/main/java/io/legado/app/core/host/readingcapitulum/ReadingcapitulumHost.kt`）

- ① seatRings 钳到 [1, 8]，越界计 clamped：常量 `RINGS_MIN/RINGS_MAX` Host.kt:30、33；钳制判定 Host.kt:141、`coerceIn` Host.kt:142。
- ② sessionMinutes 钳到 [15, 240]，越界计 clamped：常量 `MINUTES_MIN/MINUTES_MAX` Host.kt:45、48；钳制判定 Host.kt:185、`coerceIn` Host.kt:186。
- ③ consensus = min(1, (8-环)/7×0.5 + 时长/240×0.5)，钳到 [0,1]：Host.kt:208-212 `recomputeConsensus()`（基准 RINGS_BASE:36、RINGS_SPAN:39、MINUTES_BASE:51，权重 RINGS_WEIGHT:42 / MINUTES_WEIGHT:54；定议回写 Host.kt:212）。
- ④ sessionMinutes > 180 时 deadlock=true 计 deadlock：阈值 `DEADLOCK_GATE` Host.kt:63；判定 Host.kt:190（时长事件主判）、Host.kt:148（环数事件回读）；快照置位 Host.kt:259。
- ⑤ 同环同时长幂等计 idempotent：原始值留档 Host.kt:143-144、187；分支 Host.kt:134、178。
- ⑥ 四态 Ready / Degraded（clamped/deadlock）/ Empty（未设座次）/ Failed：`refreshStage()` Host.kt:231-237；Stage 枚举 Model.kt:67。
- 模型锚点：`CapitulumSpec` Model.kt:14；`CapitulumState` Model.kt:26；`ReadingcapitulumEvent` Model.kt:33（`SetRings` :36、`SetMinutes` :39、`Reset` :42）；`ReadingcapitulumMark` Model.kt:46。
- 统计锚点：`snapshot()` Stats.kt:22；`Empty` Stats.kt:33。

### 口径补充

- 钳制计数只在成功路径记一次；A/B 两包字段均为 Float，NaN / 无穷大在两个 setter 都直接进 Failed（`fail()` A Host.kt:250、B Host.kt:246），不计 clamped；空态下第二字段动作被拒（A Host.kt:170、B Host.kt:171、C Host.kt:172），不计成功。
- C 包两字段恒为 Int，`fail()` / `INVALID` / `Failed` 为对齐三包四态契约的预留收口，当前公共事件不可达（KDoc 已注明）。
- Stats 为 data class，未手写 `copy/equals/hashCode/toString`；伴生对象只放 `val Empty`，无嵌套类。
- 测试 import 的 Host 类名与 main 的 `class ShelfmetopeHost` / `class InksaffronHost` / `class ReadingcapitulumHost` 逐字一致；`Reset` 以 `XxxEvent.Reset`（不带括号）引用。
- B 温度为 Int，归一折算前显式 `temp.toFloat()`；C 环数 / 时长为 Int，折算前显式 `rings.toFloat()` / `minutes.toFloat()`，无 Int×Long 混算。

## §3 查重五层（命令原文 + 输出）

1. 目录层：`find core app -type d | grep -iE 'shelfmetope|inksaffron|readingcapitulum'`

```
core/src/main/java/io/legado/app/core/host/inksaffron
core/src/main/java/io/legado/app/core/host/readingcapitulum
core/src/main/java/io/legado/app/core/host/shelfmetope
core/src/test/java/io/legado/app/core/host/inksaffron
core/src/test/java/io/legado/app/core/host/readingcapitulum
core/src/test/java/io/legado/app/core/host/shelfmetope
```

六条均为本单新建 main/test 目录；无既有兄弟包子串命中。

2. 类名层：`grep -rn 'class ShelfmetopeHost\|class InksaffronHost\|class ReadingcapitulumHost\|class MetopeSpec\|class SaffronSpec\|class CapitulumSpec' core/src app/src`

```
core/src/main/java/io/legado/app/core/host/inksaffron/InksaffronHost.kt:23:class InksaffronHost {
core/src/main/java/io/legado/app/core/host/inksaffron/InksaffronModel.kt:14:data class SaffronSpec(
core/src/main/java/io/legado/app/core/host/readingcapitulum/ReadingcapitulumHost.kt:26:class ReadingcapitulumHost {
core/src/main/java/io/legado/app/core/host/readingcapitulum/ReadingcapitulumModel.kt:14:data class CapitulumSpec(
core/src/main/java/io/legado/app/core/host/shelfmetope/ShelfmetopeHost.kt:23:class ShelfmetopeHost {
core/src/main/java/io/legado/app/core/host/shelfmetope/ShelfmetopeModel.kt:14:data class MetopeSpec(
core/src/test/java/io/legado/app/core/host/inksaffron/InksaffronHostTest.kt:15:class InksaffronHostTest {
core/src/test/java/io/legado/app/core/host/readingcapitulum/ReadingcapitulumHostTest.kt:15:class ReadingcapitulumHostTest {
core/src/test/java/io/legado/app/core/host/shelfmetope/ShelfmetopeHostTest.kt:15:class ShelfmetopeHostTest {
```

命中全部落在本单 12 文件内。

3. 公开符号层：`grep -rn 'ShelfmetopeHost\|InksaffronHost\|ReadingcapitulumHost\|MetopeSpec\|MetopeState\|SaffronSpec\|SaffronState\|CapitulumSpec\|CapitulumState\|ShelfmetopeEvent\|InksaffronEvent\|ReadingcapitulumEvent\|ShelfmetopeMark\|InksaffronMark\|ReadingcapitulumMark\|ShelfmetopeStage\|InksaffronStage\|ReadingcapitulumStage\|ShelfmetopeStats\|InksaffronStats\|ReadingcapitulumStats' core/src app/src | grep -v 'host/shelfmetope/\|host/inksaffron/\|host/readingcapitulum/'`

```
（0 行，rc=1）
```

本三包目录之外无任何公开符号命中。

4. HEAD 跟踪层：`git ls-tree -r --name-only HEAD | grep -E 'host/shelfmetope/|host/inksaffron/|host/readingcapitulum/|Shelfmetope|Inksaffron|Readingcapitulum'`

```
（0 行，rc=1）
```

5. green 分支层：`git ls-tree -r --name-only origin/green | grep -E 'host/shelfmetope/|host/inksaffron/|host/readingcapitulum/|Shelfmetope|Inksaffron|Readingcapitulum'`

```
（0 行，rc=1）
```

`origin/green` 分支存在（17679 个跟踪文件，HEAD a9e6ef93），命中为 0 属真无重复，非分支缺失空判。

## §4 闸末行原文

1. `python3 data_scripts/kotlin-syntax-lint.py <逐文件>`（逐文件纯函数驱动）

```
KOTLIN-LINT-PURE: PURE-PASS（12 个文件，S1/S2/S3/S4/S5/S6/S7 纯函数复核）
PURE_RC=0
```

取证说明：本仓满槽并发下 lint 主流程需全仓建声明表，前台单次撞超时——`timeout 40 python3 data_scripts/kotlin-syntax-lint.py <单文件>` 返回 `RC=124`（与前科一致，不谎报全量 PASS）。按派单提示改逐文件驱动（`/tmp/w544_lint.py` 调 `check_balance` / `check_cond_trailing_comma` / `check_template_glued_cjk` / `check_inline_hex` / `check_internal_import` / `check_style_only_params` / `check_new_oversized`），12 文件括号配平、无条件尾逗号、无 `$ident` 粘连汉字、无 ui 裸色值、无 internal import、无 fontFamily 误挂 BasicText/Text、无超档文件，无 FAIL 行。未覆盖：依赖全仓声明表的分支（`check_import_package` / `check_symbol_origin` / `check_unit_ext_import` / `check_visibility`）本轮未跑，留云端 CI。另人工补扫 Float/Double 混算：代码内浮点常量统一 `f` 后缀，无 `/ 1.0`、`* 0.5`、`min(1.0, x)` 形态；无后缀小数仅出现在 KDoc 注释。

2. `python3 data_scripts/check-core-purity.py`

```
✓ core 纯净：4093 个 .kt 无平台/androidx 与 ui 反向依赖
PURITY_RC=0
```

3. `python3 data_scripts/check-orphan-entries.py --list`

```
ORPHAN_RC=124
```

口径点明：该脚本默认根为 astro/ 与 host/Sky*，本三包不在其扫描范围；本轮前台超时 124 未取到列表。本单公开符号外部 0 命中已由 §3 第 3 层自核（未接线里程碑状态）。

4. `python3 data_scripts/check-line-budget.py <12 文件>`

```
LINE-BUDGET: DONE（12 件，超档 0；只报不拦，档位以派单 R 为准）
BUDGET_RC=0
```

12 件全部 IN-BAND（Host 物理 261-265；Model 物理 72；Stats 物理 35；Test 物理 178-202），无超档；有效行 Host 172-179、Test 156-177，均落在 light/test 档内。

## §5 二阶三阶影响、反例边界与认知成本

### 二阶三阶影响

- 降级锁存粘性：clamped / hollow / browned / deadlock 一旦发生，`degraded` 置位后保持，须 `Reset` 才清；后续参数回到良好区间，阶段仍为 Degraded。这与仓内既有 host 三包同一模型，避免各包阶段语义分叉。二阶影响：上层若把 Degraded 当「当前仍坏」展示，会看到恢复后仍挂降级标；接线单需以 Reset 或显式恢复事件清锁存。
- 幂等比对用钳制前原始值：重交一个被钳回的原始值（如越界下限两次），优先记 clamped 而不是 idempotent；避免「钳制后相等」被误读成无操作。三阶影响：统计口径里 clamped 与 idempotent 互斥，观测打点不可相加解读为两类独立事件。
- 非有限输入进 Failed 后不再接收动作（A/B 两个浮点入口可达）：NaN / 无穷大直接 `fail()`，后续事件一律 REJECTED；防止脏浮点参与归一计算产出 NaN 过渡污染快照。二阶影响：Failed 是终态，只能靠 Reset 回到 Empty，接线侧需提供复位入口。
- 空态闸门：第一字段（板宽 / 花丝 / 座次）未设时，第二字段动作被拒并保持 Empty；防止半套参数算出无意义归一值。
- A/B 全包 Float、C 全包 Int：有限值校验只挂在浮点 setter。三阶影响是后续若给 Int 字段补浮点入口，须先补有限值校验再激活 `fail()`，不要直接复用浮点分支的 NaN 语义。
- C 预留 Failed 分支：Int 输入恒有限，当前无触发路径；三阶影响是若后续在 C 包新增浮点事件，须先补有限值校验再激活 `fail()`。

### 反例边界（≥3）

1. 阈值严格不等：空洞 `深 < 5`、褐变 `温 > 85`、僵持 `时长 > 180`，贴边值（深 5、温 85、时长 180）不判坏；另一侧深 2、温 86、时长 200 翻态。测试分别锁定 A `5 不空洞`、B `85 不褐变`、C `180 不僵持`；A `2 空洞`、B `86 褐变`、C `200 僵持` 锁翻态。若未来把比较改成 `≤` / `≥` / 不等号翻转，这六条边界用例翻转。
2. 上下限钳制 inclusive：低于下限钳到下限、高于上限钳到上限，贴边值不计 clamped；越界与贴边是两类不同路径。区间：A 板宽 [40,900] / 深度 [0,60]，B 占比 [0,1] / 温度 [30,100]，C 环数 [1,8] / 时长 [15,240]。
3. 空态先设第二字段：未设第一字段时发第二字段事件，快照保持 Empty、计 rejected，不写默认规格之外的值（A SetDepth、B SetTemp、C SetMinutes 各一条用例锁定）。
4. Failed 后事件（A/B 浮点入口）：进入 Failed 后再发任何 Set 事件均 REJECTED，`reason` 保留首个非有限输入的描述；C 无此路径，预留未测。
5. Reset 保留累计统计：复位回 Empty，但 `eventTotal` 等计数不清零；空统计 `Empty` 全零，避免 0 被误读成跑过一趟无收口。
6. 上限仍判坏：C 时长钳到上限 240 仍 > 180，判僵持；钳制归钳制、僵持归僵持，两条判定独立，不因被钳回就豁免坏标记（测试 `clamped upper minutes still counts deadlock` 锁定）；B 温度钳到 100 仍 > 85 褐变，同构。
7. 浮点等值：同参幂等用原始值 `==` 比对；归一后的 rhythm / golden / consensus 只在测试里以 1e-6 容差断言，不做严格等值。

### 认知成本

- 三包结构同构：Spec / State / Event(sealed) / Mark / Stage / Host / Stats 七件套，新接手者读懂一包即可类推另两包；Host 内迁移顺序统一为「事件总数 → Failed/空态拒入 → 有限值校验（仅浮点入口）→ 钳制 → 幂等比对 → 分支计数 → 刷新阶段 → 发布快照」。
- 命名前缀不同形：目录前缀为 `shelfmetope / inksaffron / readingcapitulum`，包内领域前缀为 `Metope / Saffron / Capitulum`（Host/Stats/Event 用目录前缀，Spec/State/Mark/Stage 用领域前缀）；对照见 §2 锚点表，跨包引用时需按表核对，避免望文生义拼错符号名。
- 统计字段按包取子集：A `hollowCount`、B `brownedCount`、C `deadlockCount`，其余 eventTotal / rejectedCount / clampedCount / idempotentCount / successCount 三包同名同义。

## §6 未验证项

- 编译与单测执行留云端 CI：沙箱禁本地编译（gradlew / gradle / javac / kotlinc 一次未跑），类型解析、可空性、sealed `when` 穷尽性、JUnit 运行期红绿与 56 条断言期望值待测试轮验。
- 静态闸覆盖不到：真类型推断、重载绑定、泛型约束、符号来源表与包归属，只有云端 clean 编译 + `testAppDebugUnitTest` 能判。
- 接线另单：本层尚无 app/main 生产调用方；orphan 默认根不覆盖 core 目录，接线后回扫静态引用。

## §7 交接

1. 三包 Host 尚未接线；后续视觉层 / 装配单接入时分别订阅 `ShelfmetopeHost` / `InksaffronHost` / `ReadingcapitulumHost`，事件入口统一为 `dispatch(event)`，只读消费 `state` / `stage` / `lastMark` / `stats`。
2. 统计口径与观测打点对齐 §2 末段；`snapshot()` 键名稳定，勿在接线侧改名。
3. 本单未碰避让清单与工作区既有未提交改动；三包之间无 import，后续若需共享规则应下沉公共件，不得反向依赖其他 host 子包。
4. C 的 Failed 预留分支见 §8 第 1 条，激活前先裁输入类型。

## §8 新发现问题

- C `fail()` / `INVALID` / `Failed` 为预留收口，当前无公共输入可达：字段恒为 Int，不存在 NaN / 无穷大入口。｜处置：已处置（Model/Host KDoc 注明预留；与仓内 readingapotheca / readingschola 同一做法；后续若接入浮点事件再补有限值校验）。
- lint 脚本全仓建声明表在满槽并发下前台易超时（本轮 `RC=124` 复现）：本轮逐文件 S1/S2/S3/S4/S5/S6/S7 + 超档纯函数复核返回 PURE-PASS，未撞超时；表依赖分支本轮未覆盖。｜处置：已入队（后续可考虑声明表落盘缓存，避免每次进程重建）。
- 三包含义阈值分散在各 Host 私有伴生常量（5f / 85 / 180 与各区间边界），无集中阈值表；后续若要调参需逐包改常量。｜处置：已入队（达到三包以上同构件后再抽公共阈值件，避免过早抽象）。
- 目录前缀与领域前缀不同形（`readingcapitulum` vs `Capitulum`、`inksaffron` vs `Saffron`、`shelfmetope` vs `Metope`），跨包拼接符号名有拼错风险。｜处置：已处置（§2 锚点表 + §5 认知成本段已写明对照；后续新包沿用同一约定并在派单里注明）。
- A/B 包字段全 Float、C 全包 Int，有限值校验只落在浮点入口；三包 Host 代码结构同构但入口类型不一致，接线时勿把 A/B 的 NaN 分支套到 C。｜处置：已处置（§5 二阶末条 + §2 口径补充已注明；C 预留分支待裁）。
- `check-float-double-mix.py` 只扫 `app/.../contract/*.kt`，core 契约层三包不在其守卫范围；Float/Double 混算本轮靠人工逐条核对常量 `f` 后缀与 §4 S1/S2/S4 兜底。｜处置：已入队（后续可评估把守卫根扩到 core/host，或在编译闸补一条混算规则）。
- 本单三包目录名互不构成前缀包含，目录层 / HEAD 层 grep 未出现子串误命中；后续派单命名仍应避开前缀包含关系（既往 `readingcella` / `readingcellarium` 曾误命中）。｜处置：已处置（§3 第 1/4/5 层已注明本单无过滤口径；命名规则沉淀入派单检查项）。

域: core/host/{shelfmetope,inksaffron,readingcapitulum}
未验证: 编译+单测，待云端 CI
state: 待验
RECEIPT: W544 | 新建 12 | 测试 56 条 | 判废 0 | 对照组 0
