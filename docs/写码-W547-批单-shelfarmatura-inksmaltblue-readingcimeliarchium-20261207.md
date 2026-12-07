# 写码-W547-批单-shelfarmatura-inksmaltblue-readingcimeliarchium-20261207

## 1. 范围

本单新建三包纯 JVM 状态机，共 12 件（每包 Model / Host / Stats 三件生产件 + 一件 Test）：

- 包 A `shelfarmatura`（承重骨架：按骨架构件数与节点刚度算骨架完整度与是否缺件）。
- 包 B `inksmaltblue`（钴玻璃蓝：按玻璃粉粗细与油量算透明蓝深度与是否沉底）。
- 包 C `readingcimeliarchium`（珍藏库：按珍本数与温湿控制档算长储安全度与是否受潮）。

- 依赖面：仅 Kotlin 标准库 + `kotlin.math.min` + org.junit；未 import android / androidx / java.io / java.nio，未取系统时钟；三包互不 import，也未 import core/host 其他子包。
- 避让：未触碰 core/host 其他子目录、core/text/layout、core/bubble、core/chronicle、core/a2、app/src/main 与 app/src/test 的 help 目录、.gitignore、assets、既有 docs。
- 未本地编译（未跑 gradlew / gradle / javac / kotlinc），未做任何 git 写操作（未 add / commit / push / restore）。

### 1.1 件清单与物理行数

生产件：

1. `shelfarmatura/ShelfarmaturaModel.kt`（72 行）：`ArmaturaSpec(memberCount, nodeStiffness)`、`ArmaturaState(spec, integrity, missingMember)`、`ShelfarmaturaEvent`（SetMembers / SetStiffness / Reset）、`ShelfarmaturaMark`、`ShelfarmaturaStage`。
2. `shelfarmatura/ShelfarmaturaHost.kt`（253 行）：`dispatch(event): ArmaturaState`；可读字段 `state / stage / reason / lastMark / stats`。
3. `shelfarmatura/ShelfarmaturaStats.kt`（38 行）：事件总数、拒数、非法数、clamped / missing / idempotent、成功数；`snapshot(): Map<String, Int>`；`companion object { val Empty }`。
4. `inksmaltblue/InksmaltblueModel.kt`（72 行）：`SmaltblueSpec(glassGrain, oilLoad)`、`SmaltblueState(spec, depth, settling)`、`InksmaltblueEvent`（SetGrain / SetOil / Reset）、`InksmaltblueMark`、`InksmaltblueStage`。
5. `inksmaltblue/InksmaltblueHost.kt`（254 行）：`dispatch(event): SmaltblueState`；可读字段同上。
6. `inksmaltblue/InksmaltblueStats.kt`（38 行）：事件总数、拒数、非法数、clamped / settling / idempotent、成功数；快照 + Empty。
7. `readingcimeliarchium/ReadingcimeliarchiumModel.kt`（72 行）：`CimeliarchiumSpec(rareVolumes, climateTier)`、`CimeliarchiumState(spec, safety, damp)`、`ReadingcimeliarchiumEvent`（SetVolumes / SetClimate / Reset）、`ReadingcimeliarchiumMark`、`ReadingcimeliarchiumStage`。
8. `readingcimeliarchium/ReadingcimeliarchiumHost.kt`（244 行）：`dispatch(event): CimeliarchiumState`；可读字段同上。
9. `readingcimeliarchium/ReadingcimeliarchiumStats.kt`（38 行）：事件总数、拒数、非法数、clamped / damp / idempotent、成功数；快照 + Empty。

测试件：

10. `shelfarmatura/ShelfarmaturaHostTest.kt`（158 行，14 条 `@Test`）。
11. `inksmaltblue/InksmaltblueHostTest.kt`（158 行，14 条 `@Test`）。
12. `readingcimeliarchium/ReadingcimeliarchiumHostTest.kt`（157 行，14 条 `@Test`）。

物理行合计 1554；`@Test` 共 42 条；无 `@Ignore`，无占位断言。

## 2. 契约（判据编号 ↔ 文件:行）

### 2.1 包 A shelfarmatura（承重骨架）

