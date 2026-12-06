# 写码-W454-批单-shelfpedestal-inkcicada-readingveranda-20261205

## 1. 范围

`core/src/main/java/io/legado/app/core/host/` 下新建三包纯 JVM 状态机：`shelfpedestal`（书架座基座高与总重的稳定性、靠墙固定判定）、`inkcicada`（画中蝉笔压与墨湿的薄翼通透度、糊翼判定）、`readingveranda`（游廊廊深与栏杆高的挡风度、避风判定）；每包 Model / Host / Stats 三件生产件 + 一件 Test，共 12 个文件。

- 依赖面：仅 Kotlin 标准库 + kotlin.math（三包 Host 各用 `min`）+ org.junit；未 import android / androidx / java.io / java.nio，未取系统时钟，三包互不 import，也未 import core/host 其他子包。
- 避让：未触碰 core/host 其他子目录、core/text/layout、core/bubble、core/chronicle、core/a2、app/src/main/java/io/legado/app/help/{artifact,bubble}、.gitignore、app/src/main/assets、core/render/ForceLayout.kt、既有 docs。
- 未本地编译（未跑 gradlew / gradle / javac / kotlinc），未做任何 git 写操作（未 add / commit / push / restore）。

### 1.1 件清单与物理行数

生产件：

1. `shelfpedestal/ShelfpedestalModel.kt`（74 行）：`PedestalSpec(baseHeightMm, totalWeightKg)`、`PedestalState(spec, stability, anchorWall)`、`ShelfpedestalEvent`（SetBase / SetWeight / Reset）、`ShelfpedestalMark`、`ShelfpedestalStage`。
2. `shelfpedestal/ShelfpedestalHost.kt`（243 行）：`dispatch(event): PedestalState`；可读字段 `state / stage / reason / lastMark / stats`。
3. `shelfpedestal/ShelfpedestalStats.kt`（38 行）：事件总数、拒数、clamped / anchorWall / idempotent、成功数；`snapshot(): Map<String, Int>`；`companion object { val Empty }`。
4. `inkcicada/InkcicadaModel.kt`（74 行）：`CicadaSpec(brushPressure, inkWet)`、`CicadaState(spec, wingClarity, smeared)`、`InkcicadaEvent`（SetPressure / SetWet / Reset）、`InkcicadaMark`、`InkcicadaStage`。
5. `inkcicada/InkcicadaHost.kt`（236 行）：`dispatch(event): CicadaState`；可读字段同上。
6. `inkcicada/InkcicadaStats.kt`（38 行）：事件总数、拒数、clamped / smeared / idempotent、成功数；快照 + Empty。
7. `readingveranda/ReadingverandaModel.kt`（74 行）：`VerandaSpec(verandaDepthDp, railHeightDp)`、`VerandaState(spec, breezeBlock, sheltered)`、`ReadingverandaEvent`（SetDepth / SetRail / Reset）、`ReadingverandaMark`、`ReadingverandaStage`。
8. `readingveranda/ReadingverandaHost.kt`（233 行）：`dispatch(event): VerandaState`；可读字段同上。
9. `readingveranda/ReadingverandaStats.kt`（38 行）：事件总数、拒数、clamped / sheltered / idempotent、成功数；快照 + Empty。

测试件：

10. `shelfpedestal/ShelfpedestalHostTest.kt`（157 行，14 条 `@Test`）。
11. `inkcicada/InkcicadaHostTest.kt`（157 行，14 条 `@Test`）。
12. `readingveranda/ReadingverandaHostTest.kt`（156 行，14 条 `@Test`）。

物理行合计 1518；测试合计 42 条 `@Test`；无 `@Ignore`，无占位断言。

## 2. 契约（判据编号 ↔ 文件:行）

### 2.1 包 A shelfpedestal（书架座）

