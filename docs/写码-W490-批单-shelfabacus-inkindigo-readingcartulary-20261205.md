# 写码-W490-批单-shelfabacus-inkindigo-readingcartulary-20261205

## 1. 范围

`core/src/main/java/io/legado/app/core/host/` 下新建三包纯 JVM 状态机：`shelfabacus`（书架柱顶板承托余量与翘曲判定）、`inkindigo`（靛青墨纯度与发灰判定）、`readingcartulary`（阅读档案室调阅效率与失序判定）；每包 Model / Host / Stats 三件生产件 + 一件 Test，共 12 个文件。

- 依赖面：仅 Kotlin 标准库（`kotlin.math.abs` / `kotlin.math.min`）+ org.junit；未 import android / androidx / java.io / java.nio，未取系统时钟，三包互不 import，也未 import core/host 其他子包。
- 避让：未触碰 core/host 其他子目录、core/text/layout、core/bubble、core/chronicle、core/a2、app/src/main/java/io/legado/app/help/{artifact,bubble}、.gitignore、app/src/main/assets、core/render/ForceLayout.kt、既有 docs。
- 未本地编译（未跑 gradlew / gradle / javac / kotlinc），未做任何 git 写操作（未 add / commit / push / restore）；新文件当前均为 untracked。

### 1.1 件清单与物理行数

生产件：

1. `shelfabacus/ShelfabacusModel.kt`（72 行）：`AbacusSpec(plateSpanMm, eaveMm)`、`AbacusState(spec, bearing, warped)`、`ShelfabacusEvent`（SetSpan / SetEave / Reset）、`ShelfabacusMark`、`ShelfabacusStage`。
2. `shelfabacus/ShelfabacusHost.kt`（248 行）：`dispatch(event): AbacusState`；可读字段 `state / stage / reason / lastMark / stats`。
3. `shelfabacus/ShelfabacusStats.kt`（35 行）：事件总数、拒数、clamped / warped / idempotent、成功数；`snapshot(): Map<String, Int>`；`companion object { val Empty }`。
4. `inkindigo/InkindigoModel.kt`（72 行）：`IndigoSpec(fermentRatio, limeRatio)`、`IndigoState(spec, purity, greyish)`、`InkindigoEvent`（SetFerment / SetLime / Reset）、`InkindigoMark`、`InkindigoStage`。
5. `inkindigo/InkindigoHost.kt`（250 行）：`dispatch(event): IndigoState`；可读字段同上。
6. `inkindigo/InkindigoStats.kt`（35 行）：事件总数、拒数、clamped / greyish / idempotent、成功数；快照 + Empty。
7. `readingcartulary/ReadingcartularyModel.kt`（72 行）：`CartularySpec(charterCount, indexDepth)`、`CartularyState(spec, retrieval, disordered)`、`ReadingcartularyEvent`（SetCharters / SetIndexDepth / Reset）、`ReadingcartularyMark`、`ReadingcartularyStage`。
8. `readingcartulary/ReadingcartularyHost.kt`（248 行）：`dispatch(event): CartularyState`；可读字段同上。
9. `readingcartulary/ReadingcartularyStats.kt`（35 行）：事件总数、拒数、clamped / disordered / idempotent、成功数；快照 + Empty。

测试件：

10. `shelfabacus/ShelfabacusHostTest.kt`（154 行，14 条 `@Test`）。
11. `inkindigo/InkindigoHostTest.kt`（156 行，14 条 `@Test`）。
12. `readingcartulary/ReadingcartularyHostTest.kt`（144 行，13 条 `@Test`）。

物理行合计 1521；测试合计 41 条 `@Test`；无 `@Ignore`，无占位断言。

## 2. 契约（判据编号 ↔ 文件:行）

### 2.1 包 A shelfabacus（书架柱顶板）

