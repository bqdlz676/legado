# 写码-W550 批单：shelfpulvinus / inkbonewhite / readingvestiarium

## §1 范围

- 派单 W550：新建 12 个纯 JVM Kotlin 文件，三包 ×（Model / Host / Stats / Test），三包互不 import，仅用 kotlin 标准库 + org.junit；禁 android / androidx / java.io / java.nio / 系统时钟；每包 ≥11 条 @Test；禁 @Ignore 与占位断言。
- 包 A `core/src/main/java/io/legado/app/core/host/shelfpulvinus/`：垫石（pulvinus），按垫石高与承压面算缓冲减震度与是否压裂。
- 包 B `core/src/main/java/io/legado/app/core/host/inkbonewhite/`：骨白（bone white），按骨灰白度与胶薄度算象牙温润感与是否发青。
- 包 C `core/src/main/java/io/legado/app/core/host/readingvestiarium/`：藏书前室（vestiarium），按挂架数与借还周转算取还顺畅度与是否积压。
- 未改既有文件；未碰避让清单（core/host 其他子目录、core/a2、core/text/layout、core/bubble、core/chronicle、app/src/main/*、app/src/test/*、.gitignore、docs 既有件）；未本地编译、未 git 写操作、未联网。
- 开工前已 `git ls-files core/src/main/java/io/legado/app/core/host/<包名>/` 三包各查一遍，0 命中；工作树符号 grep 0 命中；磁盘目录亦不存在，无撞名覆盖。
- 新建 12 件，合计 1647 物理行；测试 50 条（A 17、B 17、C 16）。

### 件清单与物理行数

生产件：
1. `shelfpulvinus/ShelfpulvinusModel.kt`（72 行）：`PulvinusSpec` / `PulvinusState` / `ShelfpulvinusEvent` / `ShelfpulvinusMark` / `ShelfpulvinusStage`。
2. `shelfpulvinus/ShelfpulvinusHost.kt`（260 行）：垫石状态机迁移器。
3. `shelfpulvinus/ShelfpulvinusStats.kt`（35 行）：计数只读快照 + `Empty` 兜底。
4. `inkbonewhite/InkbonewhiteModel.kt`（72 行）：`BonewhiteSpec` / `BonewhiteState` / `InkbonewhiteEvent` / `InkbonewhiteMark` / `InkbonewhiteStage`。
5. `inkbonewhite/InkbonewhiteHost.kt`（254 行）：骨白状态机迁移器。
6. `inkbonewhite/InkbonewhiteStats.kt`（35 行）：计数只读快照 + `Empty` 兜底。
7. `readingvestiarium/ReadingvestiariumModel.kt`（72 行）：`VestiariumSpec` / `VestiariumState` / `ReadingvestiariumEvent` / `ReadingvestiariumMark` / `ReadingvestiariumStage`。
8. `readingvestiarium/ReadingvestiariumHost.kt`（256 行）：藏书前室状态机迁移器。
9. `readingvestiarium/ReadingvestiariumStats.kt`（35 行）：计数只读快照 + `Empty` 兜底。

测试件：
10. `shelfpulvinus/ShelfpulvinusHostTest.kt`（190 行，17 @Test）。
11. `inkbonewhite/InkbonewhiteHostTest.kt`（187 行，17 @Test）。
12. `readingvestiarium/ReadingvestiariumHostTest.kt`（179 行，16 @Test）。

## §2 契约（判据 ↔ 文件:行）

### 包 A shelfpulvinus（Host：`core/src/main/java/io/legado/app/core/host/shelfpulvinus/ShelfpulvinusHost.kt`）

- ① padHeightMm 钳到 [5, 120]，越界计 clamped：常量 `HEIGHT_MIN/HEIGHT_MAX` Host.kt:27、30；钳制判定 Host.kt:136、`coerceIn` Host.kt:137。
- ② bearingAreaCm2 钳到 [20, 900]，越界计 clamped：常量 `AREA_MIN/AREA_MAX` Host.kt:33、36；钳制判定 Host.kt:181、`coerceIn` Host.kt:182。
- ③ cushioning = min(1, 垫高/120×0.45 + 承压面/900×0.55)，钳到 [0,1]：Host.kt:221-225 `recomputeCushioning()`（基准 HEIGHT_NORM:39 / AREA_NORM:42，权重 HEIGHT_WEIGHT:45 / AREA_WEIGHT:48；减震度回写 Host.kt:225）。
- ④ bearingAreaCm2 < 60 时 cracked=true 计 cracked：阈值 `CRACKED_GATE` Host.kt:57；判定 Host.kt:141（垫高事件回读）、Host.kt:186（承压面事件主判）。
- ⑤ 同垫高同承压面幂等计 idempotent：原始值留档；分支 Host.kt:129（垫高事件）、Host.kt:174（承压面事件）。
- ⑥ 四态 Ready / Degraded（clamped / cracked）/ Empty（未设垫高）/ Failed：`refreshStage()` Host.kt:228-235；Stage 枚举 Model.kt:67。
- 模型锚点：`PulvinusSpec` Model.kt:14；`PulvinusState` Model.kt:26；`ShelfpulvinusEvent` Model.kt:33（`SetHeight` :36、`SetArea` :39、`Reset` data object :42）；`ShelfpulvinusMark` Model.kt:46。
- 统计锚点：`snapshot()` Stats.kt:22；`companion object { val Empty }` Stats.kt:33。

### 包 B inkbonewhite（Host：`core/src/main/java/io/legado/app/core/host/inkbonewhite/InkbonewhiteHost.kt`）

- ① whiteness 钳到 [0, 1]，越界计 clamped：常量 `WHITE_MIN/WHITE_MAX` Host.kt:27、30；钳制判定 Host.kt:130、`coerceIn` Host.kt:131。
- ② glueThinness 钳到 [0, 1]，越界计 clamped：常量 `THIN_MIN/THIN_MAX` Host.kt:33、36；钳制判定 Host.kt:175、`coerceIn` Host.kt:176。
- ③ ivory = min(1, 白度×0.65 + (1-胶薄度)×0.35)，钳到 [0,1]：Host.kt:215-219 `recomputeIvory()`（权重 WHITE_WEIGHT:39 / THIN_WEIGHT:42；温润感回写 Host.kt:219）。
- ④ whiteness < 0.35 时 bluish=true 计 bluish：阈值 `BLUISH_GATE` Host.kt:51；判定 Host.kt:135（白度事件主判）、Host.kt:180（胶薄度事件回读）。
- ⑤ 同白度同胶薄度幂等计 idempotent：原始值留档；分支 Host.kt:123（白度事件）、Host.kt:168（胶薄度事件）。
- ⑥ 四态 Ready / Degraded（clamped / bluish）/ Empty（未设白度）/ Failed：`refreshStage()` Host.kt:222-229；Stage 枚举 Model.kt:67。
- 模型锚点：`BonewhiteSpec` Model.kt:14；`BonewhiteState` Model.kt:26；`InkbonewhiteEvent` Model.kt:33（`SetWhite` :36、`SetThin` :39、`Reset` :42）；`InkbonewhiteMark` Model.kt:46。
- 统计锚点：`snapshot()` Stats.kt:22；`Empty` Stats.kt:33。

### 包 C readingvestiarium（Host：`core/src/main/java/io/legado/app/core/host/readingvestiarium/ReadingvestiariumHost.kt`）

- ① hooks 钳到 [1, 120]，越界计 clamped：常量 `HOOKS_MIN/HOOKS_MAX` Host.kt:27、30；钳制判定 Host.kt:132、`coerceIn` Host.kt:133。
- ② turnoverPerDay 钳到 [0, 40]，越界计 clamped：常量 `TURN_MIN/TURN_MAX` Host.kt:33、36；钳制判定 Host.kt:173、`coerceIn` Host.kt:174。
- ③ flow = min(1, 挂架/120×0.4 + 周转/40×0.6)，钳到 [0,1]：Host.kt:213-217 `recomputeFlow()`（基准 HOOKS_NORM:39 / TURN_NORM:42，权重 HOOKS_WEIGHT:45 / TURN_WEIGHT:48；顺畅度回写 Host.kt:217）。
- ④ turnoverPerDay > 30 时 backlogged=true 计 backlogged：阈值 `BACKLOG_GATE` Host.kt:57；判定 Host.kt:137（挂架事件回读）、Host.kt:178（周转事件主判）。
- ⑤ 同挂架同周转幂等计 idempotent：原始值留档；分支 Host.kt:125（挂架事件）、Host.kt:166（周转事件）。
- ⑥ 四态 Ready / Degraded（clamped / backlogged）/ Empty（未设挂架）/ Failed：`refreshStage()` Host.kt:220-227；Stage 枚举 Model.kt:67。
- 模型锚点：`VestiariumSpec` Model.kt:14；`VestiariumState` Model.kt:26；`ReadingvestiariumEvent` Model.kt:33（`SetHooks` :36、`SetTurnover` :39、`Reset` :42）；`ReadingvestiariumMark` Model.kt:46。
- 统计锚点：`snapshot()` Stats.kt:22；`Empty` Stats.kt:33。

### 口径补充

- 钳制计数只在成功路径记一次；浮点入口（A 垫高/承压面、B 白度/胶薄度）遇到 NaN / 无穷大直接进 Failed（`fail()`），不计 clamped；空态下第二字段动作被拒（A Host.kt:165、B Host.kt:159、C Host.kt:161），不计成功。
- C 两字段恒为 Int，`fail()` / `INVALID` / `Failed` 为对齐三包四态契约的预留收口，当前公共事件不可达（KDoc 已注明）。
- Stats 为 data class，未手写 `copy/equals/hashCode/toString`；伴生对象只放 `val Empty`，无嵌套类。
- 测试 import 的 Host 类名与 main 的 `class ShelfpulvinusHost` / `class InkbonewhiteHost` / `class ReadingvestiariumHost` 逐字一致；`Reset` 以 `XxxEvent.Reset`（不带括号）引用。

## §3 查重五层（命令原文 + 输出）

1. 目录层：`find core app -type d | grep -iE 'shelfpulvinus|inkbonewhite|readingvestiarium'`

```
core/src/main/java/io/legado/app/core/host/inkbonewhite
core/src/main/java/io/legado/app/core/host/readingvestiarium
core/src/main/java/io/legado/app/core/host/shelfpulvinus
core/src/test/java/io/legado/app/core/host/inkbonewhite
core/src/test/java/io/legado/app/core/host/readingvestiarium
core/src/test/java/io/legado/app/core/host/shelfpulvinus
```

六条均为本单新建 main/test 目录；既有 `inkboneash` / `inkboneblack` / `inkboneblack2` 与本单 `inkbonewhite` 为兄弟包，目录词互不相等，命令以完整目录词匹配，未被子串误收。

2. 类名层：`grep -rn --include='*.kt' -E 'class (ShelfpulvinusHost|InkbonewhiteHost|ReadingvestiariumHost|PulvinusSpec|BonewhiteSpec|VestiariumSpec)' core/src/main/java core/src/test/java app/src/main/java app/src/test/java`

```
core/src/main/java/io/legado/app/core/host/inkbonewhite/InkbonewhiteHost.kt:23:class InkbonewhiteHost {
core/src/main/java/io/legado/app/core/host/inkbonewhite/InkbonewhiteModel.kt:14:data class BonewhiteSpec(
core/src/main/java/io/legado/app/core/host/readingvestiarium/ReadingvestiariumHost.kt:23:class ReadingvestiariumHost {
core/src/main/java/io/legado/app/core/host/readingvestiarium/ReadingvestiariumModel.kt:14:data class VestiariumSpec(
core/src/main/java/io/legado/app/core/host/shelfpulvinus/ShelfpulvinusHost.kt:23:class ShelfpulvinusHost {
core/src/main/java/io/legado/app/core/host/shelfpulvinus/ShelfpulvinusModel.kt:14:data class PulvinusSpec(
core/src/test/java/io/legado/app/core/host/inkbonewhite/InkbonewhiteHostTest.kt:16:class InkbonewhiteHostTest {
core/src/test/java/io/legado/app/core/host/readingvestiarium/ReadingvestiariumHostTest.kt:16:class ReadingvestiariumHostTest {
core/src/test/java/io/legado/app/core/host/shelfpulvinus/ShelfpulvinusHostTest.kt:16:class ShelfpulvinusHostTest {
```

命中全部落在本单 12 文件内。

3. 公开符号层：`grep -rn --include='*.kt' -E 'ShelfpulvinusHost|InkbonewhiteHost|ReadingvestiariumHost|PulvinusSpec|PulvinusState|BonewhiteSpec|BonewhiteState|VestiariumSpec|VestiariumState|ShelfpulvinusEvent|InkbonewhiteEvent|ReadingvestiariumEvent|ShelfpulvinusMark|InkbonewhiteMark|ReadingvestiariumMark|ShelfpulvinusStage|InkbonewhiteStage|ReadingvestiariumStage|ShelfpulvinusStats|InkbonewhiteStats|ReadingvestiariumStats' core/src/main/java core/src/test/java app/src/main/java app/src/test/java | grep -vE 'host/shelfpulvinus/|host/inkbonewhite/|host/readingvestiarium/'`

```
（0 行，rc=1）
```

本三包目录之外无任何公开符号命中。

4. HEAD 跟踪层：`git ls-tree -r --name-only HEAD | grep -E 'host/shelfpulvinus/|host/inkbonewhite/|host/readingvestiarium/|Shelfpulvinus|Inkbonewhite|Readingvestiarium|Pulvinus|Bonewhite|Vestiarium'`

```
（0 行，rc=1）
```

5. green 分支层：`git ls-tree -r --name-only origin/green | grep -E 'host/shelfpulvinus/|host/inkbonewhite/|host/readingvestiarium/|Shelfpulvinus|Inkbonewhite|Readingvestiarium|Pulvinus|Bonewhite|Vestiarium'`

```
（0 行，rc=1）
```

`origin/green` 分支存在（另见 green-next / green-next2 / green-next3 / green-next4），命中为 0 属真无重复，非分支缺失空判。

## §4 闸末行原文

1. 语法纯函数复核（目录级口径，全仓口径留 CI）：`python3 /tmp/w550_lint.py`（复用仓内 `check_balance` / `check_cond_trailing_comma` / `check_template_glued_cjk` / `check_internal_import` / `check_style_only_params` / `check_new_oversized`，只扫本单 12 件）

```
KOTLIN-LINT-PURE: PURE-PASS（12 个文件，S1/S2/S3/S4/S6/超档纯函数复核）
PURE_RC=0
```

取证说明：本仓满槽并发下 lint 主流程需全仓建声明表，前台单次易撞超时；按 W548/W549 先例改逐文件纯函数驱动，12 文件括号配平、无条件尾逗号、无 `$ident` 粘连汉字、无 internal import、无 fontFamily 误挂 BasicText/Text、无超档文件，无 FAIL 行。未覆盖：依赖全仓声明表的分支（`check_import_package` / `check_symbol_origin` / `check_unit_ext_import` / `check_visibility`）本轮未跑，留云端 CI。另人工补扫 Float/Double 混算：代码内浮点常量统一 `f` 后缀，无 `/ 1.0`、`* 0.5`（缺 f）、`min(1.0, x)` 形态。

2. 行预算闸：`python3 data_scripts/check-line-budget.py <12 文件>`

```
LINE-BUDGET: DONE（12 件，超档 0；只报不拦，档位以派单 R 为准）
BUDGET_RC=0
```

12 件全部 IN-BAND（Host 物理 254-260；Model 物理 72；Stats 物理 35；Test 物理 179-190），无超档；有效行 Host 170-178、Test 155-165，均落在 light/test 档内。

3. 辅助闸（顺手留档，非本单硬性门禁）：`python3 data_scripts/check-core-purity.py <三包 main 目录>`（逐包各跑一次）

```
✓ core 纯净：3 个 .kt 无平台/androidx 与 ui 反向依赖
PURITY_RC=0
```

三包各 3 个 main 文件，三次均 PURITY_RC=0。

4. 辅助闸：`python3 data_scripts/check-orphan-entries.py --roots <三包 main 目录> --globs '*.kt' --list`

```
扫描声明 18 个；无外部引用 18 个：
ORPHAN_RC=0
```

口径点明：本三包处于未接线里程碑，18 个公开入口在 app/main 全量文本内静态引用为 0 属预期；外部零命中已由 §3 第 3 层自核。该闸默认 glob 为 Sky*/Field*，需显式 `--globs '*.kt'` 才覆盖本批文件。