- 判据①（baseHeightMm 钳到 [40,300]，越界计 clamped）：`ShelfpedestalHost.kt:122-123`（越界判定 → `coerceIn(BASE_MIN, BASE_MAX)`）；常量 `BASE_MIN = 40f` / `BASE_MAX = 300f` 见 `28/31`。
- 判据②（totalWeightKg 钳到 [0,200]，越界计 clamped）：`ShelfpedestalHost.kt:161-162`（越界判定 → `coerceIn(WEIGHT_MIN, WEIGHT_MAX)`）；常量 `WEIGHT_MIN = 0f` / `WEIGHT_MAX = 200f` 见 `34/37`。
- 判据③（stability = min(1, baseHeightMm/300 × 0.4 + (1 - totalWeightKg/200) × 0.6)，钳到 [0,1]）：`recompute` `191-194`（折算 heightPart `192` / weightPart `193`，`min(STABILITY_MAX, …coerceIn(STABILITY_MIN, STABILITY_MAX))` `194`）；`BASE_FULL = 300f`、`WEIGHT_FULL = 200f`、`BASE_WEIGHT = 0.4f`、`WEIGHT_WEIGHT = 0.6f` 见 `40/43/46/49`。
- 判据④（stability < 0.45 时 anchorWall=true，计 anchorWall）：靠墙置位 `195`（`stability < ANCHOR_THRESHOLD`）；计数与标记 `138-141/176-179`；阈值 `ANCHOR_THRESHOLD = 0.45f` 见 `58`。
- 判据⑤（同 base+weight 幂等计 idempotent）：SetBase `125-128`，SetWeight `164-167`；同参重复提交早退记 `idempotentCount`、标记 `IDEMPOTENT`，不重算状态、不重复累加靠墙 / 钳制计数。
- 判据⑥（Ready / Degraded(有 clamped/anchorWall) / Empty(未设基座) / Failed）：`refreshStage` `211-219`；Empty 分支 `216`；Degraded 分支 `217`；降级置位 `135/139`。

### 2.2 包 B inkcicada（墨蝉）

- 判据①（brushPressure 钳到 [0,1]，越界计 clamped）：`InkcicadaHost.kt:116-117`（越界判定 → `coerceIn(PRESSURE_MIN, PRESSURE_MAX)`）；常量 `PRESSURE_MIN = 0f` / `PRESSURE_MAX = 1f` 见 `28/31`。
- 判据②（inkWet 钳到 [0,1]，越界计 clamped）：`InkcicadaHost.kt:155-156`（越界判定 → `coerceIn(WET_MIN, WET_MAX)`）；常量 `WET_MIN = 0f` / `WET_MAX = 1f` 见 `34/37`。
- 判据③（wingClarity = min(1, 1 - inkWet × 0.6 - brushPressure × 0.25)，钳到 [0,1]，负数钳 0）：`recompute` `185-187`（折算 raw `186`，`min(CLARITY_MAX, raw.coerceIn(CLARITY_MIN, CLARITY_MAX))` `187`）；`WET_COEF = 0.6f`、`PRESSURE_COEF = 0.25f`、`CLARITY_MIN = 0f`、`CLARITY_MAX = 1f` 见 `40/43/46/49`。
- 判据④（wingClarity < 0.35 时 smeared=true，计 smeared）：糊翼置位 `188`（`wingClarity < SMEAR_THRESHOLD`）；计数与标记 `132-135/170-173`；阈值 `SMEAR_THRESHOLD = 0.35f` 见 `52`。
- 判据⑤（同 pressure+wet 幂等计 idempotent）：SetPressure `119-122`，SetWet `158-161`；同参重复提交早退记 `idempotentCount`、标记 `IDEMPOTENT`。
- 判据⑥（Ready / Degraded(有 clamped/smeared) / Empty(未设笔压) / Failed）：`refreshStage` `204-212`；Empty 分支 `209`；Degraded 分支 `210`；降级置位 `129/133`。

### 2.3 包 C readingveranda（阅读游廊）

- 判据①（verandaDepthDp 钳到 [400,1600]，越界计 clamped）：`ReadingverandaHost.kt:113-114`（越界判定 → `coerceIn(DEPTH_MIN, DEPTH_MAX)`）；常量 `DEPTH_MIN = 400f` / `DEPTH_MAX = 1600f` 见 `28/31`。
- 判据②（railHeightDp 钳到 [80,400]，越界计 clamped）：`ReadingverandaHost.kt:152-153`（越界判定 → `coerceIn(RAIL_MIN, RAIL_MAX)`）；常量 `RAIL_MIN = 80f` / `RAIL_MAX = 400f` 见 `34/37`。
- 判据③（breezeBlock = min(1, railHeightDp / verandaDepthDp × 1.2)，钳到 [0,1]）：`recompute` `182-184`（折算 raw `183`，`min(BLOCK_MAX, raw.coerceIn(BLOCK_MIN, BLOCK_MAX))` `184`）；`BLOCK_FACTOR = 1.2f`、`BLOCK_MIN = 0f`、`BLOCK_MAX = 1f` 见 `40/43/46`。
- 判据④（breezeBlock > 0.6 时 sheltered=true，计 sheltered）：避风置位 `185`（`breezeBlock > SHELTER_THRESHOLD`）；计数与标记 `129-132/167-170`；阈值 `SHELTER_THRESHOLD = 0.6f` 见 `49`。
- 判据⑤（同 depth+rail 幂等计 idempotent）：SetDepth `116-119`，SetRail `155-158`；同参重复提交早退记 `idempotentCount`、标记 `IDEMPOTENT`。
- 判据⑥（Ready / Degraded(有 clamped/sheltered) / Empty(未设廊深) / Failed）：`refreshStage` `201-209`；Empty 分支 `206`；Degraded 分支 `207`；降级置位 `126/130`。

