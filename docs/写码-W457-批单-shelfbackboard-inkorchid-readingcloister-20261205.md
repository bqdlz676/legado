# 写码-W457-批单-shelfbackboard-inkorchid-readingcloister-20261205

## 1. 范围

`core/src/main/java/io/legado/app/core/host/` 下新建三包纯 JVM 状态机：`shelfbackboard`（书架背板：背板厚与柜体宽折算刚度指数、是否需中撑）、`inkorchid`（墨兰：叶宽与墨润折算飘逸度、是否板滞）、`readingcloister`（阅读回廊：廊宽与柱距折算静谧度、是否嘈杂）；每包 Model / Host / Stats 三件生产件 + 一件 Test，共 12 个文件。

- 依赖面：仅 Kotlin 标准库 + kotlin.math（三包 Host 各用 `min`）+ org.junit；未 import android / androidx / java.io / java.nio，未取系统时钟，三包互不 import，也未 import core/host 其他子包。
- 避让：未触碰 core/host 其他子目录、core/text/layout、core/bubble、core/chronicle、core/a2、app/src/main/java/io/legado/app/help/{artifact,bubble}、.gitignore、app/src/main/assets、core/render/ForceLayout.kt、既有 docs。
- 未本地编译（未跑 gradlew / gradle / javac / kotlinc），未做任何 git 写操作（未 add / commit / push / restore）。

### 1.1 件清单与物理行数

生产件：

1. `shelfbackboard/ShelfbackboardModel.kt`（74 行）：`BackboardSpec(thicknessMm, cabinetWidthMm)`、`BackboardState(spec, rigidity, needsMidBrace)`、`ShelfbackboardEvent`（SetThickness / SetWidth / Reset）、`ShelfbackboardMark`、`ShelfbackboardStage`。
2. `shelfbackboard/ShelfbackboardHost.kt`（243 行）：`dispatch(event): BackboardState`；可读字段 `state / stage / reason / lastMark / stats`。
3. `shelfbackboard/ShelfbackboardStats.kt`（38 行）：事件总数、拒数、非法数、clamped / midBrace / idempotent、成功数；`snapshot(): Map<String, Int>`；`companion object { val Empty }`。
4. `inkorchid/InkorchidModel.kt`（74 行）：`OrchidSpec(leafWidthMm, inkMoisture)`、`OrchidState(spec, grace, stiff)`、`InkorchidEvent`（SetLeaf / SetMoisture / Reset）、`InkorchidMark`、`InkorchidStage`。
5. `inkorchid/InkorchidHost.kt`（245 行）：`dispatch(event): OrchidState`；可读字段同上。
6. `inkorchid/InkorchidStats.kt`（38 行）：事件总数、拒数、非法数、clamped / stiff / idempotent、成功数；快照 + Empty。
7. `readingcloister/ReadingcloisterModel.kt`（74 行）：`CloisterSpec(corridorWidthDp, pillarGapDp)`、`CloisterState(spec, quietness, noisy)`、`ReadingcloisterEvent`（SetWidth / SetGap / Reset）、`ReadingcloisterMark`、`ReadingcloisterStage`。
8. `readingcloister/ReadingcloisterHost.kt`（243 行）：`dispatch(event): CloisterState`；可读字段同上。
9. `readingcloister/ReadingcloisterStats.kt`（38 行）：事件总数、拒数、非法数、clamped / noisy / idempotent、成功数；快照 + Empty。

测试件：

10. `shelfbackboard/ShelfbackboardHostTest.kt`（159 行，14 条 `@Test`）。
11. `inkorchid/InkorchidHostTest.kt`（159 行，14 条 `@Test`）。
12. `readingcloister/ReadingcloisterHostTest.kt`（159 行，14 条 `@Test`）。

物理行合计 1544；测试合计 42 条 `@Test`；无 `@Ignore`，无占位断言；单文件最大 245 行，均低于 600 行上限。

## 2. 契约（判据编号 ↔ 文件:行）

### 2.1 包 A shelfbackboard（书架背板）

