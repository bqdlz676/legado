# 写码-W546-批单-shelfarmilla-inkpalecadmium-readinggazophylacium-20261207

## 1. 范围

本单新建三包纯 JVM 状态机，共 12 件（每包 Model / Host / Stats 三件生产件 + 一件 Test）：

- 包 A `shelfarmilla`（环饰 armilla：按环径与箍数算饰带张力与是否松脱）。
- 包 B `inkpalecadmium`（淡镉黄 pale cadmium：按镉黄比例与调白量算明黄柔和度与是否发粉）。
- 包 C `readinggazophylacium`（藏宝室 gazophylacium：按柜匣数与锁检频率算取阅安全度与是否失守）。

- 依赖面：仅 Kotlin 标准库 + `kotlin.math.min` + org.junit；未 import android / androidx / java.io / java.nio，未取系统时钟；三包互不 import，也未 import core/host 其他子包。
- 避让：未触碰 core/host 其他子目录、core/text/layout、core/bubble、core/chronicle、core/a2、app help、assets、.gitignore、既有 docs。
- 未本地编译（未跑 gradlew / gradle / javac / kotlinc），未做任何 git 写操作（未 add / commit / push / restore）。

### 1.1 件清单与物理行数

生产件：

1. `shelfarmilla/ShelfarmillaModel.kt`（72 行）：`ArmillaSpec(ringDiameterMm, bandCount)`、`ArmillaState(spec, tension, loose)`、`ShelfarmillaEvent`（SetRing / SetBands / Reset）、`ShelfarmillaMark`、`ShelfarmillaStage`。
2. `shelfarmilla/ShelfarmillaHost.kt`（257 行）：`dispatch(event): ArmillaState`；可读字段 `state / stage / reason / lastMark / stats`。
3. `shelfarmilla/ShelfarmillaStats.kt`（35 行）：事件总数、拒数、clamped、loose、idempotent、成功数；`snapshot(): Map<String, Int>`；`companion object { val Empty }`。
4. `inkpalecadmium/InkpalecadmiumModel.kt`（72 行）：`PalecadmiumSpec(cadmiumRatio, whitening)`、`PalecadmiumState(spec, softness, pinkening)`、`InkpalecadmiumEvent`（SetCadmium / SetWhite / Reset）、`InkpalecadmiumMark`、`InkpalecadmiumStage`。
5. `inkpalecadmium/InkpalecadmiumHost.kt`（255 行）：`dispatch(event): PalecadmiumState`；可读字段同上。
6. `inkpalecadmium/InkpalecadmiumStats.kt`（35 行）：事件总数、拒数、clamped、pinkening、idempotent、成功数；快照 + Empty。
7. `readinggazophylacium/ReadinggazophylaciumModel.kt`（72 行）：`GazophylaciumSpec(chests, lockChecks)`、`GazophylaciumState(spec, safety, breached)`、`ReadinggazophylaciumEvent`（SetChests / SetChecks / Reset）、`ReadinggazophylaciumMark`、`ReadinggazophylaciumStage`。
8. `readinggazophylacium/ReadinggazophylaciumHost.kt`（246 行）：`dispatch(event): GazophylaciumState`；可读字段同上。
9. `readinggazophylacium/ReadinggazophylaciumStats.kt`（35 行）：事件总数、拒数、clamped、breached、idempotent、成功数；快照 + Empty。

测试件：

10. `shelfarmilla/ShelfarmillaHostTest.kt`（181 行，16 条 `@Test`）。
11. `inkpalecadmium/InkpalecadmiumHostTest.kt`（181 行，16 条 `@Test`）。
12. `readinggazophylacium/ReadinggazophylaciumHostTest.kt`（170 行，15 条 `@Test`）。

物理行合计 1611；`@Test` 共 47 条；无 `@Ignore`，无占位断言。

## 2. 契约（判据编号 ↔ 文件:行）

### 2.1 包 A shelfarmilla（环饰）

