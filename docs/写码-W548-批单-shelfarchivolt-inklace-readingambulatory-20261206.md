# 写码-W548 批单：shelfarchivolt / inklace / readingambulatory

## §1 范围

- 派单 W548：新建 12 个纯 JVM Kotlin 文件，三包 ×（Model / Host / Stats / Test），三包互不 import，仅用 kotlin 标准库 + org.junit；禁 android / androidx / java.io / java.nio / 系统时钟；每包 ≥11 条 @Test；禁 @Ignore 与占位断言。
- 包 A `core/src/main/java/io/legado/app/core/host/shelfarchivolt/`：拱缘线（archivolt），按线脚道数与拱心角算拱缘层次感与是否塌陷。
- 包 B `core/src/main/java/io/legado/app/core/host/inklace/`：紫胶（lac），按虫胶占比与熬煮时长算绛紫浓度与是否焦化。
- 包 C `core/src/main/java/io/legado/app/core/host/readingambulatory/`：回廊（ambulatory），按拱跨数与绕行路径长算行走顺畅与是否迷向。
- 未改既有文件；未碰避让清单（core/host 其他子目录、core/text/layout、core/bubble、core/chronicle、core/a2、help/*、.gitignore、assets、ForceLayout.kt、docs 既有件）；未本地编译、未 git 写操作、未联网。
- 开工前已 `git ls-files "core/src/*/java/io/legado/app/core/host/<包名>/*"` 三包各查一遍，0 命中；工作树符号 grep 0 命中；磁盘目录亦不存在，无撞名覆盖。
- 新建 12 件，合计 1672 物理行；测试 54 条（A 18、B 19、C 17）。

### 件清单与物理行数

生产件：
1. `shelfarchivolt/ShelfarchivoltModel.kt`（72 行）：`ArchivoltSpec` / `ArchivoltState` / `ShelfarchivoltEvent` / `ShelfarchivoltMark` / `ShelfarchivoltStage`。
2. `shelfarchivolt/ShelfarchivoltHost.kt`（253 行）：拱缘线状态机迁移器。
3. `shelfarchivolt/ShelfarchivoltStats.kt`（35 行）：计数只读快照 + `Empty` 兜底。
4. `inklace/InklaceModel.kt`（72 行）：`LacSpec` / `LacState` / `InklaceEvent` / `InklaceMark` / `InklaceStage`。
5. `inklace/InklaceHost.kt`（254 行）：紫胶状态机迁移器。
6. `inklace/InklaceStats.kt`（35 行）：计数只读快照 + `Empty` 兜底。
7. `readingambulatory/ReadingambulatoryModel.kt`（72 行）：`AmbulatorySpec` / `AmbulatoryState` / `ReadingambulatoryEvent` / `ReadingambulatoryMark` / `ReadingambulatoryStage`。
8. `readingambulatory/ReadingambulatoryHost.kt`（256 行）：回廊状态机迁移器。
9. `readingambulatory/ReadingambulatoryStats.kt`（35 行）：计数只读快照 + `Empty` 兜底。

测试件：
10. `shelfarchivolt/ShelfarchivoltHostTest.kt`（196 行，18 @Test）。
11. `inklace/InklaceHostTest.kt`（205 行，19 @Test）。
12. `readingambulatory/ReadingambulatoryHostTest.kt`（187 行，17 @Test）。

## §2 契约（判据 ↔ 文件:行）

### 包 A shelfarchivolt（Host：`core/src/main/java/io/legado/app/core/host/shelfarchivolt/ShelfarchivoltHost.kt`）

- ① bandCount 钳到 [1, 8]，越界计 clamped：常量 `BAND_MIN/BAND_MAX` Host.kt:27、30；钳制判定 Host.kt:135、`coerceIn` Host.kt:136。
- ② springAngleDeg 钳到 [0, 180]，越界计 clamped：常量 `ANGLE_MIN/ANGLE_MAX` Host.kt:39、42；钳制判定 Host.kt:173、`coerceIn` Host.kt:174。
- ③ layering = min(1, 道/8×0.5 + 角/180×0.5)，钳到 [0,1]：Host.kt:198-202 `recomputeLayering()`（基准 BAND_NORM:33 / ANGLE_NORM:45，权重 BAND_WEIGHT:36 / ANGLE_WEIGHT:48；层次回写 Host.kt:202）。
- ④ springAngleDeg < 20 时 sunken=true 计 sunken：阈值 `SUNKEN_GATE` Host.kt:57；判定 Host.kt:142（道数事件回读）、Host.kt:178（角度事件主判）。
- ⑤ 同道同角幂等计 idempotent：原始值留档 Host.kt:103、106；分支 Host.kt:128、166。
- ⑥ 四态 Ready / Degraded（clamped / sunken）/ Empty（未设道数）/ Failed：`refreshStage()` Host.kt:221-228；Stage 枚举 Model.kt:67。
- 模型锚点：`ArchivoltSpec` Model.kt:14；`ArchivoltState` Model.kt:26；`ShelfarchivoltEvent` Model.kt:33（`SetBands` :36、`SetAngle` :39、`Reset` data object :42）；`ShelfarchivoltMark` Model.kt:46。
- 统计锚点：`snapshot()` Stats.kt:22；`companion object { val Empty }` Stats.kt:33。

### 包 B inklace（Host：`core/src/main/java/io/legado/app/core/host/inklace/InklaceHost.kt`）

- ① shellacRatio 钳到 [0, 1]，越界计 clamped：常量 `RATIO_MIN/RATIO_MAX` Host.kt:27、30；钳制判定 Host.kt:136、`coerceIn` Host.kt:137。
- ② boilMinutes 钳到 [0, 90]，越界计 clamped：常量 `BOIL_MIN/BOIL_MAX` Host.kt:36、39；钳制判定 Host.kt:174、`coerceIn` Host.kt:175。
- ③ purple = min(1, 胶比×0.8 + 煮/90×0.2)，钳到 [0,1]：Host.kt:199-203 `recomputePurple()`（基准 BOIL_NORM:42，权重 RATIO_WEIGHT:33 / BOIL_WEIGHT:45；浓度回写 Host.kt:203）。
- ④ boilMinutes > 75 时 scorched=true 计 scorched：阈值 `SCORCHED_GATE` Host.kt:54；判定 Host.kt:143（胶比事件回读）、Host.kt:179（熬煮事件主判）。
- ⑤ 同比同煮幂等计 idempotent：原始值留档 Host.kt:103、106；分支 Host.kt:129、167。
- ⑥ 四态 Ready / Degraded（clamped / scorched）/ Empty（未设胶比）/ Failed：`refreshStage()` Host.kt:222-229；Stage 枚举 Model.kt:67。
- 模型锚点：`LacSpec` Model.kt:14；`LacState` Model.kt:26；`InklaceEvent` Model.kt:33（`SetRatio` :36、`SetBoil` :39、`Reset` :42）；`InklaceMark` Model.kt:46。
- 统计锚点：`snapshot()` Stats.kt:22；`Empty` Stats.kt:33。

### 包 C readingambulatory（Host：`core/src/main/java/io/legado/app/core/host/readingambulatory/ReadingambulatoryHost.kt`）

- ① vaultBays 钳到 [4, 64]，越界计 clamped：常量 `BAY_MIN/BAY_MAX` Host.kt:27、30；钳制判定 Host.kt:138、`coerceIn` Host.kt:139。
- ② pathMeters 钳到 [10, 400]，越界计 clamped：常量 `PATH_MIN/PATH_MAX` Host.kt:42、45；钳制判定 Host.kt:176、`coerceIn` Host.kt:177。
- ③ ease = min(1, (64-跨)/60×0.45 + 路/400×0.55)，钳到 [0,1]：Host.kt:201-205 `recomputeEase()`（基准 BAY_BASE:33 / PATH_NORM:48，跨度 BAY_SPAN:36，权重 BAY_WEIGHT:39 / PATH_WEIGHT:51；顺畅回写 Host.kt:205）。
- ④ pathMeters > 320 时 disoriented=true 计 disoriented：阈值 `DISORIENTED_GATE` Host.kt:60；判定 Host.kt:145（拱跨事件回读）、Host.kt:181（路径事件主判）。
- ⑤ 同跨同路径幂等计 idempotent：原始值留档 Host.kt:106、109；分支 Host.kt:131、169。
- ⑥ 四态 Ready / Degraded（clamped / disoriented）/ Empty（未设拱跨）/ Failed：`refreshStage()` Host.kt:224-231；Stage 枚举 Model.kt:67。
- 模型锚点：`AmbulatorySpec` Model.kt:14；`AmbulatoryState` Model.kt:26；`ReadingambulatoryEvent` Model.kt:33（`SetBays` :36、`SetPath` :39、`Reset` :42）；`ReadingambulatoryMark` Model.kt:46。
- 统计锚点：`snapshot()` Stats.kt:22；`Empty` Stats.kt:33。

### 口径补充

- 钳制计数只在成功路径记一次；浮点入口（B 的 ratio）遇到 NaN / 无穷大直接进 Failed（`fail()` B Host.kt:239），不计 clamped；空态下第二字段动作被拒（A Host.kt:161、B Host.kt:159、C Host.kt:161），不计成功。
- A、C 两字段恒为 Int，`fail()` / `INVALID` / `Failed` 为对齐三包四态契约的预留收口，当前公共事件不可达（KDoc 已注明）。
- Stats 为 data class，未手写 `copy/equals/hashCode/toString`；伴生对象只放 `val Empty`，无嵌套类。
- 测试 import 的 Host 类名与 main 的 `class ShelfarchivoltHost` / `class InklaceHost` / `class ReadingambulatoryHost` 逐字一致；`Reset` 以 `XxxEvent.Reset`（不带括号）引用。

## §3 查重五层（命令原文 + 输出）

1. 目录层：`find core app -type d | grep -iE 'shelfarchivolt|inklace|readingambulatory'`

```
core/src/main/java/io/legado/app/core/host/inklace
core/src/main/java/io/legado/app/core/host/readingambulatory
core/src/main/java/io/legado/app/core/host/shelfarchivolt
core/src/test/java/io/legado/app/core/host/inklace
core/src/test/java/io/legado/app/core/host/readingambulatory
core/src/test/java/io/legado/app/core/host/shelfarchivolt
```

六条均为本单新建 main/test 目录；无既有兄弟包子串命中（既有 `inklacquer` / `inkboneblack` / `readingambulacrum` / `readinglaconicum` 名称互不相等，命令以完整目录词匹配，未被子串误收）。

2. 类名层：`grep -rn 'class ShelfarchivoltHost\|class InklaceHost\|class ReadingambulatoryHost\|class ArchivoltSpec\|class LacSpec\|class AmbulatorySpec' core/src app/src`

```
core/src/main/java/io/legado/app/core/host/inklace/InklaceHost.kt:23:class InklaceHost {
core/src/main/java/io/legado/app/core/host/inklace/InklaceModel.kt:14:data class LacSpec(
core/src/main/java/io/legado/app/core/host/readingambulatory/ReadingambulatoryHost.kt:23:class ReadingambulatoryHost {
core/src/main/java/io/legado/app/core/host/readingambulatory/ReadingambulatoryModel.kt:14:data class AmbulatorySpec(
core/src/main/java/io/legado/app/core/host/shelfarchivolt/ShelfarchivoltHost.kt:23:class ShelfarchivoltHost {
core/src/main/java/io/legado/app/core/host/shelfarchivolt/ShelfarchivoltModel.kt:14:data class ArchivoltSpec(
core/src/test/java/io/legado/app/core/host/inklace/InklaceHostTest.kt:11:class InklaceHostTest {
core/src/test/java/io/legado/app/core/host/readingambulatory/ReadingambulatoryHostTest.kt:11:class ReadingambulatoryHostTest {
core/src/test/java/io/legado/app/core/host/shelfarchivolt/ShelfarchivoltHostTest.kt:11:class ShelfarchivoltHostTest {
```

命中全部落在本单 12 文件内。

3. 公开符号层：`grep -rn 'ShelfarchivoltHost\|InklaceHost\|ReadingambulatoryHost\|ArchivoltSpec\|ArchivoltState\|LacSpec\|LacState\|AmbulatorySpec\|AmbulatoryState\|ShelfarchivoltEvent\|InklaceEvent\|ReadingambulatoryEvent\|ShelfarchivoltMark\|InklaceMark\|ReadingambulatoryMark\|ShelfarchivoltStage\|InklaceStage\|ReadingambulatoryStage\|ShelfarchivoltStats\|InklaceStats\|ReadingambulatoryStats' core/src app/src | grep -v 'host/shelfarchivolt/\|host/inklace/\|host/readingambulatory/'`

```
（0 行，rc=1）
```

本三包目录之外无任何公开符号命中。

4. HEAD 跟踪层：`git ls-tree -r --name-only HEAD | grep -E 'host/shelfarchivolt/|host/inklace/|host/readingambulatory/|Shelfarchivolt|Inklace|Readingambulatory'`

```
（0 行，rc=1）
```

5. green 分支层：`git ls-tree -r --name-only origin/green | grep -E 'host/shelfarchivolt/|host/inklace/|host/readingambulatory/|Shelfarchivolt|Inklace|Readingambulatory'`

```
（0 行，rc=1）
```

`origin/green` 分支存在（另见 green-next / green-next2 / green-next3 / green-next4），命中为 0 属真无重复，非分支缺失空判。

## §4 闸末行原文

1. `python3 data_scripts/kotlin-syntax-lint.py <逐文件>`

```
KOTLIN-LINT-PURE: PURE-PASS（12 个文件，S1/S2/S3/S4/S6/S7 纯函数复核）
PURE_RC=0
```

取证说明：本仓满槽并发下 lint 主流程需全仓建声明表，前台单次撞超时——`timeout 60 python3 data_scripts/kotlin-syntax-lint.py <单文件>` 返回 `MAIN_RC=124`（与 W543/W544/W546 前科一致，不谎报全量 PASS）。按先例改逐文件纯函数驱动（`/tmp/w548_lint.py` 调 `check_balance` / `check_cond_trailing_comma` / `check_template_glued_cjk` / `check_inline_hex` / `check_internal_import` / `check_style_only_params` / `check_new_oversized`），12 文件括号配平、无条件尾逗号、无 `$ident` 粘连汉字、无 ui 裸色值、无 internal import、无 fontFamily 误挂 BasicText/Text、无超档文件，无 FAIL 行。未覆盖：依赖全仓声明表的分支（`check_import_package` / `check_symbol_origin` / `check_unit_ext_import` / `check_visibility`）本轮未跑，留云端 CI。另人工补扫 Float/Double 混算：代码内浮点常量统一 `f` 后缀，无 `/ 1.0`、`* 0.5`、`min(1.0, x)` 形态。

2. `python3 data_scripts/check-line-budget.py <12 文件>`

```
LINE-BUDGET: DONE（12 件，超档 0；只报不拦，档位以派单 R 为准）
BUDGET_RC=0
```

12 件全部 IN-BAND（Host 物理 253-256；Model 物理 72；Stats 物理 35；Test 物理 187-205），无超档；有效行 Host 167-170、Test 161-178，均落在 light/test 档内。

3. 辅助闸（顺手留档，非本单硬性门禁）：`python3 data_scripts/check-core-purity.py`

```
✓ core 纯净：4147 个 .kt 无平台/androidx 与 ui 反向依赖
PURITY_RC=0
```

4. 辅助闸：`python3 data_scripts/check-orphan-entries.py --list`

```
ORPHAN_RC=0
```

口径点明：该脚本默认根为 astro/ 与 host/Sky*，本三包不在其扫描范围，此 PASS 近乎空判；本单公开符号外部 0 命中已由 §3 第 3 层自核（未接线里程碑状态）。

## §5 二阶三阶影响、反例边界与认知成本

### 二阶三阶影响

- 降级锁存粘性：clamped / sunken / scorched / disoriented 一旦发生，`degraded` 置位后保持，须 `Reset` 才清；后续参数回到良好区间，阶段仍为 Degraded。这与仓内既有 host 三包同一模型，避免各包阶段语义分叉。二阶影响：上层若把 Degraded 当「当前仍坏」展示，会看到恢复后仍挂降级标；接线单需以 Reset 或显式恢复事件清锁存。
- 幂等比对用钳制前原始值：重交一个被钳回的原始值（如越界下限两次），优先记 clamped 而不是 idempotent；避免「钳制后相等」被误读成无操作。三阶影响：统计口径里 clamped 与 idempotent 互斥，观测打点不可相加解读为两类独立事件。
- 非有限输入进 Failed 后不再接收动作（B 的 ratio 浮点入口可达）：NaN / 无穷大直接 `fail()`，后续事件一律 REJECTED；防止脏浮点参与归一计算产出 NaN 过渡污染快照。二阶影响：Failed 是终态，只能靠 Reset 回到 Empty，接线侧需提供复位入口。
- 空态闸门：第一字段（道数 / 胶比 / 拱跨）未设时，第二字段动作被拒并保持 Empty；防止半套参数算出无意义归一值。
- 三包入口类型不一致：A 为 Int+Int、B 为 Float+Int、C 为 Int+Int；有限值校验只挂在浮点 setter。三阶影响是后续若给 Int 字段补浮点入口，须先补有限值校验再激活 `fail()`，不要直接复用浮点分支的 NaN 语义。
- A、C 预留 Failed 分支：Int 输入恒有限，当前无触发路径；三阶影响是若后续在这两包新增浮点事件，须先补有限值校验再激活 `fail()`。

### 反例边界（≥3）

1. 阈值严格不等：塌陷 `角 < 20`、焦化 `煮 > 75`、迷向 `路 > 320`，贴边值（角 20、煮 75、路 320）不判坏；测试分别锁定 A `20 不塌陷`、B `75 不焦化`、C `320 不迷向`；另一侧 A `19 塌陷`、B `76 焦化`、C `321 迷向` 锁翻态。若未来把比较改成 `≤` / `≥` / 不等号翻转，这六条边界用例翻转。
2. 上下限钳制 inclusive：低于下限钳到下限、高于上限钳到上限，贴边值不计 clamped；越界与贴边是两类不同路径。区间：A 道数 [1,8] / 拱心角 [0,180]，B 胶比 [0,1] / 熬煮 [0,90]，C 拱跨 [4,64] / 路径 [10,400]。
3. 空态先设第二字段：未设第一字段时发第二字段事件，快照保持 Empty、计 rejected，不写默认规格之外的值（A SetAngle、B SetBoil、C SetPath 各一条用例锁定）。
4. Failed 后事件（B ratio 浮点入口）：进入 Failed 后再发任何 Set 事件均 REJECTED，`reason` 保留首个非有限输入的描述；A、C 无此路径，预留未测。
5. Reset 保留累计统计：复位回 Empty，但 `eventTotal` 等计数不清零；空统计 `Empty` 全零，避免 0 被误读成跑过一趟无收口。
6. 浮点等值：同参幂等用原始值 `==` 比对；归一后的 layering / purple / ease 只在测试里以 1e-3 / 1e-4 容差断言，不做严格等值。
7. 钳制不豁免坏标记：熬煮钳到上限 90 仍 > 75 判焦化、路径钳到上限 400 仍 > 320 判迷向、拱心角钳到下限 0 仍 < 20 判塌陷；钳制归钳制、坏标记归坏标记，两条判定独立，不因被钳回就豁免（B `clamped high boil still reads scorched`、C `clamped long path still reads disoriented`、A `clamped low angle still reads sunken` 锁定）。
8. 提升闸门以上的参数不会回读为坏：低角判塌陷后再把角抬到 60，快照 `sunken` 翻回 false（A `raising angle above gate clears sunken flag` 锁定）；阶段 Degraded 仍粘性保留。

### 认知成本

- 三包结构同构：Spec / State / Event(sealed) / Mark / Stage / Host / Stats 七件套，新接手者读懂一包即可类推另两包；Host 内迁移顺序统一为「事件总数 → Failed/空态拒入 → 有限值校验（仅浮点入口）→ 钳制 → 幂等比对 → 分支计数 → 刷新阶段 → 发布快照」。
- 命名前缀不同形：目录前缀为 `shelfarchivolt / inklace / readingambulatory`，包内领域前缀为 `Archivolt / Lac / Ambulatory`（Host/Stats/Event 用目录前缀，Spec/State/Mark/Stage 用领域前缀）；对照见 §2 锚点表，跨包引用时需按表核对，避免望文生义拼错符号名。
- 统计字段按包取子集：A `sunkenCount`、B `scorchedCount`、C `disorientedCount`，其余 eventTotal / rejectedCount / clampedCount / idempotentCount / successCount 三包同名同义。

## §6 未验证项

- 编译与单测执行留云端 CI：沙箱禁本地编译（gradlew / gradle / javac / kotlinc 一次未跑），类型解析、可空性、sealed `when` 穷尽性、JUnit 运行期红绿与 54 条断言期望值待测试轮验。
- 静态闸覆盖不到：真类型推断、重载绑定、泛型约束、符号来源表与包归属，只有云端 clean 编译 + `testAppDebugUnitTest` 能判。
- 接线另单：本层尚无 app/main 生产调用方；orphan 默认根不覆盖 core 目录，接线后回扫静态引用。

## §7 交接

1. 三包 Host 尚未接线；后续视觉层 / 装配单接入时分别订阅 `ShelfarchivoltHost` / `InklaceHost` / `ReadingambulatoryHost`，事件入口统一为 `dispatch(event)`，只读消费 `state` / `stage` / `lastMark` / `stats`。
2. 统计口径与观测打点对齐 §2 末段；`snapshot()` 键名稳定，勿在接线侧改名。
3. 本单未碰避让清单与工作区既有未提交改动；三包之间无 import，后续若需共享规则应下沉公共件，不得反向依赖其他 host 子包。
4. A、C 的 Failed 预留分支见 §8 第 1 条，激活前先裁输入类型。

## §8 新发现问题

- A、C `fail()` / `INVALID` / `Failed` 为预留收口，当前无公共输入可达：两包字段恒为 Int，不存在 NaN / 无穷大入口。｜处置：已处置（Model/Host KDoc 注明预留；与仓内 readingschola / readingdormitorium 同一做法；后续若接入浮点事件再补有限值校验）。
- lint 脚本全仓建声明表在满槽并发下前台易超时（本轮 `MAIN_RC=124` 复现）：本轮逐文件 S1/S2/S3/S4/S6/S7 + 超档纯函数复核返回 PURE-PASS，未撞超时；表依赖分支本轮未覆盖。｜处置：已入队（后续可考虑声明表落盘缓存，避免每次进程重建）。
- 三包含义阈值分散在各 Host 私有伴生常量（20 / 75 / 320 与各区间边界），无集中阈值表；后续若要调参需逐包改常量。｜处置：已入队（达到三包以上同构件后再抽公共阈值件，避免过早抽象）。
- 目录前缀与领域前缀不同形（`readingambulatory` vs `Ambulatory`、`inklace` vs `Lac`、`shelfarchivolt` vs `Archivolt`），跨包拼接符号名有拼错风险。｜处置：已处置（§2 锚点表 + §5 认知成本段已写明对照；后续新包沿用同一约定并在派单里注明）。
- B 包含一个浮点入口、A/C 全包 Int，有限值校验只落在浮点入口；三包 Host 代码结构同构但入口类型不一致，接线时勿把 B 的 NaN 分支套到 A/C。｜处置：已处置（§5 二阶末条 + §2 口径补充已注明；A/C 预留分支待裁）。
- `check-float-double-mix.py` 只扫 `app/.../contract/*.kt`，core 契约层三包不在其守卫范围；Float/Double 混算本轮靠人工逐条核对常量 `f` 后缀与 §4 S1/S2/S4 兜底。｜处置：已入队（后续可评估把守卫根扩到 core/host，或在编译闸补一条混算规则）。
- 本单三包目录名互不构成前缀包含，但仓内既有 `inklacquer` 与本单 `inklace` 存在子串关系；目录层 / HEAD 层 grep 已用完整目录词与斜杠边界匹配，未出现误命中。后续派单命名仍应避开前缀包含关系（既往 `readingcella` / `readingcellarium` 曾误命中）。｜处置：已处置（§3 第 1/4/5 层已注明本单无过滤口径；命名规则沉淀入派单检查项）。

域: core/host/{shelfarchivolt,inklace,readingambulatory}
未验证: 编译+单测，待云端 CI
state: 待验
RECEIPT: W548 | 新建 12 | 测试 54 条 | 判废 0 | 对照组 0