- 判据①（thicknessMm 钳到 [3,25]，越界计 clamped）：`ShelfbackboardHost.kt:122-123`（越界判定 → `coerceIn(THICK_MIN, THICK_MAX)`）；常量 `THICK_MIN = 3f` / `THICK_MAX = 25f` 见 `28/31`。
- 判据②（cabinetWidthMm 钳到 [300,2400]，越界计 clamped）：`ShelfbackboardHost.kt:161-162`（越界判定 → `coerceIn(WIDTH_MIN, WIDTH_MAX)`）；常量 `WIDTH_MIN = 300f` / `WIDTH_MAX = 2400f` 见 `34/37`。
- 判据③（rigidity = min(1, 厚/25 × 0.7 + (1 - 宽/2400) × 0.3)，钳到 [0,1]）：`recompute` `191-194`（折算 thickPart `192` / widthPart `193`，`min(RIGIDITY_MAX, …coerceIn(RIGIDITY_MIN, RIGIDITY_MAX))` `194`）；`THICK_FULL = 25f`、`WIDTH_FULL = 2400f`、`THICK_WEIGHT = 0.7f`、`WIDTH_WEIGHT = 0.3f` 见 `40/43/46/49`，`RIGIDITY_MIN/MAX` 见 `52/55`。
- 判据④（rigidity < 0.4 时 needsMidBrace=true，计 midBrace）：中撑置位 `195`（`rigidity < MID_BRACE_THRESHOLD`）；计数与标记 `139-140/177-178`；阈值 `MID_BRACE_THRESHOLD = 0.4f` 见 `58`。
- 判据⑤（同 thickness+width 幂等计 idempotent）：SetThickness `125-128`，SetWidth `164-167`；同参重复提交早退记 `idempotentCount`、标记 `IDEMPOTENT`，不重算状态、不重复累加中撑 / 钳制计数。
- 判据⑥（Ready / Degraded(有 clamped/midBrace) / Empty(未设板厚) / Failed）：`refreshStage` `214-219`；Empty 分支 `216`；Degraded 分支 `217`；降级置位 `135/139`。

### 2.2 包 B inkorchid（墨兰）

- 判据①（leafWidthMm 钳到 [2,20]，越界计 clamped）：`InkorchidHost.kt:122-123`（越界判定 → `coerceIn(LEAF_MIN, LEAF_MAX)`）；常量 `LEAF_MIN = 2f` / `LEAF_MAX = 20f` 见 `28/31`。
- 判据②（inkMoisture 钳到 [0,1]，越界计 clamped）：`InkorchidHost.kt:161-162`（越界判定 → `coerceIn(MOIST_MIN, MOIST_MAX)`）；常量 `MOIST_MIN = 0f` / `MOIST_MAX = 1f` 见 `34/37`。
- 判据③（grace = min(1, (1 - |叶宽-8|/12) × 0.5 + 墨润 × 0.5)，钳到 [0,1]）：`recompute` `191-197`（diff `192`、手写判负取绝对差 gap `193`、leafPart `194`、raw `195`，`min(GRACE_MAX, …coerceIn(GRACE_MIN, GRACE_MAX))` `196`）；`LEAF_IDEAL = 8f`、`LEAF_SPAN = 12f`、`LEAF_WEIGHT = 0.5f`、`MOIST_WEIGHT = 0.5f` 见 `40/43/46/49`，`GRACE_MIN/MAX` 见 `52/55`。
- 判据④（grace < 0.3 时 stiff=true，计 stiff）：板滞置位 `197`（`grace < STIFF_THRESHOLD`）；计数与标记 `139-140/177-178`；阈值 `STIFF_THRESHOLD = 0.3f` 见 `58`。
- 判据⑤（同 leaf+moisture 幂等计 idempotent）：SetLeaf `125-128`，SetMoisture `164-167`；同参重复提交早退记 `idempotentCount`、标记 `IDEMPOTENT`。
- 判据⑥（Ready / Degraded(有 clamped/stiff) / Empty(未设叶宽) / Failed）：`refreshStage` `216-221`；Empty 分支 `218`；Degraded 分支 `219`；降级置位 `135/139`。

### 2.3 包 C readingcloister（阅读回廊）