## §5 二阶三阶影响、反例边界与认知成本

### 二阶三阶影响

- 降级锁存粘性：clamped / cracked / bluish / backlogged 一旦发生，`degraded` 置位后保持，须 `Reset` 才清；后续参数回到良好区间，阶段仍为 Degraded。这与仓内既有 host 三包同一模型，避免各包阶段语义分叉。二阶影响：上层若把 Degraded 当「当前仍坏」展示，会看到恢复后仍挂降级标；接线单需以 Reset 或显式恢复事件清锁存。
- 幂等比对用钳制前原始值：重交一个被钳回的原始值（如越界下限两次），优先记 clamped 而不是 idempotent；避免「钳制后相等」被误读成无操作。三阶影响：统计口径里 clamped 与 idempotent 互斥，观测打点不可相加解读为两类独立事件。
- 非有限输入进 Failed 后不再接收动作（A/B 浮点入口可达）：NaN / 无穷大直接 `fail()`，后续事件一律 REJECTED；防止脏浮点参与归一计算产出 NaN 过渡污染快照。二阶影响：Failed 是终态，只能靠 Reset 回到 Empty，接线侧需提供复位入口。
- 空态闸门：第一字段（垫高 / 白度 / 挂架）未设时，第二字段动作被拒并保持 Empty；防止半套参数算出无意义归一值。
- 三包入口类型不一致：A、B 为 Float+Float，C 为 Int+Int；有限值校验只挂在浮点 setter。三阶影响是后续若给 Int 字段补浮点入口，须先补有限值校验再激活 `fail()`，不要直接复用浮点分支的 NaN 语义。
- C 预留 Failed 分支：Int 输入恒有限，当前无触发路径；三阶影响是若后续在这包新增浮点事件，须先补有限值校验再激活 `fail()`。

