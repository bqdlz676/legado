# 写码-W530 批单：shelfacroter / inkwoad / readingbibliotheca

## §1 范围

- 派单 W530：新建 12 个纯 JVM Kotlin 文件，三包 ×（Model / Host / Stats / Test），三包互不 import，仅用 kotlin 标准库 + org.junit；禁 android / androidx / java.io / java.nio / 系统时钟；单文件 ≤600 行；每包 ≥11 条 @Test；禁 @Ignore 与占位断言。
- 包 A `core/src/main/java/io/legado/app/core/host/shelfacroter/`：山花角饰（acroter），按饰高与翼展算收顶尖势与是否失衡。
- 包 B `core/src/main/java/io/legado/app/core/host/inkwoad/`：菘蓝墨（woad），按发酵天数与石灰比例算靛蓝深度与是否发绿。
- 包 C `core/src/main/java/io/legado/app/core/host/readingbibliotheca/`：阅读书库（bibliotheca），按廊架总长与目录册数算索书效率与是否混乱。
- 未改既有文件；未碰避让清单（core/host 其他子目录、core/text/layout、core/bubble、core/chronicle、core/a2、help/*、.gitignore、assets、ForceLayout.kt、docs 既有件）；未本地编译、未 git 写操作、未联网。
- 新建 12 件，合计 1630 行；测试 51 条（A 17、B 17、C 17）。

### 件清单与物理行数

生产件：
1. `shelfacroter/ShelfacroterModel.kt`（72 行）：`AcroterSpec` / `AcroterState` / `ShelfacroterEvent` / `ShelfacroterMark` / `ShelfacroterStage`。
2. `shelfacroter/ShelfacroterHost.kt`（254 行）：山花角饰状态机迁移器。
3. `shelfacroter/ShelfacroterStats.kt`（35 行）：计数只读快照 + `Empty` 兜底。
4. `inkwoad/InkwoadModel.kt`（72 行）：`WoadSpec` / `WoadState` / `InkwoadEvent` / `InkwoadMark` / `InkwoadStage`。
5. `inkwoad/InkwoadHost.kt`（250 行）：菘蓝墨状态机迁移器。
6. `inkwoad/InkwoadStats.kt`（35 行）：计数只读快照 + `Empty` 兜底。
7. `readingbibliotheca/ReadingbibliothecaModel.kt`（72 行）：`BibliothecaSpec` / `BibliothecaState` / `ReadingbibliothecaEvent` / `ReadingbibliothecaMark` / `ReadingbibliothecaStage`。
8. `readingbibliotheca/ReadingbibliothecaHost.kt`（246 行）：阅读书库状态机迁移器。
9. `readingbibliotheca/ReadingbibliothecaStats.kt`（35 行）：计数只读快照 + `Empty` 兜底。

测试件：
10. `shelfacroter/ShelfacroterHostTest.kt`（186 行，17 @Test）。
11. `inkwoad/InkwoadHostTest.kt`（188 行，17 @Test）。
12. `readingbibliotheca/ReadingbibliothecaHostTest.kt`（185 行，17 @Test）。

## §2 契约（判据 ↔ 文件:行）

### 包 A shelfacroter（Host：`core/src/main/java/io/legado/app/core/host/shelfacroter/ShelfacroterHost.kt`）

- ① ornamentHeightMm 钳到 [20, 320]，越界计 clamped：常量 `HEIGHT_MIN/HEIGHT_MAX` Host.kt:21、24；钳制判定 Host.kt:133、`coerceIn` Host.kt:134。
- ② spreadMm 钳到 [20, 260]，越界计 clamped：常量 `SPREAD_MIN/SPREAD_MAX` Host.kt:33、36；钳制判定 Host.kt:174、`coerceIn` Host.kt:175。
- ③ apex = min(1, 饰高/320×0.6 + 翼展/260×0.4)，钳到 [0,1]：Host.kt:199-203 `recomputeApex()`（基准 HEIGHT_BASE:27 / SPREAD_BASE:39，权重 HEIGHT_WEIGHT:30 / SPREAD_WEIGHT:42；顶势回写 Host.kt:203）。
- ④ ornamentHeightMm > spreadMm×2f 时 unbalanced=true 计 unbalanced：倍数 `UNBALANCE_SPREAD_MULT` Host.kt:51；判定 Host.kt:139（饰高事件回读）、Host.kt:179（翼展事件主判）；快照置位 Host.kt:250。
- ⑤ 同高同展幂等计 idempotent：原始值留档 Host.kt:97、100；分支 Host.kt:126、167。
- ⑥ 四态 Ready / Degraded（clamped/unbalanced）/ Empty（未设饰高）/ Failed：`refreshStage()` Host.kt:222-227；Stage 枚举 Model.kt:67。
- 模型锚点：`AcroterSpec` Model.kt:14；`AcroterState` Model.kt:26；`ShelfacroterEvent` Model.kt:33（`SetHeight` :36、`SetSpread` :39、`Reset` data object :42）；`ShelfacroterMark` Model.kt:46。
- 统计锚点：`snapshot()` Stats.kt:22；`companion object { val Empty }` Stats.kt:33。

### 包 B inkwoad（Host：`core/src/main/java/io/legado/app/core/host/inkwoad/InkwoadHost.kt`）

- ① fermentDays 钳到 [1, 30]，越界计 clamped：常量 `DAYS_MIN/DAYS_MAX` Host.kt:21、24；钳制判定 Host.kt:129、`coerceIn` Host.kt:130。
- ② limeRatio 钳到 [0, 0.5]，越界计 clamped：常量 `LIME_MIN/LIME_MAX` Host.kt:33、36；钳制判定 Host.kt:170、`coerceIn` Host.kt:171。
- ③ indigo = min(1, 天数/30×0.6 + 石灰/0.5×0.4)，钳到 [0,1]：Host.kt:195-199 `recomputeIndigo()`（基准 DAYS_BASE:27 / LIME_BASE:39，权重 DAYS_WEIGHT:30 / LIME_WEIGHT:42；靛蓝回写 Host.kt:199）。
- ④ limeRatio > 0.35f 时 greened=true 计 greened：阈值 `GREEN_GATE` Host.kt:51；判定 Host.kt:135（天数事件回读）、Host.kt:175（石灰事件主判）；快照置位 Host.kt:246。
- ⑤ 同天同灰幂等计 idempotent：原始值留档 Host.kt:97、100；分支 Host.kt:122、163。
- ⑥ 四态 Ready / Degraded（clamped/greened）/ Empty（未设发酵）/ Failed：`refreshStage()` Host.kt:218-223；Stage 枚举 Model.kt:67。
- 模型锚点：`WoadSpec` Model.kt:14；`WoadState` Model.kt:26；`InkwoadEvent` Model.kt:33（`SetDays` :36、`SetLime` :39、`Reset` :42）；`InkwoadMark` Model.kt:46。
- 统计锚点：`snapshot()` Stats.kt:22；`Empty` Stats.kt:33。

### 包 C readingbibliotheca（Host：`core/src/main/java/io/legado/app/core/host/readingbibliotheca/ReadingbibliothecaHost.kt`）

- ① shelfRunM 钳到 [10, 300]，越界计 clamped：常量 `RUN_MIN/RUN_MAX` Host.kt:21、24；钳制判定 Host.kt:129、`coerceIn` Host.kt:130。
- ② catalogVolumeCount 钳到 [100, 20000]，越界计 clamped：常量 `VOL_MIN/VOL_MAX` Host.kt:33、36；钳制判定 Host.kt:166、`coerceIn` Host.kt:167。
- ③ efficiency = min(1, 廊架/300×0.5 + 册数/20000×0.5)，钳到 [0,1]：Host.kt:191-195 `recomputeEfficiency()`（基准 RUN_BASE:27 / VOL_BASE:39，权重 RUN_WEIGHT:30 / VOL_WEIGHT:42；效率回写 Host.kt:195）。
- ④ catalogVolumeCount > 15000 时 disordered=true 计 disordered：阈值 `DISORDER_GATE` Host.kt:51；判定 Host.kt:135（廊架事件回读）、Host.kt:171（册数事件主判）；快照置位 Host.kt:242。
- ⑤ 同架同册幂等计 idempotent：原始值留档 Host.kt:97、100；分支 Host.kt:122、159。
- ⑥ 四态 Ready / Degraded（clamped/disordered）/ Empty（未设廊架）/ Failed：`refreshStage()` Host.kt:214-219；Stage 枚举 Model.kt:67。
- 模型锚点：`BibliothecaSpec` Model.kt:14；`BibliothecaState` Model.kt:26；`ReadingbibliothecaEvent` Model.kt:33（`SetRun` :36、`SetVolumes` :39、`Reset` :42）；`ReadingbibliothecaMark` Model.kt:46。
- 统计锚点：`snapshot()` Stats.kt:22；`Empty` Stats.kt:33。

### 口径补充

- 钳制计数只在成功路径记一次；A 包两字段均为 Float，NaN / 无穷大直接进 Failed（`fail()` A Host.kt:239），不计 clamped；B 包仅石灰比例为浮点，NaN / 无穷大在 `onSetLime` 进 Failed（`fail()` B Host.kt:235），天数恒 Int 无非法入口；空态下第二字段动作被拒（`reject()` A Host.kt:233、B Host.kt:229、C Host.kt:225），不计成功。
- C 包两字段恒为 Int，`fail()` / `INVALID` / `Failed` 为对齐三包四态契约的预留收口，当前公共事件不可达（KDoc 已注明）。
- Stats 为 data class，未手写 `copy/equals/hashCode/toString`；伴生对象只放 `val Empty`，无嵌套类。
- 测试 import 的 Host 类名与 main 的 `class ShelfacroterHost` / `class InkwoadHost` / `class ReadingbibliothecaHost` 逐字一致；`Reset` 以 `XxxEvent.Reset`（不带括号）引用。

## §3 查重五层（命令原文 + 输出）

1. 目录层：`find core app -type d | grep -iE 'shelfacroter|inkwoad|readingbibliotheca'`

```
core/src/main/java/io/legado/app/core/host/inkwoad
core/src/main/java/io/legado/app/core/host/readingbibliotheca
core/src/main/java/io/legado/app/core/host/shelfacroter
core/src/test/java/io/legado/app/core/host/inkwoad
core/src/test/java/io/legado/app/core/host/readingbibliotheca
core/src/test/java/io/legado/app/core/host/shelfacroter
```

六条均为本单新建 main/test 目录；无既有兄弟包子串命中。

2. 类名层：`grep -rn 'class ShelfacroterHost\|class InkwoadHost\|class ReadingbibliothecaHost\|class AcroterSpec\|class WoadSpec\|class BibliothecaSpec' core/src app/src`

```
core/src/main/java/io/legado/app/core/host/inkwoad/InkwoadHost.kt:17:class InkwoadHost {
core/src/main/java/io/legado/app/core/host/inkwoad/InkwoadModel.kt:14:data class WoadSpec(
core/src/main/java/io/legado/app/core/host/readingbibliotheca/ReadingbibliothecaHost.kt:17:class ReadingbibliothecaHost {
core/src/main/java/io/legado/app/core/host/readingbibliotheca/ReadingbibliothecaModel.kt:14:data class BibliothecaSpec(
core/src/main/java/io/legado/app/core/host/shelfacroter/ShelfacroterHost.kt:17:class ShelfacroterHost {
core/src/main/java/io/legado/app/core/host/shelfacroter/ShelfacroterModel.kt:14:data class AcroterSpec(
core/src/test/java/io/legado/app/core/host/inkwoad/InkwoadHostTest.kt:16:class InkwoadHostTest {
core/src/test/java/io/legado/app/core/host/readingbibliotheca/ReadingbibliothecaHostTest.kt:16:class ReadingbibliothecaHostTest {
core/src/test/java/io/legado/app/core/host/shelfacroter/ShelfacroterHostTest.kt:16:class ShelfacroterHostTest {
```

命中全部落在本单 12 文件内。

3. 公开符号层：`grep -rn 'ShelfacroterHost\|InkwoadHost\|ReadingbibliothecaHost\|AcroterSpec\|AcroterState\|WoadSpec\|WoadState\|BibliothecaSpec\|BibliothecaState\|ShelfacroterEvent\|InkwoadEvent\|ReadingbibliothecaEvent\|ShelfacroterMark\|InkwoadMark\|ReadingbibliothecaMark\|ShelfacroterStage\|InkwoadStage\|ReadingbibliothecaStage\|ShelfacroterStats\|InkwoadStats\|ReadingbibliothecaStats' core/src app/src | grep -v 'host/shelfacroter/\|host/inkwoad/\|host/readingbibliotheca/'`

```
（0 行，rc=1）
```

本三包目录之外无任何公开符号命中。

4. HEAD 跟踪层：`git ls-tree -r --name-only HEAD | grep -E 'host/shelfacroter/|host/inkwoad/|host/readingbibliotheca/|Shelfacroter|Inkwoad|Readingbibliotheca'`

```
（0 行，rc=1）
```

5. green 分支层：`git ls-tree -r --name-only origin/green | grep -E 'host/shelfacroter/|host/inkwoad/|host/readingbibliotheca/|Shelfacroter|Inkwoad|Readingbibliotheca'`

```
（0 行，rc=1）
```

`origin/green` 分支存在（17679 个跟踪文件），命中为 0 属真无重复，非分支缺失空判。

## §4 四闸末行原文

1. `python3 /tmp/w530_lint.py <12 文件>`（逐文件纯函数驱动）

```
KOTLIN-LINT-PURE: PURE-PASS（12 个文件，S1/S2/S3/S4/S5/S6 + 超档纯函数复核）
PURE_RC=0
```

取证说明：本仓满槽并发下 lint 主流程需全仓建声明表，前台单次撞超时——`timeout 90 python3 data_scripts/kotlin-syntax-lint.py <12 文件>` 返回 `MAIN_LINT_RC=124`（与前科一致，不谎报全量 PASS）。按派单提示改逐文件驱动（`/tmp/w530_lint.py` 调 `check_balance` / `check_cond_trailing_comma` / `check_template_glued_cjk` / `check_inline_hex` / `check_internal_import` / `check_style_only_params` / `check_new_oversized`），12 文件括号配平、无条件尾逗号、无 `$ident` 粘连汉字、无 ui 裸色值、无 internal import、无 fontFamily 误挂 BasicText/Text、无超档文件，无 FAIL 行。未覆盖：依赖全仓声明表的分支（`check_import_package` / `check_symbol_origin` / `check_unit_ext_import` / `check_visibility`）本轮未跑，留云端 CI。另补扫 Float/Double 混算：代码内浮点常量统一 `f` 后缀，无 `/ 1.0`、`* 0.5`、`min(1.0, x)` 形态；`check-float-double-mix.py` 只扫 `app/src/main/java/.../contract/*.kt`，core 三包不在其扫描范围。

2. `python3 data_scripts/check-core-purity.py`

```
✓ core 纯净：3901 个 .kt 无平台/androidx 与 ui 反向依赖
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

12 件全部 IN-BAND（Host 物理 246-254；Model 物理 72；Stats 物理 35；Test 物理 185-188）。

## §5 二阶三阶影响、反例边界与认知成本

### 二阶三阶影响

- 降级锁存粘性：clamped / unbalanced / greened / disordered 一旦发生，`degraded` 置位后保持，须 `Reset` 才清；后续参数回到良好区间，阶段仍为 Degraded。这与仓内既有 host 三包同一模型，避免各包阶段语义分叉。二阶影响：上层若把 Degraded 当「当前仍坏」展示，会看到恢复后仍挂降级标；接线单需以 Reset 或显式恢复事件清锁存。
- 幂等比对用钳制前原始值：重交一个被钳回的原始值（如越界下限两次），优先记 clamped 而不是 idempotent；避免「钳制后相等」被误读成无操作。三阶影响：统计口径里 clamped 与 idempotent 互斥，观测打点不可相加解读为两类独立事件。
- 非有限输入进 Failed 后不再接收动作（A 全包 + B 包石灰入口可达）：NaN / 无穷大直接 `fail()`，后续事件一律 REJECTED；防止脏浮点参与归一计算产出 NaN 过渡污染快照。二阶影响：Failed 是终态，只能靠 Reset 回到 Empty，接线侧需提供复位入口。
- 空态闸门：第一字段（饰高 / 天数 / 廊架）未设时，第二字段动作被拒并保持 Empty；防止半套参数算出无意义归一值。
- B 包混合类型入口：天数 Int、石灰 Float，有限值校验只挂在石灰 setter；三阶影响是后续若给天数补浮点入口，须先补有限值校验再激活 `fail()`，不要直接复用石灰分支的 NaN 语义。
- C 预留 Failed 分支：Int 输入恒有限，当前无触发路径；三阶影响是若后续在 C 包新增浮点事件，须先补有限值校验再激活 `fail()`。

### 反例边界（≥3）

1. 阈值严格不等：失衡 `饰高 > 翼展×2`、发绿 `石灰 > 0.35f`、混乱 `册数 > 15000`，贴边值（翼展恰为饰高一半、石灰 0.35、册数 15000）不判坏；测试分别锁定 A `30×2=60 不失衡`、B `0.35 不发绿`、C `15000 不混乱`；若未来把比较改成 `≤` / `≥` / 不等号翻转，这三条边界用例翻转。
2. 上下限钳制 inclusive：低于下限钳到下限、高于上限钳到上限，贴边值不计 clamped；越界与贴边是两类不同路径。区间：A 饰高 [20,320] / 翼展 [20,260]，B 天数 [1,30] / 石灰 [0,0.5]，C 廊架 [10,300] / 册数 [100,20000]。
3. 空态先设第二字段：未设第一字段时发第二字段事件，快照保持 Empty、计 rejected，不写默认规格之外的值（A SetSpread、B SetLime、C SetVolumes 各一条用例锁定）。
4. Failed 后事件（A 全包、B 石灰入口）：进入 Failed 后再发任何 Set 事件均 REJECTED，`reason` 保留首个非有限输入的描述；C 无此路径，预留未测。
5. Reset 保留累计统计：复位回 Empty，但 `eventTotal` 等计数不清零；空统计 `Empty` 全零，避免 0 被误读成跑过一趟无收口。
6. 浮点等值：同参幂等用原始值 `==` 比对；归一后的 apex / indigo / efficiency 只在测试里以 1e-4 容差断言，不做严格等值。
7. 上限仍判坏：C 册数钳到上限 20000 仍 > 15000，判混乱；测试锁定「钳制归钳制、混乱归混乱」两条判定独立，不因被钳回就豁免坏标记。

### 认知成本

- 三包结构同构：Spec / State / Event(sealed) / Mark / Stage / Host / Stats 七件套，新接手者读懂一包即可类推另两包；Host 内迁移顺序统一为「事件总数 → Failed/空态拒入 → 有限值校验（仅浮点入口）→ 钳制 → 幂等比对 → 分支计数 → 刷新阶段 → 发布快照」。
- 命名前缀不同形：目录前缀为 `shelfacroter / inkwoad / readingbibliotheca`，包内领域前缀为 `Acroter / Woad / Bibliotheca`（Host/Stats/Event 用目录前缀，Spec/State/Mark/Stage 用领域前缀）；对照见 §2 锚点表，跨包引用时需按表核对，避免望文生义拼错符号名。
- 统计字段按包取子集：A `unbalancedCount`、B `greenedCount`、C `disorderedCount`，其余 eventTotal / rejectedCount / clampedCount / idempotentCount / successCount 三包同名同义。

## §6 未验证项

- 编译与单测执行留云端 CI：沙箱禁本地编译（gradlew / gradle / javac / kotlinc 一次未跑），类型解析、可空性、sealed `when` 穷尽性、JUnit 运行期红绿与 51 条断言期望值待测试轮验。
- 静态闸覆盖不到：真类型推断、重载绑定、泛型约束、符号来源表与包归属，只有云端 clean 编译 + `testAppDebugUnitTest` 能判。
- 接线另单：本层尚无 app/main 生产调用方；orphan 默认根不覆盖 core 目录，接线后回扫静态引用。

## §7 交接

1. 三包 Host 尚未接线；后续视觉层 / 装配单接入时分别订阅 `ShelfacroterHost` / `InkwoadHost` / `ReadingbibliothecaHost`，事件入口统一为 `dispatch(event)`，只读消费 `state` / `stage` / `lastMark` / `stats`。
2. 统计口径与观测打点对齐 §2 末段；`snapshot()` 键名稳定，勿在接线侧改名。
3. 本单未碰避让清单与工作区既有未提交改动；三包之间无 import，后续若需共享规则应下沉公共件，不得反向依赖其他 host 子包。
4. C 的 Failed 预留分支见 §8 第 1 条，激活前先裁输入类型。

## §8 新发现问题

- C `fail()` / `INVALID` / `Failed` 为预留收口，当前无公共输入可达：字段恒为 Int，不存在 NaN / 无穷大入口。｜处置：已处置（Model/Host KDoc 注明预留；与仓内 readingcella 同一做法；后续若接入浮点事件再补有限值校验）。
- lint 脚本全仓建声明表在满槽并发下前台易超时（本轮 `MAIN_LINT_RC=124` 复现）：本轮逐文件 S1/S2/S3/S4/S5/S6 + 超档纯函数复核返回 PURE-PASS，未撞超时；表依赖分支本轮未覆盖。｜处置：已入队（后续可考虑声明表落盘缓存，避免每次进程重建）。
- 三包含义阈值分散在各 Host 私有伴生常量（0.35f / 15000 / 2f 倍数与各区间边界），无集中阈值表；后续若要调参需逐包改常量。｜处置：已入队（达到三包以上同构件后再抽公共阈值件，避免过早抽象）。
- 目录前缀与领域前缀不同形（`readingbibliotheca` vs `Bibliotheca`、`inkwoad` vs `Woad`、`shelfacroter` vs `Acroter`），跨包拼接符号名有拼错风险。｜处置：已处置（§2 锚点表 + §5 认知成本段已写明对照；后续新包沿用同一约定并在派单里注明）。
- B 包字段 Int/Float 混合、A 全包 Float、C 全包 Int，有限值校验只落在浮点入口；三包 Host 代码结构同构但入口类型不一致，接线时勿把 A/B 的 NaN 分支套到 C。｜处置：已处置（§5 二阶末条 + §2 口径补充已注明；C 预留分支待裁）。
- `check-float-double-mix.py` 只扫 `app/.../contract/*.kt`，core 契约层三包不在其守卫范围；Float/Double 混算本轮靠人工逐条核对常量 `f` 后缀与 §4 S1/S2/S4 兜底。｜处置：已入队（后续可评估把守卫根扩到 core/host，或在编译闸补一条混算规则）。
- 本单三包目录名互不构成前缀包含，目录层 / HEAD 层 grep 未出现子串误命中；后续派单命名仍应避开前缀包含关系（既往 `readingcella` / `readingcellarium` 曾误命中）。｜处置：已处置（§3 第 1/4/5 层已注明本单无过滤口径；命名规则沉淀入派单检查项）。

域: core/host/{shelfacroter,inkwoad,readingbibliotheca}
未验证: 编译+单测，待 green-next
state: 待验
RECEIPT: W530 | 新建 12 | 测试 51 条 | 判废 0 | 对照组 0
