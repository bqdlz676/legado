# 写码-W444-批单-shelfcorner-inkslab-readingledge-20261205

## 1. 范围

`core/src/main/java/io/legado/app/core/host/` 下新建三包纯 JVM 状态机：`shelfcorner`（书架格角护角件）、`inkslab`（砚台石面墨浓度）、`readingledge`（窗台搁书位滑落风险）；每包 Model / Host / Stats 三件生产件 + 一件 Test，共 12 个文件。

- 依赖面：仅 Kotlin 标准库 + kotlin.math（三包用 `min`，包 A 另用 `max`）+ org.junit；未 import android / androidx / java.io / java.nio，未取系统时钟，三包互不 import，也未 import core/host 其他子包。
- 避让：未触碰 core/host 其他子目录、core/text/layout、core/bubble、core/chronicle、core/a2、app/src/main/java/io/legado/app/help/{artifact,bubble}、.gitignore、app/src/main/assets、core/render/ForceLayout.kt、既有 docs。
- 未本地编译（未跑 gradlew / gradle / javac / kotlinc），未做任何 git 写操作（未 add / commit / push / restore）；新文件当前均为 untracked，暂存区为空。

### 1.1 件清单与物理行数

生产件：

1. `shelfcorner/ShelfcornerModel.kt`（72 行）：`CornerSpec(shelfWidthDp, bookCount)`、`CornerState(spec, stress, braced)`、`ShelfcornerEvent`（SetWidth / DataReady / Reset）、`ShelfcornerMark`、`ShelfcornerStage`。
2. `shelfcorner/ShelfcornerHost.kt`（231 行）：`dispatch(event): CornerState`；可读字段 `state / stage / reason / lastMark / stats`。
3. `shelfcorner/ShelfcornerStats.kt`（35 行）：事件总数、拒数、clamped / braced / idempotent、成功数；`snapshot(): Map<String, Int>`；`companion object { val Empty }`。
4. `inkslab/InkslabModel.kt`（72 行）：`SlabSpec(waterMl, grindTurns)`、`SlabState(spec, density, needWater)`、`InkslabEvent`（SetWater / SetTurns / Reset）、`InkslabMark`、`InkslabStage`。
5. `inkslab/InkslabHost.kt`（246 行）：`dispatch(event): SlabState`；可读字段同上。
6. `inkslab/InkslabStats.kt`（35 行）：事件总数、拒数、clamped / needWater / idempotent、成功数；快照 + Empty。
7. `readingledge/ReadingledgeModel.kt`（72 行）：`LedgeSpec(depthMm, bookHeightMm)`、`LedgeState(spec, slipRisk, needsRail)`、`ReadingledgeEvent`（SetDepth / SetHeight / Reset）、`ReadingledgeMark`、`ReadingledgeStage`。
8. `readingledge/ReadingledgeHost.kt`（230 行）：`dispatch(event): LedgeState`；可读字段同上。
9. `readingledge/ReadingledgeStats.kt`（35 行）：事件总数、拒数、clamped / needsRail / idempotent、成功数；快照 + Empty。

测试件：

10. `shelfcorner/ShelfcornerHostTest.kt`（159 行，14 条 `@Test`）。
11. `inkslab/InkslabHostTest.kt`（158 行，14 条 `@Test`）。
12. `readingledge/ReadingledgeHostTest.kt`（153 行，13 条 `@Test`）。

物理行合计 1498；测试合计 41 条 `@Test`；无 `@Ignore`，无占位断言。

## 2. 契约（判据编号 ↔ 文件:行）

### 2.1 包 A shelfcorner（书架角托）