### 反例边界（≥3）

1. 阈值严格不等：压裂 `承压面 < 60`、发青 `白度 < 0.35`、积压 `周转 > 30`，贴边值（承压面 60、白度 0.35、周转 30）不判坏；测试分别锁定 A `59 压裂 / 60 不压裂`、B `0.34 发青 / 0.35 不发青`、C `31 积压 / 30 不积压`；另一侧翻态用例同条锁定。若未来把比较改成 `≤` / `≥` / 不等号翻转，这些边界用例翻转。
2. 上下限钳制 inclusive：低于下限钳到下限、高于上限钳到上限，贴边值不计 clamped；越界与贴边是两类不同路径。区间：A 垫高 [5,120] / 承压面 [20,900]，B 白度 [0,1] / 胶薄度 [0,1]，C 挂架 [1,120] / 周转 [0,40]。
3. 空态先设第二字段：未设第一字段时发第二字段事件，快照保持 Empty、计 rejected，不写默认规格之外的值（A SetArea、B SetThin、C SetTurnover 各一条用例锁定）。
4. Failed 后事件（A/B 浮点入口）：进入 Failed 后再发任何 Set 事件均 REJECTED，`reason` 保留首个非有限输入的描述；C 无此路径，预留未测。
5. Reset 保留累计统计：复位回 Empty，但 `eventTotal` 等计数不清零；空统计 `Empty` 全零，避免 0 被误读成跑过一趟无收口。
6. 浮点等值：同参幂等用原始值 `==` 比对；归一后的 cushioning / ivory / flow 只在测试里以 1e-4 容差断言，不做严格等值。
7. 钳制不豁免坏标记：承压面钳到下限 20 仍 < 60 判压裂、白度钳到下限 0 仍 < 0.35 判发青、周转钳到上限 40 仍 > 30 判积压；钳制归钳制、坏标记归坏标记，两条判定独立，不因被钳回就豁免（A `clamped low area still reads cracked`、B `clamped low white still reads bluish`、C `clamped high turnover still reads backlogged` 锁定）。
8. 抬升闸门以上的参数不会回读为坏：低承压面判压裂后再把承压面抬到 200，快照 `cracked` 翻回 false（A `raising area above gate clears cracked flag` 锁定）；B/C 同构。阶段 Degraded 仍粘性保留。

