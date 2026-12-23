# 写码-W458-批单-shelftier-inkpine-readingarcade-20261205

## 1. 范围

`core/src/main/java/io/legado/app/core/host/` 下新建三包纯 JVM 状态机：`shelftier`（书架层档：按层档高与最高书高算适配率与书脊挤压判定）、`inkpine`（墨松：按枝层数与墨枯度算苍劲度与僵硬判定）、`readingarcade`（阅读拱廊：按拱高与跨宽算明暗比与压抑判定）；每包 Model / Host / Stats 三件生产件 + 一件 Test，共 12 个文件。

- 依赖面：仅 Kotlin 标准库 + kotlin.math（Host 各用 `min`，包 A / 包 C 另用 `max`）+ org.junit；未 import android / androidx / java.io / java.nio，未取系统时钟，三包互不 import，也未 import core/host 其他子包。
- 避让：未触碰 core/host 其他子目录、core/text/layout、core/bubble、core/chronicle、core/a2、app/src/main/java/io/legado/app/help/{artifact,bubble}、.gitignore、app/src/main/assets、core/render/ForceLayout.kt、既有 docs。
- 未本地编译（未跑 gradlew / gradle / javac / kotlinc），未做任何 git 写操作（未 add / commit / push / restore）。

### 1.1 件清单与物理行数

生产件：

1. `shelftier/ShelftierModel.kt`（74 行）：`TierSpec(tierHeightMm, tallestBookMm)`、`TierState(spec, fitRatio, squeezed)`、`ShelftierEvent`（SetTier / SetBook / Reset）、`ShelftierMark`、`ShelftierStage`。
2. `shelftier/ShelftierHost.kt`（235 行）：`dispatch(event): TierState`；可读字段 `state / stage / reason / lastMark / stats`。
3. `shelftier/ShelftierStats.kt`（38 行）：事件总数、拒数、clamped / squeezed / idempotent、成功数；`snapshot(): Map<String, Int>`；`companion object { val Empty }`。
4. `inkpine/InkpineModel.kt`（74 行）：`PineSpec(branchLayers, inkDryness)`、`PineState(spec, vigor, rigid)`、`InkpineEvent`（SetLayers / SetDryness / Reset）、`InkpineMark`、`InkpineStage`。
5. `inkpine/InkpineHost.kt`（236 行）：`dispatch(event): PineState`；可读字段同上。
6. `inkpine/InkpineStats.kt`（38 行）：事件总数、拒数、clamped / rigid / idempotent、成功数；快照 + Empty。
7. `readingarcade/ReadingarcadeModel.kt`（74 行）：`ArcadeSpec(archHeightDp, spanWidthDp)`、`ArcadeState(spec, lightRatio, oppressive)`、`ReadingarcadeEvent`（SetArch / SetSpan / Reset）、`ReadingarcadeMark`、`ReadingarcadeStage`。
8. `readingarcade/ReadingarcadeHost.kt`（235 行）：`dispatch(event): ArcadeState`；可读字段同上。
9. `readingarcade/ReadingarcadeStats.kt`（38 行）：事件总数、拒数、clamped / oppressive / idempotent、成功数；快照 + Empty。

测试件：

10. `shelftier/ShelftierHostTest.kt`（165 行，15 条 `@Test`）。
11. `inkpine/InkpineHostTest.kt`（156 行，14 条 `@Test`）。
12. `readingarcade/ReadingarcadeHostTest.kt`（156 行，14 条 `@Test`）。

物理行合计 1519；测试合计 43 条 `@Test`；无 `@Ignore`，无占位断言。

## 2. 契约（判据编号 ↔ 文件:行）

### 2.1 包 A shelftier（书架层档）