- 判据①（shelfWidthDp 钳到 [200, 1000]，越界计 clamped）：`ShelfcornerHost.kt:110-111`（越界判定 → `coerceIn(WIDTH_MIN, WIDTH_MAX)`）；常量 `WIDTH_MIN = 200f` / `WIDTH_MAX = 1000f` 见 `28/31`。
- 判据②（bookCount < 0 钳到 0，计 clamped）：`ShelfcornerHost.kt:149-150`（`countIn < 0` → 归 0）；计数归集 `157-160`。
- 判据③（stress = min(1, bookCount/40 × (1 + max(0, 300-width)/300 × 0.5))，钳到 [0, 1]）：`computeStress` `226-229`（窄宽补偿 `227`，折算 raw `228`，`min(STRESS_MAX, raw.coerceIn(0, STRESS_MAX))` `229`）；系数 `COUNT_PER_STRESS = 40f`、基准 `WIDTH_BASE = 300f`、权重 `WIDTH_PENALTY = 0.5f`、上限 `STRESS_MAX = 1f` 见 `34/37/40/43`。
- 判据④（stress > 0.8 时 braced=true，计 braced）：`onSetWidth` 分支 `124-127`、`onDataReady` 分支 `162-165`；快照 braced `220`；阈值 `BRACE_THRESHOLD = 0.8f` 见 `46`。
- 判据⑤（同 width+count 幂等，计 idempotent）：`onSetWidth` `113-114`，`onDataReady` `151-152`；同参重复提交记 idempotentCount、标记 IDEMPOTENT。
- 判据⑥（Ready / Degraded(有 clamped/braced) / Empty(未设格宽) / Failed）：`refreshStage` `191-198`；Empty 分支 `196`；Degraded 分支 `197`；降级置位 `120/125/158/163`。

### 2.2 包 B inkslab（墨石台）

- 判据①（waterMl 钳到 [0, 30]，越界计 clamped）：`InkslabHost.kt:121-122`（越界判定 → `coerceIn(WATER_MIN, WATER_MAX)`）；常量 `WATER_MIN = 0f` / `WATER_MAX = 30f` 见 `27/30`。
- 判据②（grindTurns 钳到 [0, 600]，越界计 clamped）：`InkslabHost.kt:160-161`（越界判定 → `coerceIn(TURNS_MIN, TURNS_MAX)`）；常量 `TURNS_MIN = 0` / `TURNS_MAX = 600` 见 `33/36`。
- 判据③（density = min(1, water/20×0.4 + turns/600×0.6)，钳到 [0, 1]）：`computeDensity` `237-241`（水量项 `238`，圈数项 `239`，raw `240`，`min(DENSITY_MAX, raw.coerceIn(0, DENSITY_MAX))` `241`）；系数 `WATER_DIV = 20f`、`WATER_WEIGHT = 0.4f`、`TURNS_DIV = 600f`、`TURNS_WEIGHT = 0.6f`、上限 `DENSITY_MAX = 1f` 见 `39/42/45/48/51`。
- 判据④（waterMl < 2 且 grindTurns > 100 时 needWater=true，计 needWater）：`needsWater()` `245`；`onSetWater` 分支 `135-138`、`onSetTurns` 分支 `173-176`；快照 needWater `231`；阈值 `DRY_WATER = 2f` / `DRY_TURNS = 100` 见 `54/57`。
- 判据⑤（同 water+turns 幂等，计 idempotent）：`onSetWater` `124-125`，`onSetTurns` `162-163`；同参重复提交记 idempotentCount、标记 IDEMPOTENT。
- 判据⑥（Ready / Degraded(有 clamped/needWater) / Empty(未设水量) / Failed）：`refreshStage` `202-209`；Empty 分支 `207`；Degraded 分支 `208`；降级置位 `131/136/169/174`。

### 2.3 包 C readingledge（阅读窗台）

