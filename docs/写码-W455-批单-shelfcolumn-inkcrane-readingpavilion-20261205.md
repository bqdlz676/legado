# 写码-W455-批单-shelfcolumn-inkcrane-readingpavilion-20261205

## 1. 范围

`core/src/main/java/io/legado/app/core/host/` 下新建三包纯 JVM 状态机：`shelfcolumn`（书架立柱截面与层高的单柱承重、双柱判定）、`inkcrane`（墨鹤颈角与墨浓的体态优雅度、走形判定）、`readingpavilion`（阅读亭跨度与立柱数的遮蔽率、漏风判定）；每包 Model / Host / Stats 三件生产件 + 一件 Test，共 12 个文件。

- 依赖面：仅 Kotlin 标准库 + kotlin.math（三包 Host 各用 `min`，包 A 另用 `max`/`round`，包 B 另用 `abs`，包 C 另用 `max`）+ org.junit；未 import android / androidx / java.io / java.nio，未取系统时钟，三包互不 import，也未 import core/host 其他子包。
- 避让：未触碰 core/host 其他子目录、core/text/layout、core/bubble、core/chronicle、core/a2、app/src/main/java/io/legado/app/help/{artifact,bubble}、.gitignore、app/src/main/assets、core/render/ForceLayout.kt、既有 docs。
- 未本地编译（未跑 gradlew / gradle / javac / kotlinc），未做任何 git 写操作（未 add / commit / push / restore）。

### 1.1 件清单与物理行数

生产件：

1. `shelfcolumn/ShelfcolumnModel.kt`（72 行）：`ColumnSpec(sectionMm, tierHeightMm)`、`ColumnState(spec, capacityKg, doubleColumn)`、`ShelfcolumnEvent`（SetSection / SetTier / Reset）、`ShelfcolumnMark`、`ShelfcolumnStage`。
2. `shelfcolumn/ShelfcolumnHost.kt`（262 行）：`dispatch(event): ColumnState`；可读字段 `state / stage / reason / lastMark / stats`。
3. `shelfcolumn/ShelfcolumnStats.kt`（35 行）：事件总数、拒数、clamped / doubleColumn / idempotent、成功数；`snapshot(): Map<String, Int>`；`companion object { val Empty }`。
4. `inkcrane/InkcraneModel.kt`（72 行）：`CraneSpec(neckAngleDeg, inkDensity)`、`CraneState(spec, elegance, distorted)`、`InkcraneEvent`（SetNeck / SetDensity / Reset）、`InkcraneMark`、`InkcraneStage`。
5. `inkcrane/InkcraneHost.kt`（258 行）：`dispatch(event): CraneState`；可读字段同上。
6. `inkcrane/InkcraneStats.kt`（35 行）：事件总数、拒数、clamped / distorted / idempotent、成功数；快照 + Empty。
7. `readingpavilion/ReadingpavilionModel.kt`（72 行）：`PavilionSpec(spanDp, pillarCount)`、`PavilionState(spec, coverRatio, leaky)`、`ReadingpavilionEvent`（SetSpan / SetPillars / Reset）、`ReadingpavilionMark`、`ReadingpavilionStage`。
8. `readingpavilion/ReadingpavilionHost.kt`（251 行）：`dispatch(event): PavilionState`；可读字段同上。
9. `readingpavilion/ReadingpavilionStats.kt`（35 行）：事件总数、拒数、clamped / leaky / idempotent、成功数；快照 + Empty。

测试件：

10. `shelfcolumn/ShelfcolumnHostTest.kt`（163 行，14 条 `@Test`）。
11. `inkcrane/InkcraneHostTest.kt`（163 行，14 条 `@Test`）。
12. `readingpavilion/ReadingpavilionHostTest.kt`（174 行，15 条 `@Test`）。

物理行合计 1592；测试合计 43 条 `@Test`；无 `@Ignore`，无占位断言。