- 判据①（tierHeightMm 钳到 [150,450]，越界计 clamped）：`ShelftierHost.kt:114-115`（越界判定 → `coerceIn(TIER_MIN, TIER_MAX)`）；常量 `TIER_MIN = 150f` / `TIER_MAX = 450f` 见 `29/32`。
- 判据②（tallestBookMm 钳到 [80,420]，越界计 clamped）：`ShelftierHost.kt:153-154`（越界判定 → `coerceIn(BOOK_MIN, BOOK_MAX)`）；常量 `BOOK_MIN = 80f` / `BOOK_MAX = 420f` 见 `35/38`。
- 判据③（fitRatio = min(1, (层档高 - 最高书高) / max(层档高,1) × 2)，钳到 [0,1]）：`recompute` `184-186`（分母 `184`、折算 raw `185`、`min(RATIO_MAX, …coerceIn(RATIO_MIN, RATIO_MAX))` `186`）；`RATIO_GAIN = 2f`、`RATIO_MIN = 0f`、`RATIO_MAX = 1f` 见 `41/44/47`。
- 判据④（fitRatio < 0.1 时 squeezed=true，计 squeezed）：挤压置位 `187`（`fitRatio < SQUEEZE_THRESHOLD`）；计数与标记 `130-133/168-171`；阈值 `SQUEEZE_THRESHOLD = 0.1f` 见 `50`。
- 判据⑤（同 tier+book 幂等计 idempotent）：SetTier `117-120`，SetBook `156-159`；同参重复提交早退记 `idempotentCount`、标记 `IDEMPOTENT`，不重算状态、不重复累加挤压 / 钳制计数。
- 判据⑥（Ready / Degraded(有 clamped/squeezed) / Empty(未设层高) / Failed）：`refreshStage` `203-211`；Empty 分支 `208`；Degraded 分支 `209`；降级置位 `127/131`、`165/169`。

### 2.2 包 B inkpine（墨松）

- 判据①（branchLayers 钳到 [2,9]，越界计 clamped）：`InkpineHost.kt:115-116`（越界判定 → `coerceIn(LAYERS_MIN, LAYERS_MAX)`）；常量 `LAYERS_MIN = 2` / `LAYERS_MAX = 9` 见 `28/31`。
- 判据②（inkDryness 钳到 [0,1]，越界计 clamped）：`InkpineHost.kt:154-155`（越界判定 → `coerceIn(DRY_MIN, DRY_MAX)`）；常量 `DRY_MIN = 0f` / `DRY_MAX = 1f` 见 `34/37`。
- 判据③（vigor = min(1, 枝层数/9 × 0.5 + 墨枯度 × 0.5)，钳到 [0,1]）：`recompute` `185-187`（layerPart `185`、dryPart `186`、`min(VIGOR_MAX, …coerceIn(VIGOR_MIN, VIGOR_MAX))` `187`）；`LAYERS_FULL = 9f`、`LAYER_WEIGHT = 0.5f`、`DRY_WEIGHT = 0.5f`、`VIGOR_MIN = 0f`、`VIGOR_MAX = 1f` 见 `40/43/46/49/52`。
- 判据④（vigor < 0.3 时 rigid=true，计 rigid）：僵硬置位 `188`（`vigor < RIGID_THRESHOLD`）；计数与标记 `131-134/169-172`；阈值 `RIGID_THRESHOLD = 0.3f` 见 `55`。
- 判据⑤（同 layers+dryness 幂等计 idempotent）：SetLayers `118-121`，SetDryness `157-160`；同参重复提交早退记 `idempotentCount`、标记 `IDEMPOTENT`。
- 判据⑥（Ready / Degraded(有 clamped/rigid) / Empty(未设枝层) / Failed）：`refreshStage` `204-212`；Empty 分支 `209`；Degraded 分支 `210`；降级置位 `128/132`、`166/170`。

### 2.3 包 C readingarcade（阅读拱廊）

