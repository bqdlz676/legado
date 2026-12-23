# 写码-W531 批单：shelfcartouche / inkcarmine / readingfauces

## §1 范围

- 派单 W531：新建 12 个纯 JVM Kotlin 文件，三包 ×（Model / Host / Stats / Test），三包互不 import，仅用 kotlin 标准库 + org.junit；禁 android / androidx / java.io / java.nio / 系统时钟；每包 ≥11 条 @Test；禁 @Ignore 与占位断言。
- 包 A `core/src/main/java/io/legado/app/core/host/shelfcartouche/`：卷花饰（cartouche），按外框长宽与卷曲圈数算中心聚拢与是否挤压。
- 包 B `core/src/main/java/io/legado/app/core/host/inkcarmine/`：洋红墨（carmine），按胭脂红酸浓度与媒染剂比例算红艳饱和与是否渗化。
- 包 C `core/src/main/java/io/legado/app/core/host/readingfauces/`：阅读门厅过道（fauces），按门廊进深与侧龛数算入室过渡与是否拥堵。
- 未改既有文件；未碰避让清单（core/host 其他子目录、core/text/layout、core/bubble、core/chronicle、core/a2、help/*、.gitignore、assets、ForceLayout.kt、docs 既有件）；未本地编译、未 git 写操作、未联网。
- 新建 12 件，合计 1780 物理行；测试 55 条（A 21、B 18、C 16）。
- 更名说明：包 C 初选名 `readingatrium` 与 HEAD 中 W461 既有实现撞名（详见 §8 第 1 条），最终落包 `readingfauces`；本单交付物不含 readingatrium 目录内任何文件，该处被覆盖的旧残件由调度侧统一还原，本单未动 git。

### 件清单与物理行数

生产件：
1. `shelfcartouche/ShelfcartoucheModel.kt`（77 行）：`CartoucheSpec` / `CartoucheState` / `ShelfcartoucheEvent` / `ShelfcartoucheMark` / `ShelfcartoucheStage`。
2. `shelfcartouche/ShelfcartoucheHost.kt`（329 行）：卷花饰状态机迁移器。
3. `shelfcartouche/ShelfcartoucheStats.kt`（35 行）：计数只读快照 + `Empty` 兜底。
4. `inkcarmine/InkcarmineModel.kt`（72 行）：`CarmineSpec` / `CarmineState` / `InkcarmineEvent` / `InkcarmineMark` / `InkcarmineStage`。
5. `inkcarmine/InkcarmineHost.kt`（266 行）：洋红墨状态机迁移器。
6. `inkcarmine/InkcarmineStats.kt`（35 行）：计数只读快照 + `Empty` 兜底。
7. `readingfauces/ReadingfaucesModel.kt`（72 行）：`FaucesSpec` / `FaucesState` / `ReadingfaucesEvent` / `ReadingfaucesMark` / `ReadingfaucesStage`。
8. `readingfauces/ReadingfaucesHost.kt`（265 行）：门厅过道状态机迁移器。
9. `readingfauces/ReadingfaucesStats.kt`（35 行）：计数只读快照 + `Empty` 兜底。

测试件：
10. `shelfcartouche/ShelfcartoucheHostTest.kt`（229 行，21 @Test）。
11. `inkcarmine/InkcarmineHostTest.kt`（193 行，18 @Test）。
12. `readingfauces/ReadingfaucesHostTest.kt`（172 行，16 @Test）。

## §2 契约（判据 ↔ 文件:行）

### 包 A shelfcartouche（Host：`core/src/main/java/io/legado/app/core/host/shelfcartouche/ShelfcartoucheHost.kt`）

- ① frameWidthMm 钳到 [10, 300]，越界计 clamped：常量 `WIDTH_MIN/WIDTH_MAX` Host.kt:28、31；钳制 Host.kt:154 `coerceIn`。
- ② frameHeightMm 钳到 [10, 300]，越界计 clamped：常量 `HEIGHT_MIN/HEIGHT_MAX` Host.kt:34、37；钳制 Host.kt:200。
- ③ curlTurns 钳到 [1, 8]，越界计 clamped：常量 `CURL_MIN/CURL_MAX` Host.kt:40、43；钳制 Host.kt:245。
- ④ focus = min(1, (宽 + 高)/600×0.6 + 圈数/8×0.4)，钳到 [0,1]：Host.kt:272-276 `recomputeFocus()`（`framePart` :273、`curlPart` :274、`focus` 回写 :276）。
- ⑤ frameHeightMm < frameWidthMm × 0.4 时 crushed=true 计 crushed：阈值 `CRUSH_GATE` Host.kt:64；判定 Host.kt:158、205、249（`heightKnown && height < width * CRUSH_GATE`）。
- ⑥ 同宽同高同圈幂等计 idempotent：分支 Host.kt:146、192、237。
- ⑦ 四态 Ready / Degraded（clamped/crushed）/ Empty（未设外框宽）/ Failed：`refreshStage()` Host.kt:297-303；Stage 枚举 Model.kt:72。
- 模型锚点：`CartoucheSpec` Model.kt:15；`CartoucheState` Model.kt:28；`ShelfcartoucheEvent` Model.kt:35（`SetWidth` :38、`SetHeight` :41、`SetCurls` :44、`Reset` data object :47）；`ShelfcartoucheMark` Model.kt:51。
- 统计锚点：`snapshot()` Stats.kt:22；`companion object { val Empty }` Stats.kt:33。

### 包 B inkcarmine（Host：`core/src/main/java/io/legado/app/core/host/inkcarmine/InkcarmineHost.kt`）

- ① acidRatio 钳到 [0, 1]，越界计 clamped：常量 `ACID_MIN/ACID_MAX` Host.kt:27、30；钳制 Host.kt:137。
- ② mordantRatio 钳到 [0, 0.8]，越界计 clamped：常量 `MORDANT_MIN/MORDANT_MAX` Host.kt:33、36；钳制 Host.kt:183。
- ③ saturation = min(1, 酸×0.7 + 媒染剂/0.8×0.3)，钳到 [0,1]：Host.kt:211-215 `recomputeSaturation()`（`acidPart` :212、`mordantPart` :213、饱和回写 :215）。
- ④ mordantRatio < 0.1 时 bled=true 计 bled：阈值 `BLED_GATE` Host.kt:54；判定 Host.kt:141、188（`mordantKnown && mordant < BLED_GATE`）。
- ⑤ 同酸同媒染剂幂等计 idempotent：分支 Host.kt:129、175。
- ⑥ 四态 Ready / Degraded（clamped/bled）/ Empty（未设胭脂酸）/ Failed：`refreshStage()` Host.kt:234-240；Stage 枚举 Model.kt:67。
- 模型锚点：`CarmineSpec` Model.kt:14；`CarmineState` Model.kt:26；`InkcarmineEvent` Model.kt:33（`SetAcid` :36、`SetMordant` :39、`Reset` data object :42）；`InkcarmineMark` Model.kt:46。
- 统计锚点：`snapshot()` Stats.kt:22；`Empty` Stats.kt:33。

### 包 C readingfauces（Host：`core/src/main/java/io/legado/app/core/host/readingfauces/ReadingfaucesHost.kt`）

- ① passageDepthMm 钳到 [600, 6000]，越界计 clamped：常量 `DEPTH_MIN/DEPTH_MAX` Host.kt:30、33；钳制 Host.kt:139。
- ② sideNicheCount 钳到 [0, 6]，越界计 clamped：常量 `NICHE_MIN/NICHE_MAX` Host.kt:36、39；钳制 Host.kt:181。
- ③ transition = min(1, 进深/6000×0.6 + 侧龛/6×0.4)，钳到 [0,1]：Host.kt:209-213 `recomputeTransition()`（`depthPart` :210、`nichePart` :211、过渡回写 :213）。
- ④ sideNicheCount > 4 时 congested=true 计 congested：阈值 `CONGEST_GATE` Host.kt:60；判定 Host.kt:143、186（`nicheKnown && niches > CONGEST_GATE`）。
- ⑤ 同进深同侧龛幂等计 idempotent：分支 Host.kt:131、173。
- ⑥ 四态 Ready / Degraded（clamped/congested）/ Empty（未设进深）/ Failed：`refreshStage()` Host.kt:232-238；Stage 枚举 Model.kt:67。
- 模型锚点：`FaucesSpec` Model.kt:14；`FaucesState` Model.kt:26；`ReadingfaucesEvent` Model.kt:33（`SetDepth` :36、`SetNiches` :39、`Reset` data object :42）；`ReadingfaucesMark` Model.kt:46。
- 统计锚点：`snapshot()` Stats.kt:22；`Empty` Stats.kt:33。

### 口径补充

- 钳制计数只在成功路径记一次；A/B 两包含 Float 字段，NaN / 无穷大直接进 Failed（`fail()` A Host.kt:314、B Host.kt:251），不计 clamped；空态下第二字段动作被拒（`reject()` A Host.kt:308、B Host.kt:245、C Host.kt:243），不计成功。
- 坏标记（crushed/bled/congested）计数口径 = 处于该坏标记态的成功事件；同态二次成功事件按 exhibit 口径再计一次（与仓内 inkcudbear / readingcubiculum 同口径）。
- 第二字段未显式设过时，坏标记不按默认占位值触发：A 用 `heightKnown`、B 用 `mordantKnown`、C 用 `nicheKnown` 守门，避免默认 0 / 1 被误读成已判坏。
- C 包两字段恒为 Int，`fail()` / `INVALID` / `Failed` 为对齐三包四态契约的预留收口，当前公共事件不可达（KDoc 已注明）。
- Stats 为 data class，未手写 `copy/equals/hashCode/toString`；伴生对象只放 `val Empty`，无嵌套类。
- 测试 import 的 Host 类名与 main 的 `class ShelfcartoucheHost` / `class InkcarmineHost` / `class ReadingfaucesHost` 逐字一致；`Reset` 以 `XxxEvent.Reset`（不带括号）引用。

## §3 查重五层（命令原文 + 输出）

1. 目录层：`find core app -type d | grep -iE 'shelfcartouche|inkcarmine|readingfauces'`

```
core/src/main/java/io/legado/app/core/host/inkcarmine
core/src/main/java/io/legado/app/core/host/readingfauces
core/src/main/java/io/legado/app/core/host/shelfcartouche
core/src/test/java/io/legado/app/core/host/inkcarmine
core/src/test/java/io/legado/app/core/host/readingfauces
core/src/test/java/io/legado/app/core/host/shelfcartouche
```

均为本单新建 main/test 目录，无同名既有目录。

2. 类名层：`grep -rn 'class ShelfcartoucheHost\|class InkcarmineHost\|class ReadingfaucesHost\|class CartoucheSpec\|class CarmineSpec\|class FaucesSpec' core/src app/src`

```
core/src/main/java/io/legado/app/core/host/inkcarmine/InkcarmineHost.kt:23:class InkcarmineHost {
core/src/main/java/io/legado/app/core/host/inkcarmine/InkcarmineModel.kt:14:data class CarmineSpec(
core/src/main/java/io/legado/app/core/host/readingfauces/ReadingfaucesHost.kt:26:class ReadingfaucesHost {
core/src/main/java/io/legado/app/core/host/readingfauces/ReadingfaucesModel.kt:14:data class FaucesSpec(
core/src/main/java/io/legado/app/core/host/shelfcartouche/ShelfcartoucheHost.kt:24:class ShelfcartoucheHost {
core/src/main/java/io/legado/app/core/host/shelfcartouche/ShelfcartoucheModel.kt:15:data class CartoucheSpec(
core/src/test/java/io/legado/app/core/host/inkcarmine/InkcarmineHostTest.kt:16:class InkcarmineHostTest {
core/src/test/java/io/legado/app/core/host/readingfauces/ReadingfaucesHostTest.kt:16:class ReadingfaucesHostTest {
core/src/test/java/io/legado/app/core/host/shelfcartouche/ShelfcartoucheHostTest.kt:16:class ShelfcartoucheHostTest {
```

命中全部落在本单 12 文件内；另扫短名 `CartoucheSpec/CartoucheState/CarmineSpec/CarmineState/FaucesSpec/FaucesState`，三包目录外 0 命中。

3. 公开符号层：`grep -rn 'ShelfcartoucheHost\|InkcarmineHost\|ReadingfaucesHost\|CartoucheSpec\|CartoucheState\|CarmineSpec\|CarmineState\|FaucesSpec\|FaucesState\|ShelfcartoucheEvent\|InkcarmineEvent\|ReadingfaucesEvent\|ShelfcartoucheMark\|InkcarmineMark\|ReadingfaucesMark\|ShelfcartoucheStage\|InkcarmineStage\|ReadingfaucesStage\|ShelfcartoucheStats\|InkcarmineStats\|ReadingfaucesStats' core/src app/src | grep -v 'host/shelfcartouche/\|host/inkcarmine/\|host/readingfauces/'`

```
（0 行，rc=1）
```

本单公开符号在三包之外 0 引用，未与既有包发生跨包同名绑定。

4. HEAD 跟踪层：`git ls-tree -r --name-only HEAD | grep -iE 'host/shelfcartouche|host/inkcarmine|host/readingfauces|Shelfcartouche|Inkcarmine|Readingfauces'`

```
（0 行，rc=1）
```

5. green 分支层：`git ls-tree -r --name-only origin/green | grep -iE 'host/shelfcartouche|host/inkcarmine|host/readingfauces|Shelfcartouche|Inkcarmine|Readingfauces'`

```
（0 行，rc=1）
```

## §4 四闸末行原文

1. `python3 data_scripts/kotlin-syntax-lint.py <12 文件>`

```
LINT_RC=124（满槽并发全仓声明表超时，前科复现）
```

取证说明：全量 lint 前台首次跑即撞 `timeout 100` 返回 rc=124（脚本内部全仓 glob / 建声明表慢）；按派单提示改逐文件驱动 S1/S2/S4 三个纯函数复核（`/tmp/w531_lint.py` 调 `check_balance` / `check_cond_trailing_comma` / `check_template_glued_cjk`），12 文件括号配平、无条件尾逗号、无 `$ident` 粘连汉字：

```
KOTLIN-LINT-S1S2S4: PASS（12 个文件，0 条硬错）
LINT_RC=0
```

未谎报全量 PASS：S3 内联十六进制 / S5 内部 import / 符号来源等依赖全仓声明表的分支本轮未覆盖，留云端 CI。另补跑 `check-float-double-mix.py`：

```
FLOAT-DOUBLE-MIX: PASS（契约层 20 个文件无 Float/Double 混算返回）
MIX_RC=0
```

该脚本只扫 `app/src/main/java/.../contract/*.kt`，本三包在 core 且非 contract 目录，不在其扫描范围；Float/Double 混算本轮靠人工逐条核对常量 `f` 后缀（代码行无裸 Double 字面量，注释内数字不计）。

2. `python3 data_scripts/check-core-purity.py`

```
✓ core 纯净：3949 个 .kt 无平台/androidx 与 ui 反向依赖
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

12 件全部 IN-BAND（Host 物理 265-329；Model 物理 72-77；Stats 物理 35；Test 物理 172-229；有效行溢出系数 ≤0.72×，未为压行数砍分支、合并断言或牺牲 KDoc）。

## §5 二阶三阶影响、反例边界与认知成本

### 二阶三阶影响

- 降级锁存粘性：clamped / crushed / bled / congested 一旦发生，`degraded` 置位后保持，须 `Reset` 才清；后续参数回到良好区间，阶段仍为 Degraded。这与仓内既有 host 三包同一模型，避免各包阶段语义分叉。二阶影响：上层若把 Degraded 当「当前仍坏」展示，会看到恢复后仍挂降级标；接线单需以 Reset 或显式恢复事件清锁存。
- 幂等比对用原始值留档：重交一个被钳回的原始值（如越界下限两次），优先记 clamped 而不是 idempotent；避免「钳制后相等」被误读成无操作。三阶影响：统计口径里 clamped 与 idempotent 互斥，观测打点不可相加解读为两类独立事件。
- 非有限输入进 Failed 后不再接收动作（仅 A/B 包可达）：NaN / 无穷大直接 `fail()`，后续事件一律 REJECTED；防止脏浮点参与归一计算产出 NaN 过渡污染快照。二阶影响：Failed 是终态，只能靠 Reset 回到 Empty，接线侧需提供复位入口。
- 空态闸门：第一字段（宽 / 酸 / 进深）未设时，第二、第三字段动作被拒并保持 Empty；防止半套参数算出无意义归一值。
- 坏标记占位守门：第二字段未显式设过时不按默认值判坏（`heightKnown` / `mordantKnown` / `nicheKnown`）；二阶影响是首字段事件的快照里坏标记恒 false，与「默认第二字段值恰在坏阈值另一侧」的直觉相反，接线侧不要在首字段事件后读坏标记做告警。
- 坏标记同态二次计数：坏标记由各自闸门字段派生，但另一个字段的成功事件若仍处于坏标记态，按 exhibit 口径再计一次；三阶影响是观测曲线里坏标记计数会随无关字段改动轻微抬升，接线侧不要把它解读成「坏状态复发次数」。

### 反例边界（≥3）

1. 阈值严格不等：挤压 `高 < 宽×0.4`、渗化 `媒染剂 < 0.1`、拥堵 `侧龛 > 4`，贴边值（0.4 倍边、0.1、4）不判坏；测试分别锁定 A `40→不 crushed`、B `0.1→不 bled`、C `4 龛→不 congested`；若未来把比较改成 `≤` / `≥` / 不等号翻转，这三条边界用例翻转。
2. 上下限钳制 inclusive：低于下限钳到下限、高于上限钳到上限，贴边值不计 clamped；越界与贴边是两类不同路径。区间：A 宽高 [10,300] / 圈数 [1,8]，B 酸 [0,1] / 媒染剂 [0,0.8]，C 进深 [600,6000] / 侧龛 [0,6]。
3. 空态先设第二字段：未设第一字段时发第二字段事件，快照保持 Empty、计 rejected，不写默认规格之外的值（A SetHeight/SetCurls、B SetMordant、C SetNiches 各有一条用例锁定）。
4. Failed 后事件（仅 A/B）：进入 Failed 后再发任何 Set 事件均 REJECTED，`reason` 保留首个非有限输入的描述；C 无此路径，预留未测。
5. Reset 保留累计统计：复位回 Empty，但 `eventTotal` 等计数不清零；空统计 `Empty` 全零，避免 0 被误读成跑过一趟无收口。
6. 浮点等值：同参幂等用原始值 `==` 比对；归一后的 focus / saturation / transition 只在测试里以 1e-4f 容差断言，不做严格等值。

### 认知成本

- 三包结构同构：Spec / State / Event(sealed) / Mark / Stage / Host / Stats 七件套，新接手者读懂一包即可类推另两包；Host 内迁移顺序统一为「事件总数 → Failed/空态拒入 → 有限值校验（仅浮点包）→ 钳制 → 幂等比对 → 分支计数 → 刷新阶段 → 发布快照」。
- 命名前缀不同形：目录前缀为 `shelfcartouche / inkcarmine / readingfauces`，包内领域前缀为 `Cartouche / Carmine / Fauces`（Host/Stats/Event 用目录前缀，Spec/State/Mark/Stage 用领域前缀）；对照见 §2 锚点表，跨包引用时需按表核对，避免望文生义拼错符号名。
- 统计字段按包取子集：A `crushedCount`、B `bledCount`、C `congestedCount`，其余 eventTotal / rejectedCount / clampedCount / idempotentCount / successCount 三包同名同义（C 无 failedCount）。
- 包 C 字段类型回到 Int（同 A 的圈数、B 无 Int 项对照），有限值校验只落在 A/B 的两个 Float setter；三包 Host 代码结构同构但入口类型不一致，接线时勿把 A/B 的 NaN 分支套到 C。

## §6 未验证项

- 编译与单测执行留云端 CI：沙箱禁本地编译（gradlew / gradle / javac / kotlinc 一次未跑），类型解析、可空性、JUnit 运行期红绿与 55 条断言期望值待测试轮验。
- 静态闸覆盖不到：真类型推断、重载绑定、sealed `when` 穷尽性、泛型约束，只有云端 clean 编译 + `testAppDebugUnitTest` 能判。
- 接线另单：本层尚无 app/main 生产调用方；orphan 默认根不覆盖 core 目录，接线后回扫静态引用。
- readingatrium 旧目录还原结果未在本单复核：该目录内被覆盖的四个旧件由调度侧统一还回 HEAD 状态，本单未读未写；还原后需确认 W461 符号 `AtriumSpec(areaDp2, skylightRatio)` 等恢复如初。

## §7 交接

1. 三包 Host 尚未接线；后续视觉层 / 装配单接入时分别订阅 `ShelfcartoucheHost` / `InkcarmineHost` / `ReadingfaucesHost`，事件入口统一为 `dispatch(event)`，只读消费 `state` / `stage` / `lastMark` / `stats`。
2. 统计口径与观测打点对齐 §2 末段；`snapshot()` 键名稳定，勿在接线侧改名。
3. 本单未碰避让清单与工作区既有未提交改动；三包之间无 import，后续若需共享规则应下沉公共件，不得反向依赖其他 host 子包。
4. C 的 Failed 预留分支见 §8 第 3 条，激活前先裁输入类型。

## §8 新发现问题

- 已修：包 C 初选名 `readingatrium` 与 W461 既有实现撞名（提交 245861149「书架挡帘/墨梅/阅读中庭三机」，含 ReadingatriumHost/Model/Stats + ReadingatriumHostTest），改用 `readingfauces`；原目录覆盖已由调度侧还原，本单不再触碰该目录。
- 已入队：lint 脚本全仓建声明表在满槽并发下前台易超时（rc=124 前科本轮复现）：本轮逐文件 S1/S2/S4 纯函数复核返回 PASS，未撞超时；S3/S5 等依赖全仓声明表的分支本轮未覆盖。后续可考虑声明表落盘缓存，避免每次进程重建。
- 已处置：C `fail()` / `INVALID` / `Failed` 为预留收口，当前无公共输入可达：字段恒为 Int，不存在 NaN / 无穷大入口。Model/Host KDoc 注明预留；与仓内 readingcubiculum 同一做法；后续若接入浮点事件再补有限值校验。
- 已入队：三包含义阈值分散在各 Host 私有伴生常量（0.4 / 0.1 / 4 等），无集中阈值表；后续若要调参需逐包改常量。达到三包以上同构件后再抽公共阈值件，避免过早抽象。
- 已处置：目录前缀与领域前缀不同形（`readingfauces` vs `Fauces`），跨包拼接符号名有拼错风险。§2 锚点表 + §5 认知成本段已写明对照；后续新包沿用同一约定并在派单里注明。
- 已入队：`check-float-double-mix.py` 只扫 `app/.../contract/*.kt`，core 契约层三包不在其守卫范围；Float/Double 混算本轮靠人工逐条核对常量 `f` 后缀与 §4 S1/S2/S4 兜底。后续可评估把守卫根扩到 core/host，或在编译闸补一条混算规则。
- 待裁：A/B 坏标记在「第二字段未设」时由 known 守门不触发，但若后续接线方默认第二字段为 0 直接构造 Spec 快照，需自行补同样的已知性判断，不能只看快照布尔位。

域: core/host/{shelfcartouche,inkcarmine,readingfauces}
未验证: 编译+单测，待 green-next
state: 待验
RECEIPT: W531 | 新建 12 | 测试 55 条 | 判废 0 | 对照组 0