- 判据①（memberCount 钳到 [3, 60]，越界计 clamped）：`ShelfarmaturaHost.kt:132`（clamped 判定）、`:133`（`coerceIn(MEMBER_MIN, MEMBER_MAX)`）；常量 `MEMBER_MIN = 3` / `MEMBER_MAX = 60` 见 `:27` / `:30`。
- 判据②（nodeStiffness 钳到 [0, 1]，越界计 clamped）：`ShelfarmaturaHost.kt:173`、`:174`；常量 `STIFF_MIN = 0f` / `STIFF_MAX = 1f` 见 `:33` / `:36`。
- 判据③（integrity = min(1, 构件/60×0.5 + 刚度×0.5)，钳到 [0,1]）：`recomputeIntegrity` `:198-201`（`memberPart` `:199`、`stiffnessPart` `:200`、`min(INTEGRITY_MAX, …coerceIn(INTEGRITY_MIN, INTEGRITY_MAX))` `:201`）；满档基准 `MEMBER_FULL = 60f` `:39`，权重 `MEMBER_WEIGHT = 0.5f` / `STIFFNESS_WEIGHT = 0.5f` 见 `:42` / `:45`。
- 判据④（memberCount < 6 时 missingMember=true，计 missingMember）：构件事件回读 `:138`；刚度事件计数路径 `:178`，闸门 `MISSING_MEMBER_GATE = 6` `:54`，`publish()` 状态落盘 `:249`。
- 判据⑤（同构件同刚度幂等，计 idempotent）：SetMembers `:125-127`，SetStiffness `:166-168`；同参重复提交早退记 `idempotentCount`、标记 `IDEMPOTENT`，不重算状态、不重复累加缺件 / 钳制计数。
- 判据⑥（Ready / Degraded(有 clamped/missingMember) / Empty(未设构件) / Failed）：`refreshStage` `:220-228`；Empty 分支 `:225`；Degraded 分支 `:226`；降级置位 `:140` / `:181` / `:186`。

### 2.2 包 B inksmaltblue（钴玻璃蓝）

- 判据①（glassGrain 钳到 [0, 1]，越界计 clamped）：`InksmaltblueHost.kt:133`、`:134`；常量 `GRAIN_MIN = 0f` / `GRAIN_MAX = 1f` 见 `:27` / `:30`。
- 判据②（oilLoad 钳到 [0, 1]，越界计 clamped）：`InksmaltblueHost.kt:174`、`:175`；常量 `OIL_MIN = 0f` / `OIL_MAX = 1f` 见 `:33` / `:36`。
- 判据③（depth = min(1, (1-粉度)×0.55 + 油量×0.45)，钳到 [0,1]）：`recomputeDepth` `:199-202`（`grainPart` `:200`、`oilPart` `:201`、`min(DEPTH_MAX, …coerceIn(DEPTH_MIN, DEPTH_MAX))` `:202`）；权重 `GRAIN_WEIGHT = 0.55f` / `OIL_WEIGHT = 0.45f` 见 `:39` / `:42`。
- 判据④（oilLoad > 0.75 时 settling=true，计 settling）：粉度事件回读 `:139`；油量事件计数路径 `:179`，闸门 `SETTLING_OIL_GATE = 0.75f` `:51`，`publish()` 状态落盘 `:250`。
- 判据⑤（同粉度同油量幂等，计 idempotent）：SetGrain `:126`，SetOil `:167`；同参重复提交早退记 `idempotentCount`、标记 `IDEMPOTENT`。
- 判据⑥（Ready / Degraded(clamped/settling) / Empty(未设玻璃粉) / Failed）：`refreshStage` `:225-228`；Empty 分支 `:226`；Degraded 分支 `:227`；降级置位 `:141` / `:182` / `:187`。

### 2.3 包 C readingcimeliarchium（珍藏库）

- 判据①（rareVolumes 钳到 [1, 300]，越界计 clamped）：`ReadingcimeliarchiumHost.kt:135`、`:136`；常量 `VOL_MIN = 1` / `VOL_MAX = 300` 见 `:27` / `:30`。
- 判据②（climateTier 钳到 [1, 5]，越界计 clamped）：`ReadingcimeliarchiumHost.kt:172`、`:173`；常量 `TIER_MIN = 1` / `TIER_MAX = 5` 见 `:33` / `:36`。
- 判据③（safety = min(1, 珍本/300×0.3 + 档位/5×0.7)，钳到 [0,1]）：`recomputeSafety` `:197-200`（`volumePart` `:198`（`volumes.toFloat() / VOL_FULL` 显式转 Float，避免 Int 整除截断）、`tierPart` `:199`（`tier.toFloat() / TIER_FULL`）、`min(SAFETY_MAX, …coerceIn(SAFETY_MIN, SAFETY_MAX))` `:200`）；满档基准 `VOL_FULL = 300f` / `TIER_FULL = 5f` 见 `:39` / `:45`，权重 `VOL_WEIGHT = 0.3f` / `TIER_WEIGHT = 0.7f` 见 `:42` / `:48`。
- 判据④（climateTier < 2 时 damp=true，计 damp）：珍本事件回读 `:141`；档位事件计数路径 `:177`，闸门 `DAMP_TIER_GATE = 2` `:57`，`publish()` 状态落盘 `:240`。
- 判据⑤（同珍本同档位幂等，计 idempotent）：SetVolumes `:128`，SetClimate `:165`；同参重复提交早退记 `idempotentCount`、标记 `IDEMPOTENT`。
- 判据⑥（Ready / Degraded(clamped/damp) / Empty(未设珍本) / Failed）：`refreshStage` `:223-226`；Empty 分支 `:224`；Degraded 分支 `:225`；降级置位 `:143` / `:184` / `:189`。

