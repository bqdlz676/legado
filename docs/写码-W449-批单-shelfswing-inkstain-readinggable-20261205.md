# 写码-W449-批单-shelfswing-inkstain-readinggable-20261205

## 1. 范围

`core/src/main/java/io/legado/app/core/host/` 下新建三包纯 JVM 状态机：`shelfswing`（书架翻板翻转阻力与锁止）、`inkstain`（纸上墨点扩散半径与透背）、`readinggable`（山墙读书位头顶余量与碰头）；每包 Model / Host / Stats 三件生产件 + 一件 Test，共 12 个文件。

- 依赖面：仅 Kotlin 标准库 + kotlin.math（包 A / 包 B 用 `min`，包 C 不取 math）+ org.junit；未 import android / androidx / java.io / java.nio，未取系统时钟，三包互不 import，也未 import core/host 其他子包。
- 避让：未触碰 core/host 其他子目录、core/text/layout、core/bubble、core/chronicle、core/a2、app/src/main/java/io/legado/app/help/{artifact,bubble}、.gitignore、app/src/main/assets、core/render/ForceLayout.kt、既有 docs。
- 未本地编译（未跑 gradlew / gradle / javac / kotlinc），未做任何 git 写操作（未 add / commit / push / restore）。

### 1.1 件清单与物理行数

生产件：

1. `shelfswing/ShelfswingModel.kt`（72 行）：`SwingSpec(flipDeg, bookKg)`、`SwingState(spec, resistance, latch)`、`ShelfswingEvent`（SetFlip / SetWeight / Reset）、`ShelfswingMark`、`ShelfswingStage`。
2. `shelfswing/ShelfswingHost.kt`（249 行）：`dispatch(event): SwingState`；可读字段 `state / stage / reason / lastMark / stats`。
3. `shelfswing/ShelfswingStats.kt`（35 行）：事件总数、拒数、clamped / latch / idempotent、成功数；`snapshot(): Map<String, Int>`；`companion object { val Empty }`。
4. `inkstain/InkstainModel.kt`（72 行）：`StainSpec(dropRadiusMm, absorb)`、`StainState(spec, spread, bleedThrough)`、`InkstainEvent`（SetDrop / SetAbsorb / Reset）、`InkstainMark`、`InkstainStage`。
5. `inkstain/InkstainHost.kt`（246 行）：`dispatch(event): StainState`；可读字段同上。
6. `inkstain/InkstainStats.kt`（35 行）：事件总数、拒数、clamped / bleedThrough / idempotent、成功数；快照 + Empty。
7. `readinggable/ReadinggableModel.kt`（72 行）：`GableSpec(gableHeightDp, seatHeightDp)`、`GableState(spec, headroom, bump)`、`ReadinggableEvent`（SetGable / SetSeat / Reset）、`ReadinggableMark`、`ReadinggableStage`。
8. `readinggable/ReadinggableHost.kt`（242 行）：`dispatch(event): GableState`；可读字段同上。
9. `readinggable/ReadinggableStats.kt`（35 行）：事件总数、拒数、clamped / bump / idempotent、成功数；快照 + Empty。

测试件：

10. `shelfswing/ShelfswingHostTest.kt`（157 行，14 条 `@Test`）。
11. `inkstain/InkstainHostTest.kt`（157 行，14 条 `@Test`）。
12. `readinggable/ReadinggableHostTest.kt`（145 行，13 条 `@Test`）。

物理行合计 1517；测试合计 41 条 `@Test`；无 `@Ignore`，无占位断言。

## 2. 契约（判据编号 ↔ 文件:行）

### 2.1 包 A shelfswing（书架翻板）

