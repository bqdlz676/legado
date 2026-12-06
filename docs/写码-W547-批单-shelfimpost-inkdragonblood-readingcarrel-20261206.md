# 写码-W547 批单：shelfimpost / inkdragonblood / readingcarrel

## §1 范围

- 派单 W547：新建 12 个纯 JVM Kotlin 文件，三包 ×（Model / Host / Stats / Test），三包互不 import，仅用 kotlin 标准库 + org.junit；禁 android / androidx / java.io / java.nio / 系统时钟；每包 ≥11 条 @Test；禁 @Ignore 与占位断言。
- 包 A `core/src/main/java/io/legado/app/core/host/shelfimpost/`：拱基（impost），按拱脚宽度与拱矢高算承托力与是否亏卷。
- 包 B `core/src/main/java/io/legado/app/core/host/inkdragonblood/`：龙血竭（dragonblood），按树脂纯度与研磨温度算殷红沉稳度与是否结疤。
- 包 C `core/src/main/java/io/legado/app/core/host/readingcarrel/`：阅书龛（carrel），按龛位数与隔光板率算独占专注度与是否互扰。
- 未改既有文件；未碰避让清单（core/host 其他子目录、core/text/layout、core/bubble、core/chronicle、core/a2、help/*、.gitignore、assets、ForceLayout.kt、docs 既有件）；未本地编译、未 git 写操作、未联网。
- 开工前已 `git ls-files "core/src/*/java/io/legado/app/core/host/<包名>/*"` 三包各查一遍，0 命中；磁盘目录亦不存在，无撞名覆盖。
- 新建 12 件，合计 1719 物理行；测试 58 条（A 20、B 19、C 19）。

### 件清单与物理行数

生产件：
1. `shelfimpost/ShelfimpostModel.kt`（72 行）：`ImpostSpec` / `ImpostState` / `ShelfimpostEvent` / `ShelfimpostMark` / `ShelfimpostStage`。
2. `shelfimpost/ShelfimpostHost.kt`（261 行）：拱基状态机迁移器。
3. `shelfimpost/ShelfimpostStats.kt`（35 行）：计数只读快照 + `Empty` 兜底。
4. `inkdragonblood/InkdragonbloodModel.kt`（72 行）：`DragonbloodSpec` / `DragonbloodState` / `InkdragonbloodEvent` / `InkdragonbloodMark` / `InkdragonbloodStage`。
5. `inkdragonblood/InkdragonbloodHost.kt`（254 行）：龙血竭状态机迁移器。
6. `inkdragonblood/InkdragonbloodStats.kt`（35 行）：计数只读快照 + `Empty` 兜底。
7. `readingcarrel/ReadingcarrelModel.kt`（72 行）：`CarrelSpec` / `CarrelState` / `ReadingcarrelEvent` / `ReadingcarrelMark` / `ReadingcarrelStage`。
8. `readingcarrel/ReadingcarrelHost.kt`（257 行）：阅书龛状态机迁移器。
9. `readingcarrel/ReadingcarrelStats.kt`（35 行）：计数只读快照 + `Empty` 兜底。

测试件：
10. `shelfimpost/ShelfimpostHostTest.kt`（214 行，20 @Test）。
11. `inkdragonblood/InkdragonbloodHostTest.kt`（205 行，19 @Test）。
12. `readingcarrel/ReadingcarrelHostTest.kt`（207 行，19 @Test）。

## §2 契约（判据 ↔ 文件:行）

### 包 A shelfimpost（Host：`core/src/main/java/io/legado/app/core/host/shelfimpost/ShelfimpostHost.kt`）

- ① bearingWidthMm 钳到 [20, 500]，越界计 clamped：常量 `WIDTH_MIN/WIDTH_MAX` Host.kt:27、30；钳制判定 Host.kt:139、`coerceIn` Host.kt:140。
- ② riseHeightMm 钳到 [0, 240]，越界计 clamped：常量 `HEIGHT_MIN/HEIGHT_MAX` Host.kt:39、42；钳制判定 Host.kt:181、`coerceIn` Host.kt:182。
- ③ support = min(1, 宽/500×0.6 + 高/240×0.4)，钳到 [0,1]：Host.kt:206-210 `recomputeSupport()`（基准 WIDTH_BASE:33 / HEIGHT_BASE:45，权重 WIDTH_WEIGHT:36 / HEIGHT_WEIGHT:48；承托回写 Host.kt:210）。
- ④ riseHeightMm < 8f 时 undercut=true 计 undercut：阈值 `UNDERCUT_GATE` Host.kt:57；判定 Host.kt:146（宽度事件回读）、Host.kt:186（矢高事件主判）；快照置位 Host.kt:257。
- ⑤ 同宽同高幂等计 idempotent：原始值留档 Host.kt:103、106；分支 Host.kt:132、174。
- ⑥ 四态 Ready / Degraded（clamped / undercut）/ Empty（未设拱脚）/ Failed：`refreshStage()` Host.kt:229-236；Stage 枚举 Model.kt:67。
- 模型锚点：`ImpostSpec` Model.kt:14；`ImpostState` Model.kt:26；`ShelfimpostEvent` Model.kt:33（`SetWidth` :36、`SetHeight` :39、`Reset` data object :42）；`ShelfimpostMark` Model.kt:46。
- 统计锚点：`snapshot()` Stats.kt:22；`companion object { val Empty }` Stats.kt:33。

### 包 B inkdragonblood（Host：`core/src/main/java/io/legado/app/core/host/inkdragonblood/InkdragonbloodHost.kt`）

- ① resinPurity 钳到 [0, 1]，越界计 clamped：常量 `PURITY_MIN/PURITY_MAX` Host.kt:27、30；钳制判定 Host.kt:136、`coerceIn` Host.kt:137。
- ② millTempC 钳到 [10, 80]，越界计 clamped：常量 `TEMP_MIN/TEMP_MAX` Host.kt:36、39；钳制判定 Host.kt:174、`coerceIn` Host.kt:175。
- ③ crimson = min(1, 纯度×0.75 + (80-温)/70×0.25)，钳到 [0,1]：Host.kt:199-203 `recomputeCrimson()`（跨度 TEMP_SPAN:42，权重 PURITY_WEIGHT:33 / TEMP_WEIGHT:45；沉稳回写 Host.kt:203）。
- ④ millTempC > 70 时 scarred=true 计 scarred：阈值 `SCARRED_GATE` Host.kt:54；判定 Host.kt:143（纯度事件回读）、Host.kt:179（温度事件主判）。
- ⑤ 同比同温幂等计 idempotent：原始值留档 Host.kt:100、103；分支 Host.kt:129、167。
- ⑥ 四态 Ready / Degraded（clamped / scarred）/ Empty（未设纯度）/ Failed：`refreshStage()` Host.kt:222-228；Stage 枚举 Model.kt:67。
- 模型锚点：`DragonbloodSpec` Model.kt:14；`DragonbloodState` Model.kt:26；`InkdragonbloodEvent` Model.kt:33（`SetPurity` :36、`SetTemp` :39、`Reset` :42）；`InkdragonbloodMark` Model.kt:46。
- 统计锚点：`snapshot()` Stats.kt:22；`Empty` Stats.kt:33。

### 包 C readingcarrel（Host：`core/src/main/java/io/legado/app/core/host/readingcarrel/ReadingcarrelHost.kt`）

- ① niches 钳到 [1, 60]，越界计 clamped：常量 `NICHE_MIN/NICHE_MAX` Host.kt:27、30；钳制判定 Host.kt:135、`coerceIn` Host.kt:136。
- ② screenRatio 钳到 [0, 1]，越界计 clamped：常量 `SCREEN_MIN/SCREEN_MAX` Host.kt:42、45；钳制判定 Host.kt:177、`coerceIn` Host.kt:178。
- ③ privacy = min(1, (60-龛)/59×0.4 + 板率×0.6)，钳到 [0,1]：Host.kt:202-206 `recomputePrivacy()`（基准 NICHE_BASE:33 / 跨度 NICHE_SPAN:36，权重 NICHE_WEIGHT:39 / SCREEN_WEIGHT:48；专注回写 Host.kt:206）。
- ④ screenRatio < 0.25f 时 disturbed=true 计 disturbed：阈值 `DISTURBED_GATE` Host.kt:57；判定 Host.kt:142（龛位事件回读）、Host.kt:182（板率事件主判）。
- ⑤ 同位同板幂等计 idempotent：原始值留档 Host.kt:103、106；分支 Host.kt:128、170。
- ⑥ 四态 Ready / Degraded（clamped / disturbed）/ Empty（未设龛位）/ Failed：`refreshStage()` Host.kt:225-231；Stage 枚举 Model.kt:67。
- 模型锚点：`CarrelSpec` Model.kt:14；`CarrelState` Model.kt:26；`ReadingcarrelEvent` Model.kt:33（`SetNiches` :36、`SetScreens` :39、`Reset` :42）；`ReadingcarrelMark` Model.kt:46。
- 统计锚点：`snapshot()` Stats.kt:22；`Empty` Stats.kt:33。

### 口径补充

- 钳制计数只在成功路径记一次；浮点入口遇到 NaN / 无穷大直接进 Failed（A 两个浮点 setter 均有校验 Host.kt:125、167；B 纯度入口 Host.kt:122；C 板率入口 Host.kt:163），不计 clamped；空态下第二字段动作被拒（A Host.kt:164、B Host.kt:161、C Host.kt:160），不计成功。
- A 包两字段恒为 Float，故第二字段 setter 同样挂有限值校验；B 为 Float+Int、C 为 Int+Float，有限值校验只落在浮点入口。
- Stats 为 data class，未手写 `copy/equals/hashCode/toString`；伴生对象只放 `val Empty`，无嵌套类。
- 测试 import 的 Host 类名与 main 的 `class ShelfimpostHost` / `class InkdragonbloodHost` / `class ReadingcarrelHost` 逐字一致；`Reset` 以 `XxxEvent.Reset`（不带括号）引用。

## §3 查重五层（命令原文 + 输出）

1. 目录层：`find core app -type d | grep -iE 'shelfimpost|inkdragonblood|readingcarrel'`

```
core/src/main/java/io/legado/app/core/host/inkdragonblood
core/src/main/java/io/legado/app/core/host/readingcarrel
core/src/main/java/io/legado/app/core/host/shelfimpost
core/src/test/java/io/legado/app/core/host/inkdragonblood
core/src/test/java/io/legado/app/core/host/readingcarrel
core/src/test/java/io/legado/app/core/host/shelfimpost
```

六条均为本单新建 main/test 目录；无既有兄弟包子串命中。

2. 类名层：`grep -rn 'class ShelfimpostHost\|class InkdragonbloodHost\|class ReadingcarrelHost\|data class ImpostSpec\|data class DragonbloodSpec\|data class CarrelSpec\|class ImpostState\|class DragonbloodState\|class CarrelState' core/src app/src`

```
core/src/main/java/io/legado/app/core/host/inkdragonblood/InkdragonbloodHost.kt:23:class InkdragonbloodHost {
core/src/main/java/io/legado/app/core/host/inkdragonblood/InkdragonbloodModel.kt:14:data class DragonbloodSpec(
core/src/main/java/io/legado/app/core/host/inkdragonblood/InkdragonbloodModel.kt:26:data class DragonbloodState(
core/src/main/java/io/legado/app/core/host/readingcarrel/ReadingcarrelHost.kt:23:class ReadingcarrelHost {
core/src/main/java/io/legado/app/core/host/readingcarrel/ReadingcarrelModel.kt:14:data class CarrelSpec(
core/src/main/java/io/legado/app/core/host/readingcarrel/ReadingcarrelModel.kt:26:data class CarrelState(
core/src/main/java/io/legado/app/core/host/shelfcarrel/ShelfcarrelModel.kt:14:data class CarrelSpec(
core/src/main/java/io/legado/app/core/host/shelfcarrel/ShelfcarrelModel.kt:26:data class CarrelState(
core/src/main/java/io/legado/app/core/host/shelfimpost/ShelfimpostHost.kt:23:class ShelfimpostHost {
core/src/main/java/io/legado/app/core/host/shelfimpost/ShelfimpostModel.kt:14:data class ImpostSpec(
core/src/main/java/io/legado/app/core/host/shelfimpost/ShelfimpostModel.kt:26:data class ImpostState(
core/src/test/java/io/legado/app/core/host/inkdragonblood/InkdragonbloodHostTest.kt:11:class InkdragonbloodHostTest {
core/src/test/java/io/legado/app/core/host/readingcarrel/ReadingcarrelHostTest.kt:11:class ReadingcarrelHostTest {
core/src/test/java/io/legado/app/core/host/shelfimpost/ShelfimpostHostTest.kt:11:class ShelfimpostHostTest {
```

Host/Stats/Event/Mark/Stage 目录前缀类名全部唯一；`CarrelSpec` / `CarrelState` 与既有 `host/shelfcarrel` 包同名跨包（包名不同，Kotlin 合法），详见 §8 第 1 条。

3. 公开符号层：`grep -rn 'ShelfimpostHost\|InkdragonbloodHost\|ReadingcarrelHost\|ImpostSpec\|ImpostState\|DragonbloodSpec\|DragonbloodState\|ShelfimpostEvent\|InkdragonbloodEvent\|ReadingcarrelEvent\|ShelfimpostMark\|InkdragonbloodMark\|ReadingcarrelMark\|ShelfimpostStage\|InkdragonbloodStage\|ReadingcarrelStage\|ShelfimpostStats\|InkdragonbloodStats\|ReadingcarrelStats' core/src app/src | grep -v 'host/shelfimpost/\|host/inkdragonblood/\|host/readingcarrel/'`

```
（0 行，rc=1）
```

目录前缀符号在本三包目录之外无任何命中。另查领域短名：`grep -rln 'CarrelSpec\|CarrelState' core/src app/src` 仅命中 `readingcarrel` 两文件与 `shelfcarrel` 两文件，无第三处来源。

4. HEAD 跟踪层：`git ls-files "core/src/*/java/io/legado/app/core/host/shelfimpost/*" "core/src/*/java/io/legado/app/core/host/inkdragonblood/*" "core/src/*/java/io/legado/app/core/host/readingcarrel/*"`

```
（0 行，rc=0）
```

三包文件均为未跟踪新增，HEAD 树内无同名在册件。

5. wip 分支层：`git ls-tree -r --name-only origin/wip/q549-q553-20261129 | grep -E 'host/shelfimpost/|host/inkdragonblood/|host/readingcarrel/|Shelfimpost|Inkdragonblood|Readingcarrel|ImpostSpec|DragonbloodSpec'`

```
（0 行，rc=1）
```

`origin/wip/q549-q553-20261129` 分支存在（39511 个跟踪文件，HEAD b62c30575），命中为 0 属真无重复，非分支缺失空判。

## §4 闸末行原文

1. `python3 data_scripts/kotlin-syntax-lint.py <逐文件>`（逐文件纯函数驱动 `/tmp/w547_lint.py`）

```
KOTLIN-LINT-PURE: PURE-PASS（12 个文件，S1/S2/S3/S4/S6/S7 纯函数复核）
PURE_RC=0
```

取证说明：本仓满槽并发下 lint 主流程需全仓建声明表，前台单次撞超时——`timeout 60 python3 data_scripts/kotlin-syntax-lint.py <单文件>` 返回 `MAIN_LINT_RC=124`（与 W544–W546 前科一致，不谎报全量 PASS）。按先例改逐文件驱动（`/tmp/w547_lint.py` 调 `check_balance` / `check_cond_trailing_comma` / `check_template_glued_cjk` / `check_inline_hex` / `check_internal_import` / `check_style_only_params` / `check_new_oversized`），12 文件括号配平、无条件尾逗号、无 `$ident` 粘连汉字、无 ui 裸色值、无 internal import、无 fontFamily 误挂 BasicText/Text、无超档文件，无 FAIL 行。未覆盖：依赖全仓声明表的分支（`check_import_package` / `check_symbol_origin` / `check_unit_ext_import` / `check_visibility`）本轮未跑，留云端 CI。另人工补扫 Float/Double 混算：代码内浮点常量统一 `f` 后缀，无 `/ 1.0`、`* 0.5`、`min(1.0, x)` 形态。

2. `python3 data_scripts/check-core-purity.py`

```
✓ core 纯净：4138 个 .kt 无平台/androidx 与 ui 反向依赖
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

12 件全部 IN-BAND（Host 物理 254-261；Model 物理 72；Stats 物理 35；Test 物理 205-214），无超档；有效行 Host 170-175、Test 178-186，均落在 light/test 档内。

## §5 二阶三阶影响、反例边界与认知成本

### 二阶三阶影响

- 降级锁存粘性：clamped / undercut / scarred / disturbed 一旦发生，`degraded` 置位后保持，须 `Reset` 才清；后续参数回到良好区间，阶段仍为 Degraded。这与仓内既有 host 三包同一模型，避免各包阶段语义分叉。二阶影响：上层若把 Degraded 当「当前仍坏」展示，会看到恢复后仍挂降级标；接线单需以 Reset 或显式恢复事件清锁存。
- 幂等比对用钳制前原始值：重交一个被钳回的原始值（如越界下限两次），优先记 clamped 而不是 idempotent；避免「钳制后相等」被误读成无操作。三阶影响：统计口径里 clamped 与 idempotent 互斥，观测打点不可相加解读为两类独立事件。
- 非有限输入进 Failed 后不再接收动作：NaN / 无穷大直接 `fail()`，后续事件一律 REJECTED；防止脏浮点参与归一计算产出 NaN 过渡污染快照。二阶影响：Failed 是终态，只能靠 Reset 回到 Empty，接线侧需提供复位入口。A 包两个浮点入口均可达该路径，B 仅纯度入口、C 仅板率入口可达。
- 空态闸门：第一字段（宽度 / 纯度 / 龛位）未设时，第二字段动作被拒并保持 Empty；防止半套参数算出无意义归一值。
- 三包入口类型不一致：A 为 Float+Float、B 为 Float+Int、C 为 Int+Float；有限值校验只挂在浮点 setter。三阶影响是后续若给 Int 字段补浮点入口，须先补有限值校验再激活 `fail()`，不要直接复用浮点分支的 NaN 语义。
- 归一公式权重分散在各 Host 私有伴生常量；若后续同构包超过两位数再抽公共件，当前不提前抽象。

### 反例边界（≥3）

1. 阈值严格不等：亏卷 `高 < 8`、结疤 `温 > 70`、互扰 `板率 < 0.25`，贴边值（高 8、温 70、板率 0.25）不判坏；测试分别锁定 A `8 不亏卷`、B `70 不结疤`、C `0.25 不互扰`；另一侧 A `7.9 亏卷`、B `71 结疤`、C `0.249 互扰` 锁翻态。若未来把比较改成 `≤` / `≥` / 不等号翻转，这六条边界用例翻转。
2. 上下限钳制 inclusive：低于下限钳到下限、高于上限钳到上限，贴边值不计 clamped；越界与贴边是两类不同路径。区间：A 宽度 [20,500] / 矢高 [0,240]，B 纯度 [0,1] / 温度 [10,80]，C 龛位 [1,60] / 板率 [0,1]。
3. 空态先设第二字段：未设第一字段时发第二字段事件，快照保持 Empty、计 rejected，不写默认规格之外的值（A SetHeight、B SetTemp、C SetScreens 各一条用例锁定）。
4. Failed 后事件：进入 Failed 后再发任何 Set 事件均 REJECTED，`reason` 保留首个非有限输入的描述；A 宽度 / 矢高、B 纯度、C 板率四条 NaN 路径与一条无穷大路径已锁。
5. Reset 保留累计统计：复位回 Empty，但 `eventTotal` 等计数不清零；空统计 `Empty` 全零，避免 0 被误读成跑过一趟无收口。
6. 浮点等值：同参幂等用原始值 `==` 比对；归一后的 support / crimson / privacy 只在测试里以 1e-3 / 1e-4 容差断言，不做严格等值。
7. 钳制不豁免坏标记：温度钳到上限 80 仍 > 70 判结疤、矢高钳到下限 0 仍 < 8 判亏卷、板率钳到下限 0 仍 < 0.25 判互扰；钳制归钳制、坏标记归坏标记，两条判定独立（B `clamped high temp still reads scarred`、A `clamped low height still reads undercut`、C `clamped low screen still reads disturbed` 锁定）。
8. 公式下界零值：A 宽度 20 / 矢高 0 时 support=0.024 非零（宽度项贡献），B 纯度 0 / 温 80 时 crimson=0，C 龛位 60 / 板率 0 时 privacy=0；下界组合并非都落零，测试分别锁定，避免把「下限」误读成「归一零」。

### 认知成本

- 三包结构同构：Spec / State / Event(sealed) / Mark / Stage / Host / Stats 七件套，新接手者读懂一包即可类推另两包；Host 内迁移顺序统一为「事件总数 → Failed/空态拒入 → 有限值校验（仅浮点入口）→ 钳制 → 幂等比对 → 分支计数 → 刷新阶段 → 发布快照」。
- 命名前缀不同形：目录前缀为 `shelfimpost / inkdragonblood / readingcarrel`，包内领域前缀为 `Impost / Dragonblood / Carrel`（Host/Stats/Event 用目录前缀，Spec/State/Mark/Stage 用领域前缀）；对照见 §2 锚点表，跨包引用时需按表核对，避免望文生义拼错符号名。
- 统计字段按包取子集：A `undercutCount`、B `scarredCount`、C `disturbedCount`，其余 eventTotal / rejectedCount / clampedCount / idempotentCount / successCount 三包同名同义。

## §6 未验证项

- 编译与单测执行留云端 CI：沙箱禁本地编译（gradlew / gradle / javac / kotlinc 一次未跑），类型解析、可空性、sealed `when` 穷尽性、JUnit 运行期红绿与 58 条断言期望值待测试轮验。
- 静态闸覆盖不到：真类型推断、重载绑定、泛型约束、符号来源表与包归属，只有云端 clean 编译 + 单元测试能判。
- 接线另单：本层尚无 app/main 生产调用方；orphan 默认根不覆盖 core 目录，接线后回扫静态引用。

## §7 交接

1. 三包 Host 尚未接线；后续视觉层 / 装配单接入时分别订阅 `ShelfimpostHost` / `InkdragonbloodHost` / `ReadingcarrelHost`，事件入口统一为 `dispatch(event)`，只读消费 `state` / `stage` / `lastMark` / `stats`。
2. 统计口径与观测打点对齐 §2 末段；`snapshot()` 键名稳定，勿在接线侧改名。
3. 本单未碰避让清单与工作区既有未提交改动；三包之间无 import，后续若需共享规则应下沉公共件，不得反向依赖其他 host 子包。
4. C 包龛位恒为 Int，无 NaN / 无穷大入口；若后续在 C 包新增浮点事件，须先补有限值校验再激活 `fail()` 分支。

## §8 新发现问题

- `CarrelSpec` / `CarrelState` 与既有 `host/shelfcarrel` 包同名（跨包不同包名，Kotlin 合法；`shelfcarrel` 字段为 `cellWidthDp / deskDepthDp`，本包为 `niches / screenRatio`，结构不同）。｜处置：已记录（§3 第 2/3 层已列全两处命中）；后续任一文件若同时 import 两包同名类型，必须用全限定名或别名消歧，禁止裸用 `CarrelSpec`。
- lint 脚本全仓建声明表在满槽并发下前台易超时（本轮 `MAIN_LINT_RC=124` 复现）：本轮逐文件 S1/S2/S3/S4/S6/S7 + 超档纯函数复核返回 PURE-PASS，未撞超时；表依赖分支本轮未覆盖。｜处置：已入队（后续可考虑声明表落盘缓存，避免每次进程重建）。
- 三包含义阈值分散在各 Host 私有伴生常量（8 / 70 / 0.25 与各区间边界），无集中阈值表；后续若要调参需逐包改常量。｜处置：已入队（达到三包以上同构件后再抽公共阈值件，避免过早抽象）。
- 目录前缀与领域前缀不同形（`readingcarrel` vs `Carrel`、`inkdragonblood` vs `Dragonblood`、`shelfimpost` vs `Impost`），跨包拼接符号名有拼错风险。｜处置：已处置（§2 锚点表 + §5 认知成本段已写明对照；后续新包沿用同一约定并在派单里注明）。
- A/B/C 三包入口类型依次为 Float+Float / Float+Int / Int+Float，有限值校验落点不一致，接线时勿把 A 的双浮点 NaN 分支套到 B/C 的 Int 字段。｜处置：已处置（§5 二阶末条 + §2 口径补充已注明）。
- `check-float-double-mix.py` 只扫 `app/.../contract/*.kt`，core 契约层三包不在其守卫范围；Float/Double 混算本轮靠人工逐条核对常量 `f` 后缀与 §4 S1/S2/S4 兜底。｜处置：已入队（后续可评估把守卫根扩到 core/host，或在编译闸补一条混算规则）。
- 本单三包目录名互不构成前缀包含，目录层 / HEAD 层 grep 未出现子串误命中；唯领域短名 `Carrel` 与 `shelfcarrel` 共享，后续派单命名仍应避开与既有包领域前缀重名。｜处置：已处置（§3 第 1/2/3 层已注明本单过滤口径；命名规则沉淀入派单检查项）。

域: core/host/{shelfimpost,inkdragonblood,readingcarrel}
未验证: 编译+单测，待云端 CI
state: 待验
RECEIPT: W547 | 新建 12 | 测试 58 条 | 判废 0 | 对照组 0
