# 写码-W450-批单-shelfledge-inkgranule-readingtransom-20261205

## 1. 范围

`core/src/main/java/io/legado/app/core/host/` 下新建三包纯 JVM 状态机：`shelfledge`（书架层板前缘压条的挡书率与塌边）、`inkgranule`（墨锭研磨颗粒的细腻度与是否需再研）、`readingtransom`（读书位上方气窗的通风量与吹动书页）；每包 Model / Host / Stats 三件生产件 + 一件 Test，共 12 个文件。

- 依赖面：仅 Kotlin 标准库 + kotlin.math（三包 Host 用 `min`）+ org.junit；未 import android / androidx / java.io / java.nio，未取系统时钟，三包互不 import，也未 import core/host 其他子包。
- 避让：未触碰 core/host 其他子目录、core/text/layout、core/bubble、core/chronicle、core/a2、app/src/main/java/io/legado/app/help/{artifact,bubble}、.gitignore、app/src/main/assets、core/render/ForceLayout.kt、既有 docs。
- 未本地编译（未跑 gradlew / gradle / javac / kotlinc），未做任何 git 写操作（未 add / commit / push / restore）。

### 1.1 件清单与物理行数

生产件：

1. `shelfledge/ShelfledgeModel.kt`（72 行）：`LedgeSpec(stripThickMm, bookWidthMm)`、`LedgeState(spec, holdRate, sags)`、`ShelfledgeEvent`（SetStrip / SetWidth / Reset）、`ShelfledgeMark`、`ShelfledgeStage`。
2. `shelfledge/ShelfledgeHost.kt`（249 行）：`dispatch(event): LedgeState`；可读字段 `state / stage / reason / lastMark / stats`。
3. `shelfledge/ShelfledgeStats.kt`（35 行）：事件总数、拒数、clamped / sag / idempotent、成功数；`snapshot(): Map<String, Int>`；`companion object { val Empty }`。
4. `inkgranule/InkgranuleModel.kt`（72 行）：`GranuleSpec(grindMin, glueRatio)`、`GranuleState(spec, fineness, grindMore)`、`InkgranuleEvent`（SetGrind / SetGlue / Reset）、`InkgranuleMark`、`InkgranuleStage`。
5. `inkgranule/InkgranuleHost.kt`（251 行）：`dispatch(event): GranuleState`；可读字段同上。
6. `inkgranule/InkgranuleStats.kt`（35 行）：事件总数、拒数、clamped / grindMore / idempotent、成功数；快照 + Empty。
7. `readingtransom/ReadingtransomModel.kt`（72 行）：`TransomSpec(ventHeightDp, windLevel)`、`TransomState(spec, draft, pageFlutter)`、`ReadingtransomEvent`（SetVent / SetWind / Reset）、`ReadingtransomMark`、`ReadingtransomStage`。
8. `readingtransom/ReadingtransomHost.kt`（245 行）：`dispatch(event): TransomState`；可读字段同上。
9. `readingtransom/ReadingtransomStats.kt`（35 行）：事件总数、拒数、clamped / flutter / idempotent、成功数；快照 + Empty。

测试件：

10. `shelfledge/ShelfledgeHostTest.kt`（158 行，14 条 `@Test`）。
11. `inkgranule/InkgranuleHostTest.kt`（167 行，15 条 `@Test`）。
12. `readingtransom/ReadingtransomHostTest.kt`（157 行，14 条 `@Test`）。

物理行合计 1548；测试合计 43 条 `@Test`；无 `@Ignore`，无占位断言。

## 2. 契约（判据编号 ↔ 文件:行）

### 2.1 包 A shelfledge（书架压条）

