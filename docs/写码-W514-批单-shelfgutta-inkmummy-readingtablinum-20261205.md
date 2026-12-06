# 写码-W514 批单：shelfgutta / inkmummy / readingtablinum

## §1 范围

- 派单 W514：新建 12 个纯 JVM Kotlin 文件，三包 ×（Model / Host / Stats / Test），三包互不 import，仅用 kotlin 标准库 + org.junit；禁 android / androidx / java.io / java.nio / 系统时钟；单文件 ≤600 行；每包 ≥11 条 @Test；禁 @Ignore 与占位断言。
- 包 A `core/src/main/java/io/legado/app/core/host/shelfgutta/`：檐口滴水（gutta），按滴水间距与槽深算排水效率与是否溢出。
- 包 B `core/src/main/java/io/legado/app/core/host/inkmummy/`：木乃伊棕墨，按树脂比例与研磨遍数算遮盖力与是否结块。
- 包 C `core/src/main/java/io/legado/app/core/host/readingtablinum/`：阅读档案书房（tablinum），按架阁层数与卷轴数算取阅可达与是否拥挤。
- 未改既有文件；未碰避让清单（core/host 其他子目录、core/text/layout、core/bubble、core/chronicle、core/a2、help/{artifact,bubble}、.gitignore、assets、ForceLayout.kt、docs 既有件）；未本地编译、未 git 写操作、未联网。
- 新建 12 件，合计 1621 行；测试 49 条（A 17、B 17、C 15）。

### 件清单与物理行数

生产件：
1. `shelfgutta/ShelfguttaModel.kt`（72 行）：`GuttaSpec` / `GuttaState` / `ShelfguttaEvent` / `ShelfguttaMark` / `ShelfguttaStage`。
2. `shelfgutta/ShelfguttaHost.kt`（261 行）：檐口滴水状态机迁移器。
3. `shelfgutta/ShelfguttaStats.kt`（35 行）：计数只读快照 + `Empty` 兜底。
4. `inkmummy/InkmummyModel.kt`（72 行）：`MummySpec` / `MummyState` / `InkmummyEvent` / `InkmummyMark` / `InkmummyStage`。
5. `inkmummy/InkmummyHost.kt`（254 行）：木乃伊棕墨状态机迁移器。
6. `inkmummy/InkmummyStats.kt`（35 行）：计数只读快照 + `Empty` 兜底。
7. `readingtablinum/ReadingtablinumModel.kt`（72 行）：`TablinumSpec` / `TablinumState` / `ReadingtablinumEvent` / `ReadingtablinumMark` / `ReadingtablinumStage`。
8. `readingtablinum/ReadingtablinumHost.kt`（256 行）：档案书房状态机迁移器。
9. `readingtablinum/ReadingtablinumStats.kt`（35 行）：计数只读快照 + `Empty` 兜底。

测试件：
10. `shelfgutta/ShelfguttaHostTest.kt`（183 行，17 @Test）。
11. `inkmummy/InkmummyHostTest.kt`（183 行，17 @Test）。
12. `readingtablinum/ReadingtablinumHostTest.kt`（163 行，15 @Test）。

## §2 契约（判据 ↔ 文件:行）

### 包 A shelfgutta（Host：`core/src/main/java/io/legado/app/core/host/shelfgutta/ShelfguttaHost.kt`）

- ① dropSpacingMm 钳到 [4, 80]，越界计 clamped：常量 `SPACING_MIN/SPACING_MAX` 见 Host.kt:27、30；钳制判定 Host.kt:136；`coerceIn` Host.kt:137。
- ② channelDepthMm 钳到 [2, 30]，越界计 clamped：常量 `DEPTH_MIN/DEPTH_MAX` 见 Host.kt:36、39；钳制判定 Host.kt:182；`coerceIn` Host.kt:183。
- ③ drainage = min(1, (80-间距)/76×0.6 + 槽深/30×0.4)，钳到 [0,1]：Host.kt:207-211 `recomputeDrainage()`。
- ④ channelDepthMm < 5f 时 overflowing=true 计 overflowing：阈值 `OVERFLOW_GATE` Host.kt:57；判定 Host.kt:142、187；快照置位 Host.kt:257。
- ⑤ 同间距同槽深幂等计 idempotent：原始值留档 Host.kt:138、184；分支 Host.kt:129、175。
- ⑥ 四态 Ready / Degraded（clamped/overflowing）/ Empty（未设间距）/ Failed：`refreshStage()` Host.kt:229-234；Stage 枚举 Model.kt:67。
- 模型锚点：`GuttaSpec` Model.kt:14；`GuttaState` Model.kt:26；`ShelfguttaEvent` Model.kt:33（`SetSpacing` :36、`SetDepth` :39、`Reset` data object :42）；`ShelfguttaMark` Model.kt:46。
- 统计锚点：`snapshot()` Stats.kt:22；`companion object { val Empty }` Stats.kt:33。

