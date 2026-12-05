# 写码-W445-批单-shelfmeasure-inkthatch-readingbarrow-20261205

## 1. 范围

`core/src/main/java/io/legado/app/core/host/` 下新建三包纯 JVM 状态机：`shelfmeasure`（书架侧板刻度量尺）、`inkthatch`（屋檐墨瓦排布）、`readingbarrow`（推书阅读书车）；每包 Model / Host / Stats 三件生产件 + 一件 Test，共 12 个文件。

- 依赖面：仅 Kotlin 标准库 + kotlin.math（包 A 用 `max`，包 B / 包 C 用 `min`）+ org.junit；未 import android / androidx / java.io / java.nio，未取系统时钟，三包互不 import，也未 import core/host 其他子包。
- 避让：未触碰 core/host 其他子目录、core/text/layout、core/bubble、core/chronicle、core/a2、app/src/main/java/io/legado/app/help/{artifact,bubble}、.gitignore、app/src/main/assets、core/render/ForceLayout.kt、既有 docs。
- 未本地编译（未跑 gradlew / gradle / javac / kotlinc），未做任何 git 写操作（未 add / commit / push / restore）。

### 1.1 件清单与物理行数

生产件：

1. `shelfmeasure/ShelfmeasureModel.kt`（72 行）：`MeasureSpec(tierHeightDp, bookCount)`、`MeasureState(spec, tickStep, crowded)`、`ShelfmeasureEvent`（SetTier / DataReady / Reset）、`ShelfmeasureMark`、`ShelfmeasureStage`。
2. `shelfmeasure/ShelfmeasureHost.kt`（235 行）：`dispatch(event): MeasureState`；可读字段 `state / stage / reason / lastMark / stats`。
3. `shelfmeasure/ShelfmeasureStats.kt`（35 行）：事件总数、拒数、clamped / crowded / idempotent、成功数；`snapshot(): Map<String, Int>`；`companion object { val Empty }`。
4. `inkthatch/InkthatchModel.kt`（72 行）：`ThatchSpec(eaveWidthDp, tileCount)`、`ThatchState(spec, coverage, leaking)`、`InkthatchEvent`（SetWidth / DataReady / Reset）、`InkthatchMark`、`InkthatchStage`。
5. `inkthatch/InkthatchHost.kt`（237 行）：`dispatch(event): ThatchState`；可读字段同上。
6. `inkthatch/InkthatchStats.kt`（35 行）：事件总数、拒数、clamped / leaking / idempotent、成功数；快照 + Empty。
7. `readingbarrow/ReadingbarrowModel.kt`（72 行）：`BarrowSpec(loadCount, wheelMm)`、`BarrowState(spec, resistance, needsWheel)`、`ReadingbarrowEvent`（DataReady / SetWheel / Reset）、`ReadingbarrowMark`、`ReadingbarrowStage`。
8. `readingbarrow/ReadingbarrowHost.kt`（255 行）：`dispatch(event): BarrowState`；可读字段同上。
9. `readingbarrow/ReadingbarrowStats.kt`（35 行）：事件总数、拒数、clamped / needsWheel / idempotent、成功数；快照 + Empty。

测试件：

10. `shelfmeasure/ShelfmeasureHostTest.kt`（152 行，13 条 `@Test`）。
11. `inkthatch/InkthatchHostTest.kt`（160 行，14 条 `@Test`）。
12. `readingbarrow/ReadingbarrowHostTest.kt`（158 行，14 条 `@Test`）。

物理行合计 1518；测试合计 41 条 `@Test`；无 `@Ignore`，无占位断言。

## 2. 契约（判据编号 ↔ 文件:行）

### 2.1 包 A shelfmeasure（侧板刻度量尺）

