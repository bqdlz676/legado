# 写码-W546 批单：shelfrosette / inkumber / readingdormitorium

## §1 范围

- 派单 W546：新建 12 个纯 JVM Kotlin 文件，三包 ×（Model / Host / Stats / Test），三包互不 import，仅用 kotlin 标准库 + org.junit；禁 android / androidx / java.io / java.nio / 系统时钟；每包 ≥11 条 @Test；禁 @Ignore 与占位断言。
- 包 A `core/src/main/java/io/legado/app/core/host/shelfrosette/`：圆花饰（rosette），按花瓣数与中心凸起算花饰饱满度与是否失圆。
- 包 B `core/src/main/java/io/legado/app/core/host/inkumber/`：赭土（umber），按铁锰比例与煅烧温度算暖褐沉稳度与是否发灰。
- 包 C `core/src/main/java/io/legado/app/core/host/readingdormitorium/`：寝阁（dormitorium），按铺位数与熄灯时数算安睡度与是否辗转。
- 未改既有文件；未碰避让清单（core/host 其他子目录、core/text/layout、core/bubble、core/chronicle、core/a2、help/*、.gitignore、assets、ForceLayout.kt、docs 既有件）；未本地编译、未 git 写操作、未联网。
- 开工前已 `git ls-files "core/src/*/java/io/legado/app/core/host/<包名>/*"` 三包各查一遍，0 命中；磁盘目录亦不存在，无撞名覆盖。
- 新建 12 件，合计 1672 物理行；测试 54 条（A 18、B 19、C 17）。

### 件清单与物理行数

生产件：
1. `shelfrosette/ShelfrosetteModel.kt`（72 行）：`RosetteSpec` / `RosetteState` / `ShelfrosetteEvent` / `ShelfrosetteMark` / `ShelfrosetteStage`。
2. `shelfrosette/ShelfrosetteHost.kt`（254 行）：圆花饰状态机迁移器。
3. `shelfrosette/ShelfrosetteStats.kt`（35 行）：计数只读快照 + `Empty` 兜底。
4. `inkumber/InkumberModel.kt`（72 行）：`UmberSpec` / `UmberState` / `InkumberEvent` / `InkumberMark` / `InkumberStage`。
5. `inkumber/InkumberHost.kt`（254 行）：赭土状态机迁移器。
6. `inkumber/InkumberStats.kt`（35 行）：计数只读快照 + `Empty` 兜底。
7. `readingdormitorium/ReadingdormitoriumModel.kt`（72 行）：`DormitoriumSpec` / `DormitoriumState` / `ReadingdormitoriumEvent` / `ReadingdormitoriumMark` / `ReadingdormitoriumStage`。
8. `readingdormitorium/ReadingdormitoriumHost.kt`（256 行）：寝阁状态机迁移器。
9. `readingdormitorium/ReadingdormitoriumStats.kt`（35 行）：计数只读快照 + `Empty` 兜底。

测试件：
10. `shelfrosette/ShelfrosetteHostTest.kt`（196 行，18 @Test）。
11. `inkumber/InkumberHostTest.kt`（205 行，19 @Test）。
12. `readingdormitorium/ReadingdormitoriumHostTest.kt`（186 行，17 @Test）。

## §2 契约（判据 ↔ 文件:行）

### 包 A shelfrosette（Host：`core/src/main/java/io/legado/app/core/host/shelfrosette/ShelfrosetteHost.kt`）

- ① petalCount 钳到 [4, 24]，越界计 clamped：常量 `PETAL_MIN/PETAL_MAX` Host.kt:27、30；钳制判定 Host.kt:132、`coerceIn` Host.kt:133。
- ② bossHeightMm 钳到 [0, 30]，越界计 clamped：常量 `BOSS_MIN/BOSS_MAX` Host.kt:39、42；钳制判定 Host.kt:180、`coerceIn` Host.kt:181。
- ③ fullness = min(1, 瓣/24×0.5 + 凸/30×0.5)，钳到 [0,1]：Host.kt:199-203 `recomputeFullness()`（基准 PETAL_BASE:33 / BOSS_BASE:45，权重 PETAL_WEIGHT:36 / BOSS_WEIGHT:48；饱满回写 Host.kt:203）。
- ④ petalCount 为奇数时 offRound=true 计 offRound：判定 Host.kt:139（花瓣事件主判）、Host.kt:185（凸起事件回读）；快照置位 Host.kt:250。
- ⑤ 同瓣同凸幂等计 idempotent：原始值留档 Host.kt:100、103；分支 Host.kt:125、173。
- ⑥ 四态 Ready / Degraded（clamped / offRound）/ Empty（未设花瓣）/ Failed：`refreshStage()` Host.kt:222-228；Stage 枚举 Model.kt:67。
- 模型锚点：`RosetteSpec` Model.kt:14；`RosetteState` Model.kt:26；`ShelfrosetteEvent` Model.kt:33（`SetPetals` :36、`SetBoss` :39、`Reset` data object :42）；`ShelfrosetteMark` Model.kt:46。
- 统计锚点：`snapshot()` Stats.kt:22；`companion object { val Empty }` Stats.kt:33。

### 包 B inkumber（Host：`core/src/main/java/io/legado/app/core/host/inkumber/InkumberHost.kt`）

- ① ironRatio 钳到 [0, 1]，越界计 clamped：常量 `IRON_MIN/IRON_MAX` Host.kt:27、30；钳制判定 Host.kt:136、`coerceIn` Host.kt:137。
- ② calcineTempC 钳到 [100, 700]，越界计 clamped：常量 `TEMP_MIN/TEMP_MAX` Host.kt:36、39；钳制判定 Host.kt:174、`coerceIn` Host.kt:175。
- ③ warmBrown = min(1, 铁比×0.65 + (700-温)/600×0.35)，钳到 [0,1]：Host.kt:199-203 `recomputeWarmBrown()`（跨度 TEMP_SPAN:42，权重 IRON_WEIGHT:33 / TEMP_WEIGHT:48；沉稳回写 Host.kt:203）。
- ④ calcineTempC > 550 时 ashen=true 计 ashen：阈值 `ASHEN_GATE` Host.kt:54；判定 Host.kt:143（铁比事件回读）、Host.kt:179（温度事件主判）。
- ⑤ 同比同温幂等计 idempotent：原始值留档 Host.kt:100、103；分支 Host.kt:129、167。
- ⑥ 四态 Ready / Degraded（clamped / ashen）/ Empty（未设铁比）/ Failed：`refreshStage()` Host.kt:222-228；Stage 枚举 Model.kt:67。
- 模型锚点：`UmberSpec` Model.kt:14；`UmberState` Model.kt:26；`InkumberEvent` Model.kt:33（`SetIron` :36、`SetTemp` :39、`Reset` :42）；`InkumberMark` Model.kt:46。
- 统计锚点：`snapshot()` Stats.kt:22；`Empty` Stats.kt:33。

### 包 C readingdormitorium（Host：`core/src/main/java/io/legado/app/core/host/readingdormitorium/ReadingdormitoriumHost.kt`）

- ① cotCount 钳到 [1, 40]，越界计 clamped：常量 `COT_MIN/COT_MAX` Host.kt:27、30；钳制判定 Host.kt:138、`coerceIn` Host.kt:139。
- ② darkHours 钳到 [0, 12]，越界计 clamped：常量 `DARK_MIN/DARK_MAX` Host.kt:39、42；钳制判定 Host.kt:176、`coerceIn` Host.kt:177。
- ③ rest = min(1, (40-铺)/39×0.45 + 灭/12×0.55)，钳到 [0,1]：Host.kt:201-205 `recomputeRest()`（基准 COT_BASE:33 / DARK_BASE:45，跨度 COT_SPAN:36，权重 COT_WEIGHT:39 / DARK_WEIGHT:48；安睡回写 Host.kt:205）。
- ④ darkHours < 5 时 restless=true 计 restless：阈值 `RESTLESS_GATE` Host.kt:60；判定 Host.kt:145（铺位事件回读）、Host.kt:181（熄灯事件主判）。
- ⑤ 同位同灭幂等计 idempotent：原始值留档 Host.kt:106、109；分支 Host.kt:131、169。
- ⑥ 四态 Ready / Degraded（clamped / restless）/ Empty（未设铺位）/ Failed：`refreshStage()` Host.kt:224-230；Stage 枚举 Model.kt:67。
- 模型锚点：`DormitoriumSpec` Model.kt:14；`DormitoriumState` Model.kt:26；`ReadingdormitoriumEvent` Model.kt:33（`SetCots` :36、`SetDark` :39、`Reset` :42）；`ReadingdormitoriumMark` Model.kt:46。
- 统计锚点：`snapshot()` Stats.kt:22；`Empty` Stats.kt:33。

### 口径补充

- 钳制计数只在成功路径记一次；浮点入口（A 的 boss、B 的 iron）遇到 NaN / 无穷大直接进 Failed（`fail()` A Host.kt:239、B Host.kt:239），不计 clamped；空态下第二字段动作被拒（A Host.kt:161、B Host.kt:159、C Host.kt:161），不计成功。
- C 包两字段恒为 Int，`fail()` / `INVALID` / `Failed` 为对齐三包四态契约的预留收口，当前公共事件不可达（KDoc 已注明）。
- Stats 为 data class，未手写 `copy/equals/hashCode/toString`；伴生对象只放 `val Empty`，无嵌套类。
- 测试 import 的 Host 类名与 main 的 `class ShelfrosetteHost` / `class InkumberHost` / `class ReadingdormitoriumHost` 逐字一致；`Reset` 以 `XxxEvent.Reset`（不带括号）引用。

## §3 查重五层（命令原文 + 输出）

1. 目录层：`find core app -type d | grep -iE 'shelfrosette|inkumber|readingdormitorium'`

```
core/src/main/java/io/legado/app/core/host/inkumber
core/src/main/java/io/legado/app/core/host/readingdormitorium
core/src/main/java/io/legado/app/core/host/shelfrosette
core/src/test/java/io/legado/app/core/host/inkumber
core/src/test/java/io/legado/app/core/host/readingdormitorium
core/src/test/java/io/legado/app/core/host/shelfrosette
```

六条均为本单新建 main/test 目录；无既有兄弟包子串命中。

2. 类名层：`grep -rn 'class ShelfrosetteHost\|class InkumberHost\|class ReadingdormitoriumHost\|class RosetteSpec\|class UmberSpec\|class DormitoriumSpec' core/src app/src`

```
core/src/main/java/io/legado/app/core/host/inkumber/InkumberHost.kt:23:class InkumberHost {
core/src/main/java/io/legado/app/core/host/inkumber/InkumberModel.kt:14:data class UmberSpec(
core/src/main/java/io/legado/app/core/host/readingdormitorium/ReadingdormitoriumHost.kt:23:class ReadingdormitoriumHost {
core/src/main/java/io/legado/app/core/host/readingdormitorium/ReadingdormitoriumModel.kt:14:data class DormitoriumSpec(
core/src/main/java/io/legado/app/core/host/shelfrosette/ShelfrosetteHost.kt:23:class ShelfrosetteHost {
core/src/main/java/io/legado/app/core/host/shelfrosette/ShelfrosetteModel.kt:14:data class RosetteSpec(
core/src/test/java/io/legado/app/core/host/inkumber/InkumberHostTest.kt:11:class InkumberHostTest {
core/src/test/java/io/legado/app/core/host/readingdormitorium/ReadingdormitoriumHostTest.kt:11:class ReadingdormitoriumHostTest {
core/src/test/java/io/legado/app/core/host/shelfrosette/ShelfrosetteHostTest.kt:11:class ShelfrosetteHostTest {
```

命中全部落在本单 12 文件内。

3. 公开符号层：`grep -rn 'ShelfrosetteHost\|InkumberHost\|ReadingdormitoriumHost\|RosetteSpec\|RosetteState\|UmberSpec\|UmberState\|DormitoriumSpec\|DormitoriumState\|ShelfrosetteEvent\|InkumberEvent\|ReadingdormitoriumEvent\|ShelfrosetteMark\|InkumberMark\|ReadingdormitoriumMark\|ShelfrosetteStage\|InkumberStage\|ReadingdormitoriumStage\|ShelfrosetteStats\|InkumberStats\|ReadingdormitoriumStats' core/src app/src | grep -v 'host/shelfrosette/\|host/inkumber/\|host/readingdormitorium/'`

```
（0 行，rc=1）
```

本三包目录之外无任何公开符号命中。

4. HEAD 跟踪层：`git ls-tree -r --name-only HEAD | grep -E 'host/shelfrosette/|host/inkumber/|host/readingdormitorium/|Shelfrosette|Inkumber|Readingdormitorium'`

```
（0 行，rc=1）
```

5. green 分支层：`git ls-tree -r --name-only origin/green | grep -E 'host/shelfrosette/|host/inkumber/|host/readingdormitorium/|Shelfrosette|Inkumber|Readingdormitorium'`

```
（0 行，rc=1）
```

`origin/green` 分支存在（17679 个跟踪文件，HEAD a9e6ef93），命中为 0 属真无重复，非分支缺失空判。

## §4 四闸末行原文

1. `python3 data_scripts/kotlin-syntax-lint.py <12 文件>`（逐文件纯函数驱动 `/tmp/w546_lint.py`）

```
KOTLIN-LINT-PURE: PURE-PASS（12 个文件，S1/S2/S3/S4/S6/S7 纯函数复核）
PURE_RC=0
```

取证说明：本仓满槽并发下 lint 主流程需全仓建声明表，前台单次撞超时——`timeout 60 python3 data_scripts/kotlin-syntax-lint.py <单文件>` 返回 `MAIN_LINT_RC=124`（与前科一致，不谎报全量 PASS）。按派单提示改逐文件驱动（`/tmp/w546_lint.py` 调 `check_balance` / `check_cond_trailing_comma` / `check_template_glued_cjk` / `check_inline_hex` / `check_internal_import` / `check_style_only_params` / `check_new_oversized`），12 文件括号配平、无条件尾逗号、无 `$ident` 粘连汉字、无 ui 裸色值、无 internal import、无 fontFamily 误挂 BasicText/Text、无超档文件，无 FAIL 行。未覆盖：依赖全仓声明表的分支（`check_import_package` / `check_symbol_origin` / `check_unit_ext_import` / `check_visibility`）本轮未跑，留云端 CI。另人工补扫 Float/Double 混算：代码内浮点常量统一 `f` 后缀，无 `/ 1.0`、`* 0.5`、`min(1.0, x)` 形态。

2. `python3 data_scripts/check-core-purity.py`

```
✓ core 纯净：4093 个 .kt 无平台/androidx 与 ui 反向依赖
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

12 件全部 IN-BAND（Host 物理 254-256；Model 物理 72；Stats 物理 35；Test 物理 186-205），无超档；有效行 Host 168-170、Test 161-178，均落在 light/test 档内。

## §5 二阶三阶影响、反例边界与认知成本

### 二阶三阶影响

- 降级锁存粘性：clamped / offRound / ashen / restless 一旦发生，`degraded` 置位后保持，须 `Reset` 才清；后续参数回到良好区间，阶段仍为 Degraded。这与仓内既有 host 三包同一模型，避免各包阶段语义分叉。二阶影响：上层若把 Degraded 当「当前仍坏」展示，会看到恢复后仍挂降级标；接线单需以 Reset 或显式恢复事件清锁存。
- 幂等比对用钳制前原始值：重交一个被钳回的原始值（如越界下限两次），优先记 clamped 而不是 idempotent；避免「钳制后相等」被误读成无操作。三阶影响：统计口径里 clamped 与 idempotent 互斥，观测打点不可相加解读为两类独立事件。
- 非有限输入进 Failed 后不再接收动作（A 的 boss、B 的 iron 两个浮点入口可达）：NaN / 无穷大直接 `fail()`，后续事件一律 REJECTED；防止脏浮点参与归一计算产出 NaN 过渡污染快照。二阶影响：Failed 是终态，只能靠 Reset 回到 Empty，接线侧需提供复位入口。
- 空态闸门：第一字段（花瓣 / 铁比 / 铺位）未设时，第二字段动作被拒并保持 Empty；防止半套参数算出无意义归一值。
- 三包入口类型不一致：A 为 Int+Float、B 为 Float+Int、C 为 Int+Int；有限值校验只挂在浮点 setter。三阶影响是后续若给 Int 字段补浮点入口，须先补有限值校验再激活 `fail()`，不要直接复用浮点分支的 NaN 语义。
- C 预留 Failed 分支：Int 输入恒有限，当前无触发路径；三阶影响是若后续在 C 包新增浮点事件，须先补有限值校验再激活 `fail()`。

### 反例边界（≥3）

1. 阈值严格不等：失圆「瓣为奇数」、发灰 `温 > 550`、辗转 `灭 < 5`，贴边值（温 550、灭 5）不判坏；测试分别锁定 B `550 不发灰`、C `5 不辗转`；另一侧 B `551 发灰`、C `4 辗转` 锁翻态。若未来把比较改成 `≤` / `≥` / 不等号翻转，这四条边界用例翻转。
2. 上下限钳制 inclusive：低于下限钳到下限、高于上限钳到上限，贴边值不计 clamped；越界与贴边是两类不同路径。区间：A 花瓣 [4,24] / 凸起 [0,30]，B 铁比 [0,1] / 温度 [100,700]，C 铺位 [1,40] / 熄灯 [0,12]。
3. 空态先设第二字段：未设第一字段时发第二字段事件，快照保持 Empty、计 rejected，不写默认规格之外的值（A SetBoss、B SetTemp、C SetDark 各一条用例锁定）。
4. Failed 后事件（A boss / B iron 浮点入口）：进入 Failed 后再发任何 Set 事件均 REJECTED，`reason` 保留首个非有限输入的描述；C 无此路径，预留未测。
5. Reset 保留累计统计：复位回 Empty，但 `eventTotal` 等计数不清零；空统计 `Empty` 全零，避免 0 被误读成跑过一趟无收口。
6. 浮点等值：同参幂等用原始值 `==` 比对；归一后的 fullness / warmBrown / rest 只在测试里以 1e-3 / 1e-4 容差断言，不做严格等值。
7. 钳制不豁免坏标记：温度钳到上限 700 仍 > 550 判发灰、熄灯钳到下限 0 仍 < 5 判辗转；钳制归钳制、坏标记归坏标记，两条判定独立，不因被钳回就豁免（B `clamped high temp still reads ashen`、C `clamped low dark still reads restless` 锁定）。
8. 钳后奇偶：原始奇数 3 夹回下限 4（偶数），不计失圆；A `clamped odd raw value lands even after clamp` 锁定该独立关系。

### 认知成本

- 三包结构同构：Spec / State / Event(sealed) / Mark / Stage / Host / Stats 七件套，新接手者读懂一包即可类推另两包；Host 内迁移顺序统一为「事件总数 → Failed/空态拒入 → 有限值校验（仅浮点入口）→ 钳制 → 幂等比对 → 分支计数 → 刷新阶段 → 发布快照」。
- 命名前缀不同形：目录前缀为 `shelfrosette / inkumber / readingdormitorium`，包内领域前缀为 `Rosette / Umber / Dormitorium`（Host/Stats/Event 用目录前缀，Spec/State/Mark/Stage 用领域前缀）；对照见 §2 锚点表，跨包引用时需按表核对，避免望文生义拼错符号名。
- 统计字段按包取子集：A `offRoundCount`、B `ashenCount`、C `restlessCount`，其余 eventTotal / rejectedCount / clampedCount / idempotentCount / successCount 三包同名同义。

## §6 未验证项

- 编译与单测执行留云端 CI：沙箱禁本地编译（gradlew / gradle / javac / kotlinc 一次未跑），类型解析、可空性、sealed `when` 穷尽性、JUnit 运行期红绿与 54 条断言期望值待测试轮验。
- 静态闸覆盖不到：真类型推断、重载绑定、泛型约束、符号来源表与包归属，只有云端 clean 编译 + `testAppDebugUnitTest` 能判。
- 接线另单：本层尚无 app/main 生产调用方；orphan 默认根不覆盖 core 目录，接线后回扫静态引用。

## §7 交接

1. 三包 Host 尚未接线；后续视觉层 / 装配单接入时分别订阅 `ShelfrosetteHost` / `InkumberHost` / `ReadingdormitoriumHost`，事件入口统一为 `dispatch(event)`，只读消费 `state` / `stage` / `lastMark` / `stats`。
2. 统计口径与观测打点对齐 §2 末段；`snapshot()` 键名稳定，勿在接线侧改名。
3. 本单未碰避让清单与工作区既有未提交改动；三包之间无 import，后续若需共享规则应下沉公共件，不得反向依赖其他 host 子包。
4. C 的 Failed 预留分支见 §8 第 1 条，激活前先裁输入类型。

## §8 新发现问题

- C `fail()` / `INVALID` / `Failed` 为预留收口，当前无公共输入可达：字段恒为 Int，不存在 NaN / 无穷大入口。｜处置：已处置（Model/Host KDoc 注明预留；与仓内 readingschola 同一做法；后续若接入浮点事件再补有限值校验）。
- lint 脚本全仓建声明表在满槽并发下前台易超时（本轮 `MAIN_LINT_RC=124` 复现）：本轮逐文件 S1/S2/S3/S4/S6/S7 + 超档纯函数复核返回 PURE-PASS，未撞超时；表依赖分支本轮未覆盖。｜处置：已入队（后续可考虑声明表落盘缓存，避免每次进程重建）。
- 三包含义阈值分散在各 Host 私有伴生常量（奇数 / 550 / 5 与各区间边界），无集中阈值表；后续若要调参需逐包改常量。｜处置：已入队（达到三包以上同构件后再抽公共阈值件，避免过早抽象）。
- 目录前缀与领域前缀不同形（`readingdormitorium` vs `Dormitorium`、`inkumber` vs `Umber`、`shelfrosette` vs `Rosette`），跨包拼接符号名有拼错风险。｜处置：已处置（§2 锚点表 + §5 认知成本段已写明对照；后续新包沿用同一约定并在派单里注明）。
- A/B 包各含一个浮点入口、C 全包 Int，有限值校验只落在浮点入口；三包 Host 代码结构同构但入口类型不一致，接线时勿把 A/B 的 NaN 分支套到 C。｜处置：已处置（§5 二阶末条 + §2 口径补充已注明；C 预留分支待裁）。
- `check-float-double-mix.py` 只扫 `app/.../contract/*.kt`，core 契约层三包不在其守卫范围；Float/Double 混算本轮靠人工逐条核对常量 `f` 后缀与 §4 S1/S2/S4 兜底。｜处置：已入队（后续可评估把守卫根扩到 core/host，或在编译闸补一条混算规则）。
- 本单三包目录名互不构成前缀包含，目录层 / HEAD 层 grep 未出现子串误命中；后续派单命名仍应避开前缀包含关系（既往 `readingcella` / `readingcellarium` 曾误命中）。｜处置：已处置（§3 第 1/4/5 层已注明本单无过滤口径；命名规则沉淀入派单检查项）。

域: core/host/{shelfrosette,inkumber,readingdormitorium}
未验证: 编译+单测，待云端 CI
state: 待验
RECEIPT: W546 | 新建 12 | 测试 54 条 | 判废 0 | 对照组 0