- 判据①（flipDeg 钳到 [0, 90]，越界计 clamped）：`ShelfswingHost.kt:127-128`（越界判定 → `coerceIn(FLIP_MIN, FLIP_MAX)`）；常量 `FLIP_MIN = 0f` / `FLIP_MAX = 90f` 见 `27/30`。
- 判据②（bookKg 钳到 [0, 20]，越界计 clamped）：`ShelfswingHost.kt:172-173`（越界判定 → `coerceIn(WEIGHT_MIN, WEIGHT_MAX)`）；常量 `WEIGHT_MIN = 0f` / `WEIGHT_MAX = 20f` 见 `33/36`。
- 判据③（resistance = min(1, bookKg/15 × (flipDeg/90))，钳到 [0, 1]）：`recomputeResistance` `212-214`（折算 raw `213`，`min(RESISTANCE_MAX, raw.coerceIn(0, RESISTANCE_MAX))` `214`）；`WEIGHT_BASE = 15f`、`FLIP_BASE = 90f`、`RESISTANCE_MAX = 1f` 见 `39/42/45`。
- 判据④（resistance > 0.7 时 latch=true，计 latch）：锁止置位 `132/177`（`resistance > LATCH_RESISTANCE`）；计数与标记 `136-141/186-191`；阈值 `LATCH_RESISTANCE = 0.7f` 见 `48`。
- 判据⑤（同 flip+weight 幂等计 idempotent）：SetFlip `120-125`，SetWeight `165-170`；同参重复提交早退记 `idempotentCount`、标记 `IDEMPOTENT`，不重算状态、不重复累加锁止 / 钳制计数。
- 判据⑥（Ready / Degraded(有 clamped/latch) / Empty(未设翻角) / Failed）：`refreshStage` `217-225`；Empty 分支 `222`；Degraded 分支 `223`；降级置位 `137/142`。

### 2.2 包 B inkstain（纸上墨渍）

- 判据①（dropRadiusMm 钳到 [0.2, 8]，越界计 clamped）：`InkstainHost.kt:124-125`（越界判定 → `coerceIn(DROP_MIN, DROP_MAX)`）；常量 `DROP_MIN = 0.2f` / `DROP_MAX = 8f` 见 `27/30`。
- 判据②（absorb 钳到 [0, 1]，越界计 clamped）：`InkstainHost.kt:169-170`（越界判定 → `coerceIn(ABSORB_MIN, ABSORB_MAX)`）；常量 `ABSORB_MIN = 0f` / `ABSORB_MAX = 1f` 见 `33/36`。
- 判据③（spread = min(1, dropRadiusMm × (1 + absorb) / 8)，钳到 [0, 1]）：`recomputeSpread` `209-211`（折算 raw `210`，`min(SPREAD_MAX, raw.coerceIn(0, SPREAD_MAX))` `211`）；`SPREAD_DIVISOR = 8f`、`SPREAD_MAX = 1f` 见 `39/42`。
- 判据④（dropRadiusMm × (1 + absorb) > 5 时 bleedThrough=true，计 bleedThrough）：透背置位 `129/174`（`dropRadiusMm * (1f + absorb) > BLEED_THRESHOLD`）；计数与标记 `133-138/178-183`；阈值 `BLEED_THRESHOLD = 5f` 见 `45`。
- 判据⑤（同 drop+absorb 幂等计 idempotent）：SetDrop `117-122`，SetAbsorb `162-167`；同参重复提交早退记 `idempotentCount`、标记 `IDEMPOTENT`。
- 判据⑥（Ready / Degraded(有 clamped/bleedThrough) / Empty(未设墨点) / Failed）：`refreshStage` `214-222`；Empty 分支 `219`；Degraded 分支 `220`；降级置位 `134/138`。

### 2.3 包 C readinggable（阅读山墙）

- 判据①（gableHeightDp 钳到 [200, 600]，越界计 clamped）：`ReadinggableHost.kt:120-121`（越界判定 → `coerceIn(GABLE_MIN, GABLE_MAX)`）；常量 `GABLE_MIN = 200f` / `GABLE_MAX = 600f` 见 `26/29`。
- 判据②（seatHeightDp 钳到 [40, 120]，越界计 clamped）：`ReadinggableHost.kt:165-166`（越界判定 → `coerceIn(SEAT_MIN, SEAT_MAX)`）；常量 `SEAT_MIN = 40f` / `SEAT_MAX = 120f` 见 `32/35`。
- 判据③（headroom = (gableHeightDp - seatHeightDp) / gableHeightDp，钳到 [0, 1]，负数钳 0）：`recomputeHeadroom` `205-207`（折算 raw `206`，`raw.coerceIn(0f, HEADROOM_MAX)` `207`）；`HEADROOM_MAX = 1f` 见 `38`。
- 判据④（headroom < 0.35 时 bump=true，计 bump）：碰头置位 `125/170`（`headroom < BUMP_HEADROOM`）；计数与标记 `129-134/174-179`；阈值 `BUMP_HEADROOM = 0.35f` 见 `41`。
- 判据⑤（同 gable+seat 幂等计 idempotent）：SetGable `113-118`，SetSeat `158-163`；同参重复提交早退记 `idempotentCount`、标记 `IDEMPOTENT`。
- 判据⑥（Ready / Degraded(有 clamped/bump) / Empty(未设山墙) / Failed）：`refreshStage` `210-218`；Empty 分支 `215`；Degraded 分支 `216`；降级置位 `130/134`。