## 3. 查重记录（五层）

### 3.1 目录层

命令：
```
find core/src app/src -type d \( -name shelfarmatura -o -name inksmaltblue -o -name readingcimeliarchium \)
```
输出：
```
core/src/main/java/io/legado/app/core/host/inksmaltblue
core/src/main/java/io/legado/app/core/host/readingcimeliarchium
core/src/main/java/io/legado/app/core/host/shelfarmatura
core/src/test/java/io/legado/app/core/host/inksmaltblue
core/src/test/java/io/legado/app/core/host/readingcimeliarchium
core/src/test/java/io/legado/app/core/host/shelfarmatura
```
仅命中本单新建的三个 main 目录 + 三个 test 目录；开工前已实测三 main 目录不存在（`git ls-files` 与目录扫描均空）。

### 3.2 类名层

命令：
```
grep -rnE 'class (ShelfarmaturaHost|ShelfarmaturaStats|InksmaltblueHost|InksmaltblueStats|ReadingcimeliarchiumHost|ReadingcimeliarchiumStats)\b|(data )?class (ArmaturaSpec|ArmaturaState|SmaltblueSpec|SmaltblueState|CimeliarchiumSpec|CimeliarchiumState)\b|enum class (ShelfarmaturaMark|ShelfarmaturaStage|InksmaltblueMark|InksmaltblueStage|ReadingcimeliarchiumMark|ReadingcimeliarchiumStage)\b' core/src app/src | grep -vE '/(shelfarmatura|inksmaltblue|readingcimeliarchium)/'
```
输出：空（0 行，grep 退出码 1）；Host / Stats / Mark / Stage 与六个 Spec / State 短名在三包之外无同名 class / enum 声明。

### 3.3 符号层

命令（逐个新公开符号，core/src + app/src，排除本单三包目录）：
```
grep -rnE '\b(ArmaturaSpec|ArmaturaState|SmaltblueSpec|SmaltblueState|CimeliarchiumSpec|CimeliarchiumState|ShelfarmaturaEvent|ShelfarmaturaMark|ShelfarmaturaStage|ShelfarmaturaHost|ShelfarmaturaStats|InksmaltblueEvent|InksmaltblueMark|InksmaltblueStage|InksmaltblueHost|InksmaltblueStats|ReadingcimeliarchiumEvent|ReadingcimeliarchiumMark|ReadingcimeliarchiumStage|ReadingcimeliarchiumHost|ReadingcimeliarchiumStats)\b' core/src app/src | grep -vE '/(shelfarmatura|inksmaltblue|readingcimeliarchium)/'
```
输出：空（0 行，grep 退出码 1）；本包全部公开符号在三包之外无代码符号命中；`Armatura / Smaltblue / Cimeliarchium` 子串兜底扫描同样零命中。

### 3.4 已入库层（HEAD）

命令：
```
git ls-tree -r --name-only HEAD | grep -E 'shelfarmatura|inksmaltblue|readingcimeliarchium'
```
输出：空（0 行，grep 退出码 1）；本单 12 个文件在 HEAD（3ac581f1cb06eafdec3bf44444174e4b04d962a1）中不存在。

### 3.5 远支层（origin/green、origin/green-next）

命令：
```
git ls-tree -r --name-only origin/green | grep -E 'shelfarmatura|inksmaltblue|readingcimeliarchium'
git ls-tree -r --name-only origin/green-next | grep -E 'shelfarmatura|inksmaltblue|readingcimeliarchium'
```
输出：两支均空（0 行，grep 退出码 1）；本单三包路径在 `origin/green` 与 `origin/green-next`（e181e2c0cf57587d036485167a4875ee19c4482c）均不存在。

## 4. 闸末行原文

### 4.1 语法级预检（目录级口径，全仓口径留 CI）

