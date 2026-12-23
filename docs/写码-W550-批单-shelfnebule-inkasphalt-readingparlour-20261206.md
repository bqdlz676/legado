# 写码-W550 批单：shelfnebule / inkasphalt / readingparlour

## §1 范围

- 派单 W550：新建 12 个纯 JVM Kotlin 文件，三包 ×（Model / Host / Stats / Test），三包互不 import，仅用 kotlin 标准库 + org.junit；禁 android / androidx / java.io / java.nio / 系统时钟；每包 ≥11 条 @Test；禁 @Ignore 与占位断言。
- 包 A `core/src/main/java/io/legado/app/core/host/shelfnebule/`：波形线（nebule），按波齿数与波深算线脚起伏与是否呆板。
- 包 B `core/src/main/java/io/legado/app/core/host/inkasphalt/`：地沥青（asphalt），按沥青纯度与研磨目数算墨色沉厚与是否起霜。
- 包 C `core/src/main/java/io/legado/app/core/host/readingparlour/`：会客室（parlour），按座椅数与茶叙时数算谈兴与是否冷场。
- 未改既有文件；未碰避让清单（core/host 其他子目录、core/text/layout、core/bubble、core/chronicle、core/a2、help/*、.gitignore、assets、ForceLayout.kt、docs 既有件）；未本地编译、未 git 写操作、未联网。
- 开工前已 `git ls-files "core/src/*/java/io/legado/app/core/host/<包名>/*"` 三包各查一遍，0 命中；磁盘目录亦不存在，无撞名覆盖。
- 新建 12 件，合计 1660 物理行；测试 52 条（A 18、B 18、C 16）。

### 件清单与物理行数

生产件：
1. `shelfnebule/ShelfnebuleModel.kt`（72 行）：`NebuleSpec` / `NebuleState` / `ShelfnebuleEvent` / `ShelfnebuleMark` / `ShelfnebuleStage`。
2. `shelfnebule/ShelfnebuleHost.kt`（255 行）：波形线状态机迁移器。
3. `shelfnebule/ShelfnebuleStats.kt`（35 行）：计数只读快照 + `Empty` 兜底。
4. `inkasphalt/InkasphaltModel.kt`（72 行）：`AsphaltSpec` / `AsphaltState` / `InkasphaltEvent` / `InkasphaltMark` / `InkasphaltStage`。
5. `inkasphalt/InkasphaltHost.kt`（254 行）：地沥青状态机迁移器。
6. `inkasphalt/InkasphaltStats.kt`（35 行）：计数只读快照 + `Empty` 兜底。
7. `readingparlour/ReadingparlourModel.kt`（72 行）：`ParlourSpec` / `ParlourState` / `ReadingparlourEvent` / `ReadingparlourMark` / `ReadingparlourStage`。
8. `readingparlour/ReadingparlourHost.kt`（256 行）：会客室状态机迁移器。
9. `readingparlour/ReadingparlourStats.kt`（35 行）：计数只读快照 + `Empty` 兜底。

测试件：
10. `shelfnebule/ShelfnebuleHostTest.kt`（200 行，18 @Test）。
11. `inkasphalt/InkasphaltHostTest.kt`（196 行，18 @Test）。
12. `readingparlour/ReadingparlourHostTest.kt`（178 行，16 @Test）。

## §2 契约（判据 ↔ 文件:行）

### 包 A shelfnebule（Host：`core/src/main/java/io/legado/app/core/host/shelfnebule/ShelfnebuleHost.kt`）

- ① toothCount 钳到 [6, 60]，越界计 clamped：常量 `TOOTH_MIN/TOOTH_MAX` Host.kt:27、30；钳制判定 Host.kt:135、`coerceIn` Host.kt:136。
- ② waveDepthMm 钳到 [0, 12]，越界计 clamped：常量 `DEPTH_MIN/DEPTH_MAX` Host.kt:39、42；钳制判定 Host.kt:177、`coerceIn` Host.kt:178。
- ③ undulation = min(1, 齿/60×0.5 + 深/12×0.5)，钳到 [0,1]：Host.kt:200-204 `recomputeUndulation()`（基准 TOOTH_BASE:33 / DEPTH_BASE:45，权重 TOOTH_WEIGHT:36 / DEPTH_WEIGHT:48；起伏回写 Host.kt:204）。
- ④ waveDepthMm < 2 时 dull=true 计 dull：阈值 `DULL_GATE` Host.kt:57；判定 Host.kt:182（波深事件主判）、Host.kt:142（波齿事件回读）；快照置位 Host.kt:251。
- ⑤ 同齿同深幂等计 idempotent：原始值留档 Host.kt:103、106；分支 Host.kt:128、170。
- ⑥ 四态 Ready / Degraded（clamped / dull）/ Empty（未设波齿）/ Failed：`refreshStage()` Host.kt:223-231；Stage 枚举 Model.kt:67。
- 模型锚点：`NebuleSpec` Model.kt:14；`NebuleState` Model.kt:26；`ShelfnebuleEvent` Model.kt:33（`SetTeeth` :36、`SetDepth` :39、`Reset` data object :42）；`ShelfnebuleMark` Model.kt:46。
- 统计锚点：`snapshot()` Stats.kt:22；`companion object { val Empty }` Stats.kt:33。

### 包 B inkasphalt（Host：`core/src/main/java/io/legado/app/core/host/inkasphalt/InkasphaltHost.kt`）

- ① purity 钳到 [0, 1]，越界计 clamped：常量 `PURITY_MIN/PURITY_MAX` Host.kt:27、30；钳制判定 Host.kt:136、`coerceIn` Host.kt:137。
- ② grindMesh 钳到 [80, 600]，越界计 clamped：常量 `MESH_MIN/MESH_MAX` Host.kt:36、39；钳制判定 Host.kt:179、`coerceIn` Host.kt:180。
- ③ depth = min(1, 纯度×0.7 + 目/600×0.3)，钳到 [0,1]：Host.kt:199-203 `recomputeDepth()`（基准 MESH_BASE:42，权重 PURITY_WEIGHT:33 / MESH_WEIGHT:45；沉厚回写 Host.kt:203）。
- ④ purity > 0.9 时 bloom=true 计 bloom：阈值 `BLOOM_GATE` Host.kt:54；判定 Host.kt:142（纯度事件主判）、Host.kt:185（目数事件回读）。
- ⑤ 同比同目幂等计 idempotent：原始值留档 Host.kt:100、103；分支 Host.kt:129、172。
- ⑥ 四态 Ready / Degraded（clamped / bloom）/ Empty（未设纯度）/ Failed：`refreshStage()` Host.kt:222-228；Stage 枚举 Model.kt:67。
- 模型锚点：`AsphaltSpec` Model.kt:14；`AsphaltState` Model.kt:26；`InkasphaltEvent` Model.kt:33（`SetPurity` :36、`SetMesh` :39、`Reset` :42）；`InkasphaltMark` Model.kt:46。
- 统计锚点：`snapshot()` Stats.kt:22；`Empty` Stats.kt:33。

### 包 C readingparlour（Host：`core/src/main/java/io/legado/app/core/host/readingparlour/ReadingparlourHost.kt`）

- ① chairs 钳到 [2, 24]，越界计 clamped：常量 `CHAIR_MIN/CHAIR_MAX` Host.kt:30、33；钳制判定 Host.kt:138、`coerceIn` Host.kt:139。
- ② teaHours 钳到 [0, 6]，越界计 clamped：常量 `TEA_MIN/TEA_MAX` Host.kt:42、45；钳制判定 Host.kt:176、`coerceIn` Host.kt:177。
- ③ warmth = min(1, (24-椅)/22×0.4 + 茶/6×0.6)，钳到 [0,1]：Host.kt:201-205 `recomputeWarmth()`（跨度 CHAIR_SPAN:36，基准 TEA_BASE:48，权重 CHAIR_WEIGHT:39 / TEA_WEIGHT:51；谈兴回写 Host.kt:205）。
- ④ teaHours < 1 时 chill=true 计 chill：阈值 `CHILL_GATE` Host.kt:60；判定 Host.kt:181（茶叙事件主判）、Host.kt:145（座椅事件回读）。
- ⑤ 同位同茶幂等计 idempotent：原始值留档 Host.kt:106、109；分支 Host.kt:131、169。
- ⑥ 四态 Ready / Degraded（clamped / chill）/ Empty（未设座椅）/ Failed：`refreshStage()` Host.kt:224-230；Stage 枚举 Model.kt:67。
- 模型锚点：`ParlourSpec` Model.kt:14；`ParlourState` Model.kt:26；`ReadingparlourEvent` Model.kt:33（`SetChairs` :36、`SetTea` :39、`Reset` :42）；`ReadingparlourMark` Model.kt:46。
- 统计锚点：`snapshot()` Stats.kt:22；`Empty` Stats.kt:33。

### 口径补充

- 钳制计数只在成功路径记一次；浮点入口（A 的波深、B 的纯度）遇到 NaN / 无穷大直接进 Failed（`fail()` A Host.kt:240、B Host.kt:239），不计 clamped；空态下第二字段动作被拒（A Host.kt:160、B Host.kt:166、C Host.kt:162），不计成功。
- C 包两字段恒为 Int，`fail()` / `INVALID` / `Failed` 为对齐三包四态契约的预留收口，当前公共事件不可达（KDoc 已注明）。
- Stats 为 data class，未手写 `copy/equals/hashCode/toString`；伴生对象只放 `val Empty`，无嵌套类。
- 测试 import 的 Host 类名与 main 的 `class ShelfnebuleHost` / `class InkasphaltHost` / `class ReadingparlourHost` 逐字一致；`Reset` 以 `XxxEvent.Reset`（不带括号）引用。

## §3 查重五层（命令原文 + 输出）

1. 目录层：`find core app -type d | grep -iE 'shelfnebule|inkasphalt|readingparlour'`

```
core/src/main/java/io/legado/app/core/host/inkasphalt
core/src/main/java/io/legado/app/core/host/readingparlour
core/src/main/java/io/legado/app/core/host/shelfnebule
core/src/test/java/io/legado/app/core/host/inkasphalt
core/src/test/java/io/legado/app/core/host/readingparlour
core/src/test/java/io/legado/app/core/host/shelfnebule
```

六条均为本单新建 main/test 目录；无既有兄弟包子串命中。

2. 类名层：`grep -rn 'class ShelfnebuleHost\|class InkasphaltHost\|class ReadingparlourHost\|class NebuleSpec\|class AsphaltSpec\|class ParlourSpec' core/src app/src`

```
core/src/main/java/io/legado/app/core/host/inkasphalt/InkasphaltHost.kt:23:class InkasphaltHost {
core/src/main/java/io/legado/app/core/host/inkasphalt/InkasphaltModel.kt:14:data class AsphaltSpec(
core/src/main/java/io/legado/app/core/host/readingparlour/ReadingparlourHost.kt:26:class ReadingparlourHost {
core/src/main/java/io/legado/app/core/host/readingparlour/ReadingparlourModel.kt:14:data class ParlourSpec(
core/src/main/java/io/legado/app/core/host/shelfnebule/ShelfnebuleHost.kt:23:class ShelfnebuleHost {
core/src/main/java/io/legado/app/core/host/shelfnebule/ShelfnebuleModel.kt:14:data class NebuleSpec(
core/src/test/java/io/legado/app/core/host/inkasphalt/InkasphaltHostTest.kt:11:class InkasphaltHostTest {
core/src/test/java/io/legado/app/core/host/readingparlour/ReadingparlourHostTest.kt:11:class ReadingparlourHostTest {
core/src/test/java/io/legado/app/core/host/shelfnebule/ShelfnebuleHostTest.kt:11:class ShelfnebuleHostTest {
```

命中全部落在本单 12 文件内。

3. 公开符号层：`grep -rn 'ShelfnebuleHost\|InkasphaltHost\|ReadingparlourHost\|NebuleSpec\|NebuleState\|AsphaltSpec\|AsphaltState\|ParlourSpec\|ParlourState\|ShelfnebuleEvent\|InkasphaltEvent\|ReadingparlourEvent\|ShelfnebuleMark\|InkasphaltMark\|ReadingparlourMark\|ShelfnebuleStage\|InkasphaltStage\|ReadingparlourStage\|ShelfnebuleStats\|InkasphaltStats\|ReadingparlourStats' core/src app/src | grep -v 'host/shelfnebule/\|host/inkasphalt/\|host/readingparlour/'`

```
（0 行，rc=1）
```

本三包目录之外无任何公开符号命中。

4. HEAD 跟踪层：`git ls-tree -r --name-only HEAD | grep -E 'host/shelfnebule/|host/inkasphalt/|host/readingparlour/|Shelfnebule|Inkasphalt|Readingparlour'`

```
（0 行，rc=1）
```

5. green 分支层：`git ls-tree -r --name-only origin/green | grep -E 'host/shelfnebule/|host/inkasphalt/|host/readingparlour/|Shelfnebule|Inkasphalt|Readingparlour'`

```
（0 行，rc=1）
```

`origin/green` 分支存在（17679 个跟踪文件，HEAD b62c30575），命中为 0 属真无重复，非分支缺失空判。

## §4 四闸末行原文

1. `python3 /tmp/w550_lint.py`（逐文件纯函数驱动，调 `check_balance` / `check_cond_trailing_comma` / `check_template_glued_cjk` / `check_inline_hex` / `check_internal_import` / `check_style_only_params` / `check_new_oversized`）

```
KOTLIN-LINT-PURE: PURE-PASS（12 个文件，S1/S2/S3/S4/S6/S7 纯函数复核）
PURE_RC=0
```

取证说明：本仓满槽并发下 lint 主流程需全仓建声明表，前台单次撞超时——按派单提示改逐文件驱动，12 文件括号配平、无条件尾逗号、无 `$ident` 粘连汉字、无 ui 裸色值、无 internal import、无 fontFamily 误挂 BasicText/Text、无超档文件，无 FAIL 行。未覆盖：依赖全仓声明表的分支（`check_import_package` / `check_symbol_origin` / `check_unit_ext_import` / `check_visibility`）本轮未跑，留云端 CI。另人工补扫 Float/Double 混算：代码内浮点常量统一 `f` 后缀，无 `/ 1.0`、`* 0.5`、`min(1.0, x)` 形态。

2. `python3 data_scripts/check-core-purity.py`

```
✓ core 纯净：4134 个 .kt 无平台/androidx 与 ui 反向依赖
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

12 件全部 IN-BAND（Host 物理 254-256；Model 物理 72；Stats 物理 35；Test 物理 178-200），无超档；有效行 Host 167-170、Test 155-174，均落在 light/test 档内。

## §5 二阶三阶影响、反例边界与认知成本

### 二阶三阶影响

- 降级锁存粘性：clamped / dull / bloom / chill 一旦发生，`degraded` 置位后保持，须 `Reset` 才清；后续参数回到良好区间，阶段仍为 Degraded。这与仓内既有 host 三包同一模型，避免各包阶段语义分叉。二阶影响：上层若把 Degraded 当「当前仍坏」展示，会看到恢复后仍挂降级标；接线单需以 Reset 或显式恢复事件清锁存。
- 幂等比对用钳制前原始值：重交一个被钳回的原始值（如越界下限两次），优先记 clamped 而不是 idempotent；避免「钳制后相等」被误读成无操作。三阶影响：统计口径里 clamped 与 idempotent 互斥，观测打点不可相加解读为两类独立事件。
- 非有限输入进 Failed 后不再接收动作（A 的波深、B 的纯度两个浮点入口可达）：NaN / 无穷大直接 `fail()`，后续事件一律 REJECTED；防止脏浮点参与归一计算产出 NaN 过渡污染快照。二阶影响：Failed 是终态，只能靠 Reset 回到 Empty，接线侧需提供复位入口。
- 空态闸门：第一字段（波齿 / 纯度 / 座椅）未设时，第二字段动作被拒并保持 Empty；防止半套参数算出无意义归一值。
- 三包入口类型不一致：A 为 Int+Float、B 为 Float+Int、C 为 Int+Int；有限值校验只挂在浮点 setter。三阶影响是后续若给 Int 字段补浮点入口，须先补有限值校验再激活 `fail()`，不要直接复用浮点分支的 NaN 语义。
- C 预留 Failed 分支：Int 输入恒有限，当前无触发路径；三阶影响是若后续在 C 包新增浮点事件，须先补有限值校验再激活 `fail()`。

### 反例边界（≥3）

1. 阈值严格不等：呆板「波深 < 2」、起霜「纯度 > 0.9」、冷场「茶叙 < 1」，贴边值（深 2、纯度 0.9、茶 1）不判坏；测试分别锁定 A `2 不呆板`、B `0.9 不起霜`、C `1 不冷场`；另一侧 A `1 呆板`、B `0.95 起霜`、C `0 冷场` 锁翻态。若未来把比较改成 `≤` / `≥` / 不等号翻转，这六条边界用例翻转。
2. 上下限钳制 inclusive：低于下限钳到下限、高于上限钳到上限，贴边值不计 clamped；越界与贴边是两类不同路径。区间：A 波齿 [6,60] / 波深 [0,12]，B 纯度 [0,1] / 目数 [80,600]，C 座椅 [2,24] / 茶叙 [0,6]。
3. 空态先设第二字段：未设第一字段时发第二字段事件，快照保持 Empty、计 rejected，不写默认规格之外的值（A SetDepth、B SetMesh、C SetTea 各一条用例锁定）。
4. Failed 后事件（A 波深 / B 纯度浮点入口）：进入 Failed 后再发任何 Set 事件均 REJECTED，`reason` 保留首个非有限输入的描述；C 无此路径，预留未测。
5. Reset 保留累计统计：复位回 Empty，但 `eventTotal` 等计数不清零；空统计 `Empty` 全零，避免 0 被误读成跑过一趟无收口。
6. 浮点等值：同参幂等用原始值 `==` 比对；归一后的 undulation / depth / warmth 只在测试里以 1e-3 / 1e-4 容差断言，不做严格等值。
7. 钳制不豁免坏标记：纯度钳到上限 1 仍 >0.9 判起霜、波深钳到下限 0 仍 <2 判呆板、茶叙钳到下限 0 仍 <1 判冷场；钳制归钳制、坏标记归坏标记，两条判定独立，不因被钳回就豁免（B `clamped high purity still reads bloom`、A `clamped low depth still reads dull`、C `clamped low tea still reads chill` 锁定）。
8. 钳后坏标记计数口径：同一条事件同时越界且坏标记成立时，标记优先级 clamped 在前，坏标记计数不在该事件重复累加；快照布尔位仍如实回读（参见第 7 条用例只断言布尔位与 clampedCount）。

### 认知成本

- 三包结构同构：Spec / State / Event(sealed) / Mark / Stage / Host / Stats 七件套，新接手者读懂一包即可类推另两包；Host 内迁移顺序统一为「事件总数 → Failed/空态拒入 → 有限值校验（仅浮点入口）→ 钳制 → 幂等比对 → 分支计数 → 刷新阶段 → 发布快照」。
- 命名前缀不同形：目录前缀为 `shelfnebule / inkasphalt / readingparlour`，包内领域前缀为 `Nebule / Asphalt / Parlour`（Host/Stats/Event 用目录前缀，Spec/State/Mark/Stage 用领域前缀）；对照见 §2 锚点表，跨包引用时需按表核对，避免望文生义拼错符号名。
- 统计字段按包取子集：A `dullCount`、B `bloomCount`、C `chillCount`，其余 eventTotal / rejectedCount / clampedCount / idempotentCount / successCount 三包同名同义。

## §6 未验证项

- 编译与单测执行留云端 CI：沙箱禁本地编译（gradlew / gradle / javac / kotlinc 一次未跑），类型解析、可空性、sealed `when` 穷尽性、JUnit 运行期红绿与 52 条断言期望值待测试轮验。
- 静态闸覆盖不到：真类型推断、重载绑定、泛型约束、符号来源表与包归属，只有云端 clean 编译 + `testAppDebugUnitTest` 能判。
- 接线另单：本层尚无 app/main 生产调用方；orphan 默认根不覆盖 core 目录，接线后回扫静态引用。

## §7 交接

1. 三包 Host 尚未接线；后续视觉层 / 装配单接入时分别订阅 `ShelfnebuleHost` / `InkasphaltHost` / `ReadingparlourHost`，事件入口统一为 `dispatch(event)`，只读消费 `state` / `stage` / `lastMark` / `stats`。
2. 统计口径与观测打点对齐 §2 末段；`snapshot()` 键名稳定，勿在接线侧改名。
3. 本单未碰避让清单与工作区既有未提交改动；三包之间无 import，后续若需共享规则应下沉公共件，不得反向依赖其他 host 子包。
4. C 的 Failed 预留分支见 §8 第 1 条，激活前先裁输入类型。

## §8 新发现问题

- C `fail()` / `INVALID` / `Failed` 为预留收口，当前无公共输入可达：字段恒为 Int，不存在 NaN / 无穷大入口。｜处置：已处置（Model/Host KDoc 注明预留；与仓内 readingdormitorium 同一做法；后续若接入浮点事件再补有限值校验）。
- lint 脚本全仓建声明表在满槽并发下前台易超时：本轮逐文件 S1/S2/S3/S4/S6/S7 + 超档纯函数复核返回 PURE-PASS，未撞超时；表依赖分支本轮未覆盖。｜处置：已入队（后续可考虑声明表落盘缓存，避免每次进程重建）。
- 三包含义阈值分散在各 Host 私有伴生常量（2 / 0.9 / 1 与各区间边界），无集中阈值表；后续若要调参需逐包改常量。｜处置：已入队（达到三包以上同构件后再抽公共阈值件，避免过早抽象）。
- 目录前缀与领域前缀不同形（`readingparlour` vs `Parlour`、`inkasphalt` vs `Asphalt`、`shelfnebule` vs `Nebule`），跨包拼接符号名有拼错风险。｜处置：已处置（§2 锚点表 + §5 认知成本段已写明对照；后续新包沿用同一约定并在派单里注明）。
- A/B 包各含一个浮点入口、C 全包 Int，有限值校验只落在浮点入口；三包 Host 代码结构同构但入口类型不一致，接线时勿把 A/B 的 NaN 分支套到 C。｜处置：已处置（§5 二阶末条 + §2 口径补充已注明；C 预留分支待裁）。
- `check-float-double-mix.py` 只扫 `app/.../contract/*.kt`，core 契约层三包不在其守卫范围；Float/Double 混算本轮靠人工逐条核对常量 `f` 后缀与 §4 S1/S2/S4 兜底。｜处置：已入队（后续可评估把守卫根扩到 core/host，或在编译闸补一条混算规则）。
- 本单三包目录名互不构成前缀包含，目录层 / HEAD 层 grep 未出现子串误命中；后续派单命名仍应避开前缀包含关系（既往 `readingcella` / `readingcellarium` 曾误命中）。｜处置：已处置（§3 第 1/4/5 层已注明本单无过滤口径；命名规则沉淀入派单检查项）。

域: core/host/{shelfnebule,inkasphalt,readingparlour}
未验证: 编译+单测，待云端 CI
state: 待验
RECEIPT: W550 | 新建 12 | 测试 52 条 | 判废 0 | 对照组 0