### 认知成本

- 三包结构同构：Spec / State / Event(sealed) / Mark / Stage / Host / Stats 七件套，新接手者读懂一包即可类推另两包；Host 内迁移顺序统一为「事件总数 → Failed/空态拒入 → 有限值校验（仅浮点入口）→ 钳制 → 幂等比对 → 分支计数 → 刷新阶段 → 发布快照」。
- 命名前缀不同形：目录前缀为 `shelfpulvinus / inkbonewhite / readingvestiarium`，包内领域前缀为 `Pulvinus / Bonewhite / Vestiarium`（Host/Stats/Event 用目录前缀，Spec/State/Mark/Stage 用领域前缀）；对照见 §2 锚点表，跨包引用时需按表核对，避免望文生义拼错符号名。
- 统计字段按包取子集：A `crackedCount`、B `bluishCount`、C `backloggedCount`，其余 eventTotal / rejectedCount / clampedCount / idempotentCount / successCount 三包同名同义。

## §6 未验证项

- 编译与单测执行留云端 CI：沙箱禁本地编译（gradlew / gradle / javac / kotlinc 一次未跑），类型解析、可空性、sealed `when` 穷尽性、JUnit 运行期红绿与 50 条断言期望值待测试轮验。
- 静态闸覆盖不到：真类型推断、重载绑定、泛型约束、符号来源表与包归属，只有云端 clean 编译 + `testAppDebugUnitTest` 能判。
- 接线另单：本层尚无 app/main 生产调用方；orphan 默认根不覆盖 core 目录，接线后回扫静态引用。

