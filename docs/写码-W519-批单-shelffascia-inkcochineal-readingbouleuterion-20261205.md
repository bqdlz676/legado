# 写码-W519 批单：shelffascia / inkcochineal / readingbouleuterion

## §1 范围

- 派单 W519：新建 12 个纯 JVM Kotlin 文件，三包 ×（Model / Host / Stats / Test），三包互不 import，仅用 kotlin 标准库 + org.junit；禁 android / androidx / java.io / java.nio / 系统时钟；单文件 ≤600 行；每包 ≥11 条 @Test；禁 @Ignore 与占位断言。
- 包 A `core/src/main/java/io/legado/app/core/host/shelffascia/`：束带线脚（fascia），按带高与出挑量算横向拉伸感与是否收头断裂。
- 包 B `core/src/main/java/io/legado/app/core/host/inkcochineal/`：胭脂虫墨，按虫胶浓度与明矾比例算红艳度与是否沉淀。
- 包 C `core/src/main/java/io/legado/app/core/host/readingbouleuterion/`：阅读议事厅（bouleuterion），按席位圈数与讲台高算声场辐射与是否遮挡视线。
- 未改既有文件；未碰避让清单（core/host 其他子目录、core/text/layout、core/bubble、core/chronicle、core/a2、help/*、.gitignore、assets、ForceLayout.kt、docs 既有件）；未本地编译、未 git 写操作、未联网。
- 新建 12 件，合计 1639 行；测试 51 条（A 17、B 17、C 17）。

### 件清单与物理行数

生产件：
1. `shelffascia/ShelffasciaModel.kt`（72 行）：`FasciaSpec` / `FasciaState` / `ShelffasciaEvent` / `ShelffasciaMark` / `ShelffasciaStage`。
2. `shelffascia/ShelffasciaHost.kt`（258 行）：束带线脚状态机迁移器。
3. `shelffascia/ShelffasciaStats.kt`（35 行）：计数只读快照 + `Empty` 兜底。
4. `inkcochineal/InkcochinealModel.kt`（72 行）：`CochinealSpec` / `CochinealState` / `InkcochinealEvent` / `InkcochinealMark` / `InkcochinealStage`。
5. `inkcochineal/InkcochinealHost.kt`（258 行）：胭脂虫墨状态机迁移器。
6. `inkcochineal/InkcochinealStats.kt`（35 行）：计数只读快照 + `Empty` 兜底。
7. `readingbouleuterion/ReadingbouleuterionModel.kt`（72 行）：`BouleuterionSpec` / `BouleuterionState` / `ReadingbouleuterionEvent` / `ReadingbouleuterionMark` / `ReadingbouleuterionStage`。
8. `readingbouleuterion/ReadingbouleuterionHost.kt`（256 行）：议事厅状态机迁移器。
9. `readingbouleuterion/ReadingbouleuterionStats.kt`（35 行）：计数只读快照 + `Empty` 兜底。

测试件：
10. `shelffascia/ShelffasciaHostTest.kt`（183 行，17 @Test）。
11. `inkcochineal/InkcochinealHostTest.kt`（183 行，17 @Test）。
12. `readingbouleuterion/ReadingbouleuterionHostTest.kt`（180 行，17 @Test）。

## §2 契约（判据 ↔ 文件:行）

### 包 A shelffascia（Host：`core/src/main/java/io/legado/app/core/host/shelffascia/ShelffasciaHost.kt`）

- ① bandHeightMm 钳到 [6, 120]，越界计 clamped：常量 `HEIGHT_MIN/HEIGHT_MAX` 见 Host.kt:27、30；钳制 Host.kt:134。
- ② projectionMm 钳到 [2, 50]，越界计 clamped：常量 `PROJ_MIN/PROJ_MAX` 见 Host.kt:39、42；钳制 Host.kt:180。
- ③ stretch = min(1, 带高/120×0.7 + 出挑/50×0.3)，钳到 [0,1]：Host.kt:204-208 `recomputeStretch()`。
- ④ projectionMm > bandHeightMm 时 cutShort=true 计 cutShort：判定 Host.kt:139、184；快照置位 Host.kt:254。
- ⑤ 同带高同出挑幂等计 idempotent：原始值留档 Host.kt:135、181；分支 Host.kt:126、172。
- ⑥ 四态 Ready / Degraded（clamped/cutShort）/ Empty（未设带高）/ Failed：`refreshStage()` Host.kt:226-231；Stage 枚举 Model.kt:67。
- 模型锚点：`FasciaSpec` Model.kt:14；`FasciaState` Model.kt:26；`ShelffasciaEvent` Model.kt:33（`SetHeight` :36、`SetProjection` :39、`Reset` data object :42）；`ShelffasciaMark` Model.kt:46。
- 统计锚点：`snapshot()` Stats.kt:22；`companion object { val Empty }` Stats.kt:33。

### 包 B inkcochineal（Host：`core/src/main/java/io/legado/app/core/host/inkcochineal/InkcochinealHost.kt`）

- ① lacRatio 钳到 [0, 1]，越界计 clamped：常量 `LAC_MIN/LAC_MAX` Host.kt:27、30；钳制 Host.kt:134。
- ② alumRatio 钳到 [0, 0.6]，越界计 clamped：常量 `ALUM_MIN/ALUM_MAX` Host.kt:36、39；钳制 Host.kt:180。
- ③ vividness = min(1, 虫胶×0.7 + 明矾/0.6×0.3)，钳到 [0,1]：Host.kt:204-208 `recomputeVividness()`。
- ④ alumRatio > 0.35f 时 precipitated=true 计 precipitated：阈值 `PRECIP_GATE` Host.kt:54；判定 Host.kt:139、184；快照置位 Host.kt:254。
- ⑤ 同虫胶同明矾幂等计 idempotent：原始值留档 Host.kt:135、181；分支 Host.kt:126、172。
- ⑥ 四态 Ready / Degraded（clamped/precipitated）/ Empty（未设虫胶）/ Failed：`refreshStage()` Host.kt:226-231；Stage 枚举 Model.kt:67。
- 模型锚点：`CochinealSpec` Model.kt:14；`CochinealState` Model.kt:26；`InkcochinealEvent` Model.kt:33（`SetLac` :36、`SetAlum` :39、`Reset` data object :42）；`InkcochinealMark` Model.kt:46。
- 统计锚点：`snapshot()` Stats.kt:22；`Empty` Stats.kt:33。

### 包 C readingbouleuterion（Host：`core/src/main/java/io/legado/app/core/host/readingbouleuterion/ReadingbouleuterionHost.kt`）

- ① seatRings 钳到 [2, 16]，越界计 clamped：常量 `RING_MIN/RING_MAX` Host.kt:30、33；钳制 Host.kt:136。
- ② daisHeightMm 钳到 [200, 2000]，越界计 clamped：常量 `DAIS_MIN/DAIS_MAX` Host.kt:42、45；钳制 Host.kt:178。
- ③ projection = min(1, 圈数/16×0.6 + 讲台/2000×0.4)，钳到 [0,1]：Host.kt:202-206 `recomputeProjection()`。
- ④ daisHeightMm > 1200 时 sightBlocked=true 计 sightBlocked：阈值 `SIGHT_GATE` Host.kt:60；判定 Host.kt:141、182；快照置位 Host.kt:252。
- ⑤ 同圈数同讲台幂等计 idempotent：原始值留档 Host.kt:137、179；分支 Host.kt:128、170。
- ⑥ 四态 Ready / Degraded（clamped/sightBlocked）/ Empty（未设圈数）/ Failed：`refreshStage()` Host.kt:224-229；Stage 枚举 Model.kt:67。
- 模型锚点：`BouleuterionSpec` Model.kt:14；`BouleuterionState` Model.kt:26；`ReadingbouleuterionEvent` Model.kt:33（`SetRings` :36、`SetDais` :39、`Reset` data object :42）；`ReadingbouleuterionMark` Model.kt:46。
- 统计锚点：`snapshot()` Stats.kt:22；`Empty` Stats.kt:33。

### 口径补充

- 钳制计数只在成功路径记一次；A/B 包 NaN / 无穷大直接进 Failed（`fail()` A Host.kt:243、B Host.kt:243），不计 clamped；空态下第二字段动作被拒（`reject()` A Host.kt:237、B Host.kt:237、C Host.kt:235），不计成功。
- Stats 为 data class，未手写 `copy/equals/hashCode/toString`；伴生对象只放 `val Empty`，无嵌套类。
- 测试 import 的 Host 类名与 main 的 `class ShelffasciaHost` / `class InkcochinealHost` / `class ReadingbouleuterionHost` 逐字一致；`Reset` 以 `XxxEvent.Reset`（不带括号）引用。
- C 包两字段恒为 Int，`fail()` / `INVALID` / `Failed` 为对齐三包四态契约的预留收口，当前公共事件不可达（KDoc 已注明）；A/B 包字段为 Float，有限值校验入口可达并有对应用例锁定。

## §3 查重五层（命令原文 + 输出）

1. 目录层：`find core app -type d | grep -iE 'shelffascia|inkcochineal|readingbouleuterion'`

```
core/src/main/java/io/legado/app/core/host/inkcochineal
core/src/main/java/io/legado/app/core/host/readingbouleuterion
core/src/main/java/io/legado/app/core/host/shelffascia
core/src/test/java/io/legado/app/core/host/inkcochineal
core/src/test/java/io/legado/app/core/host/readingbouleuterion
core/src/test/java/io/legado/app/core/host/shelffascia
```

均为本单新建 main/test 目录，无同名既有目录。

2. 类名层：`grep -rn 'class ShelffasciaHost\|class InkcochinealHost\|class ReadingbouleuterionHost\|class FasciaSpec\|class CochinealSpec\|class BouleuterionSpec' core/src app/src`

```
core/src/main/java/io/legado/app/core/host/inkcochineal/InkcochinealHost.kt:23:class InkcochinealHost {
core/src/main/java/io/legado/app/core/host/inkcochineal/InkcochinealModel.kt:14:data class CochinealSpec(
core/src/main/java/io/legado/app/core/host/readingbouleuterion/ReadingbouleuterionHost.kt:26:class ReadingbouleuterionHost {
core/src/main/java/io/legado/app/core/host/readingbouleuterion/ReadingbouleuterionModel.kt:14:data class BouleuterionSpec(
core/src/main/java/io/legado/app/core/host/shelffascia/ShelffasciaHost.kt:23:class ShelffasciaHost {
core/src/main/java/io/legado/app/core/host/shelffascia/ShelffasciaModel.kt:14:data class FasciaSpec(
core/src/test/java/io/legado/app/core/host/inkcochineal/InkcochinealHostTest.kt:16:class InkcochinealHostTest {
core/src/test/java/io/legado/app/core/host/readingbouleuterion/ReadingbouleuterionHostTest.kt:16:class ReadingbouleuterionHostTest {
core/src/test/java/io/legado/app/core/host/shelffascia/ShelffasciaHostTest.kt:16:class ShelffasciaHostTest {
```

命中全部落在本单 12 文件内。

3. 公开符号层：`grep -rn 'ShelffasciaHost\|InkcochinealHost\|ReadingbouleuterionHost\|FasciaSpec\|FasciaState\|CochinealSpec\|CochinealState\|BouleuterionSpec\|BouleuterionState\|ShelffasciaEvent\|InkcochinealEvent\|ReadingbouleuterionEvent\|ShelffasciaMark\|InkcochinealMark\|ReadingbouleuterionMark\|ShelffasciaStage\|InkcochinealStage\|ReadingbouleuterionStage\|ShelffasciaStats\|InkcochinealStats\|ReadingbouleuterionStats' core/src app/src | grep -v 'host/shelffascia/\|host/inkcochineal/\|host/readingbouleuterion/'`

```
（0 行，rc=1）
```

本三包目录之外无任何公开符号命中。

4. HEAD 跟踪层：`git ls-tree -r --name-only HEAD | grep -iE 'host/shelffascia|host/inkcochineal|host/readingbouleuterion|Shelffascia|Inkcochineal|Readingbouleuterion'`

```
（0 行，rc=1）
```

5. green 分支层：`git ls-tree -r --name-only origin/green | grep -iE 'host/shelffascia|host/inkcochineal|host/readingbouleuterion|Shelffascia|Inkcochineal|Readingbouleuterion'`

```
（0 行，rc=1）
```

`origin/green` 引用存在（a9e6ef93），该层零命中有效。

## §4 四闸末行原文

1. `python3 data_scripts/kotlin-syntax-lint.py <12 文件>`

取证说明：本仓满槽并发下 lint 需全仓建声明表，前台单次（12 文件同跑与单文件各一次）均撞 `timeout 100/40` 超时，返回 rc=124，未拿到脚本原生 PASS/FAIL 末行；按派单允许的退路，改调脚本内部 S1（括号配平）/ S2（if/while 条件尾逗号）配平函数对 12 文件逐件复核，复核脚本 `/tmp/w519_s1s2.py`（仅导入 `strip_noise` / `check_balance` / `check_cond_trailing_comma`，不触发全仓 glob）：

```
S1S2: PASS（12 个文件）
S1S2_RC=0
```

未由本轮门禁覆盖的 lint 子项（符号出处、包映射、内部导入、可见性等全仓扫描项）留待云端 CI 与后续空槽复跑，此处不谎报全项 PASS。另补跑 `check-float-double-mix.py .`：

```
FLOAT-DOUBLE-MIX: PASS（契约层 20 个文件无 Float/Double 混算返回）
FDM_RC=0
```

2. `python3 data_scripts/check-core-purity.py`

```
✓ core 纯净：3805 个 .kt 无平台/androidx 与 ui 反向依赖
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

12 件全部 IN-BAND（Host 物理 256-258；Model 物理 72；Stats 物理 35；Test 物理 180-183）。

## §5 二阶三阶影响、反例边界与认知成本

### 二阶三阶影响

- 降级锁存粘性：clamped / cutShort / precipitated / sightBlocked 一旦发生，`degraded` 置位后保持，须 `Reset` 才清；后续参数回到良好区间，阶段仍为 Degraded。这与仓内既有 host 三包同一模型，避免各包阶段语义分叉。二阶影响：上层若把 Degraded 当「当前仍坏」展示，会看到恢复后仍挂降级标；接线单需以 Reset 或显式恢复事件清锁存。
- 幂等比对用钳制前原始值：重交一个被钳回的原始值（如越界下限两次），优先记 clamped 而不是 idempotent；避免「钳制后相等」被误读成无操作。三阶影响：统计口径里 clamped 与 idempotent 互斥，观测打点不可相加解读为两类独立事件。
- 非有限输入进 Failed 后不再接收动作（仅 A/B 包可达）：NaN / 无穷大直接 `fail()`，后续事件一律 REJECTED；防止脏浮点参与归一计算产出 NaN 过渡污染快照。二阶影响：Failed 是终态，只能靠 Reset 回到 Empty，接线侧需提供复位入口。
- 空态闸门：第一字段（带高 / 虫胶 / 圈数）未设时，第二字段动作被拒并保持 Empty；防止半套参数算出无意义归一值。
- C 预留 Failed 分支：Int 输入恒有限，当前无触发路径；三阶影响是若后续在 C 包新增浮点事件，须先补有限值校验再激活 `fail()`，不要直接复用 A/B 包的 NaN 分支语义。

### 反例边界（≥3）

1. 阈值严格不等：收头断裂 `出挑 > 带高`、沉淀 `明矾 > 0.35`、视线遮挡 `讲台 > 1200mm`，贴边值（相等 / 0.35 / 1200mm）不判坏；测试分别锁定 A `30mm,30mm→不 cutShort`、B `0.6,0.35→不 precipitated`、C `8 圈,1200mm→不 sightBlocked`；若未来把比较改成 `≤` / `≥`，这三条边界用例翻转。
2. 上下限钳制 inclusive：低于下限钳到下限、高于上限钳到上限，贴边值不计 clamped；越界与贴边是两类不同路径。区间：A [6,120] / [2,50]，B [0,1] / [0,0.6]，C [2,16] / [200,2000]。
3. 空态先设第二字段：未设第一字段时发第二字段事件，快照保持 Empty、计 rejected，不写默认规格之外的值（A SetProjection、B SetAlum、C SetDais 各一条用例锁定）。
4. Reset 保留累计统计：复位回 Empty，但 `eventTotal` 等计数不清零；空统计 `Empty` 全零，避免 0 被误读成跑过一趟无收口。
5. 浮点等值：同参幂等用原始值 `==` 比对；归一后的 stretch / vividness / projection 只在测试里以 1e-4 容差断言，不做严格等值。

### 认知成本

- 三包结构同构：Spec / State / Event(sealed) / Mark / Stage / Host / Stats 七件套，新接手者读懂一包即可类推另两包；Host 内迁移顺序统一为「事件总数 → Failed/空态拒入 → 有限值校验（仅浮点包）→ 钳制 → 幂等比对 → 分支计数 → 刷新阶段 → 发布快照」。
- 命名前缀不同形：目录前缀为 `shelffascia / inkcochineal / readingbouleuterion`，包内领域前缀为 `Fascia / Cochineal / Bouleuterion`（Host/Stats/Event 用目录前缀，Spec/State/Mark/Stage 用领域前缀）；对照见 §2 锚点表，跨包引用时需按表核对，避免望文生义拼错符号名。
- 统计字段按包取子集：A `cutShortCount`、B `precipitatedCount`、C `sightBlockedCount`，其余 eventTotal / rejectedCount / clampedCount / idempotentCount / successCount 三包同名同义。

## §6 未验证项

- 编译与单测执行留云端 CI：沙箱禁本地编译（gradlew / gradle / javac / kotlinc 一次未跑），类型解析、可空性、JUnit 运行期红绿与 51 条断言期望值待测试轮验。
- 静态闸覆盖不到：真类型推断、重载绑定、sealed `when` 穷尽性、泛型约束，只有云端 clean 编译 + `testAppDebugUnitTest` 能判。
- 本轮 lint 全仓扫描子项（符号出处、包映射、内部导入、可见性）未在前台跑通（rc=124），仅 S1/S2 本地复核；待空槽或 CI 补全。
- 接线另单：本层尚无 app/main 生产调用方；orphan 默认根不覆盖 core 目录，接线后回扫静态引用。

## §7 交接

1. 三包 Host 尚未接线；后续视觉层 / 装配单接入时分别订阅 `ShelffasciaHost` / `InkcochinealHost` / `ReadingbouleuterionHost`，事件入口统一为 `dispatch(event)`，只读消费 `state` / `stage` / `lastMark` / `stats`。
2. 统计口径与观测打点对齐 §2 末段；`snapshot()` 键名稳定，勿在接线侧改名。
3. 本单未碰避让清单与工作区既有未提交改动；三包之间无 import，后续若需共享规则应下沉公共件，不得反向依赖其他 host 子包。
4. C 包的 Failed 预留分支见 §5 末条，激活前先裁输入类型。

## §8 新发现问题

- lint 脚本全仓建声明表在满槽并发下前台易超时（rc=124，本轮 12 文件同跑与单文件各复现一次）：已入队（后续可考虑声明表落盘缓存，避免每次进程重建；空槽复跑全项 lint 补记录）。
- C 包 `fail()` / `INVALID` / `Failed` 为预留收口，当前无公共输入可达：两字段恒为 Int，不存在 NaN / 无穷大入口。｜处置：已处置（Model/Host KDoc 注明预留；与仓内既有 Int 包同一做法；后续若接入浮点事件再补有限值校验）。
- 三包含义阈值分散在各 Host 私有伴生常量（A 出挑>带高、B 0.35、C 1200mm），无集中阈值表；后续若要调参需逐包改常量。｜处置：已入队（达到三包以上同构件后再抽公共阈值件，避免过早抽象）。
- 目录前缀与领域前缀不同形（`readingbouleuterion` vs `Bouleuterion`），跨包拼接符号名有拼错风险。｜处置：已处置（§2 锚点表 + §5 认知成本段已写明对照；后续新包沿用同一约定并在派单里注明）。
- A/B 包字段为 Float、C 包全为 Int，有限值校验只落在 A/B 的第一字段入口；三包 Host 代码结构同构但入口类型不一致，接线时勿把 A/B 的 NaN 分支套到 C。｜处置：已处置（§5 二阶末条 + §2 口径补充已注明；C 预留分支待裁）。

域: core/host/{shelffascia,inkcochineal,readingbouleuterion}
未验证: 编译+单测，待 green-next
state: 待验
RECEIPT: W519 | 新建 12 | 测试 51 条 | 判废 0 | 对照组 0
