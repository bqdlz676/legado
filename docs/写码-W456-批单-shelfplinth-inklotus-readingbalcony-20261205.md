# 写码-W456-批单-shelfplinth-inklotus-readingbalcony-20261205

## 1. 范围

`core/src/main/java/io/legado/app/core/host/` 下新建三包纯 JVM 状态机：`shelfplinth`（书架踢脚：按踢脚高与离墙距算防潮裕度与贴墙判定）、`inklotus`（墨荷：按花瓣层数与墨淡算层次感与糊片判定）、`readingbalcony`（阅读阳台：按出挑深度与栏高算采光量与安全判定）；每包 Model / Host / Stats 三件生产件 + 一件 Test，共 12 个文件。

- 依赖面：仅 Kotlin 标准库 + kotlin.math（三包 Host 各用 `min`）+ org.junit；未 import android / androidx / java.io / java.nio，未取系统时钟，三包互不 import，也未 import core/host 其他子包。
- 避让：未触碰 core/host 其他子目录、core/text/layout、core/bubble、core/chronicle、core/a2、app/src/main/java/io/legado/app/help/{artifact,bubble}、.gitignore、app/src/main/assets、core/render/ForceLayout.kt、既有 docs。
- 未本地编译（未跑 gradlew / gradle / javac / kotlinc），未做任何 git 写操作（未 add / commit / push / restore）。

### 1.1 件清单与物理行数

生产件：

1. `shelfplinth/ShelfplinthModel.kt`（74 行）：`PlinthSpec(plinthHeightMm, wallGapMm)`、`PlinthState(spec, dampMargin, snugAgainstWall)`、`ShelfplinthEvent`（SetHeight / SetGap / Reset）、`ShelfplinthMark`、`ShelfplinthStage`。
2. `shelfplinth/ShelfplinthHost.kt`（243 行）：`dispatch(event): PlinthState`；可读字段 `state / stage / reason / lastMark / stats`。
3. `shelfplinth/ShelfplinthStats.kt`（38 行）：事件总数、拒数、clamped / snugAgainstWall / idempotent、成功数；`snapshot(): Map<String, Int>`；`companion object { val Empty }`。
4. `inklotus/InklotusModel.kt`（74 行）：`LotusSpec(petalLayers, inkLightness)`、`LotusState(spec, layering, mushy)`、`InklotusEvent`（SetLayers / SetLightness / Reset）、`InklotusMark`、`InklotusStage`。
5. `inklotus/InklotusHost.kt`（236 行）：`dispatch(event): LotusState`；可读字段同上。
6. `inklotus/InklotusStats.kt`（38 行）：事件总数、拒数、clamped / mushy / idempotent、成功数；快照 + Empty。
7. `readingbalcony/ReadingbalconyModel.kt`（74 行）：`BalconySpec(cantileverDp, railHeightDp)`、`BalconyState(spec, daylight, unsafe)`、`ReadingbalconyEvent`（SetCantilever / SetRail / Reset）、`ReadingbalconyMark`、`ReadingbalconyStage`。
8. `readingbalcony/ReadingbalconyHost.kt`（232 行）：`dispatch(event): BalconyState`；可读字段同上。
9. `readingbalcony/ReadingbalconyStats.kt`（38 行）：事件总数、拒数、clamped / unsafe / idempotent、成功数；快照 + Empty。

测试件：

10. `shelfplinth/ShelfplinthHostTest.kt`（157 行，14 条 `@Test`）。
11. `inklotus/InklotusHostTest.kt`（156 行，14 条 `@Test`）。
12. `readingbalcony/ReadingbalconyHostTest.kt`（155 行，14 条 `@Test`）。

物理行合计 1515；测试合计 42 条 `@Test`；无 `@Ignore`，无占位断言。

## 2. 契约（判据编号 ↔ 文件:行）

### 2.1 包 A shelfplinth（书架踢脚）

