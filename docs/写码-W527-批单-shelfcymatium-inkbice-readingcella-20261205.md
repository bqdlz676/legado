# 写码-W527 批单：shelfcymatium / inkbice / readingcella

## §1 范围

- 派单 W527：新建 12 个纯 JVM Kotlin 文件，三包 ×（Model / Host / Stats / Test），三包互不 import，仅用 kotlin 标准库 + org.junit；禁 android / androidx / java.io / java.nio / 系统时钟；单文件 ≤600 行；每包 ≥11 条 @Test；禁 @Ignore 与占位断言。
- 包 A `core/src/main/java/io/legado/app/core/host/shelfcymatium/`：反曲线脚（cymatium），按弧背高与挑檐量算浪形过渡与是否折损。
- 包 B `core/src/main/java/io/legado/app/core/host/inkbice/`：石青（bice），按蓝铜矿纯度与胶量比例算青碧沉着与是否剥落。
- 包 C `core/src/main/java/io/legado/app/core/host/readingcella/`：阅读内室（cella），按墙厚与神龛数算专注隔离与是否回音。
- 未改既有文件；未碰避让清单（core/host 其他子目录、core/text/layout、core/bubble、core/chronicle、core/a2、help/*、.gitignore、assets、ForceLayout.kt、docs 既有件）；未本地编译、未 git 写操作、未联网。
- 新建 12 件，合计 1618 行；测试 51 条（A 17、B 17、C 17）。

### 件清单与物理行数

生产件：
1. `shelfcymatium/ShelfcymatiumModel.kt`（72 行）：`CymatiumSpec` / `CymatiumState` / `ShelfcymatiumEvent` / `ShelfcymatiumMark` / `ShelfcymatiumStage`。
2. `shelfcymatium/ShelfcymatiumHost.kt`（250 行）：反曲线脚状态机迁移器。
3. `shelfcymatium/ShelfcymatiumStats.kt`（35 行）：计数只读快照 + `Empty` 兜底。
4. `inkbice/InkbiceModel.kt`（72 行）：`BiceSpec` / `BiceState` / `InkbiceEvent` / `InkbiceMark` / `InkbiceStage`。
5. `inkbice/InkbiceHost.kt`（244 行）：石青状态机迁移器。
6. `inkbice/InkbiceStats.kt`（35 行）：计数只读快照 + `Empty` 兜底。
7. `readingcella/ReadingcellaModel.kt`（72 行）：`CellaSpec` / `CellaState` / `ReadingcellaEvent` / `ReadingcellaMark` / `ReadingcellaStage`。
8. `readingcella/ReadingcellaHost.kt`（246 行）：阅读内室状态机迁移器。
9. `readingcella/ReadingcellaStats.kt`（35 行）：计数只读快照 + `Empty` 兜底。

测试件：
10. `shelfcymatium/ShelfcymatiumHostTest.kt`（186 行，17 @Test）。
11. `inkbice/InkbiceHostTest.kt`（186 行，17 @Test）。
12. `readingcella/ReadingcellaHostTest.kt`（185 行，17 @Test）。

## §2 契约（判据 ↔ 文件:行）

### 包 A shelfcymatium（Host：`core/src/main/java/io/legado/app/core/host/shelfcymatium/ShelfcymatiumHost.kt`）

- ① ogeeHeightMm 钳到 [4, 60]，越界计 clamped：常量 `HEIGHT_MIN/HEIGHT_MAX` Host.kt:21、24；钳制判定 Host.kt:133、`coerceIn` Host.kt:134。
- ② projectionMm 钳到 [2, 40]，越界计 clamped：常量 `PROJ_MIN/PROJ_MAX` Host.kt:33、36；钳制判定 Host.kt:170、`coerceIn` Host.kt:171。
- ③ wave = min(1, 弧背/60×0.6 + 挑檐/40×0.4)，钳到 [0,1]：Host.kt:195-199 `recomputeWave()`（权重常量 HEIGHT_WEIGHT:30 / PROJ_WEIGHT:42，基准 HEIGHT_BASE:27 / PROJ_BASE:39；浪形回写 Host.kt:199）。
- ④ projectionMm×2 < ogeeHeightMm 时 fractured=true 计 fractured：倍数 `FRACTURE_PROJ_MULT` Host.kt:51；判定 Host.kt:139（弧背事件回读）、Host.kt:175（挑檐事件主判）；快照置位 Host.kt:246。
- ⑤ 同弧背同挑檐幂等计 idempotent：原始值留档 Host.kt:97、100；分支 Host.kt:126、163。
- ⑥ 四态 Ready / Degraded（clamped/fractured）/ Empty（未设弧背）/ Failed：`refreshStage()` Host.kt:218-223；Stage 枚举 Model.kt:67。
- 模型锚点：`CymatiumSpec` Model.kt:14；`CymatiumState` Model.kt:26；`ShelfcymatiumEvent` Model.kt:33（`SetHeight` :36、`SetProjection` :39、`Reset` data object :42）；`ShelfcymatiumMark` Model.kt:46。
- 统计锚点：`snapshot()` Stats.kt:22；`companion object { val Empty }` Stats.kt:33。

### 包 B inkbice（Host：`core/src/main/java/io/legado/app/core/host/inkbice/InkbiceHost.kt`）

- ① mineralRatio 钳到 [0, 1]，越界计 clamped：常量 `MINERAL_MIN/MINERAL_MAX` Host.kt:21、24；钳制判定 Host.kt:127、`coerceIn` Host.kt:128。
- ② binderRatio 钳到 [0, 1]，越界计 clamped：常量 `BINDER_MIN/BINDER_MAX` Host.kt:30、33；钳制判定 Host.kt:164、`coerceIn` Host.kt:165。
- ③ depth = min(1, 矿粉×0.7 + 胶量×0.3)，钳到 [0,1]：Host.kt:189-193 `recomputeDepth()`（权重 MINERAL_WEIGHT:27 / BINDER_WEIGHT:36；沉着回写 Host.kt:193）。
- ④ binderRatio < 0.15f 时 flaked=true 计 flaked：阈值 `FLAKE_GATE` Host.kt:45；判定 Host.kt:133（矿粉事件回读）、Host.kt:169（胶量事件主判）；快照置位 Host.kt:240。
- ⑤ 同矿粉同胶量幂等计 idempotent：原始值留档 Host.kt:91、94；分支 Host.kt:120、157。
- ⑥ 四态 Ready / Degraded（clamped/flaked）/ Empty（未设矿粉）/ Failed：`refreshStage()` Host.kt:212-217；Stage 枚举 Model.kt:67。
- 模型锚点：`BiceSpec` Model.kt:14；`BiceState` Model.kt:26；`InkbiceEvent` Model.kt:33（`SetMineral` :36、`SetBinder` :39、`Reset` :42）；`InkbiceMark` Model.kt:46。
- 统计锚点：`snapshot()` Stats.kt:22；`Empty` Stats.kt:33。

### 包 C readingcella（Host：`core/src/main/java/io/legado/app/core/host/readingcella/ReadingcellaHost.kt`）

- ① wallThicknessMm 钳到 [200, 2000]，越界计 clamped：常量 `WALL_MIN/WALL_MAX` Host.kt:21、24；钳制判定 Host.kt:129、`coerceIn` Host.kt:130。
- ② nicheCount 钳到 [0, 6]，越界计 clamped：常量 `NICHE_MIN/NICHE_MAX` Host.kt:33、36；钳制判定 Host.kt:166、`coerceIn` Host.kt:167。
- ③ seclusion = min(1, 墙厚/2000×0.6 + 神龛/6×0.4)，钳到 [0,1]：Host.kt:191-195 `recomputeSeclusion()`（基准 WALL_BASE:27 / NICHE_BASE:39，权重 WALL_WEIGHT:30 / NICHE_WEIGHT:42；隔离回写 Host.kt:195）。
- ④ nicheCount > 4 时 echoing=true 计 echoing：阈值 `ECHO_GATE` Host.kt:51；判定 Host.kt:135（墙厚事件回读）、Host.kt:171（神龛事件主判）；快照置位 Host.kt:242。
- ⑤ 同墙同龛幂等计 idempotent：原始值留档 Host.kt:97、100；分支 Host.kt:122、159。
- ⑥ 四态 Ready / Degraded（clamped/echoing）/ Empty（未设墙厚）/ Failed：`refreshStage()` Host.kt:214-219；Stage 枚举 Model.kt:67。
- 模型锚点：`CellaSpec` Model.kt:14；`CellaState` Model.kt:26；`ReadingcellaEvent` Model.kt:33（`SetWall` :36、`SetNiches` :39、`Reset` :42）；`ReadingcellaMark` Model.kt:46。
- 统计锚点：`snapshot()` Stats.kt:22；`Empty` Stats.kt:33。

### 口径补充

- 钳制计数只在成功路径记一次；A/B 两包字段均为 Float，NaN / 无穷大直接进 Failed（`fail()` A Host.kt:235、B Host.kt:229），不计 clamped；空态下第二字段动作被拒（`reject()` A Host.kt:229、B Host.kt:223、C Host.kt:225），不计成功。
- C 包两字段恒为 Int，`fail()` / `INVALID` / `Failed` 为对齐三包四态契约的预留收口，当前公共事件不可达（KDoc 已注明）。
- Stats 为 data class，未手写 `copy/equals/hashCode/toString`；伴生对象只放 `val Empty`，无嵌套类。
- 测试 import 的 Host 类名与 main 的 `class ShelfcymatiumHost` / `class InkbiceHost` / `class ReadingcellaHost` 逐字一致；`Reset` 以 `XxxEvent.Reset`（不带括号）引用。

## §3 查重五层（命令原文 + 输出）

1. 目录层：`find core app -type d | grep -iE 'shelfcymatium|inkbice|readingcella'`

```
core/src/main/java/io/legado/app/core/host/inkbice
core/src/main/java/io/legado/app/core/host/readingcella
core/src/main/java/io/legado/app/core/host/readingcellarium
core/src/main/java/io/legado/app/core/host/shelfcymatium
core/src/test/java/io/legado/app/core/host/inkbice
core/src/test/java/io/legado/app/core/host/readingcella
core/src/test/java/io/legado/app/core/host/readingcellarium
core/src/test/java/io/legado/app/core/host/shelfcymatium
```

其中 `readingcellarium` 为既有兄弟包（W497 已建），子串命中，非本单目录；本单新建 main/test 目录为 shelfcymatium / inkbice / readingcella 六条，无同名既有目录。

2. 类名层：`grep -rn 'class ShelfcymatiumHost\|class InkbiceHost\|class ReadingcellaHost\|class CymatiumSpec\|class BiceSpec\|class CellaSpec' core/src app/src`

```
core/src/main/java/io/legado/app/core/host/inkbice/InkbiceHost.kt:17:class InkbiceHost {
core/src/main/java/io/legado/app/core/host/inkbice/InkbiceModel.kt:14:data class BiceSpec(
core/src/main/java/io/legado/app/core/host/readingcella/ReadingcellaHost.kt:17:class ReadingcellaHost {
core/src/main/java/io/legado/app/core/host/readingcella/ReadingcellaModel.kt:14:data class CellaSpec(
core/src/main/java/io/legado/app/core/host/shelfcymatium/ShelfcymatiumHost.kt:17:class ShelfcymatiumHost {
core/src/main/java/io/legado/app/core/host/shelfcymatium/ShelfcymatiumModel.kt:14:data class CymatiumSpec(
core/src/test/java/io/legado/app/core/host/inkbice/InkbiceHostTest.kt:16:class InkbiceHostTest {
core/src/test/java/io/legado/app/core/host/readingcella/ReadingcellaHostTest.kt:16:class ReadingcellaHostTest {
core/src/test/java/io/legado/app/core/host/shelfcymatium/ShelfcymatiumHostTest.kt:16:class ShelfcymatiumHostTest {
```

命中全部落在本单 12 文件内。

3. 公开符号层：`grep -rn 'ShelfcymatiumHost\|InkbiceHost\|ReadingcellaHost\|CymatiumSpec\|CymatiumState\|BiceSpec\|BiceState\|CellaSpec\|CellaState\|ShelfcymatiumEvent\|InkbiceEvent\|ReadingcellaEvent\|ShelfcymatiumMark\|InkbiceMark\|ReadingcellaMark\|ShelfcymatiumStage\|InkbiceStage\|ReadingcellaStage\|ShelfcymatiumStats\|InkbiceStats\|ReadingcellaStats' core/src app/src | grep -v 'host/shelfcymatium/\|host/inkbice/\|host/readingcella/'`

```
（0 行，rc=1）
```

本三包目录之外无任何公开符号命中。

4. HEAD 跟踪层：`git ls-tree -r --name-only HEAD | grep -E 'host/shelfcymatium/|host/inkbice/|host/readingcella/|Shelfcymatium|Inkbice|Readingcella' | grep -v cellarium`

```
（0 行，rc=1）
```

（未过滤前的 `readingcellarium` 四条为既有 W497 件，子串前缀命中，已排除。）

5. green 分支层：`git ls-tree -r --name-only origin/green | grep -E 'host/shelfcymatium/|host/inkbice/|host/readingcella/|Shelfcymatium|Inkbice|Readingcella' | grep -v cellarium`

```
（0 行，rc=1）
```

## §4 四闸末行原文

1. `python3 data_scripts/kotlin-syntax-lint.py <12 文件>`

```
KOTLIN-LINT: PASS（12 个文件，S1/S2/S3/S4/S5/S6 纯函数复核）
LINT_RC=0
```

取证说明：本仓满槽并发下 lint 主流程需全仓建声明表，前台单次撞超时（`timeout 90` 返回 LINT_RC=124，rc=124 前科）；按派单提示改逐文件驱动（`/tmp/w527_lint.py` 调 `check_balance` / `check_cond_trailing_comma` / `check_template_glued_cjk` / `check_inline_hex` / `check_internal_import` / `check_style_only_params`），12 文件括号配平、无条件尾逗号、无 `$ident` 粘连汉字、无 ui 裸色值、无 internal import、无 fontFamily 误挂 BasicText/Text，无 FAIL 行。未谎报全量 PASS：依赖全仓声明表的分支（`check_import_package` / `check_symbol_origin` / `check_unit_ext_import` / `check_visibility` / `check_new_oversized`）本轮未覆盖，留云端 CI。另补跑 `check-float-double-mix.py`：该脚本只扫 `app/src/main/java/.../contract/*.kt`，本三包在 core 且非 contract 目录，不在其扫描范围，输出空判（契约层 20 文件 PASS）。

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

12 件全部 IN-BAND（Host 物理 244-250；Model 物理 72；Stats 物理 35；Test 物理 185-186）。

## §5 二阶三阶影响、反例边界与认知成本

### 二阶三阶影响

- 降级锁存粘性：clamped / fractured / flaked / echoing 一旦发生，`degraded` 置位后保持，须 `Reset` 才清；后续参数回到良好区间，阶段仍为 Degraded。这与仓内既有 host 三包同一模型，避免各包阶段语义分叉。二阶影响：上层若把 Degraded 当「当前仍坏」展示，会看到恢复后仍挂降级标；接线单需以 Reset 或显式恢复事件清锁存。
- 幂等比对用钳制前原始值：重交一个被钳回的原始值（如越界下限两次），优先记 clamped 而不是 idempotent；避免「钳制后相等」被误读成无操作。三阶影响：统计口径里 clamped 与 idempotent 互斥，观测打点不可相加解读为两类独立事件。
- 非有限输入进 Failed 后不再接收动作（仅 A/B 包可达）：NaN / 无穷大直接 `fail()`，后续事件一律 REJECTED；防止脏浮点参与归一计算产出 NaN 过渡污染快照。二阶影响：Failed 是终态，只能靠 Reset 回到 Empty，接线侧需提供复位入口。
- 空态闸门：第一字段（弧背 / 矿粉 / 墙厚）未设时，第二字段动作被拒并保持 Empty；防止半套参数算出无意义归一值。
- C 预留 Failed 分支：Int 输入恒有限，当前无触发路径；三阶影响是若后续在 C 包新增浮点事件，须先补有限值校验再激活 `fail()`，不要直接复用 A/B 包的 NaN 分支语义。

### 反例边界（≥3）

1. 阈值严格不等：折损 `挑檐×2 < 弧背`、剥落 `胶量 < 0.15f`、回音 `神龛 > 4`，贴边值（挑檐恰为弧背一半、胶量 0.15、神龛 4）不判坏；测试分别锁定 A `15×2=30 不折损`、B `0.15 不剥落`、C `4 龛不回音`；若未来把比较改成 `≤` / `≥` / 不等号翻转，这三条边界用例翻转。
2. 上下限钳制 inclusive：低于下限钳到下限、高于上限钳到上限，贴边值不计 clamped；越界与贴边是两类不同路径。区间：A 弧背 [4,60] / 挑檐 [2,40]，B 矿粉 [0,1] / 胶量 [0,1]，C 墙厚 [200,2000] / 神龛 [0,6]。
3. 空态先设第二字段：未设第一字段时发第二字段事件，快照保持 Empty、计 rejected，不写默认规格之外的值（A SetProjection、B SetBinder、C SetNiches 各一条用例锁定）。
4. Failed 后事件（仅 A/B）：进入 Failed 后再发任何 Set 事件均 REJECTED，`reason` 保留首个非有限输入的描述；C 无此路径，预留未测。
5. Reset 保留累计统计：复位回 Empty，但 `eventTotal` 等计数不清零；空统计 `Empty` 全零，避免 0 被误读成跑过一趟无收口。
6. 浮点等值：同参幂等用原始值 `==` 比对；归一后的 wave / depth / seclusion 只在测试里以 1e-4 容差断言，不做严格等值。

### 认知成本

- 三包结构同构：Spec / State / Event(sealed) / Mark / Stage / Host / Stats 七件套，新接手者读懂一包即可类推另两包；Host 内迁移顺序统一为「事件总数 → Failed/空态拒入 → 有限值校验（仅浮点包）→ 钳制 → 幂等比对 → 分支计数 → 刷新阶段 → 发布快照」。
- 命名前缀不同形：目录前缀为 `shelfcymatium / inkbice / readingcella`，包内领域前缀为 `Cymatium / Bice / Cella`（Host/Stats/Event 用目录前缀，Spec/State/Mark/Stage 用领域前缀）；对照见 §2 锚点表，跨包引用时需按表核对，避免望文生义拼错符号名。
- 统计字段按包取子集：A `fracturedCount`、B `flakedCount`、C `echoingCount`，其余 eventTotal / rejectedCount / clampedCount / idempotentCount / successCount 三包同名同义。

## §6 未验证项

- 编译与单测执行留云端 CI：沙箱禁本地编译（gradlew / gradle / javac / kotlinc 一次未跑），类型解析、可空性、sealed `when` 穷尽性、JUnit 运行期红绿与 51 条断言期望值待测试轮验。
- 静态闸覆盖不到：真类型推断、重载绑定、泛型约束、符号来源表与包归属，只有云端 clean 编译 + `testAppDebugUnitTest` 能判。
- 接线另单：本层尚无 app/main 生产调用方；orphan 默认根不覆盖 core 目录，接线后回扫静态引用。

## §7 交接

1. 三包 Host 尚未接线；后续视觉层 / 装配单接入时分别订阅 `ShelfcymatiumHost` / `InkbiceHost` / `ReadingcellaHost`，事件入口统一为 `dispatch(event)`，只读消费 `state` / `stage` / `lastMark` / `stats`。
2. 统计口径与观测打点对齐 §2 末段；`snapshot()` 键名稳定，勿在接线侧改名。
3. 本单未碰避让清单与工作区既有未提交改动；三包之间无 import，后续若需共享规则应下沉公共件，不得反向依赖其他 host 子包。
4. C 的 Failed 预留分支见 §8 第 1 条，激活前先裁输入类型。

## §8 新发现问题

- C `fail()` / `INVALID` / `Failed` 为预留收口，当前无公共输入可达：字段恒为 Int，不存在 NaN / 无穷大入口。｜处置：已处置（Model/Host KDoc 注明预留；与仓内 readingcubiculum 同一做法；后续若接入浮点事件再补有限值校验）。
- lint 脚本全仓建声明表在满槽并发下前台易超时（rc=124 前科）：本轮逐文件 S1/S2/S3/S4/S5/S6 纯函数复核返回 PASS，未撞超时；表依赖分支本轮未覆盖。｜处置：已入队（后续可考虑声明表落盘缓存，避免每次进程重建）。
- 三包含义阈值分散在各 Host 私有伴生常量（0.15f / 4 / 2f 倍数与各区间边界），无集中阈值表；后续若要调参需逐包改常量。｜处置：已入队（达到三包以上同构件后再抽公共阈值件，避免过早抽象）。
- 目录前缀与领域前缀不同形（`readingcella` vs `Cella`、`inkbice` vs `Bice`、`shelfcymatium` vs `Cymatium`），跨包拼接符号名有拼错风险。｜处置：已处置（§2 锚点表 + §5 认知成本段已写明对照；后续新包沿用同一约定并在派单里注明）。
- A/B 两包字段为 Float、C 全为 Int，有限值校验只落在 A/B 的两个 setter；三包 Host 代码结构同构但入口类型不一致，接线时勿把 A/B 的 NaN 分支套到 C。｜处置：已处置（§5 二阶末条 + §2 口径补充已注明；C 预留分支待裁）。
- `check-float-double-mix.py` 只扫 `app/.../contract/*.kt`，core 契约层三包不在其守卫范围；Float/Double 混算本轮靠人工逐条核对常量 `f` 后缀与 §4 S1/S2/S4 兜底。｜处置：已入队（后续可评估把守卫根扩到 core/host，或在编译闸补一条混算规则）。
- 既有兄弟包 `readingcellarium` 与本单 `readingcella` 互为子串前缀，目录层 / HEAD 层 grep 易误命中；查重须带 `grep -v cellarium` 或词边界。｜处置：已处置（§3 第 1/4 层已注明过滤口径；后续派单命名应避开前缀包含关系）。

域: core/host/{shelfcymatium,inkbice,readingcella}
未验证: 编译+单测，待 green-next
state: 待验
RECEIPT: W527 | 新建 12 | 测试 51 条 | 判废 0 | 对照组 0
