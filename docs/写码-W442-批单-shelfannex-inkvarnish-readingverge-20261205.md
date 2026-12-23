# 写码-W442-批单-shelfannex-inkvarnish-readingverge-20261205

## 1. 范围

`core/src/main/java/io/legado/app/core/host/` 下新建三包纯 JVM 状态机：`shelfannex`（书架副册侧栏）、`inkvarnish`（木器墨漆层）、`readingverge`（页边批注边缘标记）；每包 Model / Host / Stats 三件生产件 + 一件 Test，共 12 个文件。

- 依赖面：仅 Kotlin 标准库 + kotlin.math（三包均用 `min`）+ org.junit；未 import android / androidx / java.io / java.nio，未取系统时钟，三包互不 import，也未 import core/host 其他子包。
- 避让：未触碰 core/host 其他子目录、core/text/layout、core/bubble、core/chronicle、app/src/main/java/io/legado/app/help/artifact、.gitignore、app/src/main/assets、core/render/ForceLayout.kt、既有 docs。
- 未本地编译（未跑 gradlew / gradle / javac / kotlinc），未做任何 git 写操作（未 add / commit / push / restore）。

### 1.1 件清单与物理行数

生产件：

1. `shelfannex/ShelfannexModel.kt`（63 行）：`AnnexSpec(annexCount, mainWidthDp)`、`AnnexState(spec, expandRatio, collapsed)`、`ShelfannexEvent`（DataReady / SetMainWidth / ToggleCollapse / Reset）、`ShelfannexMark`、`ShelfannexStage`。
2. `shelfannex/ShelfannexHost.kt`（234 行）：`dispatch(event): AnnexState`；可读字段 `state / stage / reason / lastMark / stats`。
3. `shelfannex/ShelfannexStats.kt`（35 行）：事件总数、拒数、clamped / autoCollapsed / collapsedZero、成功数；`snapshot(): Map<String, Int>`；`companion object { val Empty }`。
4. `inkvarnish/InkvarnishModel.kt`（60 行）：`VarnishSpec(layers, wear)`、`VarnishState(spec, gloss, exposed)`、`InkvarnishEvent`（SetLayers / SetWear / Reset）、`InkvarnishMark`、`InkvarnishStage`。
5. `inkvarnish/InkvarnishHost.kt`（204 行）：`dispatch(event): VarnishState`；可读字段同上。
6. `inkvarnish/InkvarnishStats.kt`（35 行）：事件总数、拒数、clamped / exposed / idempotent、成功数；快照 + Empty。
7. `readingverge/ReadingvergeModel.kt`（60 行）：`VergeSpec(noteCount, pageHeightDp)`、`VergeState(spec, tickDensity, overflow)`、`ReadingvergeEvent`（DataReady / SetPageHeight / Reset）、`ReadingvergeMark`、`ReadingvergeStage`。
8. `readingverge/ReadingvergeHost.kt`（202 行）：`dispatch(event): VergeState`；可读字段同上。
9. `readingverge/ReadingvergeStats.kt`（35 行）：事件总数、拒数、clamped / overflow / idempotent、成功数；快照 + Empty。

测试件：

10. `shelfannex/ShelfannexHostTest.kt`（146 行，14 条 `@Test`）。
11. `inkvarnish/InkvarnishHostTest.kt`（158 行，16 条 `@Test`）。
12. `readingverge/ReadingvergeHostTest.kt`（145 行，14 条 `@Test`）。

物理行合计 1377；测试合计 44 条 `@Test`；无 `@Ignore`，无占位断言。

## 2. 契约（判据编号 ↔ 文件:行）

### 2.1 包 A shelfannex（副册侧栏）

- 判据①（annexCount ≤ 0 侧栏不可用，ToggleCollapse 被拒计 rejected）：`ShelfannexHost.kt:158-160`（`annexCount <= 0` → `reject()`）；拒数归集 `209-213`。
- 判据②（mainWidthDp 钳到 [240, 840]，越界计 clamped）：`ShelfannexHost.kt:129-130`（越界判定 → `coerceIn(WIDTH_MIN, WIDTH_MAX)`）；常量 `WIDTH_MIN = 240f` / `WIDTH_MAX = 840f` 见 `27/30`。
- 判据③（expandRatio = min(0.42, annexCount×0.06×mainWidth/480)，钳到 [0, 0.42]）：`computeRatio` `227-232`（折算 raw `231`，`min(MAX_RATIO, raw.coerceIn(0, MAX_RATIO))` `232`）；系数 `RATIO_PER_ANNEX = 0.06f`、基准 `WIDTH_BASE = 480f`、上限 `MAX_RATIO = 0.42f` 见 companion。
- 判据④（mainWidthDp < 300 自动 collapsed=true，计 autoCollapsed）：`applyAutoCollapse` `175-183`（条件 `effectiveWidth() < AUTO_COLLAPSE_WIDTH && !collapsed` `176` → 置折叠、降级、记 autoCollapsed）；阈值 `AUTO_COLLAPSE_WIDTH = 300f`。
- 判据⑤（折叠态 expandRatio 恒 0，计 collapsedZero）：`computeRatio` `228-229`（折叠直接返回 0）；归零计数在 DataReady `110`、SetMainWidth `143`、ToggleCollapse `164`。
- 判据⑥（Ready / Degraded(有 clamped/autoCollapsed) / Empty(无副册) / Failed）：`refreshStage` `198-205`；Empty 分支 `203`；Degraded 分支 `204`；降级置位 `133/179`。