- 判据①（ringDiameterMm 钳到 [10, 240]，越界计 clamped）：`ShelfarmillaHost.kt:136`（clamped 判定）、`:137`（`coerceIn(RING_MIN, RING_MAX)`）；常量 `RING_MIN = 10f` / `RING_MAX = 240f` 见 `:27` / `:30`。
- 判据②（bandCount 钳到 [1, 12]，越界计 clamped）：`ShelfarmillaHost.kt:178`、`:179`；常量 `BAND_MIN = 1` / `BAND_MAX = 12` 见 `:33` / `:36`。
- 判据③（tension = min(1, 环径/240×0.45 + 箍数/12×0.55)，钳到 [0,1]）：`recomputeTension` `:218-222`（`ringPart` `:219`、`bandPart` `:220`（`bandCount.toFloat()` 显式转 Float，避免 Int 整除截断）、`min(1f, …coerceIn(TENSION_MIN, TENSION_MAX))` `:222`）；满档基准与权重常量 `:39` / `:42` / `:45` / `:48`。
- 判据④（bandCount < 2 时 loose=true，计 loose）：环径事件回读 `:142`（`rawBand != null` 守卫，箍数未设不判松脱）；箍数事件计数路径 `:183`，闸门 `LOOSE_BAND_GATE = 2` `:57`，`publish()` 状态落盘 `:253`。
- 判据⑤（同环径同箍数幂等，计 idempotent）：SetRing `:129`，SetBands `:171`；同参重复提交早退记 `idempotentCount`、标记 `IDEMPOTENT`，不重算状态、不重复累加松脱 / 钳制计数。
- 判据⑥（Ready / Degraded(有 clamped/loose) / Empty(未设环径) / Failed）：`refreshStage` `:225-231`；Empty 分支 `:230`；Degraded 分支 `:231`；降级置位 `:145` / `:150` / `:186` / `:191`。

### 2.2 包 B inkpalecadmium（淡镉黄）

- 判据①（cadmiumRatio 钳到 [0, 1]，越界计 clamped）：`InkpalecadmiumHost.kt:130`、`:131`；常量 `RATIO_MIN = 0f` / `RATIO_MAX = 1f` 见 `:27` / `:30`。
- 判据②（whitening 钳到 [0, 1]，越界计 clamped）：`InkpalecadmiumHost.kt:176`、`:177`；常量 `WHITE_MIN = 0f` / `WHITE_MAX = 1f` 见 `:33` / `:36`。
- 判据③（softness = min(1, 镉黄×0.65 + 调白×0.35)，钳到 [0,1]）：`recomputeSoftness` `:216-220`（`ratioPart` `:217`、`whitePart` `:218`、`min(SOFT_MAX, …coerceIn(SOFT_MIN, SOFT_MAX))` `:220`）；权重常量 `:39` / `:42`。
- 判据④（whitening > 0.7 时 pinkening=true，计 pinkening）：镉黄事件回读 `:136`（`rawWhite != null` 守卫，调白未设不判发粉）；调白事件计数路径 `:181`，闸门 `PINK_WHITE_GATE = 0.7f` `:51`，`publish()` 状态落盘 `:251`。
- 判据⑤（同镉黄同调白幂等，计 idempotent）：SetCadmium `:123`，SetWhite `:169`；同参重复提交早退记 `idempotentCount`、标记 `IDEMPOTENT`。
- 判据⑥（Ready / Degraded(clamped/pinkening) / Empty(未设镉黄) / Failed）：`refreshStage` `:223-229`；Empty 分支 `:228`；Degraded 分支 `:229`；降级置位 `:139` / `:144` / `:184` / `:189`。

### 2.3 包 C readinggazophylacium（藏宝室）

- 判据①（chests 钳到 [1, 96]，越界计 clamped）：`ReadinggazophylaciumHost.kt:132`、`:133`；常量 `CHEST_MIN = 1` / `CHEST_MAX = 96` 见 `:27` / `:30`。
- 判据②（lockChecks 钳到 [0, 16]，越界计 clamped）：`ReadinggazophylaciumHost.kt:174`、`:175`；常量 `CHECK_MIN = 0` / `CHECK_MAX = 16` 见 `:33` / `:36`。
- 判据③（safety = min(1, 柜匣/96×0.4 + 锁检/16×0.6)，钳到 [0,1]）：`recomputeSafety` `:214-218`（`chestPart` `:215`、`checkPart` `:216`（两处均 `toFloat()` 显式转 Float）、`min(SAFETY_MAX, …coerceIn(SAFETY_MIN, SAFETY_MAX))` `:218`）；满档基准与权重常量 `:39` / `:42` / `:45` / `:48`。
- 判据④（lockChecks < 3 时 breached=true，计 breached）：柜匣事件回读 `:138`（`rawCheck != null` 守卫，锁检未设不判失守）；锁检事件计数路径 `:179`，闸门 `BREACH_CHECK_GATE = 3` `:57`，`publish()` 状态落盘 `:242`。
- 判据⑤（同柜匣同锁检幂等，计 idempotent）：SetChests `:125`，SetChecks `:167`；同参重复提交早退记 `idempotentCount`、标记 `IDEMPOTENT`。
- 判据⑥（Ready / Degraded(clamped/breached) / Empty(未设柜匣) / Failed）：`refreshStage` `:221-227`；Empty 分支 `:226`；Degraded 分支 `:227`；降级置位 `:141` / `:146` / `:182` / `:187`。