- 判据①（archHeightDp 钳到 [400,1600]，越界计 clamped）：`ReadingarcadeHost.kt:114-115`（越界判定 → `coerceIn(ARCH_MIN, ARCH_MAX)`）；常量 `ARCH_MIN = 400f` / `ARCH_MAX = 1600f` 见 `29/32`。
- 判据②（spanWidthDp 钳到 [300,1600]，越界计 clamped）：`ReadingarcadeHost.kt:153-154`（越界判定 → `coerceIn(SPAN_MIN, SPAN_MAX)`）；常量 `SPAN_MIN = 300f` / `SPAN_MAX = 1600f` 见 `35/38`。
- 判据③（lightRatio = min(1, 拱高/max(跨宽,1) × 0.5)，钳到 [0,1]）：`recompute` `184-186`（分母 `184`、折算 raw `185`、`min(RATIO_MAX, …coerceIn(RATIO_MIN, RATIO_MAX))` `186`）；`RATIO_FACTOR = 0.5f`、`RATIO_MIN = 0f`、`RATIO_MAX = 1f` 见 `41/44/47`。
- 判据④（lightRatio < 0.4 时 oppressive=true，计 oppressive）：压抑置位 `187`（`lightRatio < OPPRESSIVE_THRESHOLD`）；计数与标记 `130-133/168-171`；阈值 `OPPRESSIVE_THRESHOLD = 0.4f` 见 `50`。
- 判据⑤（同 arch+span 幂等计 idempotent）：SetArch `117-120`，SetSpan `156-159`；同参重复提交早退记 `idempotentCount`、标记 `IDEMPOTENT`。
- 判据⑥（Ready / Degraded(有 clamped/oppressive) / Empty(未设拱高) / Failed）：`refreshStage` `203-211`；Empty 分支 `208`；Degraded 分支 `209`；降级置位 `127/131`、`165/169`。

## 3. 查重记录（五层）

### 3.1 目录层

命令：
```
find core/src app/src -type d \( -name shelftier -o -name inkpine -o -name readingarcade \)
```
输出：
```
core/src/main/java/io/legado/app/core/host/inkpine
core/src/main/java/io/legado/app/core/host/readingarcade
core/src/main/java/io/legado/app/core/host/shelftier
core/src/test/java/io/legado/app/core/host/inkpine
core/src/test/java/io/legado/app/core/host/readingarcade
core/src/test/java/io/legado/app/core/host/shelftier
```
仅命中本单新建的三个 main 目录 + 三个 test 目录；开工前已实测三 main 目录不存在。

### 3.2 类名层

命令：
```
grep -rnE 'class (ShelftierHost|ShelftierStats|InkpineHost|InkpineStats|ReadingarcadeHost|ReadingarcadeStats)\b|(data )?class (TierSpec|TierState|PineSpec|PineState|ArcadeSpec|ArcadeState)\b|enum class (ShelftierMark|ShelftierStage|InkpineMark|InkpineStage|ReadingarcadeMark|ReadingarcadeStage)\b' core/src app/src | grep -vE '/(shelftier|inkpine|readingarcade)/'
```
输出：
```
core/src/main/java/io/legado/app/core/text/layout/ladder/LadderSpec.kt:11:data class TierSpec(
```
备注：仓内 `core/text/layout/ladder` 包既有一个同名短名 `TierSpec`（不同包、不同字段：`tiers: List<TierSpec>`）；本包包 A 的 `TierSpec` 位于 `io.legado.app.core.host.shelftier`，未 import ladder 包，测试只 import 本包类型，编译期按全限定名隔离；其余 Host / Stats / Mark / Stage / State / Spec 短名在三包之外无同名 class / enum 声明。

### 3.3 符号层

命令（逐个新公开符号，core/src + app/src，排除本单三包目录）：
```
grep -rnE '\b(TierSpec|TierState|PineSpec|PineState|ArcadeSpec|ArcadeState|ShelftierEvent|ShelftierMark|ShelftierStage|ShelftierHost|ShelftierStats|InkpineEvent|InkpineMark|InkpineStage|InkpineHost|InkpineStats|ReadingarcadeEvent|ReadingarcadeMark|ReadingarcadeStage|ReadingarcadeHost|ReadingarcadeStats)\b' core/src app/src | grep -vE '/(shelftier|inkpine|readingarcade)/'
```
输出：
```
core/src/main/java/io/legado/app/core/text/layout/ladder/LadderSpec.kt:11:data class TierSpec(
core/src/main/java/io/legado/app/core/text/layout/ladder/LadderSpec.kt:30:    val tiers: List<TierSpec>,
core/src/main/java/io/legado/app/core/text/layout/ladder/LadderSpec.kt:80:                TierSpec(
```
备注：除 ladder 包既有 `TierSpec` 外，三包 `*Event / *Mark / *Stage / *Host / *Stats` 与 `Pine / Arcade` 短名在三包之外无代码符号命中；`TierSpec` 跨包同名不构成引用冲突（本单未 import 对方）。