### 2.2 包 B inkvarnish（墨漆层）

- 判据①（layers 钳到 [1, 7]，越界计 clamped）：`InkvarnishHost.kt:100-101`（越界判定 → `coerceIn(LAYER_MIN, LAYER_MAX)`）；常量 `LAYER_MIN = 1` / `LAYER_MAX = 7` 见 `27/30`。
- 判据②（wear 钳到 [0, 1]，越界计 clamped）：`InkvarnishHost.kt:130-131`（越界判定 → `coerceIn(WEAR_MIN, WEAR_MAX)`）；常量 `WEAR_MIN = 0f` / `WEAR_MAX = 1f` 见 `33/36`。
- 判据③（gloss = min(0.9, layers×0.16)×(1-wear)，钳到 [0, 0.9]）：`computeGloss` `199-202`（单层光泽 `200`，乘磨损剩余 `201`，`coerceIn(0, GLOSS_MAX)` `202`）；系数 `LAYER_GLOSS = 0.16f`、上限 `GLOSS_MAX = 0.9f`。
- 判据④（wear > 0.75 磨穿见底 exposed=true，计 exposed）：`onSetWear` `138-141`（`wear > EXPOSED_WEAR` → 降级、记 exposed、标记 EXPOSED）；快照露底 `193`；阈值 `EXPOSED_WEAR = 0.75f` 见 `45`。
- 判据⑤（同 layers+wear 幂等计 idempotent）：SetLayers `99/109-110`，SetWear `129/143-144`；同值重复提交记 idempotentCount、标记 IDEMPOTENT。
- 判据⑥（Ready / Degraded(有 clamped/exposed) / Empty(未设漆层) / Failed）：`refreshStage` `172-179`；Empty 分支 `177`；Degraded 分支 `178`；降级置位 `105/134/139/157`。

### 2.3 包 C readingverge（边缘标记）

- 判据①（noteCount ≤ 0 不画边缘标记，计 rejected）：`ReadingvergeHost.kt:95-97`（`count <= 0` → `reject()`）；拒数归集 `176-180`。
- 判据②（pageHeightDp 钳到 [320, 1200]，越界计 clamped）：`ReadingvergeHost.kt:128-129`（越界判定 → `coerceIn(HEIGHT_MIN, HEIGHT_MAX)`）；常量 `HEIGHT_MIN = 320f` / `HEIGHT_MAX = 1200f` 见 `27/30`。
- 判据③（tickDensity = min(1, noteCount×8/pageHeight)，钳到 [0, 1]）：`computeDensity` `198-200`（折算 raw `199`，`min(DENSITY_MAX, raw.coerceIn(0, DENSITY_MAX))` `200`）；`TICK_PER_NOTE = 8`、`DENSITY_MAX = 1f`。
- 判据④（noteCount×8 > pageHeight 溢出 overflow=true，计 overflow）：`isOverflow` `185-186`；快照溢出 `192`；溢出计数 DataReady `103-105`、SetPageHeight `137-139`。
- 判据⑤（同 count+height 幂等计 idempotent）：DataReady `99/108-109`，SetPageHeight `127/142-143`；同值重复提交记 idempotentCount、标记 IDEMPOTENT。
- 判据⑥（Ready / Degraded(有 clamped/overflow) / Empty(无批注) / Failed）：`refreshStage` `165-172`；Empty 分支 `170`；Degraded 分支 `171`；降级置位 `133/138/104`。

## 3. 查重记录（五层）

### 3.1 目录层

命令：
```
find core/src -type d \( -name shelfannex -o -name inkvarnish -o -name readingverge \)
```
输出：
```
core/src/main/java/io/legado/app/core/host/inkvarnish
core/src/main/java/io/legado/app/core/host/readingverge
core/src/main/java/io/legado/app/core/host/shelfannex
core/src/test/java/io/legado/app/core/host/inkvarnish
core/src/test/java/io/legado/app/core/host/readingverge
core/src/test/java/io/legado/app/core/host/shelfannex
```
仅命中本单新建的三个 main 目录 + 三个 test 目录；开工前已实测三 main 目录不存在。

