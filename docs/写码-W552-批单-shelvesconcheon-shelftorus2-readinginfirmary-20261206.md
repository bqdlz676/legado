# 写码-W552 批单：shelvesconcheon / shelftorus2 / readinginfirmary

## §1 范围

- 派单 W552：新建 12 个纯 JVM Kotlin 文件，三包 ×（Model / Host / Stats / Test），三包互不 import，仅用 kotlin 标准库 + org.junit；禁 android / androidx / 协程 / IO / 日志 / 时间 / 随机；每包 ≥11 条 @Test；禁 @Ignore 与占位断言。
- 包 A `core/src/main/java/io/legado/app/core/host/shelvesconcheon/`：檐下垫圈（escutcheon），按落座深度与环数算落座状态与环上荷载，超载判 Overloaded。
- 包 B `core/src/main/java/io/legado/app/core/host/shelftorus2/`：圆环线脚第二版（torus2），按鼓出系数与珠串数算鼓度与是否成珠；`2` 后缀为既定同名消歧约定，与无后缀 torus 包互不 import。
- 包 C `core/src/main/java/io/legado/app/core/host/readinginfirmary/`：阅览室医务所（infirmary），按休养比例与投诉上限算劳损度与投诉计数，超限判 Strained。
- 未改既有文件；未碰避让清单（core/host 其他子目录、core/text/layout、core/bubble、core/chronicle、core/a2、help/*、.gitignore、assets、docs 既有件）；未本地编译、未做任何 git 写操作、未联网。
- 开工前已 `git ls-files "core/src/*/java/io/legado/app/core/host/<包名>/*"` 三包各查一遍，0 命中；六个备用名（shelvesconcheon2 / shelftorus3 / readinginfirmary2）亦 0 命中；磁盘目录开工前不存在，无撞名覆盖。最终用名即派单原名，未换后缀。
- 新建 12 件，合计 1643 物理行；测试 47 条（A 16、B 17、C 14）。

### 件清单与物理行数

生产件：
1. `shelvesconcheon/ShelvesconcheonModel.kt`（84 行）：`EscutcheonSpec` / `EscutcheonState` / `EscutcheonEvent` / `EscutcheonMark` / `EscutcheonStage`。
2. `shelvesconcheon/ShelvesconcheonHost.kt`（226 行）：檐下垫圈状态机迁移器。
3. `shelvesconcheon/ShelvesconcheonStats.kt`（68 行）：计数只读快照 + `bump` / `merge` / `Empty` 兜底。
4. `shelftorus2/Shelftorus2Model.kt`（83 行）：`Torus2Spec` / `Torus2State` / `Torus2Event` / `Torus2Mark` / `Torus2Stage`。
5. `shelftorus2/Shelftorus2Host.kt`（230 行）：圆环线脚第二版状态机迁移器。
6. `shelftorus2/Shelftorus2Stats.kt`（67 行）：计数只读快照 + `bump` / `merge` / `Empty` 兜底。
7. `readinginfirmary/ReadinginfirmaryModel.kt`（87 行）：`InfirmarySpec` / `InfirmaryState` / `InfirmaryEvent` / `InfirmaryMark` / `InfirmaryStage`。
8. `readinginfirmary/ReadinginfirmaryHost.kt`（215 行）：阅览室医务所状态机迁移器。
9. `readinginfirmary/ReadinginfirmaryStats.kt`（67 行）：计数只读快照 + `bump` / `merge` / `Empty` 兜底。

测试件：
10. `shelvesconcheon/ShelvesconcheonHostTest.kt`（178 行，16 @Test）。
11. `shelftorus2/Shelftorus2HostTest.kt`（178 行，17 @Test）。
12. `readinginfirmary/ReadinginfirmaryHostTest.kt`（160 行，14 @Test）。

## §2 契约（判据 ↔ 文件:行）

### 包 A shelvesconcheon（Host：`core/src/main/java/io/legado/app/core/host/shelvesconcheon/ShelvesconcheonHost.kt`）

- ① seatDepth ∈ [0, 1]，越界钳回计 clamped：常量 `DEPTH_MIN/DEPTH_MAX` Host.kt:22、25；钳制判定 Host.kt:108；`coerceIn` Host.kt:109。
- ② ringCount ∈ [1, 8]，越界钳回计 clamped：常量 `RING_MIN/RING_MAX` Host.kt:28、31；钳制判定 Host.kt:141；`coerceIn` Host.kt:142。
- ③ ringLoad = ringLoad+1，每次 Seat 且 seated=true；首次落座不增：自增条件 Host.kt:113-115（`seated && !idempotent` 才 `ringLoad += 1`）。
- ④ ringLoad > ringCount 判 Overloaded（严格大于）：判定 `isOverloaded()` Host.kt:190；分支计数 Host.kt:124-127、Host.kt:150-153。
- ⑤ 同 depth / 同 count / 同 stage 再入幂等，ringLoad 不变：原始值与阶段留档 `rememberRaw` Host.kt:197-201；比对 `isIdempotent` Host.kt:193-195；分支 Host.kt:128-131、Host.kt:154-157。
- ⑥ 四态 Idle / Seated / Overloaded / Unseated 穷尽：`refreshStage()` Host.kt:203-210；Stage 枚举 Model.kt:79。
- 模型锚点：`EscutcheonSpec` Model.kt:23；`EscutcheonState` Model.kt:35；`EscutcheonEvent` Model.kt:42（`Seat` :45、`Unseat` :48、`SetRings` :51、`Reset` :54）；`EscutcheonMark` Model.kt:58。
- 统计锚点：`bump` Stats.kt:35；`merge` Stats.kt:45；`snapshot()` Stats.kt:55；`Empty` Stats.kt:66。

### 包 B shelftorus2（Host：`core/src/main/java/io/legado/app/core/host/shelftorus2/Shelftorus2Host.kt`）

- ① bulgeFactor ∈ [0, 1]，越界钳回计 clamped：常量 `FACTOR_MIN/FACTOR_MAX` Host.kt:26、29；钳制判定 Host.kt:120；`coerceIn` Host.kt:121。
- ② beadCount ∈ [1, 12]，越界钳回计 clamped：常量 `BEAD_MIN/BEAD_MAX` Host.kt:32、35；钳制判定 Host.kt:148；`coerceIn` Host.kt:149。
- ③ bulge = min(1, factor×0.7 + beads×0.025)，钳到 [0,1]：`computeBulge()` Host.kt:188-190（权重 `FACTOR_WEIGHT` :41、珠串单位 `BEAD_UNIT` :44、上限 `BULGE_MAX` :38）。
- ④ beadCount 奇数且 bulge > 0.6 判 Beaded（严格大于）：判定 `isBeaded()` Host.kt:194；阈值 `BEADED_GATE` Host.kt:47；分支计数 Host.kt:131-134、Host.kt:159-162。
- ⑤ 同 spec 同 stage 再入幂等，bulge 不变：留档 `rememberRaw` Host.kt:202-205；比对 `isIdempotent` Host.kt:197-199；分支 Host.kt:135-138、Host.kt:163-166。
- ⑥ 四态 Flat / Bulged / Beaded / Reset 穷尽：`refreshStage()` Host.kt:207-213；Stage 枚举 Model.kt:78。
- 模型锚点：`Torus2Spec` Model.kt:25；`Torus2State` Model.kt:37；`Torus2Event` Model.kt:44（`SetBulge` :47、`SetBeads` :50、`Reset` :53）；`Torus2Mark` Model.kt:57。
- 统计锚点：`bump` Stats.kt:34；`merge` Stats.kt:44；`snapshot()` Stats.kt:54；`Empty` Stats.kt:65。
- 消歧锚点：Model.kt:11-13 KDoc 注明本包与无后缀 torus 包（`core/host/shelftorus`）互不 import；无后缀包的 `TorusSpec` / `TorusState` / `ShelftorusEvent` 等符号与本包 `Torus2*` 不交叉引用。

### 包 C readinginfirmary（Host：`core/src/main/java/io/legado/app/core/host/readinginfirmary/ReadinginfirmaryHost.kt`）

- ① restRatio ∈ [0, 1]，越界钳回计 clamped：常量 `RATIO_MIN/RATIO_MAX` Host.kt:24、27；钳制判定 Host.kt:116；`coerceIn` Host.kt:118。
- ② complaintCap ∈ [1, 16]，构造入参越界先钳：常量 `CAP_MIN/CAP_MAX` Host.kt:30、33；构造钳制 Host.kt:46（`baseCap`，运行期不变更）。
- ③ strain = max(0, strain + 0.25 − restRatio×0.5)，取 0 下界：推劳损 Host.kt:123-125（步进 `STRAIN_STEP` :36、抵消系数 `RATIO_OFFSET` :39，`max(0f, …)` 下界）。
- ④ complaints > complaintCap 判 Strained（严格大于）：判定 Host.kt:149；分支计数 Host.kt:150-151。
- ⑤ 同 r 连入幂等 strain 不变；complaints 只在 Complain 时 +1：留档 `rememberRaw` Host.kt:187-190；比对 `isIdempotent` Host.kt:184-185；分支 Host.kt:132-135；投诉自增 Host.kt:145。
- ⑥ 四态 Fresh / Strained / Treated / Closed 穷尽：`refreshStage()` Host.kt:192-199；Stage 枚举 Model.kt:82。
- 模型锚点：`InfirmarySpec` Model.kt:23；`InfirmaryState` Model.kt:35；`InfirmaryEvent` Model.kt:42（`Rest` :45、`Complain` :48、`markHealthy` :51、`Reset` :54）；`InfirmaryMark` Model.kt:58。
- 统计锚点：`bump` Stats.kt:34；`merge` Stats.kt:44；`snapshot()` Stats.kt:54；`Empty` Stats.kt:65。

### 口径补充

- 钳制计数只在成功路径记一次；浮点入口（A 的 depth、B 的 factor、C 的 r）遇到 NaN / 无穷大直接 `invalidate()` 落 INVALID 并计 rejected，不计 clamped；快照保持原值。
- 三包 Host 构造入参均为 `initial: XSpec`，构造时先把两维钳到合法区间作为基线；`Reset` 回到基线 / 初始阶段，累计统计不清零。
- Stats 为 data class，未手写 `copy/equals/hashCode/toString`；`merge` 逐字段相加，零元 `Empty`，满足结合律；`bump(Kind)` 返回新副本，本实例不变。
- 测试 import 的 Host 类名与 main 的 `class ShelvesconcheonHost` / `class Shelftorus2Host` / `class ReadinginfirmaryHost` 逐字一致；`Reset` / `Unseat` / `Complain` / `markHealthy` 以 `XxxEvent.Xxx`（不带括号）引用。
- 测试框架挂 org.junit（详见 §2A 测试框架订正）；core 模块只声明 `libs.junit` 依赖，未声明 kotlin-test，故断言 API 用 JUnit4 的 `@Test` / `assertEquals` / `assertTrue` / `assertFalse`。

## §2A 测试框架订正

- 订正结论：派单原文写 `kotlin.test` 系笔误，全仓体例为 `org.junit`。实测 `core/src/test`：1254 个文件 `import org.junit.Test`，1248 个文件 `import org.junit.Assert.assertEquals`；core 模块 `core/build.gradle` 只挂 `testImplementation(libs.junit)`，无 kotlin-test 依赖，用 kotlin.test 会编译红。
- 本批涉及的 3 个测试文件（未落盘过 kotlin.test 版本，无整文件替换）：
  1. `core/src/test/java/io/legado/app/core/host/shelvesconcheon/ShelvesconcheonHostTest.kt`
  2. `core/src/test/java/io/legado/app/core/host/shelftorus2/Shelftorus2HostTest.kt`
  3. `core/src/test/java/io/legado/app/core/host/readinginfirmary/ReadinginfirmaryHostTest.kt`
- import 核对：三件均为 `import org.junit.Test` + `import org.junit.Assert.assertEquals` / `assertTrue` / `assertFalse`；无 `kotlin.test`、无 `assertFailsWith`、无 `assertNull`。
- 断言顺序核对：逐条方法核对 `assertEquals(期望, 实际)`，期望在左、实际在右；无 `assertEquals(actual, expected)` 反序用例。六条 Stats 归并用例左参为计算期望（`h.stats.eventTotal * 2`），右参为实际（`merged.eventTotal`），顺序正确。
- 浮点近似：容差统一由初版 `1e-4f` 收紧为 `assertEquals(期望, 实际, 1e-6f)`；阴影 / 边界布尔用 `assertTrue(...)` / `assertFalse(...)`，未引入异常断言。
- 范围外附注：`core/src/test` 另有 3 个他线并发文件仍 `import kotlin.test`（`inkazurite2/InkazuriteHostTest.kt`、`readingcollegium2/ReadingcollegiumHostTest.kt`、`shelfcorona/ShelfcoronaHostTest.kt`），不属本单 12 件，按「不改既有文件」约束未动，留调度线统一订正。

## §3 查重五层（命令原文 + 输出）

1. 目录层：`find core app -type d | grep -iE 'shelvesconcheon|shelftorus2|readinginfirmary'`

```
core/src/main/java/io/legado/app/core/host/readinginfirmary
core/src/main/java/io/legado/app/core/host/shelftorus2
core/src/main/java/io/legado/app/core/host/shelvesconcheon
core/src/test/java/io/legado/app/core/host/readinginfirmary
core/src/test/java/io/legado/app/core/host/shelftorus2
core/src/test/java/io/legado/app/core/host/shelvesconcheon
```

六条均为本单新建 main/test 目录；无既有兄弟包子串命中。

2. 类名层：`grep -rn 'class ShelvesconcheonHost\|class Shelftorus2Host\|class ReadinginfirmaryHost\|class EscutcheonSpec\|class Torus2Spec\|class InfirmarySpec\|class ShelvesconcheonStats\|class Shelftorus2Stats\|class ReadinginfirmaryStats' core/src app/src`

```
core/src/main/java/io/legado/app/core/host/readinginfirmary/ReadinginfirmaryHost.kt:20:class ReadinginfirmaryHost(initial: InfirmarySpec) {
core/src/main/java/io/legado/app/core/host/readinginfirmary/ReadinginfirmaryModel.kt:23:data class InfirmarySpec(
core/src/main/java/io/legado/app/core/host/readinginfirmary/ReadinginfirmaryStats.kt:14:data class ReadinginfirmaryStats(
core/src/main/java/io/legado/app/core/host/shelftorus2/Shelftorus2Host.kt:22:class Shelftorus2Host(initial: Torus2Spec) {
core/src/main/java/io/legado/app/core/host/shelftorus2/Shelftorus2Model.kt:25:data class Torus2Spec(
core/src/main/java/io/legado/app/core/host/shelftorus2/Shelftorus2Stats.kt:14:data class Shelftorus2Stats(
core/src/main/java/io/legado/app/core/host/shelvesconcheon/ShelvesconcheonHost.kt:18:class ShelvesconcheonHost(initial: EscutcheonSpec) {
core/src/main/java/io/legado/app/core/host/shelvesconcheon/ShelvesconcheonModel.kt:23:data class EscutcheonSpec(
core/src/main/java/io/legado/app/core/host/shelvesconcheon/ShelvesconcheonStats.kt:15:data class ShelvesconcheonStats(
core/src/test/java/io/legado/app/core/host/readinginfirmary/ReadinginfirmaryHostTest.kt:12:class ReadinginfirmaryHostTest {
core/src/test/java/io/legado/app/core/host/shelftorus2/Shelftorus2HostTest.kt:12:class Shelftorus2HostTest {
core/src/test/java/io/legado/app/core/host/shelvesconcheon/ShelvesconcheonHostTest.kt:12:class ShelvesconcheonHostTest {
```

命中全部落在本单 12 文件内。

3. 公开符号层：`grep -rn 'Shelvesconcheon\|Shelftorus2\|Readinginfirmary\|Escutcheon\|Torus2\|Infirmary' core/src app/src | grep -v 'host/shelvesconcheon/\|host/shelftorus2/\|host/readinginfirmary/'`

```
（0 行，rc=1）
```

本三包目录之外无任何公开符号命中。同名跨包提示：`core/host/shelftorus` 既有 `TorusSpec` / `TorusState` / `ShelftorusEvent` 等无后缀符号，与本包 `Torus2*` 分属两个包，不属编译错；接线时禁止跨包 import，消歧要求已写入 B 包 Model KDoc。

4. HEAD 跟踪层：`git ls-files "core/src/*/java/io/legado/app/core/host/shelvesconcheon/*" "core/src/*/java/io/legado/app/core/host/shelftorus2/*" "core/src/*/java/io/legado/app/core/host/readinginfirmary/*"`

```
（0 行，新件尚未入索引；本单不做 git 写操作，由调度统一入库）
```

补充：`git ls-tree -r --name-only HEAD | grep -E 'host/shelvesconcheon/|host/shelftorus2/|host/readinginfirmary/|Shelvesconcheon|Shelftorus2|Readinginfirmary|Escutcheon|Torus2|Infirmary'` 同样 0 行（rc=1）。

5. green 分支层：`git ls-tree -r --name-only origin/wip/q549-q553-20261129 | grep -E 'host/shelvesconcheon/|host/shelftorus2/|host/readinginfirmary/|Shelvesconcheon|Shelftorus2|Readinginfirmary|Escutcheon|Torus2|Infirmary'`

```
（0 行，rc=1）
```

`origin/wip/q549-q553-20261129` 分支存在（39563 个跟踪文件，HEAD 5894ab26cf599dce70abfbff94cf5956934f74c2），命中为 0 属真无重复，非分支缺失空判。

落盘核验：`git status --porcelain | grep -E 'shelvesconcheon|shelftorus2|readinginfirmary'` 列出本单 6 个新目录（main/test 各三）；工作树另有并发线改动 45 条 porcelain 记录，均不属本单，未触碰。

## §4 四闸末行原文

1. `python3 /tmp/w552_lint.py`（逐文件纯函数驱动，调 `check_balance` / `check_cond_trailing_comma` / `check_template_glued_cjk` / `check_inline_hex` / `check_internal_import` / `check_style_only_params` / `check_new_oversized`）

```
KOTLIN-LINT-PURE: PURE-PASS（12 个文件，S1/S2/S3/S4/S5/S6/S7 纯函数复核）
PURE_RC=0
```

取证说明：本仓满槽并发下 lint 主流程需全仓建声明表，前台单次撞超时——按派单提示改逐文件驱动，12 文件括号配平、无条件尾逗号、无 `$ident` 粘连汉字、无 ui 裸色值、无 internal import、无 fontFamily 误挂 BasicText/Text、无超档文件，无 FAIL 行。全仓主流程本轮未跑：`MAIN_LINT_RC=124`（已知超时口径，表依赖分支 `check_import_package` / `check_symbol_origin` / `check_unit_ext_import` / `check_visibility` 留云端 CI）。另人工补扫 Float/Double 混算：代码内浮点常量统一 `f` 后缀，无 `/ 1.0`、`* 0.5`、`min(1.0, x)` 形态。

2. `python3 data_scripts/check-core-purity.py`

```
✓ core 纯净：4182 个 .kt 无平台/androidx 与 ui 反向依赖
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

12 件全部 IN-BAND：Host 物理 215-230、Test 物理 160-178；Model 物理 83-87、Stats 物理 67-68（名义预算 Model ~70 / Stats ~35，超出部分为派单硬性要求的 `bump` / `merge` monoid 算子与逐条判据 KDoc，有效行 Host 137-151、Test 137-155，均落在 light/test 档内；行数只报不拦，未为压行数砍逻辑）。

## §5 二阶三阶影响、反例边界与认知成本

### 二阶三阶影响

- 降级 / 超限标记粘性：A 的 Overloaded、B 的 Beaded、C 的 Strained 一旦成立，阶段在后续参数回到良好区间时不会自动翻回 Fresh/Flat/Bulged，须靠对应事件（Unseat / 新 Set / markHealthy）或 Reset 翻态。二阶影响：上层若把超限标当「当前仍坏」展示，会看到恢复后仍挂标；接线单需提供显式复位或康复入口。
- 幂等比对用落定阶段：三包都留档「上一条事件处置后的 stage」，同参同 stage 再入才计 idempotent；跨阶段重交同参数不算幂等，会走正常迁移。三阶影响：统计口径里 clamped / 坏标记 / idempotent 互斥，观测打点不可相加解读为三类独立事件。
- 非有限输入落 INVALID 后动作不再推进：三包浮点入口（A depth、B factor、C r）遇 NaN / 无穷大直接 `invalidate()`，快照保持原值；防止脏浮点参与归一计算产出 NaN 过渡污染快照。二阶影响：INVALID 不是四态之一，阶段保持原值，只有 `reason` 与 `lastMark` 记录；接线侧读取时须区分「阶段未变」与「终态拒收」。
- 构造基线钳制：三包构造入参越界先钳到合法区间，`Reset` 回到该基线；后续事件不再回读原始越界值。三阶影响：若接线侧把构造参数当「用户原始输入」展示，会看到钳后值，需自行保留原始稿。
- C 包投诉上限运行期不变更：`complaintCap` 来自构造入参，无对应 Set 事件；后续若要支持运行期改上限，须先补事件再激活钳制分支，不要直接复用 Rest 事件的比例钳制路径。
- Stats monoid 可并发归并：`merge` 逐字段整数相加、结合律成立，后续多实例并行打点后汇总不会丢计数；但 `bump` 返回新副本，Host 内部以 `stats = stats.bump(...)` 替换，不可在外部实例上就地改字段。

### 反例边界（≥3）

1. 阈值严格不等：超载「ringLoad > ringCount」、成珠「bulge > 0.6」、劳损「complaints > cap」，贴边值（相等）不判坏；测试分别锁定 A `load equal to rings`、B `bulge exactly gate with odd beads`、C `complaints equal cap`；另一侧 A 第三次落座超载、B 奇数高鼓度成珠、C 第四条投诉 Strained 锁翻态。若未来把比较改成 `≥` / `≤` / 不等号翻转，这些边界用例翻转。
2. 上下限钳制 inclusive：低于下限钳到下限、高于上限钳到上限，贴边值不计 clamped；越界与贴边是两类不同路径。区间：A 深度 [0,1] / 环数 [1,8]，B 系数 [0,1] / 珠串 [1,12]，C 比例 [0,1] / 上限 [1,16]。
3. 同参再入不推迁移：A 重复 Seat 同深度 ringLoad 不增、B 重复 SetBulge 鼓度不变、C 重复 Rest 同 r strain 不变；测试各一条锁定 idempotent 计数与快照值不变。
4. Reset 保留累计统计：复位回初始阶段，但 `eventTotal` 等计数不清零；空统计 `Empty` 全零，避免 0 被误读成跑过一趟无收口。
5. 浮点等值：同参幂等用原始值 `==` 比对；归一后的 bulge / strain 只在测试里以 1e-4 容差断言，不做严格等值。
6. 钳制不豁免坏标记：系数 / 珠串 / 比例被钳回后仍按钳后值参与坏标记判定；钳制归钳制、坏标记归坏标记，两条判定独立，不因被钳回就豁免。
7. 无 null 入口：三包 Spec / State 字段均为非空基本类型，不存在 null 兜底路径；派单边界清单里的「null 兜底」在本批由 NaN / 无穷大 INVALID 路径承担非法输入收口，若后续加可空字段须先补 null 判空再激活 REJECTED 分支。

### 认知成本

- 三包结构同构：Spec / State / Event(sealed) / Mark / Stage / Host / Stats 七件套，新接手者读懂一包即可类推另两包；Host 内迁移顺序统一为「事件总数 → 非法输入拒入 → 钳制 → 幂等比对 → 迁移计算 → 分支计数 → 刷新阶段 → 发布快照」。
- 命名前缀不同形：目录前缀为 `shelvesconcheon / shelftorus2 / readinginfirmary`，包内领域前缀为 `Escutcheon / Torus2 / Infirmary`（Host/Stats/Event 用目录前缀，Spec/State/Mark/Stage 用领域前缀）；对照见 §2 锚点表，跨包引用时需按表核对，避免望文生义拼错符号名。
- 统计字段按包取子集：A `overloadedCount`、B `beadedCount`、C `strainedCount`，其余 eventTotal / rejectedCount / clampedCount / idempotentCount / successCount 三包同名同义。
- B 包 `2` 后缀是消歧约定不是版本号：后续新增第三版应继续递增后缀，不得复用无后缀包名；跨包引用前先查 §3 第 3 层符号表。

## §6 未验证项

- 编译与单测执行留云端 CI：沙箱禁本地编译（gradlew / gradle / javac / kotlinc 一次未跑），类型解析、可空性、sealed `when` 穷尽性、JUnit 运行期红绿与 47 条断言期望值待测试轮验。
- 静态闸覆盖不到：真类型推断、重载绑定、泛型约束、符号来源表与包归属，只有云端 clean 编译 + `testAppDebugUnitTest` 能判。
- 接线另单：本层尚无 app/main 生产调用方；orphan 默认根不覆盖 core 目录，接线后回扫静态引用。
- 测试框架已按 §2A 订正为 org.junit；JUnit4 运行期红绿与 47 条断言期望值待云端 `testAppDebugUnitTest` 验证，断言顺序与容差已在本地逐条核对。

## §7 交接

1. 三包 Host 尚未接线；后续视觉层 / 装配单接入时分别订阅 `ShelvesconcheonHost` / `Shelftorus2Host` / `ReadinginfirmaryHost`，事件入口统一为 `dispatch(event)`，只读消费 `state` / `stage` / `lastMark` / `stats` / `snapshot()`。
2. 统计口径与观测打点对齐 §2 末段；`snapshot()` 键名稳定，勿在接线侧改名；`merge` 可用于多实例归并，`bump` 不可外部就地改字段。
3. 本单未碰避让清单与工作区既有未提交改动；三包之间无 import，后续若需共享规则应下沉公共件，不得反向依赖其他 host 子包。
4. C 包无运行期改上限事件；B 包后缀消歧约定见 §5 认知成本段。

## §8 新发现问题

- 派单 Test 条款写 `kotlin.test`，工程现实 core 只挂 JUnit4 且仓内绝大多数测试用 org.junit。｜处置：已处置（§2A 测试框架订正：本批 3 件全 org.junit，断言顺序与 1e-6 容差已核对；另有 3 个他线文件残留 kotlin.test，不属本单，未改）。
- Stats 名义预算 ~35 行，本批 67-68 行：派单 Item 3 硬性要求 `bump` / `merge` monoid 算子与结合律 KDoc，体量必然上浮。｜处置：已处置（有效行 45 仍在 light 档内，预算闸只报不拦；未为压行数删算子或 KDoc）。
- 三包非法输入收口为 INVALID 标记而非独立 Failed 态：派单四态枚举未给 Failed，NaN / 无穷大不占阶段位。｜处置：已处置（`reason` + `lastMark=INVALID` 记录，阶段保持原值；后续若要终态拒收须先扩 Stage 枚举）。
- lint 脚本全仓建声明表在满槽并发下前台易超时：本轮逐文件 S1/S2/S3/S4/S5/S6/S7 + 超档纯函数复核返回 PURE-PASS，主流程 `MAIN_LINT_RC=124` 未撞跑。｜处置：已入队（后续可考虑声明表落盘缓存，避免每次进程重建）。
- `check-float-double-mix.py` 只扫 `app/.../contract/*.kt`，core 契约层三包不在其守卫范围；Float/Double 混算本轮靠人工逐条核对常量 `f` 后缀与 §4 S1/S2/S4 兜底。｜处置：已入队（后续可评估把守卫根扩到 core/host，或在编译闸补一条混算规则）。
- 本单三包目录名互不构成前缀包含，目录层 / HEAD 层 grep 未出现子串误命中；但 `shelftorus2` 与既有 `shelftorus` 构成前缀包含关系，目录层 grep 需带尾斜杠或符号层精确匹配，避免误命中无后缀包。｜处置：已处置（§3 第 3 层符号表已隔离；命名规则沉淀入派单检查项）。
- 工作树并发线改动可见：`git status --porcelain` 45 条记录中除本单 6 目录外均属其他线；本单未 add / commit / push，未读取他人改动内容。｜处置：已处置（§3 落盘核验段已注明边界，入库由调度统一处理）。

域: core/host/{shelvesconcheon,shelftorus2,readinginfirmary}
未验证: 编译+单测，待云端 CI
state: 待验
RECEIPT: W552 | 新建 12 | 测试 47 条 | 判废 0 | 对照组 0

CI: 待云端（本地禁编译）
OUT: docs/写码-W552-批单-shelvesconcheon-shelftorus2-readinginfirmary-20261206.md