- 判据①（tierHeightDp 钳到 [60, 400]，越界计 clamped）：`ShelfmeasureHost.kt:115-116`（越界判定 → `coerceIn(TIER_MIN, TIER_MAX)`）；常量 `TIER_MIN = 60f` / `TIER_MAX = 400f` 见 `27/30`。
- 判据②（bookCount < 0 钳到 0，越界计 clamped）：`ShelfmeasureHost.kt:157-159`（`clamped = n < 0` → `coerceAtLeast(0)`）。
- 判据③（tickStep = max(8, tierHeightDp / (bookCount + 1))，钳到 [8, tierHeightDp]）：`recomputeStep` `197-200`（折算分母 `198`，`max(STEP_MIN, …)` `199`，`coerceIn(STEP_MIN, tierHeightDp)` `200`）；`STEP_MIN = 8f` 见 `33`。
- 判据④（tickStep < 14 时 crowded=true，计 crowded）：拥挤置位 `121/162`（`tickStep < CROWDED_STEP`）；计数与标记 `169-173`；阈值 `CROWDED_STEP = 14f` 见 `36`。
- 判据⑤（同 tier+count 幂等计 idempotent）：SetTier `108-113`，DataReady `150-155`；同参重复提交早退记 `idempotentCount`、标记 `IDEMPOTENT`，不重算状态、不重复累加拥挤 / 钳制计数。
- 判据⑥（Ready / Degraded(有 clamped/crowded) / Empty(未设层高) / Failed）：`refreshStage` `203-210`；Empty 分支 `208`；Degraded 分支 `209`；降级置位 `165/170`。

### 2.2 包 B inkthatch（墨茅檐）

- 判据①（eaveWidthDp 钳到 [120, 900]，越界计 clamped）：`InkthatchHost.kt:118-119`（越界判定 → `coerceIn(WIDTH_MIN, WIDTH_MAX)`）；常量 `WIDTH_MIN = 120f` / `WIDTH_MAX = 900f` 见 `27/30`。
- 判据②（tileCount < 0 钳到 0，越界计 clamped）：`InkthatchHost.kt:157-160`（`clamped = n < 0` → `coerceAtLeast(0)`）。
- 判据③（coverage = min(1, tileCount × 24 / eaveWidthDp)，钳到 [0, 1]）：`recomputeCoverage` `200-202`（折算 raw `201`，`min(COVERAGE_MAX, raw.coerceIn(0, COVERAGE_MAX))` `202`）；`TILE_WIDTH = 24f`、`COVERAGE_MAX = 1f` 见 `33/36`。
- 判据④（coverage < 0.7 时 leaking=true，计 leaking）：漏雨置位 `124/165`；计数与标记 `170-175`；阈值 `LEAKING_COVERAGE = 0.7f` 见 `39`。
- 判据⑤（同 width+count 幂等计 idempotent）：SetWidth `111-116`，DataReady `153-158`；同参重复提交早退记 `idempotentCount`、标记 `IDEMPOTENT`。
- 判据⑥（Ready / Degraded(有 clamped/leaking) / Empty(未设檐宽) / Failed）：`refreshStage` `205-212`；Empty 分支 `210`；Degraded 分支 `211`；降级置位 `129/132`。

### 2.3 包 C readingbarrow（阅读书车）

- 判据①（loadCount 钳到 [0, 120]，越界计 clamped）：`ReadingbarrowHost.kt:129-130`（越界判定 → `coerceIn(LOAD_MIN, LOAD_MAX)`）；常量 `LOAD_MIN = 0` / `LOAD_MAX = 120` 见 `27/30`。
- 判据②（wheelMm 钳到 [30, 200]，越界计 clamped）：`ReadingbarrowHost.kt:174-175`（越界判定 → `coerceIn(WHEEL_MIN, WHEEL_MAX)`）；常量 `WHEEL_MIN = 30f` / `WHEEL_MAX = 200f` 见 `33/36`。
- 判据③（resistance = min(1, loadCount/90 × (100/wheelMm))，钳到 [0, 1]）：`recomputeResistance` `217-220`（兜底轮径 `218`，折算 raw `219`，`min(RESISTANCE_MAX, raw.coerceIn(0, RESISTANCE_MAX))` `220`）；`LOAD_BASE = 90f`、`WHEEL_BASE = 100f`、`RESISTANCE_MAX = 1f` 见 `39/42/45`。
- 判据④（resistance > 0.7 时 needsWheel=true，计 needsWheel）：加轮置位 `134/181`；计数与标记 `186-191`；阈值 `NEEDS_WHEEL_RESISTANCE = 0.7f` 见 `48`。
- 判据⑤（同 count+wheel 幂等计 idempotent）：DataReady `122-127`，SetWheel `167-172`；同参重复提交早退记 `idempotentCount`、标记 `IDEMPOTENT`。
- 判据⑥（Ready / Degraded(有 clamped/needsWheel) / Empty(未设书数) / Failed）：`refreshStage` `223-230`；Empty 分支 `228`；Degraded 分支 `229`；降级置位 `139/142`。