## 3. 查重记录（五层）

### 3.1 目录层

命令：
```
find core/src app/src -type d \( -name shelfarmilla -o -name inkpalecadmium -o -name readinggazophylacium \)
```
输出：
```
core/src/main/java/io/legado/app/core/host/inkpalecadmium
core/src/main/java/io/legado/app/core/host/readinggazophylacium
core/src/main/java/io/legado/app/core/host/shelfarmilla
core/src/test/java/io/legado/app/core/host/inkpalecadmium
core/src/test/java/io/legado/app/core/host/readinggazophylacium
core/src/test/java/io/legado/app/core/host/shelfarmilla
```
仅命中本单新建的三个 main 目录 + 三个 test 目录；开工前已实测三 main 目录在 HEAD 与工作区均不存在（`git ls-files` / `git ls-tree` 与目录扫描均空）。

### 3.2 类名层

命令：
```
grep -rnE 'class (ShelfarmillaHost|ShelfarmillaStats|InkpalecadmiumHost|InkpalecadmiumStats|ReadinggazophylaciumHost|ReadinggazophylaciumStats)\b|(data )?class (ArmillaSpec|ArmillaState|PalecadmiumSpec|PalecadmiumState|GazophylaciumSpec|GazophylaciumState)\b|enum class (ShelfarmillaMark|ShelfarmillaStage|InkpalecadmiumMark|InkpalecadmiumStage|ReadinggazophylaciumMark|ReadinggazophylaciumStage)\b' core/src app/src | grep -vE '/(shelfarmilla|inkpalecadmium|readinggazophylacium)/'
```
输出：空（grep 退出码 1）。三包之外无同名 class / data class / enum class 声明。

### 3.3 符号层

命令（逐个新公开符号，core/src + app/src，排除本单三包目录）：
```
grep -rnE '\b(ArmillaSpec|ArmillaState|PalecadmiumSpec|PalecadmiumState|GazophylaciumSpec|GazophylaciumState|ShelfarmillaEvent|ShelfarmillaMark|ShelfarmillaStage|ShelfarmillaHost|ShelfarmillaStats|InkpalecadmiumEvent|InkpalecadmiumMark|InkpalecadmiumStage|InkpalecadmiumHost|InkpalecadmiumStats|ReadinggazophylaciumEvent|ReadinggazophylaciumMark|ReadinggazophylaciumStage|ReadinggazophylaciumHost|ReadinggazophylaciumStats)\b' core/src app/src | grep -vE '/(shelfarmilla|inkpalecadmium|readinggazophylacium)/'
```
输出：空（grep 退出码 1）。本单 20 个公开符号在三包之外无任何代码符号命中。

### 3.4 已入库层（HEAD）

命令：
```
git ls-tree -r --name-only HEAD | grep -E 'shelfarmilla|inkpalecadmium|readinggazophylacium'
```
输出：空（0 行，grep 退出码 1）；本单 12 个文件在 HEAD 中不存在。

### 3.5 远支层（origin/green、origin/green-next）

命令：
```
git ls-tree -r --name-only origin/green | grep -E 'shelfarmilla|inkpalecadmium|readinggazophylacium'
git ls-tree -r --name-only origin/green-next | grep -E 'shelfarmilla|inkpalecadmium|readinggazophylacium'
```
输出：两支均空（0 行，grep 退出码 1）；本单三包路径在 `origin/green`（a9e6ef930c57a001b617018aa03ba7d9f11caf20）与 `origin/green-next`（e181e2c0cf57587d036485167a4875ee19c4482c）均不存在。

## 4. 闸末行原文

### 4.1 语法级预检（目录级口径）

命令：
```
python3 /tmp/w546-lint.py <12 个文件>
```
末行原文：
```
KOTLIN-LINT: PASS（12 个文件）
```
过程备注：检查脚本只扫本单 12 个文件，S1 括号配平 / S2 if-while 条件尾逗号 / S4 字符串模板粘连汉字与 900 行硬顶，全仓口径留 CI。Host / Test 文件头已加显式同包 import；枚举条目各占一行；`when` 分支体为块 `{ }`；未 import 不存在的顶层函数；非有限判定用 `x.isNaN() || x.isInfinite()`；无 `minByOrNull` / `maxByOrNull`；Stats 全部为 data class，未手写 `copy/equals/hashCode/toString`；无 Int×Long、Int/Float 混算（包 A/C 箍数、柜匣、锁检折算处显式 `toFloat()`，常量与操作数均为 Float 或同型 Int）；命名参数与 data class 字段逐字一致；`data object` 事件在测试中写作 `XxxEvent.Reset`，不带括号；伴生对象只放 `val Empty`，无嵌套 Builder。