命令（自写 `/tmp/w547_lint.py`，只扫本单 12 件，S1 括号配平 / S2 条件尾逗号 / S4 模板粘连汉字）：
```
python3 /tmp/w547_lint.py <12 个文件>
```
末行原文：
```
KOTLIN-LINT: PASS（12 个文件，目录级口径，全仓口径留 CI）
```
过程备注：未跑 `data_scripts/kotlin-syntax-lint.py` 主脚本；Host / Test 文件头已加显式同包 import；枚举条目各占一行；`when` 分支体为块 `{ }`；未 import 不存在的顶层函数；非有限判定用 `x.isNaN() || x.isInfinite()`；无 `minByOrNull` / `maxByOrNull`；Stats 全部为 data class，未手写 `copy/equals/hashCode/toString`；无 Int×Long、Int/Float 混算（包 C 折算处显式 `toFloat()`，常量与操作数均为 Float）；命名参数与 data class 字段逐字一致；`data object` 事件在测试中写作 `XxxEvent.Reset`，不带括号；伴生对象只放 `val Empty`，无嵌套 Builder。

### 4.2 core 纯净度（六个目录分包各跑一次）

命令：
```
python3 data_scripts/check-core-purity.py core/src/main/java/io/legado/app/core/host/shelfarmatura
python3 data_scripts/check-core-purity.py core/src/main/java/io/legado/app/core/host/inksmaltblue
python3 data_scripts/check-core-purity.py core/src/main/java/io/legado/app/core/host/readingcimeliarchium
python3 data_scripts/check-core-purity.py core/src/test/java/io/legado/app/core/host/shelfarmatura
python3 data_scripts/check-core-purity.py core/src/test/java/io/legado/app/core/host/inksmaltblue
python3 data_scripts/check-core-purity.py core/src/test/java/io/legado/app/core/host/readingcimeliarchium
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
python3 data_scripts/check-orphan-entries.py --roots core/src/main/java/io/legado/app/core/host/shelfarmatura core/src/main/java/io/legado/app/core/host/inksmaltblue core/src/main/java/io/legado/app/core/host/readingcimeliarchium --globs '*.kt' --list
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
12 件全部 IN-BAND：Model 有效行 29、Stats 有效行 23、Host 有效行 160-172、Test 有效行 138-139；物理行均远低于 600 行单文件上限（最大 254 行）。

## 5. 三节自检

### 5.1 二阶三阶影响

- 直接效果：三包各自产出不可变状态快照（`ArmaturaState` / `SmaltblueState` / `CimeliarchiumState`）与事件封闭集合，Host 是纯迁移器；视觉 / 壳层只消费快照、把动作翻译成事件，不能就地改状态。
- 谁将来消费：书架骨架排版接包 A（完整度与缺件提示），钴蓝色境渲染接包 B（蓝深度与沉底提示），书库珍藏布局接包 C（长储安全度与受潮提示）；`Stats.snapshot(): Map<String, Int>` 供后续接线观测打点。
- 二阶后果：三包物理隔离、互不 import，单包改坏不会经引用链把另外两包带红；不可变快照让接线侧无需担心并发改状态。三阶后果：`Mark / Stage / Stats` 三件套在三包同构，后续第四个宿主状态机可照此模板，但按既有 siblingFree 口径不预先抽公共基类；三包公开简单名与仓内其他宿主包无同包同名冲突，接线时仍应按全限定名引用。
- 回收面：三包构件 / 刚度、粉度 / 油量、珍本 / 档位参数都在 Host 内内存持有，不落盘；后续若要跨会话保留，应另起持久化件，不要在本 Host 内引入 IO。包 A 的 [3,60] 构件、[0,1] 刚度、60 满档基准、0.5/0.5 权重、6 件缺件闸门，包 B 的 [0,1] 粉度、[0,1] 油量、0.55/0.45 权重、0.75 沉底闸门，包 C 的 [1,300] 珍本、[1,5] 档位、300/5 满档基准、0.3/0.7 权重、2 档受潮闸门，都是 companion 常量，接线侧不应在外部复刻一份数值口径。

### 5.2 反例与边界

1. 空数据：包 A 未设构件落 Empty，先到的 `SetStiffness` 进入空态被拒不崩；包 B 未设玻璃粉落 Empty，先到的 `SetOil` 被拒；包 C 未设珍本落 Empty，先到的 `SetClimate` 被拒；三包都不留空白态、不抛异常。
2. 越界与非法入参：包 A 构件双向钳到 [3,60]、刚度双向钳到 [0,1]；包 B 粉度双向钳到 [0,1]、油量双向钳到 [0,1]；包 C 珍本双向钳到 [1,300]、档位双向钳到 [1,5]；NaN / Infinite 浮点输入拒入落 Failed（包 A 刚度、包 B 粉度 / 油量），其后事件一律 REJECTED。包 C 两个入参均为 Int，无非有限浮点面，`Failed` / `INVALID` / `failedCount` 作为保留位存在，恒 0，待壳层异常收口再接触发路径。
3. 重复与一次性：三包同参重复提交记幂等并早退，状态不变；钳制 / 缺件 / 沉底 / 受潮类计数只在成功路径记一次，不在每次 publish 重复累加；降级标记 `degraded` 一次性置位，只有 `Reset` 或重建 Host 才清。
4. 阈值边界：包 A 构件恰为 6 不缺件（严格小于）；包 B 油量恰为 0.75 不沉底（严格大于）；包 C 档位恰为 2 不受潮（严格小于）。测试分别覆盖边界两侧。
5. 除零与负量迂回：三包折算分母均为 companion 常量且满档 > 0，无除零面；公式结果为负时由 `coerceIn(0, 1)` 钳 0，即便未来放开输入域也不会产出负值。
6. 能力回落：包 A 完整度按构件与刚度一维线性折算，不承担材质强度、节点铆接与抗震工况；包 B 蓝深度按粉度与油量一维线性折算，不承担底料厚薄、研磨火候与存放年限；包 C 安全度按珍本与档位一维线性折算，不承担库房温湿实测曲线、防虫防火与书况；缺件 / 沉底 / 受潮判定均只看单一闸门条件，不做复合条件推断。

### 5.3 认知成本

- 本单延续既有 HostState/HostAction 口径，每包再加 `Mark`（事件处置标记）、`Stage`（宿主显式状态）、`Stats`（只读累计）三件套；三包枚举各自独立声明，前缀区分。
- 命名澄清：`Stats` 各包只取自己的统计子集——包 A 无 settling / damp 键位，包 B 无 missing / damp 键位，包 C 无 missing / settling 键位；缺省键位恒为 0 不是漏实现，接线读 Stats 时勿误读为「应有非零值」。
- 概念数量可控：每包一个 Host 迁移器、一份 Model 数据契约、一份 Stats，上手只需理解「事件进、快照出」一条主线。各包 `degraded` 是一次性置位的降级标记，复位只走 Reset 或重建 Host，不在常规事件里清零。
- 包 C 特别提示：`failedCount` / `ReadingcimeliarchiumMark.INVALID` / `ReadingcimeliarchiumStage.Failed` 在纯 Int 契约下无触发路径，属对称保留位；不要在包 C 测试里伪造非有限输入，也不要把恒 0 的非法数读成计数漏记。

## 6. 未验证项

- 编译：未验证，待云端 CI（green-next）。本地未跑 `gradlew` / `gradle` / `javac` / `kotlinc`，未污染工作区与缓存。
- 单测运行：42 条 `@Test` 未在本地执行通过，待云端 CI 跑全量单测后确认；本报告不采信自评，验收代理将独立重算每条判据。
- 壳层接线：三包公开状态机暂无生产调用方，待后续接线单。
- 未执行任何 git 写操作：未 add / commit / push / restore。

## 7. 交接

- 待壳层接线：`ShelfarmaturaHost` / `InksmaltblueHost` / `ReadingcimeliarchiumHost` 及各自 State/Stats 公开符号暂无外部引用，建议接线单点名为承重骨架域、钴玻璃蓝域、珍藏库长储域；接线单应给 `check-orphan-entries.py` 补 `--roots core/src/main/java/io/legado/app/core/host` 复扫，避免重蹈「写完没人调」三绿事故。
- 对照组：无；本单不覆盖、不 import、不改动任何既有契约。

## 8. 新发现问题

- 已观察：core/host 包数量继续增长，主题词近名撞车风险逐轮抬升；本单开工前已用 `git ls-files` + 目录扫描 + 子串兜底三层预检，未撞名。建议派单流程把这三层预检固化成前置脚本，把拦截从执行层前移到派单层，避免子代理开工后才停手返工。
- 待观察：包 C 这类纯 Int 状态机的 `Failed` 保留位暂无触发路径，后续若壳层引入「非法档位 / 超容量」等业务拒绝口径，应在 Host 内补统一的 `fail()` 收口，不要各包自造一套 INVALID 计数语义。

判废 0；对照组 0。
测试合计 42 条 @Test，三包各 14 条；无 @Ignore，无占位断言。

域: core/host/{shelfarmatura,inksmaltblue,readingcimeliarchium}
未验证: 编译+单测，待 green-next
state: 待验
RECEIPT: W547 | 新建 12 | 测试 42 条 | 判废 0 | 对照组 0
