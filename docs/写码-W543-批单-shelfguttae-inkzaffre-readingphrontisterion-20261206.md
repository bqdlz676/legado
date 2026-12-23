# 写码-W543 批单：shelfguttae / inkzaffre / readingphrontisterion

## §1 范围

- 派单 W543：新建 12 个纯 JVM Kotlin 文件，三包 ×（Model / Host / Stats / Test），三包互不 import，仅用 kotlin 标准库 + org.junit；禁 android / androidx / java.io / java.nio / 系统时钟；每包 ≥11 条 @Test；禁 @Ignore 与占位断言。
- 包 A `core/src/main/java/io/legado/app/core/host/shelfguttae/`：檐底滴水（guttae），按水滴数与垂距算檐口落水秩序与是否溅散。
- 包 B `core/src/main/java/io/legado/app/core/host/inkzaffre/`：钴蓝（zaffre），按钴矿纯度与煅烧次数算深蓝沉稳度与是否发灰。
- 包 C `core/src/main/java/io/legado/app/core/host/readingphrontisterion/`：思辨室（phrontisterion），按坐席数与沉思时段算专注深度与是否昏沉。
- 未改既有文件；未碰避让清单（core/host 其他子目录、core/text/layout、core/bubble、core/chronicle、core/a2、help/*、.gitignore、assets、ForceLayout.kt、docs 既有件）；未本地编译、未 git 写操作、未联网。
- 开工前已 `git ls-files "core/src/*/java/io/legado/app/core/host/<包名>/*"` 三包各查一遍，0 命中；注意既有 `shelfgutta` 与本单 `shelfguttae` 是两个不同包名，目录层 grep 未串命中。
- 新建 12 件，合计 1682 物理行；测试 55 条（A 18、B 19、C 18）。

### 件清单与物理行数

生产件：
1. `shelfguttae/ShelfguttaeModel.kt`（72 行）：`GuttaeSpec` / `GuttaeState` / `ShelfguttaeEvent` / `ShelfguttaeMark` / `ShelfguttaeStage`。
2. `shelfguttae/ShelfguttaeHost.kt`（263 行）：檐底滴水状态机迁移器。
3. `shelfguttae/ShelfguttaeStats.kt`（35 行）：计数只读快照 + `Empty` 兜底。
4. `inkzaffre/InkzaffreModel.kt`（72 行）：`ZaffreSpec` / `ZaffreState` / `InkzaffreEvent` / `InkzaffreMark` / `InkzaffreStage`。
5. `inkzaffre/InkzaffreHost.kt`（254 行）：钴蓝状态机迁移器。
6. `inkzaffre/InkzaffreStats.kt`（35 行）：计数只读快照 + `Empty` 兜底。
7. `readingphrontisterion/ReadingphrontisterionModel.kt`（72 行）：`PhrontisterionSpec` / `PhrontisterionState` / `ReadingphrontisterionEvent` / `ReadingphrontisterionMark` / `ReadingphrontisterionStage`。
8. `readingphrontisterion/ReadingphrontisterionHost.kt`（259 行）：思辨室状态机迁移器。
9. `readingphrontisterion/ReadingphrontisterionStats.kt`（35 行）：计数只读快照 + `Empty` 兜底。

测试件：
10. `shelfguttae/ShelfguttaeHostTest.kt`（195 行，18 @Test）。
11. `inkzaffre/InkzaffreHostTest.kt`（198 行，19 @Test）。
12. `readingphrontisterion/ReadingphrontisterionHostTest.kt`（192 行，18 @Test）。

## §2 契约（判据 ↔ 文件:行）

### 包 A shelfguttae（Host：`core/src/main/java/io/legado/app/core/host/shelfguttae/ShelfguttaeHost.kt`）

- ① dropCount 钳到 [1, 36]，越界计 clamped：常量 `COUNT_MIN/COUNT_MAX` Host.kt:27、30；钳制判定 Host.kt:135、`coerceIn` Host.kt:136。
- ② dropDepthMm 钳到 [1, 25]，越界计 clamped：常量 `DEPTH_MIN/DEPTH_MAX` Host.kt:39、42；钳制判定 Host.kt:183、`coerceIn` Host.kt:184。
- ③ order = min(1, 数/36×0.5 + 距/25×0.5)，钳到 [0,1]：Host.kt:208-212 `recomputeOrder()`（基准 COUNT_BASE:33 / DEPTH_BASE:45，权重 COUNT_WEIGHT:36 / DEPTH_WEIGHT:48，区间 ORDER_MIN:51 / ORDER_MAX:54；秩序回写 Host.kt:212）。
- ④ dropDepthMm < 3f 时 splashing=true 计 splashing：阈值 `SPLASH_GATE` Host.kt:57；判定 Host.kt:142（水滴数事件回读）、Host.kt:188（垂距事件主判）；快照置位 Host.kt:259。
- ⑤ 同数同距幂等计 idempotent：原始值留档 Host.kt:103、106；分支 Host.kt:128、176。
- ⑥ 四态 Ready / Degraded（clamped/splashing）/ Empty（未设水滴数）/ Failed：`refreshStage()` Host.kt:231-237；Stage 枚举 Model.kt:67。
- 模型锚点：`GuttaeSpec` Model.kt:14；`GuttaeState` Model.kt:26；`ShelfguttaeEvent` Model.kt:33（`SetCount` :36、`SetDepth` :39、`Reset` data object :42）；`ShelfguttaeMark` Model.kt:46。
- 统计锚点：`snapshot()` Stats.kt:22；`companion object { val Empty }` Stats.kt:33。

### 包 B inkzaffre（Host：`core/src/main/java/io/legado/app/core/host/inkzaffre/InkzaffreHost.kt`）

- ① cobaltPurity 钳到 [0, 1]，越界计 clamped：常量 `PURITY_MIN/PURITY_MAX` Host.kt:27、30；钳制判定 Host.kt:136、`coerceIn` Host.kt:137。
- ② calcineRounds 钳到 [0, 8]，越界计 clamped：常量 `ROUND_MIN/ROUND_MAX` Host.kt:36、39；钳制判定 Host.kt:180、`coerceIn` Host.kt:181。
- ③ deepBlue = min(1, 纯度×0.8 + 次数/8×0.2)，钳到 [0,1]：Host.kt:199-203 `recomputeDeepBlue()`（权重 PURITY_WEIGHT:33，基准 ROUND_BASE:42 / 权重 ROUND_WEIGHT:45，区间 BLUE_MIN:48 / BLUE_MAX:51；沉稳回写 Host.kt:203）。
- ④ cobaltPurity < 0.25f 时 ashen=true 计 ashen：阈值 `ASHEN_GATE` Host.kt:54；判定 Host.kt:143（纯度事件主判）、Host.kt:185（次数事件回读）；快照置位 Host.kt:250。
- ⑤ 同纯度同次数幂等计 idempotent：原始值留档 Host.kt:100、103；分支 Host.kt:129、173。
- ⑥ 四态 Ready / Degraded（clamped/ashen）/ Empty（未设钴矿）/ Failed：`refreshStage()` Host.kt:222-228；Stage 枚举 Model.kt:67。
- 模型锚点：`ZaffreSpec` Model.kt:14；`ZaffreState` Model.kt:26；`InkzaffreEvent` Model.kt:33（`SetPurity` :36、`SetCalcine` :39、`Reset` :42）；`InkzaffreMark` Model.kt:46。
- 统计锚点：`snapshot()` Stats.kt:22；`Empty` Stats.kt:33。

### 包 C readingphrontisterion（Host：`core/src/main/java/io/legado/app/core/host/readingphrontisterion/ReadingphrontisterionHost.kt`）

- ① seats 钳到 [1, 40]，越界计 clamped：常量 `SEAT_MIN/SEAT_MAX` Host.kt:27、30；钳制判定 Host.kt:135、`coerceIn` Host.kt:136。
- ② quietHours 钳到 [0, 10]，越界计 clamped：常量 `HOUR_MIN/HOUR_MAX` Host.kt:39、42；钳制判定 Host.kt:179、`coerceIn` Host.kt:180。
- ③ focus = min(1, (40-席)/39×0.4 + 时/10×0.6)，钳到 [0,1]：Host.kt:204-208 `recomputeFocus()`（跨度 SEAT_SPAN:33 / 权重 SEAT_WEIGHT:36，基准 HOUR_BASE:45 / 权重 HOUR_WEIGHT:48，区间 FOCUS_MIN:51 / FOCUS_MAX:54；专注回写 Host.kt:208）。
- ④ quietHours > 8 时 drowsy=true 计 drowsy：阈值 `DROWSY_GATE` Host.kt:57；判定 Host.kt:142（坐席事件回读）、Host.kt:184（时段事件主判）；快照置位 Host.kt:255。
- ⑤ 同席同时段幂等计 idempotent：原始值留档 Host.kt:103、106；分支 Host.kt:128、172。
- ⑥ 四态 Ready / Degraded（clamped/drowsy）/ Empty（未设坐席）/ Failed：`refreshStage()` Host.kt:227-233；Stage 枚举 Model.kt:67。
- 模型锚点：`PhrontisterionSpec` Model.kt:14；`PhrontisterionState` Model.kt:26；`ReadingphrontisterionEvent` Model.kt:33（`SetSeats` :36、`SetQuiet` :39、`Reset` :42）；`ReadingphrontisterionMark` Model.kt:46。
- 统计锚点：`snapshot()` Stats.kt:22；`Empty` Stats.kt:33。

### 口径补充

- 钳制计数只在成功路径记一次；A 垂距、B 纯度为 Float 入口，NaN / 无穷大直接进 Failed（`fail()` A Host.kt:248、B Host.kt:239），不计 clamped；空态下第二字段动作被拒（A Host.kt:171、B Host.kt:160、C Host.kt:166），不计成功。
- C 包两字段恒为 Int，`fail()` / `INVALID` / `Failed` 为对齐三包四态契约的预留收口，当前公共事件不可达（KDoc 已注明）。
- Stats 为 data class，未手写 `copy/equals/hashCode/toString`；伴生对象只放 `val Empty`，无嵌套类。
- 测试 import 的 Host 类名与 main 的 `class ShelfguttaeHost` / `class InkzaffreHost` / `class ReadingphrontisterionHost` 逐字一致；`Reset` 以 `XxxEvent.Reset`（不带括号）引用。

## §3 查重五层（命令原文 + 输出）

1. 目录层：`find core app -type d | grep -iE 'shelfguttae|inkzaffre|readingphrontisterion'`

```
core/src/main/java/io/legado/app/core/host/inkzaffre
core/src/main/java/io/legado/app/core/host/readingphrontisterion
core/src/main/java/io/legado/app/core/host/shelfguttae
core/src/test/java/io/legado/app/core/host/inkzaffre
core/src/test/java/io/legado/app/core/host/readingphrontisterion
core/src/test/java/io/legado/app/core/host/shelfguttae
```

六条均为本单新建 main/test 目录；既有 `shelfgutta` 未被子串命中。

2. 类名层：`grep -rn 'class ShelfguttaeHost\|class InkzaffreHost\|class ReadingphrontisterionHost\|class GuttaeSpec\|class ZaffreSpec\|class PhrontisterionSpec' core/src app/src`

```
core/src/main/java/io/legado/app/core/host/inkzaffre/InkzaffreHost.kt:23:class InkzaffreHost {
core/src/main/java/io/legado/app/core/host/inkzaffre/InkzaffreModel.kt:14:data class ZaffreSpec(
core/src/main/java/io/legado/app/core/host/readingphrontisterion/ReadingphrontisterionHost.kt:23:class ReadingphrontisterionHost {
core/src/main/java/io/legado/app/core/host/readingphrontisterion/ReadingphrontisterionModel.kt:14:data class PhrontisterionSpec(
core/src/main/java/io/legado/app/core/host/shelfguttae/ShelfguttaeHost.kt:23:class ShelfguttaeHost {
core/src/main/java/io/legado/app/core/host/shelfguttae/ShelfguttaeModel.kt:14:data class GuttaeSpec(
core/src/test/java/io/legado/app/core/host/inkzaffre/InkzaffreHostTest.kt:16:class InkzaffreHostTest {
core/src/test/java/io/legado/app/core/host/readingphrontisterion/ReadingphrontisterionHostTest.kt:16:class ReadingphrontisterionHostTest {
core/src/test/java/io/legado/app/core/host/shelfguttae/ShelfguttaeHostTest.kt:16:class ShelfguttaeHostTest {
```

命中全部落在本单 12 文件内。

3. 公开符号层：`grep -rn 'ShelfguttaeHost\|InkzaffreHost\|ReadingphrontisterionHost\|GuttaeSpec\|GuttaeState\|ZaffreSpec\|ZaffreState\|PhrontisterionSpec\|PhrontisterionState\|ShelfguttaeEvent\|InkzaffreEvent\|ReadingphrontisterionEvent\|ShelfguttaeMark\|InkzaffreMark\|ReadingphrontisterionMark\|ShelfguttaeStage\|InkzaffreStage\|ReadingphrontisterionStage\|ShelfguttaeStats\|InkzaffreStats\|ReadingphrontisterionStats' core/src app/src | grep -v 'host/shelfguttae/\|host/inkzaffre/\|host/readingphrontisterion/'`

```
（0 行，rc=1）
```

本三包目录之外无任何公开符号命中。

4. HEAD 跟踪层：`git ls-tree -r --name-only HEAD | grep -E 'host/shelfguttae/|host/inkzaffre/|host/readingphrontisterion/|Shelfguttae|Inkzaffre|Readingphrontisterion'`

```
（0 行，rc=1）
```

5. green 分支层：`git ls-tree -r --name-only origin/green | grep -E 'host/shelfguttae/|host/inkzaffre/|host/readingphrontisterion/|Shelfguttae|Inkzaffre|Readingphrontisterion'`

```
（0 行，rc=1）
```

`origin/green` 分支存在（17679 个跟踪文件，HEAD a9e6ef93），命中为 0 属真无重复，非分支缺失空判。

## §4 四闸末行原文

1. `python3 data_scripts/kotlin-syntax-lint.py <12 文件>`（主流程，90s 熔断）

```
MAIN_LINT_RC=124
```

取证说明：本仓满槽并发下 lint 主流程需全仓建声明表，前台单次撞超时（与 W539 前科一致，不谎报全量 PASS）。按派单提示改逐文件纯函数驱动（`/tmp/w543_lint.py` 调 `check_balance` / `check_cond_trailing_comma` / `check_template_glued_cjk` / `check_inline_hex` / `check_internal_import` / `check_style_only_params` / `check_new_oversized` / `check_unit_ext_import`）：

```
KOTLIN-LINT-PURE: PURE-PASS（12 个文件，S1/S2/S3/S4/S5/S6/S8b 纯函数复核）
PURE_RC=0
```

12 文件括号配平、无条件尾逗号、无 `$ident` 粘连汉字、无 ui 裸色值、无 internal import、无 fontFamily 误挂 BasicText/Text、无超档文件、无缺出处小写扩展属性，无 FAIL 行。未覆盖：依赖全仓声明表的分支（`check_import_package` / `check_symbol_origin` / `check_unit_ext_import` 之外的 S8 主体 / `check_visibility`）本轮未跑，留云端 CI。另人工补扫 Float/Double 混算：代码内浮点常量统一 `f` 后缀，无 `/ 1.0`、`* 0.5`（裸 Double）、`min(1.0, x)` 形态。

2. `python3 data_scripts/check-line-budget.py <12 文件>`

```
LINE-BUDGET: DONE（12 件，超档 0；只报不拦，档位以派单 R 为准）
BUDGET_RC=0
```

12 件全部 IN-BAND（Host 物理 254-263；Model 物理 72；Stats 物理 35；Test 物理 192-198），无超档；有效行 Host 170-177、Test 165-171，均落在 light/test 档内。

3. `python3 data_scripts/check-core-purity.py`

```
✓ core 纯净：4093 个 .kt 无平台/androidx 与 ui 反向依赖
PURITY_RC=0
```

4. `python3 data_scripts/check-orphan-entries.py --list`

```
扫描声明 19 个；无外部引用 0 个：
ORPHAN_RC=0
```

口径点明：该脚本默认根为 astro/ 与 host/Sky*，本三包不在其扫描范围，此 PASS 近乎空判；本单公开符号外部 0 命中已由 §3 第 3 层自核（未接线里程碑状态）。

## §5 二阶三阶影响、反例边界与认知成本

### 二阶三阶影响

- 降级锁存粘性：clamped / splashing / ashen / drowsy 一旦发生，`degraded` 置位后保持，须 `Reset` 才清；后续参数回到良好区间，阶段仍为 Degraded。这与仓内既有 host 三包同一模型，避免各包阶段语义分叉。二阶影响：上层若把 Degraded 当「当前仍坏」展示，会看到恢复后仍挂降级标；接线单需以 Reset 或显式恢复事件清锁存。
- 幂等比对用钳制前原始值：重交一个被钳回的原始值（如越界下限两次），优先记 clamped 而不是 idempotent；避免「钳制后相等」被误读成无操作。三阶影响：统计口径里 clamped 与 idempotent 互斥，观测打点不可相加解读为两类独立事件。
- 非有限输入进 Failed 后不再接收动作（A 垂距 / B 纯度两个浮点入口可达）：NaN / 无穷大直接 `fail()`，后续事件一律 REJECTED；防止脏浮点参与归一计算产出 NaN 过渡污染快照。二阶影响：Failed 是终态，只能靠 Reset 回到 Empty，接线侧需提供复位入口。
- 空态闸门：第一字段（水滴数 / 纯度 / 坐席）未设时，第二字段动作被拒并保持 Empty；防止半套参数算出无意义归一值。
- A/B 各含一个 Int 字段与一个 Float 字段，C 全包 Int：有限值校验只挂在浮点 setter。三阶影响是后续若给 Int 字段补浮点入口，须先补有限值校验再激活 `fail()`，不要直接复用浮点分支的 NaN 语义。
- C 预留 Failed 分支：Int 输入恒有限，当前无触发路径；三阶影响是若后续在 C 包新增浮点事件，须先补有限值校验再激活 `fail()`。

### 反例边界（≥3）

1. 阈值严格不等：溅散 `距 < 3`、发灰 `纯度 < 0.25`、昏沉 `时 > 8`，贴边值（距 3、纯度 0.25、时 8）不判坏；测试分别锁定 A `3mm 不溅散`、B `0.25 不发灰`、C `8 小时不昏沉`；另一侧 A `2.9mm 溅散`、B `0.249 发灰`、C `9 小时昏沉` 锁翻态。若未来把比较改成 `≤` / `≥` / 不等号翻转，这六条边界用例翻转。
2. 上下限钳制 inclusive：低于下限钳到下限、高于上限钳到上限，贴边值不计 clamped；越界与贴边是两类不同路径。区间：A 水滴数 [1,36] / 垂距 [1,25]，B 纯度 [0,1] / 次数 [0,8]，C 坐席 [1,40] / 时段 [0,10]。
3. 空态先设第二字段：未设第一字段时发第二字段事件，快照保持 Empty、计 rejected，不写默认规格之外的值（A SetDepth、B SetCalcine、C SetQuiet 各一条用例锁定）。
4. Failed 后事件（A/B 浮点入口）：进入 Failed 后再发任何 Set 事件均 REJECTED，`reason` 保留首个非有限输入的描述；C 无此路径，预留未测。
5. Reset 保留累计统计：复位回 Empty，但 `eventTotal` 等计数不清零；空统计 `Empty` 全零，避免 0 被误读成跑过一趟无收口。
6. 浮点等值：同参幂等用原始值 `==` 比对；归一后的 order / deepBlue / focus 只在测试里以 1e-3 / 1e-4 容差断言，不做严格等值。
7. 上限仍判坏：C 时段钳到上限 10 仍 > 8，判昏沉；B 低纯度下次数钳制不回读发灰；钳制归钳制、坏标记归坏标记，两条判定独立，不因被钳回就豁免坏标记（测试 `clamped high hours still drowse when over gate` / `low purity stays ashen after a clamped round event` / `clamped high depth still splashes when under gate` 锁定）。

### 认知成本

- 三包结构同构：Spec / State / Event(sealed) / Mark / Stage / Host / Stats 七件套，新接手者读懂一包即可类推另两包；Host 内迁移顺序统一为「事件总数 → Failed/空态拒入 → 有限值校验（仅浮点入口）→ 钳制 → 幂等比对 → 分支计数 → 刷新阶段 → 发布快照」。
- 命名前缀不同形：目录前缀为 `shelfguttae / inkzaffre / readingphrontisterion`，包内领域前缀为 `Guttae / Zaffre / Phrontisterion`（Host/Stats/Event 用目录前缀，Spec/State/Mark/Stage 用领域前缀）；对照见 §2 锚点表，跨包引用时需按表核对，避免望文生义拼错符号名。
- 统计字段按包取子集：A `splashingCount`、B `ashenCount`、C `drowsyCount`，其余 eventTotal / rejectedCount / clampedCount / idempotentCount / successCount 三包同名同义。

## §6 未验证项

- 编译与单测执行留云端 CI：沙箱禁本地编译（gradlew / gradle / javac / kotlinc 一次未跑），类型解析、可空性、sealed `when` 穷尽性、JUnit 运行期红绿与 55 条断言期望值待测试轮验。
- 静态闸覆盖不到：真类型推断、重载绑定、泛型约束、符号来源表与包归属，只有云端 clean 编译 + `testAppDebugUnitTest` 能判。
- 接线另单：本层尚无 app/main 生产调用方；orphan 默认根不覆盖 core 目录，接线后回扫静态引用。

## §7 交接

1. 三包 Host 尚未接线；后续视觉层 / 装配单接入时分别订阅 `ShelfguttaeHost` / `InkzaffreHost` / `ReadingphrontisterionHost`，事件入口统一为 `dispatch(event)`，只读消费 `state` / `stage` / `lastMark` / `stats`。
2. 统计口径与观测打点对齐 §2 末段；`snapshot()` 键名稳定，勿在接线侧改名。
3. 本单未碰避让清单与工作区既有未提交改动；三包之间无 import，后续若需共享规则应下沉公共件，不得反向依赖其他 host 子包。
4. C 的 Failed 预留分支见 §8 第 1 条，激活前先裁输入类型。

## §8 新发现问题

- C `fail()` / `INVALID` / `Failed` 为预留收口，当前无公共输入可达：字段恒为 Int，不存在 NaN / 无穷大入口。｜处置：已处置（Model/Host KDoc 注明预留；与仓内 readingschola 同一做法；后续若接入浮点事件再补有限值校验）。
- lint 脚本全仓建声明表在满槽并发下前台易超时（本轮 `MAIN_LINT_RC=124` 复现）：本轮逐文件 S1/S2/S3/S4/S5/S6/S8b + 超档纯函数复核返回 PURE-PASS，未撞超时；表依赖分支本轮未覆盖。｜处置：已入队（后续可考虑声明表落盘缓存，避免每次进程重建）。
- 三包含义阈值分散在各 Host 私有伴生常量（3f / 0.25f / 8 与各区间边界），无集中阈值表；后续若要调参需逐包改常量。｜处置：已入队（达到三包以上同构件后再抽公共阈值件，避免过早抽象）。
- 目录前缀与领域前缀不同形（`readingphrontisterion` vs `Phrontisterion`、`inkzaffre` vs `Zaffre`、`shelfguttae` vs `Guttae`），跨包拼接符号名有拼错风险。｜处置：已处置（§2 锚点表 + §5 认知成本段已写明对照；后续新包沿用同一约定并在派单里注明）。
- A/B 包各含 Int+Float 混合字段、C 全包 Int，有限值校验只落在浮点入口；三包 Host 代码结构同构但入口类型不一致，接线时勿把 A/B 的 NaN 分支套到 C。｜处置：已处置（§5 二阶末条 + §2 口径补充已注明；C 预留分支待裁）。
- `check-float-double-mix.py` 只扫 `app/.../contract/*.kt`，core 契约层三包不在其守卫范围；Float/Double 混算本轮靠人工逐条核对常量 `f` 后缀与 §4 S1/S2/S4 兜底。｜处置：已入队（后续可评估把守卫根扩到 core/host，或在编译闸补一条混算规则）。
- 既有 `shelfgutta` 与本单 `shelfguttae` 仅一尾之差，目录层 grep 若用宽前缀（如 `shelfgutt`）会串命中两个包；后续派单命名仍应避开近形包名，查重正则按全词包名写。｜处置：已处置（§3 第 1/4/5 层已注明本单无过滤口径；近形命名风险沉淀入派单检查项）。

域: core/host/{shelfguttae,inkzaffre,readingphrontisterion}
未验证: 编译+单测，待云端 CI
state: 待验
RECEIPT: W543 | 新建 12 | 测试 55 条 | 判废 0 | 对照组 0