## 3. 查重记录（五层）

### 3.1 目录层

命令：
```
find core/src app/src -type d \( -name shelfswing -o -name inkstain -o -name readinggable \)
```
输出：
```
core/src/main/java/io/legado/app/core/host/inkstain
core/src/main/java/io/legado/app/core/host/readinggable
core/src/main/java/io/legado/app/core/host/shelfswing
core/src/test/java/io/legado/app/core/host/inkstain
core/src/test/java/io/legado/app/core/host/readinggable
core/src/test/java/io/legado/app/core/host/shelfswing
```
仅命中本单新建的三个 main 目录 + 三个 test 目录；开工前已实测三 main 目录不存在。

### 3.2 类名层

命令：
```
grep -rnE 'class (ShelfswingHost|ShelfswingStats|InkstainHost|InkstainStats|ReadinggableHost|ReadinggableStats)\b|(data )?class (SwingSpec|SwingState|StainSpec|StainState|GableSpec|GableState)\b|enum class (ShelfswingMark|ShelfswingStage|InkstainMark|InkstainStage|ReadinggableMark|ReadinggableStage)\b' core/src app/src | grep -vE '/(shelfswing|inkstain|readinggable)/'
```
输出：空（grep 退出码 1）；本单三包之外无同名 class / enum 声明。

### 3.3 符号层

命令（逐个新公开符号，core/src + app/src，排除本单三包目录）：
```
grep -rnE '\b(SwingSpec|SwingState|StainSpec|StainState|GableSpec|GableState|ShelfswingEvent|ShelfswingMark|ShelfswingStage|ShelfswingHost|ShelfswingStats|InkstainEvent|InkstainMark|InkstainStage|InkstainHost|InkstainStats|ReadinggableEvent|ReadinggableMark|ReadinggableStage|ReadinggableHost|ReadinggableStats)\b' core/src app/src | grep -vE '/(shelfswing|inkstain|readinggable)/'
```
输出：空（grep 退出码 1）；三包 `*Event / *Mark / *Stage / *Host / *Stats` 与 `Swing / Stain / Gable` 短名在三包之外无代码符号命中。

### 3.4 已入库层（HEAD）

命令：
```
git ls-tree -r --name-only HEAD | grep -E 'shelfswing|inkstain|readinggable'
```
输出：空（0 行，grep 退出码 1）；本单 12 个文件在 HEAD 中不存在。

### 3.5 远支层（origin/green）

命令：
```
git ls-tree -r --name-only origin/green | grep -E 'shelfswing|inkstain|readinggable'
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
过程备注：首次整批驱动 100s 超时（rc=124），改后台长时限一次跑完，rc=0，未谎报 PASS。Host / Test 文件头已加显式同包 import；枚举条目各占一行；`when` 分支体两条语句均包 `{ }`；未 import 不存在的顶层函数；非有限判定用 `x.isNaN() || x.isInfinite()`；无 `minByOrNull` / `maxByOrNull`；Stats 全部为 data class，未手写 `copy/equals/hashCode/toString`；无 Int×Long、Int/Float 混算（折算处常量与操作数均为 Float）；命名参数与 data class 字段逐字一致；`data object` 事件在测试中写作 `XxxEvent.Reset`，不带括号。

### 4.2 core 纯净度（六个目录分包各跑一次）

命令：
```
python3 data_scripts/check-core-purity.py core/src/main/java/io/legado/app/core/host/shelfswing
python3 data_scripts/check-core-purity.py core/src/main/java/io/legado/app/core/host/inkstain
python3 data_scripts/check-core-purity.py core/src/main/java/io/legado/app/core/host/readinggable
python3 data_scripts/check-core-purity.py core/src/test/java/io/legado/app/core/host/shelfswing
python3 data_scripts/check-core-purity.py core/src/test/java/io/legado/app/core/host/inkstain
python3 data_scripts/check-core-purity.py core/src/test/java/io/legado/app/core/host/readinggable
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
12 件全部 IN-BAND：Model 有效行 29、Stats 有效行 21、Host 有效行 170-173、Test 有效行 126-137；物理行均远低于 600 行单文件上限（最大 249 行）。