## 3. 查重记录（五层）

### 3.1 目录层

命令：
```
find core/src app/src -type d \( -name shelfpedestal -o -name inkcicada -o -name readingveranda \)
```
输出：
```
core/src/main/java/io/legado/app/core/host/inkcicada
core/src/main/java/io/legado/app/core/host/readingveranda
core/src/main/java/io/legado/app/core/host/shelfpedestal
core/src/test/java/io/legado/app/core/host/inkcicada
core/src/test/java/io/legado/app/core/host/readingveranda
core/src/test/java/io/legado/app/core/host/shelfpedestal
```
仅命中本单新建的三个 main 目录 + 三个 test 目录；开工前已实测三 main 目录不存在。

### 3.2 类名层

命令：
```
grep -rnE 'class (ShelfpedestalHost|ShelfpedestalStats|InkcicadaHost|InkcicadaStats|ReadingverandaHost|ReadingverandaStats)\b|(data )?class (PedestalSpec|PedestalState|CicadaSpec|CicadaState|VerandaSpec|VerandaState)\b|enum class (ShelfpedestalMark|ShelfpedestalStage|InkcicadaMark|InkcicadaStage|ReadingverandaMark|ReadingverandaStage)\b' core/src app/src | grep -vE '/(shelfpedestal|inkcicada|readingveranda)/'
```
输出：空（grep 退出码 1）；本单三包之外无同名 class / enum 声明。

### 3.3 符号层

命令（逐个新公开符号，core/src + app/src，排除本单三包目录）：
```
grep -rnE '\b(PedestalSpec|PedestalState|CicadaSpec|CicadaState|VerandaSpec|VerandaState|ShelfpedestalEvent|ShelfpedestalMark|ShelfpedestalStage|ShelfpedestalHost|ShelfpedestalStats|InkcicadaEvent|InkcicadaMark|InkcicadaStage|InkcicadaHost|InkcicadaStats|ReadingverandaEvent|ReadingverandaMark|ReadingverandaStage|ReadingverandaHost|ReadingverandaStats)\b' core/src app/src | grep -vE '/(shelfpedestal|inkcicada|readingveranda)/'
```
输出：空（grep 退出码 1）；三包 `*Event / *Mark / *Stage / *Host / *Stats` 与 `Pedestal / Cicada / Veranda` 短名在三包之外无代码符号命中。

### 3.4 已入库层（HEAD）

命令：
```
git ls-tree -r --name-only HEAD | grep -E 'shelfpedestal|inkcicada|readingveranda'
```
输出：空（0 行，grep 退出码 1）；本单 12 个文件在 HEAD 中不存在。

### 3.5 远支层（origin/green）

命令：
```
git ls-tree -r --name-only origin/green | grep -E 'shelfpedestal|inkcicada|readingveranda'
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
过程备注：首次整批驱动 280s 超时（rc=124），改后台 570s 长时限一次跑完，rc=0，未谎报 PASS。Host / Test 文件头已加显式同包 import；枚举条目各占一行；`when` 分支体两条语句均包 `{ }`；未 import 不存在的顶层函数；非有限判定用 `x.isNaN() || x.isInfinite()`；无 `minByOrNull` / `maxByOrNull`；Stats 全部为 data class，未手写 `copy/equals/hashCode/toString`；无 Int×Long、Int/Float 混算（折算处常量与操作数均为 Float）；命名参数与 data class 字段逐字一致；`data object` 事件在测试中写作 `XxxEvent.Reset`，不带括号；伴生对象只放 `val Empty`，无嵌套 Builder。

### 4.2 core 纯净度（六个目录分包各跑一次）

命令：
```
python3 data_scripts/check-core-purity.py core/src/main/java/io/legado/app/core/host/shelfpedestal
python3 data_scripts/check-core-purity.py core/src/main/java/io/legado/app/core/host/inkcicada
python3 data_scripts/check-core-purity.py core/src/main/java/io/legado/app/core/host/readingveranda
python3 data_scripts/check-core-purity.py core/src/test/java/io/legado/app/core/host/shelfpedestal
python3 data_scripts/check-core-purity.py core/src/test/java/io/legado/app/core/host/inkcicada
python3 data_scripts/check-core-purity.py core/src/test/java/io/legado/app/core/host/readingveranda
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
12 件全部 IN-BAND：Model 有效行 29、Stats 有效行 23、Host 有效行 163-167、Test 有效行 137-138；物理行均远低于 600 行单文件上限（最大 243 行）。

