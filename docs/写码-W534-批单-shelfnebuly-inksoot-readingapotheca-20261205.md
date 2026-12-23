# 写码-W534 批单：shelfnebuly / inksoot / readingapotheca

## §1 范围

- 派单 W534：新建 12 个纯 JVM Kotlin 文件，三包 ×（Model / Host / Stats / Test），三包互不 import，仅用 kotlin 标准库 + org.junit；禁 android / androidx / java.io / java.nio / 系统时钟；每包 ≥11 条 @Test；禁 @Ignore 与占位断言。
- 包 A `core/src/main/java/io/legado/app/core/host/shelfnebuly/`：波浪饰（nebuly），按波峰数与非对称系数算连绵起伏与是否断续。
- 包 B `core/src/main/java/io/legado/app/core/host/inksoot/`：松烟墨（soot），按烟料纯度与捣练次数算黑度沉着与是否发灰。
- 包 C `core/src/main/java/io/legado/app/core/host/readingapotheca/`：阅读货栈（apotheca），按储物格层与箱笼数算存取通顺与是否积尘。
- 未改既有文件；未碰避让清单（core/host 其他子目录、core/text/layout、core/bubble、core/chronicle、core/a2、help/*、.gitignore、assets、ForceLayout.kt、docs 既有件）；未本地编译、未 git 写操作、未联网。
- 新建 12 件，合计 1610 物理行；测试 50 条（A 17、B 17、C 16）。

### 件清单与物理行数

生产件：
1. `shelfnebuly/ShelfnebulyModel.kt`（72 行）：`NebulySpec` / `NebulyState` / `ShelfnebulyEvent` / `ShelfnebulyMark` / `ShelfnebulyStage`。
2. `shelfnebuly/ShelfnebulyHost.kt`（248 行）：波浪饰状态机迁移器。
3. `shelfnebuly/ShelfnebulyStats.kt`（35 行）：计数只读快照 + `Empty` 兜底。
4. `inksoot/InksootModel.kt`（72 行）：`SootSpec` / `SootState` / `InksootEvent` / `InksootMark` / `InksootStage`。
5. `inksoot/InksootHost.kt`（248 行）：松烟墨状态机迁移器。
6. `inksoot/InksootStats.kt`（35 行）：计数只读快照 + `Empty` 兜底。
7. `readingapotheca/ReadingapothecaModel.kt`（72 行）：`ApothecaSpec` / `ApothecaState` / `ReadingapothecaEvent` / `ReadingapothecaMark` / `ReadingapothecaStage`。
8. `readingapotheca/ReadingapothecaHost.kt`（249 行）：阅读货栈状态机迁移器。
9. `readingapotheca/ReadingapothecaStats.kt`（35 行）：计数只读快照 + `Empty` 兜底。

测试件：
10. `shelfnebuly/ShelfnebulyHostTest.kt`（186 行，17 @Test）。
11. `inksoot/InksootHostTest.kt`（184 行，17 @Test）。
12. `readingapotheca/ReadingapothecaHostTest.kt`（174 行，16 @Test）。

## §2 契约（判据 ↔ 文件:行）

### 包 A shelfnebuly（Host：`core/src/main/java/io/legado/app/core/host/shelfnebuly/ShelfnebulyHost.kt`）

- ① crestCount 钳到 [2, 40]，越界计 clamped：常量 `CREST_MIN/CREST_MAX` Host.kt:21、24；钳制判定 Host.kt:126、`coerceIn` Host.kt:127。
- ② asymmetry 钳到 [0, 1]，越界计 clamped：常量 `ASYMM_MIN/ASYMM_MAX` Host.kt:33、36；钳制判定 Host.kt:168、`coerceIn` Host.kt:169。
- ③ undulation = min(1, 波峰/40×0.6 + (1-系数)×0.4)，钳到 [0,1]：Host.kt:193-197 `recomputeUndulation()`（基准 CREST_BASE:27，权重 CREST_WEIGHT:30 / ASYMM_WEIGHT:39；起伏回写 Host.kt:197）。
- ④ asymmetry > 0.8f 时 broken=true 计 broken：阈值 `BROKEN_GATE` Host.kt:48；判定 Host.kt:133（波峰事件回读）、Host.kt:173（系数事件主判）；快照置位 Host.kt:242。
- ⑤ 同峰同系数幂等计 idempotent：原始值留档 Host.kt:97、100；分支 Host.kt:119、161。
- ⑥ 四态 Ready / Degraded（clamped/broken）/ Empty（未设波峰）/ Failed：`refreshStage()` Host.kt:216-221；Stage 枚举 Model.kt:67。
- 模型锚点：`NebulySpec` Model.kt:14；`NebulyState` Model.kt:26；`ShelfnebulyEvent` Model.kt:33（`SetCrests` :36、`SetAsymmetry` :39、`Reset` data object :42）；`ShelfnebulyMark` Model.kt:46。
- 统计锚点：`snapshot()` Stats.kt:22；`companion object { val Empty }` Stats.kt:33。

### 包 B inksoot（Host：`core/src/main/java/io/legado/app/core/host/inksoot/InksootHost.kt`）

- ① lampblackRatio 钳到 [0, 1]，越界计 clamped：常量 `RATIO_MIN/RATIO_MAX` Host.kt:21、24；钳制判定 Host.kt:130、`coerceIn` Host.kt:131。
- ② poundCount 钳到 [0, 300]，越界计 clamped：常量 `POUND_MIN/POUND_MAX` Host.kt:30、33；钳制判定 Host.kt:168、`coerceIn` Host.kt:169。
- ③ blackness = min(1, 纯度×0.7 + 次数/300×0.3)，钳到 [0,1]：Host.kt:193-197 `recomputeBlackness()`（基准 POUND_BASE:36，权重 RATIO_WEIGHT:27 / POUND_WEIGHT:39；黑度回写 Host.kt:197）。
- ④ poundCount < 30 时 ashed=true 计 ashed：阈值 `ASHED_GATE` Host.kt:48；判定 Host.kt:137（纯度事件回读）、Host.kt:173（次数事件主判）；快照置位 Host.kt:242。
- ⑤ 同纯度同次数幂等计 idempotent：原始值留档 Host.kt:97、100；分支 Host.kt:123、161。
- ⑥ 四态 Ready / Degraded（clamped/ashed）/ Empty（未设烟料）/ Failed：`refreshStage()` Host.kt:216-221；Stage 枚举 Model.kt:67。
- 模型锚点：`SootSpec` Model.kt:14；`SootState` Model.kt:26；`InksootEvent` Model.kt:33（`SetLampblack` :36、`SetPounds` :39、`Reset` :42）；`InksootMark` Model.kt:46。
- 统计锚点：`snapshot()` Stats.kt:22；`Empty` Stats.kt:33。

### 包 C readingapotheca（Host：`core/src/main/java/io/legado/app/core/host/readingapotheca/ReadingapothecaHost.kt`）

- ① binTiers 钳到 [1, 10]，越界计 clamped：常量 `TIER_MIN/TIER_MAX` Host.kt:21、24；钳制判定 Host.kt:132、`coerceIn` Host.kt:133。
- ② chestCount 钳到 [0, 200]，越界计 clamped：常量 `CHEST_MIN/CHEST_MAX` Host.kt:36、39；钳制判定 Host.kt:169、`coerceIn` Host.kt:170。
- ③ access = min(1, (10-层)/9×0.5 + (200-笼)/200×0.5)，钳到 [0,1]：Host.kt:194-198 `recomputeAccess()`（基准 TIER_BASE:27 / CHEST_BASE:42，跨度 TIER_SPAN:30，权重 TIER_WEIGHT:33 / CHEST_WEIGHT:45；通顺回写 Host.kt:198）。
- ④ chestCount > 150 时 dusty=true 计 dusty：阈值 `DUSTY_GATE` Host.kt:54；判定 Host.kt:138（格层事件回读）、Host.kt:174（箱笼事件主判）；快照置位 Host.kt:243。
- ⑤ 同层同笼幂等计 idempotent：原始值留档 Host.kt:97、100；分支 Host.kt:125、162。
- ⑥ 四态 Ready / Degraded（clamped/dusty）/ Empty（未设格层）/ Failed：`refreshStage()` Host.kt:217-222；Stage 枚举 Model.kt:67。
- 模型锚点：`ApothecaSpec` Model.kt:14；`ApothecaState` Model.kt:26；`ReadingapothecaEvent` Model.kt:33（`SetTiers` :36、`SetChests` :39、`Reset` :42）；`ReadingapothecaMark` Model.kt:46。
- 统计锚点：`snapshot()` Stats.kt:22；`Empty` Stats.kt:33。

### 口径补充

- 钳制计数只在成功路径记一次；A 包第二字段为 Float，NaN / 无穷大在 `onSetAsymmetry` 直接进 Failed（`fail()` A Host.kt:233），不计 clamped；B 包第一字段为 Float，NaN / 无穷大在 `onSetLampblack` 进 Failed（`fail()` B Host.kt:233），次数恒 Int 无非法入口；空态下第二字段动作被拒（`reject()` A Host.kt:227、B Host.kt:227、C Host.kt:228），不计成功。
- C 包两字段恒为 Int，`fail()` / `INVALID` / `Failed` 为对齐三包四态契约的预留收口，当前公共事件不可达（KDoc 已注明）。
- Stats 为 data class，未手写 `copy/equals/hashCode/toString`；伴生对象只放 `val Empty`，无嵌套类。
- 测试 import 的 Host 类名与 main 的 `class ShelfnebulyHost` / `class InksootHost` / `class ReadingapothecaHost` 逐字一致；`Reset` 以 `XxxEvent.Reset`（不带括号）引用。

## §3 查重五层（命令原文 + 输出）

1. 目录层：`find core app -type d | grep -iE 'shelfnebuly|inksoot|readingapotheca'`

```
core/src/main/java/io/legado/app/core/host/inksoot
core/src/main/java/io/legado/app/core/host/readingapotheca
core/src/main/java/io/legado/app/core/host/shelfnebuly
core/src/test/java/io/legado/app/core/host/inksoot
core/src/test/java/io/legado/app/core/host/readingapotheca
core/src/test/java/io/legado/app/core/host/shelfnebuly
```

六条均为本单新建 main/test 目录；无既有兄弟包子串命中。

2. 类名层：`grep -rn 'class ShelfnebulyHost\|class InksootHost\|class ReadingapothecaHost\|class NebulySpec\|class SootSpec\|class ApothecaSpec' core/src app/src`

```
core/src/main/java/io/legado/app/core/host/inksoot/InksootHost.kt:17:class InksootHost {
core/src/main/java/io/legado/app/core/host/inksoot/InksootModel.kt:14:data class SootSpec(
core/src/main/java/io/legado/app/core/host/readingapotheca/ReadingapothecaHost.kt:17:class ReadingapothecaHost {
core/src/main/java/io/legado/app/core/host/readingapotheca/ReadingapothecaModel.kt:14:data class ApothecaSpec(
core/src/main/java/io/legado/app/core/host/shelfnebuly/ShelfnebulyHost.kt:17:class ShelfnebulyHost {
core/src/main/java/io/legado/app/core/host/shelfnebuly/ShelfnebulyModel.kt:14:data class NebulySpec(
core/src/test/java/io/legado/app/core/host/inksoot/InksootHostTest.kt:11:class InksootHostTest {
core/src/test/java/io/legado/app/core/host/readingapotheca/ReadingapothecaHostTest.kt:11:class ReadingapothecaHostTest {
core/src/test/java/io/legado/app/core/host/shelfnebuly/ShelfnebulyHostTest.kt:11:class ShelfnebulyHostTest {
```

命中全部落在本单 12 文件内。

3. 公开符号层：`grep -rn 'ShelfnebulyHost\|InksootHost\|ReadingapothecaHost\|NebulySpec\|NebulyState\|SootSpec\|SootState\|ApothecaSpec\|ApothecaState\|ShelfnebulyEvent\|InksootEvent\|ReadingapothecaEvent\|ShelfnebulyMark\|InksootMark\|ReadingapothecaMark\|ShelfnebulyStage\|InksootStage\|ReadingapothecaStage\|ShelfnebulyStats\|InksootStats\|ReadingapothecaStats' core/src app/src | grep -v 'host/shelfnebuly/\|host/inksoot/\|host/readingapotheca/'`

```
（0 行，rc=1）
```

本三包目录之外无任何公开符号命中。

4. HEAD 跟踪层：`git ls-tree -r --name-only HEAD | grep -E 'host/shelfnebuly/|host/inksoot/|host/readingapotheca/|Shelfnebuly|Inksoot|Readingapotheca'`

```
（0 行，rc=1）
```

5. green 分支层：`git ls-tree -r --name-only origin/green | grep -E 'host/shelfnebuly/|host/inksoot/|host/readingapotheca/|Shelfnebuly|Inksoot|Readingapotheca'`

```
（0 行，rc=1）
```

`origin/green` 分支存在（17679 个跟踪文件），命中为 0 属真无重复，非分支缺失空判。

## §4 四闸末行原文

1. `python3 /tmp/w534_lint.py <12 文件>`（逐文件纯函数驱动）

```
KOTLIN-LINT-PURE: PURE-PASS（12 个文件，S1/S2/S3/S4/S6 + 超档纯函数复核）
PURE_RC=0
```

取证说明：本仓满槽并发下 lint 主流程需全仓建声明表，前台单次撞超时——`timeout 90 python3 data_scripts/kotlin-syntax-lint.py <12 文件>` 返回 `MAIN_LINT_RC=124`（与前科一致，不谎报全量 PASS）。按派单提示改逐文件驱动（`/tmp/w534_lint.py` 调 `check_balance` / `check_cond_trailing_comma` / `check_template_glued_cjk` / `check_inline_hex` / `check_internal_import` / `check_style_only_params` / `check_new_oversized`），12 文件括号配平、无条件尾逗号、无 `$ident` 粘连汉字、无 ui 裸色值、无 internal import、无 fontFamily 误挂 BasicText/Text、无超档文件，无 FAIL 行。未覆盖：依赖全仓声明表的分支（`check_import_package` / `check_symbol_origin` / `check_unit_ext_import` / `check_visibility`）本轮未跑，留云端 CI。另补扫 Float/Double 混算：代码内浮点常量统一 `f` 后缀，无 `/ 1.0`、`* 0.5`、`min(1.0, x)` 形态；`check-float-double-mix.py` 只扫 `app/src/main/java/.../contract/*.kt`，core 三包不在其扫描范围。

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

12 件全部 IN-BAND（Host 物理 248-249；Model 物理 72；Stats 物理 35；Test 物理 174-186），无超档。

## §5 二阶三阶影响、反例边界与认知成本

### 二阶三阶影响

- 降级锁存粘性：clamped / broken / ashed / dusty 一旦发生，`degraded` 置位后保持，须 `Reset` 才清；后续参数回到良好区间，阶段仍为 Degraded。这与仓内既有 host 三包同一模型，避免各包阶段语义分叉。二阶影响：上层若把 Degraded 当「当前仍坏」展示，会看到恢复后仍挂降级标；接线单需以 Reset 或显式恢复事件清锁存。
- 幂等比对用钳制前原始值：重交一个被钳回的原始值（如越界下限两次），优先记 clamped 而不是 idempotent；避免「钳制后相等」被误读成无操作。三阶影响：统计口径里 clamped 与 idempotent 互斥，观测打点不可相加解读为两类独立事件。
- 非有限输入进 Failed 后不再接收动作（A 系数入口、B 纯度入口可达）：NaN / 无穷大直接 `fail()`，后续事件一律 REJECTED；防止脏浮点参与归一计算产出 NaN 过渡污染快照。二阶影响：Failed 是终态，只能靠 Reset 回到 Empty，接线侧需提供复位入口。
- 空态闸门：第一字段（波峰 / 纯度 / 格层）未设时，第二字段动作被拒并保持 Empty；防止半套参数算出无意义归一值。
- A/B 混合类型入口：A 波峰 Int、系数 Float；B 纯度 Float、次数 Int；有限值校验只挂在浮点 setter。三阶影响是后续若给 Int 字段补浮点入口，须先补有限值校验再激活 `fail()`，不要直接复用浮点分支的 NaN 语义。
- C 预留 Failed 分支：Int 输入恒有限，当前无触发路径；三阶影响是若后续在 C 包新增浮点事件，须先补有限值校验再激活 `fail()`。

### 反例边界（≥3）

1. 阈值严格不等：断续 `系数 > 0.8f`、发灰 `次数 < 30`、积尘 `箱笼 > 150`，贴边值（系数 0.8、次数 30、箱笼 150）不判坏；测试分别锁定 A `0.8 不断续`、B `30 不发灰`、C `150 不积尘`；若未来把比较改成 `≤` / `≥` / 不等号翻转，这三条边界用例翻转。
2. 上下限钳制 inclusive：低于下限钳到下限、高于上限钳到上限，贴边值不计 clamped；越界与贴边是两类不同路径。区间：A 波峰 [2,40] / 系数 [0,1]，B 纯度 [0,1] / 次数 [0,300]，C 格层 [1,10] / 箱笼 [0,200]。
3. 空态先设第二字段：未设第一字段时发第二字段事件，快照保持 Empty、计 rejected，不写默认规格之外的值（A SetAsymmetry、B SetPounds、C SetChests 各一条用例锁定）。
4. Failed 后事件（A 系数入口、B 纯度入口）：进入 Failed 后再发任何 Set 事件均 REJECTED，`reason` 保留首个非有限输入的描述；C 无此路径，预留未测。
5. Reset 保留累计统计：复位回 Empty，但 `eventTotal` 等计数不清零；空统计 `Empty` 全零，避免 0 被误读成跑过一趟无收口。
6. 浮点等值：同参幂等用原始值 `==` 比对；归一后的 undulation / blackness / access 只在测试里以 1e-3 / 1e-4 容差断言，不做严格等值。
7. 上限仍判坏：C 箱笼钳到上限 200 仍 > 150，判积尘；钳制归钳制、积尘归积尘，两条判定独立，不因被钳回就豁免坏标记。

### 认知成本

- 三包结构同构：Spec / State / Event(sealed) / Mark / Stage / Host / Stats 七件套，新接手者读懂一包即可类推另两包；Host 内迁移顺序统一为「事件总数 → Failed/空态拒入 → 有限值校验（仅浮点入口）→ 钳制 → 幂等比对 → 分支计数 → 刷新阶段 → 发布快照」。
- 命名前缀不同形：目录前缀为 `shelfnebuly / inksoot / readingapotheca`，包内领域前缀为 `Nebuly / Soot / Apotheca`（Host/Stats/Event 用目录前缀，Spec/State/Mark/Stage 用领域前缀）；对照见 §2 锚点表，跨包引用时需按表核对，避免望文生义拼错符号名。
- 统计字段按包取子集：A `brokenCount`、B `ashedCount`、C `dustyCount`，其余 eventTotal / rejectedCount / clampedCount / idempotentCount / successCount 三包同名同义。

## §6 未验证项

- 编译与单测执行留云端 CI：沙箱禁本地编译（gradlew / gradle / javac / kotlinc 一次未跑），类型解析、可空性、sealed `when` 穷尽性、JUnit 运行期红绿与 50 条断言期望值待测试轮验。
- 静态闸覆盖不到：真类型推断、重载绑定、泛型约束、符号来源表与包归属，只有云端 clean 编译 + `testAppDebugUnitTest` 能判。
- 接线另单：本层尚无 app/main 生产调用方；orphan 默认根不覆盖 core 目录，接线后回扫静态引用。

## §7 交接

1. 三包 Host 尚未接线；后续视觉层 / 装配单接入时分别订阅 `ShelfnebulyHost` / `InksootHost` / `ReadingapothecaHost`，事件入口统一为 `dispatch(event)`，只读消费 `state` / `stage` / `lastMark` / `stats`。
2. 统计口径与观测打点对齐 §2 末段；`snapshot()` 键名稳定，勿在接线侧改名。
3. 本单未碰避让清单与工作区既有未提交改动；三包之间无 import，后续若需共享规则应下沉公共件，不得反向依赖其他 host 子包。
4. C 的 Failed 预留分支见 §8 第 1 条，激活前先裁输入类型。

## §8 新发现问题

- C `fail()` / `INVALID` / `Failed` 为预留收口，当前无公共输入可达：字段恒为 Int，不存在 NaN / 无穷大入口。｜处置：已处置（Model/Host KDoc 注明预留；与仓内 readingbibliotheca 同一做法；后续若接入浮点事件再补有限值校验）。
- lint 脚本全仓建声明表在满槽并发下前台易超时（本轮 `MAIN_LINT_RC=124` 复现）：本轮逐文件 S1/S2/S3/S4/S6 + 超档纯函数复核返回 PURE-PASS，未撞超时；表依赖分支本轮未覆盖。｜处置：已入队（后续可考虑声明表落盘缓存，避免每次进程重建）。
- 三包含义阈值分散在各 Host 私有伴生常量（0.8f / 30 / 150 与各区间边界），无集中阈值表；后续若要调参需逐包改常量。｜处置：已入队（达到三包以上同构件后再抽公共阈值件，避免过早抽象）。
- 目录前缀与领域前缀不同形（`readingapotheca` vs `Apotheca`、`inksoot` vs `Soot`、`shelfnebuly` vs `Nebuly`），跨包拼接符号名有拼错风险。｜处置：已处置（§2 锚点表 + §5 认知成本段已写明对照；后续新包沿用同一约定并在派单里注明）。
- A/B 包字段 Int/Float 混合、C 全包 Int，有限值校验只落在浮点入口；三包 Host 代码结构同构但入口类型不一致，接线时勿把 A/B 的 NaN 分支套到 C。｜处置：已处置（§5 二阶末条 + §2 口径补充已注明；C 预留分支待裁）。
- `check-float-double-mix.py` 只扫 `app/.../contract/*.kt`，core 契约层三包不在其守卫范围；Float/Double 混算本轮靠人工逐条核对常量 `f` 后缀与 §4 S1/S2/S4 兜底。｜处置：已入队（后续可评估把守卫根扩到 core/host，或在编译闸补一条混算规则）。
- 本单三包目录名互不构成前缀包含，目录层 / HEAD 层 grep 未出现子串误命中；后续派单命名仍应避开前缀包含关系（既往 `readingcella` / `readingcellarium` 曾误命中）。｜处置：已处置（§3 第 1/4/5 层已注明本单无过滤口径；命名规则沉淀入派单检查项）。

域: core/host/{shelfnebuly,inksoot,readingapotheca}
未验证: 编译+单测，待 green-next
state: 待验
RECEIPT: W534 | 新建 12 | 测试 50 条 | 判废 0 | 对照组 0