## 2. 契约（判据编号 ↔ 文件:行）

### 2.1 包 A shelfcolumn（书架立柱）

- 判据①（sectionMm 钳到 [30,200]，越界计 clamped）：`ShelfcolumnHost.kt:138-139`（越界判定 → `coerceIn(SECTION_MIN, SECTION_MAX)`）；常量 `SECTION_MIN = 30f` / `SECTION_MAX = 200f` 见 `29/32`。
- 判据②（tierHeightMm 钳到 [200,450]，越界计 clamped）：`ShelfcolumnHost.kt:180-181`（越界判定 → `coerceIn(TIER_MIN, TIER_MAX)`）；常量 `TIER_MIN = 200f` / `TIER_MAX = 450f` 见 `35/38`。
- 判据③（capacityKg = sectionMm × sectionMm / 1000 × (450 / max(tierHeightMm, 1))，钳到 [0,500]，保留 1 位小数）：`recomputeCapacity` `220-224`（截面项 `221` / 层高项 `222`，钳制 + 取整 `224`）；`round1` `228`；`SECTION_DIV = 1000f`、`TIER_BASE = 450f`、`CAPACITY_MIN = 0f`、`CAPACITY_MAX = 500f`、`ROUND_SCALE = 10f` 见 `41/44/50/53/59`。
- 判据④（capacityKg < 60 时 doubleColumn=true，计 doubleColumn）：双柱置位 `144/185`（`capacityKg < DOUBLE_THRESHOLD`）；计数与标记 `137-142/179-185`；阈值 `DOUBLE_THRESHOLD = 60f` 见 `56`。
- 判据⑤（同 section+tier 幂等计 idempotent）：SetSection `131`，SetTier `173`；同参重复提交早退记 `idempotentCount`、标记 `IDEMPOTENT`，不重算状态、不重复累加双柱 / 钳制计数。
- 判据⑥（Ready / Degraded(有 clamped/doubleColumn) / Empty(未设截面) / Failed）：`refreshStage` `230-237`；Empty 分支 `235`；Degraded 分支 `236`；降级置位 `137/140`。

### 2.2 包 B inkcrane（墨鹤）

- 判据①（neckAngleDeg 钳到 [0,90]，越界计 clamped）：`InkcraneHost.kt:137-138`（越界判定 → `coerceIn(NECK_MIN, NECK_MAX)`）；常量 `NECK_MIN = 0f` / `NECK_MAX = 90f` 见 `28/31`。
- 判据②（inkDensity 钳到 [0,1]，越界计 clamped）：`InkcraneHost.kt:179-180`（越界判定 → `coerceIn(DENSITY_MIN, DENSITY_MAX)`）；常量 `DENSITY_MIN = 0f` / `DENSITY_MAX = 1f` 见 `34/37`。
- 判据③（elegance = min(1, (1 - |neckAngleDeg - 50| / 50) × 0.6 + (1 - inkDensity) × 0.4)，钳到 [0,1]）：`recomputeElegance` `219-223`（颈角项 `220`，raw 折算 `222`，`min(ELEGANCE_MAX, …coerceIn(ELEGANCE_MIN, ELEGANCE_MAX))` `223`）；`NECK_IDEAL = 50f`、`NECK_BASE = 50f`、`NECK_WEIGHT = 0.6f`、`DENSITY_WEIGHT = 0.4f`、`ELEGANCE_MIN = 0f`、`ELEGANCE_MAX = 1f` 见 `40/43/46/49/52/55`。
- 判据④（elegance < 0.3 时 distorted=true，计 distorted）：走形置位 `143/184`（`elegance < DISTORT_THRESHOLD`）；计数与标记 `136-141/178-183`；阈值 `DISTORT_THRESHOLD = 0.3f` 见 `58`。
- 判据⑤（同 neck+density 幂等计 idempotent）：SetNeck `130`，SetDensity `172`；同参重复提交早退记 `idempotentCount`、标记 `IDEMPOTENT`。
- 判据⑥（Ready / Degraded(有 clamped/distorted) / Empty(未设颈角) / Failed）：`refreshStage` `226-233`；Empty 分支 `231`；Degraded 分支 `232`；降级置位 `136/139`。

