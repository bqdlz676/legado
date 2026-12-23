# 写码-W516 批单：shelfechinus / inkultramarine / readingodeon

## §1 范围

- 派单 W516：新建 12 个纯 JVM Kotlin 文件，三包 ×（Model / Host / Stats / Test），三包互不 import，仅用 kotlin 标准库 + org.junit；禁 android / androidx / java.io / java.nio / 系统时钟；单文件 ≤600 行；每包 ≥11 条 @Test；禁 @Ignore 与占位断言。
- 包 A `core/src/main/java/io/legado/app/core/host/shelfechinus/`：卵形垫托（柱头 echinus），按瓣数与鼓凸比算承压过渡与是否开裂。
- 包 B `core/src/main/java/io/legado/app/core/host/inkultramarine/`：群青墨，按青金石纯度与研磨时长算发色深度与是否返碱。
- 包 C `core/src/main/java/io/legado/app/core/host/readingodeon/`：阅读音乐厅（odeon），按包厢层数与舞台开口宽度算听感包裹与是否混响过长。
- 未改既有文件；未碰避让清单（core/host 其他子目录、core/text/layout、core/bubble、core/chronicle、core/a2、help/{artifact,bubble}、.gitignore、assets、ForceLayout.kt、docs 既有件）；未本地编译、未 git 写操作、未联网。
- 新建 12 件，合计 1646 行；测试 50 条（A 17、B 17、C 16）。

### 件清单与物理行数

生产件：
1. `shelfechinus/ShelfechinusModel.kt`（72 行）：`EchinusSpec` / `EchinusState` / `ShelfechinusEvent` / `ShelfechinusMark` / `ShelfechinusStage`。
2. `shelfechinus/ShelfechinusHost.kt`（262 行）：卵形垫托状态机迁移器。
3. `shelfechinus/ShelfechinusStats.kt`（35 行）：计数只读快照 + `Empty` 兜底。
4. `inkultramarine/InkultramarineModel.kt`（72 行）：`UltramarineSpec` / `UltramarineState` / `InkultramarineEvent` / `InkultramarineMark` / `InkultramarineStage`。
5. `inkultramarine/InkultramarineHost.kt`（263 行）：群青墨状态机迁移器。
6. `inkultramarine/InkultramarineStats.kt`（35 行）：计数只读快照 + `Empty` 兜底。
7. `readingodeon/ReadingodeonModel.kt`（72 行）：`OdeonSpec` / `OdeonState` / `ReadingodeonEvent` / `ReadingodeonMark` / `ReadingodeonStage`。
8. `readingodeon/ReadingodeonHost.kt`（253 行）：音乐厅状态机迁移器。
9. `readingodeon/ReadingodeonStats.kt`（35 行）：计数只读快照 + `Empty` 兜底。

测试件：
10. `shelfechinus/ShelfechinusHostTest.kt`（185 行，17 @Test）。
11. `inkultramarine/InkultramarineHostTest.kt`（186 行，17 @Test）。
12. `readingodeon/ReadingodeonHostTest.kt`（176 行，16 @Test）。

## §2 契约（判据 ↔ 文件:行）

### 包 A shelfechinus（Host：`core/src/main/java/io/legado/app/core/host/shelfechinus/ShelfechinusHost.kt`）

- ① petalCount 钳到 [4, 48]，越界计 clamped：常量 `PETAL_MIN/PETAL_MAX` 见 Host.kt:27、30；钳制 Host.kt:136。
- ② bulgeRatio 钳到 [0.05, 1.5]，越界计 clamped：常量 `BULGE_MIN/BULGE_MAX` 见 Host.kt:39、42；钳制 Host.kt:183。
- ③ bearing = min(1, 瓣数/48×0.4 + (1.5-鼓凸比)/1.45×0.6)，钳到 [0,1]：Host.kt:207-211 `recomputeBearing()`。
- ④ petalCount > 24 时 cracked=true 计 cracked：阈值 `CRACK_GATE` Host.kt:57；判定 Host.kt:141、187；快照置位 Host.kt:258。
- ⑤ 同瓣同凸幂等计 idempotent：原始值留档 Host.kt:137、184；分支 Host.kt:128、175。
- ⑥ 四态 Ready / Degraded（clamped/cracked）/ Empty（未设瓣数）/ Failed：`refreshStage()` Host.kt:230-239；Stage 枚举 Model.kt:67。
- 模型锚点：`EchinusSpec` Model.kt:14；`EchinusState` Model.kt:26；`ShelfechinusEvent` Model.kt:33（`SetPetals` :36、`SetBulge` :39、`Reset` data object :42）；`ShelfechinusMark` Model.kt:46。
- 统计锚点：`snapshot()` Stats.kt:22；`companion object { val Empty }` Stats.kt:33。

