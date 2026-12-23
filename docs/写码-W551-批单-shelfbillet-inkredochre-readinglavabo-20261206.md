# 写码-W551 批单：shelfbillet / inkredochre / readinglavabo

## §1 范围

- 派单 W551：新建 12 个纯 JVM Kotlin 文件，三包 ×（Model / Host / Stats / Test），三包互不 import，仅用 kotlin 标准库 + org.junit；禁 android / androidx / java.io / java.nio / 系统时钟；每包 ≥11 条 @Test；禁 @Ignore 与占位断言。
- 包 A `core/src/main/java/io/legado/app/core/host/shelfbillet/`：线脚条（billet），按条数与条间距算线脚节奏与是否断续。
- 包 B `core/src/main/java/io/legado/app/core/host/inkredochre/`：红赭（red ochre），按含铁量与研磨细度算砖红饱和与是否发暗。
- 包 C `core/src/main/java/io/legado/app/core/host/readinglavabo/`：洗手所（lavabo），按盆位数与水面流速算净手便利与是否积水。
- 未改既有文件；未碰避让清单（core/host 其他子目录、core/text/layout、core/bubble、core/chronicle、core/a2、help/*、.gitignore、assets、ForceLayout.kt、docs 既有件）；未本地编译、未 git 写操作、未联网。
- 开工前已 `git ls-files "core/src/*/java/io/legado/app/core/host/<包名>/*"` 三包各查一遍，0 命中；磁盘目录亦不存在，无撞名覆盖。
- 新建 12 件，合计 1709 物理行；测试 57 条（A 19、B 19、C 19）。

### 件清单与物理行数

生产件：
1. `shelfbillet/ShelfbilletModel.kt`（72 行）：`BilletSpec` / `BilletState` / `ShelfbilletEvent` / `ShelfbilletMark` / `ShelfbilletStage`。
2. `shelfbillet/ShelfbilletHost.kt`（257 行）：线脚条状态机迁移器。
3. `shelfbillet/ShelfbilletStats.kt`（35 行）：计数只读快照 + `Empty` 兜底。
4. `inkredochre/InkredochreModel.kt`（72 行）：`RedochreSpec` / `RedochreState` / `InkredochreEvent` / `InkredochreMark` / `InkredochreStage`。
5. `inkredochre/InkredochreHost.kt`（254 行）：红赭状态机迁移器。
6. `inkredochre/InkredochreStats.kt`（35 行）：计数只读快照 + `Empty` 兜底。
7. `readinglavabo/ReadinglavaboModel.kt`（72 行）：`LavaboSpec` / `LavaboState` / `ReadinglavaboEvent` / `ReadinglavaboMark` / `ReadinglavaboStage`。
8. `readinglavabo/ReadinglavaboHost.kt`（257 行）：洗手所状态机迁移器。
9. `readinglavabo/ReadinglavaboStats.kt`（35 行）：计数只读快照 + `Empty` 兜底。

测试件：
10. `shelfbillet/ShelfbilletHostTest.kt`（207 行，19 @Test）。
11. `inkredochre/InkredochreHostTest.kt`（206 行，19 @Test）。
12. `readinglavabo/ReadinglavaboHostTest.kt`（207 行，19 @Test）。

## §2 契约（判据 ↔ 文件:行）

### 包 A shelfbillet（Host：`core/src/main/java/io/legado/app/core/host/shelfbillet/ShelfbilletHost.kt`）

- ① billetCount 钳到 [4, 40]，越界计 clamped：常量 `COUNT_MIN` Host.kt:27、`COUNT_MAX` Host.kt:30；钳制判定 Host.kt:135、`coerceIn` Host.kt:136。
- ② spacingMm 钳到 [5, 60]，越界计 clamped：常量 `SPACING_MIN` Host.kt:39、`SPACING_MAX` Host.kt:42；钳制判定 Host.kt:177、`coerceIn` Host.kt:178。
- ③ rhythm = min(1, 条/40×0.5 + 距/60×0.5)，钳到 [0,1]：Host.kt:202-206 `recomputeRhythm()`（基准 COUNT_BASE:33 / SPACING_BASE:45，权重 COUNT_WEIGHT:36 / SPACING_WEIGHT:48；节奏回写 Host.kt:206）。
- ④ spacingMm < 8 时 broken=true 计 broken：阈值 `BROKEN_GATE` Host.kt:57；判定 Host.kt:142（条数事件回读）、Host.kt:182（间距事件主判）；快照置位 Host.kt:253。
- ⑤ 同条同距幂等计 idempotent：原始值留档 Host.kt:103、106；分支 Host.kt:127、169。
- ⑥ 四态 Ready / Degraded（clamped / broken）/ Empty（未设条数）/ Failed：`refreshStage()` Host.kt:225-231；Stage 枚举 Model.kt:67。
- 模型锚点：`BilletSpec` Model.kt:14；`BilletState` Model.kt:26；`ShelfbilletEvent` Model.kt:33（`SetCount` :36、`SetSpacing` :39、`Reset` data object :42）；`ShelfbilletMark` Model.kt:46。
- 统计锚点：`snapshot()` Stats.kt:22；`companion object { val Empty }` Stats.kt:33。

### 包 B inkredochre（Host：`core/src/main/java/io/legado/app/core/host/inkredochre/InkredochreHost.kt`）

- ① ironContent 钳到 [0, 1]，越界计 clamped：常量 `IRON_MIN` Host.kt:27、`IRON_MAX` Host.kt:30；钳制判定 Host.kt:136、`coerceIn` Host.kt:137。
- ② finenessPct 钳到 [0, 100]，越界计 clamped：常量 `FINE_MIN` Host.kt:36、`FINE_MAX` Host.kt:39；钳制判定 Host.kt:174、`coerceIn` Host.kt:175。
- ③ brickRed = min(1, 铁×0.7 + 细/100×0.3)，钳到 [0,1]：Host.kt:199-203 `recomputeBrick()`（基准 FINE_BASE:42，权重 IRON_WEIGHT:33 / FINE_WEIGHT:45；砖红回写 Host.kt:203）。
- ④ finenessPct < 20 时 darkened=true 计 darkened：阈值 `DARKENED_GATE` Host.kt:54；判定 Host.kt:143（含铁事件回读）、Host.kt:179（细度事件主判）；快照置位 Host.kt:250。
- ⑤ 同比同细幂等计 idempotent：原始值留档 Host.kt:100、103；分支 Host.kt:128、166。
- ⑥ 四态 Ready / Degraded（clamped / darkened）/ Empty（未设含铁）/ Failed：`refreshStage()` Host.kt:222-228；Stage 枚举 Model.kt:67。
- 模型锚点：`RedochreSpec` Model.kt:14；`RedochreState` Model.kt:26；`InkredochreEvent` Model.kt:33（`SetIron` :36、`SetFine` :39、`Reset` :42）；`InkredochreMark` Model.kt:46。
- 统计锚点：`snapshot()` Stats.kt:22；`Empty` Stats.kt:33。

### 包 C readinglavabo（Host：`core/src/main/java/io/legado/app/core/host/readinglavabo/ReadinglavaboHost.kt`）

- ① basins 钳到 [1, 12]，越界计 clamped：常量 `BASIN_MIN` Host.kt:27、`BASIN_MAX` Host.kt:30；钳制判定 Host.kt:135、`coerceIn` Host.kt:136。
- ② flowRate 钳到 [0, 3]，越界计 clamped：常量 `FLOW_MIN` Host.kt:39、`FLOW_MAX` Host.kt:42；钳制判定 Host.kt:177、`coerceIn` Host.kt:178。
- ③ convenience = min(1, 盆/12×0.4 + 流/3×0.6)，钳到 [0,1]：Host.kt:202-206 `recomputeConvenience()`（基准 BASIN_BASE:33 / FLOW_BASE:45，权重 BASIN_WEIGHT:36 / FLOW_WEIGHT:48；便利回写 Host.kt:206）。
- ④ flowRate < 0.3 时 pooling=true 计 pooling：阈值 `POOLING_GATE` Host.kt:57；判定 Host.kt:142（盆位事件回读）、Host.kt:182（流速事件主判）；快照置位 Host.kt:253。
- ⑤ 同位同速幂等计 idempotent：原始值留档 Host.kt:103、106；分支 Host.kt:127、169。
- ⑥ 四态 Ready / Degraded（clamped / pooling）/ Empty（未设盆位）/ Failed：`refreshStage()` Host.kt:225-231；Stage 枚举 Model.kt:67。
- 模型锚点：`LavaboSpec` Model.kt:14；`LavaboState` Model.kt:26；`ReadinglavaboEvent` Model.kt:33（`SetBasins` :36、`SetFlow` :39、`Reset` :42）；`ReadinglavaboMark` Model.kt:46。
- 统计锚点：`snapshot()` Stats.kt:22；`Empty` Stats.kt:33。

### 口径补充

- 钳制计数只在成功路径记一次；浮点入口（A 的 spacing、B 的 iron、C 的 flow）遇到 NaN / 无穷大直接进 Failed（`fail()` 各 Host 末尾段），不计 clamped；空态下第二字段动作被拒（A Host.kt:161、B Host.kt:161、C Host.kt:161），不计成功。
- 三包均含一个可达的浮点 NaN / 无穷大入口，`fail()` / `INVALID` / `Failed` 非预留收口；与既有部分全包 Int 的 host 包不同，接线时勿套用「C 无 Failed 路径」的旧口径。
- Stats 为 data class，未手写 `copy/equals/hashCode/toString`；伴生对象只放 `val Empty`，无嵌套类。
- 测试 import 的 Host 类名与 main 的 `class ShelfbilletHost` / `class InkredochreHost` / `class ReadinglavaboHost` 逐字一致；`Reset` 以 `XxxEvent.Reset`（不带括号）引用。

## §3 查重五层（命令原文 + 输出）

1. 目录层：`find core app -type d | grep -iE 'shelfbillet|inkredochre|readinglavabo'`

```
core/src/main/java/io/legado/app/core/host/inkredochre
core/src/main/java/io/legado/app/core/host/readinglavabo
core/src/main/java/io/legado/app/core/host/shelfbillet
core/src/test/java/io/legado/app/core/host/inkredochre
core/src/test/java/io/legado/app/core/host/readinglavabo
core/src/test/java/io/legado/app/core/host/shelfbillet
```

六条均为本单新建 main/test 目录；无既有兄弟包子串命中。

2. 类名层：`grep -rn 'class ShelfbilletHost\|class InkredochreHost\|class ReadinglavaboHost\|class BilletSpec\|class RedochreSpec\|class LavaboSpec' core/src/main/java/io/legado/app/core/host core/src/test/java/io/legado/app/core/host`

```
core/src/main/java/io/legado/app/core/host/inkredochre/InkredochreHost.kt:23:class InkredochreHost {
core/src/main/java/io/legado/app/core/host/inkredochre/InkredochreModel.kt:14:data class RedochreSpec(
core/src/main/java/io/legado/app/core/host/readinglavabo/ReadinglavaboHost.kt:23:class ReadinglavaboHost {
core/src/main/java/io/legado/app/core/host/readinglavabo/ReadinglavaboModel.kt:14:data class LavaboSpec(
core/src/main/java/io/legado/app/core/host/shelfbillet/ShelfbilletHost.kt:23:class ShelfbilletHost {
core/src/main/java/io/legado/app/core/host/shelfbillet/ShelfbilletModel.kt:14:data class BilletSpec(
core/src/test/java/io/legado/app/core/host/inkredochre/InkredochreHostTest.kt:11:class InkredochreHostTest {
core/src/test/java/io/legado/app/core/host/readinglavabo/ReadinglavaboHostTest.kt:11:class ReadinglavaboHostTest {
core/src/test/java/io/legado/app/core/host/shelfbillet/ShelfbilletHostTest.kt:11:class ShelfbilletHostTest {
```

命中全部落在本单 12 文件内。

3. 公开符号层：`grep -rn 'ShelfbilletHost\|InkredochreHost\|ReadinglavaboHost\|BilletSpec\|BilletState\|RedochreSpec\|RedochreState\|LavaboSpec\|LavaboState\|ShelfbilletEvent\|InkredochreEvent\|ReadinglavaboEvent\|ShelfbilletMark\|InkredochreMark\|ReadinglavaboMark\|ShelfbilletStage\|InkredochreStage\|ReadinglavaboStage\|ShelfbilletStats\|InkredochreStats\|ReadinglavaboStats' core/src/main/java/io/legado/app/core/host core/src/test/java/io/legado/app/core/host | grep -vE 'host/(shelfbillet|inkredochre|readinglavabo)/'`

```
（0 行，rc=1）
```

本三包目录之外无任何公开符号命中（app/src 生产侧尚未接线，属未接线里程碑状态，见 §6）。

4. HEAD 跟踪层：`git ls-tree -r --name-only HEAD | grep -E 'host/shelfbillet/|host/inkredochre/|host/readinglavabo/|Shelfbillet|Inkredochre|Readinglavabo'`

```
（0 行，rc=1）
```

5. green 分支层：`git ls-tree -r --name-only origin/green | grep -E 'host/shelfbillet/|host/inkredochre/|host/readinglavabo/|Shelfbillet|Inkredochre|Readinglavabo'`

```
（0 行，rc=1）
```

`origin/green` 分支存在（17679 个跟踪文件，HEAD b62c30575），命中为 0 属真无重复，非分支缺失空判。

## §4 四闸末行原文

1. `python3 /tmp/w551_lint.py`（逐文件纯函数驱动，调 `check_balance` / `check_cond_trailing_comma` / `check_template_glued_cjk` / `check_inline_hex` / `check_internal_import` / `check_style_only_params` / `check_new_oversized`）

```
KOTLIN-LINT-PURE: PURE-PASS（12 个文件，S1/S2/S3/S4/S6/S7 纯函数复核）
PURE_RC=0
```

取证说明：本仓满槽并发下 lint 主流程需全仓建声明表，前台单次易撞超时——按派单提示改逐文件纯函数驱动，12 文件括号配平、无条件尾逗号、无 `$ident` 粘连汉字、无 ui 裸色值、无 internal import、无 fontFamily 误挂 BasicText/Text、无超档文件，无 FAIL 行。未覆盖：依赖全仓声明表的分支（`check_import_package` / `check_symbol_origin` / `check_unit_ext_import` / `check_visibility`）本轮未跑，留云端 CI。另人工补扫 Float/Double 混算：代码内浮点常量统一 `f` 后缀，裸双精度形态仅出现在注释 / KDoc，无 `/ 1.0`、`* 0.5`、`min(1.0, x)` 形态。

2. `python3 data_scripts/check-core-purity.py`

```
✓ core 纯净：4145 个 .kt 无平台/androidx 与 ui 反向依赖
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

12 件全部 IN-BAND（Host 物理 254-257；Model 物理 72；Stats 物理 35；Test 物理 206-207），无超档；有效行 Host 170-171、Test 179，均落在 light/test 档内。

## §5 二阶三阶影响、反例边界与认知成本

### 二阶三阶影响

- 降级锁存粘性：clamped / broken / darkened / pooling 一旦发生，`degraded` 置位后保持，须 `Reset` 才清；后续参数回到良好区间，阶段仍为 Degraded。这与仓内既有 host 三包同一模型，避免各包阶段语义分叉。二阶影响：上层若把 Degraded 当「当前仍坏」展示，会看到恢复后仍挂降级标；接线单需以 Reset 或显式恢复事件清锁存。
- 幂等比对用钳制前原始值：重交一个被钳回的原始值（如越界下限两次），优先记 clamped 而不是 idempotent；避免「钳制后相等」被误读成无操作。三阶影响：统计口径里 clamped 与 idempotent 互斥，观测打点不可相加解读为两类独立事件。
- 非有限输入进 Failed 后不再接收动作（A spacing、B iron、C flow 三个浮点入口可达）：NaN / 无穷大直接 `fail()`，后续事件一律 REJECTED；防止脏浮点参与归一计算产出 NaN 过渡污染快照。二阶影响：Failed 是终态，只能靠 Reset 回到 Empty，接线侧需提供复位入口。
- 空态闸门：第一字段（条数 / 含铁 / 盆位）未设时，第二字段动作被拒并保持 Empty；防止半套参数算出无意义归一值。
- 三包入口类型：A 为 Int+Float、B 为 Float+Int、C 为 Int+Float；有限值校验挂在各自浮点入口。三阶影响是后续若给 Int 字段补浮点入口，须先补有限值校验再激活 `fail()`，不要直接复用浮点分支的 NaN 语义。
- 归一公式两端权重和为 1（A 0.5+0.5、B 0.7+0.3、C 0.4+0.6），满幅输入归一到 1；若后续调权重须同步复核满幅 / 零幅两条边界用例。

### 反例边界（≥3）

1. 阈值严格不等：断续 `距 < 8`、发暗 `细 < 20`、积水 `流 < 0.3`，贴边值（距 8、细 20、流 0.3）不判坏；测试分别锁定 A `spacing exactly eight does not broken`、B `fine exactly twenty does not darkened`、C `flow exactly three tenth does not pooling`；另一侧 A `spacing seven broken`、B `fine nineteen darkened`、C `flow two tenth pooling` 锁翻态。若未来把比较改成 `≤` / `≥` / 不等号翻转，这六条边界用例翻转。
2. 上下限钳制 inclusive：低于下限钳到下限、高于上限钳到上限，贴边值不计 clamped；越界与贴边是两类不同路径。区间：A 条数 [4,40] / 间距 [5,60]，B 含铁 [0,1] / 细度 [0,100]，C 盆位 [1,12] / 流速 [0,3]。
3. 空态先设第二字段：未设第一字段时发第二字段事件，快照保持 Empty、计 rejected，不写默认规格之外的值（A SetSpacing、B SetFine、C SetFlow 各一条用例锁定）。
4. Failed 后事件：进入 Failed 后再发任何 Set 事件均 REJECTED，`reason` 保留首个非有限输入的描述；三包浮点入口均可达，均有对应用例。
5. Reset 保留累计统计：复位回 Empty，但 `eventTotal` 等计数不清零；空统计 `Empty` 全零，避免 0 被误读成跑过一趟无收口。
6. 浮点等值：同参幂等用原始值 `==` 比对；归一后的 rhythm / brickRed / convenience 只在测试里以 1e-3 / 1e-4 容差断言，不做严格等值。
7. 钳制不豁免坏标记：间距钳到下限 5 仍 < 8 判断续、细度钳到下限 0 仍 < 20 判发暗、流速钳到下限 0 仍 < 0.3 判积水；钳制归钳制、坏标记归坏标记，两条判定独立，不因被钳回就豁免（A `clamped low spacing still reads broken`、B `clamped low fine still reads darkened`、C `clamped low flow still reads pooling` 锁定）。

### 认知成本

- 三包结构同构：Spec / State / Event(sealed) / Mark / Stage / Host / Stats 七件套，新接手者读懂一包即可类推另两包；Host 内迁移顺序统一为「事件总数 → Failed/空态拒入 → 有限值校验（仅浮点入口）→ 钳制 → 幂等比对 → 分支计数 → 刷新阶段 → 发布快照」。
- 命名前缀不同形：目录前缀为 `shelfbillet / inkredochre / readinglavabo`，包内领域前缀为 `Billet / Redochre / Lavabo`（Host/Stats/Event 用目录前缀，Spec/State/Mark/Stage 用领域前缀）；对照见 §2 锚点表，跨包引用时需按表核对，避免望文生义拼错符号名。
- 统计字段按包取子集：A `brokenCount`、B `darkenedCount`、C `poolingCount`，其余 eventTotal / rejectedCount / clampedCount / idempotentCount / successCount 三包同名同义。

## §6 未验证项

- 编译与单测执行留云端 CI：沙箱禁本地编译（gradlew / gradle / javac / kotlinc 一次未跑），类型解析、可空性、sealed `when` 穷尽性、JUnit 运行期红绿与 57 条断言期望值待测试轮验。
- 静态闸覆盖不到：真类型推断、重载绑定、泛型约束、符号来源表与包归属，只有云端 clean 编译 + `testAppDebugUnitTest` 能判。
- 接线另单：本层尚无 app/main 生产调用方；orphan 默认根不覆盖 core 目录，接线后回扫静态引用。

## §7 交接

1. 三包 Host 尚未接线；后续视觉层 / 装配单接入时分别订阅 `ShelfbilletHost` / `InkredochreHost` / `ReadinglavaboHost`，事件入口统一为 `dispatch(event)`，只读消费 `state` / `stage` / `lastMark` / `stats`。
2. 统计口径与观测打点对齐 §2 末段；`snapshot()` 键名稳定，勿在接线侧改名。
3. 本单未碰避让清单与工作区既有未提交改动；三包之间无 import，后续若需共享规则应下沉公共件，不得反向依赖其他 host 子包。
4. 三包浮点入口的 NaN / 无穷大校验已激活，与既有全包 Int 的 host 包口径不同；后续新增事件类型时先裁输入类型再复用 `fail()` 分支。

## §8 新发现问题

- lint 脚本全仓建声明表在满槽并发下前台易超时（前科 `MAIN_LINT_RC=124` 复现路径）：本轮逐文件 S1/S2/S3/S4/S6/S7 + 超档纯函数复核返回 PURE-PASS，未撞超时；表依赖分支本轮未覆盖。｜处置：已入队（后续可考虑声明表落盘缓存，避免每次进程重建）。
- 三包含义阈值分散在各 Host 私有伴生常量（8 / 20 / 0.3 与各区间边界），无集中阈值表；后续若要调参需逐包改常量。｜处置：已入队（达到三包以上同构件后再抽公共阈值件，避免过早抽象）。
- 目录前缀与领域前缀不同形（`shelfbillet` vs `Billet`、`inkredochre` vs `Redochre`、`readinglavabo` vs `Lavabo`），跨包拼接符号名有拼错风险。｜处置：已处置（§2 锚点表 + §5 认知成本段已写明对照；后续新包沿用同一约定并在派单里注明）。
- `check-float-double-mix.py` 只扫 `app/.../contract/*.kt`，core 契约层三包不在其守卫范围；Float/Double 混算本轮靠人工逐条核对常量 `f` 后缀与 §4 S1/S2/S4 兜底。｜处置：已入队（后续可评估把守卫根扩到 core/host，或在编译闸补一条混算规则）。
- 本单三包目录名互不构成前缀包含，目录层 / HEAD 层 grep 未出现子串误命中；后续派单命名仍应避开前缀包含关系（既往 `readingcella` / `readingcellarium` 曾误命中）。｜处置：已处置（§3 第 1/4/5 层已注明本单无过滤口径；命名规则沉淀入派单检查项）。
- 全仓 host 包已达 500+，单包 grep 全树在满槽并发下偏慢；本轮 L2/L3 已限定 host 主测树扫描，app/src 侧未扫（未接线里程碑，外部引用应为 0）。｜处置：已入队（接线里程碑后需补 app/src 全树引用回扫）。

域: core/host/{shelfbillet,inkredochre,readinglavabo}
未验证: 编译+单测，待云端 CI
state: 待验
RECEIPT: W551 | 新建 12 | 测试 57 条 | 判废 0 | 对照组 0