## 3. 查重记录（五层）

### 3.1 目录层

命令：
```
find core/src -type d \( -name shelfmeasure -o -name inkthatch -o -name readingbarrow \)
```
输出：
```
core/src/main/java/io/legado/app/core/host/inkthatch
core/src/main/java/io/legado/app/core/host/readingbarrow
core/src/main/java/io/legado/app/core/host/shelfmeasure
core/src/test/java/io/legado/app/core/host/inkthatch
core/src/test/java/io/legado/app/core/host/readingbarrow
core/src/test/java/io/legado/app/core/host/shelfmeasure
```
仅命中本单新建的三个 main 目录 + 三个 test 目录；开工前已实测三 main 目录不存在。

### 3.2 类名层

命令：
```
grep -rnE 'class (ShelfmeasureHost|ShelfmeasureStats|InkthatchHost|InkthatchStats|ReadingbarrowHost|ReadingbarrowStats)\b|(data )?class (MeasureSpec|MeasureState|ThatchSpec|ThatchState|BarrowSpec|BarrowState)\b|enum class (ShelfmeasureMark|ShelfmeasureStage|InkthatchMark|InkthatchStage|ReadingbarrowMark|ReadingbarrowStage)\b' core/src app/src | grep -vE '/(shelfmeasure|inkthatch|readingbarrow)/'
```
输出（唯一命中，跨包同名简单类，非同包冲突）：
```
core/src/main/java/io/legado/app/core/text/layout/measure/MeasureSpec.kt:15:data class MeasureSpec(
```
说明：既有排版层 `MeasureSpec` 与包 A 的 `MeasureSpec` 只是简单名相同，分属不同包（`core.text.layout.measure` vs `core.host.shelfmeasure`），Kotlin 按全限定名解析；本单三包内无任何同名 class/object/enum。接线侧引用包 A 规格类必须带同包 import，勿与排版层 / `android.view.View.MeasureSpec` 混淆（见 §7）。

### 3.3 符号层

命令（逐个新公开符号，core/src + app/src，排除本单三包目录）：
```
grep -rnE '\b(MeasureSpec|MeasureState|ShelfmeasureEvent|ShelfmeasureMark|ShelfmeasureStage|ShelfmeasureHost|ShelfmeasureStats|ThatchSpec|ThatchState|InkthatchEvent|InkthatchMark|InkthatchStage|InkthatchHost|InkthatchStats|BarrowSpec|BarrowState|ReadingbarrowEvent|ReadingbarrowMark|ReadingbarrowStage|ReadingbarrowHost|ReadingbarrowStats)\b' core/src app/src | grep -vE '/(shelfmeasure|inkthatch|readingbarrow)/'
```
输出：除 §3.2 已说明的排版层 `MeasureSpec` 及其引用链外，`MeasureState / ThatchSpec / ThatchState / BarrowSpec / BarrowState` 与三包 `*Event / *Mark / *Stage / *Host / *Stats` 简单名在三包之外无代码符号命中；其余 `View.MeasureSpec` 命中均为 Android 框架类引用，与本单无关。

### 3.4 已入库层（HEAD）

命令：
```
git ls-tree -r --name-only HEAD | grep -E 'shelfmeasure|inkthatch|readingbarrow'
```
输出：空（0 行，grep 退出码 1）；本单 12 个文件在 HEAD 中不存在。

### 3.5 远支层（origin/green）

命令：
```
git ls-tree -r --name-only origin/green | grep -E 'shelfmeasure|inkthatch|readingbarrow'
```
输出：空（0 行，grep 退出码 1）；本单三包路径在 `origin/green` 不存在。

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
过程备注：Host / Test 文件头已加显式同包 import；枚举条目各占一行；`when` 分支体两条语句均包 `{ }`；未 import 不存在的顶层函数；非有限判定用 `!x.isNaN() && !x.isInfinite()`（本单写作 `h.isNaN() || h.isInfinite()` 取反分支）；无 `minByOrNull` / `maxByOrNull`；Stats 全部为 data class，未手写 `copy/equals/hashCode/toString`；无 Int×Long、Int/Float 混算（折算处显式 `toFloat()`）；命名参数与 data class 字段逐字一致；`data object` 事件在测试中写作 `XxxEvent.Reset`，不带括号。