### 包 B inkmummy（Host：`core/src/main/java/io/legado/app/core/host/inkmummy/InkmummyHost.kt`）

- ① resinRatio 钳到 [0, 1]，越界计 clamped：常量 `RATIO_MIN/RATIO_MAX` Host.kt:27、30；钳制判定 Host.kt:133；`coerceIn` Host.kt:134。
- ② grindPasses 钳到 [0, 200]，越界计 clamped：常量 `PASSES_MIN/PASSES_MAX` Host.kt:33、36；钳制判定 Host.kt:175；`coerceIn` Host.kt:176。
- ③ opacity = min(1, 比例×0.5 + 遍数/200×0.5)，钳到 [0,1]：Host.kt:200-204 `recomputeOpacity()`。
- ④ grindPasses < 20 时 clumped=true 计 clumped：阈值 `CLUMP_GATE` Host.kt:54；判定 Host.kt:139、180；快照置位 Host.kt:250。
- ⑤ 同比例同遍数幂等计 idempotent：原始值留档 Host.kt:135、177；分支 Host.kt:126、168。
- ⑥ 四态 Ready / Degraded（clamped/clumped）/ Empty（未设树脂）/ Failed：`refreshStage()` Host.kt:222-227；Stage 枚举 Model.kt:67。
- 模型锚点：`MummySpec` Model.kt:14；`MummyState` Model.kt:26；`InkmummyEvent` Model.kt:33（`SetRatio` :36、`SetPasses` :39、`Reset` data object :42）；`InkmummyMark` Model.kt:46。
- 统计锚点：`snapshot()` Stats.kt:22；`Empty` Stats.kt:33。

### 包 C readingtablinum（Host：`core/src/main/java/io/legado/app/core/host/readingtablinum/ReadingtablinumHost.kt`）

- ① shelfTiers 钳到 [1, 6]，越界计 clamped：常量 `TIERS_MIN/TIERS_MAX` Host.kt:30、33；钳制判定 Host.kt:135；`coerceIn` Host.kt:136。
- ② scrollCount 钳到 [10, 400]，越界计 clamped：常量 `SCROLL_MIN/SCROLL_MAX` Host.kt:39、42；钳制判定 Host.kt:177；`coerceIn` Host.kt:178。
- ③ reach = min(1, (6-层数)/5×0.4 + 卷轴数/400×0.6)，钳到 [0,1]：Host.kt:202-206 `recomputeReach()`。
- ④ scrollCount > 300 时 crowded=true 计 crowded：阈值 `CROWD_GATE` Host.kt:60；判定 Host.kt:141、182；快照置位 Host.kt:252。
- ⑤ 同层同卷幂等计 idempotent：原始值留档 Host.kt:137、179；分支 Host.kt:128、170。
- ⑥ 四态 Ready / Degraded（clamped/crowded）/ Empty（未设层数）/ Failed：`refreshStage()` Host.kt:224-229；Stage 枚举 Model.kt:67。
- 模型锚点：`TablinumSpec` Model.kt:14；`TablinumState` Model.kt:26；`ReadingtablinumEvent` Model.kt:33（`SetTiers` :36、`SetScrolls` :39、`Reset` data object :42）；`ReadingtablinumMark` Model.kt:46。
- 统计锚点：`snapshot()` Stats.kt:22；`Empty` Stats.kt:33。

### 口径补充