### 3.2 类名层

命令：
```
grep -rnE 'class (ShelfannexHost|ShelfannexStats|InkvarnishHost|InkvarnishStats|ReadingvergeHost|ReadingvergeStats)\b|(data )?class (AnnexSpec|AnnexState|VarnishSpec|VarnishState|VergeSpec|VergeState)\b|enum class (ShelfannexMark|ShelfannexStage|InkvarnishMark|InkvarnishStage|ReadingvergeMark|ReadingvergeStage)\b' core/src app/src | grep -vE '/(shelfannex|inkvarnish|readingverge)/'
```
输出：空（grep 退出码 1）；无既有同名 Host / Stats / Spec / State / Mark / Stage。

### 3.3 符号层

命令（逐个新公开符号，core/src + app/src，排除本单三包目录）：
```
grep -rnE '\b(AnnexSpec|AnnexState|ShelfannexEvent|ShelfannexMark|ShelfannexStage|ShelfannexHost|ShelfannexStats|VarnishSpec|VarnishState|InkvarnishEvent|InkvarnishMark|InkvarnishStage|InkvarnishHost|InkvarnishStats|VergeSpec|VergeState|ReadingvergeEvent|ReadingvergeMark|ReadingvergeStage|ReadingvergeHost|ReadingvergeStats)\b' core/src app/src | grep -vE '/(shelfannex|inkvarnish|readingverge)/'
```
输出：空（grep 退出码 1）；本单全部类型简单名在三包之外无代码符号命中。

### 3.4 已入库层（HEAD）

命令：
```
git ls-tree -r --name-only HEAD | grep -E 'shelfannex|inkvarnish|readingverge'
```
输出：空（0 行，grep 退出码 1）；本单 12 个文件在 HEAD 中不存在。

### 3.5 远支层（origin/green）

命令：
```
git ls-tree -r --name-only origin/green | grep -E 'shelfannex|inkvarnish|readingverge'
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
过程备注：Host / Test 文件头已加显式同包 import；枚举条目各占一行；`when` 分支为单表达式分发或单语句分支；未 import 不存在的顶层函数；无 `minByOrNull` / `maxByOrNull`；Stats 全部为 data class，未手写 `copy/equals/hashCode/toString`；无 Int×Long、Int/Float 混算（折算处显式 `toFloat()`）；命名参数与 data class 字段逐字一致；`data object` 事件在测试中写作 `XxxEvent.Reset`，不带括号。

### 4.2 core 纯净度（六个目录分包各跑一次）

命令：
```
python3 data_scripts/check-core-purity.py core/src/main/java/io/legado/app/core/host/shelfannex
python3 data_scripts/check-core-purity.py core/src/main/java/io/legado/app/core/host/inkvarnish
python3 data_scripts/check-core-purity.py core/src/main/java/io/legado/app/core/host/readingverge
python3 data_scripts/check-core-purity.py core/src/test/java/io/legado/app/core/host/shelfannex
python3 data_scripts/check-core-purity.py core/src/test/java/io/legado/app/core/host/inkvarnish
python3 data_scripts/check-core-purity.py core/src/test/java/io/legado/app/core/host/readingverge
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
12 件全部 IN-BAND：Model 有效行 21-29、Host 有效行 143-170、Test 有效行 126-137；物理行均远低于 600 行单文件上限（最大 234 行）。

## 5. 三节自检

### 5.1 二阶三阶影响

- 直接效果：三包各自产出不可变状态快照（`AnnexState` / `VarnishState` / `VergeState`）与事件封闭集合，Host 是纯迁移器；视觉 / 壳层只消费快照、把动作翻译成事件，不能就地改状态。
- 谁将来消费：书架侧栏排版接包 A（副册展开度与折叠态），木器漆面渲染接包 B（光泽与露底），页边批注栏接包 C（标记密度与溢出）；`Stats.snapshot(): Map<String, Int>` 供后续接线观测打点。
- 二阶后果：三包物理隔离、互不 import，单包改坏不会经引用链把另外两包带红；不可变快照让接线侧无需担心并发改状态。三阶后果：`Mark / Stage / Stats` 三件套在三包同构，后续第四个宿主状态机可照此模板，但按既有 siblingFree 口径不预先抽公共基类；三包公开简单名与仓内其他宿主包无同名冲突（见 §3.2），接线时仍应按全限定名引用。
- 回收面：三包条目 / 漆层 / 批注参数都在 Host 内内存持有，不落盘；后续若要跨会话保留，应另起持久化件，不要在本 Host 内引入 IO。包 A 的 [240,840] 宽度、300 自动折叠阈值、480 基准宽度、0.42 展开上限，包 B 的 [1,7] 层数、[0,1] 磨损、0.75 露底阈值，包 C 的 [320,1200] 页高、每条 8 单位，都是 companion 常量，接线侧不应在外部复刻一份数值口径。