### 包 B inkultramarine（Host：`core/src/main/java/io/legado/app/core/host/inkultramarine/InkultramarineHost.kt`）

- ① purity 钳到 [0, 1]，越界计 clamped：常量 `PURITY_MIN/PURITY_MAX` Host.kt:27、30；钳制 Host.kt:137。
- ② grindHours 钳到 [0, 24]，越界计 clamped：常量 `HOUR_MIN/HOUR_MAX` Host.kt:36、39；钳制 Host.kt:184。
- ③ depth = min(1, 纯度×0.7 + 时长/24×0.3)，钳到 [0,1]：Host.kt:208-212 `recomputeDepth()`。
- ④ grindHours > 12f 时 effloresced=true 计 effloresced：阈值 `EFFLO_GATE` Host.kt:54；判定 Host.kt:142、188；快照置位 Host.kt:259。
- ⑤ 同纯同时长幂等计 idempotent：原始值留档 Host.kt:138、185；分支 Host.kt:129、176。
- ⑥ 四态 Ready / Degraded（clamped/effloresced）/ Empty（未设纯度）/ Failed：`refreshStage()` Host.kt:231-240；Stage 枚举 Model.kt:67。
- 模型锚点：`UltramarineSpec` Model.kt:14；`UltramarineState` Model.kt:26；`InkultramarineEvent` Model.kt:33（`SetPurity` :36、`SetHours` :39、`Reset` data object :42）；`InkultramarineMark` Model.kt:46。
- 统计锚点：`snapshot()` Stats.kt:22；`Empty` Stats.kt:33。

### 包 C readingodeon（Host：`core/src/main/java/io/legado/app/core/host/readingodeon/ReadingodeonHost.kt`）

- ① boxTiers 钳到 [1, 5]，越界计 clamped：常量 `TIER_MIN/TIER_MAX` Host.kt:27、30；钳制 Host.kt:133。
- ② prosceniumWidthM 钳到 [4, 30]，越界计 clamped：常量 `WIDTH_MIN/WIDTH_MAX` Host.kt:39、42；钳制 Host.kt:175。
- ③ wrap = min(1, 层数/5×0.5 + (30-开口宽)/26×0.5)，钳到 [0,1]：Host.kt:199-203 `recomputeWrap()`。
- ④ prosceniumWidthM > 18 时 reverberant=true 计 reverberant：阈值 `REVERB_GATE` Host.kt:57；判定 Host.kt:138、179；快照置位 Host.kt:249。
- ⑤ 同层同宽幂等计 idempotent：原始值留档 Host.kt:134、176；分支 Host.kt:125、167。
- ⑥ 四态 Ready / Degraded（clamped/reverberant）/ Empty（未设包厢）/ Failed：`refreshStage()` Host.kt:221-230；Stage 枚举 Model.kt:67。
- 模型锚点：`OdeonSpec` Model.kt:14；`OdeonState` Model.kt:26；`ReadingodeonEvent` Model.kt:33（`SetBoxes` :36、`SetProscenium` :39、`Reset` data object :42）；`ReadingodeonMark` Model.kt:46。
- 统计锚点：`snapshot()` Stats.kt:22；`Empty` Stats.kt:33。

### 口径补充