### 4.2 core 纯净度（六个目录分包各跑一次）

命令：
```
python3 data_scripts/check-core-purity.py core/src/main/java/io/legado/app/core/host/shelfmeasure
python3 data_scripts/check-core-purity.py core/src/main/java/io/legado/app/core/host/inkthatch
python3 data_scripts/check-core-purity.py core/src/main/java/io/legado/app/core/host/readingbarrow
python3 data_scripts/check-core-purity.py core/src/test/java/io/legado/app/core/host/shelfmeasure
python3 data_scripts/check-core-purity.py core/src/test/java/io/legado/app/core/host/inkthatch
python3 data_scripts/check-core-purity.py core/src/test/java/io/legado/app/core/host/readingbarrow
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
扫描声明 18 个；无外部引用 17 个：
```
备注：孤儿闸语料只扫 `app/src/main`，本层纯 JVM 契约尚未接壳层，测试引用不在其语料内；17 个待接线符号均为新层契约，非死链路，待接线单补 `--roots core/src/main/java/io/legado/app/core/host` 复扫。

### 4.4 行数预算

命令：
```
python3 data_scripts/check-line-budget.py <12 个文件>
```
末行原文：
```
LINE-BUDGET: DONE（12 件，超档 0；只报不拦，档位以派单 R 为准）
```
12 件全部 IN-BAND：Model 有效行 29、Stats 有效行 21、Host 有效行 167-175、Test 有效行 133-138；物理行均远低于 600 行单文件上限（最大 255 行）。

## 5. 三节自检

### 5.1 二阶三阶影响

- 直接效果：三包各自产出不可变状态快照（`MeasureState` / `ThatchState` / `BarrowState`）与事件封闭集合，Host 是纯迁移器；视觉 / 壳层只消费快照、把动作翻译成事件，不能就地改状态。
- 谁将来消费：书架侧板排版接包 A（刻度步距与拥挤度），屋檐墨瓦渲染接包 B（覆盖密度与漏雨），推车交互接包 C（推行阻力与加轮提示）；`Stats.snapshot(): Map<String, Int>` 供后续接线观测打点。
- 二阶后果：三包物理隔离、互不 import，单包改坏不会经引用链把另外两包带红；不可变快照让接线侧无需担心并发改状态。三阶后果：`Mark / Stage / Stats` 三件套在三包同构，后续第四个宿主状态机可照此模板，但按既有 siblingFree 口径不预先抽公共基类；三包公开简单名与仓内其他宿主包无同包同名冲突（见 §3.2），接线时仍应按全限定名引用。
- 回收面：三包条目 / 轮径 / 瓦数参数都在 Host 内内存持有，不落盘；后续若要跨会话保留，应另起持久化件，不要在本 Host 内引入 IO。包 A 的 [60,400] 层高、[8, 层高] 步距、14 拥挤阈值，包 B 的 [120,900] 檐宽、单片 24 单位、0.7 漏雨阈值，包 C 的 [0,120] 载书数、[30,200] 轮径、90 满载基准、100 标准轮径、0.7 加轮阈值，都是 companion 常量，接线侧不应在外部复刻一份数值口径。

### 5.2 反例与边界

