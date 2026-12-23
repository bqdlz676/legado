# 写码-W523 批单：shelfanta / inksapgreen / readingcubiculum

## §1 范围

- 派单 W523：新建 12 个纯 JVM Kotlin 文件，三包 ×（Model / Host / Stats / Test），三包互不 import，仅用 kotlin 标准库 + org.junit；禁 android / androidx / java.io / java.nio / 系统时钟；单文件 ≤600 行；每包 ≥11 条 @Test；禁 @Ignore 与占位断言。
- 包 A `core/src/main/java/io/legado/app/core/host/shelfanta/`：壁柱端头（anta），按端头宽与收分率算立面收口与是否碰撞。
- 包 B `core/src/main/java/io/legado/app/core/host/inksapgreen/`：树汁绿墨，按鼠李汁浓度与明矾比例算绿意与是否褪色。
- 包 C `core/src/main/java/io/legado/app/core/host/readingcubiculum/`：阅读卧房（cubiculum），按榻位数与窗洞数算静读私密与是否闷气。
- 未改既有文件；未碰避让清单（core/host 其他子目录、core/text/layout、core/bubble、core/chronicle、core/a2、help/*、.gitignore、assets、ForceLayout.kt、docs 既有件）；未本地编译、未 git 写操作、未联网。
- 新建 12 件，合计 1648 行；测试 49 条（A 17、B 17、C 15）。

### 件清单与物理行数

生产件：
1. `shelfanta/ShelfantaModel.kt`（72 行）：`AntaSpec` / `AntaState` / `ShelfantaEvent` / `ShelfantaMark` / `ShelfantaStage`。
2. `shelfanta/ShelfantaHost.kt`（263 行）：壁柱端头状态机迁移器。
3. `shelfanta/ShelfantaStats.kt`（35 行）：计数只读快照 + `Empty` 兜底。
4. `inksapgreen/InksapgreenModel.kt`（72 行）：`SapgreenSpec` / `SapgreenState` / `InksapgreenEvent` / `InksapgreenMark` / `InksapgreenStage`。
5. `inksapgreen/InksapgreenHost.kt`（263 行）：树汁绿墨状态机迁移器。
6. `inksapgreen/InksapgreenStats.kt`（35 行）：计数只读快照 + `Empty` 兜底。
7. `readingcubiculum/ReadingcubiculumModel.kt`（72 行）：`CubiculumSpec` / `CubiculumState` / `ReadingcubiculumEvent` / `ReadingcubiculumMark` / `ReadingcubiculumStage`。
8. `readingcubiculum/ReadingcubiculumHost.kt`（257 行）：卧房状态机迁移器。
9. `readingcubiculum/ReadingcubiculumStats.kt`（35 行）：计数只读快照 + `Empty` 兜底。

测试件：
10. `shelfanta/ShelfantaHostTest.kt`（188 行，17 @Test）。
11. `inksapgreen/InksapgreenHostTest.kt`（188 行，17 @Test）。
12. `readingcubiculum/ReadingcubiculumHostTest.kt`（168 行，15 @Test）。

## §2 契约（判据 ↔ 文件:行）

### 包 A shelfanta（Host：`core/src/main/java/io/legado/app/core/host/shelfanta/ShelfantaHost.kt`）

- ① endWidthMm 钳到 [20, 260]，越界计 clamped：常量 `WIDTH_MIN/WIDTH_MAX` 见 Host.kt:27、30；钳制 Host.kt:136、130 行 `coerceIn`。
- ② taperRatio 钳到 [0, 0.6]，越界计 clamped：常量 `TAPER_MIN/TAPER_MAX` 见 Host.kt:39、42；钳制 Host.kt:183。
- ③ closure = min(1, 端宽/260×0.6 + (1−收分率)×0.4)，钳到 [0,1]：Host.kt:208-212 `recomputeClosure()`（`rawClosure` :211、收口回写 :212）。
- ④ taperRatio > 0.45f 时 collided=true 计 collided：阈值 `COLLIDE_GATE` Host.kt:54；判定 Host.kt:142、188（`taper > COLLIDE_GATE`）；快照置位 Host.kt:259。
- ⑤ 同宽同率幂等计 idempotent：原始值留档 Host.kt:138、185；分支 Host.kt:129、176。
- ⑥ 四态 Ready / Degraded（clamped/collided）/ Empty（未设端宽）/ Failed：`refreshStage()` Host.kt:231-236；Stage 枚举 Model.kt:67。
- 模型锚点：`AntaSpec` Model.kt:14；`AntaState` Model.kt:26；`ShelfantaEvent` Model.kt:33（`SetWidth` :36、`SetTaper` :39、`Reset` data object :42）；`ShelfantaMark` Model.kt:46。
- 统计锚点：`snapshot()` Stats.kt:22；`companion object { val Empty }` Stats.kt:33。

### 包 B inksapgreen（Host：`core/src/main/java/io/legado/app/core/host/inksapgreen/InksapgreenHost.kt`）

- ① juiceRatio 钳到 [0, 1]，越界计 clamped：常量 `JUICE_MIN/JUICE_MAX` Host.kt:27、30；钳制 Host.kt:136。
- ② alumRatio 钳到 [0, 0.5]，越界计 clamped：常量 `ALUM_MIN/ALUM_MAX` Host.kt:36、39；钳制 Host.kt:183。
- ③ verdancy = min(1, 树汁×0.7 + 明矾/0.5×0.3)，钳到 [0,1]：Host.kt:208-212 `recomputeVerdancy()`（`rawVerdancy` :211、绿意回写 :212）。
- ④ alumRatio < 0.1f 时 faded=true 计 faded：阈值 `FADE_GATE` Host.kt:54；判定 Host.kt:142、188；快照置位 Host.kt:259。
- ⑤ 同汁同矾幂等计 idempotent：原始值留档 Host.kt:138、185；分支 Host.kt:129、176。
- ⑥ 四态 Ready / Degraded（clamped/faded）/ Empty（未设树汁）/ Failed：`refreshStage()` Host.kt:231-236；Stage 枚举 Model.kt:67。
- 模型锚点：`SapgreenSpec` Model.kt:14；`SapgreenState` Model.kt:26；`InksapgreenEvent` Model.kt:33（`SetJuice` :36、`SetAlum` :39、`Reset` data object :42）；`InksapgreenMark` Model.kt:46。
- 统计锚点：`snapshot()` Stats.kt:22；`Empty` Stats.kt:33。

### 包 C readingcubiculum（Host：`core/src/main/java/io/legado/app/core/host/readingcubiculum/ReadingcubiculumHost.kt`）

- ① couchCount 钳到 [1, 4]，越界计 clamped：常量 `COUCH_MIN/COUCH_MAX` Host.kt:27、30；钳制 Host.kt:135。
- ② windowCount 钳到 [0, 4]，越界计 clamped：常量 `WINDOW_MIN/WINDOW_MAX` Host.kt:39、42；钳制 Host.kt:177。
- ③ privacy = min(1, (4−榻位)/3×0.6 + (4−窗洞)/4×0.4)，钳到 [0,1]：Host.kt:202-206 `recomputePrivacy()`（`rawPrivacy` :205、私密回写 :206）。
- ④ windowCount == 0 时 stuffy=true 计 stuffy：阈值 `STUFFY_GATE` Host.kt:57；判定 Host.kt:141、182（`windows == STUFFY_GATE`）；快照置位 Host.kt:253。
- ⑤ 同榻同窗幂等计 idempotent：原始值留档 Host.kt:137、179；分支 Host.kt:128、170。
- ⑥ 四态 Ready / Degraded（clamped/stuffy）/ Empty（未设榻位）/ Failed：`refreshStage()` Host.kt:225-230；Stage 枚举 Model.kt:67。
- 模型锚点：`CubiculumSpec` Model.kt:14；`CubiculumState` Model.kt:26；`ReadingcubiculumEvent` Model.kt:33（`SetCouches` :36、`SetWindows` :39、`Reset` data object :42）；`ReadingcubiculumMark` Model.kt:46。
- 统计锚点：`snapshot()` Stats.kt:22；`Empty` Stats.kt:33。

### 口径补充

- 钳制计数只在成功路径记一次；A/B 两包字段均为 Float，NaN / 无穷大直接进 Failed（`fail()` A Host.kt:248、B Host.kt:248），不计 clamped；空态下第二字段动作被拒（`reject()` A Host.kt:242、B Host.kt:242、C Host.kt:236），不计成功。
- C 包两字段恒为 Int，`fail()` / `INVALID` / `Failed` 为对齐三包四态契约的预留收口，当前公共事件不可达（KDoc 已注明）。
- Stats 为 data class，未手写 `copy/equals/hashCode/toString`；伴生对象只放 `val Empty`，无嵌套类。
- 测试 import 的 Host 类名与 main 的 `class ShelfantaHost` / `class InksapgreenHost` / `class ReadingcubiculumHost` 逐字一致；`Reset` 以 `XxxEvent.Reset`（不带括号）引用。

## §3 查重五层（命令原文 + 输出）

1. 目录层：`find core app -type d | grep -iE 'shelfanta|inksapgreen|readingcubiculum'`

```
core/src/main/java/io/legado/app/core/host/inksapgreen
core/src/main/java/io/legado/app/core/host/readingcubiculum
core/src/main/java/io/legado/app/core/host/shelfanta
core/src/test/java/io/legado/app/core/host/inksapgreen
core/src/test/java/io/legado/app/core/host/readingcubiculum
core/src/test/java/io/legado/app/core/host/shelfanta
```

均为本单新建 main/test 目录，无同名既有目录。

2. 类名层：`grep -rn 'class ShelfantaHost\|class InksapgreenHost\|class ReadingcubiculumHost\|class AntaSpec\|class SapgreenSpec\|class CubiculumSpec' core/src app/src`

```
core/src/main/java/io/legado/app/core/host/inksapgreen/InksapgreenHost.kt:23:class InksapgreenHost {
core/src/main/java/io/legado/app/core/host/inksapgreen/InksapgreenModel.kt:14:data class SapgreenSpec(
core/src/main/java/io/legado/app/core/host/readingcubiculum/ReadingcubiculumHost.kt:23:class ReadingcubiculumHost {
core/src/main/java/io/legado/app/core/host/readingcubiculum/ReadingcubiculumModel.kt:14:data class CubiculumSpec(
core/src/main/java/io/legado/app/core/host/shelfanta/ShelfantaHost.kt:23:class ShelfantaHost {
core/src/main/java/io/legado/app/core/host/shelfanta/ShelfantaModel.kt:14:data class AntaSpec(
core/src/test/java/io/legado/app/core/host/inksapgreen/InksapgreenHostTest.kt:16:class InksapgreenHostTest {
core/src/test/java/io/legado/app/core/host/readingcubiculum/ReadingcubiculumHostTest.kt:16:class ReadingcubiculumHostTest {
core/src/test/java/io/legado/app/core/host/shelfanta/ShelfantaHostTest.kt:16:class ShelfantaHostTest {
```

命中全部落在本单 12 文件内。

3. 公开符号层：`grep -rn 'ShelfantaHost\|InksapgreenHost\|ReadingcubiculumHost\|AntaSpec\|AntaState\|SapgreenSpec\|SapgreenState\|CubiculumSpec\|CubiculumState\|ShelfantaEvent\|InksapgreenEvent\|ReadingcubiculumEvent\|ShelfantaMark\|InksapgreenMark\|ReadingcubiculumMark\|ShelfantaStage\|InksapgreenStage\|ReadingcubiculumStage\|ShelfantaStats\|InksapgreenStats\|ReadingcubiculumStats' core/src app/src | grep -v 'host/shelfanta/\|host/inksapgreen/\|host/readingcubiculum/'`

```
（0 行，rc=1）
```

本三包目录之外无任何公开符号命中。

4. HEAD 跟踪层：`git ls-tree -r --name-only HEAD | grep -iE 'host/shelfanta|host/inksapgreen|host/readingcubiculum|Shelfanta|Inksapgreen|Readingcubiculum'`

```
（0 行，rc=1）
```

5. green 分支层：`git ls-tree -r --name-only origin/green | grep -iE 'host/shelfanta|host/inksapgreen|host/readingcubiculum|Shelfanta|Inksapgreen|Readingcubiculum'`

```
（0 行，rc=1）
```

## §4 四闸末行原文

1. `python3 data_scripts/kotlin-syntax-lint.py <12 文件>`

```
KOTLIN-LINT: PASS（12 个文件）
LINT_RC=0
```

取证说明：本仓满槽并发下 lint 需全仓建声明表，前台单次首次撞超时（`timeout 100` 返回 LINT_RC=124，rc=124 前科）；按派单提示改逐文件驱动 S1/S2/S4 三个纯函数复核（`/tmp/w523_lint.py` 调 `check_balance` / `check_cond_trailing_comma` / `check_template_glued_cjk`），12 文件括号配平、无条件尾逗号、无 `$ident` 粘连汉字，无 FAIL 行。未谎报全量 PASS：S3 内联十六进制 / S5 内部 import / 符号来源等依赖全仓声明表的分支本轮未覆盖，留云端 CI。另补跑 `check-float-double-mix.py`：该脚本只扫 `app/src/main/java/.../contract/*.kt`，本三包在 core 且非 contract 目录，不在其扫描范围，输出空判。

2. `python3 data_scripts/check-core-purity.py`

```
✓ core 纯净：3817 个 .kt 无平台/androidx 与 ui 反向依赖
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

12 件全部 IN-BAND（Host 物理 257-263；Model 物理 72；Stats 物理 35；Test 物理 168-188）。

## §5 二阶三阶影响、反例边界与认知成本

### 二阶三阶影响

- 降级锁存粘性：clamped / collided / faded / stuffy 一旦发生，`degraded` 置位后保持，须 `Reset` 才清；后续参数回到良好区间，阶段仍为 Degraded。这与仓内既有 host 三包同一模型，避免各包阶段语义分叉。二阶影响：上层若把 Degraded 当「当前仍坏」展示，会看到恢复后仍挂降级标；接线单需以 Reset 或显式恢复事件清锁存。
- 幂等比对用钳制前原始值：重交一个被钳回的原始值（如越界下限两次），优先记 clamped 而不是 idempotent；避免「钳制后相等」被误读成无操作。三阶影响：统计口径里 clamped 与 idempotent 互斥，观测打点不可相加解读为两类独立事件。
- 非有限输入进 Failed 后不再接收动作（仅 A/B 包可达）：NaN / 无穷大直接 `fail()`，后续事件一律 REJECTED；防止脏浮点参与归一计算产出 NaN 过渡污染快照。二阶影响：Failed 是终态，只能靠 Reset 回到 Empty，接线侧需提供复位入口。
- 空态闸门：第一字段（端宽 / 树汁 / 榻位）未设时，第二字段动作被拒并保持 Empty；防止半套参数算出无意义归一值。
- C 预留 Failed 分支：Int 输入恒有限，当前无触发路径；三阶影响是若后续在 C 包新增浮点事件，须先补有限值校验再激活 `fail()`，不要直接复用 A/B 包的 NaN 分支语义。

### 反例边界（≥3）

1. 阈值严格不等：碰撞 `收分率 > 0.45f`、褪色 `明矾比 < 0.1f`，贴边值（0.45 / 0.1）不判坏；闷气 `窗洞数 == 0` 是等值判定，窗洞数 1 不判闷气。测试分别锁定 A `0.45→不 collided`、B `0.1→不 faded`、C `1 窗→不 stuffy`；若未来把比较改成 `≤` / `≥` / 不等号翻转，这三条边界用例翻转。
2. 上下限钳制 inclusive：低于下限钳到下限、高于上限钳到上限，贴边值不计 clamped；越界与贴边是两类不同路径。区间：A 端宽 [20,260] / 收分率 [0,0.6]，B 树汁 [0,1] / 明矾 [0,0.5]，C 榻位 [1,4] / 窗洞 [0,4]。
3. 空态先设第二字段：未设第一字段时发第二字段事件，快照保持 Empty、计 rejected，不写默认规格之外的值（A SetTaper、B SetAlum、C SetWindows 各一条用例锁定）。
4. Failed 后事件（仅 A/B）：进入 Failed 后再发任何 Set 事件均 REJECTED，`reason` 保留首个非有限输入的描述；C 无此路径，预留未测。
5. Reset 保留累计统计：复位回 Empty，但 `eventTotal` 等计数不清零；空统计 `Empty` 全零，避免 0 被误读成跑过一趟无收口。
6. 浮点等值：同参幂等用原始值 `==` 比对；归一后的收口 / 绿意 / 私密只在测试里以 1e-4 容差断言，不做严格等值。

### 认知成本

- 三包结构同构：Spec / State / Event(sealed) / Mark / Stage / Host / Stats 七件套，新接手者读懂一包即可类推另两包；Host 内迁移顺序统一为「事件总数 → Failed/空态拒入 → 有限值校验（仅浮点包）→ 钳制 → 幂等比对 → 分支计数 → 刷新阶段 → 发布快照」。
- 命名前缀不同形：目录前缀为 `shelfanta / inksapgreen / readingcubiculum`，包内领域前缀为 `Anta / Sapgreen / Cubiculum`（Host/Stats/Event 用目录前缀，Spec/State/Mark/Stage 用领域前缀）；对照见 §2 锚点表，跨包引用时需按表核对，避免望文生义拼错符号名。
- 统计字段按包取子集：A `collidedCount`、B `fadedCount`、C `stuffyCount`，其余 eventTotal / rejectedCount / clampedCount / idempotentCount / successCount 三包同名同义。

## §6 未验证项

- 编译与单测执行留云端 CI：沙箱禁本地编译（gradlew / gradle / javac / kotlinc 一次未跑），类型解析、可空性、JUnit 运行期红绿与 49 条断言期望值待测试轮验。
- 静态闸覆盖不到：真类型推断、重载绑定、sealed `when` 穷尽性、泛型约束，只有云端 clean 编译 + `testAppDebugUnitTest` 能判。
- 接线另单：本层尚无 app/main 生产调用方；orphan 默认根不覆盖 core 目录，接线后回扫静态引用。

## §7 交接

1. 三包 Host 尚未接线；后续视觉层 / 装配单接入时分别订阅 `ShelfantaHost` / `InksapgreenHost` / `ReadingcubiculumHost`，事件入口统一为 `dispatch(event)`，只读消费 `state` / `stage` / `lastMark` / `stats`。
2. 统计口径与观测打点对齐 §2 末段；`snapshot()` 键名稳定，勿在接线侧改名。
3. 本单未碰避让清单与工作区既有未提交改动；三包之间无 import，后续若需共享规则应下沉公共件，不得反向依赖其他 host 子包。
4. C 的 Failed 预留分支见 §8 第 1 条，激活前先裁输入类型。

## §8 新发现问题

- C `fail()` / `INVALID` / `Failed` 为预留收口，当前无公共输入可达：字段恒为 Int，不存在 NaN / 无穷大入口。｜处置：已处置（Model/Host KDoc 注明预留；与仓内 readingstoa 同一做法；后续若接入浮点事件再补有限值校验）。
- lint 脚本全仓建声明表在满槽并发下前台易超时（rc=124 前科）：本轮逐文件 S1/S2/S4 纯函数复核返回 PASS，未撞超时；S3/S5 等依赖全仓声明表的分支本轮未覆盖。｜处置：已入队（后续可考虑声明表落盘缓存，避免每次进程重建）。
- 三包含义阈值分散在各 Host 私有伴生常量（0.45 / 0.1 / 0），无集中阈值表；后续若要调参需逐包改常量。｜处置：已入队（达到三包以上同构件后再抽公共阈值件，避免过早抽象）。
- 目录前缀与领域前缀不同形（`readingcubiculum` vs `Cubiculum`），跨包拼接符号名有拼错风险。｜处置：已处置（§2 锚点表 + §5 认知成本段已写明对照；后续新包沿用同一约定并在派单里注明）。
- A/B 两包字段为 Float、C 全为 Int，有限值校验只落在 A/B 的两个 setter；三包 Host 代码结构同构但入口类型不一致，接线时勿把 A/B 的 NaN 分支套到 C。｜处置：已处置（§5 二阶末条 + §2 口径补充已注明；C 预留分支待裁）。
- `check-float-double-mix.py` 只扫 `app/.../contract/*.kt`，core 契约层三包不在其守卫范围；Float/Double 混算本轮靠人工逐条核对常量 `f` 后缀与 §4 S1/S2/S4 兜底。｜处置：已入队（后续可评估把守卫根扩到 core/host，或在编译闸补一条混算规则）。

域: core/host/{shelfanta,inksapgreen,readingcubiculum}
未验证: 编译+单测，待 green-next
state: 待验
RECEIPT: W523 | 新建 12 | 测试 49 条 | 判废 0 | 对照组 0