### 2.3 包 C readingpavilion（阅读亭）

- 判据①（spanDp 钳到 [300,1200]，越界计 clamped）：`ReadingpavilionHost.kt:131-132`（越界判定 → `coerceIn(SPAN_MIN, SPAN_MAX)`）；常量 `SPAN_MIN = 300f` / `SPAN_MAX = 1200f` 见 `28/31`。
- 判据②（pillarCount 钳到 [1,12]，越界计 clamped）：`ReadingpavilionHost.kt:173-174`（越界判定 → `coerceIn(PILLAR_MIN, PILLAR_MAX)`）；常量 `PILLAR_MIN = 1` / `PILLAR_MAX = 12` 见 `34/37`。
- 判据③（coverRatio = min(1, pillarCount / max(spanDp / 100, 1))，钳到 [0,1]）：`recomputeRatio` `213-216`（分母 `214`，raw 折算 + `min(RATIO_MAX, …coerceIn(RATIO_MIN, RATIO_MAX))` `216`）；`SPAN_DIV = 100f`、`DENOM_FLOOR = 1f`、`RATIO_MIN = 0f`、`RATIO_MAX = 1f` 见 `40/43/46/49`。
- 判据④（coverRatio < 0.25 时 leaky=true，计 leaky）：漏风置位 `137/178`（`coverRatio < LEAK_THRESHOLD`）；计数与标记 `130-135/172-177`；阈值 `LEAK_THRESHOLD = 0.25f` 见 `52`。
- 判据⑤（同 span+pillars 幂等计 idempotent）：SetSpan `124`，SetPillars `166`；同参重复提交早退记 `idempotentCount`、标记 `IDEMPOTENT`。
- 判据⑥（Ready / Degraded(有 clamped/leaky) / Empty(未设跨度) / Failed）：`refreshStage` `219-226`；Empty 分支 `224`；Degraded 分支 `225`；降级置位 `130/133`。

## 3. 查重记录（五层）

### 3.1 目录层

命令：
```
find core/src app/src -type d \( -name shelfcolumn -o -name inkcrane -o -name readingpavilion \)
```
输出：
```
core/src/main/java/io/legado/app/core/host/inkcrane
core/src/main/java/io/legado/app/core/host/readingpavilion
core/src/main/java/io/legado/app/core/host/shelfcolumn
core/src/test/java/io/legado/app/core/host/inkcrane
core/src/test/java/io/legado/app/core/host/readingpavilion
core/src/test/java/io/legado/app/core/host/shelfcolumn
```
仅命中本单新建的三个 main 目录 + 三个 test 目录；开工前已实测三 main 目录不存在。

### 3.2 类名层

命令：
```
grep -rnE 'class (ShelfcolumnHost|ShelfcolumnStats|InkcraneHost|InkcraneStats|ReadingpavilionHost|ReadingpavilionStats)\b|(data )?class (ColumnSpec|ColumnState|CraneSpec|CraneState|PavilionSpec|PavilionState)\b|enum class (ShelfcolumnMark|ShelfcolumnStage|InkcraneMark|InkcraneStage|ReadingpavilionMark|ReadingpavilionStage)\b' core/src app/src | grep -vE '/(shelfcolumn|inkcrane|readingpavilion)/'
```
输出：
```
core/src/main/java/io/legado/app/core/text/layout/column/ColumnSpec.kt:19:data class ColumnSpec(
```
唯一命中是避让目录 `core/text/layout/column` 既有的 `ColumnSpec`，属另一包；本三包之外无本单新建的 Host / Stats / State / Mark / Stage / Crane / Pavilion 同名声明。

### 3.3 符号层