- 判据①（stripThickMm 钳到 [0.5, 6]，越界计 clamped）：`ShelfledgeHost.kt:124-125`（越界判定 → `coerceIn(STRIP_MIN, STRIP_MAX)`）；常量 `STRIP_MIN = 0.5f` / `STRIP_MAX = 6f` 见 `27/30`。
- 判据②（bookWidthMm 钳到 [80, 400]，越界计 clamped）：`ShelfledgeHost.kt:169-170`（越界判定 → `coerceIn(WIDTH_MIN, WIDTH_MAX)`）；常量 `WIDTH_MIN = 80f` / `WIDTH_MAX = 400f` 见 `33/36`。
- 判据③（holdRate = min(1, stripThickMm / bookWidthMm × 60)，钳到 [0, 1]）：`recomputeHoldRate` `209-215`（书宽未设兜底 `210-213`，折算 raw `214`，`min(HOLD_MAX, raw.coerceIn(0f, HOLD_MAX))` `215`）；`HOLD_MAX = 1f`、`HOLD_SCALE = 60f` 见 `39/42`。
- 判据④（holdRate < 0.08 时 sags=true，计 sags）：塌边置位 `129/174`（`holdRate < SAG_RATE`）；计数与标记 `133-140/181-187`；阈值 `SAG_RATE = 0.08f` 见 `45`。
- 判据⑤（同 strip+width 幂等计 idempotent）：SetStrip `117`，SetWidth `162`；同参重复提交早退记 `idempotentCount`、标记 `IDEMPOTENT`，不重算状态、不重复累加塌边 / 钳制计数。
- 判据⑥（Ready / Degraded(有 clamped/sags) / Empty(未设压条) / Failed）：`refreshStage` `218-225`；Empty 分支 `223`；Degraded 分支 `224`；降级置位 `132/137`。

### 2.2 包 B inkgranule（墨粒）

- 判据①（grindMin 钳到 [0, 60]，越界计 clamped）：`InkgranuleHost.kt:130-131`（越界判定 → `coerceIn(GRIND_MIN, GRIND_MAX)`）；常量 `GRIND_MIN = 0f` / `GRIND_MAX = 60f` 见 `27/30`。
- 判据②（glueRatio 钳到 [0, 0.5]，越界计 clamped）：`InkgranuleHost.kt:175-176`（越界判定 → `coerceIn(GLUE_MIN, GLUE_MAX)`）；常量 `GLUE_MIN = 0f` / `GLUE_MAX = 0.5f` 见 `33/36`。
- 判据③（fineness = min(1, grindMin/45 × 0.7 + glueRatio × 0.6)，钳到 [0, 1]）：`recomputeFineness` `215-217`（折算 raw `216`，`min(FINENESS_MAX, raw.coerceIn(0f, FINENESS_MAX))` `217`）；`GRIND_BASE = 45f`、`GRIND_WEIGHT = 0.7f`、`GLUE_WEIGHT = 0.6f` 见 `42/45/48`。
- 判据④（fineness < 0.5 时 grindMore=true，计 grindMore）：再研置位 `135/180`（`fineness < MORE_FINENESS`）；计数与标记 `138-145/183-189`；阈值 `MORE_FINENESS = 0.5f` 见 `51`。
- 判据⑤（同 grind+glue 幂等计 idempotent）：SetGrind `123`，SetGlue `168`；同参重复提交早退记 `idempotentCount`、标记 `IDEMPOTENT`。
- 判据⑥（Ready / Degraded(有 clamped/grindMore) / Empty(未设时长) / Failed）：`refreshStage` `220-227`；Empty 分支 `225`；Degraded 分支 `226`；降级置位 `133/138`。

### 2.3 包 C readingtransom（阅读气窗）

- 判据①（ventHeightDp 钳到 [80, 320]，越界计 clamped）：`ReadingtransomHost.kt:124-125`（越界判定 → `coerceIn(VENT_MIN, VENT_MAX)`）；常量 `VENT_MIN = 80f` / `VENT_MAX = 320f` 见 `27/30`。
- 判据②（windLevel 钳到 [0, 1]，越界计 clamped）：`ReadingtransomHost.kt:169-170`（越界判定 → `coerceIn(WIND_MIN, WIND_MAX)`）；常量 `WIND_MIN = 0f` / `WIND_MAX = 1f` 见 `33/36`。
- 判据③（draft = min(1, ventHeightDp/320 × windLevel)，钳到 [0, 1]）：`recomputeDraft` `209-211`（折算 raw `210`，`min(DRAFT_MAX, raw.coerceIn(0f, DRAFT_MAX))` `211`）；`VENT_BASE = 320f`、`DRAFT_MAX = 1f` 见 `42/39`。
- 判据④（draft > 0.6 时 pageFlutter=true，计 pageFlutter）：吹动置位 `129/174`（`draft > FLUTTER_DRAFT`）；计数与标记 `133-140/181-187`；阈值 `FLUTTER_DRAFT = 0.6f` 见 `45`。
- 判据⑤（同 vent+wind 幂等计 idempotent）：SetVent `117`，SetWind `162`；同参重复提交早退记 `idempotentCount`、标记 `IDEMPOTENT`。
- 判据⑥（Ready / Degraded(有 clamped/pageFlutter) / Empty(未设窗高) / Failed）：`refreshStage` `214-221`；Empty 分支 `219`；Degraded 分支 `220`；降级置位 `132/137`。