- 判据①（depthMm 钳到 [80, 400]，越界计 clamped）：`ReadingledgeHost.kt:109-110`（越界判定 → `coerceIn(DEPTH_MIN, DEPTH_MAX)`）；常量 `DEPTH_MIN = 80f` / `DEPTH_MAX = 400f` 见 `27/30`。
- 判据②（bookHeightMm 钳到 [100, 350]，越界计 clamped）：`ReadingledgeHost.kt:148-149`（越界判定 → `coerceIn(HEIGHT_MIN, HEIGHT_MAX)`）；常量 `HEIGHT_MIN = 100f` / `HEIGHT_MAX = 350f` 见 `33/36`。
- 判据③（slipRisk = min(1, (height/depth)/4)，钳到 [0, 1]）：`computeRisk` `225-228`（高深比 `226`，折算 raw `227`，`min(RISK_MAX, raw.coerceIn(0, RISK_MAX))` `228`）；除数 `RISK_DIV = 4f`、上限 `RISK_MAX = 1f` 见 `39/42`；台深钳后 ≥ 80，不除零。
- 判据④（slipRisk > 0.75 时 needsRail=true，计 needsRail）：`onSetDepth` 分支 `123-126`、`onSetHeight` 分支 `161-164`；快照 needsRail `219`；阈值 `RAIL_THRESHOLD = 0.75f` 见 `45`。
- 判据⑤（同 depth+height 幂等，计 idempotent）：`onSetDepth` `112-113`，`onSetHeight` `150-151`；同参重复提交记 idempotentCount、标记 IDEMPOTENT。
- 判据⑥（Ready / Degraded(有 clamped/needsRail) / Empty(未设台深) / Failed）：`refreshStage` `190-197`；Empty 分支 `195`；Degraded 分支 `196`；降级置位 `119/124/157/162`。

## 3. 查重记录（五层）

### 3.1 目录层

命令：
```
find core/src -type d \( -name shelfcorner -o -name inkslab -o -name readingledge \)
```
输出：
```
core/src/main/java/io/legado/app/core/host/inkslab
core/src/main/java/io/legado/app/core/host/readingledge
core/src/main/java/io/legado/app/core/host/shelfcorner
core/src/test/java/io/legado/app/core/host/inkslab
core/src/test/java/io/legado/app/core/host/readingledge
core/src/test/java/io/legado/app/core/host/shelfcorner
```
仅命中本单新建的三个 main 目录 + 三个 test 目录；开工前已实测三 main 目录不存在。

### 3.2 类名层

命令：
```
grep -rnE 'class (ShelfcornerHost|ShelfcornerStats|InkslabHost|InkslabStats|ReadingledgeHost|ReadingledgeStats)\b|(data )?class (CornerSpec|CornerState|SlabSpec|SlabState|LedgeSpec|LedgeState)\b|enum class (ShelfcornerMark|ShelfcornerStage|InkslabMark|InkslabStage|ReadingledgeMark|ReadingledgeStage)\b' core/src app/src | grep -vE '/(shelfcorner|inkslab|readingledge)/'
```
输出：
```
core/src/main/java/io/legado/app/core/host/bookcorner/BookcornerModel.kt:14:data class CornerSpec(
core/src/main/java/io/legado/app/core/host/bookcorner/BookcornerModel.kt:25:data class CornerState(
```
说明：`CornerSpec / CornerState` 为既有 `bookcorner` 包内同名简单名，全限定名分别为 `...bookcorner.CornerSpec` 与 `...shelfcorner.CornerSpec`，分属不同包，Kotlin 编译不冲突；本单 Host / Stats / Mark / Stage 及 `Slab* / Ledge*` 全部类型在三包之外无同名声明。

### 3.3 符号层

命令（逐个新公开符号，core/src + app/src，排除本单三包目录）：
```
grep -rnE '\b(CornerSpec|CornerState|ShelfcornerEvent|ShelfcornerMark|ShelfcornerStage|ShelfcornerHost|ShelfcornerStats|SlabSpec|SlabState|InkslabEvent|InkslabMark|InkslabStage|InkslabHost|InkslabStats|LedgeSpec|LedgeState|ReadingledgeEvent|ReadingledgeMark|ReadingledgeStage|ReadingledgeHost|ReadingledgeStats)\b' core/src app/src | grep -vE '/(shelfcorner|inkslab|readingledge)/'
```
输出：仅 `bookcorner` 包内 `CornerSpec / CornerState` 的定义、同包 import 与内部引用（13 行，均属 §3.2 所述既有跨包同名简单名）；本单其余 18 个类型简单名在三包之外无代码符号命中。

### 3.4 已入库层（HEAD）

命令：
```
git ls-tree -r --name-only HEAD | grep -E 'shelfcorner|inkslab|readingledge'
```
输出：空（0 行，grep 退出码 1）；本单 12 个文件在 HEAD 中不存在。

### 3.5 远支层（origin/green）