- 判据①（plinthHeightMm 钳到 [0,150]，越界计 clamped）：`ShelfplinthHost.kt:122-123`（越界判定 → `coerceIn(HEIGHT_MIN, HEIGHT_MAX)`）；常量 `HEIGHT_MIN = 0f` / `HEIGHT_MAX = 150f` 见 `28/31`。
- 判据②（wallGapMm 钳到 [0,60]，越界计 clamped）：`ShelfplinthHost.kt:161-162`（越界判定 → `coerceIn(GAP_MIN, GAP_MAX)`）；常量 `GAP_MIN = 0f` / `GAP_MAX = 60f` 见 `34/37`。
- 判据③（dampMargin = min(1, 踢脚高/150 × 0.5 + (1 - 离墙距/60) × 0.5)，钳到 [0,1]）：`recompute` `192-194`（折算 heightPart `192` / gapPart `193`，`min(MARGIN_MAX, …coerceIn(MARGIN_MIN, MARGIN_MAX))` `194`）；`HEIGHT_FULL = 150f`、`GAP_FULL = 60f`、`HEIGHT_WEIGHT = 0.5f`、`GAP_WEIGHT = 0.5f` 见 `40/43/46/49`。
- 判据④（dampMargin < 0.3 时 snugAgainstWall=true，计 snugAgainstWall）：贴墙置位 `195`（`dampMargin < SNUG_THRESHOLD`）；计数与标记 `136/140` 与 `174/178`；阈值 `SNUG_THRESHOLD = 0.3f` 见 `58`。
- 判据⑤（同 height+gap 幂等计 idempotent）：SetHeight `125-128`，SetGap `164-167`；同参重复提交早退记 `idempotentCount`、标记 `IDEMPOTENT`，不重算状态、不重复累加贴墙 / 钳制计数。
- 判据⑥（Ready / Degraded(有 clamped/snugAgainstWall) / Empty(未设踢脚高) / Failed）：`refreshStage` `211-219`；Empty 分支 `216`；Degraded 分支 `217`；降级置位 `135/139`。

### 2.2 包 B inklotus（墨荷）

- 判据①（petalLayers 钳到 [1,9]，越界计 clamped）：`InklotusHost.kt:115-116`（越界判定 → `coerceIn(LAYERS_MIN, LAYERS_MAX)`）；常量 `LAYERS_MIN = 1` / `LAYERS_MAX = 9` 见 `28/31`。
- 判据②（inkLightness 钳到 [0,1]，越界计 clamped）：`InklotusHost.kt:154-155`（越界判定 → `coerceIn(LIGHTNESS_MIN, LIGHTNESS_MAX)`）；常量 `LIGHTNESS_MIN = 0f` / `LIGHTNESS_MAX = 1f` 见 `34/37`。
- 判据③（layering = min(1, 层数/9 × 0.7 + 墨淡 × 0.3)，钳到 [0,1]）：`recompute` `185-187`（折算 layersPart `185` / lightPart `186`，`min(LAYERING_MAX, …coerceIn(LAYERING_MIN, LAYERING_MAX))` `187`）；`LAYERS_FULL = 9`、`LAYERS_WEIGHT = 0.7f`、`LIGHTNESS_WEIGHT = 0.3f` 见 `40/43/46`。
- 判据④（layering < 0.25 时 mushy=true，计 mushy）：糊片置位 `188`（`layering < MUSHY_THRESHOLD`）；计数与标记 `129/133` 与 `167/171`；阈值 `MUSHY_THRESHOLD = 0.25f` 见 `55`。
- 判据⑤（同 layers+lightness 幂等计 idempotent）：SetLayers `118-121`，SetLightness `157-160`；同参重复提交早退记 `idempotentCount`、标记 `IDEMPOTENT`。
- 判据⑥（Ready / Degraded(有 clamped/mushy) / Empty(未设花瓣层数) / Failed）：`refreshStage` `204-212`；Empty 分支 `209`；Degraded 分支 `210`；降级置位 `129/133`。