1. 空数据：包 A 未设层高落 Empty，先到的 `DataReady` 被拒不崩；包 B 未设檐宽落 Empty，先到的 `DataReady` 被拒；包 C 未设书数落 Empty，先到的 `SetWheel` 被拒；三包都不留空白态、不抛异常。
2. 越界与非法入参：包 A 层高双向钳到 [60,400]、书数负向钳到 0，NaN / Infinite 层高拒入落 Failed；包 B 檐宽双向钳到 [120,900]、瓦数负向钳到 0，NaN / Infinite 檐宽拒入；包 C 载书数双向钳到 [0,120]、轮径双向钳到 [30,200]，NaN / Infinite 轮径拒入。`Stage.Failed` 枚举保留，当前由非有限浮点输入触发。
3. 重复与一次性：三包同参重复提交记幂等并早退，状态不变；钳制 / 拥挤 / 漏雨 / 加轮类计数只在成功路径记一次，不在每次 publish 重复累加；降级标记 `degraded` 一次性置位，只有 `Reset` 或重建 Host 才清。
4. 除零迂回：包 C 在轮径尚未注入时按兜底标准轮径 `DEFAULT_WHEEL = 100f` 折算阻力，避免 `100/0` 除零；该兜底仅用于空窗期估算，壳层注入轮径后即以实际轮径为准。
5. 阈值边界：包 A 步距恰为 14 不拥挤（严格小于）；包 B 密度恰为 0.7 不漏雨（严格小于）；包 C 阻力恰为 0.7 不加轮（严格大于）。测试分别覆盖边界两侧。
6. 能力回落：包 A 步距按层高 / (书数+1) 线性均分，不承担书脊厚度参差与书封外凸；包 B 覆盖按单片 24 单位线性折算，不承担瓦片搭接与排水走向；包 C 阻力按载书数与轮径一维折算，不承担轮轴摩擦、地面坡度与载重分布。

### 5.3 认知成本

- 本单延续既有 HostState/HostAction 口径，每包再加 `Mark`（事件处置标记）、`Stage`（宿主显式状态）、`Stats`（只读累计）三件套；三包枚举各自独立声明，前缀区分。
- 命名澄清：`Stats` 各包只取自己的统计子集——包 A 无 leaking / needsWheel 键位，包 B 无 crowded / needsWheel 键位，包 C 无 crowded / leaking 键位；缺省键位恒为 0 不是漏实现，接线读 Stats 时勿误读为「应有非零值」。
- 概念数量可控：每包一个 Host 迁移器、一份 Model 数据契约、一份 Stats，上手只需理解「事件进、快照出」一条主线。各包 `degraded` 是一次性置位的降级标记，复位只走 Reset 或重建 Host，不在常规事件里清零。
- 同名提示：包 A 的 `MeasureSpec` 与排版层 `core/text/layout/measure/MeasureSpec.kt`、框架类 `View.MeasureSpec` 简单名相同，跨包引用务必核对全限定名；新增成员时不要在三包之间复制粘贴符号名。

## 6. 未验证项

- 编译：未验证，待云端 CI（green-next）。本地未跑 `gradlew` / `gradle` / `javac` / `kotlinc`，未污染工作区与缓存。
- 单测运行：41 条 `@Test` 未在本地执行通过，待云端 CI 跑全量单测后确认；本报告不采信自评，验收代理将独立重算每条判据。
- 壳层接线：三包公开状态机暂无生产调用方，待后续接线单。
- 未执行任何 git 写操作：未 add / commit / push / restore。

## 7. 交接

- 待壳层接线：`ShelfmeasureHost` / `InkthatchHost` / `ReadingbarrowHost` 及各自 State/Stats 公开符号暂无外部引用，建议接线单点名为书架侧板刻度域、屋檐墨瓦排布域、推车阻力交互域；接线单应给 `check-orphan-entries.py` 补 `--roots core/src/main/java/io/legado/app/core/host` 复扫，避免重蹈「写完没人调」三绿事故。
- 观察项（非本单缺陷）：`check-orphan-entries.py` 默认根不含 `core/host` 新子目录，新层写码期间孤儿闸对本层天然失明，建议主控在闸配置里补 host 根目录。
- 跨模块问题记录：包 A 的层高与书数、包 B 的檐宽与瓦数、包 C 的载书数与轮径均由壳层注入，Host 不自取布局；钳制与阈值口径都在本包内收口，壳层不要再另立一套步距 / 覆盖 / 阻力算法。
- 同名提示：本批 `MeasureSpec` 简单名与排版层既有类撞名（§3.2），后续若在同文件同时引用两包类型，必须用全限定名或显式 import 消歧；其余简单名已核在三包之外无代码符号命中。

## 8. 回执

域: core/host/{shelfmeasure,inkthatch,readingbarrow}
未验证: 编译+单测，待 green-next
state: 待验
RECEIPT: W445 | 新建 12 | 测试 41 条 | 判废 0 | 对照组 0