## 5. 三节自检

### 5.1 二阶三阶影响

- 直接效果：三包各自产出不可变状态快照（`PedestalState` / `CicadaState` / `VerandaState`）与事件封闭集合，Host 是纯迁移器；视觉 / 壳层只消费快照、把动作翻译成事件，不能就地改状态。
- 谁将来消费：书架基座排版接包 A（稳定性与靠墙固定提示），画中蝉墨法渲染接包 B（通透度与糊翼提示），回廊读书位布局接包 C（挡风度与避风提示）；`Stats.snapshot(): Map<String, Int>` 供后续接线观测打点。
- 二阶后果：三包物理隔离、互不 import，单包改坏不会经引用链把另外两包带红；不可变快照让接线侧无需担心并发改状态。三阶后果：`Mark / Stage / Stats` 三件套在三包同构，后续第四个宿主状态机可照此模板，但按既有 siblingFree 口径不预先抽公共基类；三包公开简单名与仓内其他宿主包无同包同名冲突（见 §3.2/§3.3），接线时仍应按全限定名引用。
- 回收面：三包基座高 / 总重、笔压 / 墨湿、廊深 / 栏杆高参数都在 Host 内内存持有，不落盘；后续若要跨会话保留，应另起持久化件，不要在本 Host 内引入 IO。包 A 的 [40,300] 基座高、[0,200] 总重、300/200 满档基准、0.4/0.6 权重、0.45 靠墙阈值，包 B 的 [0,1] 笔压 / 墨湿、0.6/0.25 扣减系数、0.35 糊翼阈值，包 C 的 [400,1600] 廊深、[80,400] 栏杆高、1.2 放大系数、0.6 避风阈值，都是 companion 常量，接线侧不应在外部复刻一份数值口径。

### 5.2 反例与边界

1. 空数据：包 A 未设基座落 Empty，先到的 `SetWeight` 进入空态不崩；包 B 未设笔压落 Empty，先到的 `SetWet` 进入空态；包 C 未设廊深落 Empty，先到的 `SetRail` 进入空态；三包都不留空白态、不抛异常。
2. 越界与非法入参：包 A 基座高双向钳到 [40,300]、总重双向钳到 [0,200]；包 B 笔压双向钳到 [0,1]、墨湿双向钳到 [0,1]；包 C 廊深双向钳到 [400,1600]、栏杆高双向钳到 [80,400]；NaN / Infinite 输入拒入落 Failed，其后事件一律 REJECTED。`Stage.Failed` 枚举保留，由非有限浮点输入触发。
3. 重复与一次性：三包同参重复提交记幂等并早退，状态不变；钳制 / 靠墙 / 糊翼 / 避风类计数只在成功路径记一次，不在每次 publish 重复累加；降级标记 `degraded` 一次性置位，只有 `Reset` 或重建 Host 才清。
4. 阈值边界：包 A 稳定性恰为 0.45 不靠墙（严格小于）；包 B 通透度恰为 0.35 不糊翼（严格小于）；包 C 挡风度恰为 0.6 不避风（严格大于）。测试分别覆盖边界两侧。
5. 除零与负量迂回：包 C 廊深钳后 ≥400，折算分母不可能为 0；挡风度公式结果为负时由 `coerceIn(0, 1)` 钳 0。包 B 通透度下限由 `coerceIn(0, 1)` 兜住，即便未来放开输入域也不会产出负值。包 A / 包 C 折算分母均为 companion 常量，无除零面。
6. 能力回落：包 A 稳定性按基座高与总重一维线性折算，不承担底座面积、重心偏移与地面不平；包 B 通透度按笔压与墨湿一维线性折算，不承担纸纹走笔、蝉翼绢料厚薄与叠墨层次；包 C 挡风度按廊深与栏杆高一维折算，不承担风向角、廊口朝向与檐口挑出长度。