### 2.3 包 C readingbalcony（阅读阳台）

- 判据①（cantileverDp 钳到 [0,800]，越界计 clamped）：`ReadingbalconyHost.kt:113-114`（越界判定 → `coerceIn(CANTILEVER_MIN, CANTILEVER_MAX)`）；常量 `CANTILEVER_MIN = 0f` / `CANTILEVER_MAX = 800f` 见 `28/31`。
- 判据②（railHeightDp 钳到 [0,400]，越界计 clamped）：`ReadingbalconyHost.kt:152-153`（越界判定 → `coerceIn(RAIL_MIN, RAIL_MAX)`）；常量 `RAIL_MIN = 0f` / `RAIL_MAX = 400f` 见 `34/37`。
- 判据③（daylight = min(1, 出挑深度/800)，钳到 [0,1]）：`recompute` `183`（`min(DAYLIGHT_MAX, (cantileverDp / CANTILEVER_FULL).coerceIn(DAYLIGHT_MIN, DAYLIGHT_MAX))`）；`CANTILEVER_FULL = 800f`、`DAYLIGHT_MIN = 0f`、`DAYLIGHT_MAX = 1f` 见 `40/43/46`。
- 判据④（railHeightDp < 100 时 unsafe=true，计 unsafe）：不安全置位 `184`（`railHeightDp < UNSAFE_THRESHOLD`）；计数与标记 `127/131` 与 `165/169`；阈值 `UNSAFE_THRESHOLD = 100f` 见 `49`。
- 判据⑤（同 cantilever+rail 幂等计 idempotent）：SetCantilever `116-119`，SetRail `155-158`；同参重复提交早退记 `idempotentCount`、标记 `IDEMPOTENT`。
- 判据⑥（Ready / Degraded(有 clamped/unsafe) / Empty(未设出挑) / Failed）：`refreshStage` `200-208`；Empty 分支 `205`；Degraded 分支 `206`；降级置位 `127/131`。

## 3. 查重记录（五层）

### 3.1 目录层

命令：
```
find core/src app/src -type d \( -name shelfplinth -o -name inklotus -o -name readingbalcony \)
```
输出：
```
core/src/main/java/io/legado/app/core/host/inklotus
core/src/main/java/io/legado/app/core/host/readingbalcony
core/src/main/java/io/legado/app/core/host/shelfplinth
core/src/test/java/io/legado/app/core/host/inklotus
core/src/test/java/io/legado/app/core/host/readingbalcony
core/src/test/java/io/legado/app/core/host/shelfplinth
```
仅命中本单新建的三个 main 目录 + 三个 test 目录；开工前已实测三 main 目录不存在。

### 3.2 类名层

命令：
```
grep -rnE 'class (ShelfplinthHost|ShelfplinthStats|InklotusHost|InklotusStats|ReadingbalconyHost|ReadingbalconyStats)\b|(data )?class (PlinthSpec|PlinthState|LotusSpec|LotusState|BalconySpec|BalconyState)\b|enum class (ShelfplinthMark|ShelfplinthStage|InklotusMark|InklotusStage|ReadingbalconyMark|ReadingbalconyStage)\b' core/src app/src | grep -vE '/(shelfplinth|inklotus|readingbalcony)/'
```
输出：
```
core/src/main/java/io/legado/app/core/host/readingplinth/ReadingplinthModel.kt:15:data class PlinthSpec(
core/src/main/java/io/legado/app/core/host/readingplinth/ReadingplinthModel.kt:27:data class PlinthState(
```
说明：`PlinthSpec` / `PlinthState` 短名已被既有 `readingplinth` 包占用（其字段为 tiltDeg / bookThickMm，与本包 plinthHeightMm / wallGapMm 不同）；本包契约点名要求这两个短名，三包各自同包引用、互不 import，编译期不冲突；若未来在同一文件同时引用两包类型，必须全限定名或显式 import 消歧。其余 Host / Stats / Mark / Stage 与 Lotus / Balcony 短名在三包之外无同名 class / enum 声明。