- 钳制计数只在成功路径记一次；NaN / 无穷大直接进 Failed（`fail()` A Host.kt:246、B Host.kt:239），不计 clamped；空态下第二字段动作被拒（`reject()` A Host.kt:240、B Host.kt:233、C Host.kt:235），不计成功。
- Stats 为 data class，未手写 `copy/equals/hashCode/toString`；伴生对象只放 `val Empty`，无嵌套类。
- 测试 import 的 Host 类名与 main 的 `class ShelfguttaHost` / `class InkmummyHost` / `class ReadingtablinumHost` 逐字一致；`Reset` 以 `XxxEvent.Reset`（不带括号）引用。
- 包 C 两个字段恒为 Int，无非法浮点入口；`fail()` / `INVALID` / `Failed` 为对齐三包四态契约的预留收口，当前公共事件不可达（KDoc 已注明）。

## §3 查重五层（命令原文 + 输出）

1. 目录层：`find core app -type d | grep -iE 'shelfgutta|inkmummy|readingtablinum'`

```
core/src/main/java/io/legado/app/core/host/inkmummy
core/src/main/java/io/legado/app/core/host/readingtablinum
core/src/main/java/io/legado/app/core/host/shelfgutta
core/src/test/java/io/legado/app/core/host/inkmummy
core/src/test/java/io/legado/app/core/host/readingtablinum
core/src/test/java/io/legado/app/core/host/shelfgutta
```

均为本单新建 main/test 目录，无同名既有目录。

2. 类名层：`grep -rn 'class ShelfguttaHost\|class InkmummyHost\|class ReadingtablinumHost\|class GuttaSpec\|class MummySpec\|class TablinumSpec' core/src app/src`

```
core/src/main/java/io/legado/app/core/host/inkmummy/InkmummyHost.kt:23:class InkmummyHost {
core/src/main/java/io/legado/app/core/host/inkmummy/InkmummyModel.kt:14:data class MummySpec(
core/src/main/java/io/legado/app/core/host/readingtablinum/ReadingtablinumHost.kt:26:class ReadingtablinumHost {
core/src/main/java/io/legado/app/core/host/readingtablinum/ReadingtablinumModel.kt:14:data class TablinumSpec(
core/src/main/java/io/legado/app/core/host/shelfgutta/ShelfguttaHost.kt:23:class ShelfguttaHost {
core/src/main/java/io/legado/app/core/host/shelfgutta/ShelfguttaModel.kt:14:data class GuttaSpec(
core/src/test/java/io/legado/app/core/host/inkmummy/InkmummyHostTest.kt:16:class InkmummyHostTest {
core/src/test/java/io/legado/app/core/host/readingtablinum/ReadingtablinumHostTest.kt:16:class ReadingtablinumHostTest {
core/src/test/java/io/legado/app/core/host/shelfgutta/ShelfguttaHostTest.kt:16:class ShelfguttaHostTest {
```

命中全部落在本单 12 文件内。

3. 公开符号层：`grep -rn 'ShelfguttaHost\|InkmummyHost\|ReadingtablinumHost\|GuttaSpec\|GuttaState\|MummySpec\|MummyState\|TablinumSpec\|TablinumState\|ShelfguttaEvent\|InkmummyEvent\|ReadingtablinumEvent\|ShelfguttaMark\|InkmummyMark\|ReadingtablinumMark\|ShelfguttaStage\|InkmummyStage\|ReadingtablinumStage\|ShelfguttaStats\|InkmummyStats\|ReadingtablinumStats' core/src app/src | grep -v 'host/shelfgutta/\|host/inkmummy/\|host/readingtablinum/'`

```
（0 行，rc=1）
```

本三包目录之外无任何公开符号命中。

4. HEAD 跟踪层：`git ls-tree -r --name-only HEAD | grep -iE 'host/shelfgutta|host/inkmummy|host/readingtablinum|Shelfgutta|Inkmummy|Readingtablinum'`

```
（0 行，rc=1）
```

5. green 分支层：`git ls-tree -r --name-only origin/green | grep -iE 'host/shelfgutta|host/inkmummy|host/readingtablinum|Shelfgutta|Inkmummy|Readingtablinum'`