## 3. 查重记录（五层）

### 3.1 目录层

命令：
```
find core/src app/src -type d \( -name shelfledge -o -name inkgranule -o -name readingtransom \)
```
输出：
```
core/src/main/java/io/legado/app/core/host/inkgranule
core/src/main/java/io/legado/app/core/host/readingtransom
core/src/main/java/io/legado/app/core/host/shelfledge
core/src/test/java/io/legado/app/core/host/inkgranule
core/src/test/java/io/legado/app/core/host/readingtransom
core/src/test/java/io/legado/app/core/host/shelfledge
```
仅命中本单新建的三个 main 目录 + 三个 test 目录；开工前已实测三 main 目录不存在。

### 3.2 类名层

命令：
```
grep -rnE 'class (ShelfledgeHost|ShelfledgeStats|InkgranuleHost|InkgranuleStats|ReadingtransomHost|ReadingtransomStats)\b|(data )?class (LedgeSpec|LedgeState|GranuleSpec|GranuleState|TransomSpec|TransomState)\b|enum class (ShelfledgeMark|ShelfledgeStage|InkgranuleMark|InkgranuleStage|ReadingtransomMark|ReadingtransomStage)\b' core/src app/src | grep -vE '/(shelfledge|inkgranule|readingtransom)/'
```
输出：
```
core/src/main/java/io/legado/app/core/host/readingledge/ReadingledgeModel.kt:14:data class LedgeSpec(
core/src/main/java/io/legado/app/core/host/readingledge/ReadingledgeModel.kt:26:data class LedgeState(
```
命中说明：`LedgeSpec` / `LedgeState` 与既有 `readingledge` 包跨包同名；两包全限定名不同，Kotlin 合法，本包内已用显式同包 import 消歧。`GranuleSpec / GranuleState / TransomSpec / TransomState` 与三包 `*Host / *Stats / *Mark / *Stage` 在三包之外无同名 class / enum 声明。

### 3.3 符号层

命令（逐个新公开符号，core/src，排除本单三包目录）：
```
grep -rnE '\b(LedgeSpec|LedgeState|GranuleSpec|GranuleState|TransomSpec|TransomState|ShelfledgeEvent|ShelfledgeMark|ShelfledgeStage|ShelfledgeHost|ShelfledgeStats|InkgranuleEvent|InkgranuleMark|InkgranuleStage|InkgranuleHost|InkgranuleStats|ReadingtransomEvent|ReadingtransomMark|ReadingtransomStage|ReadingtransomHost|ReadingtransomStats)\b' core/src | grep -vE '/(shelfledge|inkgranule|readingtransom)/'
```
输出：仅 `readingledge` 包内对其自有 `LedgeSpec / LedgeState` 的 import 与引用（14 行，均属该包自循环，非跨包引用）；`app/src` 补扫同正则为空（grep 退出码 1）。三包其余符号在三包之外无代码符号命中。

### 3.4 已入库层（HEAD）

命令：
```
git ls-tree -r --name-only HEAD | grep -E 'shelfledge|inkgranule|readingtransom'
```
输出：空（0 行，grep 退出码 1）；本单 12 个文件在 HEAD 中不存在。

### 3.5 远支层（origin/green）