命令：
```
git ls-tree -r --name-only origin/green | grep -E 'shelfcorner|inkslab|readingledge'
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
过程备注：Host / Test 文件头已加显式同包 import；枚举条目各占一行；`when` 分支为单表达式分发或单语句分支；未 import 不存在的顶层函数；无 `minByOrNull` / `maxByOrNull`；Stats 全部为 data class，未手写 `copy/equals/hashCode/toString`；无 Int×Long、Int/Float 混算（折算处显式 `toFloat()`）；命名参数与 data class 字段逐字一致；`data object` 事件在测试中写作 `XxxEvent.Reset`，不带括号；伴生对象内仅放 `val Empty`，无嵌套类。

### 4.2 core 纯净度（六个目录分包各跑一次）

命令：
```
python3 data_scripts/check-core-purity.py core/src/main/java/io/legado/app/core/host/shelfcorner
python3 data_scripts/check-core-purity.py core/src/main/java/io/legado/app/core/host/inkslab
python3 data_scripts/check-core-purity.py core/src/main/java/io/legado/app/core/host/readingledge
python3 data_scripts/check-core-purity.py core/src/test/java/io/legado/app/core/host/shelfcorner
python3 data_scripts/check-core-purity.py core/src/test/java/io/legado/app/core/host/inkslab
python3 data_scripts/check-core-purity.py core/src/test/java/io/legado/app/core/host/readingledge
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
12 件全部 IN-BAND：Model 有效行 29、Host 有效行 164-170、Test 有效行 135-140；物理行均远低于 600 行单文件上限（最大 246 行）。

## 5. 三节自检

### 5.1 二阶三阶影响

- 直接效果：三包各自产出不可变状态快照（`CornerState` / `SlabState` / `LedgeState`）与事件封闭集合，Host 是纯迁移器；视觉 / 壳层只消费快照、把动作翻译成事件，不能就地改状态。
- 谁将来消费：书架排版接包 A（格宽与册数折算角部应力、是否加加固撑），研墨 / 书案渲染接包 B（墨浓度与续水提示），窗台搁书位排版接包 C（滑落风险与挡条提示）；`Stats.snapshot(): Map<String, Int>` 供后续接线观测打点。
- 二阶后果：三包物理隔离、互不 import，单包改坏不会经引用链把另外两包带红；不可变快照让接线侧无需担心并发改状态。三阶后果：`Mark / Stage / Stats` 三件套在三包同构，后续第四个宿主状态机可照此模板，但按既有 siblingFree 口径不预先抽公共基类；三包公开简单名与仓内其他宿主包无新增同名冲突（见 §3.2/§3.3），接线时仍应按全限定名引用。
- 回收面：三包参数都在 Host 内内存持有，不落盘；后续若要跨会话保留，应另起持久化件，不要在本 Host 内引入 IO。包 A 的 [200,1000] 格宽、40 册应力基准、300 窄宽基准、0.5 补偿权重、0.8 加固阈值，包 B 的 [0,30] 水量、[0,600] 圈数、20/600 折算分母、0.4/0.6 权重、2ml/100 圈续水阈值，包 C 的 [80,400] 台深、[100,350] 书高、4 风险除数、0.75 挡条阈值，都是 companion 常量，接线侧不应在外部复刻一份数值口径。

### 5.2 反例与边界