### 3.3 符号层

命令（逐个新公开符号，core/src + app/src，排除本单三包目录）：
```
grep -rnE '\b(PlinthSpec|PlinthState|LotusSpec|LotusState|BalconySpec|BalconyState|ShelfplinthEvent|ShelfplinthMark|ShelfplinthStage|ShelfplinthHost|ShelfplinthStats|InklotusEvent|InklotusMark|InklotusStage|InklotusHost|InklotusStats|ReadingbalconyEvent|ReadingbalconyMark|ReadingbalconyStage|ReadingbalconyHost|ReadingbalconyStats)\b' core/src app/src | grep -vE '/(shelfplinth|inklotus|readingbalcony)/'
```
输出：仅 `readingplinth` 包内对其自有 `PlinthSpec` / `PlinthState` 的 import 与引用（`ReadingplinthHost.kt:3,4,58,59,100,109,148,193,217,230,231,232`、`ReadingplinthModel.kt:15,27,28`）；本包 `Shelfplinth* / Inklotus* / Readingbalcony*` 与 `Lotus / Balcony` 短名在三包之外无代码符号命中。

### 3.4 已入库层（HEAD）

命令：
```
git ls-tree -r --name-only HEAD | grep -E 'shelfplinth|inklotus|readingbalcony'
```
输出：空（0 行，grep 退出码 1）；本单 12 个文件在 HEAD 中不存在。

### 3.5 远支层（origin/green）