- 钳制计数只在成功路径记一次；NaN / 无穷大直接进 Failed（`fail()` A Host.kt:247、B Host.kt:248），不计 clamped；空态下第二字段动作被拒（`reject()` A Host.kt:241、B Host.kt:242、C Host.kt:232），不计成功。
- Stats 为 data class，未手写 `copy/equals/hashCode/toString`；伴生对象只放 `val Empty`，无嵌套类。
- 测试 import 的 Host 类名与 main 的 `class ShelfechinusHost` / `class InkultramarineHost` / `class ReadingodeonHost` 逐字一致；`Reset` 以 `XxxEvent.Reset`（不带括号）引用。
- 包 C 两个字段恒为 Int，无非法浮点入口；`fail()` / `INVALID` / `Failed` 为对齐三包四态契约的预留收口，当前公共事件不可达（KDoc 已注明）。

## §3 查重五层（命令原文 + 输出）

1. 目录层：`find core app -type d | grep -iE 'shelfechinus|inkultramarine|readingodeon'`

```
core/src/main/java/io/legado/app/core/host/inkultramarine
core/src/main/java/io/legado/app/core/host/readingodeon
core/src/main/java/io/legado/app/core/host/shelfechinus
core/src/test/java/io/legado/app/core/host/inkultramarine
core/src/test/java/io/legado/app/core/host/readingodeon
core/src/test/java/io/legado/app/core/host/shelfechinus
```

均为本单新建 main/test 目录，无同名既有目录。

2. 类名层：`grep -rn 'class ShelfechinusHost\|class InkultramarineHost\|class ReadingodeonHost\|class EchinusSpec\|class UltramarineSpec\|class OdeonSpec\|class EchinusState\|class UltramarineState\|class OdeonState' core/src app/src`

```
core/src/main/java/io/legado/app/core/host/inkultramarine/InkultramarineHost.kt:23:class InkultramarineHost {
core/src/main/java/io/legado/app/core/host/inkultramarine/InkultramarineModel.kt:14:data class UltramarineSpec(
core/src/main/java/io/legado/app/core/host/inkultramarine/InkultramarineModel.kt:26:data class UltramarineState(
core/src/main/java/io/legado/app/core/host/readingodeon/ReadingodeonHost.kt:23:class ReadingodeonHost {
core/src/main/java/io/legado/app/core/host/readingodeon/ReadingodeonModel.kt:14:data class OdeonSpec(
core/src/main/java/io/legado/app/core/host/readingodeon/ReadingodeonModel.kt:26:data class OdeonState(
core/src/main/java/io/legado/app/core/host/shelfechinus/ShelfechinusHost.kt:23:class ShelfechinusHost {
core/src/main/java/io/legado/app/core/host/shelfechinus/ShelfechinusModel.kt:14:data class EchinusSpec(
core/src/main/java/io/legado/app/core/host/shelfechinus/ShelfechinusModel.kt:26:data class EchinusState(
core/src/test/java/io/legado/app/core/host/inkultramarine/InkultramarineHostTest.kt:16:class InkultramarineHostTest {
core/src/test/java/io/legado/app/core/host/readingodeon/ReadingodeonHostTest.kt:16:class ReadingodeonHostTest {
core/src/test/java/io/legado/app/core/host/shelfechinus/ShelfechinusHostTest.kt:16:class ShelfechinusHostTest {
```

命中全部落在本单 12 文件内。

3. 公开符号层：`grep -rn 'ShelfechinusHost\|InkultramarineHost\|ReadingodeonHost\|EchinusSpec\|EchinusState\|UltramarineSpec\|UltramarineState\|OdeonSpec\|OdeonState\|ShelfechinusEvent\|InkultramarineEvent\|ReadingodeonEvent\|ShelfechinusMark\|InkultramarineMark\|ReadingodeonMark\|ShelfechinusStage\|InkultramarineStage\|ReadingodeonStage\|ShelfechinusStats\|InkultramarineStats\|ReadingodeonStats' core/src app/src | grep -v 'host/shelfechinus/\|host/inkultramarine/\|host/readingodeon/'`

```
（0 行，rc=1）
```

本三包目录之外无任何公开符号命中。