- 判据①（corridorWidthDp 钳到 [600,2400]，越界计 clamped）：`ReadingcloisterHost.kt:122-123`（越界判定 → `coerceIn(WIDTH_MIN, WIDTH_MAX)`）；常量 `WIDTH_MIN = 600f` / `WIDTH_MAX = 2400f` 见 `28/31`。
- 判据②（pillarGapDp 钳到 [200,1200]，越界计 clamped）：`ReadingcloisterHost.kt:161-162`（越界判定 → `coerceIn(GAP_MIN, GAP_MAX)`）；常量 `GAP_MIN = 200f` / `GAP_MAX = 1200f` 见 `34/37`。
- 判据③（quietness = min(1, (1 - 柱距/1200) × 0.6 + 廊宽/2400 × 0.4)，钳到 [0,1]）：`recompute` `191-194`（折算 gapPart `192` / widthPart `193`，`min(QUIET_MAX, …coerceIn(QUIET_MIN, QUIET_MAX))` `194`）；`WIDTH_FULL = 2400f`、`GAP_FULL = 1200f`、`GAP_WEIGHT = 0.6f`、`WIDTH_WEIGHT = 0.4f` 见 `40/43/46/49`，`QUIET_MIN/MAX` 见 `52/55`。
- 判据④（quietness < 0.35 时 noisy=true，计 noisy）：嘈杂置位 `195`（`quietness < NOISY_THRESHOLD`）；计数与标记 `139-140/177-178`；阈值 `NOISY_THRESHOLD = 0.35f` 见 `58`。
- 判据⑤（同 width+gap 幂等计 idempotent）：SetWidth `125-128`，SetGap `164-167`；同参重复提交早退记 `idempotentCount`、标记 `IDEMPOTENT`。
- 判据⑥（Ready / Degraded(有 clamped/noisy) / Empty(未设廊宽) / Failed）：`refreshStage` `214-219`；Empty 分支 `216`；Degraded 分支 `217`；降级置位 `135/139`。

## 3. 查重记录（五层）

### 3.1 目录层

命令：
```
find core/src app/src -type d \( -name shelfbackboard -o -name inkorchid -o -name readingcloister \)
```
输出：
```
core/src/main/java/io/legado/app/core/host/inkorchid
core/src/main/java/io/legado/app/core/host/readingcloister
core/src/main/java/io/legado/app/core/host/shelfbackboard
core/src/test/java/io/legado/app/core/host/inkorchid
core/src/test/java/io/legado/app/core/host/readingcloister
core/src/test/java/io/legado/app/core/host/shelfbackboard
```
仅命中本单新建的三个 main 目录 + 三个 test 目录；开工前已实测三 main 目录不存在。

### 3.2 类名层

命令：
```
grep -rnE 'class (ShelfbackboardHost|ShelfbackboardStats|InkorchidHost|InkorchidStats|ReadingcloisterHost|ReadingcloisterStats)\b|(data )?class (BackboardSpec|BackboardState|OrchidSpec|OrchidState|CloisterSpec|CloisterState)\b|enum class (ShelfbackboardMark|ShelfbackboardStage|InkorchidMark|InkorchidStage|ReadingcloisterMark|ReadingcloisterStage)\b' core/src app/src | grep -vE '/(shelfbackboard|inkorchid|readingcloister)/'
```
输出：空（grep 退出码 1）；本单三包之外无同名 class / enum 声明。

### 3.3 符号层

命令（逐个新公开符号，core/src + app/src，排除本单三包目录）：
```
grep -rnE '\b(BackboardSpec|BackboardState|OrchidSpec|OrchidState|CloisterSpec|CloisterState|ShelfbackboardEvent|ShelfbackboardMark|ShelfbackboardStage|ShelfbackboardHost|ShelfbackboardStats|InkorchidEvent|InkorchidMark|InkorchidStage|InkorchidHost|InkorchidStats|ReadingcloisterEvent|ReadingcloisterMark|ReadingcloisterStage|ReadingcloisterHost|ReadingcloisterStats)\b' core/src app/src | grep -vE '/(shelfbackboard|inkorchid|readingcloister)/'
```
输出：空（grep 退出码 1）；三包 `*Event / *Mark / *Stage / *Host / *Stats` 与 `Backboard / Orchid / Cloister` 短名在三包之外无代码符号命中。

### 3.4 已入库层（HEAD）

命令：
```
git ls-tree -r --name-only HEAD | grep -E 'shelfbackboard|inkorchid|readingcloister'
```
输出：空（0 行，grep 退出码 1）；本单 12 个文件在 HEAD 中不存在。

### 3.5 远支层（origin/green）

命令：
```
git ls-tree -r --name-only origin/green | grep -E 'shelfbackboard|inkorchid|readingcloister'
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
过程备注：本批一次后台长时限驱动跑完，rc=0，未触发 280s 超时（rc=124），未谎报 PASS。Host / Test 文件头已加显式同包 import；枚举条目各占一行；`when` 分支体两条语句均包 `{ }`；未 import 不存在的顶层函数；非有限判定用 `x.isNaN() || x.isInfinite()`；无 `minByOrNull` / `maxByOrNull`；Stats 全部为 data class，未手写 `copy/equals/hashCode/toString`；无 Int×Long、Int/Float 混算（折算处常量与操作数均为 Float）；命名参数与 data class 字段逐字一致；`data object` 事件在测试中写作 `XxxEvent.Reset`，不带括号；伴生对象只放 `val Empty`，无嵌套类。

### 4.2 core 纯净度（六个目录分包各跑一次）

命令：
```
python3 data_scripts/check-core-purity.py core/src/main/java/io/legado/app/core/host/shelfbackboard
python3 data_scripts/check-core-purity.py core/src/main/java/io/legado/app/core/host/inkorchid
python3 data_scripts/check-core-purity.py core/src/main/java/io/legado/app/core/host/readingcloister
python3 data_scripts/check-core-purity.py core/src/test/java/io/legado/app/core/host/shelfbackboard
python3 data_scripts/check-core-purity.py core/src/test/java/io/legado/app/core/host/inkorchid
python3 data_scripts/check-core-purity.py core/src/test/java/io/legado/app/core/host/readingcloister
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
12 件全部 IN-BAND：Model 有效行 29、Stats 有效行 23、Host 有效行 167-169、Test 有效行 140；物理行均远低于 600 行单文件上限（最大 245 行）。