### 4.2 core 纯净度（六个目录分包各跑一次）

命令：
```
python3 data_scripts/check-core-purity.py core/src/main/java/io/legado/app/core/host/shelfarmilla
python3 data_scripts/check-core-purity.py core/src/main/java/io/legado/app/core/host/inkpalecadmium
python3 data_scripts/check-core-purity.py core/src/main/java/io/legado/app/core/host/readinggazophylacium
python3 data_scripts/check-core-purity.py core/src/test/java/io/legado/app/core/host/shelfarmilla
python3 data_scripts/check-core-purity.py core/src/test/java/io/legado/app/core/host/inkpalecadmium
python3 data_scripts/check-core-purity.py core/src/test/java/io/legado/app/core/host/readinggazophylacium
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

补充复扫（`--roots` 指向本单三个 main 目录、`--globs *.kt`，list 模式只列不拦）：
```
python3 data_scripts/check-orphan-entries.py --roots core/src/main/java/io/legado/app/core/host/shelfarmilla core/src/main/java/io/legado/app/core/host/inkpalecadmium core/src/main/java/io/legado/app/core/host/readinggazophylacium --globs '*.kt' --list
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
12 件全部 IN-BAND：Model 有效行 29、Stats 有效行 21、Host 有效行 164-174、Test 有效行 147-157；物理行均远低于 900 行单文件硬顶（最大 257 行）。

## 5. 三节自检

### 5.1 二阶三阶影响

- 直接效果：三包各自产出不可变状态快照（`ArmillaState` / `PalecadmiumState` / `GazophylaciumState`）与事件封闭集合，Host 是纯迁移器；视觉 / 壳层只消费快照、把动作翻译成事件，不能就地改状态。
- 谁将来消费：书架环饰排版接包 A（饰带张力与松脱提示），墨色画境渲染接包 B（柔和度与发粉提示），读书藏宝室布局接包 C（取阅安全度与失守提示）；`Stats.snapshot(): Map<String, Int>` 供后续接线观测打点。
- 二阶后果：三包物理隔离、互不 import，单包改坏不会经引用链把另外两包带红；不可变快照让接线侧无需担心并发改状态。三阶后果：`Mark / Stage / Stats` 三件套在三包同构，后续第四个宿主状态机可照此模板，但按既有 siblingFree 口径不预先抽公共基类；三包公开简单名经 §3.2 / §3.3 查重与仓内其他宿主包无同包同名冲突，接线时仍应按全限定名引用。
- 回收面：三包环径 / 箍数、镉黄 / 调白、柜匣 / 锁检参数都在 Host 内内存持有，不落盘；后续若要跨会话保留，应另起持久化件，不要在本 Host 内引入 IO。包 A 的 [10,240] 环径、[1,12] 箍数、240/12 满档基准、0.45/0.55 权重、2 箍松脱闸门，包 B 的 [0,1] 比例、[0,1] 调白、0.65/0.35 权重、0.7 发粉闸门，包 C 的 [1,96] 柜匣、[0,16] 锁检、96/16 满档基准、0.4/0.6 权重、3 次失守闸门，都是 companion 常量，接线侧不应在外部复刻一份数值口径。

### 5.2 反例与边界