4. HEAD 跟踪层：`git ls-tree -r --name-only HEAD | grep -iE 'host/shelfechinus|host/inkultramarine|host/readingodeon|Shelfechinus|Inkultramarine|Readingodeon'`

```
（0 行，rc=1）
```

5. green 分支层：`git ls-tree -r --name-only origin/green | grep -iE 'host/shelfechinus|host/inkultramarine|host/readingodeon|Shelfechinus|Inkultramarine|Readingodeon'`

```
（0 行，rc=1）
```

HEAD 树与 `origin/green`（a9e6ef930c57a001b617018aa03ba7d9f11caf20）均可读，两层零命中为真新增。

## §4 四闸末行原文

1. `python3 data_scripts/kotlin-syntax-lint.py <12 文件>`

```
KOTLIN-LINT: PASS（12 个文件）
LINT_RC=0
```

取证说明：本仓满槽并发下 lint 需全仓建声明表，冷启动成本高，前台曾撞 110s 超时（rc=124）前科；本次 12 文件在后台窗口内返回 PASS，无 FAIL 行，未撞超时。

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

12 件全部 IN-BAND（Host 物理 253-263；Model 物理 72；Stats 物理 35；Test 物理 176-186）。

## §5 二阶三阶影响、反例边界与认知成本

### 二阶三阶影响

- 降级锁存粘性：clamped / cracked / effloresced / reverberant 一旦发生，`degraded` 置位后保持，须 `Reset` 才清；后续参数回到良好区间，阶段仍为 Degraded。这与仓内既有 host 三包同一模型，避免各包阶段语义分叉。二阶影响：上层若把 Degraded 当「当前仍坏」展示，会看到恢复后仍挂降级标；接线单需以 Reset 或显式恢复事件清锁存。
- 幂等比对用钳制前原始值：重交一个被钳回的原始值（如越界下限两次），优先记 clamped 而不是 idempotent；避免「钳制后相等」被误读成无操作。三阶影响：统计口径里 clamped 与 idempotent 互斥，观测打点不可相加解读为两类独立事件。
- 非有限输入进 Failed 后不再接收动作（A/B 包）：NaN / 无穷大直接 `fail()`，后续事件一律 REJECTED；防止脏浮点参与归一计算产出 NaN 快照污染。二阶影响：Failed 是终态，只能靠 Reset 回到 Empty，接线侧需提供复位入口。
- 空态闸门：第一字段（瓣数 / 纯度 / 包厢层数）未设时，第二字段动作被拒并保持 Empty；防止半套参数算出无意义归一值。
- 包 C 预留 Failed 分支：Int 输入恒有限，当前无触发路径；三阶影响是若后续在 C 包新增浮点事件，须先补有限值校验再激活 `fail()`，不要直接复用 A/B 的 NaN 分支语义。

### 反例边界（≥3）

1. 阈值严格不等：开裂 `petalCount > 24`、返碱 `grindHours > 12f`、混响 `prosceniumWidthM > 18`，贴边值（24 瓣 / 12 时 / 18 米）不判坏；测试分别锁定 A `24 瓣→不 cracked`、B `12 时→不 effloresced`、C `18 米→不 reverberant`；若未来把比较改成 `≤` / `≥`，这三条边界用例翻转。
2. 上下限钳制 inclusive：低于下限钳到下限、高于上限钳到上限，贴边值不计 clamped；越界与贴边是两类不同路径。区间：A [4,48] / [0.05,1.5]，B [0,1] / [0,24]，C [1,5] / [4,30]；C 另有用例 `5 层,30 米→clampedCount=0` 锁定贴边。
3. 空态先设第二字段：未设第一字段时发第二字段事件，快照保持 Empty、计 rejected，不写默认规格之外的值（A SetBulge、B SetHours、C SetProscenium 各一条用例锁定）。
4. Failed 后事件（A/B）：进入 Failed 后再发任何 Set 事件均 REJECTED，`reason` 保留首个非有限输入的描述；C 包无此路径，预留未测。
5. Reset 保留累计统计：复位回 Empty，但 `eventTotal` 等计数不清零；空统计 `Empty` 全零，避免 0 被误读成跑过一趟无收口。
6. 浮点等值：同参幂等用原始 `Float ==` 比对；归一后的承压 / 深度 / 包裹度只在测试里以 1e-4（C 混响条 1e-3）容差断言，不做严格等值。