### 3.4 已入库层（HEAD）

命令：
```
git ls-tree -r --name-only HEAD | grep -E 'shelftier|inkpine|readingarcade'
```
输出：空（0 行，grep 退出码 1）；本单 12 个文件在 HEAD 中不存在（HEAD：4cec2fb8512cffc19cb1ca2466df80d46af2d495）。

### 3.5 远支层（origin/green）

命令：
```
git ls-tree -r --name-only origin/green | grep -E 'shelftier|inkpine|readingarcade'
```
输出：空（0 行，grep 退出码 1）；本单三包路径在 `origin/green` 不存在（`origin/green` ref 已核实存在：a9e6ef930c57a001b617018aa03ba7d9f11caf20）。

## 4. 四闸末行原文

### 4.1 语法级预检

命令：
```
python3 data_scripts/kotlin-syntax-lint.py <12 个文件>
```
末行原文：
```
KOTLIN-LINT: PASS（12 个文件）
```
过程备注：12 文件一次后台 560s 时限驱动跑完，rc=0，未谎报 PASS。Host / Test 文件头已加显式同包 import；枚举条目各占一行；`when` 分支体两条语句均包 `{ }`；未 import 不存在的顶层函数；非有限判定用 `x.isNaN() || x.isInfinite()`；无 `minByOrNull` / `maxByOrNull`；Stats 全部为 data class，未手写 `copy/equals/hashCode/toString`；无 Int×Long、Int/Float 混算（包 B 枝层折算处显式 `branchLayers.toFloat()`，其余常量与操作数均为 Float）；命名参数与 data class 字段逐字一致；`data object` 事件在测试中写作 `XxxEvent.Reset`，不带括号；伴生对象只放 `val Empty`，无嵌套类。

### 4.2 core 纯净度（六个目录分包各跑一次）

命令：
```
python3 data_scripts/check-core-purity.py core/src/main/java/io/legado/app/core/host/shelftier
python3 data_scripts/check-core-purity.py core/src/main/java/io/legado/app/core/host/inkpine
python3 data_scripts/check-core-purity.py core/src/main/java/io/legado/app/core/host/readingarcade
python3 data_scripts/check-core-purity.py core/src/test/java/io/legado/app/core/host/shelftier
python3 data_scripts/check-core-purity.py core/src/test/java/io/legado/app/core/host/inkpine
python3 data_scripts/check-core-purity.py core/src/test/java/io/legado/app/core/host/readingarcade
```
末行原文（main 三包 + test 三包）：
```
✓ core 纯净：3 个 .kt 无平台/androidx 与 ui 反向依赖
✓ core 纯净：1 个 .kt 无平台/androidx 与 ui 反向依赖
✓ core 纯净：3 个 .kt 无平台/androidx 与 ui 反向依赖
✓ core 纯净：1 个 .kt 无平台/androidx 与 ui 反向依赖
✓ core 纯净：3 个 .kt 无平台/androidx 与 ui 反向依赖
✓ core 纯净：1 个 .kt 无平台/androidx 与 ui 反向依赖
```

### 4.3 孤儿入口

默认根口径（基线，对齐既有报告）：
```
python3 data_scripts/check-orphan-entries.py --list
```
末行原文：
```
扫描声明 19 个；无外部引用 0 个：
```
补充复扫（`--roots` 指向本单三个 main 目录、`--globs *.kt`，list 模式只列不拦）：
```
扫描声明 18 个；无外部引用 18 个：
```
备注：孤儿闸语料只扫 `app/src/main`，本层纯 JVM 契约尚未接壳层，测试引用不在其语料内；18 个待接线符号均为新层契约，非死链路，待接线单补 `--roots core/src/main/java/io/legado/app/core/host` 复扫。

### 4.4 行数预算

命令：
```
python3 data_scripts/check-line-budget.py <12 个文件>
```
末行原文：
```
LINE-BUDGET: DONE（12 件，超档 0；只报不拦，档位以派单 R 为准）
```
12 件全部 IN-BAND：Model 有效行 29、Stats 有效行 23、Host 有效行 162-165、Test 有效行 137-145；物理行均远低于 600 行单文件上限（最大 236 行）。