命令（逐个新公开符号，core/src + app/src，排除本单三包目录）：
```
grep -rnE '\b(ColumnSpec|ColumnState|CraneSpec|CraneState|PavilionSpec|PavilionState|ShelfcolumnEvent|ShelfcolumnMark|ShelfcolumnStage|ShelfcolumnHost|ShelfcolumnStats|InkcraneEvent|InkcraneMark|InkcraneStage|InkcraneHost|InkcraneStats|ReadingpavilionEvent|ReadingpavilionMark|ReadingpavilionStage|ReadingpavilionHost|ReadingpavilionStats)\b' core/src app/src | grep -vE '/(shelfcolumn|inkcrane|readingpavilion)/'
```
输出：除 §3.2 同一避让目录内 `ColumnSpec` 的定义、引用与 KDoc 提及外，无其他命中；`Shelfcolumn* / Inkcrane* / Readingpavilion* / Crane* / Pavilion*` 短名在三包之外无代码符号命中。

### 3.4 已入库层（HEAD）

命令：
```
git ls-tree -r --name-only HEAD | grep -E 'shelfcolumn|inkcrane|readingpavilion'
```
输出：空（0 行，grep 退出码 1）；本单 12 个文件在 HEAD 中不存在。

### 3.5 远支层（origin/green）

命令：
```
git ls-tree -r --name-only origin/green | grep -E 'shelfcolumn|inkcrane|readingpavilion'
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
过程备注：整批后台长时限一次跑完，rc=0，未超时、未谎报 PASS。Host / Test 文件头已加显式同包 import；枚举条目各占一行；`when` 分支体两条语句均包 `{ }`；未 import 不存在的顶层函数；非有限判定用 `x.isNaN() || x.isInfinite()`；无 `minByOrNull` / `maxByOrNull`；Stats 全部为 data class，未手写 `copy/equals/hashCode/toString`；无 Int×Long、Int/Float 混算（包 C 折算处立柱数显式 `toFloat()`，其余常量与操作数均为 Float）；命名参数与 data class 字段逐字一致；`data object` 事件在测试中写作 `XxxEvent.Reset`，不带括号；伴生对象只放 `val Empty`，无嵌套 Builder。

### 4.2 core 纯净度（六个目录分包各跑一次）

命令：
```
python3 data_scripts/check-core-purity.py core/src/main/java/io/legado/app/core/host/shelfcolumn
python3 data_scripts/check-core-purity.py core/src/main/java/io/legado/app/core/host/inkcrane
python3 data_scripts/check-core-purity.py core/src/main/java/io/legado/app/core/host/readingpavilion
python3 data_scripts/check-core-purity.py core/src/test/java/io/legado/app/core/host/shelfcolumn
python3 data_scripts/check-core-purity.py core/src/test/java/io/legado/app/core/host/inkcrane
python3 data_scripts/check-core-purity.py core/src/test/java/io/legado/app/core/host/readingpavilion
```
末行原文（main 三包 + test 三包）：
```
✓ core 纯净：3 个 .kt 无平台/androidx 与 ui 反向依赖
✓ core 纯净：3 个 .kt 无平台/androidx 与 ui 反向依赖
✓ core 纯净：3 个 .kt 无平台/androidx 与 ui 反向依赖
✓ core 纯净：1 个 .kt 无平台/androidx 与 ui 反向依赖
✓ core 纯净：1 个 .kt 无平台/androidx 与 ui 反向依赖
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
12 件全部 IN-BAND：Model 有效行 29、Stats 有效行 21、Host 有效行 173-178、Test 有效行 141-151；物理行均远低于 600 行单文件上限（最大 262 行）。

## 5. 三节自检

### 5.1 二阶三阶影响