## 5. 三节自检

### 5.1 二阶三阶影响

- 直接效果：三包各自产出不可变状态快照（`SwingState` / `StainState` / `GableState`）与事件封闭集合，Host 是纯迁移器；视觉 / 壳层只消费快照、把动作翻译成事件，不能就地改状态。
- 谁将来消费：书架翻板排版接包 A（翻转阻力与锁止提示），纸面墨渍渲染接包 B（扩散半径与透背提示），山墙读书位布局接包 C（头顶余量与碰头提示）；`Stats.snapshot(): Map<String, Int>` 供后续接线观测打点。
- 二阶后果：三包物理隔离、互不 import，单包改坏不会经引用链把另外两包带红；不可变快照让接线侧无需担心并发改状态。三阶后果：`Mark / Stage / Stats` 三件套在三包同构，后续第四个宿主状态机可照此模板，但按既有 siblingFree 口径不预先抽公共基类；三包公开简单名与仓内其他宿主包无同包同名冲突（见 §3.2/§3.3），接线时仍应按全限定名引用。
- 回收面：三包翻角 / 书重、墨点 / 吸墨性、山墙高 / 坐高参数都在 Host 内内存持有，不落盘；后续若要跨会话保留，应另起持久化件，不要在本 Host 内引入 IO。包 A 的 [0,90] 翻角、[0,20] 书重、15 满载基准、90 满角基准、0.7 锁止阈值，包 B 的 [0.2,8] 半径、[0,1] 吸墨性、8 扩散分母、5 透背阈值，包 C 的 [200,600] 山墙高、[40,120] 坐高、0.35 碰头阈值，都是 companion 常量，接线侧不应在外部复刻一份数值口径。

### 5.2 反例与边界

1. 空数据：包 A 未设翻角落 Empty，先到的 `SetWeight` 被拒不崩；包 B 未设墨点落 Empty，先到的 `SetAbsorb` 被拒；包 C 未设山墙落 Empty，先到的 `SetSeat` 被拒；三包都不留空白态、不抛异常。
2. 越界与非法入参：包 A 翻角双向钳到 [0,90]、书重双向钳到 [0,20]；包 B 半径双向钳到 [0.2,8]、吸墨性双向钳到 [0,1]；包 C 山墙高双向钳到 [200,600]、坐高双向钳到 [40,120]；NaN / Infinite 输入拒入落 Failed，其后事件一律 REJECTED。`Stage.Failed` 枚举保留，由非有限浮点输入触发。
3. 重复与一次性：三包同参重复提交记幂等并早退，状态不变；钳制 / 锁止 / 透背 / 碰头类计数只在成功路径记一次，不在每次 publish 重复累加；降级标记 `degraded` 一次性置位，只有 `Reset` 或重建 Host 才清。
4. 阈值边界：包 A 阻力恰为 0.7 不锁止（严格大于）；包 B 半径 × (1+吸墨性) 恰为 5 不透背（严格大于）；包 C 余量恰为 0.35 不碰头（严格小于）。测试分别覆盖边界两侧。
5. 除零与负余量迂回：包 C 山墙高钳后 ≥200，余量分母不可能为 0；余量公式结果为负时由 `coerceIn(0, 1)` 钳 0，不会产出负余量。包 A / 包 B 折算分母均为 companion 常量，无除零面。
6. 能力回落：包 A 阻力按书重与翻角一维线性折算，不承担板轴摩擦、板面形变与书封外凸；包 B 扩散按半径与吸墨性一维线性折算，不承担纸纹走向、墨量含水率与叠墨渗透；包 C 余量按山墙高与坐高一维折算，不承担坐姿身高差、低头幅度与帽饰高度。

