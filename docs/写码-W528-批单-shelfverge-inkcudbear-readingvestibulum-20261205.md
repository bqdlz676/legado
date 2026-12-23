# 写码-W528 批单：shelfverge / inkcudbear / readingvestibulum

## §1 范围

- 派单 W528：新建 12 个纯 JVM Kotlin 文件，三包 ×（Model / Host / Stats / Test），三包互不 import，仅用 kotlin 标准库 + org.junit；禁 android / androidx / java.io / java.nio / 系统时钟；单文件 ≤600 行；每包 ≥11 条 @Test；禁 @Ignore 与占位断言。
- 包 A `core/src/main/java/io/legado/app/core/host/shelfverge/`：檐口滴水线（verge），按出檐量与转角数算雨幕分离与是否倒流。
- 包 B `core/src/main/java/io/legado/app/core/host/inkcudbear/`：紫胶墨（cudbear），按地衣浸取浓度与碱液比例算紫调饱和与是否发灰。
- 包 C `core/src/main/java/io/legado/app/core/host/readingvestibulum/`：阅读前厅（vestibulum），按门洞宽度与影壁数算过渡缓冲与是否穿堂风。
- 未改既有文件；未碰避让清单（core/host 其他子目录、core/text/layout、core/bubble、core/chronicle、core/a2、help/*、.gitignore、assets、ForceLayout.kt、docs 既有件）；未本地编译、未 git 写操作、未联网。
- 新建 12 件，合计 1615 行；测试 46 条（A 15、B 16、C 15）。

### 件清单与物理行数

生产件：
1. `shelfverge/ShelfvergeModel.kt`（75 行）：`VergeSpec` / `VergeState` / `ShelfvergeEvent` / `ShelfvergeMark` / `ShelfvergeStage`。
2. `shelfverge/ShelfvergeHost.kt`（251 行）：檐口滴水线状态机迁移器。
3. `shelfverge/ShelfvergeStats.kt`（39 行）：计数只读快照 + `Empty` 兜底。
4. `inkcudbear/InkcudbearModel.kt`（75 行）：`CudbearSpec` / `CudbearState` / `InkcudbearEvent` / `InkcudbearMark` / `InkcudbearStage`。
5. `inkcudbear/InkcudbearHost.kt`（253 行）：紫胶墨状态机迁移器。
6. `inkcudbear/InkcudbearStats.kt`（39 行）：计数只读快照 + `Empty` 兜底。
7. `readingvestibulum/ReadingvestibulumModel.kt`（75 行）：`VestibulumSpec` / `VestibulumState` / `ReadingvestibulumEvent` / `ReadingvestibulumMark` / `ReadingvestibulumStage`。
8. `readingvestibulum/ReadingvestibulumHost.kt`（257 行）：前厅状态机迁移器。
9. `readingvestibulum/ReadingvestibulumStats.kt`（35 行）：计数只读快照 + `Empty` 兜底。

测试件：
10. `shelfverge/ShelfvergeHostTest.kt`（169 行，15 @Test）。
11. `inkcudbear/InkcudbearHostTest.kt`（179 行，16 @Test）。
12. `readingvestibulum/ReadingvestibulumHostTest.kt`（168 行，15 @Test）。

## §2 契约（判据 ↔ 文件:行）

### 包 A shelfverge（Host：`core/src/main/java/io/legado/app/core/host/shelfverge/ShelfvergeHost.kt`）

- ① overhangMm 钳到 [10, 300]，越界计 clamped：常量 `OVERHANG_MIN/OVERHANG_MAX` Host.kt:29、32；钳制 Host.kt:128 `coerceIn`。
- ② cornerCount 钳到 [0, 8]，越界计 clamped：常量 `CORNER_MIN/CORNER_MAX` Host.kt:41、44；钳制 Host.kt:167。
- ③ shedding = min(1, 出檐/300×0.7 + 转角/8×0.3)，钳到 [0,1]：Host.kt:197-201 `recompute()`（`raw` :200、分离度回写 :201）。
- ④ overhangMm < 40mm 时 backflow=true 计 backflow：阈值 `BACKFLOW_GATE` Host.kt:59；判定 Host.kt:202（`overhang < BACKFLOW_GATE`）；快照置位 Host.kt:247。
- ⑤ 同出檐同转角幂等计 idempotent：分支 Host.kt:130、169。
- ⑥ 四态 Ready / Degraded（clamped/backflow）/ Empty（未设出檐）/ Failed：`refreshStage()` Host.kt:219-224；Stage 枚举 Model.kt:70。
- 模型锚点：`VergeSpec` Model.kt:16；`VergeState` Model.kt:28；`ShelfvergeEvent` Model.kt:35（`SetOverhang` :38、`SetCorners` :41、`Reset` data object :44）；`ShelfvergeMark` Model.kt:48。
- 统计锚点：`snapshot()` Stats.kt:25；`companion object { val Empty }` Stats.kt:37。

### 包 B inkcudbear（Host：`core/src/main/java/io/legado/app/core/host/inkcudbear/InkcudbearHost.kt`）

- ① extractRatio 钳到 [0, 1]，越界计 clamped：常量 `EXTRACT_MIN/EXTRACT_MAX` Host.kt:29、32；钳制 Host.kt:125。
- ② alkaliRatio 钳到 [0, 0.4]，越界计 clamped：常量 `ALKALI_MIN/ALKALI_MAX` Host.kt:38、41；钳制 Host.kt:169。
- ③ saturation = min(1, 浸取×0.7 + 碱液/0.4×0.3)，钳到 [0,1]：Host.kt:199-203 `recompute()`（`raw` :202、饱和度回写 :203）。
- ④ alkaliRatio > 0.3 时 greyed=true 计 greyed：阈值 `GREY_GATE` Host.kt:56；判定 Host.kt:204（`alkali > GREY_GATE`）；快照置位 Host.kt:249。
- ⑤ 同浸取同碱液幂等计 idempotent：分支 Host.kt:127、171。
- ⑥ 四态 Ready / Degraded（clamped/greyed）/ Empty（未设浸取）/ Failed：`refreshStage()` Host.kt:221-226；Stage 枚举 Model.kt:70。
- 模型锚点：`CudbearSpec` Model.kt:16；`CudbearState` Model.kt:28；`InkcudbearEvent` Model.kt:35（`SetExtract` :38、`SetAlkali` :41、`Reset` data object :44）；`InkcudbearMark` Model.kt:48。
- 统计锚点：`snapshot()` Stats.kt:25；`Empty` Stats.kt:37。

### 包 C readingvestibulum（Host：`core/src/main/java/io/legado/app/core/host/readingvestibulum/ReadingvestibulumHost.kt`）

- ① doorWidthMm 钳到 [600, 3600]，越界计 clamped：常量 `DOOR_MIN/DOOR_MAX` Host.kt:27、30；钳制 Host.kt:136。
- ② screenCount 钳到 [0, 3]，越界计 clamped：常量 `SCREEN_MIN/SCREEN_MAX` Host.kt:39、42；钳制 Host.kt:178。
- ③ buffer = min(1, 门洞/3600×0.4 + 影壁/3×0.6)，钳到 [0,1]：Host.kt:202-206 `recomputeBuffer()`（`rawBuffer` :205、缓冲回写 :206）。
- ④ screenCount == 0 时 draft=true 计 draft：阈值 `DRAFT_GATE` Host.kt:57；判定 Host.kt:141、182（`screens == DRAFT_GATE`）；快照置位 Host.kt:253。
- ⑤ 同门同窗影幂等计 idempotent：原始值留档 Host.kt:103、106；分支 Host.kt:128、170。
- ⑥ 四态 Ready / Degraded（clamped/draft）/ Empty（未设门洞）/ Failed：`refreshStage()` Host.kt:225-230；Stage 枚举 Model.kt:70。
- 模型锚点：`VestibulumSpec` Model.kt:16；`VestibulumState` Model.kt:28；`ReadingvestibulumEvent` Model.kt:35（`SetDoor` :38、`SetScreens` :41、`Reset` data object :44）；`ReadingvestibulumMark` Model.kt:48。
- 统计锚点：`snapshot()` Stats.kt:22；`Empty` Stats.kt:33。

### 口径补充

- 钳制计数只在成功路径记一次；A/B 两包含一个 Float 字段，NaN / 无穷大直接进 Failed（`fail()` A Host.kt:236、B Host.kt:238），不计 clamped；空态下第二字段动作被拒（`reject()` A Host.kt:230、B Host.kt:232、C Host.kt:236），不计成功。
- 坏标记（backflow/greyed/draft）计数口径 = 处于该坏标记态的成功事件；同态二次成功事件按 exhibit 口径再计一次（与仓内 inksapgreen / readingcubiculum 同口径）。
- C 包两字段恒为 Int，`fail()` / `INVALID` / `Failed` 为对齐三包四态契约的预留收口，当前公共事件不可达（KDoc 已注明）。
- Stats 为 data class，未手写 `copy/equals/hashCode/toString`；伴生对象只放 `val Empty`，无嵌套类。
- 测试 import 的 Host 类名与 main 的 `class ShelfvergeHost` / `class InkcudbearHost` / `class ReadingvestibulumHost` 逐字一致；`Reset` 以 `XxxEvent.Reset`（不带括号）引用。

## §3 查重五层（命令原文 + 输出）

1. 目录层：`find core app -type d | grep -iE 'shelfverge|inkcudbear|readingvestibulum'`

```
core/src/main/java/io/legado/app/core/host/inkcudbear
core/src/main/java/io/legado/app/core/host/readingvestibulum
core/src/main/java/io/legado/app/core/host/shelfverge
core/src/test/java/io/legado/app/core/host/inkcudbear
core/src/test/java/io/legado/app/core/host/readingvestibulum
core/src/test/java/io/legado/app/core/host/shelfverge
```

均为本单新建 main/test 目录，无同名既有目录。

2. 类名层：`grep -rn 'class ShelfvergeHost\|class InkcudbearHost\|class ReadingvestibulumHost\|class VergeSpec\|class CudbearSpec\|class VestibulumSpec' core/src app/src`

```
core/src/main/java/io/legado/app/core/host/inkcudbear/InkcudbearHost.kt:25:class InkcudbearHost {
core/src/main/java/io/legado/app/core/host/inkcudbear/InkcudbearModel.kt:16:data class CudbearSpec(
core/src/main/java/io/legado/app/core/host/readingverge/ReadingvergeModel.kt:14:data class VergeSpec(
core/src/main/java/io/legado/app/core/host/readingvestibulum/ReadingvestibulumHost.kt:23:class ReadingvestibulumHost {
core/src/main/java/io/legado/app/core/host/readingvestibulum/ReadingvestibulumModel.kt:16:data class VestibulumSpec(
core/src/main/java/io/legado/app/core/host/shelfverge/ShelfvergeHost.kt:25:class ShelfvergeHost {
core/src/main/java/io/legado/app/core/host/shelfverge/ShelfvergeModel.kt:16:data class VergeSpec(
core/src/test/java/io/legado/app/core/host/inkcudbear/InkcudbearHostTest.kt:16:class InkcudbearHostTest {
core/src/test/java/io/legado/app/core/host/readingvestibulum/ReadingvestibulumHostTest.kt:16:class ReadingvestibulumHostTest {
core/src/test/java/io/legado/app/core/host/shelfverge/ShelfvergeHostTest.kt:16:class ShelfvergeHostTest {
```

命中除既有 `readingverge.VergeSpec`（不同 FQN、不同字段，详见 §8 第 1 条）外，全部落在本单 12 文件内。

3. 公开符号层：`grep -rn 'ShelfvergeHost\|InkcudbearHost\|ReadingvestibulumHost\|VergeSpec\|VergeState\|CudbearSpec\|CudbearState\|VestibulumSpec\|VestibulumState\|ShelfvergeEvent\|InkcudbearEvent\|ReadingvestibulumEvent\|ShelfvergeMark\|InkcudbearMark\|ReadingvestibulumMark\|ShelfvergeStage\|InkcudbearStage\|ReadingvestibulumStage\|ShelfvergeStats\|InkcudbearStats\|ReadingvestibulumStats' core/src app/src | grep -v 'host/shelfverge/\|host/inkcudbear/\|host/readingvestibulum/'`

```
core/src/main/java/io/legado/app/core/host/readingverge/ReadingvergeHost.kt:7:import io.legado.app.core.host.readingverge.VergeSpec
core/src/main/java/io/legado/app/core/host/readingverge/ReadingvergeHost.kt:8:import io.legado.app.core.host.readingverge.VergeState
core/src/main/java/io/legado/app/core/host/readingverge/ReadingvergeHost.kt:43:    var state: VergeState = VergeState(
core/src/main/java/io/legado/app/core/host/readingverge/ReadingvergeHost.kt:44:        spec = VergeSpec(noteCount = 0, pageHeightDp = 0f),
core/src/main/java/io/legado/app/core/host/readingverge/ReadingvergeHost.kt:82:    fun dispatch(event: ReadingvergeEvent): VergeState {
core/src/main/java/io/legado/app/core/host/readingverge/ReadingvergeHost.kt:91:    private fun onDataReady(count: Int): VergeState {
core/src/main/java/io/legado/app/core/host/readingverge/ReadingvergeHost.kt:119:    private fun onSetPageHeight(h: Float): VergeState {
core/src/main/java/io/legado/app/core/host/readingverge/ReadingvergeHost.kt:153:    private fun onReset(): VergeState {
core/src/main/java/io/legado/app/core/host/readingverge/ReadingvergeHost.kt:176:    private fun reject(): VergeState {
core/src/main/java/io/legado/app/core/host/readingverge/ReadingvergeHost.kt:188:    private fun publish(): VergeState {
core/src/main/java/io/legado/app/core/host/readingverge/ReadingvergeHost.kt:189:        state = VergeState(
core/src/main/java/io/legado/app/core/host/readingverge/ReadingvergeHost.kt:190:            spec = VergeSpec(noteCount = noteCount, pageHeightDp = pageHeightDp),
core/src/main/java/io/legado/app/core/host/readingverge/ReadingvergeModel.kt:14:data class VergeSpec(
core/src/main/java/io/legado/app/core/host/readingverge/ReadingvergeModel.kt:26:data class VergeState(
core/src/main/java/io/legado/app/core/host/readingverge/ReadingvergeModel.kt:27:    val spec: VergeSpec,
```

本三包目录外的命中全部属于既有 `readingverge` 包自身的 `VergeSpec/VergeState`（FQN 前缀 `...readingverge.`），未引用本单新符号；本单公开符号在三包之外 0 引用。

4. HEAD 跟踪层：`git ls-tree -r --name-only HEAD | grep -iE 'host/shelfverge|host/inkcudbear|host/readingvestibulum|Shelfverge|Inkcudbear|Readingvestibulum'`

```
（0 行，rc=1）
```

5. green 分支层：`git ls-tree -r --name-only origin/green | grep -iE 'host/shelfverge|host/inkcudbear|host/readingvestibulum|Shelfverge|Inkcudbear|Readingvestibulum'`

```
（0 行，rc=1）
```

## §4 四闸末行原文

1. `python3 data_scripts/kotlin-syntax-lint.py <12 文件>`

```
LINT_RC=124（满槽并发全仓声明表超时，前科复现）
```

取证说明：全量 lint 前台首次跑即撞 `timeout 100` 返回 rc=124（脚本内部全仓 glob / 建声明表慢）；按派单提示改逐文件驱动 S1/S2/S4 三个纯函数复核（`/tmp/w528_lint.py` 调 `check_balance` / `check_cond_trailing_comma` / `check_template_glued_cjk`），12 文件括号配平、无条件尾逗号、无 `$ident` 粘连汉字：

```
KOTLIN-LINT-S1S2S4: PASS（12 个文件，0 条硬错）
LINT_RC=0
```

未谎报全量 PASS：S3 内联十六进制 / S5 内部 import / 符号来源等依赖全仓声明表的分支本轮未覆盖，留云端 CI。另补跑 `check-float-double-mix.py`：该脚本只扫 `app/src/main/java/.../contract/*.kt`，本三包在 core 且非 contract 目录，不在其扫描范围，输出空判。

2. `python3 data_scripts/check-core-purity.py`

```
✓ core 纯净：3877 个 .kt 无平台/androidx 与 ui 反向依赖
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

12 件全部 IN-BAND（Host 物理 251-257；Model 物理 75；Stats 物理 35-39；Test 物理 168-179）。

## §5 二阶三阶影响、反例边界与认知成本

### 二阶三阶影响

- 降级锁存粘性：clamped / backflow / greyed / draft 一旦发生，`degraded` 置位后保持，须 `Reset` 才清；后续参数回到良好区间，阶段仍为 Degraded。这与仓内既有 host 三包同一模型，避免各包阶段语义分叉。二阶影响：上层若把 Degraded 当「当前仍坏」展示，会看到恢复后仍挂降级标；接线单需以 Reset 或显式恢复事件清锁存。
- 幂等比对用钳制后归一值：重交一个被钳回的原始值（如越界下限两次），优先记 clamped 而不是 idempotent；避免「钳制后相等」被误读成无操作。三阶影响：统计口径里 clamped 与 idempotent 互斥，观测打点不可相加解读为两类独立事件。
- 非有限输入进 Failed 后不再接收动作（仅 A/B 包可达）：NaN / 无穷大直接 `fail()`，后续事件一律 REJECTED；防止脏浮点参与归一计算产出 NaN 过渡污染快照。二阶影响：Failed 是终态，只能靠 Reset 回到 Empty，接线侧需提供复位入口。
- 空态闸门：第一字段（出檐 / 浸取 / 门洞）未设时，第二字段动作被拒并保持 Empty；防止半套参数算出无意义归一值。
- 坏标记同态二次计数：坏标记由各自闸门字段派生，但另一个字段的成功事件若仍处于坏标记态，按 exhibit 口径再计一次；三阶影响是观测曲线里坏标记计数会随无关字段改动轻微抬升，接线侧不要把它解读成「坏状态复发次数」。

### 反例边界（≥3）

1. 阈值严格不等：倒流 `出檐 < 40f`、发灰 `碱液 > 0.3f`，贴边值（40 / 0.3）不判坏；穿堂风 `影壁数 == 0` 是等值判定，影壁数 1 不判 draft。测试分别锁定 A `40→不 backflow`、B `0.3→不 greyed`、C `1 壁→不 draft`；若未来把比较改成 `≤` / `≥` / 不等号翻转，这三条边界用例翻转。
2. 上下限钳制 inclusive：低于下限钳到下限、高于上限钳到上限，贴边值不计 clamped；越界与贴边是两类不同路径。区间：A 出檐 [10,300] / 转角 [0,8]，B 浸取 [0,1] / 碱液 [0,0.4]，C 门洞 [600,3600] / 影壁 [0,3]。
3. 空态先设第二字段：未设第一字段时发第二字段事件，快照保持 Empty、计 rejected，不写默认规格之外的值（A SetCorners、B SetAlkali、C SetScreens 各一条用例锁定）。
4. Failed 后事件（仅 A/B）：进入 Failed 后再发任何 Set 事件均 REJECTED，`reason` 保留首个非有限输入的描述；C 无此路径，预留未测。
5. Reset 保留累计统计：复位回 Empty，但 `eventTotal` 等计数不清零；空统计 `Empty` 全零，避免 0 被误读成跑过一趟无收口。
6. 浮点等值：同参幂等用归一值 `==` 比对；归一后的收口 / 饱和 / 缓冲只在测试里以 1e-4f 容差断言，不做严格等值。

### 认知成本

- 三包结构同构：Spec / State / Event(sealed) / Mark / Stage / Host / Stats 七件套，新接手者读懂一包即可类推另两包；Host 内迁移顺序统一为「事件总数 → Failed/空态拒入 → 有限值校验（仅浮点包）→ 钳制 → 幂等比对 → 分支计数 → 刷新阶段 → 发布快照」。
- 命名前缀不同形：目录前缀为 `shelfverge / inkcudbear / readingvestibulum`，包内领域前缀为 `Verge / Cudbear / Vestibulum`（Host/Stats/Event 用目录前缀，Spec/State/Mark/Stage 用领域前缀）；对照见 §2 锚点表，跨包引用时需按表核对，避免望文生义拼错符号名。
- 统计字段按包取子集：A `backflowCount`、B `greyedCount`、C `draftCount`，其余 eventTotal / rejectedCount / clampedCount / idempotentCount / successCount 三包同名同义（C 无 failedCount）。

## §6 未验证项

- 编译与单测执行留云端 CI：沙箱禁本地编译（gradlew / gradle / javac / kotlinc 一次未跑），类型解析、可空性、JUnit 运行期红绿与 46 条断言期望值待测试轮验。
- 静态闸覆盖不到：真类型推断、重载绑定、sealed `when` 穷尽性、泛型约束，只有云端 clean 编译 + `testAppDebugUnitTest` 能判。
- 接线另单：本层尚无 app/main 生产调用方；orphan 默认根不覆盖 core 目录，接线后回扫静态引用。

## §7 交接

1. 三包 Host 尚未接线；后续视觉层 / 装配单接入时分别订阅 `ShelfvergeHost` / `InkcudbearHost` / `ReadingvestibulumHost`，事件入口统一为 `dispatch(event)`，只读消费 `state` / `stage` / `lastMark` / `stats`。
2. 统计口径与观测打点对齐 §2 末段；`snapshot()` 键名稳定，勿在接线侧改名。
3. 本单未碰避让清单与工作区既有未提交改动；三包之间无 import，后续若需共享规则应下沉公共件，不得反向依赖其他 host 子包。
4. C 的 Failed 预留分支见 §8 第 2 条，激活前先裁输入类型。

## §8 新发现问题

- 既有 `readingverge` 包已占用领域短名 `VergeSpec/VergeState`（字段 `noteCount/pageHeightDp`），本单 `shelfverge.VergeSpec/VergeState` 与之跨包同名、FQN 不同；当前互不 import 无冲突，但若后续同一文件同时引用两包短名，须显式 FQN 消歧。｜处置：已处置（§3 第 2/3 层已标明归属；本单测试与 main 同包，不引入对方短名）。
- C `fail()` / `INVALID` / `Failed` 为预留收口，当前无公共输入可达：字段恒为 Int，不存在 NaN / 无穷大入口。｜处置：已处置（Model/Host KDoc 注明预留；与仓内 readingcubiculum 同一做法；后续若接入浮点事件再补有限值校验）。
- lint 脚本全仓建声明表在满槽并发下前台易超时（rc=124 前科本轮复现）：本轮逐文件 S1/S2/S4 纯函数复核返回 PASS，未撞超时；S3/S5 等依赖全仓声明表的分支本轮未覆盖。｜处置：已入队（后续可考虑声明表落盘缓存，避免每次进程重建）。
- 三包含义阈值分散在各 Host 私有伴生常量（40 / 0.3 / 0），无集中阈值表；后续若要调参需逐包改常量。｜处置：已入队（达到三包以上同构件后再抽公共阈值件，避免过早抽象）。
- 目录前缀与领域前缀不同形（`readingvestibulum` vs `Vestibulum`），跨包拼接符号名有拼错风险。｜处置：已处置（§2 锚点表 + §5 认知成本段已写明对照；后续新包沿用同一约定并在派单里注明）。
- A/B 两包字段含 Float、C 全为 Int，有限值校验只落在 A/B 的两个 setter；三包 Host 代码结构同构但入口类型不一致，接线时勿把 A/B 的 NaN 分支套到 C。｜处置：已处置（§5 二阶末条 + §2 口径补充已注明；C 预留分支待裁）。
- `check-float-double-mix.py` 只扫 `app/.../contract/*.kt`，core 契约层三包不在其守卫范围；Float/Double 混算本轮靠人工逐条核对常量 `f` 后缀与 §4 S1/S2/S4 兜底。｜处置：已入队（后续可评估把守卫根扩到 core/host，或在编译闸补一条混算规则）。

域: core/host/{shelfverge,inkcudbear,readingvestibulum}
未验证: 编译+单测，待 green-next
state: 待验
RECEIPT: W528 | 新建 12 | 测试 46 条 | 判废 0 | 对照组 0