- 判据①（plateSpanMm 钳到 [80,400]，越界计 clamped）：`ShelfabacusHost.kt:127-128`（越界判定 → `coerceIn(SPAN_MIN, SPAN_MAX)`）；常量 `SPAN_MIN = 80f` / `SPAN_MAX = 400f` 见 `21/24`。
- 判据②（eaveMm 钳到 [0,120]，越界计 clamped）：`ShelfabacusHost.kt:169-170`（`e < EAVE_MIN || e > EAVE_MAX` → 归限）；常量 `EAVE_MIN = 0f` / `EAVE_MAX = 120f` 见 `27/30`。
- 判据③（bearing = min(1, 板宽/400×0.6 + 出檐/120×0.4)，钳到 [0,1]）：`recomputeBearing` `209-213`（板宽比 `211`，出檐比 `212`，`coerceIn(0f, BEARING_MAX)` `213`）；系数 `SPAN_BASE = 400f`、`EAVE_BASE = 120f`、`SPAN_WEIGHT = 0.6f`、`EAVE_WEIGHT = 0.4f`、上限 `BEARING_MAX = 1f` 见 `33/36/39/42/45`。
- 判据④（eaveMm > 90 时 warped=true，计 warped）：`warped` `133/174`；归集 `onSetSpan` `133`、`onSetEave` `174`；阈值 `WARP_THRESHOLD = 90f` 见 `48`。
- 判据⑤（同板宽同出檐幂等，计 idempotent）：`onSetSpan` `120`，`onSetEave` `162`；同参重复提交记 idempotentCount、标记 IDEMPOTENT。
- 判据⑥（Ready / Degraded(有 clamped/warped) / Empty(未设板宽) / Failed）：`refreshStage` `216-223`；Empty 分支 `220`；Degraded 分支 `221`；降级置位 `136-143/177-184`。

### 2.2 包 B inkindigo（靛青墨）

- 判据①（fermentRatio 钳到 [0,1]，越界计 clamped）：`InkindigoHost.kt:128-129`（越界判定 → `coerceIn(FERMENT_MIN, FERMENT_MAX)`）；常量 `FERMENT_MIN = 0f` / `FERMENT_MAX = 1f` 见 `22/25`。
- 判据②（limeRatio 钳到 [0,1]，越界计 clamped）：`InkindigoHost.kt:170-171`（`l < LIME_MIN || l > LIME_MAX` → 归限）；常量 `LIME_MIN = 0f` / `LIME_MAX = 1f` 见 `28/31`。
- 判据③（purity = min(1, 发酵×0.6 + (1-|石灰-0.4|/1.0)×0.4)，钳到 [0,1]）：`recomputePurity` `210-215`（发酵项 `212`，石灰偏离 `213`，石灰项 `214`，`coerceIn(0f, PURITY_MAX)` `215`）；常量 `LIME_IDEAL = 0.4f`、`LIME_SPAN = 1.0f`、`FERMENT_WEIGHT = 0.6f`、`LIME_WEIGHT = 0.4f`、上限 `PURITY_MAX = 1f` 见 `34/37/40/43/46`。
- 判据④（limeRatio > 0.8 时 greyish=true，计 greyish）：`greyish` `134/175`；归集 `onSetFerment` `134`、`onSetLime` `175`；阈值 `GREY_THRESHOLD = 0.8f` 见 `49`。
- 判据⑤（同发酵同石灰幂等，计 idempotent）：`onSetFerment` `121`，`onSetLime` `163`；同参重复提交记 idempotentCount、标记 IDEMPOTENT。
- 判据⑥（Ready / Degraded(有 clamped/greyish) / Empty(未设发酵) / Failed）：`refreshStage` `218-225`；Empty 分支 `222`；Degraded 分支 `223`；降级置位 `137-144/178-185`。

### 2.3 包 C readingcartulary（阅读档案室）

- 判据①（charterCount 钳到 [10,5000]，越界计 clamped）：`ReadingcartularyHost.kt:126-127`（越界判定 → `coerceIn(CHARTER_MIN, CHARTER_MAX)`）；常量 `CHARTER_MIN = 10` / `CHARTER_MAX = 5000` 见 `21/24`。
- 判据②（indexDepth 钳到 [1,6]，越界计 clamped）：`ReadingcartularyHost.kt:168-169`（`d < DEPTH_MIN || d > DEPTH_MAX` → 归限）；常量 `DEPTH_MIN = 1` / `DEPTH_MAX = 6` 见 `27/30`。
- 判据③（retrieval = min(1, 卷宗/5000×0.4 + 索引深/6.0×0.6)，钳到 [0,1]）：`recomputeRetrieval` `208-212`（卷宗项 `210`，索引项 `211`，`coerceIn(0f, RETRIEVAL_MAX)` `212`）；常量 `CHARTER_BASE = 5000f`、`DEPTH_BASE = 6.0f`、`CHARTER_WEIGHT = 0.4f`、`DEPTH_WEIGHT = 0.6f`、上限 `RETRIEVAL_MAX = 1f` 见 `33/36/39/42/45`。
- 判据④（indexDepth ≤ 1 且 charterCount > 1000 时 disordered=true，计 disordered）：`disordered` `132/173`；归集 `onSetCharters` `132`、`onSetIndexDepth` `173`；阈值 `DISORDER_DEPTH = 1`、`DISORDER_CHARTERS = 1000` 见 `48/51`。
- 判据⑤（同卷宗同索引幂等，计 idempotent）：`onSetCharters` `119`，`onSetIndexDepth` `161`；同参重复提交记 idempotentCount、标记 IDEMPOTENT。
- 判据⑥（Ready / Degraded(有 clamped/disordered) / Empty(未设卷宗) / Failed）：`refreshStage` `215-222`；Empty 分支 `219`；Degraded 分支 `220`；降级置位 `137-144/178-185`。