### 5.3 认知成本

- 本单延续既有 HostState/HostAction 口径，每包再加 `Mark`（事件处置标记）、`Stage`（宿主显式状态）、`Stats`（只读累计）三件套；三包枚举各自独立声明，前缀区分。
- 命名澄清：`Stats` 各包只取自己的统计子集——包 A 无 bleedThrough / bump 键位，包 B 无 latch / bump 键位，包 C 无 latch / bleedThrough 键位；缺省键位恒为 0 不是漏实现，接线读 Stats 时勿误读为「应有非零值」。
- 概念数量可控：每包一个 Host 迁移器、一份 Model 数据契约、一份 Stats，上手只需理解「事件进、快照出」一条主线。各包 `degraded` 是一次性置位的降级标记，复位只走 Reset 或重建 Host，不在常规事件里清零。
- 同名提示：本批 `SwingSpec / StainSpec / GableSpec` 短名已核仓内无跨包同名（§3.3）；后续新增成员时不要在三包之间复制粘贴符号名，跨包引用务必核对全限定名。

## 6. 未验证项

- 编译：未验证，待云端 CI（green-next）。本地未跑 `gradlew` / `gradle` / `javac` / `kotlinc`，未污染工作区与缓存。
- 单测运行：41 条 `@Test` 未在本地执行通过，待云端 CI 跑全量单测后确认；本报告不采信自评，验收代理将独立重算每条判据。
- 壳层接线：三包公开状态机暂无生产调用方，待后续接线单。
- 未执行任何 git 写操作：未 add / commit / push / restore。

## 7. 交接

- 待壳层接线：`ShelfswingHost` / `InkstainHost` / `ReadinggableHost` 及各自 State/Stats 公开符号暂无外部引用，建议接线单点名为书架翻板阻力域、纸面墨渍扩散域、山墙读书位余量域；接线单应给 `check-orphan-entries.py` 补 `--roots core/src/main/java/io/legado/app/core/host` 复扫，避免重蹈「写完没人调」三绿事故。
- 观察项（非本单缺陷）：`check-orphan-entries.py` 默认根不含 `core/host` 新子目录，新层写码期间孤儿闸对本层天然失明，建议主控在闸配置里补 host 根目录。
- 跨模块问题记录：包 A 的翻角与书重、包 B 的半径与吸墨性、包 C 的山墙高与坐高均由壳层注入，Host 不自取布局；钳制与阈值口径都在本包内收口，壳层不要再另立一套阻力 / 扩散 / 余量算法。
- 同名提示：本批短名已核三包之外无代码符号命中；后续若在同文件同时引用两包类型，必须用全限定名或显式 import 消歧。

## 8. 新发现问题

- 包 C `bump` 分支在给定钳制区间内当前不可达（待裁）：山墙高 ∈ [200,600]、坐高 ∈ [40,120]，余量最小值为 (200-120)/200 = 0.40，恒 ≥ 碰头阈值 0.35，公开事件无法使 `headroom < 0.35`；判据④的置位、计数、标记与 Degraded 分支已按规格完整保留，测试以「最差工况余量 0.40 不碰头」锁下界。是否下调阈值或放宽坐高上限，待主控裁。
- 孤儿闸对 core/host 新层天然失明（已入队）：`check-orphan-entries.py` 默认根为 astro/host/render 旧路径，本单三包 18 个公开符号在默认口径下不被扫描；接线单复扫时需显式补 `--roots core/src/main/java/io/legado/app/core/host`。
- 三包 Stats 键位互不相同（已处置）：latchCount / bleedThroughCount / bumpCount 分属三包，接线观测打点时须按包取键，缺省键为 0；本单未抽公共 Stats 基类，避免过度抽象。

## 9. 回执

域: core/host/{shelfswing,inkstain,readinggable}
未验证: 编译+单测，待 green-next
state: 待验
RECEIPT: W449 | 新建 12 | 测试 41 条 | 判废 0 | 对照组 0
