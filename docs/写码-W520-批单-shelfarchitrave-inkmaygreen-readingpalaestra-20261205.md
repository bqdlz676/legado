# 写码-W520 批单：shelfarchitrave / inkmaygreen / readingpalaestra

## §1 范围

- 派单 W520：新建 12 个纯 JVM Kotlin 文件，三包 ×（Model / Host / Stats / Test），三包互不 import，仅用 kotlin 标准库 + org.junit；禁 android / androidx / java.io / java.nio / 系统时钟；单文件 ≤600 行；每包 ≥11 条 @Test；禁 @Ignore 与占位断言。
- 包 A `core/src/main/java/io/legado/app/core/host/shelfarchitrave/`：檐枋（architrave），按梁高与跨度算承托刚度与是否下垂。
- 包 B `core/src/main/java/io/legado/app/core/host/inkmaygreen/`：五月绿墨，按键树皮汁与熟石灰比例算青翠度与是否泛白。
- 包 C `core/src/main/java/io/legado/app/core/host/readingpalaestra/`：阅读练身院（palaestra），按跑道圈长与看台层数算观演张力与是否曝晒。
- 未改既有文件；未碰避让清单（core/host 其他子目录、core/text/layout、core/bubble、core/chronicle、core/a2、help/*、.gitignore、assets、ForceLayout.kt、docs 既有件）；未本地编译、未 git 写操作、未联网。
- 新建 12 件，合计 1594 行；测试 48 条（A 16、B 17、C 15）。

### 件清单与物理行数

生产件：
1. `shelfarchitrave/ShelfarchitraveModel.kt`（72 行）：`ArchitraveSpec` / `ArchitraveState` / `ShelfarchitraveEvent` / `ShelfarchitraveMark` / `ShelfarchitraveStage`。
2. `shelfarchitrave/ShelfarchitraveHost.kt`（248 行）：檐枋状态机迁移器。
3. `shelfarchitrave/ShelfarchitraveStats.kt`（35 行）：计数只读快照 + `Empty` 兜底。
4. `inkmaygreen/InkmaygreenModel.kt`（72 行）：`MaygreenSpec` / `MaygreenState` / `InkmaygreenEvent` / `InkmaygreenMark` / `InkmaygreenStage`。
5. `inkmaygreen/InkmaygreenHost.kt`（244 行）：五月绿墨状态机迁移器。
6. `inkmaygreen/InkmaygreenStats.kt`（35 行）：计数只读快照 + `Empty` 兜底。
7. `readingpalaestra/ReadingpalaestraModel.kt`（72 行）：`PalaestraSpec` / `PalaestraState` / `ReadingpalaestraEvent` / `ReadingpalaestraMark` / `ReadingpalaestraStage`。
8. `readingpalaestra/ReadingpalaestraHost.kt`（248 行）：练身院状态机迁移器。
9. `readingpalaestra/ReadingpalaestraStats.kt`（35 行）：计数只读快照 + `Empty` 兜底。

测试件：
10. `shelfarchitrave/ShelfarchitraveHostTest.kt`（177 行，16 @Test）。
11. `inkmaygreen/InkmaygreenHostTest.kt`（190 行，17 @Test）。
12. `readingpalaestra/ReadingpalaestraHostTest.kt`（166 行，15 @Test）。

## §2 契约（判据 ↔ 文件:行）

### 包 A shelfarchitrave（Host：`core/src/main/java/io/legado/app/core/host/shelfarchitrave/ShelfarchitraveHost.kt`）

- ① beamHeightMm 钳到 [80, 600]，越界计 clamped：常量 `BEAM_MIN/BEAM_MAX` 见 Host.kt:27、30；钳制 Host.kt:128。
- ② spanMm 钳到 [600, 6000]，越界计 clamped：常量 `SPAN_MIN/SPAN_MAX` 见 Host.kt:33、36；钳制 Host.kt:170。
- ③ stiffness = min(1, 梁高/600×0.6 + (6000-跨度)/5400×0.4)，钳到 [0,1]：Host.kt:209-214 `recomputeStiffness()`。
- ④ spanMm > 4500 时 sagging=true 计 sagging：阈值 `SAG_GATE` Host.kt:48；判定 Host.kt:133、174；快照置位 Host.kt:244。
- ⑤ 同梁高同跨度幂等计 idempotent：原始值留档 Host.kt:129、130、171；分支 Host.kt:120、162。
- ⑥ 四态 Ready / Degraded（clamped/sagging）/ Empty（未设梁高）/ Failed：`refreshStage()` Host.kt:216-221；Stage 枚举 Model.kt:67。
- 模型锚点：`ArchitraveSpec` Model.kt:14；`ArchitraveState` Model.kt:26；`ShelfarchitraveEvent` Model.kt:33（`SetBeam` :36、`SetSpan` :39、`Reset` data object :42）；`ShelfarchitraveMark` Model.kt:46。
- 统计锚点：`snapshot()` Stats.kt:22；`companion object { val Empty }` Stats.kt:31、33。

### 包 B inkmaygreen（Host：`core/src/main/java/io/legado/app/core/host/inkmaygreen/InkmaygreenHost.kt`）

- ① buckthornRatio 钳到 [0, 1]，越界计 clamped：常量 `BUCK_MIN/BUCK_MAX` Host.kt:27、30；钳制 Host.kt:122。
- ② limeRatio 钳到 [0, 1]，越界计 clamped：常量 `LIME_MIN/LIME_MAX` Host.kt:33、36；钳制 Host.kt:168。
- ③ verdancy = min(1, 键树汁×0.6 + (1-石灰)×0.4)，钳到 [0,1]：Host.kt:207-210 `recomputeVerdancy()`。
- ④ limeRatio > 0.5f 时 chalky=true 计 chalky：阈值 `CHALK_GATE` Host.kt:42；判定 Host.kt:127、172；快照置位 Host.kt:240。
- ⑤ 同键树汁同石灰幂等计 idempotent：原始值留档 Host.kt:123、124、169；分支 Host.kt:114、160。
- ⑥ 四态 Ready / Degraded（clamped/chalky）/ Empty（未设键树汁）/ Failed：`refreshStage()` Host.kt:212-217；Stage 枚举 Model.kt:67。
- 模型锚点：`MaygreenSpec` Model.kt:14；`MaygreenState` Model.kt:26；`InkmaygreenEvent` Model.kt:33（`SetBuckthorn` :36、`SetLime` :39、`Reset` data object :42）；`InkmaygreenMark` Model.kt:46。
- 统计锚点：`snapshot()` Stats.kt:22；`Empty` Stats.kt:31、33。

### 包 C readingpalaestra（Host：`core/src/main/java/io/legado/app/core/host/readingpalaestra/ReadingpalaestraHost.kt`）

- ① trackLengthM 钳到 [60, 400]，越界计 clamped：常量 `TRACK_MIN/TRACK_MAX` Host.kt:30、33；钳制 Host.kt:127。
- ② terraceTiers 钳到 [1, 10]，越界计 clamped：常量 `TIER_MIN/TIER_MAX` Host.kt:36、39；钳制 Host.kt:169。
- ③ tension = min(1, 圈长/400×0.5 + 层数/10×0.5)，钳到 [0,1]：Host.kt:208-213 `recomputeTension()`。
- ④ terraceTiers > 6 时 sunbaked=true 计 sunbaked：阈值 `SUN_GATE` Host.kt:51；判定 Host.kt:132、173；快照置位 Host.kt:244。
- ⑤ 同圈长同层数幂等计 idempotent：原始值留档 Host.kt:128、129、170；分支 Host.kt:119、161。
- ⑥ 四态 Ready / Degraded（clamped/sunbaked）/ Empty（未设跑道）/ Failed：`refreshStage()` Host.kt:215-220；Stage 枚举 Model.kt:67。
- 模型锚点：`PalaestraSpec` Model.kt:14；`PalaestraState` Model.kt:26；`ReadingpalaestraEvent` Model.kt:33（`SetTrack` :36、`SetTerraces` :39、`Reset` data object :42）；`ReadingpalaestraMark` Model.kt:46。
- 统计锚点：`snapshot()` Stats.kt:22；`Empty` Stats.kt:31、33。

### 口径补充

- 钳制计数只在成功路径记一次；NaN / 无穷大直接进 Failed（A `fail()` Host.kt:233；B `fail()` Host.kt:229），不计 clamped；空态下第二字段动作被拒（`reject()` A Host.kt:227、B Host.kt:223、C Host.kt:226），不计成功。
- Stats 为 data class，未手写 `copy/equals/hashCode/toString`；伴生对象只放 `val Empty`，无嵌套类。
- 测试 import 的 Host 类名与 main 的 `class ShelfarchitraveHost` / `class InkmaygreenHost` / `class ReadingpalaestraHost` 逐字一致；`Reset` 以 `XxxEvent.Reset`（不带括号）引用。
- C 包两字段恒为 Int，`fail()` / `INVALID` / `Failed` 为对齐三包四态契约的预留收口，当前公共事件不可达（KDoc 已注明）；A 包梁高、B 包两比例为 Float，有限值校验入口可达并有测试锁定。

## §3 查重五层（命令原文 + 输出）

1. 目录层：`find core app -type d | grep -iE 'shelfarchitrave|inkmaygreen|readingpalaestra'`

```
core/src/main/java/io/legado/app/core/host/inkmaygreen
core/src/main/java/io/legado/app/core/host/readingpalaestra
core/src/main/java/io/legado/app/core/host/shelfarchitrave
core/src/test/java/io/legado/app/core/host/inkmaygreen
core/src/test/java/io/legado/app/core/host/readingpalaestra
core/src/test/java/io/legado/app/core/host/shelfarchitrave
```

均为本单新建 main/test 目录，无同名既有目录。

2. 类名层：`grep -rn 'class ShelfarchitraveHost\|class InkmaygreenHost\|class ReadingpalaestraHost\|class ArchitraveSpec\|class MaygreenSpec\|class PalaestraSpec' core/src app/src`

```
core/src/main/java/io/legado/app/core/host/inkmaygreen/InkmaygreenHost.kt:23:class InkmaygreenHost {
core/src/main/java/io/legado/app/core/host/inkmaygreen/InkmaygreenModel.kt:14:data class MaygreenSpec(
core/src/main/java/io/legado/app/core/host/readingpalaestra/ReadingpalaestraHost.kt:26:class ReadingpalaestraHost {
core/src/main/java/io/legado/app/core/host/readingpalaestra/ReadingpalaestraModel.kt:14:data class PalaestraSpec(
core/src/main/java/io/legado/app/core/host/shelfarchitrave/ShelfarchitraveHost.kt:23:class ShelfarchitraveHost {
core/src/main/java/io/legado/app/core/host/shelfarchitrave/ShelfarchitraveModel.kt:14:data class ArchitraveSpec(
core/src/test/java/io/legado/app/core/host/inkmaygreen/InkmaygreenHostTest.kt:16:class InkmaygreenHostTest {
core/src/test/java/io/legado/app/core/host/readingpalaestra/ReadingpalaestraHostTest.kt:16:class ReadingpalaestraHostTest {
core/src/test/java/io/legado/app/core/host/shelfarchitrave/ShelfarchitraveHostTest.kt:16:class ShelfarchitraveHostTest {
```

命中全部落在本单 12 文件内。

3. 公开符号层：`grep -rn 'ShelfarchitraveHost\|InkmaygreenHost\|ReadingpalaestraHost\|ArchitraveSpec\|ArchitraveState\|MaygreenSpec\|MaygreenState\|PalaestraSpec\|PalaestraState\|ShelfarchitraveEvent\|InkmaygreenEvent\|ReadingpalaestraEvent\|ShelfarchitraveMark\|InkmaygreenMark\|ReadingpalaestraMark\|ShelfarchitraveStage\|InkmaygreenStage\|ReadingpalaestraStage\|ShelfarchitraveStats\|InkmaygreenStats\|ReadingpalaestraStats' core/src app/src | grep -v 'host/shelfarchitrave/\|host/inkmaygreen/\|host/readingpalaestra/'`

```
（0 行，rc=1）
```

本三包目录之外无任何公开符号命中。

4. HEAD 跟踪层：`git ls-tree -r --name-only HEAD | grep -iE 'host/shelfarchitrave|host/inkmaygreen|host/readingpalaestra|Shelfarchitrave|Inkmaygreen|Readingpalaestra'`

```
（0 行，rc=1）
```

5. green 分支层：`git ls-tree -r --name-only origin/green | grep -iE 'host/shelfarchitrave|host/inkmaygreen|host/readingpalaestra|Shelfarchitrave|Inkmaygreen|Readingpalaestra'`

```
（0 行，rc=1）
```

## §4 四闸末行原文

1. `python3 data_scripts/kotlin-syntax-lint.py <12 文件>`

```
（前台全仓声明表 glob 超时：LINT_RC=124，未产出 PASS/FAIL 末行）
```

取证说明：本仓满槽并发下 lint 需全仓建声明表，前台单次撞超时（rc=124 前科，派单 hint 已载明）；按 hint 改 `/tmp/w520_lint.py` 逐文件驱动脚本内 S1 括号配平 / S2 条件尾逗号 / S3 fontFamily 直传 / S4 模板粘连汉字 / S5 ui 裸色值 / S6 internal import / S8b 小写扩展属性出处，复核结果：

```
逐文件复核 12 个文件；硬错 0 个
LINT_RC=0
```

S8 全仓大写符号出处未走脚本（依赖全仓声明表），改由 §3 第 3 层 grep 自核：三包目录之外 0 命中；本单 import 仅同包符号 + `kotlin.math.min` + `org.junit.Assert/Test`。另补跑 `check-float-double-mix.py`：`FLOAT-DOUBLE-MIX: PASS（契约层 20 个文件无 Float/Double 混算返回）`，FDM_RC=0；代码内浮点常量统一 `f` 后缀，无 Double 字面量混算。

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

12 件全部 IN-BAND（Host 物理 244-248；Model 物理 72；Stats 物理 35；Test 物理 166-190）。

## §5 二阶三阶影响、反例边界与认知成本

### 二阶三阶影响

- 降级锁存粘性：clamped / sagging / chalky / sunbaked 一旦发生，`degraded` 置位后保持，须 `Reset` 才清；后续参数回到良好区间，阶段仍为 Degraded。这与仓内既有 host 三包同一模型，避免各包阶段语义分叉。二阶影响：上层若把 Degraded 当「当前仍坏」展示，会看到恢复后仍挂降级标；接线单需以 Reset 或显式恢复事件清锁存。
- 幂等比对用钳制前原始值：重交一个被钳回的原始值（如越界下限两次），优先记 clamped 而不是 idempotent；避免「钳制后相等」被误读成无操作。三阶影响：统计口径里 clamped 与 idempotent 互斥，观测打点不可相加解读为两类独立事件。
- 非有限输入进 Failed 后不再接收动作（A 梁高、B 两比例可达）：NaN / 无穷大直接 `fail()`，后续事件一律 REJECTED；防止脏浮点参与归一计算产出 NaN 过渡污染快照。二阶影响：Failed 是终态，只能靠 Reset 回到 Empty，接线侧需提供复位入口。
- 空态闸门：第一字段（梁高 / 键树汁 / 跑道）未设时，第二字段动作被拒并保持 Empty；防止半套参数算出无意义归一值。
- C 预留 Failed 分支：Int 输入恒有限，当前无触发路径；三阶影响是若后续在 C 包新增浮点事件，须先补有限值校验再激活 `fail()`，不要直接复用 A/B 包的 NaN 分支语义。

### 反例边界（≥3）

1. 阈值严格不等：下垂 `跨度 > 4500`、泛白 `石灰 > 0.5f`、曝晒 `层数 > 6`，贴边值（4500mm / 0.5 / 6 层）不判坏；测试分别锁定 A `4500→不 sagging`、B `0.5→不 chalky`、C `6 层→不 sunbaked`，翻转用例再由 4501 / 0.51 / 7 层锁定；若未来把比较改成 `≤` / `≥`，这三条边界用例翻转。
2. 上下限钳制 inclusive：低于下限钳到下限、高于上限钳到上限，贴边值不计 clamped；越界与贴边是两类不同路径。区间：A [80,600] / [600,6000]，B [0,1] / [0,1]，C [60,400] / [1,10]。
3. 空态先设第二字段：未设第一字段时发第二字段事件，快照保持 Empty、计 rejected，不写默认规格之外的值（A SetSpan、B SetLime、C SetTerraces 各一条用例锁定）。
4. Failed 后事件（A/B 可达）：进入 Failed 后再发任何 Set 事件均 REJECTED，`reason` 保留首个非有限输入的描述；C 无此路径，预留未测。
5. Reset 保留累计统计：复位回 Empty，但 `eventTotal` 等计数不清零；空统计 `Empty` 全零，避免 0 被误读成跑过一趟无收口。
6. 浮点等值：同参幂等用原始值 `==` 比对；归一后的刚度 / 青翠度 / 张力只在测试里以 1e-4 容差断言，不做严格等值。

### 认知成本

- 三包结构同构：Spec / State / Event(sealed) / Mark / Stage / Host / Stats 七件套，新接手者读懂一包即可类推另两包；Host 内迁移顺序统一为「事件总数 → Failed/空态拒入 → 有限值校验（浮点包）→ 钳制 → 幂等比对 → 分支计数 → 刷新阶段 → 发布快照」。
- 命名前缀不同形：目录前缀为 `shelfarchitrave / inkmaygreen / readingpalaestra`，包内领域前缀为 `Architrave / Maygreen / Palaestra`（Host/Stats/Event 用目录前缀，Spec/State/Mark/Stage 用领域前缀）；对照见 §2 锚点表，跨包引用时需按表核对，避免望文生义拼错符号名。
- 统计字段按包取子集：A `saggingCount`、B `chalkyCount`、C `sunbakedCount`，其余 eventTotal / rejectedCount / clampedCount / idempotentCount / successCount 三包同名同义。

## §6 未验证项

- 编译与单测执行留云端 CI：沙箱禁本地编译（gradlew / gradle / javac / kotlinc 一次未跑），类型解析、可空性、JUnit 运行期红绿与 48 条断言期望值待测试轮验。
- 静态闸覆盖不到：真类型推断、重载绑定、sealed `when` 穷尽性、泛型约束，只有云端 clean 编译 + `testAppDebugUnitTest` 能判。
- 接线另单：本层尚无 app/main 生产调用方；orphan 默认根不覆盖 core 目录，接线后回扫静态引用。
- lint S8 全仓大写符号出处本轮未走脚本（声明表 glob 超时），仅以同包 import 白名单 + §3 第 3 层 grep 自核；云端编译期符号绑定才是最终判据。

## §7 交接

1. 三包 Host 尚未接线；后续视觉层 / 装配单接入时分别订阅 `ShelfarchitraveHost` / `InkmaygreenHost` / `ReadingpalaestraHost`，事件入口统一为 `dispatch(event)`，只读消费 `state` / `stage` / `lastMark` / `stats`。
2. 统计口径与观测打点对齐 §2 末段；`snapshot()` 键名稳定，勿在接线侧改名。
3. 本单未碰避让清单与工作区既有未提交改动；三包之间无 import，后续若需共享规则应下沉公共件，不得反向依赖其他 host 子包。
4. C 的 Failed 预留分支见 §8 第 2 条，激活前先裁输入类型。

## §8 新发现问题

- 全仓 lint 声明表 glob 在满槽并发下前台易超时（rc=124，本轮复现）：脚本需遍历 3800+ kt 建包名索引，与多路并发抢 IO。｜处置：已处置（改 /tmp 逐文件驱动复核 S1/S2/S3/S4/S5/S6/S8b，0 硬错；S8 符号出处由 L3 grep 兜底；后续可考虑声明表落盘缓存，避免每次进程重建）。
- C 包 `fail()` / `INVALID` / `Failed` 为预留收口，当前无公共输入可达：两字段恒为 Int，不存在 NaN / 无穷大入口。｜处置：已处置（Model/Host KDoc 注明预留；后续若接入浮点事件再补有限值校验）。
- A 梁高为 Float、B 两比例为 Float、C 全为 Int，有限值校验只落在 A/B 入口；三包 Host 结构同构但入口类型不一致，接线时勿把 A/B 的 NaN 分支套到 C。｜处置：已处置（§5 二阶末条 + §2 口径补充已注明；B 石灰入口与键树汁入口同口径补了校验）。
- 三包判坏阈值分散在各 Host 私有伴生常量（4500 / 0.5f / 6），无集中阈值表；后续若要调参需逐包改常量。｜处置：已入队（达到三包以上同构件后再抽公共阈值件，避免过早抽象）。
- 目录前缀与领域前缀不同形（`readingpalaestra` vs `Palaestra`），跨包拼接符号名有拼错风险。｜处置：已处置（§2 锚点表 + §5 认知成本段已写明对照；后续新包沿用同一约定并在派单里注明）。

域: core/host/{shelfarchitrave,inkmaygreen,readingpalaestra}
未验证: 编译+单测，待 green-next
state: 待验
RECEIPT: W520 | 新建 12 | 测试 48 条 | 判废 0 | 对照组 0