1. 空数据：包 A 未收到格宽落 Empty，`DataReady` 被拒不崩；包 B 未设水量落 Empty，先设圈数被拒不崩；包 C 未设台深落 Empty，先设书高被拒不崩。三包均不留空白态。
2. 越界与非法入参：包 A 格宽双向钳到 [200,1000]、册数负值钳到 0，NaN / Infinite 格宽拒入进 Failed；包 B 水量双向钳到 [0,30]、圈数双向钳到 [0,600]，NaN / Infinite 水量拒入进 Failed；包 C 台深双向钳到 [80,400]、书高双向钳到 [100,350]，NaN / Infinite 台深拒入进 Failed。`Stage.Failed` 后所有业务事件被拒计 rejected。
3. 重复与一次性：包 A 同宽同册数、包 B 同水同圈数、包 C 同深同高重复提交记幂等、状态不变；越界值重复提交仍按 clamped 计（clamped 分支优先于 idempotent）。钳制 / 加固 / 续水 / 挡条类计数只在成功路径记一次，不在每次 publish 重复累加。
4. 模式迁移死路：三包 Failed 态不响应任何业务事件；`Reset` 只清状态与降级标记，累计统计（eventTotal / rejected 等）保留，跨 Reset 可对账。
5. 能力回落：包 A 应力按册数线性折算并叠加窄宽补偿，不承担书本厚薄 / 摆放倾角；包 B 浓度只算水量与圈数双线性加权，不承担墨色浓淡与磨墨时长；包 C 风险只算高深比，不承担书脊厚度与摩擦系数。
6. 浮点与临界边界：三包归一值均在 Float 精度内钳到上限，测试以 1e-4（窄宽补偿一例 1e-3）容差断言；包 A 应力恰为 0.8 不加固撑，包 B 水量恰为 2ml 或圈数恰为 100 不判续水，包 C 风险恰为 0.75 不加挡条（严格大于才置位）。

### 5.3 认知成本

- 本单延续既有 HostState/HostAction 口径，每包再加 `Mark`（事件处置标记）、`Stage`（宿主显式状态）、`Stats`（只读累计）三件套；三包枚举各自独立声明，前缀区分。
- 命名澄清：`Stats` 各包只取自己的统计子集——包 A 无 needWater / needsRail 键位，包 B 无 braced / needsRail 键位，包 C 无 braced / needWater 键位；缺省键位恒为 0 不是漏实现，接线读 Stats 时勿误读为「应有非零值」。
- 概念数量可控：每包一个 Host 迁移器、一份 Model 数据契约、一份 Stats，上手只需理解「事件进、快照出」一条主线。各包 `degraded` 是一次性置位的降级标记，复位只走 Reset 或重建 Host，不在常规事件里清零。
- 保留位说明：三包 `Stage.Failed` 由非有限浮点输入触发一次，之后进入拒入态；验收勿把「Failed 仅由非法入参触发」误读为缺迁移分支。
- 跨包同名提示：包 A 的 `CornerSpec / CornerState` 与既有 `bookcorner` 简单名相同，接线时必须按全限定名引用，避免同文件双 import 后歧义。

## 6. 未验证项

- 编译：未验证，待云端 CI（green-next）。本地未跑 `gradlew` / `gradle` / `javac` / `kotlinc`，未污染工作区与缓存。
- 单测运行：41 条 `@Test` 未在本地执行通过，待云端 CI 跑全量单测后确认；本报告不采信自评，验收代理将独立重算每条判据。
- 壳层接线：三包公开状态机暂无生产调用方，待后续接线单。
- 未执行任何 git 写操作：未 add / commit / push / restore。

## 7. 交接

- 待壳层接线：`ShelfcornerHost` / `InkslabHost` / `ReadingledgeHost` 及各自 State/Stats 公开符号暂无外部引用，建议接线单点名为书架格角护角件域、砚台石面墨浓度域、窗台搁书位滑落风险域；接线单应给 `check-orphan-entries.py` 补 `--roots core/src/main/java/io/legado/app/core/host` 复扫，避免重蹈「写完没人调」三绿事故。
- 观察项（非本单缺陷）：`check-orphan-entries.py` 默认根不含 `core/host` 新子目录，新层写码期间孤儿闸对本层天然失明，建议主控在闸配置里补 host 根目录。
- 跨模块问题记录：包 A 的格宽与册数、包 B 的水量与圈数、包 C 的台深与书高均由壳层排版 / 交互层注入，Host 不自取布局；钳制与阈值口径都在本包内收口，壳层不要再另立一套折算或加固 / 续水 / 挡条算法。
- 同名提示：本批 `CornerSpec / CornerState` 与 `bookcorner` 跨包同名（§3.2），后续若新增同名类型，接线单按全限定名区分。

## 8. 回执

域: core/host/{shelfcorner,inkslab,readingledge}
未验证: 编译+单测，待 green-next
state: 待验
RECEIPT: W444 | 新建 12 | 测试 41 条 | 判废 0 | 对照组 0