### 5.2 反例与边界

1. 空数据：包 A 未收到副册数量落 Empty，`ToggleCollapse` 被拒不崩；包 B 未设漆层落 Empty，先设磨损不崩、光泽保持 0；包 C 批注 ≤ 0 落 Empty 并计 rejected，不留空白态。
2. 越界与非法入参：包 A 主列宽度双向钳到 [240,840]，NaN / Infinite 宽度拒入；包 B 层数双向钳到 [1,7]、磨损双向钳到 [0,1]，NaN / Infinite 磨损拒入；包 C 页高双向钳到 [320,1200]，NaN / Infinite 页高拒入。`Stage.Failed` 枚举保留供后续扩展，当前无内部触发路径。
3. 重复与一次性：包 A 重复 `DataReady` 覆盖既有副册序列；包 B 同 layers / wear 重复提交记幂等、状态不变；包 C 同 count / height 重复提交记幂等。钳制 / 露底 / 溢出类计数只在成功路径记一次，不在每次 publish 重复累加。
4. 模式迁移死路：三包 Failed 态不响应任何业务事件（当前无内部触发路径）；`Reset` 只清状态与降级标记，累计统计（eventTotal / rejected 等）保留，跨 Reset 可对账。
5. 能力回落：包 A 未设宽度时按 480dp 基准折算展开度；包 B 光泽只算一维整体衰减，不承担分层材质与法线贴图；包 C 密度按批注数线性折算，不承担标记在页边的实际排布与换行。
6. 浮点边界：包 A 展开度、包 B 光泽、包 C 密度均在 Float 精度内钳到上限，测试以 1e-6 容差断言；包 B 磨损恰为 0.75 不露底，包 C 占用高度恰等于页高不溢出（严格大于才判溢出）。

### 5.3 认知成本

- 本单延续既有 HostState/HostAction 口径，每包再加 `Mark`（事件处置标记）、`Stage`（宿主显式状态）、`Stats`（只读累计）三件套；三包枚举各自独立声明，前缀区分。
- 命名澄清：`Stats` 各包只取自己的统计子集——包 A 无 exposed / overflow / idempotent 键位，包 B 无 autoCollapsed / collapsedZero / overflow 键位，包 C 无 clamped 之外的 A/B 专属键位；缺省键位恒为 0 不是漏实现，接线读 Stats 时勿误读为「应有非零值」。
- 概念数量可控：每包一个 Host 迁移器、一份 Model 数据契约、一份 Stats，上手只需理解「事件进、快照出」一条主线。各包 `degraded` 是一次性置位的降级标记，复位只走 Reset 或重建 Host，不在常规事件里清零。
- 保留位说明：三包 `Stage.Failed` 当前内部触发路径有限，枚举保留供后续扩展；验收勿把「Failed 不可达」误读为缺迁移分支。

## 6. 未验证项

- 编译：未验证，待云端 CI（green-next）。本地未跑 `gradlew` / `gradle` / `javac` / `kotlinc`，未污染工作区与缓存。
- 单测运行：44 条 `@Test` 未在本地执行通过，待云端 CI 跑全量单测后确认；本报告不采信自评，验收代理将独立重算每条判据。
- 壳层接线：三包公开状态机暂无生产调用方，待后续接线单。
- 未执行任何 git 写操作：未 add / commit / push / restore。

## 7. 交接

- 待壳层接线：`ShelfannexHost` / `InkvarnishHost` / `ReadingvergeHost` 及各自 State/Stats 公开符号暂无外部引用，建议接线单点名为书架副册侧栏域、木器漆面渲染域、页边批注边缘标记域；接线单应给 `check-orphan-entries.py` 补 `--roots core/src/main/java/io/legado/app/core/host` 复扫，避免重蹈「写完没人调」三绿事故。
- 观察项（非本单缺陷）：`check-orphan-entries.py` 默认根不含 `core/host` 新子目录，新层写码期间孤儿闸对本层天然失明，建议主控在闸配置里补 host 根目录。
- 跨模块问题记录：包 A 的副册数量与主列宽度由壳层书架排版层注入，Host 不自取布局；包 B 的层数 / 磨损口径、包 C 的批注数 / 页高口径都是本包内收口，壳层不要再另立一套钳制或溢出算法。
- 同名提示：本批 `AnnexSpec / VarnishSpec / VergeSpec` 等简单名已核在三包之外无代码符号命中（§3.3），后续若新增同名类型，接线单按全限定名区分。

## 8. 回执

域: core/host/{shelfannex,inkvarnish,readingverge}
未验证: 编译+单测，待 green-next
state: 待验
RECEIPT: W442 | 新建 12 | 测试 44 条 | 判废 0 | 对照组 0