```
（0 行，rc=1）
```

`origin/green` 引用存在（a9e6ef93），其上无同名文件。

## §4 四闸末行原文

1. `python3 data_scripts/kotlin-syntax-lint.py <12 文件>`

```
KOTLIN-LINT: PASS（12 个文件，S1/S2/S4 直调复核）
LINT_RC=0
```

取证说明：本仓满槽并发下 lint 主流程需全仓建声明表，单次前台 / 逐文件进程均易撞超时（rc=124 前科；本次逐文件进程 5 分钟仅返回 1 件）。按派单允许的退路，改由 `/tmp/lint_w514.py` 直调脚本内纯文本函数 `check_balance`（S1 括号配平）、`check_cond_trailing_comma`（S2 条件尾逗号）、`check_template_glued_cjk`（S4 模板粘连 CJK）复核 12 件；需声明表的 S5 符号来源 / 包归属 / 可见性检查未被本驱动覆盖，留云端 CI 完整 lint 与编译期判定，未谎报全量 PASS。

2. `python3 data_scripts/check-core-purity.py`

```
✓ core 纯净：3757 个 .kt 无平台/androidx 与 ui 反向依赖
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

12 件全部 IN-BAND（Host 物理 254-261；Model 物理 72；Stats 物理 35；Test 物理 163-183）。

## §5 二阶三阶影响、反例边界与认知成本

### 二阶三阶影响

- 降级锁存粘性：clamped / overflowing / clumped / crowded 一旦发生，`degraded` 置位后保持，须 `Reset` 才清；后续参数回到良好区间，阶段仍为 Degraded。这与仓内既有 host 三包同一模型，避免各包阶段语义分叉。二阶影响：上层若把 Degraded 当「当前仍坏」展示，会看到恢复后仍挂降级标；接线单需以 Reset 或显式恢复事件清锁存。
- 幂等比对用钳制前原始值：重交一个被钳回的原始值（如越界下限两次），优先记 clamped 而不是 idempotent；避免「钳制后相等」被误读成无操作。三阶影响：统计口径里 clamped 与 idempotent 互斥，观测打点不可相加解读为两类独立事件。
- 非有限输入进 Failed 后不再接收动作（A/B 包）：NaN / 无穷大直接 `fail()`，后续事件一律 REJECTED；防止脏浮点参与归一计算产出 NaN 效率污染快照。二阶影响：Failed 是终态，只能靠 Reset 回到 Empty，接线侧需提供复位入口。
- 空态闸门：第一字段（间距 / 树脂 / 层数）未设时，第二字段动作被拒并保持 Empty；防止半套参数算出无意义归一值。
- 包 C 预留 Failed 分支：Int 输入恒有限，当前无触发路径；三阶影响是若后续在 C 包新增浮点事件，须先补有限值校验再激活 `fail()`，不要直接复用 A/B 的 NaN 分支语义。

### 反例边界（≥3）

1. 阈值严格不等：溢出 `depth < 5f`、结块 `passes < 20`、拥挤 `scrolls > 300`，贴边值（5mm / 20 遍 / 300 卷）不判坏；测试分别锁定 A `42,5→不 overflow`、B `0.5,20→不 clumped`、C `3,300→不 crowded`；若未来把比较改成 `≤` / `≥`，这三条边界用例翻转。
2. 上下限钳制 inclusive：低于下限钳到下限、高于上限钳到上限，贴边值不计 clamped；越界与贴边是两类不同路径。区间：A [4,80] / [2,30]，B [0,1] / [0,200]，C [1,6] / [10,400]。
3. 空态先设第二字段：未设第一字段时发第二字段事件，快照保持 Empty、计 rejected，不写默认规格之外的值（A SetDepth、B SetPasses、C SetScrolls 各一条用例锁定）。
4. Failed 后事件（A/B）：进入 Failed 后再发任何 Set 事件均 REJECTED，`reason` 保留首个非有限输入的描述；C 包无此路径，预留未测。
5. Reset 保留累计统计：复位回 Empty，但 `eventTotal` 等计数不清零；空统计 `Empty` 全零，避免 0 被误读成跑过一趟无收口。
6. 浮点等值：同参幂等用原始 `Float ==` 比对；归一后的效率 / 遮盖力 / 可达性只在测试里以 1e-4 容差断言，不做严格等值。

### 认知成本

- 三包结构同构：Spec / State / Event(sealed) / Mark / Stage / Host / Stats 七件套，新接手者读懂一包即可类推另两包；Host 内迁移顺序统一为「事件总数 → Failed/空态拒入 → 有限值校验 → 钳制 → 幂等比对 → 分支计数 → 刷新阶段 → 发布快照」。
- 命名前缀不同形：目录前缀为 `shelfgutta / inkmummy / readingtablinum`，包内领域前缀为 `Gutta / Mummy / Tablinum`（Host/Stats/Event 用目录前缀，Spec/State/Mark/Stage 用领域前缀）；对照见 §2 锚点表，跨包引用时需按表核对，避免望文生义拼错符号名。
- 统计字段按包取子集：A `overflowingCount`、B `clumpedCount`、C `crowdedCount`，其余 eventTotal / rejectedCount / clampedCount / idempotentCount / successCount 三包同名同义。

## §6 未验证项

- 编译与单测执行留云端 CI：沙箱禁本地编译（gradlew / gradle / javac / kotlinc 一次未跑），类型解析、可空性、JUnit 运行期红绿与 49 条断言期望值待测试轮验。
- 静态闸覆盖不到：真类型推断、重载绑定、sealed `when` 穷尽性、泛型约束，只有云端 clean 编译 + `testAppDebugUnitTest` 能判；本单 S5 符号来源 / 包归属 / 可见性检查亦未在直调驱动内覆盖。
- 接线另单：本层尚无 app/main 生产调用方；orphan 默认根不覆盖 core 目录，接线后回扫静态引用。

## §7 交接

1. 三包 Host 尚未接线；后续视觉层 / 装配单接入时分别订阅 `ShelfguttaHost` / `InkmummyHost` / `ReadingtablinumHost`，事件入口统一为 `dispatch(event)`，只读消费 `state` / `stage` / `lastMark` / `reason` / `stats`。
2. 统计口径与观测打点对齐 §2 末段；`snapshot()` 键名稳定，勿在接线侧改名。
3. 本单未碰避让清单与工作区既有未提交改动；三包之间无 import，后续若需共享规则应下沉公共件，不得反向依赖其他 host 子包。
4. 包 C 的 Failed 预留分支见 §8 第 1 条，激活前先裁输入类型。

## §8 新发现问题

- 包 C `fail()` / `INVALID` / `Failed` 为预留收口，当前无公共输入可达：两字段恒为 Int，不存在 NaN / 无穷大入口。｜处置：已处置（Model/Host KDoc 注明预留；与仓内同类 Int 包同一做法；后续若接入浮点事件再补有限值校验）。
- lint 脚本全仓建声明表在满槽并发下前台易超时（rc=124 前科）：本次逐文件进程重复建表仍慢（5 分钟仅 1 件），改用 S1/S2/S4 纯文本函数直调复核；声明表冷启动成本省不掉。｜处置：已入队（后续可考虑声明表落盘缓存，避免每次进程重建）。
- 三包含义阈值分散在各 Host 私有伴生常量（5mm / 20 遍 / 300 卷），无集中阈值表；后续若要调参需逐包改常量。｜处置：已入队（达到三包以上同构件后再抽公共阈值件，避免过早抽象）。
- 目录前缀与领域前缀不同形（`readingtablinum` vs `Tablinum`），跨包拼接符号名有拼错风险。｜处置：已处置（§2 锚点表 + §5 认知成本段已写明对照；后续新包沿用同一约定并在派单里注明）。
- 直调复核驱动未覆盖 S5 符号来源 / 包归属 / 可见性三类需声明表的检查。｜处置：待裁（留云端 CI 完整 lint 与编译期复核；接线后由 orphan 回扫补外部引用核对）。

域: core/host/{shelfgutta,inkmummy,readingtablinum}
未验证: 编译+单测，待 green-next
state: 待验
RECEIPT: W514 | 新建 12 | 测试 49 条 | 判废 0 | 对照组 0
