# 写码-W522 批单：shelfplatband / inkvandyke / readingimpluvium

## §1 范围

- 派单 W522：新建 12 个纯 JVM Kotlin 文件，三包 ×（Model / Host / Stats / Test），三包互不 import，仅用 kotlin 标准库 + org.junit；禁 android / androidx / java.io / java.nio / 系统时钟；单文件 ≤600 行；每包 ≥11 条 @Test；禁 @Ignore 与占位断言。
- 包 A `core/src/main/java/io/legado/app/core/host/shelfplatband/`：平板带（platband），按带宽与线脚层级算立面分隔与是否偏斜。
- 包 B `core/src/main/java/io/legado/app/core/host/inkvandyke/`：凡戴克棕墨，按泥炭浸提时长与铁盐比例算深棕沉着与是否泛绿。
- 包 C `core/src/main/java/io/legado/app/core/host/readingimpluvium/`：阅读天井蓄水池（impluvium），按池面积与檐口挑出算采光反射与是否溢水。
- 未改既有文件；未碰避让清单（core/host 其他子目录、core/text/layout、core/bubble、core/chronicle、core/a2、help/*、.gitignore、assets、ForceLayout.kt、docs 既有件）；未本地编译、未 git 写操作、未联网。
- 新建 12 件，合计 1677 行；测试 54 条（A 18、B 18、C 18）。

### 件清单与物理行数

生产件：
1. `shelfplatband/ShelfplatbandModel.kt`（72 行）：`PlatbandSpec` / `PlatbandState` / `ShelfplatbandEvent` / `ShelfplatbandMark` / `ShelfplatbandStage`。
2. `shelfplatband/ShelfplatbandHost.kt`（257 行）：平板带状态机迁移器。
3. `shelfplatband/ShelfplatbandStats.kt`（35 行）：计数只读快照 + `Empty` 兜底。
4. `inkvandyke/InkvandykeModel.kt`（72 行）：`VandykeSpec` / `VandykeState` / `InkvandykeEvent` / `InkvandykeMark` / `InkvandykeStage`。
5. `inkvandyke/InkvandykeHost.kt`（257 行）：棕墨状态机迁移器。
6. `inkvandyke/InkvandykeStats.kt`（35 行）：计数只读快照 + `Empty` 兜底。
7. `readingimpluvium/ReadingimpluviumModel.kt`（72 行）：`ImpluviumSpec` / `ImpluviumState` / `ReadingimpluviumEvent` / `ReadingimpluviumMark` / `ReadingimpluviumStage`。
8. `readingimpluvium/ReadingimpluviumHost.kt`（257 行）：蓄水池状态机迁移器。
9. `readingimpluvium/ReadingimpluviumStats.kt`（35 行）：计数只读快照 + `Empty` 兜底。

测试件：
10. `shelfplatband/ShelfplatbandHostTest.kt`（195 行，18 @Test）。
11. `inkvandyke/InkvandykeHostTest.kt`（195 行，18 @Test）。
12. `readingimpluvium/ReadingimpluviumHostTest.kt`（195 行，18 @Test）。

## §2 契约（判据 ↔ 文件:行）

### 包 A shelfplatband（Host：`core/src/main/java/io/legado/app/core/host/shelfplatband/ShelfplatbandHost.kt`）

- ① bandWidthMm 钳到 [10, 200]，越界计 clamped：常量 `WIDTH_MIN/WIDTH_MAX` 见 Host.kt:27、30；钳制 Host.kt:136-137。
- ② mouldingLayers 钳到 [1, 5]，越界计 clamped：常量 `LAYER_MIN/LAYER_MAX` 见 Host.kt:39、42；钳制 Host.kt:178-179。
- ③ division = min(1, 带宽/200×0.6 + 层级/5×0.4)，钳到 [0,1]：Host.kt:203-207 `recomputeDivision()`。
- ④ mouldingLayers > 3 时 skewed=true 计 skewed：阈值 `SKEW_GATE` Host.kt:57；判定 Host.kt:142、183；偏斜计数 Host.kt:151、192。
- ⑤ 同宽同层幂等计 idempotent：原始值留档 Host.kt:100、103；分支 Host.kt:129、171。
- ⑥ 四态 Ready / Degraded（clamped/skewed）/ Empty（未设带宽）/ Failed：`refreshStage()` Host.kt:225-230；Stage 枚举 Model.kt:67。
- 模型锚点：`PlatbandSpec` Model.kt:14；`PlatbandState` Model.kt:26；`ShelfplatbandEvent` Model.kt:33（`SetWidth` :36、`SetLayers` :39、`Reset` data object :42）；`ShelfplatbandMark` Model.kt:46。
- 统计锚点：`snapshot()` Stats.kt:22；`companion object { val Empty }` Stats.kt:33。

### 包 B inkvandyke（Host：`core/src/main/java/io/legado/app/core/host/inkvandyke/InkvandykeHost.kt`）

- ① peatHours 钳到 [0, 72]，越界计 clamped：常量 `PEAT_MIN/PEAT_MAX` Host.kt:27、30；钳制 Host.kt:132-133。
- ② ironSaltRatio 钳到 [0, 0.5]，越界计 clamped：常量 `IRON_MIN/IRON_MAX` Host.kt:39、42；钳制 Host.kt:178-179。
- ③ depth = min(1, 时长/72×0.5 + 铁盐/0.5×0.5)，钳到 [0,1]：Host.kt:203-207 `recomputeDepth()`。
- ④ ironSaltRatio > 0.3f 时 greened=true 计 greened：阈值 `GREEN_GATE` Host.kt:57；判定 Host.kt:138、183；泛绿计数 Host.kt:147、192。
- ⑤ 同时同铁盐幂等计 idempotent：原始值留档 Host.kt:100、103；分支 Host.kt:125、171。
- ⑥ 四态 Ready / Degraded（clamped/greened）/ Empty（未设浸提）/ Failed：`refreshStage()` Host.kt:225-230；Stage 枚举 Model.kt:67。
- 模型锚点：`VandykeSpec` Model.kt:14；`VandykeState` Model.kt:26；`InkvandykeEvent` Model.kt:33（`SetPeat` :36、`SetIronSalt` :39、`Reset` data object :42）；`InkvandykeMark` Model.kt:46。
- 统计锚点：`snapshot()` Stats.kt:22；`Empty` Stats.kt:33。

### 包 C readingimpluvium（Host：`core/src/main/java/io/legado/app/core/host/readingimpluvium/ReadingimpluviumHost.kt`）

- ① poolAreaM2 钳到 [1, 30]，越界计 clamped：常量 `AREA_MIN/AREA_MAX` Host.kt:27、30；钳制 Host.kt:136-137。
- ② eaveOverhangMm 钳到 [200, 2500]，越界计 clamped：常量 `OVER_MIN/OVER_MAX` Host.kt:39、42；钳制 Host.kt:178-179。
- ③ reflection = min(1, 面积/30×0.5 + 挑出/2500×0.5)，钳到 [0,1]：Host.kt:203-207 `recomputeReflection()`。
- ④ eaveOverhangMm < 500 时 overflowing=true 计 overflowing：阈值 `OVERFLOW_GATE` Host.kt:57；判定 Host.kt:142、183；溢水计数 Host.kt:151、192。
- ⑤ 同面积同挑出幂等计 idempotent：原始值留档 Host.kt:100、103；分支 Host.kt:129、171。
- ⑥ 四态 Ready / Degraded（clamped/overflowing）/ Empty（未设池面积）/ Failed：`refreshStage()` Host.kt:225-230；Stage 枚举 Model.kt:67。
- 模型锚点：`ImpluviumSpec` Model.kt:14；`ImpluviumState` Model.kt:26；`ReadingimpluviumEvent` Model.kt:33（`SetArea` :36、`SetOverhang` :39、`Reset` data object :42）；`ReadingimpluviumMark` Model.kt:46。
- 统计锚点：`snapshot()` Stats.kt:22；`Empty` Stats.kt:33。

### 口径补充

- 钳制计数只在成功路径记一次；NaN / 无穷大直接进 Failed（`fail()` Host.kt:242），不计 clamped；空态下第二字段动作被拒（`reject()` Host.kt:236），不计成功。
- 三包各有一个 Float 字段（A 带宽、B 铁盐、C 面积），非有限值入口在该字段处理器可达并有测试锁定；Int 字段（层级 / 时长 / 挑出）恒有限，无 NaN 路径。
- Stats 为 data class，未手写 `copy/equals/hashCode/toString`；伴生对象只放 `val Empty`，无嵌套类。
- 测试 import 的 Host 类名与 main 的 `class ShelfplatbandHost` / `class InkvandykeHost` / `class ReadingimpluviumHost` 逐字一致；`Reset` 以 `XxxEvent.Reset`（不带括号）引用。
- 浮点常量统一 `f` 后缀；Int 参与折算处显式 `toFloat()`（A Host.kt:205、B Host.kt:204、C Host.kt:205），无 Int×Long、无 Float/Double 混算。

## §3 查重五层（命令原文 + 输出）

1. 目录层：`find core app -type d | grep -iE 'shelfplatband|inkvandyke|readingimpluvium'`

```
core/src/main/java/io/legado/app/core/host/inkvandyke
core/src/main/java/io/legado/app/core/host/readingimpluvium
core/src/main/java/io/legado/app/core/host/shelfplatband
core/src/test/java/io/legado/app/core/host/inkvandyke
core/src/test/java/io/legado/app/core/host/readingimpluvium
core/src/test/java/io/legado/app/core/host/shelfplatband
```

均为本单新建 main/test 目录，无同名既有目录。

2. 类名层：`grep -rn 'class ShelfplatbandHost\|class InkvandykeHost\|class ReadingimpluviumHost\|class PlatbandSpec\|class VandykeSpec\|class ImpluviumSpec' core/src app/src`

```
core/src/main/java/io/legado/app/core/host/inkvandyke/InkvandykeHost.kt:23:class InkvandykeHost {
core/src/main/java/io/legado/app/core/host/inkvandyke/InkvandykeModel.kt:14:data class VandykeSpec(
core/src/main/java/io/legado/app/core/host/readingimpluvium/ReadingimpluviumHost.kt:23:class ReadingimpluviumHost {
core/src/main/java/io/legado/app/core/host/readingimpluvium/ReadingimpluviumModel.kt:14:data class ImpluviumSpec(
core/src/main/java/io/legado/app/core/host/shelfplatband/ShelfplatbandHost.kt:23:class ShelfplatbandHost {
core/src/main/java/io/legado/app/core/host/shelfplatband/ShelfplatbandModel.kt:14:data class PlatbandSpec(
core/src/test/java/io/legado/app/core/host/inkvandyke/InkvandykeHostTest.kt:16:class InkvandykeHostTest {
core/src/test/java/io/legado/app/core/host/readingimpluvium/ReadingimpluviumHostTest.kt:16:class ReadingimpluviumHostTest {
core/src/test/java/io/legado/app/core/host/shelfplatband/ShelfplatbandHostTest.kt:16:class ShelfplatbandHostTest {
```

命中全部落在本单 12 文件内。

3. 公开符号层：`grep -rn 'ShelfplatbandHost\|InkvandykeHost\|ReadingimpluviumHost\|PlatbandSpec\|PlatbandState\|VandykeSpec\|VandykeState\|ImpluviumSpec\|ImpluviumState\|ShelfplatbandEvent\|InkvandykeEvent\|ReadingimpluviumEvent\|ShelfplatbandMark\|InkvandykeMark\|ReadingimpluviumMark\|ShelfplatbandStage\|InkvandykeStage\|ReadingimpluviumStage\|ShelfplatbandStats\|InkvandykeStats\|ReadingimpluviumStats' core/src app/src | grep -v 'host/shelfplatband/\|host/inkvandyke/\|host/readingimpluvium/'`

```
（0 行，rc=1）
```

本三包目录之外无任何公开符号命中。

4. HEAD 跟踪层：`git ls-tree -r --name-only HEAD | grep -iE 'host/shelfplatband|host/inkvandyke|host/readingimpluvium|Shelfplatband|Inkvandyke|Readingimpluvium'`

```
（0 行，rc=1）
```

5. green 分支层：`git ls-tree -r --name-only origin/green | grep -iE 'host/shelfplatband|host/inkvandyke|host/readingimpluvium|Shelfplatband|Inkvandyke|Readingimpluvium'`

```
（0 行，rc=1）
```

`origin/green` 引用存在（已 `git rev-parse --verify` 核实），其上无同名文件。

## §4 四闸末行原文

1. 语法闸：`python3 /tmp/w522_lint_pure.py`（逐文件纯函数复核驱动；12 文件清单见 `/tmp/w522_files.txt`）

```
KOTLIN-LINT-PURE: PASS（12 个文件；S8 符号出处 / S7 可见性全仓扫描项按超时前科跳过，未代判）
PURE_RC=0
```

取证说明：`kotlin-syntax-lint.py` 全量模式首调即递归 glob 全仓 6157 个 .kt 建声明表（`pkg_decls()` / `internal_types()`），满槽并发下前台易撞 rc=124 超时（前科在册）；本次未谎报全量 PASS，改为逐文件驱动，跑通不依赖全仓索引的纯函数检查：括号配对 S1、条件尾逗号 S2、模板粘连汉字 S4、裸色值、internal import、Text fontFamily、新增超档、import 包种子、小写扩展属性出处。跳过的 S8 符号出处 / S7 可见性两条依赖全仓声明表，其判定留待云端 CI 编译期兜底。另补脱注释自核：12 文件可执行代码 0 个无 f 后缀十进制字面量、0 处 Double 类型标注。

2. 纯净闸：`python3 data_scripts/check-core-purity.py`

```
✓ core 纯净：3817 个 .kt 无平台/androidx 与 ui 反向依赖
PURITY_RC=0
```

3. 孤儿闸：`python3 data_scripts/check-orphan-entries.py --list`

```
扫描声明 19 个；无外部引用 0 个：
ORPHAN_RC=0
```

口径点明：该脚本默认根为 astro/ 与 host/Sky*，本三包不在其扫描范围，此 PASS 近乎空判；本单公开符号外部 0 命中已由 §3 第 3 层自核（未接线里程碑状态）。

4. 行预算闸：`python3 data_scripts/check-line-budget.py <12 文件>`

```
LINE-BUDGET: DONE（12 件，超档 0；只报不拦，档位以派单 R 为准）
BUDGET_RC=0
```

12 件全部 IN-BAND（Host 物理 257；Model 物理 72；Stats 物理 35；Test 物理 195）。

补充混算闸：`python3 data_scripts/check-float-double-mix.py .`

```
FLOAT-DOUBLE-MIX: PASS（契约层 20 个文件无 Float/Double 混算返回）
FDM_RC=0
```

口径点明：FDM 只扫 `contract/*.kt`，core/host 不在其根；本单三包的混算复核以上述脱注释自核为准。

## §5 二阶三阶影响、反例边界与认知成本

### 二阶三阶影响

- 降级锁存粘性：clamped / skewed / greened / overflowing 一旦发生，`degraded` 置位后保持，须 `Reset` 才清；后续参数回到良好区间，阶段仍为 Degraded。这与仓内既有 host 三包同一模型，避免各包阶段语义分叉。二阶影响：上层若把 Degraded 当「当前仍坏」展示，会看到恢复后仍挂降级标；接线单需以 Reset 或显式恢复事件清锁存。
- 幂等比对用钳制前原始值：重交一个被钳回的原始值（如越界下限两次），优先记 clamped 而不是 idempotent；避免「钳制后相等」被误读成无操作。三阶影响：统计口径里 clamped 与 idempotent 互斥，观测打点不可相加解读为两类独立事件。
- 非有限输入进 Failed 后不再接收动作：NaN / 无穷大直接 `fail()`，后续事件一律 REJECTED；防止脏浮点参与归一计算产出 NaN 过渡污染快照。二阶影响：Failed 是终态，只能靠 Reset 回到 Empty，接线侧需提供复位入口。
- 空态闸门：第一字段（带宽 / 浸提时长 / 池面积）未设时，第二字段动作被拒并保持 Empty；防止半套参数算出无意义归一值。
- 标记载体分离：Host 迁移只读内部字段，不回读 `stats`；统计只供观测打点。三阶影响：后续若在判定里反查计数（例如按成功次数限流），会破坏单向依赖，应另建规则件而不是改 Host。

### 反例边界（≥3）

1. 阈值严格不等：偏斜 `层级 > 3`、泛绿 `铁盐 > 0.3f`、溢水 `挑出 < 500`，贴边值（3 层 / 0.3 / 500mm）不判坏；测试分别锁定 A `100mm,3 层→不 skewed`、B `36h,0.3→不 greened`、C `15m²,500→不 overflowing`；若未来把比较改成 `≤` / `≥`，这三条边界用例翻转。
2. 上下限钳制 inclusive：低于下限钳到下限、高于上限钳到上限，贴边值不计 clamped；越界与贴边是两类不同路径。区间：A [10,200] / [1,5]，B [0,72] / [0,0.5]，C [1,30] / [200,2500]。
3. 空态先设第二字段：未设第一字段时发第二字段事件，快照保持 Empty、计 rejected，不写默认规格之外的值（A SetLayers、B SetIronSalt、C SetOverhang 各一条用例锁定）。
4. Failed 后事件：进入 Failed 后再发任何 Set 事件均 REJECTED，`reason` 保留首个非有限输入的描述；三包 NaN 入口各有两条用例（NaN、正无穷）锁定。
5. Reset 保留累计统计：复位回 Empty，但 `eventTotal` 等计数不清零；空统计 `Empty` 全零，避免 0 被误读成跑过一趟无收口。
6. 浮点等值：同参幂等用原始值 `==` 比对；归一后的 division / depth / reflection 只在测试里以 1e-4 容差断言，不做严格等值，避免浮点尾差染红。

### 认知成本

- 三包结构同构：Spec / State / Event(sealed) / Mark / Stage / Host / Stats 七件套，新接手者读懂一包即可类推另两包；Host 内迁移顺序统一为「事件总数 → Failed/空态拒入 → 有限值校验（Float 字段）→ 钳制 → 幂等比对 → 分支计数 → 刷新阶段 → 发布快照」。
- 命名前缀不同形：目录前缀为 `shelfplatband / inkvandyke / readingimpluvium`，包内领域前缀为 `Platband / Vandyke / Impluvium`（Host/Stats/Event 用目录前缀，Spec/State/Mark/Stage 用领域前缀）；对照见 §2 锚点表，跨包引用时需按表核对，避免望文生义拼错符号名。
- 统计字段按包取子集：A `skewedCount`、B `greenedCount`、C `overflowingCount`，其余 eventTotal / rejectedCount / clampedCount / idempotentCount / successCount 三包同名同义。

## §6 未验证项

- 编译与单测执行留云端 CI：沙箱禁本地编译（gradlew / gradle / javac / kotlinc 一次未跑），类型解析、可空性、JUnit 运行期红绿与 54 条断言期望值待测试轮验。
- 静态闸覆盖不到：真类型推断、重载绑定、sealed `when` 穷尽性、泛型约束，只有云端 clean 编译 + `testAppDebugUnitTest` 能判；跳过的 S8 符号出处 / S7 可见性全仓扫描同属此列。
- 接线另单：本层尚无 app/main 生产调用方；orphan 默认根不覆盖 core 目录，接线后回扫静态引用。

## §7 交接

1. 三包 Host 尚未接线；后续视觉层 / 装配单接入时分别订阅 `ShelfplatbandHost` / `InkvandykeHost` / `ReadingimpluviumHost`，事件入口统一为 `dispatch(event)`，只读消费 `state` / `stage` / `lastMark` / `stats`。
2. 统计口径与观测打点对齐 §2 末段； `snapshot()` 键名稳定，勿在接线侧改名。
3. 本单未碰避让清单与工作区既有未提交改动；三包之间无 import，后续若需共享规则应下沉公共件，不得反向依赖其他 host 子包。
4. 三包 Float 字段位置不同（A 第一字段、B 第二字段、C 第一字段），接线做输入校验时按 §2 口径补充段对齐，勿把 NaN 守卫套到 Int 字段处理器上。

## §8 新发现问题

- lint 脚本全仓建声明表在满槽并发下前台易超时（rc=124 前科）：本次 12 文件未跑全量 `kotlin-syntax-lint.py`，改逐文件纯函数驱动取证，S8/S7 两条全仓扫描项如实标注未代判。｜处置：已入队（后续可考虑声明表落盘缓存，避免每次进程重建；全量扫描待云端 CI 或低并发窗口补跑）。
- 三包含义阈值分散在各 Host 私有伴生常量（3 层 / 0.3 铁盐 / 500mm 挑出），无集中阈值表；后续若要调参需逐包改常量。｜处置：已入队（达到三包以上同构件后再抽公共阈值件，避免过早抽象）。
- 目录前缀与领域前缀不同形（`readingimpluvium` vs `Impluvium`），跨包拼接符号名有拼错风险。｜处置：已处置（§2 锚点表 + §5 认知成本段已写明对照；后续新包沿用同一约定并在派单里注明）。
- 本批三包的 Float/Int 字段位置不一致（A/C Float 在前、B Float 在后），有限值校验落点随字段位置走，结构同构但入口类型不一致。｜处置：已处置（§2 口径补充段 + §7 交接第 4 条已注明；接线单按字段位置对齐守卫）。

域: core/host/{shelfplatband,inkvandyke,readingimpluvium}
未验证: 编译+单测，待 green-next
state: 待验
RECEIPT: W522 | 新建 12 | 测试 54 条 | 判废 0 | 对照组 0
