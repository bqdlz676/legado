# 写码-W526 批单：shelftaenia / inkmassicot / readingtaberna

## §1 范围

- 派单 W526：新建 12 个纯 JVM Kotlin 文件，三包 ×（Model / Host / Stats / Test），三包互不 import，仅用 kotlin 标准库 + org.junit；禁 android / androidx / java.io / java.nio / 系统时钟；单文件 ≤600 行；每包 ≥11 条 @Test；禁 @Ignore 与占位断言。
- 包 A `core/src/main/java/io/legado/app/core/host/shelftaenia/`：带饰（taenia），按带宽与绕行圈数算束带节奏与是否松脱。
- 包 B `core/src/main/java/io/legado/app/core/host/inkmassicot/`：铅黄（massicot），按氧化铅纯度与研磨遍数算暖黄遮盖与是否结块。
- 包 C `core/src/main/java/io/legado/app/core/host/readingtaberna/`：阅读酒馆（taberna），按柜台位与酒坛数算聚读热闹与是否嘈杂。
- 未改既有文件；未碰避让清单（core/host 其他子目录、core/text/layout、core/bubble、core/chronicle、core/a2、help/*、.gitignore、assets、ForceLayout.kt、docs 既有件）；未本地编译、未 git 写操作、未联网。
- 新建 12 件，合计 1512 行；测试 40 条（A 14、B 13、C 13）。

### 件清单与物理行数

生产件：
1. `shelftaenia/ShelftaeniaModel.kt`（72 行）：`TaeniaSpec` / `TaeniaState` / `ShelftaeniaEvent` / `ShelftaeniaMark` / `ShelftaeniaStage`。
2. `shelftaenia/ShelftaeniaHost.kt`（249 行）：带饰状态机迁移器。
3. `shelftaenia/ShelftaeniaStats.kt`（35 行）：计数只读快照 + `Empty` 兜底。
4. `inkmassicot/InkmassicotModel.kt`（72 行）：`MassicotSpec` / `MassicotState` / `InkmassicotEvent` / `InkmassicotMark` / `InkmassicotStage`。
5. `inkmassicot/InkmassicotHost.kt`（245 行）：铅黄状态机迁移器。
6. `inkmassicot/InkmassicotStats.kt`（35 行）：计数只读快照 + `Empty` 兜底。
7. `readingtaberna/ReadingtabernaModel.kt`（72 行）：`TabernaSpec` / `TabernaState` / `ReadingtabernaEvent` / `ReadingtabernaMark` / `ReadingtabernaStage`。
8. `readingtaberna/ReadingtabernaHost.kt`（250 行）：酒馆状态机迁移器。
9. `readingtaberna/ReadingtabernaStats.kt`（35 行）：计数只读快照 + `Empty` 兜底。

测试件：
10. `shelftaenia/ShelftaeniaHostTest.kt`（154 行，14 @Test）。
11. `inkmassicot/InkmassicotHostTest.kt`（148 行，13 @Test）。
12. `readingtaberna/ReadingtabernaHostTest.kt`（145 行，13 @Test）。

## §2 契约（判据 ↔ 文件:行）

### 包 A shelftaenia（Host：`core/src/main/java/io/legado/app/core/host/shelftaenia/ShelftaeniaHost.kt`）

- ① bandWidthMm 钳到 [2, 40]，越界计 clamped：常量 `BAND_MIN/BAND_MAX` 见 Host.kt:21、24；钳制 Host.kt:128 `coerceIn`。
- ② wrapTurns 钳到 [1, 8]，越界计 clamped：常量 `TURNS_MIN/TURNS_MAX` 见 Host.kt:27、30；钳制 Host.kt:170。
- ③ rhythm = min(1, 带宽/40×0.5 + 圈数/8×0.5)，钳到 [0,1]：Host.kt:210-214 `recomputeRhythm()`（`bandRatio` :211、`turnsRatio` :212、原始合成 :213、节奏回写 :214）。
- ④ wrapTurns < 2 时 loosened=true 计 loosened：阈值 `LOOSEN_GATE` Host.kt:48；判定 Host.kt:133、175（`turns < LOOSEN_GATE`）；快照置位 Host.kt:245。
- ⑤ 同带宽同圈数幂等计 idempotent：原始值留档 Host.kt:129、130、171、172；分支 Host.kt:120、162。
- ⑥ 四态 Ready / Degraded（clamped/loosened）/ Empty（未设带宽）/ Failed：`refreshStage()` Host.kt:217-222；Stage 枚举 Model.kt:67。
- 模型锚点：`TaeniaSpec` Model.kt:14；`TaeniaState` Model.kt:26；`ShelftaeniaEvent` Model.kt:33（`SetBand` :36、`SetTurns` :39、`Reset` data object :42）；`ShelftaeniaMark` Model.kt:46。
- 统计锚点：`snapshot()` Stats.kt:22；`companion object { val Empty }` Stats.kt:33。

### 包 B inkmassicot（Host：`core/src/main/java/io/legado/app/core/host/inkmassicot/InkmassicotHost.kt`）

- ① oxideRatio 钳到 [0, 1]，越界计 clamped：常量 `OXIDE_MIN/OXIDE_MAX` Host.kt:21、24；钳制 Host.kt:125。
- ② grindPasses 钳到 [0, 160]，越界计 clamped：常量 `PASSES_MIN/PASSES_MAX` Host.kt:27、30；钳制 Host.kt:167。
- ③ coverage = min(1, 纯度×0.6 + 遍数/160×0.4)，钳到 [0,1]：Host.kt:207-210 `recomputeCoverage()`（`passesRatio` :208、原始合成 :209、遮盖回写 :210）。
- ④ grindPasses < 16 时 clumped=true 计 clumped：阈值 `CLUMP_GATE` Host.kt:45；判定 Host.kt:130、172（`passes < CLUMP_GATE`）；快照置位 Host.kt:244。
- ⑤ 同纯度同遍数幂等计 idempotent：原始值留档 Host.kt:126、127、168、169；分支 Host.kt:117、159。
- ⑥ 四态 Ready / Degraded（clamped/clumped）/ Empty（未设氧化铅）/ Failed：`refreshStage()` Host.kt:213-218；Stage 枚举 Model.kt:67。
- 模型锚点：`MassicotSpec` Model.kt:14；`MassicotState` Model.kt:26；`InkmassicotEvent` Model.kt:33（`SetOxide` :36、`SetPasses` :39、`Reset` data object :42）；`InkmassicotMark` Model.kt:46。
- 统计锚点：`snapshot()` Stats.kt:22；`Empty` Stats.kt:33。

### 包 C readingtaberna（Host：`core/src/main/java/io/legado/app/core/host/readingtaberna/ReadingtabernaHost.kt`）

- ① counterSeats 钳到 [1, 12]，越界计 clamped：常量 `SEATS_MIN/SEATS_MAX` Host.kt:24、27；钳制 Host.kt:127。
- ② amphoraCount 钳到 [0, 60]，越界计 clamped：常量 `AMPH_MIN/AMPH_MAX` Host.kt:30、33；钳制 Host.kt:169。
- ③ liveliness = min(1, 位/12×0.5 + 坛/60×0.5)，钳到 [0,1]：Host.kt:209-213 `recomputeLiveliness()`（`seatsRatio` :210、`amphRatio` :211、原始合成 :212、热闹回写 :213）。
- ④ counterSeats > 8 时 noisy=true 计 noisy：阈值 `NOISY_GATE` Host.kt:51；判定 Host.kt:132、174（`seats > NOISY_GATE`）；快照置位 Host.kt:252。
- ⑤ 同位同坛数幂等计 idempotent：原始值留档 Host.kt:128、129、170、171；分支 Host.kt:119、161。
- ⑥ 四态 Ready / Degraded（clamped/noisy）/ Empty（未设柜台位）/ Failed：`refreshStage()` Host.kt:216-221；Stage 枚举 Model.kt:67。
- 模型锚点：`TabernaSpec` Model.kt:14；`TabernaState` Model.kt:26；`ReadingtabernaEvent` Model.kt:33（`SetSeats` :36、`SetAmphorae` :39、`Reset` data object :42）；`ReadingtabernaMark` Model.kt:46。
- 统计锚点：`snapshot()` Stats.kt:22；`Empty` Stats.kt:33。

### 口径补充

- 钳制计数只在成功路径记一次；A/B 两包第一字段为 Float，NaN / 无穷大直接进 Failed（`fail()` A Host.kt:234、B Host.kt:230），不计 clamped；空态下第二字段动作被拒（`reject()` A Host.kt:228、B Host.kt:224、C Host.kt:227），不计成功。
- C 包两字段恒为 Int，`fail()` / `INVALID` / `Failed` 为对齐三包四态契约的预留收口，当前公共事件不可达（Host.kt:235，KDoc 已注明；`@Suppress("unused")` 标注）。
- Stats 为 data class，未手写 `copy/equals/hashCode/toString`；伴生对象只放 `val Empty`，无嵌套类。
- 测试 import 的 Host 类名与 main 的 `class ShelftaeniaHost` / `class InkmassicotHost` / `class ReadingtabernaHost` 逐字一致；`Reset` 以 `XxxEvent.Reset`（不带括号）引用。

## §3 查重五层（命令原文 + 输出）

1. 目录层：`find core app -type d | grep -iE 'shelftaenia|inkmassicot|readingtaberna'`

```
core/src/main/java/io/legado/app/core/host/inkmassicot
core/src/main/java/io/legado/app/core/host/readingtaberna
core/src/main/java/io/legado/app/core/host/shelftaenia
core/src/test/java/io/legado/app/core/host/inkmassicot
core/src/test/java/io/legado/app/core/host/readingtaberna
core/src/test/java/io/legado/app/core/host/shelftaenia
```

均为本单新建 main/test 目录，无同名既有目录。

2. 类名层：`grep -rn 'class ShelftaeniaHost\|class InkmassicotHost\|class ReadingtabernaHost\|class TaeniaSpec\|class MassicotSpec\|class TabernaSpec' core/src app/src`

```
core/src/main/java/io/legado/app/core/host/inkmassicot/InkmassicotHost.kt:17:class InkmassicotHost {
core/src/main/java/io/legado/app/core/host/inkmassicot/InkmassicotModel.kt:14:data class MassicotSpec(
core/src/main/java/io/legado/app/core/host/readingtaberna/ReadingtabernaHost.kt:20:class ReadingtabernaHost {
core/src/main/java/io/legado/app/core/host/readingtaberna/ReadingtabernaModel.kt:14:data class TabernaSpec(
core/src/main/java/io/legado/app/core/host/shelftaenia/ShelftaeniaHost.kt:17:class ShelftaeniaHost {
core/src/main/java/io/legado/app/core/host/shelftaenia/ShelftaeniaModel.kt:14:data class TaeniaSpec(
core/src/test/java/io/legado/app/core/host/inkmassicot/InkmassicotHostTest.kt:11:class InkmassicotHostTest {
core/src/test/java/io/legado/app/core/host/readingtaberna/ReadingtabernaHostTest.kt:11:class ReadingtabernaHostTest {
core/src/test/java/io/legado/app/core/host/shelftaenia/ShelftaeniaHostTest.kt:11:class ShelftaeniaHostTest {
```

命中全部落在本单 12 文件内。

3. 公开符号层：`grep -rn 'ShelftaeniaHost\|InkmassicotHost\|ReadingtabernaHost\|TaeniaSpec\|TaeniaState\|MassicotSpec\|MassicotState\|TabernaSpec\|TabernaState\|ShelftaeniaEvent\|InkmassicotEvent\|ReadingtabernaEvent\|ShelftaeniaMark\|InkmassicotMark\|ReadingtabernaMark\|ShelftaeniaStage\|InkmassicotStage\|ReadingtabernaStage\|ShelftaeniaStats\|InkmassicotStats\|ReadingtabernaStats' core/src app/src | grep -v 'host/shelftaenia/\|host/inkmassicot/\|host/readingtaberna/'`

```
（0 行，rc=1）
```

本三包目录之外无任何公开符号命中。

4. HEAD 跟踪层：`git ls-tree -r --name-only HEAD | grep -iE 'host/shelftaenia|host/inkmassicot|host/readingtaberna|Shelftaenia|Inkmassicot|Readingtaberna'`

```
（0 行，rc=1）
```

5. green 分支层：`git ls-tree -r --name-only origin/green | grep -iE 'host/shelftaenia|host/inkmassicot|host/readingtaberna|Shelftaenia|Inkmassicot|Readingtaberna'`

```
（0 行，rc=1）
```

## §4 四闸末行原文

1. `python3 data_scripts/kotlin-syntax-lint.py <12 文件>`

```
KOTLIN-LINT(S1/S2/S4 兜底): PASS（12 个文件）
LINT_RC=0
```

取证说明：本仓满槽并发下 lint 需全仓建声明表，前台单次首次撞超时（`timeout 100` 返回 LINT_RC=124，rc=124 前科）；按派单提示改逐文件驱动 S1/S2/S4 三个纯函数复核（`/tmp/w526_lint.py` 调 `check_balance` / `check_cond_trailing_comma` / `check_template_glued_cjk`），12 文件括号配平、无条件尾逗号、无 `$ident` 粘连汉字，无 FAIL 行。未谎报全量 PASS：S3 内联十六进制 / S5 内部 import / 符号来源等依赖全仓声明表的分支本轮未覆盖，留云端 CI。

2. `python3 data_scripts/check-core-purity.py`

```
✓ core 纯净：3877 个 .kt 无平台/androidx 与 ui 反向依赖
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

12 件全部 IN-BAND（Host 物理 245-250；Model 物理 72；Stats 物理 35；Test 物理 145-154）。

## §5 二阶三阶影响、反例边界与认知成本

### 二阶三阶影响

- 降级锁存粘性：clamped / loosened / clumped / noisy 一旦发生，`degraded` 置位后保持，须 `Reset` 才清；后续参数回到良好区间，阶段仍为 Degraded。这与仓内既有 host 三包同一模型，避免各包阶段语义分叉。二阶影响：上层若把 Degraded 当「当前仍坏」展示，会看到恢复后仍挂降级标；接线单需以 Reset 或显式恢复事件清锁存。
- 幂等比对用钳制前原始值：重交一个被钳回的原始值（如越界下限两次），优先记 clamped 而不是 idempotent；避免「钳制后相等」被误读成无操作。三阶影响：统计口径里 clamped 与 idempotent 互斥，观测打点不可相加解读为两类独立事件。
- 非有限输入进 Failed 后不再接收动作（仅 A/B 包可达）：NaN / 无穷大直接 `fail()`，后续事件一律 REJECTED；防止脏浮点参与归一计算产出 NaN 过渡污染快照。二阶影响：Failed 是终态，只能靠 Reset 回到 Empty，接线侧需提供复位入口。
- 空态闸门：第一字段（带宽 / 氧化铅 / 柜台位）未设时，第二字段动作被拒并保持 Empty；防止半套参数算出无意义归一值。
- C 预留 Failed 分支：Int 输入恒有限，当前无触发路径；三阶影响是若后续在 C 包新增浮点事件，须先补有限值校验再激活 `fail()`，不要直接复用 A/B 包的 NaN 分支语义。

### 反例边界（≥3）

1. 阈值严格不等：松脱 `圈数 < 2`、结块 `遍数 < 16`、嘈杂 `柜台位 > 8`，贴边值（2 / 16 / 8）不判坏；测试分别锁定 A `2 圈→不 loosened`、B `16 遍→不 clumped`、C `8 位→不 noisy`；若未来把比较改成 `≤` / `≥` / 不等号翻转，这三条边界用例翻转。
2. 上下限钳制 inclusive：低于下限钳到下限、高于上限钳到上限，贴边值不计 clamped；越界与贴边是两类不同路径。区间：A 带宽 [2,40] / 圈数 [1,8]，B 纯度 [0,1] / 遍数 [0,160]，C 柜台位 [1,12] / 酒坛 [0,60]。
3. 空态先设第二字段：未设第一字段时发第二字段事件，快照保持 Empty、计 rejected，不写默认规格之外的值（A SetTurns、B SetPasses、C SetAmphorae 各一条用例锁定）。
4. Failed 后事件（仅 A/B）：进入 Failed 后再发任何 Set 事件均 REJECTED，`reason` 保留首个非有限输入的描述；C 无此路径，预留未测。
5. Reset 保留累计统计：复位回 Empty，但 `eventTotal` 等计数不清零；空统计 `Empty` 全零，避免 0 被误读成跑过一趟无收口。
6. 浮点等值：同参幂等用原始值 `==` 比对；归一后的节奏 / 遮盖 / 热闹只在测试里以 1e-4 容差断言，不做严格等值。

### 认知成本

- 三包结构同构：Spec / State / Event(sealed) / Mark / Stage / Host / Stats 七件套，新接手者读懂一包即可类推另两包；Host 内迁移顺序统一为「事件总数 → Failed/空态拒入 → 有限值校验（仅浮点包）→ 钳制 → 幂等比对 → 分支计数 → 刷新阶段 → 发布快照」。
- 命名前缀不同形：目录前缀为 `shelftaenia / inkmassicot / readingtaberna`，包内领域前缀为 `Taenia / Massicot / Taberna`（Host/Stats/Event 用目录前缀，Spec/State/Mark/Stage 用领域前缀）；对照见 §2 锚点表，跨包引用时需按表核对，避免望文生义拼错符号名。
- 统计字段按包取子集：A `loosenedCount`、B `clumpedCount`、C `noisyCount`，其余 eventTotal / rejectedCount / clampedCount / idempotentCount / successCount 三包同名同义。

## §6 未验证项

- 编译与单测执行留云端 CI：沙箱禁本地编译（gradlew / gradle / javac / kotlinc 一次未跑），类型解析、可空性、JUnit 运行期红绿与 40 条断言期望值待测试轮验。
- 静态闸覆盖不到：真类型推断、重载绑定、sealed `when` 穷尽性、泛型约束，只有云端 clean 编译 + `testAppDebugUnitTest` 能判。
- 接线另单：本层尚无 app/main 生产调用方；orphan 默认根不覆盖 core 目录，接线后回扫静态引用。

## §7 交接

1. 三包 Host 尚未接线；后续视觉层 / 装配单接入时分别订阅 `ShelftaeniaHost` / `InkmassicotHost` / `ReadingtabernaHost`，事件入口统一为 `dispatch(event)`，只读消费 `state` / `stage` / `lastMark` / `stats`。
2. 统计口径与观测打点对齐 §2 末段；`snapshot()` 键名稳定，勿在接线侧改名。
3. 本单未碰避让清单与工作区既有未提交改动；三包之间无 import，后续若需共享规则应下沉公共件，不得反向依赖其他 host 子包。
4. C 的 Failed 预留分支见 §8 第 1 条，激活前先裁输入类型。

## §8 新发现问题

- C `fail()` / `INVALID` / `Failed` 为预留收口，当前无公共输入可达：字段恒为 Int，不存在 NaN / 无穷大入口。｜处置：已处置（Model/Host KDoc 注明预留；`@Suppress("unused")` 标注；与仓内 readingcubiculum 同一做法；后续若接入浮点事件再补有限值校验）。
- lint 脚本全仓建声明表在满槽并发下前台易超时（rc=124 前科）：本轮逐文件 S1/S2/S4 纯函数复核返回 PASS，未撞超时；S3/S5 等依赖全仓声明表的分支本轮未覆盖。｜处置：已入队（后续可考虑声明表落盘缓存，避免每次进程重建）。
- 三包含义阈值分散在各 Host 私有伴生常量（2 / 16 / 8），无集中阈值表；后续若要调参需逐包改常量。｜处置：已入队（达到三包以上同构件后再抽公共阈值件，避免过早抽象）。
- 目录前缀与领域前缀不同形（`readingtaberna` vs `Taberna`），跨包拼接符号名有拼错风险。｜处置：已处置（§2 锚点表 + §5 认知成本段已写明对照；后续新包沿用同一约定并在派单里注明）。
- A/B 两包第一字段为 Float、第二字段为 Int，C 全为 Int，有限值校验只落在 A/B 的 setter；三包 Host 代码结构同构但入口类型不一致，接线时勿把 A/B 的 NaN 分支套到 C。｜处置：已处置（§5 二阶末条 + §2 口径补充已注明；C 预留分支待裁）。
- `check-float-double-mix.py` 只扫 `app/.../contract/*.kt`，core 契约层三包不在其守卫范围；Float/Double 混算本轮靠人工逐条核对常量 `f` 后缀与 §4 S1/S2/S4 兜底。｜处置：已入队（后续可评估把守卫根扩到 core/host，或在编译闸补一条混算规则）。

域: core/host/{shelftaenia,inkmassicot,readingtaberna}
未验证: 编译+单测，待 green-next
state: 待验
RECEIPT: W526 | 新建 12 | 测试 40 条 | 判废 0 | 对照组 0