## 5. 三节自检

### 5.1 二阶三阶影响

- 直接效果：三包各自产出不可变状态快照（`BackboardState` / `OrchidState` / `CloisterState`）与事件封闭集合，Host 是纯迁移器；视觉 / 壳层只消费快照、把动作翻译成事件，不能就地改状态。
- 谁将来消费：书架背板排版接包 A（刚度指数与中撑提示），墨兰画法渲染接包 B（飘逸度与板滞提示），回廊读书位布局接包 C（静谧度与嘈杂提示）；`Stats.snapshot(): Map<String, Int>` 供后续接线观测打点。
- 二阶后果：三包物理隔离、互不 import，单包改坏不会经引用链把另外两包带红；不可变快照让接线侧无需担心并发改状态。三阶后果：`Mark / Stage / Stats` 三件套在三包同构，后续第四个宿主状态机可照此模板，但按既有 siblingFree 口径不预先抽公共基类；三包公开简单名与仓内其他宿主包无同包同名冲突（见 §3.2/§3.3），接线时仍应按全限定名引用。
- 回收面：三包板厚 / 柜宽、叶宽 / 墨润、廊宽 / 柱距参数都在 Host 内内存持有，不落盘；后续若要跨会话保留，应另起持久化件，不要在本 Host 内引入 IO。包 A 的 [3,25] 板厚、[300,2400] 柜宽、25/2400 满档基准、0.7/0.3 权重、0.4 中撑阈值，包 B 的 [2,20] 叶宽、[0,1] 墨润、理想叶宽 8 与跨度 12、0.5/0.5 权重、0.3 板滞阈值，包 C 的 [600,2400] 廊宽、[200,1200] 柱距、2400/1200 满档基准、0.6/0.4 权重、0.35 嘈杂阈值，都是 companion 常量，接线侧不应在外部复刻一份数值口径。

### 5.2 反例与边界

1. 空数据：包 A 未设板厚落 Empty，先到的 `SetWidth` 进入空态不崩；包 B 未设叶宽落 Empty，先到的 `SetMoisture` 进入空态；包 C 未设廊宽落 Empty，先到的 `SetGap` 进入空态；三包都不留空白态、不抛异常。
2. 越界与非法入参：包 A 板厚双向钳到 [3,25]、柜宽双向钳到 [300,2400]；包 B 叶宽双向钳到 [2,20]、墨润双向钳到 [0,1]；包 C 廊宽双向钳到 [600,2400]、柱距双向钳到 [200,1200]；NaN / Infinite 输入拒入落 Failed，其后事件一律 REJECTED。`Stage.Failed` 枚举保留，由非有限浮点输入触发。
3. 重复与一次性：三包同参重复提交记幂等并早退，状态不变；钳制 / 中撑 / 板滞 / 嘈杂类计数只在成功路径记一次，不在每次 publish 重复累加；降级标记 `degraded` 一次性置位，只有 `Reset` 或重建 Host 才清。
4. 阈值边界：包 A 刚度指数恰为 0.4 不需中撑（严格小于）；包 B 飘逸度恰为 0.3 不板滞（严格小于）；包 C 静谧度恰为 0.35 不嘈杂（严格小于）。测试分别覆盖边界两侧。
5. 除零与负量迂回：三包折算分母均为 companion 常量（25 / 2400 / 12 / 1200），不可能为 0；折算结果为负时由 `coerceIn(0, 1)` 钳 0，即便未来放开输入域也不会产出负值。包 B 绝对差用手写判负取反，未引额外数学依赖。
6. 能力回落：包 A 刚度按板厚与柜宽一维线性折算，不承担背板材质、拼接方式与墙面固定；包 B 飘逸度按叶宽与墨润一维线性折算，不承担笔势走向、绢料厚薄与叠墨层次；包 C 静谧度按廊宽与柱距一维折算，不承担人流密度、环境噪声与廊口朝向。