### 认知成本

- 三包结构同构：Spec / State / Event(sealed) / Mark / Stage / Host / Stats 七件套，新接手者读懂一包即可类推另两包；Host 内迁移顺序统一为「事件总数 → Failed/空态拒入 → 有限值校验 → 钳制 → 幂等比对 → 分支计数 → 刷新阶段 → 发布快照」。
- 命名前缀不同形：目录前缀为 `shelfechinus / inkultramarine / readingodeon`，包内领域前缀为 `Echinus / Ultramarine / Odeon`（Host/Stats/Event 用目录前缀，Spec/State/Mark/Stage 用领域前缀）；对照见 §2 锚点表，跨包引用时需按表核对，避免望文生义拼错符号名。
- 统计字段按包取子集：A `crackedCount`、B `efflorescedCount`、C `reverberantCount`，其余 eventTotal / rejectedCount / clampedCount / idempotentCount / successCount 三包同名同义。

## §6 未验证项

- 编译与单测执行留云端 CI：沙箱禁本地编译（gradlew / gradle / javac / kotlinc 一次未跑），类型解析、可空性、JUnit 运行期红绿与 50 条断言期望值待测试轮验。
- 静态闸覆盖不到：真类型推断、重载绑定、sealed `when` 穷尽性、泛型约束，只有云端 clean 编译 + `testAppDebugUnitTest` 能判。
- 接线另单：本层尚无 app/main 生产调用方；orphan 默认根不覆盖 core 目录，接线后回扫静态引用。

## §7 交接

1. 三包 Host 尚未接线；后续视觉层 / 装配单接入时分别订阅 `ShelfechinusHost` / `InkultramarineHost` / `ReadingodeonHost`，事件入口统一为 `dispatch(event)`，只读消费 `state` / `stage` / `lastMark` / `stats`。
2. 统计口径与观测打点对齐 §2 末段；`snapshot()` 键名稳定，勿在接线侧改名。
3. 本单未碰避让清单与工作区既有未提交改动；三包之间无 import，后续若需共享规则应下沉公共件，不得反向依赖其他 host 子包。
4. 包 C 的 Failed 预留分支见 §8 第 1 条，激活前先裁输入类型。

## §8 新发现问题

- 包 C `fail()` / `INVALID` / `Failed` 为预留收口，当前无公共输入可达：两字段恒为 Int，不存在 NaN / 无穷大入口。｜处置：已处置（Model/Host KDoc 注明预留；与仓内 readingpinacotheca 同一做法；后续若接入浮点事件再补有限值校验）。
- lint 脚本全仓建声明表在满槽并发下前台易超时（rc=124 前科）：本次 12 文件后台窗口内返回 PASS，未撞超时；逐文件驱动同样重复建表，省不掉冷启动成本。｜处置：已入队（后续可考虑声明表落盘缓存，避免每次进程重建）。
- 三包含义阈值分散在各 Host 私有伴生常量（24 瓣 / 12 时 / 18 米），无集中阈值表；后续若要调参需逐包改常量。｜处置：已入队（达到三包以上同构件后再抽公共阈值件，避免过早抽象）。
- 目录前缀与领域前缀不同形（`readingodeon` vs `Odeon`、`inkultramarine` vs `Ultramarine`、`shelfechinus` vs `Echinus`），跨包拼接符号名有拼错风险。｜处置：已处置（§2 锚点表 + §5 认知成本段已写明对照；后续新包沿用同一约定并在派单里注明）。

域: core/host/{shelfechinus,inkultramarine,readingodeon}
未验证: 编译+单测，待 green-next
state: 待验
RECEIPT: W516 | 新建 12 | 测试 50 条 | 判废 0 | 对照组 0