## §7 交接

1. 三包 Host 尚未接线；后续视觉层 / 装配单接入时分别订阅 `ShelfpulvinusHost` / `InkbonewhiteHost` / `ReadingvestiariumHost`，事件入口统一为 `dispatch(event)`，只读消费 `state` / `stage` / `lastMark` / `stats`。
2. 统计口径与观测打点对齐 §2 末段；`snapshot()` 键名稳定，勿在接线侧改名。
3. 本单未碰避让清单与工作区既有未提交改动；三包之间无 import，后续若需共享规则应下沉公共件，不得反向依赖其他 host 子包。
4. C 的 Failed 预留分支见 §8 第 1 条，激活前先裁输入类型。

## §8 新发现问题

- C `fail()` / `INVALID` / `Failed` 为预留收口，当前无公共输入可达：本包字段恒为 Int，不存在 NaN / 无穷大入口。｜状态：已处置（Model/Host KDoc 注明预留；与仓内 readingcartularium 同一做法；后续若接入浮点事件再补有限值校验）。
- lint 脚本全仓建声明表在满槽并发下前台易超时：本轮逐文件 S1/S2/S3/S4/S6/超档纯函数复核返回 PURE-PASS，未撞超时；表依赖分支本轮未覆盖。｜状态：已入队（后续可考虑声明表落盘缓存，避免每次进程重建）。
- 三包含义阈值分散在各 Host 私有伴生常量（60 / 0.35 / 30 与各区间边界），无集中阈值表；后续若要调参需逐包改常量。｜状态：已入队（达到三包以上同构件后再抽公共阈值件，避免过早抽象）。
- 目录前缀与领域前缀不同形（`readingvestiarium` vs `Vestiarium`、`inkbonewhite` vs `Bonewhite`、`shelfpulvinus` vs `Pulvinus`），跨包拼接符号名有拼错风险。｜状态：已处置（§2 锚点表 + §5 认知成本段已写明对照；后续新包沿用同一约定并在派单里注明）。
- A/B 包含浮点入口、C 全包 Int，有限值校验只落在浮点入口；三包 Host 代码结构同构但入口类型不一致，接线时勿把 A/B 的 NaN 分支套到 C。｜状态：已处置（§5 二阶末条 + §2 口径补充已注明；C 预留分支待裁）。
- `check-float-double-mix.py` 只扫 `app/.../contract/*.kt`，core 契约层三包不在其守卫范围；Float/Double 混算本轮靠人工逐条核对常量 `f` 后缀与 §4 S1/S2/S4 兜底。｜状态：已入队（后续可评估把守卫根扩到 core/host，或在编译闸补一条混算规则）。
- 仓内既有 `inkboneash` / `inkboneblack` / `inkboneblack2` 与本单 `inkbonewhite` 同属 inkbone 兄弟族；目录层 / HEAD 层 grep 已用完整目录词与斜杠边界匹配，未出现误命中。后续派单命名仍应避开前缀包含关系。｜状态：已处置（§3 第 1/4/5 层已注明本单无过滤口径；命名规则沉淀入派单检查项）。
- 工作区存在一处别的线进行中的 git rebase，状态不稳；本单只写新文件、未跑任何 git 写命令，未尝试修仓库。｜状态：已规避（开工前 `git ls-files` 三包 0 命中；后续接线单 push 前须再核工作树洁净度）。

域: core/host/{shelfpulvinus,inkbonewhite,readingvestiarium}
未验证: 编译+单测，待 green-next
state: 待验
RECEIPT: W550 | 新建 12 | 测试 50 条 | 判废 0 | 对照组 0