1. 空数据：包 A 未设环径落 Empty，先到的 `SetBands` 进入空态被拒不崩；包 B 未设镉黄落 Empty，先到的 `SetWhite` 被拒；包 C 未设柜匣落 Empty，先到的 `SetChecks` 被拒；三包都不留空白态、不抛异常。
2. 越界与非法入参：包 A 环径双向钳到 [10,240]、箍数双向钳到 [1,12]；包 B 比例双向钳到 [0,1]、调白双向钳到 [0,1]；包 C 柜匣双向钳到 [1,96]、锁检双向钳到 [0,16]；包 A/B 的 NaN / Infinite 浮点输入拒入落 Failed，其后事件一律 REJECTED。包 C 两参均为 Int，无 NaN/Inf 输入面，`Stage.Failed` 与 `Mark.INVALID` 枚举保留以对齐四态契约，本包不构造触发路径。
3. 重复与一次性：三包同参重复提交记幂等并早退，状态不变；钳制 / 松脱 / 发粉 / 失守类计数只在成功路径记一次，不在每次 publish 重复累加；降级标记 `degraded` 一次性置位，只有 `Reset` 或重建 Host 才清。
4. 阈值边界：包 A 箍数恰为 2 不松脱（严格小于）；包 B 调白恰为 0.7 不发粉（严格大于）；包 C 锁检恰为 3 不失守（严格小于）。测试分别覆盖边界两侧。
5. 除零与负量迂回：三包折算分母均为 companion 常量且满档 > 0，无除零面；公式结果为负时由 `coerceIn(0, 1)` 钳 0，即便未来放开输入域也不会产出负值。
6. 能力回落：包 A 张力按环径与箍数一维线性折算，不考虑金属材质、镯体形变与佩戴松紧；包 B 柔和度按比例与调白一维线性折算，不考虑绢料厚薄、火候与存放年限；包 C 安全度按柜匣与锁检一维线性折算，不考虑匣体材质、值守人数与监控工况；松脱 / 发粉 / 失守判定均只看单一闸门条件，不做复合条件推断。

### 5.3 认知成本

- 本单延续既有 HostState/HostAction 口径，每包再加 `Mark`（事件处置标记）、`Stage`（宿主显式状态）、`Stats`（只读累计）三件套；三包枚举各自独立声明，前缀区分。
- 命名澄清：`Stats` 各包只取自己的统计子集——包 A 无 pinkening / breached 键位，包 B 无 loose / breached 键位，包 C 无 loose / pinkening 键位；缺省键位恒为 0 不是漏实现，接线读 Stats 时勿误读为「应有非零值」。
- 概念数量可控：每包一个 Host 迁移器、一份 Model 数据契约、一份 Stats，上手只需理解「事件进、快照出」一条主线。各包 `degraded` 是一次性置位的降级标记，复位只走 Reset 或重建 Host，不在常规事件里清零。
- 守卫口径提示：首参数事件到达时，次参数尚未设，此时次参数相关的 loose / pinkening / breached 一律不判（代码内以 `rawBand/rawWhite/rawCheck != null` 守卫）；避免把「未设次参数」误读成「次参数为 0 所以必然降级」。

## 6. 未验证项

- 编译：未验证，待云端 CI（green-next）。本地未跑 `gradlew` / `gradle` / `javac` / `kotlinc`，未污染工作区与缓存。
- 单测运行：47 条 `@Test` 未在本地执行通过，待云端 CI 跑全量单测后确认；本报告不采信自评，验收代理将独立重算每条判据。
- 壳层接线：三包公开状态机暂无生产调用方，待后续接线单。
- 未执行任何 git 写操作：未 add / commit / push / restore。

## 7. 交接

- 待壳层接线：`ShelfarmillaHost` / `InkpalecadmiumHost` / `ReadinggazophylaciumHost` 及各自 State/Stats 公开符号暂无外部引用，建议接线单点名为环饰张力域、淡镉黄柔和域、藏宝室安全域；接线单应给 `check-orphan-entries.py` 补 `--roots core/src/main/java/io/legado/app/core/host` 复扫，避免重蹈「写完没人调」三绿事故。
- 对照组：无。本单三包为全新命名，未覆盖、未 import、未改动任何既有契约。

## 8. 新发现问题

- host 包已 540+，主题词复用撞名风险持续存在；本单开工前已做 HEAD / 工作区 / 类名 / 符号 / 远支五层查重，三包名零命中。建议派单流程仍前置自动撞名预检，把拦截从执行层前移到派单层。
- 包 C 全 Int 参数无 Failed 触发源，但四态契约仍要求保留 `Stage.Failed` 与 `Mark.INVALID`；当前实现为保留枚举、不构造触发路径，属契约对齐而非缺漏。后续若给包 C 补输入域校验，应先与派单契约确认是否需要非有限 / 越界之外的失败入口。
- 本单 `/tmp/w546-lint.py` 为目录级 S1/S2/S4 临时预检脚本，未入仓；全仓语法口径仍以 CI 上的 `kotlin-syntax-lint.py` 为准。

判废 0；对照组 0。
测试合计 47 条 @Test，三包各 16 / 16 / 15 条；无 @Ignore，无占位断言。

域: core/host/{shelfarmilla,inkpalecadmium,readinggazophylacium}
未验证: 编译+单测，待 green-next
state: 待验
RECEIPT: W546 | 新建 12 | 测试 47 条 | 判废 0 | 对照组 0
