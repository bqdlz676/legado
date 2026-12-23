# 写码-W545 批单：shelfacanthus / inklampblack / readingcalefactory

## §1 范围

- 派单 W545：新建 12 个纯 JVM Kotlin 文件，三包 ×（Model / Host / Stats / Test），三包互不 import，仅用 kotlin 标准库 + org.junit；禁 android / androidx / java.io / java.nio / 系统时钟；每包 ≥11 条 @Test；禁 @Ignore 与占位断言。
- 包 A `core/src/main/java/io/legado/app/core/host/shelfacanthus/`：茛苕叶（acanthus），按叶裂数与卷曲度算雕饰繁密度与是否板滞。
- 包 B `core/src/main/java/io/legado/app/core/host/inklampblack/`：灯黑（lampblack），按烟炱收集量与油灯芯数算黑度与是否泛蓝。
- 包 C `core/src/main/java/io/legado/app/core/host/readingcalefactory/`：取暖室（calefactory），按炉口数与室温算研读舒适度与是否燥热。
- 未改既有文件；未碰避让清单（core/host 其他子目录、core/text/layout、core/bubble、core/chronicle、core/a2、help/*、.gitignore、assets、docs 既有件）；未本地编译、未 git 写操作、未联网。
- 开工前已 `git ls-files "core/src/*/java/io/legado/app/core/host/<包名>/*"` 三包各查一遍，0 命中；磁盘目录亦不存在，无撞名覆盖。
- 新建 12 件，合计 1655 物理行；测试 52 条（A 18、B 18、C 16）。

### 件清单与物理行数

生产件：
1. `shelfacanthus/ShelfacanthusModel.kt`（72 行）：`AcanthusSpec` / `AcanthusState` / `ShelfacanthusEvent` / `ShelfacanthusMark` / `ShelfacanthusStage`。
2. `shelfacanthus/ShelfacanthusHost.kt`（254 行）：茛苕叶状态机迁移器。
3. `shelfacanthus/ShelfacanthusStats.kt`（35 行）：计数只读快照 + `Empty` 兜底。
4. `inklampblack/InklampblackModel.kt`（72 行）：`LampblackSpec` / `LampblackState` / `InklampblackEvent` / `InklampblackMark` / `InklampblackStage`。
5. `inklampblack/InklampblackHost.kt`（257 行）：灯黑状态机迁移器。
6. `inklampblack/InklampblackStats.kt`（35 行）：计数只读快照 + `Empty` 兜底。
7. `readingcalefactory/ReadingcalefactoryModel.kt`（72 行）：`CalefactorySpec` / `CalefactoryState` / `ReadingcalefactoryEvent` / `ReadingcalefactoryMark` / `ReadingcalefactoryStage`。
8. `readingcalefactory/ReadingcalefactoryHost.kt`（260 行）：取暖室状态机迁移器。
9. `readingcalefactory/ReadingcalefactoryStats.kt`（35 行）：计数只读快照 + `Empty` 兜底。

测试件：
10. `shelfacanthus/ShelfacanthusHostTest.kt`（196 行，18 @Test）。
11. `inklampblack/InklampblackHostTest.kt`（192 行，18 @Test）。
12. `readingcalefactory/ReadingcalefactoryHostTest.kt`（175 行，16 @Test）。

## §2 契约（判据 ↔ 文件:行）

### 包 A shelfacanthus（Host：`core/src/main/java/io/legado/app/core/host/shelfacanthus/ShelfacanthusHost.kt`）

- ① lobeCount 钳到 [3, 18]，越界计 clamped：常量 `LOBE_MIN/LOBE_MAX` Host.kt:27、30；钳制判定 Host.kt:132、`coerceIn` Host.kt:133。
- ② curlRatio 钳到 [0, 1]，越界计 clamped：常量 `CURL_MIN/CURL_MAX` Host.kt:39、42；钳制判定 Host.kt:174、`coerceIn` Host.kt:175。
- ③ richness = min(1, 裂/18×0.5 + 卷×0.5)，钳到 [0,1]：Host.kt:199-203 `recomputeRichness()`（分母 LOBE_DENOM:33，权重 LOBE_WEIGHT:36 / CURL_WEIGHT:45，边界 RICH_MIN:48 / RICH_MAX:51；繁密回写 Host.kt:203）。
- ④ curlRatio < 0.2f 时 stiff=true 计 stiff：阈值 `STIFF_GATE` Host.kt:54；判定 Host.kt:179（卷曲事件主判）、Host.kt:139（叶裂事件回读）；板滞计数 Host.kt:187-191。
- ⑤ 同裂同卷幂等计 idempotent：原始值留档 Host.kt:103、106；分支 Host.kt:125、167。
- ⑥ 四态 Ready / Degraded（clamped/stiff）/ Empty（未设叶裂）/ Failed：`refreshStage()` Host.kt:222-228；Stage 枚举 Model.kt:67。
- 模型锚点：`AcanthusSpec` Model.kt:14；`AcanthusState` Model.kt:26；`ShelfacanthusEvent` Model.kt:33（`SetLobes` :36、`SetCurl` :39、`Reset` data object :42）；`ShelfacanthusMark` Model.kt:46。
- 统计锚点：`snapshot()` Stats.kt:22；`companion object { val Empty }` Stats.kt:33。

### 包 B inklampblack（Host：`core/src/main/java/io/legado/app/core/host/inklampblack/InklampblackHost.kt`）

- ① sootGrams 钳到 [0, 50]，越界计 clamped：常量 `SOOT_MIN/SOOT_MAX` Host.kt:27、30；钳制判定 Host.kt:139、`coerceIn` Host.kt:140。
- ② wickCount 钳到 [1, 12]，越界计 clamped：常量 `WICK_MIN/WICK_MAX` Host.kt:39、42；钳制判定 Host.kt:183、`coerceIn` Host.kt:184。
- ③ blackness = min(1, 炱/50×0.7 + 芯/12×0.3)，钳到 [0,1]：Host.kt:202-206 `recomputeBlackness()`（分母 SOOT_DENOM:33 / WICK_DENOM:45，权重 SOOT_WEIGHT:36 / WICK_WEIGHT:48，边界 BLACK_MIN:51 / BLACK_MAX:54；黑度回写 Host.kt:206）。
- ④ sootGrams < 5f 时 blueCast=true 计 blueCast：阈值 `BLUE_GATE` Host.kt:57；判定 Host.kt:146（烟炱事件主判）、Host.kt:190（灯芯事件回读）；泛蓝计数 Host.kt:153-157。
- ⑤ 同炱同芯幂等计 idempotent：原始值留档 Host.kt:103、106；分支 Host.kt:132、176。
- ⑥ 四态 Ready / Degraded（clamped/blueCast）/ Empty（未设烟炱）/ Failed：`refreshStage()` Host.kt:225-231；Stage 枚举 Model.kt:67。
- 模型锚点：`LampblackSpec` Model.kt:14；`LampblackState` Model.kt:26；`InklampblackEvent` Model.kt:33（`SetSoot` :36、`SetWicks` :39、`Reset` :42）；`InklampblackMark` Model.kt:46。
- 统计锚点：`snapshot()` Stats.kt:22；`Empty` Stats.kt:33。

### 包 C readingcalefactory（Host：`core/src/main/java/io/legado/app/core/host/readingcalefactory/ReadingcalefactoryHost.kt`）

- ① hearthCount 钳到 [0, 6]，越界计 clamped：常量 `HEARTH_MIN/HEARTH_MAX` Host.kt:28、31；钳制判定 Host.kt:142、`coerceIn` Host.kt:143。
- ② roomTempC 钳到 [5, 40]，越界计 clamped：常量 `TEMP_MIN/TEMP_MAX` Host.kt:43、46；钳制判定 Host.kt:180、`coerceIn` Host.kt:181。
- ③ comfort = min(1, (1-|22-温|/18)×0.6 + (6-口)/6×0.4)，钳到 [0,1]：Host.kt:205-209 `recomputeComfort()`（基准 TEMP_BASE:49、跨度 TEMP_SPAN:52，炉口基准 HEARTH_BASE:34、跨度 HEARTH_SPAN:37，权重 TEMP_WEIGHT:55 / HEARTH_WEIGHT:40，边界 COMFORT_MIN:58 / COMFORT_MAX:61；`abs` 导入 Host.kt:9，绝对值运算 Host.kt:206；舒适回写 Host.kt:209）。
- ④ roomTempC > 32 时 stuffy=true 计 stuffy：阈值 `STUFFY_GATE` Host.kt:64；判定 Host.kt:182（室温事件主判）、Host.kt:149（炉口事件回读）；燥热计数 Host.kt:192-196。
- ⑤ 同口同温幂等计 idempotent：原始值留档 Host.kt:103、106；分支 Host.kt:135、173。
- ⑥ 四态 Ready / Degraded（clamped/stuffy）/ Empty（未设炉口）/ Failed：`refreshStage()` Host.kt:228-234；Stage 枚举 Model.kt:67。
- 模型锚点：`CalefactorySpec` Model.kt:14；`CalefactoryState` Model.kt:26；`ReadingcalefactoryEvent` Model.kt:33（`SetHearths` :36、`SetTemp` :39、`Reset` :42）；`ReadingcalefactoryMark` Model.kt:46。
- 统计锚点：`snapshot()` Stats.kt:22；`Empty` Stats.kt:33。

### 口径补充

- 钳制计数只在成功路径记一次；A/B 两包各含一个浮点入口（卷曲 / 烟炱），NaN / 无穷大在该 setter 直接进 Failed（A Host.kt:161、B Host.kt:126），不计 clamped；空态下第二字段动作被拒（A Host.kt:156、B Host.kt:170、C Host.kt:167），不计成功。
- C 包两字段恒为 Int，`fail()` / `INVALID` / `Failed` 为对齐三包四态契约的预留收口，当前公共事件不可达（KDoc 已注明）。
- Stats 为 data class，未手写 `copy/equals/hashCode/toString`；伴生对象只放 `val Empty`，无嵌套类。
- 测试 import 的 Host 类名与 main 的 `class ShelfacanthusHost` / `class InklampblackHost` / `class ReadingcalefactoryHost` 逐字一致；`Reset` 以 `XxxEvent.Reset`（不带括号）引用。

## §3 查重五层（命令原文 + 输出）

1. 目录层：`find core app -type d | grep -iE 'shelfacanthus|inklampblack|readingcalefactory'`

```
core/src/main/java/io/legado/app/core/host/inklampblack
core/src/main/java/io/legado/app/core/host/readingcalefactory
core/src/main/java/io/legado/app/core/host/shelfacanthus
core/src/test/java/io/legado/app/core/host/inklampblack
core/src/test/java/io/legado/app/core/host/readingcalefactory
core/src/test/java/io/legado/app/core/host/shelfacanthus
```

六条均为本单新建 main/test 目录；无既有兄弟包子串命中。

2. 类名层：`grep -rn 'class ShelfacanthusHost\|class InklampblackHost\|class ReadingcalefactoryHost\|class AcanthusSpec\|class LampblackSpec\|class CalefactorySpec' core/src app/src`

```
core/src/main/java/io/legado/app/core/host/inklampblack/InklampblackHost.kt:23:class InklampblackHost {
core/src/main/java/io/legado/app/core/host/inklampblack/InklampblackModel.kt:14:data class LampblackSpec(
core/src/main/java/io/legado/app/core/host/readingcalefactory/ReadingcalefactoryHost.kt:24:class ReadingcalefactoryHost {
core/src/main/java/io/legado/app/core/host/readingcalefactory/ReadingcalefactoryModel.kt:14:data class CalefactorySpec(
core/src/main/java/io/legado/app/core/host/shelfacanthus/ShelfacanthusHost.kt:23:class ShelfacanthusHost {
core/src/main/java/io/legado/app/core/host/shelfacanthus/ShelfacanthusModel.kt:14:data class AcanthusSpec(
core/src/test/java/io/legado/app/core/host/inklampblack/InklampblackHostTest.kt:11:class InklampblackHostTest {
core/src/test/java/io/legado/app/core/host/readingcalefactory/ReadingcalefactoryHostTest.kt:11:class ReadingcalefactoryHostTest {
core/src/test/java/io/legado/app/core/host/shelfacanthus/ShelfacanthusHostTest.kt:11:class ShelfacanthusHostTest {
```

命中全部落在本单 12 文件内。

3. 公开符号层：`grep -rn 'ShelfacanthusHost\|InklampblackHost\|ReadingcalefactoryHost\|AcanthusSpec\|AcanthusState\|LampblackSpec\|LampblackState\|CalefactorySpec\|CalefactoryState\|ShelfacanthusEvent\|InklampblackEvent\|ReadingcalefactoryEvent\|ShelfacanthusMark\|InklampblackMark\|ReadingcalefactoryMark\|ShelfacanthusStage\|InklampblackStage\|ReadingcalefactoryStage\|ShelfacanthusStats\|InklampblackStats\|ReadingcalefactoryStats' core/src app/src | grep -v 'host/shelfacanthus/\|host/inklampblack/\|host/readingcalefactory/'`

```
（0 行，rc=1）
```

本三包目录之外无任何公开符号命中。

4. HEAD 跟踪层：`git ls-tree -r --name-only HEAD | grep -E 'host/shelfacanthus/|host/inklampblack/|host/readingcalefactory/|Shelfacanthus|Inklampblack|Readingcalefactory|Acanthus|Lampblack|Calefactory'`

```
（0 行，rc=1）
```

5. green 分支层：`git ls-tree -r --name-only origin/green | grep -E 'host/shelfacanthus/|host/inklampblack/|host/readingcalefactory/|Shelfacanthus|Inklampblack|Readingcalefactory|Acanthus|Lampblack|Calefactory'`

```
（0 行，rc=1）
```

`origin/green` 分支存在（17679 个跟踪文件，HEAD 9aa7b7b59），命中为 0 属真无重复，非分支缺失空判。

## §4 闸末行原文

1. `python3 data_scripts/kotlin-syntax-lint.py <逐文件>`

主流程实证：`timeout 60 python3 data_scripts/kotlin-syntax-lint.py core/src/main/java/io/legado/app/core/host/shelfacanthus/ShelfacanthusModel.kt` → `MAIN_LINT_RC=124`。

逐文件纯函数驱动 `/tmp/w545_lint.py`（调 `check_balance` / `check_cond_trailing_comma` / `check_template_glued_cjk` / `check_inline_hex` / `check_internal_import` / `check_style_only_params` / `check_new_oversized`）：

```
KOTLIN-LINT-PURE: PURE-PASS（12 个文件，S1/S2/S3/S4/S5/S6/S7 纯函数复核）
PURE_RC=0
```

取证说明：本仓满槽并发下 lint 主流程需全仓建声明表（6439 个 .kt，实测构建 >120s），前台单次撞超时（与前科一致，不谎报全量 PASS）。表依赖分支（`check_import_package` 包归属 / `check_symbol_origin` 符号出处 / `check_unit_ext_import` 扩展属性 / `check_visibility` 可见性）本轮未跑，留云端 CI。另做本地 S8 补充复核：以本单三包目录为同包声明表跑 `check_symbol_origin`，12 文件 PASS；人工补扫 Float/Double 混算：代码内浮点常量统一 `f` 后缀，无 `/ 1.0`、`* 0.5`、`min(1.0, x)` 形态。

2. `python3 data_scripts/check-core-purity.py`

```
✓ core 纯净：4093 个 .kt 无平台/androidx 与 ui 反向依赖
PURITY_RC=0
```

3. `python3 data_scripts/check-orphan-entries.py --list`

```
MAIN_ORPHAN_RC=124
```

口径点明：该脚本默认根为 `ui/map/globe/astro/` 与 `Sky*.kt`，本三包不在其扫描范围，此闸近空判；本单公开符号外部 0 命中已由 §3 第 3 层自核（未接线里程碑状态）。脚本全仓收集声明阶段超时，未取到列表输出。

4. `python3 data_scripts/check-line-budget.py <12 文件>`

```
LINE-BUDGET: DONE（12 件，超档 0；只报不拦，档位以派单 R 为准）
BUDGET_RC=0
```

12 件全部 IN-BAND（Host 物理 254-260；Model 物理 72；Stats 物理 35；Test 物理 175-196），无超档；有效行 Host 170-171、Model 29、Stats 21、Test 152-171，均落在 light/test 档内。

## §5 二阶三阶影响、反例边界与认知成本

### 二阶三阶影响

- 降级锁存粘性：clamped / stiff / blueCast / stuffy 一旦发生，`degraded` 置位后保持，须 `Reset` 才清；后续参数回到良好区间，阶段仍为 Degraded。这与仓内既有 host 三包同一模型，避免各包阶段语义分叉。二阶影响：上层若把 Degraded 当「当前仍坏」展示，会看到恢复后仍挂降级标；接线单需以 Reset 或显式恢复事件清锁存。
- 幂等比对用钳制前原始值：重交一个被钳回的原始值（如越界下限两次），优先记 clamped 而不是 idempotent；避免「钳制后相等」被误读成无操作。三阶影响：统计口径里 clamped 与 idempotent 互斥，观测打点不可相加解读为两类独立事件。
- 非有限输入进 Failed 后不再接收动作（A/B 浮点入口可达）：NaN / 无穷大直接 `fail()`，后续事件一律 REJECTED；防止脏浮点参与归一计算产出 NaN 过渡污染快照。二阶影响：Failed 是终态，只能靠 Reset 回到 Empty，接线侧需提供复位入口。
- 空态闸门：第一字段（叶裂 / 烟炱 / 炉口）未设时，第二字段动作被拒并保持 Empty；防止半套参数算出无意义归一值。
- A/B 一包 Float 一包 Int 混合、C 全包 Int：有限值校验只挂在浮点 setter。三阶影响是后续若给 Int 字段补浮点入口，须先补有限值校验再激活 `fail()`，不要直接复用浮点分支的 NaN 语义。
- C 预留 Failed 分支：Int 输入恒有限，当前无触发路径；三阶影响是若后续在 C 包新增浮点事件，须先补有限值校验再激活 `fail()`。

### 反例边界（≥3）

1. 阈值严格不等：板滞 `卷 < 0.2`、泛蓝 `炱 < 5`、燥热 `温 > 32`，贴边值（卷 0.2、炱 5、温 32）不判坏；测试分别锁定 A `0.2 不板滞`、B `5 不泛蓝`、C `32 不燥热`；另一侧 A `0.19 板滞`、B `4.9 泛蓝`、C `33 燥热` 锁翻态。若未来把比较改成 `≤` / `≥` / 不等号翻转，这六条边界用例翻转。
2. 上下限钳制 inclusive：低于下限钳到下限、高于上限钳到上限，贴边值不计 clamped；越界与贴边是两类不同路径。区间：A 叶裂 [3,18] / 卷曲 [0,1]，B 烟炱 [0,50] / 灯芯 [1,12]，C 炉口 [0,6] / 室温 [5,40]。
3. 空态先设第二字段：未设第一字段时发第二字段事件，快照保持 Empty、计 rejected，不写默认规格之外的值（A SetCurl、B SetWicks、C SetTemp 各一条用例锁定）。
4. Failed 后事件（A/B 浮点入口）：进入 Failed 后再发任何 Set 事件均 REJECTED，`reason` 保留首个非有限输入的描述；C 无此路径，预留未测。
5. Reset 保留累计统计：复位回 Empty，但 `eventTotal` 等计数不清零；空统计 `Empty` 全零，避免 0 被误读成跑过一趟无收口。
6. 浮点等值：同参幂等用原始值 `==` 比对；归一后的 richness / blackness / comfort 只在测试里以 1e-3 / 1e-4 容差断言，不做严格等值。
7. 上限仍判坏：C 室温钳到上限 40 仍 > 32，判燥热；钳制归钳制、燥热归燥热，两条判定独立，不因被钳回就豁免坏标记（与既往 host 包「上限仍判坏」同一口径）。

### 认知成本

- 三包结构同构：Spec / State / Event(sealed) / Mark / Stage / Host / Stats 七件套，新接手者读懂一包即可类推另两包；Host 内迁移顺序统一为「事件总数 → Failed/空态拒入 → 有限值校验（仅浮点入口）→ 钳制 → 幂等比对 → 分支计数 → 刷新阶段 → 发布快照」。
- 命名前缀不同形：目录前缀为 `shelfacanthus / inklampblack / readingcalefactory`，包内领域前缀为 `Acanthus / Lampblack / Calefactory`（Host/Stats/Event 用目录前缀，Spec/State/Mark/Stage 用领域前缀）；对照见 §2 锚点表，跨包引用时需按表核对，避免望文生义拼错符号名。
- 统计字段按包取子集：A `stiffCount`、B `blueCastCount`、C `stuffyCount`，其余 eventTotal / rejectedCount / clampedCount / idempotentCount / successCount 三包同名同义。

## §6 未验证项

- 编译与单测执行留云端 CI：沙箱禁本地编译（gradlew / gradle / javac / kotlinc 一次未跑），类型解析、可空性、sealed `when` 穷尽性、JUnit 运行期红绿与 52 条断言期望值待测试轮验。
- 静态闸覆盖不到：真类型推断、重载绑定、泛型约束、符号来源表与包归属，只有云端 clean 编译 + `testAppDebugUnitTest` 能判。
- 接线另单：本层尚无 app/main 生产调用方；orphan 默认根不覆盖 core 目录，接线后回扫静态引用。

## §7 交接

1. 三包 Host 尚未接线；后续视觉层 / 装配单接入时分别订阅 `ShelfacanthusHost` / `InklampblackHost` / `ReadingcalefactoryHost`，事件入口统一为 `dispatch(event)`，只读消费 `state` / `stage` / `lastMark` / `stats`。
2. 统计口径与观测打点对齐 §2 末段；`snapshot()` 键名稳定，勿在接线侧改名。
3. 本单未碰避让清单与工作区既有未提交改动；三包之间无 import，后续若需共享规则应下沉公共件，不得反向依赖其他 host 子包。
4. C 的 Failed 预留分支见 §8 第 1 条，激活前先裁输入类型。

## §8 新发现问题

- C `fail()` / `INVALID` / `Failed` 为预留收口，当前无公共输入可达：字段恒为 Int，不存在 NaN / 无穷大入口。｜处置：已处置（Model/Host KDoc 注明预留；与仓内 readingapotheca 等既有 Int 包同一做法；后续若接入浮点事件再补有限值校验）。
- lint 脚本全仓建声明表在满槽并发下前台易超时（本轮 `MAIN_LINT_RC=124` 复现，单文件亦超时）：本轮逐文件 S1/S2/S3/S4/S5/S6/S7 + 超档纯函数复核返回 PURE-PASS，另以本单同包表补跑 S8 本地复核；表依赖分支本轮未覆盖。｜处置：已入队（后续可考虑声明表落盘缓存，避免每次进程重建扫 6439 个 .kt）。
- 三包含义阈值分散在各 Host 私有伴生常量（0.2f / 5f / 32 与各区间边界），无集中阈值表；后续若要调参需逐包改常量。｜处置：已入队（达到三包以上同构件后再抽公共阈值件，避免过早抽象）。
- 目录前缀与领域前缀不同形（`shelfacanthus` vs `Acanthus`、`inklampblack` vs `Lampblack`、`readingcalefactory` vs `Calefactory`），跨包拼接符号名有拼错风险。｜处置：已处置（§2 锚点表 + §5 认知成本段已写明对照；后续新包沿用同一约定并在派单里注明）。
- A/B 各含一个浮点入口、C 全包 Int，有限值校验只落在浮点 setter；三包 Host 代码结构同构但入口类型不一致，接线时勿把 A/B 的 NaN 分支套到 C。｜处置：已处置（§5 二阶末条 + §2 口径补充已注明；C 预留分支待裁）。
- `check-float-double-mix.py` 只扫 `app/.../contract/*.kt`，core 契约层三包不在其守卫范围；Float/Double 混算本轮靠人工逐条核对常量 `f` 后缀与 §4 S1/S2/S4 兜底。｜处置：已入队（后续可评估把守卫根扩到 core/host，或在编译闸补一条混算规则）。
- 本单三包目录名互不构成前缀包含，目录层 / HEAD 层 grep 未出现子串误命中；后续派单命名仍应避开前缀包含关系（既往 `readingcella` / `readingcellarium` 曾误命中）。｜处置：已处置（§3 第 1/4/5 层已注明本单无过滤口径；命名规则沉淀入派单检查项）。

域: core/host/{shelfacanthus,inklampblack,readingcalefactory}
未验证: 编译+单测，待云端 CI
state: 待验
RECEIPT: W545 | 新建 12 | 测试 52 条 | 判废 0 | 对照组 0