## 5. 三节自检

### 5.1 二阶三阶影响

- 直接效果：三包各自产出不可变状态快照（`TierState` / `PineState` / `ArcadeState`）与事件封闭集合，Host 是纯迁移器；视觉 / 壳层只消费快照、把动作翻译成事件，不能就地改状态。
- 谁将来消费：书架层档排版接包 A（适配率与书脊挤压提示），墨松画法渲染接包 B（苍劲度与僵硬提示），拱廊读书位布局接包 C（明暗比与压抑提示）；`Stats.snapshot(): Map<String, Int>` 供后续接线观测打点。
- 二阶后果：三包物理隔离、互不 import，单包改坏不会经引用链把另外两包带红；不可变快照让接线侧无需担心并发改状态。三阶后果：`Mark / Stage / Stats` 三件套在三包同构，后续第四个宿主状态机可照此模板，但按既有 siblingFree 口径不预先抽公共基类；三包公开简单名除包 A `TierSpec` 与 ladder 包跨包同名外无仓内冲突（见 §3.2/§3.3），接线时仍应按全限定名引用。
- 回收面：三包层档高 / 书高、枝层 / 枯度、拱高 / 跨宽参数都在 Host 内内存持有，不落盘；后续若要跨会话保留，应另起持久化件，不要在本 Host 内引入 IO。包 A 的 [150,450] 层高、[80,420] 书高、×2 放大系数、0.1 挤压阈值，包 B 的 [2,9] 枝层、[0,1] 枯度、9 满档基准、0.5/0.5 权重、0.3 僵硬阈值，包 C 的 [400,1600] 拱高、[300,1600] 跨宽、×0.5 折算系数、0.4 压抑阈值，都是 companion 常量，接线侧不应在外部复刻一份数值口径。

### 5.2 反例与边界

1. 空数据：包 A 未设层高落 Empty，先到的 `SetBook` 进入空态不崩；包 B 未设枝层落 Empty，先到的 `SetDryness` 进入空态；包 C 未设拱高落 Empty，先到的 `SetSpan` 进入空态；三包都不留空白态、不抛异常。
2. 越界与非法入参：包 A 层高双向钳到 [150,450]、书高双向钳到 [80,420]；包 B 枝层双向钳到 [2,9]、枯度双向钳到 [0,1]；包 C 拱高双向钳到 [400,1600]、跨宽双向钳到 [300,1600]；NaN / Infinite 输入拒入落 Failed，其后事件一律 REJECTED。`Stage.Failed` 枚举保留，由非有限浮点输入触发；枝层为 Int，无 NaN/Infinite 面。
3. 重复与一次性：三包同参重复提交记幂等并早退，状态不变；钳制 / 挤压 / 僵硬 / 压抑类计数只在成功路径记一次，不在每次 publish 重复累加；降级标记 `degraded` 一次性置位，只有 `Reset` 或重建 Host 才清。
4. 阈值边界：包 A 适配率恰为 0.1 不挤压（严格小于）；包 B 苍劲度恰为 0.3 不僵硬（严格小于）；包 C 明暗比恰为 0.4 不压抑（严格小于）。测试分别覆盖边界两侧。
5. 除零与负量迂回：包 A 折算分母 `max(tierHeightMm, 1f)`、包 C 折算分母 `max(spanWidthDp, 1f)`，归一后分母不可能为 0；包 A 书高大于层高时分子为负、包 C 跨宽过大时 raw 为低比值，负值由 `coerceIn(0, 1)` 钳 0；包 B 苍劲度下限由 `coerceIn(0, 1)` 兜住，即便未来放开输入域也不会产出负值。
6. 能力回落：包 A 适配率按层高与书高一维线性折算，不承担书脊厚度、并排册数与层板下沉；包 B 苍劲度按枝层与枯度一维折算，不承担墨色浓淡、绢底质感与松针走向；包 C 明暗比按拱高与跨宽一维折算，不承担采光朝向、拱券进深与檐口挑出长度。

### 5.3 认知成本