命令：
```
git ls-tree -r --name-only origin/green | grep -E 'shelfplinth|inklotus|readingbalcony'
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
过程备注：整批驱动 rc=0，未谎报 PASS。Host / Test 文件头已加显式同包 import；枚举条目各占一行；`when` 分支体为单表达式箭头形式；未 import 不存在的顶层函数；非有限判定用 `x.isNaN() || x.isInfinite()`；无 `minByOrNull` / `maxByOrNull`；Stats 全部为 data class，未手写 `copy/equals/hashCode/toString`；无 Int×Long、Int/Float 混算（包 B 层数折算处显式 `toFloat()`，常量与操作数均为 Float）；命名参数与 data class 字段逐字一致；`data object` 事件在测试中写作 `XxxEvent.Reset`，不带括号；伴生对象只放 `val Empty`，无嵌套 Builder。

### 4.2 core 纯净度（六个目录分包各跑一次）

命令：
```
python3 data_scripts/check-core-purity.py core/src/main/java/io/legado/app/core/host/shelfplinth
python3 data_scripts/check-core-purity.py core/src/main/java/io/legado/app/core/host/inklotus
python3 data_scripts/check-core-purity.py core/src/main/java/io/legado/app/core/host/readingbalcony
python3 data_scripts/check-core-purity.py core/src/test/java/io/legado/app/core/host/shelfplinth
python3 data_scripts/check-core-purity.py core/src/test/java/io/legado/app/core/host/inklotus
python3 data_scripts/check-core-purity.py core/src/test/java/io/legado/app/core/host/readingbalcony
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
python3 data_scripts/check-orphan-entries.py --roots core/src/main/java/io/legado/app/core/host/shelfplinth core/src/main/java/io/legado/app/core/host/inklotus core/src/main/java/io/legado/app/core/host/readingbalcony --globs '*.kt' --list
```
末行原文：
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
12 件全部 IN-BAND：Model 有效行 29、Stats 有效行 23、Host 有效行 162-167、Test 有效行 136-138；物理行均远低于 600 行单文件上限（最大 243 行）。

## 5. 三节自检

### 5.1 二阶三阶影响

- 直接效果：三包各自产出不可变状态快照（`PlinthState` / `LotusState` / `BalconyState`）与事件封闭集合，Host 是纯迁移器；视觉 / 壳层只消费快照、把动作翻译成事件，不能就地改状态。
- 谁将来消费：书架踢脚排版接包 A（防潮裕度与贴墙提示），墨荷画境渲染接包 B（层次感与糊片提示），读书阳台布局接包 C（采光量与不安全提示）；`Stats.snapshot(): Map<String, Int>` 供后续接线观测打点。
- 二阶后果：三包物理隔离、互不 import，单包改坏不会经引用链把另外两包带红；不可变快照让接线侧无需担心并发改状态。三阶后果：`Mark / Stage / Stats` 三件套在三包同构，后续第四个宿主状态机可照此模板，但按既有 siblingFree 口径不预先抽公共基类；三包公开简单名除 `PlinthSpec/PlinthState` 与既有 readingplinth 重名外（见 §3.2），与仓内其他宿主包无同包同名冲突，接线时仍应按全限定名引用。
- 回收面：三包踢脚高 / 离墙距、花瓣层数 / 墨淡、出挑深度 / 栏高参数都在 Host 内内存持有，不落盘；后续若要跨会话保留，应另起持久化件，不要在本 Host 内引入 IO。包 A 的 [0,150] 踢脚高、[0,60] 离墙距、150/60 满档基准、0.5/0.5 权重、0.3 贴墙阈值，包 B 的 [1,9] 层数、[0,1] 墨淡、0.7/0.3 权重、0.25 糊片阈值，包 C 的 [0,800] 出挑、[0,400] 栏高、800 满档基准、100 不安全阈值，都是 companion 常量，接线侧不应在外部复刻一份数值口径。

### 5.2 反例与边界

1. 空数据：包 A 未设踢脚高落 Empty，先到的 `SetGap` 进入空态不崩；包 B 未设花瓣层数落 Empty，先到的 `SetLightness` 进入空态；包 C 未设出挑落 Empty，先到的 `SetRail` 进入空态；三包都不留空白态、不抛异常。
2. 越界与非法入参：包 A 踢脚高双向钳到 [0,150]、离墙距双向钳到 [0,60]；包 B 层数双向钳到 [1,9]、墨淡双向钳到 [0,1]；包 C 出挑双向钳到 [0,800]、栏高双向钳到 [0,400]；NaN / Infinite 浮点输入拒入落 Failed，其后事件一律 REJECTED。`Stage.Failed` 枚举保留，由非有限浮点输入触发。
3. 重复与一次性：三包同参重复提交记幂等并早退，状态不变；钳制 / 贴墙 / 糊片 / 不安全类计数只在成功路径记一次，不在每次 publish 重复累加；降级标记 `degraded` 一次性置位，只有 `Reset` 或重建 Host 才清。
4. 阈值边界：包 A 防潮裕度恰为 0.3 不贴墙（严格小于）；包 B 层次感恰为 0.25 不糊片（严格小于）；包 C 栏高恰为 100 不判不安全（严格小于）。测试分别覆盖边界两侧。
5. 除零与负量迂回：三包折算分母均为 companion 常量且满档 > 0，无除零面；公式结果为负时由 `coerceIn(0, 1)` 钳 0，即便未来放开输入域也不会产出负值。
6. 能力回落：包 A 防潮裕度按踢脚高与离墙距一维线性折算，不承担地面湿度、墙体返潮与通风条件；包 B 层次感按层数与墨淡一维线性折算，不承担绢料厚薄、走笔方向与叠墨干湿；包 C 采光量按出挑深度一维折算，不承担朝向、檐口遮挡与时段日照；不安全判定只看栏高，不承担栏杆杆件间距与 material 强度。

### 5.3 认知成本

- 本单延续既有 HostState/HostAction 口径，每包再加 `Mark`（事件处置标记）、`Stage`（宿主显式状态）、`Stats`（只读累计）三件套；三包枚举各自独立声明，前缀区分。
- 命名澄清：`Stats` 各包只取自己的统计子集——包 A 无 mushy / unsafe 键位，包 B 无 snugAgainstWall / unsafe 键位，包 C 无 snugAgainstWall / mushy 键位；缺省键位恒为 0 不是漏实现，接线读 Stats 时勿误读为「应有非零值」。
- 概念数量可控：每包一个 Host 迁移器、一份 Model 数据契约、一份 Stats，上手只需理解「事件进、快照出」一条主线。各包 `degraded` 是一次性置位的降级标记，复位只走 Reset 或重建 Host，不在常规事件里清零。
- 同名提示：本批 `PlinthSpec / PlinthState` 与既有 `readingplinth` 包短名重名（§3.2），后续若在同文件同时引用两包类型，必须用全限定名或显式 import 消歧；新增成员时不要在三包之间复制粘贴符号名。

## 6. 未验证项

- 编译：未验证，待云端 CI（green-next）。本地未跑 `gradlew` / `gradle` / `javac` / `kotlinc`，未污染工作区与缓存。
- 单测运行：42 条 `@Test` 未在本地执行通过，待云端 CI 跑全量单测后确认；本报告不采信自评，验收代理将独立重算每条判据。
- 壳层接线：三包公开状态机暂无生产调用方，待后续接线单。
- 未执行任何 git 写操作：未 add / commit / push / restore。

## 7. 交接

- 待壳层接线：`ShelfplinthHost` / `InklotusHost` / `ReadingbalconyHost` 及各自 State/Stats 公开符号暂无外部引用，建议接线单点名为书架踢脚防潮域、墨荷层次域、阅读阳台采光安全域；接线单应给 `check-orphan-entries.py` 补 `--roots core/src/main/java/io/legado/app/core/host` 复扫，避免重蹈「写完没人调」三绿事故。
- 观察项（非本单缺陷）：`check-orphan-entries.py` 默认根不含 `core/host` 新子目录，新层写码期间孤儿闸对本层天然失明，建议主控在闸配置里补 host 根目录。
- 跨模块问题记录：包 A 踢脚高与离墙距、包 B 层数与墨淡、包 C 出挑与栏高均由壳层注入，Host 不自取布局；钳制与阈值口径都在本包内收口，壳层不要再另立一套防潮 / 层次 / 采光算法。
- 同名提示：`PlinthSpec / PlinthState` 与 readingplinth 重名，跨包引用务必核对全限定名；其余短名已核三包之外无代码符号命中。

## 8. 新发现问题

- `PlinthSpec / PlinthState` 短名与既有 `readingplinth` 包重名（已处置）：契约点名要求这两个短名，三包同包隔离、互不 import，编译期不冲突；已在 §3.2/§7 记录消歧要求，后续同文件双包引用必须走全限定名。是否在下一批把本包短名改为 `PlinthPlinthSpec` 之类以彻底去重，待主控裁。
- 孤儿闸对 core/host 新层天然失明（已入队）：`check-orphan-entries.py` 默认根为 astro/host/render 旧路径，本单三包 18 个公开符号在默认口径下不被扫描；接线单复扫时需显式补 `--roots core/src/main/java/io/legado/app/core/host`。
- 三包 Stats 键位互不相同（已处置）：snugAgainstWallCount / mushyCount / unsafeCount 分属三包，接线观测打点时须按包取键，缺省键为 0；本单未抽公共 Stats 基类，避免过度抽象。
- 包 B 层数为 Int、墨淡为 Float，折算处已显式 `toFloat()`（已处置）：后续若再增 Int 字段参与浮点折算，须沿用同一显式转换口径，避免 Int/Float 混算踩编译坑。

## 9. 回执

域: core/host/{shelfplinth,inklotus,readingbalcony}
未验证: 编译+单测，待 green-next
state: 待验
RECEIPT: W456 | 新建 12 | 测试 42 条 | 判废 0 | 对照组 0