## 3. 查重记录（五层）

### 3.1 目录层

命令：
```
find core/src app/src -type d \( -name shelfabacus -o -name inkindigo -o -name readingcartulary \)
```
输出：
```
core/src/main/java/io/legado/app/core/host/inkindigo
core/src/main/java/io/legado/app/core/host/readingcartulary
core/src/main/java/io/legado/app/core/host/shelfabacus
core/src/test/java/io/legado/app/core/host/inkindigo
core/src/test/java/io/legado/app/core/host/readingcartulary
core/src/test/java/io/legado/app/core/host/shelfabacus
```
仅命中本单新建的三个 main 目录 + 三个 test 目录；开工前已实测三 main 目录不存在。

### 3.2 类名层

命令：
```
grep -rnE 'class (ShelfabacusHost|ShelfabacusStats|InkindigoHost|InkindigoStats|ReadingcartularyHost|ReadingcartularyStats)\b|(data )?class (AbacusSpec|AbacusState|IndigoSpec|IndigoState|CartularySpec|CartularyState)\b|enum class (ShelfabacusMark|ShelfabacusStage|InkindigoMark|InkindigoStage|ReadingcartularyMark|ReadingcartularyStage)\b' core/src app/src | grep -vE '/(shelfabacus|inkindigo|readingcartulary)/'
```
输出：空（grep 退出码 1）；本批 Host / Stats / Mark / Stage 及三个 Spec / State 类型在三包之外无同名声明。

### 3.3 符号层

命令（逐个新公开符号，core/src + app/src，排除本单三包目录）：
```
grep -rnE '\b(AbacusSpec|AbacusState|ShelfabacusEvent|ShelfabacusMark|ShelfabacusStage|ShelfabacusHost|ShelfabacusStats|IndigoSpec|IndigoState|InkindigoEvent|InkindigoMark|InkindigoStage|InkindigoHost|InkindigoStats|CartularySpec|CartularyState|ReadingcartularyEvent|ReadingcartularyMark|ReadingcartularyStage|ReadingcartularyHost|ReadingcartularyStats)\b' core/src app/src | grep -vE '/(shelfabacus|inkindigo|readingcartulary)/'
```
输出：空（grep 退出码 1）；本单 21 个类型简单名在三包之外无代码符号命中。

### 3.4 已入库层（HEAD）

命令：
```
git ls-tree -r --name-only HEAD | grep -E 'shelfabacus|inkindigo|readingcartulary'
```
输出：空（0 行，grep 退出码 1）；本单 12 个文件在 HEAD 中不存在。

### 3.5 远支层（origin/green）

命令：
```
git ls-tree -r --name-only origin/green | grep -E 'shelfabacus|inkindigo|readingcartulary'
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
过程备注：本批一次性批量跑通至 PASS；脚本全仓 kt 建档叠加 git 子命令抖动时曾在满槽并发下出现 rc=124 超时（既有记录），按预案可改逐文件驱动或调 S1/S2 配平函数复核，本批未触发超时。Host / Test 未引用不存在的顶层函数；枚举条目各占一行；`when` 分发为单表达式分支，分支体内多语句均带 `{ }`；未 import android / androidx / java.io / java.nio；无 `minByOrNull` / `maxByOrNull`；Stats 全部为 data class，未手写 `copy/equals/hashCode/toString`；无 Int×Long、Int/Float 混算（包 C 折算处显式 `toFloat()`）；命名参数与 data class 字段逐字一致；`data object` 事件在测试中写作 `XxxEvent.Reset`，不带括号；伴生对象内仅放 `val Empty`，无嵌套类。

### 4.2 core 纯净度（六个目录分包各跑一次）

命令：
```
python3 data_scripts/check-core-purity.py core/src/main/java/io/legado/app/core/host/shelfabacus
python3 data_scripts/check-core-purity.py core/src/main/java/io/legado/app/core/host/inkindigo
python3 data_scripts/check-core-purity.py core/src/main/java/io/legado/app/core/host/readingcartulary
python3 data_scripts/check-core-purity.py core/src/test/java/io/legado/app/core/host/shelfabacus
python3 data_scripts/check-core-purity.py core/src/test/java/io/legado/app/core/host/inkindigo
python3 data_scripts/check-core-purity.py core/src/test/java/io/legado/app/core/host/readingcartulary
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
备注：孤儿闸语料只扫 `app/src/main`，本层纯 JVM 契约尚未接壳层，测试引用不在其语料内；新层待接线符号均为契约件，非死链路，待接线单补 `--roots core/src/main/java/io/legado/app/core/host` 复扫。