- 本单延续既有 HostState/HostAction 口径，每包再加 `Mark`（事件处置标记）、`Stage`（宿主显式状态）、`Stats`（只读累计）三件套；三包枚举各自独立声明，前缀区分。
- 命名澄清：`Stats` 各包只取自己的统计子集——包 A 无 rigid / oppressive 键位，包 B 无 squeezed / oppressive 键位，包 C 无 squeezed / rigid 键位；缺省键位恒为 0 不是漏实现，接线读 Stats 时勿误读为「应有非零值」。
- 概念数量可控：每包一个 Host 迁移器、一份 Model 数据契约、一份 Stats，上手只需理解「事件进、快照出」一条主线。各包 `degraded` 是一次性置位的降级标记，复位只走 Reset 或重建 Host，不在常规事件里清零。
- 同名提示：本批 `TierSpec` 与 `core/text/layout/ladder` 包既有同名短名并存（§3.2）；后续若在同文件同时引用两包类型，必须用全限定名或显式 import 消歧，不要在三包之间复制粘贴符号名。

## 6. 未验证项

- 编译：未验证，待云端 CI（green-next）。本地未跑 `gradlew` / `gradle` / `javac` / `kotlinc`，未污染工作区与缓存。
- 单测运行：43 条 `@Test` 未在本地执行通过，待云端 CI 跑全量单测后确认；本报告不采信自评，验收代理将独立重算每条判据。
- 壳层接线：三包公开状态机暂无生产调用方，待后续接线单。
- 未执行任何 git 写操作：未 add / commit / push / restore。

## 7. 交接

- 待壳层接线：`ShelftierHost` / `InkpineHost` / `ReadingarcadeHost` 及各自 State/Stats 公开符号暂无外部引用，建议接线单点名为书架层档适配域、墨松苍劲域、拱廊明暗域；接线单应给 `check-orphan-entries.py` 补 `--roots core/src/main/java/io/legado/app/core/host` 复扫，避免重蹈「写完没人调」三绿事故。
- 观察项（非本单缺陷）：`check-orphan-entries.py` 默认根不含 `core/host` 新子目录，新层写码期间孤儿闸对本层天然失明，建议主控在闸配置里补 host 根目录。
- 跨模块问题记录：包 A 的层高与书高、包 B 的枝层与枯度、包 C 的拱高与跨宽均由壳层注入，Host 不自取布局；钳制与阈值口径都在本包内收口，壳层不要再另立一套适配率 / 苍劲度 / 明暗比算法。
- 同名提示：`TierSpec` 与 ladder 包短名重叠，接线单若并引两包必须 FQN 消歧；其余短名已核三包之外无代码符号命中。

## 8. 新发现问题

- 包 A `TierSpec` 与 `core/text/layout/ladder/LadderSpec.kt:11` 既有 `TierSpec` 跨包同名（已处置）：两包字段不同、互不 import，编译期按全限定名隔离；本单测试仅 import 本包类型，未引入消歧负担。后续接线若同文件并引，须 FQN 或显式 import 消歧，待接线单裁。
- 孤儿闸对 core/host 新层天然失明（已入队）：`check-orphan-entries.py` 默认根为 astro/host/render 旧路径，本单三包 18 个公开符号在默认口径下不被扫描；接线单复扫时需显式补 `--roots core/src/main/java/io/legado/app/core/host`。
- 三包 Stats 键位互不相同（已处置）：squeezedCount / rigidCount / oppressiveCount 分属三包，接线观测打点时须按包取键，缺省键为 0；本单未抽公共 Stats 基类，避免过度抽象。
- 语法预检整批驱动须留足时限（已入队）：仓内全量 .kt 建索引一次成本偏高，单文件 100s 口径易 rc=124；本单 12 文件后台 560s 一次跑完 rc=0，后续批次建议直接后台长时限驱动。
- 包 A 适配率负量分支在公开钳制域内部分不可达（已处置）：层高钳 ≥150、书高钳 ≤420，层高小于书高时分子为负，`coerceIn(0, …)` 下限作为防御层保留，判据③字面口径未删减，测试锁低比值挤压路径；是否放宽输入域以触达负量，待主控裁。

## 9. 回执

域: core/host/{shelftier,inkpine,readingarcade}
未验证: 编译+单测，待 green-next
state: 待验
RECEIPT: W458 | 新建 12 | 测试 43 条 | 判废 0 | 对照组 0