命令：
```
git ls-tree -r --name-only origin/green | grep -E 'shelfledge|inkgranule|readingtransom'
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
过程备注：整批一次跑完，rc=0，未谎报 PASS。Host / Test 文件头已加显式同包 import；枚举条目各占一行；`when` 分支体两条语句均包 `{ }`；未 import 不存在的顶层函数；非有限判定用 `x.isNaN() || x.isInfinite()`；无 `minByOrNull` / `maxByOrNull`；Stats 全部为 data class，未手写 `copy/equals/hashCode/toString`；无 Int×Long、Int/Float 混算（折算处常量与操作数均为 Float）；命名参数与 data class 字段逐字一致；`data object` 事件在测试中写作 `XxxEvent.Reset`，不带括号。

### 4.2 core 纯净度（六个目录分包各跑一次）

命令：
```
python3 data_scripts/check-core-purity.py core/src/main/java/io/legado/app/core/host/shelfledge
python3 data_scripts/check-core-purity.py core/src/main/java/io/legado/app/core/host/inkgranule
python3 data_scripts/check-core-purity.py core/src/main/java/io/legado/app/core/host/readingtransom
python3 data_scripts/check-core-purity.py core/src/test/java/io/legado/app/core/host/shelfledge
python3 data_scripts/check-core-purity.py core/src/test/java/io/legado/app/core/host/inkgranule
python3 data_scripts/check-core-purity.py core/src/test/java/io/legado/app/core/host/readingtransom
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
12 件全部 IN-BAND：Model 有效行 29、Stats 有效行 21、Host 有效行 171-175、Test 有效行 137-138；物理行均远低于 600 行单文件上限（最大 251 行）。

## 5. 三节自检

### 5.1 二阶三阶影响

- 直接效果：三包各自产出不可变状态快照（`LedgeState` / `GranuleState` / `TransomState`）与事件封闭集合，Host 是纯迁移器；视觉 / 壳层只消费快照、把动作翻译成事件，不能就地改状态。
- 谁将来消费：书架排版接包 A（压条挡书率与塌边提示），制墨 / 纸面质感接包 B（颗粒细腻度与再研提示），读书位布局接包 C（气窗通风量与吹动提示）；`Stats.snapshot(): Map<String, Int>` 供后续接线观测打点。
- 二阶后果：三包物理隔离、互不 import，单包改坏不会经引用链把另外两包带红；不可变快照让接线侧无需担心并发改状态。三阶后果：`Mark / Stage / Stats` 三件套在三包同构，后续第四个宿主状态机可照此模板，但按既有 siblingFree 口径不预先抽公共基类；三包公开简单名除包 A 的 `LedgeSpec / LedgeState` 与既有 readingledge 跨包同名外，其余无跨包同名冲突（见 §3.2/§3.3），接线时仍应按全限定名引用。
- 回收面：三包压条 / 书宽、时长 / 胶比、窗高 / 风力参数都在 Host 内内存持有，不落盘；后续若要跨会话保留，应另起持久化件，不要在本 Host 内引入 IO。包 A 的 [0.5,6] 压条、[80,400] 书宽、60 挡书倍率、0.08 塌边阈值，包 B 的 [0,60] 时长、[0,0.5] 胶比、45 满研基准、0.7 / 0.6 权重、0.5 再研阈值，包 C 的 [80,320] 窗高、[0,1] 风力、320 满窗基准、0.6 吹动阈值，都是 companion 常量，接线侧不应在外部复刻一份数值口径。

### 5.2 反例与边界

1. 空数据：包 A 未设压条落 Empty，先到的 `SetWidth` 被拒不崩；包 B 未设时长落 Empty，先到的 `SetGlue` 被拒；包 C 未设窗高落 Empty，先到的 `SetWind` 被拒；三包都不留空白态、不抛异常。
2. 越界与非法入参：包 A 压条双向钳到 [0.5,6]、书宽双向钳到 [80,400]；包 B 时长双向钳到 [0,60]、胶比双向钳到 [0,0.5]；包 C 窗高双向钳到 [80,320]、风力双向钳到 [0,1]；NaN / Infinite 输入拒入落 Failed，其后事件一律 REJECTED。`Stage.Failed` 枚举保留，由非有限浮点输入触发。
3. 阈值边界：包 A 挡书率恰为 0.08 不塌边（严格小于）；包 B 细腻度恰为 0.5 不再研（严格小于）；包 C 通风量恰为 0.6 不吹动（严格大于）。测试分别覆盖边界两侧与恰好命中的取值。
4. 重复与一次性：三包同参重复提交记幂等并早退，状态不变；钳制 / 塌边 / 再研 / 吹动类计数只在成功路径记一次，不在每次 publish 重复累加；降级标记 `degraded` 一次性置位，只有 `Reset` 或重建 Host 才清。
5. 除零与负量迂回：包 A 分母书宽在未设时兜底记 0，折算 guard 直接返回挡书率 0，不会产出 Infinity / NaN；包 B / 包 C 折算分母均为 companion 常量，无除零面。所有折算结果由 `coerceIn(0, 1)` 钳负量为 0。
6. 能力回落：包 A 挡书率按压条厚与书宽一维线性折算，不承担压条材质、层板倾角与书脊外凸；包 B 细腻度按时长与胶比一维线性折算，不承担墨锭质地、研墨水温与墨锭陈化；包 C 通风量按窗高与风力一维折算，不承担窗位朝向、温差对流与书页松紧。