- 直接效果：三包各自产出不可变状态快照（`ColumnState` / `CraneState` / `PavilionState`）与事件封闭集合，Host 是纯迁移器；视觉 / 壳层只消费快照、把动作翻译成事件，不能就地改状态。
- 谁将来消费：书架立柱排版接包 A（承重与双柱提示），画中鹤墨法渲染接包 B（优雅度与走形提示），亭式读书位布局接包 C（遮蔽率与漏风提示）；`Stats.snapshot(): Map<String, Int>` 供后续接线观测打点。
- 二阶后果：三包物理隔离、互不 import，单包改坏不会经引用链把另外两包带红；不可变快照让接线侧无需担心并发改状态。三阶后果：`Mark / Stage / Stats` 三件套在三包同构，后续第四个宿主状态机可照此模板，但按既有 siblingFree 口径不预先抽公共基类；三包公开简单名与仓内其他宿主包无同包同名冲突（见 §3.2/§3.3），接线时仍应按全限定名引用。
- 回收面：三包截面 / 层高、颈角 / 墨浓、跨度 / 立柱数参数都在 Host 内内存持有，不落盘；后续若要跨会话保留，应另起持久化件，不要在本 Host 内引入 IO。包 A 的 [30,200] 截面、[200,450] 层高、1000 折算分母、450 层高基准、[0,500] 承重档、60kg 双柱阈值、1 位小数口径，包 B 的 [0,90] 颈角、[0,1] 墨浓、50 度理想角、0.6/0.4 权重、0.3 走形阈值，包 C 的 [300,1200] 跨度、[1,12] 立柱数、100 跨度分母、0.25 漏风阈值，都是 companion 常量，接线侧不应在外部复刻一份数值口径。

### 5.2 反例与边界

1. 空数据：包 A 未设截面落 Empty，先到的 `SetTier` 进入空态不崩；包 B 未设颈角落 Empty，先到的 `SetDensity` 进入空态；包 C 未设跨度落 Empty，先到的 `SetPillars` 进入空态；三包都不留空白态、不抛异常。
2. 越界与非法入参：包 A 截面双向钳到 [30,200]、层高双向钳到 [200,450]；包 B 颈角双向钳到 [0,90]、墨浓双向钳到 [0,1]；包 C 跨度双向钳到 [300,1200]、立柱数双向钳到 [1,12]；NaN / Infinite 输入拒入落 Failed，其后事件一律 REJECTED。`Stage.Failed` 枚举保留，由非有限浮点输入触发。
3. 重复与一次性：三包同参重复提交记幂等并早退，状态不变；钳制 / 双柱 / 走形 / 漏风类计数只在成功路径记一次，不在每次 publish 重复累加；降级标记 `degraded` 一次性置位，只有 `Reset` 或重建 Host 才清。
4. 阈值边界：包 A 承重恰为 60.0kg 不判双柱（严格小于）；包 B 优雅度恰为 0.3 不走形（严格小于）；包 C 遮蔽率恰为 0.25 不漏风（严格小于）。测试分别覆盖边界两侧。
5. 除零与负量迂回：包 A 层高折算分母取 `max(tier, 1)`，包 C 跨度折算分母取 `max(span/100, 1)`，钳后输入域下分母不可能为 0；三包折算结果为负时由 `coerceIn(0, 上限)` 钳 0。包 A 承重先钳 [0,500] 再保留 1 位小数，四舍五入不会把值顶出档外。
6. 能力回落：包 A 承重按截面与层高一维折算，不承担材料强度、柱距与侧向荷载；包 B 优雅度按颈角与墨浓一维折算，不承担鹤身比例、羽翼姿态与绢料底色；包 C 遮蔽率按跨度与立柱数一维折算，不承担风向角、亭口朝向与檐口挑出长度。

### 5.3 认知成本