### 5.3 认知成本

- 本单延续既有 HostState/HostAction 口径，每包再加 `Mark`（事件处置标记）、`Stage`（宿主显式状态）、`Stats`（只读累计）三件套；三包枚举各自独立声明，前缀区分。
- 命名澄清：`Stats` 各包只取自己的统计子集——包 A 无 smeared / sheltered 键位，包 B 无 anchorWall / sheltered 键位，包 C 无 anchorWall / smeared 键位；缺省键位恒为 0 不是漏实现，接线读 Stats 时勿误读为「应有非零值」。
- 概念数量可控：每包一个 Host 迁移器、一份 Model 数据契约、一份 Stats，上手只需理解「事件进、快照出」一条主线。各包 `degraded` 是一次性置位的降级标记，复位只走 Reset 或重建 Host，不在常规事件里清零。
- 同名提示：本批 `PedestalSpec / CicadaSpec / VerandaSpec` 短名已核仓内无跨包同名（§3.3）；后续新增成员时不要在三包之间复制粘贴符号名，跨包引用务必核对全限定名。

## 6. 未验证项

- 编译：未验证，待云端 CI（green-next）。本地未跑 `gradlew` / `gradle` / `javac` / `kotlinc`，未污染工作区与缓存。
- 单测运行：42 条 `@Test` 未在本地执行通过，待云端 CI 跑全量单测后确认；本报告不采信自评，验收代理将独立重算每条判据。
- 壳层接线：三包公开状态机暂无生产调用方，待后续接线单。
- 未执行任何 git 写操作：未 add / commit / push / restore。

## 7. 交接

- 待壳层接线：`ShelfpedestalHost` / `InkcicadaHost` / `ReadingverandaHost` 及各自 State/Stats 公开符号暂无外部引用，建议接线单点名为书架基座稳定性域、画中蝉墨法通透域、回廊读书位挡风域；接线单应给 `check-orphan-entries.py` 补 `--roots core/src/main/java/io/legado/app/core/host` 复扫，避免重蹈「写完没人调」三绿事故。
- 观察项（非本单缺陷）：`check-orphan-entries.py` 默认根不含 `core/host` 新子目录，新层写码期间孤儿闸对本层天然失明，建议主控在闸配置里补 host 根目录。
- 跨模块问题记录：包 A 的基座高与总重、包 B 的笔压与墨湿、包 C 的廊深与栏杆高均由壳层注入，Host 不自取布局；钳制与阈值口径都在本包内收口，壳层不要再另立一套稳定性 / 通透度 / 挡风度算法。
- 同名提示：本批短名已核三包之外无代码符号命中；后续若在同文件同时引用两包类型，必须用全限定名或显式 import 消歧。

## 8. 新发现问题

- 包 B 通透度「负数钳 0」在公开钳制域内不可达（已处置）：笔压、墨湿钳到 [0,1] 后，raw 最小为 1 - 0.6 - 0.25 = 0.15，不可能为负；`coerceIn(0, …)` 下限作为防御层保留，判据③字面口径未删减，测试锁下界 0.15。是否需要放宽输入域以触达负量，待主控裁。
- 孤儿闸对 core/host 新层天然失明（已入队）：`check-orphan-entries.py` 默认根为 astro/host/render 旧路径，本单三包 18 个公开符号在默认口径下不被扫描；接线单复扫时需显式补 `--roots core/src/main/java/io/legado/app/core/host`。
- 三包 Stats 键位互不相同（已处置）：anchorWallCount / smearedCount / shelteredCount 分属三包，接线观测打点时须按包取键，缺省键为 0；本单未抽公共 Stats 基类，避免过度抽象。
- 语法预检整批驱动易超时（已入队）：本单首次 280s 驱动 rc=124，后台 570s 才跑完；lint 全仓建索引一次成本偏高，后续批次建议直接后台长时限驱动，不要按 100s 口径估时。

## 9. 回执

域: core/host/{shelfpedestal,inkcicada,readingveranda}
未验证: 编译+单测，待 green-next
state: 待验
RECEIPT: W454 | 新建 12 | 测试 42 条 | 判废 0 | 对照组 0