### 5.3 认知成本

- 本单延续既有 HostState/HostAction 口径，每包再加 `Mark`（事件处置标记）、`Stage`（宿主显式状态）、`Stats`（只读累计）三件套；三包枚举各自独立声明，前缀区分。
- 命名澄清：`Stats` 各包只取自己的统计子集——包 A 无 grindMore / flutter 键位，包 B 无 sag / flutter 键位，包 C 无 sag / grindMore 键位；缺省键位恒为 0 不是漏实现，接线读 Stats 时勿误读为「应有非零值」。
- 概念数量可控：每包一个 Host 迁移器、一份 Model 数据契约、一份 Stats，上手只需理解「事件进、快照出」一条主线。各包 `degraded` 是一次性置位的降级标记，复位只走 Reset 或重建 Host，不在常规事件里清零。
- 同名提示：包 A `LedgeSpec / LedgeState` 与既有 readingledge 包跨包同名（§3.2）；后续若在同文件同时引用两包类型，必须用全限定名或显式 import 消歧，不要在三包之间复制粘贴符号名。

## 6. 未验证项

- 编译：未验证，待云端 CI（green-next）。本地未跑 `gradlew` / `gradle` / `javac` / `kotlinc`，未污染工作区与缓存。
- 单测运行：43 条 `@Test` 未在本地执行通过，待云端 CI 跑全量单测后确认；本报告不采信自评，验收代理将独立重算每条判据。
- 壳层接线：三包公开状态机暂无生产调用方，待后续接线单。
- 未执行任何 git 写操作：未 add / commit / push / restore。

## 7. 交接

- 待壳层接线：`ShelfledgeHost` / `InkgranuleHost` / `ReadingtransomHost` 及各自 State/Stats 公开符号暂无外部引用，建议接线单点名为书架压条挡书域、墨粒细腻度域、气窗通风域；接线单应给 `check-orphan-entries.py` 补 `--roots core/src/main/java/io/legado/app/core/host` 复扫，避免重蹈「写完没人调」三绿事故。
- 观察项（非本单缺陷）：`check-orphan-entries.py` 默认根不含 `core/host` 新子目录，新层写码期间孤儿闸对本层天然失明，建议主控在闸配置里补 host 根目录。
- 跨模块问题记录：包 A 的压条厚与书宽、包 B 的时长与胶比、包 C 的窗高与风力均由壳层注入，Host 不自取布局；钳制与阈值口径都在本包内收口，壳层不要再另立一套挡书 / 细腻度 / 通风算法。
- 同名提示：本批短名已核三包之外命中情况见 §3.2/§3.3；后续若在同文件同时引用两包类型，必须用全限定名或显式 import 消歧。

## 8. 新发现问题

- 包 A `LedgeSpec / LedgeState` 与既有 `readingledge` 包跨包同名（已处置）：全限定名不同、编译合法；本包内已显式同包 import，后续同文件并用两包类型时须全限定名消歧，禁止裸名混用。
- 孤儿闸对 core/host 新层天然失明（已入队）：`check-orphan-entries.py` 默认根为 astro/host/render 旧路径，本单三包 18 个公开符号在默认口径下不被扫描；接线单复扫时需显式补 `--roots core/src/main/java/io/legado/app/core/host`。
- 包 A 书宽未设时挡书率兜底记 0（已处置）：`recomputeHoldRate` 有除零 guard，先到压条、后到书宽的顺序下不会产出 Infinity / NaN；该兜底不是漏实现，接线侧不要误读为「书宽缺失被当成 80mm」。
- 三包 Stats 键位互不相同（已处置）：sagCount / grindMoreCount / flutterCount 分属三包，接线观测打点时须按包取键，缺省键为 0；本单未抽公共 Stats 基类，避免过度抽象。

## 9. 回执

域: core/host/{shelfledge,inkgranule,readingtransom}
未验证: 编译+单测，待 green-next
state: 待验
RECEIPT: W450 | 新建 12 | 测试 43 条 | 判废 0 | 对照组 0
