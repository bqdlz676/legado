# 写码-W524 批单：shelfregula / inknaplesyellow / readingcryptoporticus

## §1 范围

- 派单 W524：新建 12 个纯 JVM Kotlin 文件，三包 ×（Model / Host / Stats / Test），三包互不 import，仅用 kotlin 标准库 + org.junit；禁 android / androidx / java.io / java.nio / 系统时钟；单文件 ≤600 行；每包 ≥11 条 @Test；禁 @Ignore 与占位断言。
- 包 A `core/src/main/java/io/legado/app/core/host/shelfregula/`：规线（regula），按线宽与分格数算层间分隔与是否跑线。
- 包 B `core/src/main/java/io/legado/app/core/host/inknaplesyellow/`：拿浦黄墨，按铅黄纯度与含锡量算暖黄明度与是否发黑。
- 包 C `core/src/main/java/io/legado/app/core/host/readingcryptoporticus/`：阅读地下廊（cryptoporticus），按廊长与天窗数算阴凉静读与是否潮湿。
- 未改既有文件；未碰避让清单（core/host 其他子目录、core/text/layout、core/bubble、core/chronicle、core/a2、help/*、.gitignore、assets、ForceLayout.kt、docs 既有件）；未本地编译、未 git 写操作、未联网。
- 新建 12 件，合计 1627 行；测试 47 条（A 16、B 16、C 15）。

### 件清单与物理行数

生产件：
1. `shelfregula/ShelfregulaModel.kt`（72 行）：`RegulaSpec` / `RegulaState` / `ShelfregulaEvent` / `ShelfregulaMark` / `ShelfregulaStage`。
2. `shelfregula/ShelfregulaHost.kt`（261 行）：规线状态机迁移器。
3. `shelfregula/ShelfregulaStats.kt`（35 行）：计数只读快照 + `Empty` 兜底。
4. `inknaplesyellow/InknaplesyellowModel.kt`（72 行）：`NaplesyellowSpec` / `NaplesyellowState` / `InknaplesyellowEvent` / `InknaplesyellowMark` / `InknaplesyellowStage`。
5. `inknaplesyellow/InknaplesyellowHost.kt`（263 行）：拿浦黄墨状态机迁移器。
6. `inknaplesyellow/InknaplesyellowStats.kt`（35 行）：计数只读快照 + `Empty` 兜底。
7. `readingcryptoporticus/ReadingcryptoporticusModel.kt`（72 行）：`CryptoporticusSpec` / `CryptoporticusState` / `ReadingcryptoporticusEvent` / `ReadingcryptoporticusMark` / `ReadingcryptoporticusStage`。
8. `readingcryptoporticus/ReadingcryptoporticusHost.kt`（257 行）：地下廊状态机迁移器。
9. `readingcryptoporticus/ReadingcryptoporticusStats.kt`（35 行）：计数只读快照 + `Empty` 兜底。

测试件：
10. `shelfregula/ShelfregulaHostTest.kt`（178 行，16 @Test）。
11. `inknaplesyellow/InknaplesyellowHostTest.kt`（178 行，16 @Test）。
12. `readingcryptoporticus/ReadingcryptoporticusHostTest.kt`（169 行，15 @Test）。

## §2 契约（判据 ↔ 文件:行）

### 包 A shelfregula（Host：`core/src/main/java/io/legado/app/core/host/shelfregula/ShelfregulaHost.kt`）

- ① lineWidthMm 钳到 [1, 24]，越界计 clamped：常量 `LINE_MIN/LINE_MAX` 见 Host.kt:27、30；钳制 Host.kt:139-140（`coerceIn` :140）。
- ② panelCount 钳到 [2, 24]，越界计 clamped：常量 `PANEL_MIN/PANEL_MAX` 见 Host.kt:39、42；钳制 Host.kt:181-182。
- ③ division = min(1, 线宽/24×0.4 + 分格/24×0.6)，钳到 [0,1]：Host.kt:206-210 `recomputeDivision()`（`rawDivision` :209、分隔回写 :210）。
- ④ panelCount > 16 时 drifted=true 计 drifted：阈值 `DRIFT_GATE` Host.kt:57；判定 Host.kt:145、186（`panels > DRIFT_GATE`）；快照置位 Host.kt:253-257。
- ⑤ 同宽同格幂等计 idempotent：原始值留档 Host.kt:141、182；分支 Host.kt:132、174。
- ⑥ 四态 Ready / Degraded（clamped/drifted）/ Empty（未设线宽）/ Failed：`refreshStage()` Host.kt:229-235；Stage 枚举 Model.kt:67。
- 模型锚点：`RegulaSpec` Model.kt:14；`RegulaState` Model.kt:26；`ShelfregulaEvent` Model.kt:33（`SetLine` :36、`SetPanels` :39、`Reset` data object :42）；`ShelfregulaMark` Model.kt:46。
- 统计锚点：`snapshot()` Stats.kt:22；`companion object { val Empty }` Stats.kt:33。

### 包 B inknaplesyellow（Host：`core/src/main/java/io/legado/app/core/host/inknaplesyellow/InknaplesyellowHost.kt`）

- ① purity 钳到 [0, 1]，越界计 clamped：常量 `PURITY_MIN/PURITY_MAX` Host.kt:27、30；钳制 Host.kt:136-137。
- ② tinRatio 钳到 [0, 0.4]，越界计 clamped：常量 `TIN_MIN/TIN_MAX` Host.kt:36、39；钳制 Host.kt:183-184。
- ③ brightness = min(1, 纯度×0.7 + 含锡/0.4×0.3)，钳到 [0,1]：Host.kt:208-212 `recomputeBrightness()`（`rawBrightness` :211、明度回写 :212）。
- ④ tinRatio > 0.25f 时 blackened=true 计 blackened：阈值 `BLACKEN_GATE` Host.kt:54；判定 Host.kt:142、188（`tin > BLACKEN_GATE`）；快照置位 Host.kt:255-259。
- ⑤ 同纯同锡幂等计 idempotent：原始值留档 Host.kt:138、184；分支 Host.kt:129、176。
- ⑥ 四态 Ready / Degraded（clamped/blackened）/ Empty（未设纯度）/ Failed：`refreshStage()` Host.kt:231-237；Stage 枚举 Model.kt:67。
- 模型锚点：`NaplesyellowSpec` Model.kt:14；`NaplesyellowState` Model.kt:26；`InknaplesyellowEvent` Model.kt:33（`SetPurity` :36、`SetTin` :39、`Reset` data object :42）；`InknaplesyellowMark` Model.kt:46。
- 统计锚点：`snapshot()` Stats.kt:22；`Empty` Stats.kt:33。

### 包 C readingcryptoporticus（Host：`core/src/main/java/io/legado/app/core/host/readingcryptoporticus/ReadingcryptoporticusHost.kt`）

- ① corridorLengthM 钳到 [10, 200]，越界计 clamped：常量 `LENGTH_MIN/LENGTH_MAX` Host.kt:27、30；钳制 Host.kt:135-136。
- ② skylightCount 钳到 [0, 20]，越界计 clamped：常量 `SKY_MIN/SKY_MAX` Host.kt:39、42；钳制 Host.kt:177-178。
- ③ coolness = min(1, 廊长/200×0.5 + (20−天窗)/20×0.5)，钳到 [0,1]：Host.kt:202-206 `recomputeCoolness()`（`rawCoolness` :205、阴凉回写 :206）。
- ④ skylightCount < 2 时 damp=true 计 damp：阈值 `DAMP_GATE` Host.kt:57；判定 Host.kt:141、182（`skylights < DAMP_GATE`）；快照置位 Host.kt:249-253。
- ⑤ 同长同窗幂等计 idempotent：原始值留档 Host.kt:137、178；分支 Host.kt:128、170。
- ⑥ 四态 Ready / Degraded（clamped/damp）/ Empty（未设廊长）/ Failed：`refreshStage()` Host.kt:225-231；Stage 枚举 Model.kt:67。
- 模型锚点：`CryptoporticusSpec` Model.kt:14；`CryptoporticusState` Model.kt:26；`ReadingcryptoporticusEvent` Model.kt:33（`SetLength` :36、`SetSkylights` :39、`Reset` data object :42）；`ReadingcryptoporticusMark` Model.kt:46。
- 统计锚点：`snapshot()` Stats.kt:22；`Empty` Stats.kt:33。

### 口径补充

- 钳制计数只在成功路径记一次；A 包线宽与 B 包两字段为 Float，NaN / 无穷大直接进 Failed（`fail()` A Host.kt:246、B Host.kt:248），不计 clamped；空态下第二字段动作被拒（`reject()` A Host.kt:240、B Host.kt:242、C Host.kt:236），不计成功。
- C 包两字段恒为 Int，`fail()` / `INVALID` / `Failed` 为对齐三包四态契约的预留收口，当前公共事件不可达（KDoc 已注明）。
- Stats 为 data class，未手写 `copy/equals/hashCode/toString`；伴生对象只放 `val Empty`，无嵌套类。
- 测试 import 的 Host 类名与 main 的 `class ShelfregulaHost` / `class InknaplesyellowHost` / `class ReadingcryptoporticusHost` 逐字一致；`Reset` 以 `XxxEvent.Reset`（不带括号）引用。

## §3 查重五层（命令原文 + 输出）

1. 目录层：`find core app -type d | grep -iE 'shelfregula|inknaplesyellow|readingcryptoporticus'`

```
core/src/main/java/io/legado/app/core/host/inknaplesyellow
core/src/main/java/io/legado/app/core/host/readingcryptoporticus
core/src/main/java/io/legado/app/core/host/shelfregula
core/src/test/java/io/legado/app/core/host/inknaplesyellow
core/src/test/java/io/legado/app/core/host/readingcryptoporticus
core/src/test/java/io/legado/app/core/host/shelfregula
```

均为本单新建 main/test 目录，无同名既有目录。

2. 类名层：`grep -rn 'class ShelfregulaHost\|class InknaplesyellowHost\|class ReadingcryptoporticusHost\|class RegulaSpec\|class NaplesyellowSpec\|class CryptoporticusSpec' core/src app/src`

```
core/src/main/java/io/legado/app/core/host/inknaplesyellow/InknaplesyellowHost.kt:23:class InknaplesyellowHost {
core/src/main/java/io/legado/app/core/host/inknaplesyellow/InknaplesyellowModel.kt:14:data class NaplesyellowSpec(
core/src/main/java/io/legado/app/core/host/readingcryptoporticus/ReadingcryptoporticusHost.kt:23:class ReadingcryptoporticusHost {
core/src/main/java/io/legado/app/core/host/readingcryptoporticus/ReadingcryptoporticusModel.kt:14:data class CryptoporticusSpec(
core/src/main/java/io/legado/app/core/host/shelfregula/ShelfregulaHost.kt:23:class ShelfregulaHost {
core/src/main/java/io/legado/app/core/host/shelfregula/ShelfregulaModel.kt:14:data class RegulaSpec(
core/src/test/java/io/legado/app/core/host/inknaplesyellow/InknaplesyellowHostTest.kt:16:class InknaplesyellowHostTest {
core/src/test/java/io/legado/app/core/host/readingcryptoporticus/ReadingcryptoporticusHostTest.kt:16:class ReadingcryptoporticusHostTest {
core/src/test/java/io/legado/app/core/host/shelfregula/ShelfregulaHostTest.kt:16:class ShelfregulaHostTest {
```

命中全部落在本单 12 文件内。

3. 公开符号层：`grep -rn 'ShelfregulaHost\|InknaplesyellowHost\|ReadingcryptoporticusHost\|RegulaSpec\|RegulaState\|NaplesyellowSpec\|NaplesyellowState\|CryptoporticusSpec\|CryptoporticusState\|ShelfregulaEvent\|InknaplesyellowEvent\|ReadingcryptoporticusEvent\|ShelfregulaMark\|InknaplesyellowMark\|ReadingcryptoporticusMark\|ShelfregulaStage\|InknaplesyellowStage\|ReadingcryptoporticusStage\|ShelfregulaStats\|InknaplesyellowStats\|ReadingcryptoporticusStats' core/src app/src | grep -v 'host/shelfregula/\|host/inknaplesyellow/\|host/readingcryptoporticus/'`

```
（0 行，rc=1）
```

本三包目录之外无任何公开符号命中。

4. HEAD 跟踪层：`git ls-tree -r --name-only HEAD | grep -iE 'host/shelfregula|host/inknaplesyellow|host/readingcryptoporticus|Shelfregula|Inknaplesyellow|Readingcryptoporticus'`

```
（0 行，rc=1）
```

5. green 分支层：`git ls-tree -r --name-only origin/green | grep -iE 'host/shelfregula|host/inknaplesyellow|host/readingcryptoporticus|Shelfregula|Inknaplesyellow|Readingcryptoporticus'`

```
（0 行，rc=1）
```

## §4 四闸末行原文

1. `python3 data_scripts/kotlin-syntax-lint.py <12 文件>`

```
LINT_RC=124
```

取证说明：本仓满槽并发下 lint 需全仓建声明表，前台单次首次撞超时（`timeout 90` 返回 rc=124，与派单提示前科一致）；未谎报全量 PASS。按提示改逐文件驱动 S1/S2/S4 三个纯函数复核（`/tmp/w524_lint.py` 调 `check_balance` / `check_cond_trailing_comma` / `check_template_glued_cjk`）：

```
W524-LINT-LOCAL: 12 件 S1/S2/S4 复核完成，硬错 0 处
LOCAL_LINT_RC=0
```

12 文件括号配平、无条件尾逗号、无 `$ident` 粘连汉字，无 FAIL 行。S3 内联十六进制 / S5 内部 import / 符号来源 / 可见性等依赖全仓声明表的分支本轮未覆盖，留云端 CI。另补跑 `check-float-double-mix.py`：该脚本只扫 `app/src/main/java/.../contract/*.kt`，本三包在 core 且非 contract 目录，不在其扫描范围，输出空判（`FLOAT-DOUBLE-MIX: PASS（契约层 20 个文件无 Float/Double 混算返回）`）。

2. `python3 data_scripts/check-core-purity.py`

```
✓ core 纯净：3843 个 .kt 无平台/androidx 与 ui 反向依赖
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

12 件全部 IN-BAND（Host 物理 257-263；Model 物理 72；Stats 物理 35；Test 物理 169-178）。

## §5 二阶三阶影响、反例边界与认知成本

### 二阶三阶影响

- 降级锁存粘性：clamped / drifted / blackened / damp 一旦发生，`degraded` 置位后保持，须 `Reset` 才清；后续参数回到良好区间，阶段仍为 Degraded。这与仓内既有 host 三包同一模型，避免各包阶段语义分叉。二阶影响：上层若把 Degraded 当「当前仍坏」展示，会看到恢复后仍挂降级标；接线单需以 Reset 或显式恢复事件清锁存。
- 幂等比对用钳制前原始值：重交一个被钳回的原始值（如越界下限两次），优先记 clamped 而不是 idempotent；避免「钳制后相等」被误读成无操作。三阶影响：统计口径里 clamped 与 idempotent 互斥，观测打点不可相加解读为两类独立事件。
- 非有限输入进 Failed 后不再接收动作（A 线宽、B 纯度/含锡可达）：NaN / 无穷大直接 `fail()`，后续事件一律 REJECTED；防止脏浮点参与归一计算产出 NaN 过渡污染快照。二阶影响：Failed 是终态，只能靠 Reset 回到 Empty，接线侧需提供复位入口。
- 空态闸门：第一字段（线宽 / 纯度 / 廊长）未设时，第二字段动作被拒并保持 Empty；防止半套参数算出无意义归一值。
- C 预留 Failed 分支：Int 输入恒有限，当前无触发路径；三阶影响是若后续在 C 包新增浮点事件，须先补有限值校验再激活 `fail()`，不要直接复用 A/B 包的 NaN 分支语义。

### 反例边界（≥3）

1. 阈值严格不等：跑线 `分格 > 16`、发黑 `含锡 > 0.25f`，贴边值（16 / 0.25）不判坏；潮湿 `天窗 < 2` 是严格小于，天窗 1 判潮湿、天窗 2 不判。测试分别锁定 A `16 格→不 drifted`、B `0.25→不 blackened`、C `1 天窗 damp / 2 天窗不 damp`；若未来把比较改成 `≤` / `≥` / 不等号翻转，这三条边界用例翻转。
2. 上下限钳制 inclusive：低于下限钳到下限、高于上限钳到上限，贴边值不计 clamped；越界与贴边是两类不同路径。区间：A 线宽 [1,24] / 分格 [2,24]，B 纯度 [0,1] / 含锡 [0,0.4]，C 廊长 [10,200] / 天窗 [0,20]。
3. 空态先设第二字段：未设第一字段时发第二字段事件，快照保持 Empty、计 rejected，不写默认规格之外的值（A SetPanels、B SetTin、C SetSkylights 各一条用例锁定）。
4. Failed 后事件（A/B）：进入 Failed 后再发任何 Set 事件均 REJECTED，`reason` 保留首个非有限输入的描述；C 无此路径，预留未测。
5. Reset 保留累计统计：复位回 Empty，但 `eventTotal` 等计数不清零；空统计 `Empty` 全零，避免 0 被误读成跑过一趟无收口。
6. 浮点等值：同参幂等用原始值 `==` 比对；归一后的分隔 / 明度 / 阴凉只在测试里以 1e-4 容差断言，不做严格等值。

### 认知成本

- 三包结构同构：Spec / State / Event(sealed) / Mark / Stage / Host / Stats 七件套，新接手者读懂一包即可类推另两包；Host 内迁移顺序统一为「事件总数 → Failed/空态拒入 → 有限值校验（仅浮点包）→ 钳制 → 幂等比对 → 分支计数 → 刷新阶段 → 发布快照」。
- 命名前缀不同形：目录前缀为 `shelfregula / inknaplesyellow / readingcryptoporticus`，包内领域前缀为 `Regula / Naplesyellow / Cryptoporticus`（Host/Stats/Event 用目录前缀，Spec/State/Mark/Stage 用领域前缀）；对照见 §2 锚点表，跨包引用时需按表核对，避免望文生义拼错符号名。
- 统计字段按包取子集：A `driftedCount`、B `blackenedCount`、C `dampCount`，其余 eventTotal / rejectedCount / clampedCount / idempotentCount / successCount 三包同名同义。

## §6 未验证项

- 编译与单测执行留云端 CI：沙箱禁本地编译（gradlew / gradle / javac / kotlinc 一次未跑），类型解析、可空性、JUnit 运行期红绿与 47 条断言期望值待测试轮验。
- 静态闸覆盖不到：真类型推断、重载绑定、sealed `when` 穷尽性、泛型约束，只有云端 clean 编译 + `testAppDebugUnitTest` 能判。
- 接线另单：本层尚无 app/main 生产调用方；orphan 默认根不覆盖 core 目录，接线后回扫静态引用。

## §7 交接

1. 三包 Host 尚未接线；后续视觉层 / 装配单接入时分别订阅 `ShelfregulaHost` / `InknaplesyellowHost` / `ReadingcryptoporticusHost`，事件入口统一为 `dispatch(event)`，只读消费 `state` / `stage` / `lastMark` / `stats`。
2. 统计口径与观测打点对齐 §2 末段；`snapshot()` 键名稳定，勿在接线侧改名。
3. 本单未碰避让清单与工作区既有未提交改动；三包之间无 import，后续若需共享规则应下沉公共件，不得反向依赖其他 host 子包。
4. C 的 Failed 预留分支见 §8 第 1 条，激活前先裁输入类型。

## §8 新发现问题

- C `fail()` / `INVALID` / `Failed` 为预留收口，当前无公共输入可达：字段恒为 Int，不存在 NaN / 无穷大入口。｜处置：已处置（Model/Host KDoc 注明预留；与仓内 readingcubiculum 同一做法；后续若接入浮点事件再补有限值校验）。
- lint 脚本全仓建声明表在满槽并发下前台易超时（rc=124 前科，本轮复现）：本轮逐文件 S1/S2/S4 纯函数复核返回硬错 0 处，未撞超时；S3/S5 等依赖全仓声明表的分支本轮未覆盖。｜处置：已入队（后续可考虑声明表落盘缓存，避免每次进程重建）。
- 三包含义阈值分散在各 Host 私有伴生常量（16 / 0.25 / 2），无集中阈值表；后续若要调参需逐包改常量。｜处置：已入队（达到三包以上同构件后再抽公共阈值件，避免过早抽象）。
- 目录前缀与领域前缀不同形（`readingcryptoporticus` vs `Cryptoporticus`），跨包拼接符号名有拼错风险。｜处置：已处置（§2 锚点表 + §5 认知成本段已写明对照；后续新包沿用同一约定并在派单里注明）。
- A/B 两包字段含 Float、C 全为 Int，有限值校验只落在 A/B 的浮点 setter；三包 Host 代码结构同构但入口类型不一致，接线时勿把 A/B 的 NaN 分支套到 C。｜处置：已处置（§5 二阶末条 + §2 口径补充已注明；C 预留分支待裁）。
- `check-float-double-mix.py` 只扫 `app/.../contract/*.kt`，core 契约层三包不在其守卫范围；Float/Double 混算本轮靠人工逐条核对常量 `f` 后缀与 §4 S1/S2/S4 兜底。｜处置：已入队（后续可评估把守卫根扩到 core/host，或在编译闸补一条混算规则）。

域: core/host/{shelfregula,inknaplesyellow,readingcryptoporticus}
未验证: 编译+单测，待 green-next
state: 待验
RECEIPT: W524 | 新建 12 | 测试 47 条 | 判废 0 | 对照组 0