### 5.3 认知成本

- 本单延续既有 HostState/HostAction 口径，每包再加 `Mark`（事件处置标记）、`Stage`（宿主显式状态）、`Stats`（只读累计）三件套；三包枚举各自独立声明，前缀区分。
- 命名澄清：`Stats` 各包只取自己的统计子集——包 A 无 stiff / noisy 键位，包 B 无 midBrace / noisy 键位，包 C 无 midBrace / stiff 键位；缺省键位恒为 0 不是漏实现，接线读 Stats 时勿误读为「应有非零值」。
- 概念数量可控：每包一个 Host 迁移器、一份 Model 数据契约、一份 Stats，上手只需理解「事件进、快照出」一条主线。各包 `degraded` 是一次性置位的降级标记，复位只走 Reset 或重建 Host，不在常规事件里清零。
- 同名提示：本批 `BackboardSpec / OrchidSpec / CloisterSpec` 短名已核仓内无跨包同名（§3.3）；后续新增成员时不要在三包之间复制粘贴符号名，跨包引用务必核对全限定名。

## 6. 未验证项

- 编译：未验证，待云端 CI（green-next）。本地未跑 `gradlew` / `gradle` / `javac` / `kotlinc`，未污染工作区与缓存。
- 单测运行：42 条 `@Test` 未在本地执行通过，待云端 CI 跑全量单测后确认；本报告不采信自评，验收代理将独立重算每条判据。
- 壳层接线：三包公开状态机暂无生产调用方，待后续接线单。
- 未执行任何 git 写操作：未 add / commit / push / restore。

## 7. 交接

- 待壳层接线：`ShelfbackboardHost` / `InkorchidHost` / `ReadingcloisterHost` 及各自 State/Stats 公开符号暂无外部引用，建议接线单点名为书架背板刚度域、墨兰飘逸域、回廊静谧域；接线单应给 `check-orphan-entries.py` 补 `--roots core/src/main/java/io/legado/app/core/host` 复扫，避免重蹈「写完没人调」三绿事故。
- 观察项（非本单缺陷）：`check-orphan-entries.py` 默认根不含 `core/host` 新子目录，新层写码期间孤儿闸对本层天然失明，建议主控在闸配置里补 host 根目录。
- 跨模块问题记录：包 A 的板厚与柜宽、包 B 的叶宽与墨润、包 C 的廊宽与柱距均由壳层注入，Host 不自取布局；钳制与阈值口径都在本包内收口，壳层不要再另立一套刚度 / 飘逸度 / 静谧度算法。
- 同名提示：本批短名已核三包之外无代码符号命中；后续若在同文件同时引用两包类型，必须用全限定名或显式 import 消歧。

## 8. 新发现问题

- 包 A 刚度指数「min(1,…)」上限在公开钳制域内不可达（已处置）：板厚 ≤25、柜宽 ≥300 时 raw 最大为 0.9625，不可能触顶 1；`min(1, …)` 上限与 `coerceIn(0, …)` 下限作为防御层保留，判据③字面口径未删减，测试锁上界 0.9625。是否需要放宽输入域以触达满档，待主控裁。
- 孤儿闸对 core/host 新层天然失明（已入队）：`check-orphan-entries.py` 默认根为 astro/host/render 旧路径，本单三包 18 个公开符号在默认口径下不被扫描；接线单复扫时需显式补 `--roots core/src/main/java/io/legado/app/core/host`。
- 三包 Stats 键位互不相同（已处置）：midBraceCount / stiffCount / noisyCount 分属三包，接线观测打点时须按包取键，缺省键为 0；本单未抽公共 Stats 基类，避免过度抽象。
- 包 B 绝对差未引 kotlin.math.abs（已处置）：recompute 内用 `if (diff < 0f) -diff else diff` 手写判负取反，保持三包仅依赖 stdlib + kotlin.math.min 的窄口径；后续若引入第二处绝对值，再评估是否抽私有扩展。
- 语法预检本批未复现超时（已处置）：上一批整批驱动曾 rc=124，本批后台长时限一次跑完 rc=0；后续批次仍建议直接后台长时限驱动，不按 100s 口径估时。

## 9. 回执

域: core/host/{shelfbackboard,inkorchid,readingcloister}
未验证: 编译+单测，待 green-next
state: 待验
RECEIPT: W457 | 新建 12 | 测试 42 条 | 判废 0 | 对照组 0