- 本单延续既有 HostState/HostAction 口径，每包再加 `Mark`（事件处置标记）、`Stage`（宿主显式状态）、`Stats`（只读累计）三件套；三包枚举各自独立声明，前缀区分。
- 命名澄清：`Stats` 各包只取自己的统计子集——包 A 无 distorted / leaky 键位，包 B 无 doubleColumn / leaky 键位，包 C 无 doubleColumn / distorted 键位；缺省键位恒为 0 不是漏实现，接线读 Stats 时勿误读为「应有非零值」。
- 概念数量可控：每包一个 Host 迁移器、一份 Model 数据契约、一份 Stats，上手只需理解「事件进、快照出」一条主线。各包 `degraded` 是一次性置位的降级标记，复位只走 Reset 或重建 Host，不在常规事件里清零。
- 同名提示：本批 `CraneSpec / CraneState / PavilionSpec / PavilionState` 短名已核仓内无跨包同名；`ColumnSpec` 与避让目录 `core/text/layout/column` 既有同名件分属不同包（见 §3.2），后续新增成员时不要在三包之间复制粘贴符号名，跨包引用务必核对全限定名。

## 6. 未验证项

- 编译：未验证，待云端 CI（green-next）。本地未跑 `gradlew` / `gradle` / `javac` / `kotlinc`，未污染工作区与缓存。
- 单测运行：43 条 `@Test` 未在本地执行通过，待云端 CI 跑全量单测后确认；本报告不采信自评，验收代理将独立重算每条判据。
- 壳层接线：三包公开状态机暂无生产调用方，待后续接线单。
- 未执行任何 git 写操作：未 add / commit / push / restore。

## 7. 交接

- 待壳层接线：`ShelfcolumnHost` / `InkcraneHost` / `ReadingpavilionHost` 及各自 State/Stats 公开符号暂无外部引用，建议接线单点名为书架立柱承重域、画中鹤体态优雅域、亭式读书位遮蔽域；接线单应给 `check-orphan-entries.py` 补 `--roots core/src/main/java/io/legado/app/core/host` 复扫，避免重蹈「写完没人调」三绿事故。
- 观察项（非本单缺陷）：`check-orphan-entries.py` 默认根不含 `core/host` 新子目录，新层写码期间孤儿闸对本层天然失明，建议主控在闸配置里补 host 根目录。
- 跨模块问题记录：包 A 的截面与层高、包 B 的颈角与墨浓、包 C 的跨度与立柱数均由壳层注入，Host 不自取布局；钳制与阈值口径都在本包内收口，壳层不要再另立一套承重 / 优雅度 / 遮蔽率算法。
- 同名提示：本批短名已核三包之外无代码符号命中；后续若在同文件同时引用两包类型，必须用全限定名或显式 import 消歧。

## 8. 新发现问题

- 包 A 承重 1 位小数采用 `kotlin.math.round` 半入口径（已处置）：折算后先钳 [0,500] 再 `round(×10)/10`，钳制档不被四舍五入顶破；54.15 一类半值进到 54.2，是否需要银行家舍入待主控裁。
- `ColumnSpec` 短名与避让目录 `core/text/layout/column/ColumnSpec` 同名（已处置）：本包 Host 显式 import 本包 FQN，同包声明优先解析，未跨包引用；后续若同文件并引两包类型须 FQN 消歧，接线单留意。
- 孤儿闸对 core/host 新层天然失明（已入队）：默认口径 19 声明 0 外部引用；补 `--roots` 复扫本单 18 声明全为待接线孤儿；接线单复扫时需显式补 host 根目录。
- 语法预检整批驱动耗时偏长（已入队）：本单后台长时限一次跑完 rc=0，未超时；后续批次建议直接后台长时限驱动，不要按 100s 口径估时。
- 包 C 立柱数为 Int，折算处显式 `toFloat()`（已处置）：避免 Int/Float 混算产生隐式类型转换；后续若给立柱数加权重系数，沿用显式 Float 转换口径。

## 9. 回执

域: core/host/{shelfcolumn,inkcrane,readingpavilion}
未验证: 编译+单测，待 green-next
state: 待验
RECEIPT: W455 | 新建 12 | 测试 43 条 | 判废 0 | 对照组 0