### 4.4 行数预算

命令：
```
python3 data_scripts/check-line-budget.py <12 个文件>
```
末行原文：
```
LINE-BUDGET: DONE（12 件，超档 0；只报不拦，档位以派单 R 为准）
```
12 件全部 IN-BAND：Model 有效行 29、Host 有效行 165-170、Test 有效行 125-135；物理行均远低于 600 行单文件上限（最大 250 行）。

## 5. 三节自检

### 5.1 二阶三阶影响

- 直接效果：三包各自产出不可变状态快照（`AbacusState` / `IndigoState` / `CartularyState`）与事件封闭集合，Host 是纯迁移器；视觉 / 壳层只消费快照、把动作翻译成事件，不能就地改状态。
- 谁将来消费：书架排版接包 A（板宽与出檐折算承托余量、是否翘曲），染坊 / 书案渲染接包 B（纯度与发灰提示），档案室排版接包 C（调阅效率与失序提示）；`Stats.snapshot(): Map<String, Int>` 供后续接线观测打点。
- 二阶后果：三包物理隔离、互不 import，单包改坏不会经引用链把另外两包带红；不可变快照让接线侧无需担心并发改状态。三阶后果：`Mark / Stage / Stats` 三件套在三包同构，后续第四个宿主状态机可照此模板，但按既有 siblingFree 口径不预先抽公共基类；三包公开简单名与仓内其他宿主包无新增同名冲突（见 §3.2/§3.3），接线时仍应按全限定名引用。
- 回收面：三包参数都在 Host 内内存持有，不落盘；后续若要跨会话保留，应另起持久化件，不要在本 Host 内引入 IO。包 A 的 [80,400] 板宽、[0,120] 出檐、90 翘曲阈值，包 B 的 [0,1] 发酵 / 石灰、0.4 理想石灰、0.8 发灰阈值，包 C 的 [10,5000] 卷宗、[1,6] 索引深、1000 失序卷宗阈值，都是 companion 常量，接线侧不应在外部复刻一份数值口径。

### 5.2 反例与边界

1. 空数据：包 A 未收到板宽落 Empty，`SetEave` 被拒不崩；包 B 未设发酵落 Empty，先设石灰被拒不崩；包 C 未设卷宗落 Empty，先设索引被拒不崩。三包均不留空白态。
2. 越界与非法入参：包 A 板宽双向钳到 [80,400]、出檐双向钳到 [0,120]；包 B 发酵 / 石灰双向钳到 [0,1]；包 C 卷宗双向钳到 [10,5000]、索引深双向钳到 [1,6]。包 A / 包 B 入参为 Float，NaN / Infinite 拒入进 Failed，`Stage.Failed` 后所有业务事件被拒计 rejected。
3. 重复与一次性：包 A 同板宽同出檐、包 B 同发酵同石灰、包 C 同卷宗同索引重复提交记幂等、状态不变；越界值重复提交仍按 clamped 计（clamped 分支优先于 warped / greyish / disordered）。钳制 / 翘曲 / 发灰 / 失序类计数只在成功路径记一次，不在每次 publish 重复累加。
4. 模式迁移死路：三包 Failed 态不响应任何业务事件；`Reset` 只清状态与降级标记，累计统计（eventTotal / rejected 等）保留，跨 Reset 可对账。
5. 能力回落：包 A 承托只算板宽与出檐，不承担立柱间距与顶板材质；包 B 纯度只算发酵与石灰双线性加权，不承担蓝草品种与浸染时长；包 C 效率只算卷宗数与索引深，不承担卷宗厚度与摆放倾角。
6. 浮点与临界边界：三包归一值均在 Float 精度内钳到上限，测试以 1e-4 容差断言；包 A 出檐恰为 90 不翘曲（严格大于才置位），包 B 石灰恰为 0.8 不发灰，包 C 索引深 ≤1 且卷宗恰为 1000 不失序（严格大于才置位）。

### 5.3 认知成本

- 本单延续既有 HostState/HostAction 口径，每包再加 `Mark`（事件处置标记）、`Stage`（宿主显式状态）、`Stats`（只读累计）三件套；三包枚举各自独立声明，前缀区分。
- 命名澄清：`Stats` 各包只取自己的统计子集——包 A 无 greyishCount / disorderedCount 键位，包 B 无 warpedCount / disorderedCount 键位，包 C 无 warpedCount / greyishCount 键位；缺省键位恒为 0 不是漏实现，接线读 Stats 时勿误读为「应有非零值」。
- 概念数量可控：每包一个 Host 迁移器、一份 Model 数据契约、一份 Stats，上手只需理解「事件进、快照出」一条主线。各包 `degraded` 是一次性置位的降级标记，复位只走 Reset 或重建 Host，不在常规事件里清零。
- 保留位说明：包 C 入参为 Int，公开事件路径上没有 NaN / Infinite 触发点；`Stage.Failed` 枚举与 `fail()` 收口为契约对称保留，仅包 A / 包 B 的 Float 入参可实际进入 Failed，验收勿把「C Failed 不可达」误读为缺迁移分支。

## 6. 未验证项

- 编译：未验证，待云端 CI（green-next）。本地未跑 `gradlew` / `gradle` / `javac` / `kotlinc`，未污染工作区与缓存。
- 单测运行：41 条 `@Test` 未在本地执行通过，待云端 CI 跑全量单测后确认；本报告不采信自评，验收代理将独立重算每条判据。
- 壳层接线：三包公开状态机暂无生产调用方，待后续接线单。
- 未执行任何 git 写操作：未 add / commit / push / restore。

## 7. 交接

- 待壳层接线：`ShelfabacusHost` / `InkindigoHost` / `ReadingcartularyHost` 及各自 State/Stats 公开符号暂无外部引用，建议接线单点名为书架柱顶板承托与翘曲域、靛青墨纯度与发灰域、阅读档案室效率与失序域；接线单应给 `check-orphan-entries.py` 补 `--roots core/src/main/java/io/legado/app/core/host` 复扫，避免重蹈「写完没人调」三绿事故。
- 观察项（非本单缺陷）：`check-orphan-entries.py` 默认根不含 `core/host` 新子目录，新层写码期间孤儿闸对本层天然失明，建议主控在闸配置里补 host 根目录。
- 跨模块问题记录：包 A 的板宽与出檐、包 B 的发酵与石灰、包 C 的卷宗与索引深均由壳层排版 / 交互层注入，Host 不自取布局；钳制与阈值口径都在本包内收口，壳层不要再另立一套折算或翘曲 / 发灰 / 失序算法。

## 8. 新发现问题

- 包 C 入参为 Int，公开事件路径没有 NaN / Infinite 触发点，`Stage.Failed` 枚举与 `fail()` 收口为契约对称保留、暂不可达 —— 待裁：若后续壳层可能传入非法越界序列，再补对应失败分支；本单不为此臆造测试。
- 孤儿闸默认根不含 `core/host` 新子目录，本批新层符号静态扫不到生产引用，默认基线复扫为 0 —— 已入队：接线单补 `--roots core/src/main/java/io/legado/app/core/host` 复扫确认非死链路。
- `kotlin-syntax-lint.py` 全仓 kt 建档偏慢，满槽并发下曾出现 rc=124 超时记录；本批批量复跑 PASS —— 已处置：本批以复跑末行为准；建议主控后续给 lint 增加增量缓存，避免每轮重复全仓建档。
- 三包 Stats 末位计数键位各取子集（`warpedCount` / `greyishCount` / `disorderedCount`），兄弟包无同型键位 —— 已修：Stats KDoc 已写明口径，接线读表时按子集理解，缺省键位恒零不是漏实现。

## 9. 回执

域: core/host/{shelfabacus,inkindigo,readingcartulary}
未验证: 编译+单测，待 green-next
state: 待验
RECEIPT: W490 | 新建 12 | 测试 41 条 | 判废 0 | 对照组 0
