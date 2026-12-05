# 写码-W443-批单-shelfhinge-inkgrain-readingplinth-20261205

## 1. 范围

`core/src/main/java/io/legado/app/core/host/` 下新建三包纯 JVM 状态机：`shelfhinge`（书铰）、`inkgrain`（墨纹粒）、`readingplinth`（读台座）；每包 Model / Host / Stats 三件生产件 + 一件 Test，共 12 个文件。

- 依赖面：仅 Kotlin 标准库 + kotlin.math（shelfhinge 用 `min`）+ org.junit；未 import android / androidx / java.io / java.nio，未取系统时钟，三包互不 import，也未 import core/host 其他子包。
- 避让：未触碰 core/host 其他子目录、core/text/layout、core/bubble、core/chronicle、core/a2、app/src/main/java/io/legado/app/help/artifact、.gitignore、app/src/main/assets、core/render/ForceLayout.kt、既有 docs。
- 未本地编译（未跑 gradlew / gradle / javac / kotlinc），未做任何 git 写操作（未 add / commit / push / restore）。

### 1.1 件清单与物理行数

生产件：

1. `shelfhinge/ShelfhingeModel.kt`（74 行）：`HingeSpec(openDeg, bookWeightKg)`、`HingeState(spec, loadRatio, doubleHinge)`、`ShelfhingeEvent`（SetOpen / SetWeight / Reset）、`ShelfhingeMark`、`ShelfhingeStage`。
2. `shelfhinge/ShelfhingeHost.kt`（241 行）：`dispatch(event): HingeState`；可读字段 `state / stage / reason / lastMark / stats`。
3. `shelfhinge/ShelfhingeStats.kt`（38 行）：事件总数、拒数、非法数、钳制数、双铰数、幂等数、成功数；`snapshot(): Map<String, Int>`；`companion object { val Empty }`。
4. `inkgrain/InkgrainModel.kt`（74 行）：`GrainSpec(inkLoad, paperGrain)`、`GrainState(spec, grainSize, blooming)`、`InkgrainEvent`（SetInk / SetPaper / Reset）、`InkgrainMark`、`InkgrainStage`。
5. `inkgrain/InkgrainHost.kt`（241 行）：`dispatch(event): GrainState`；可读字段同上。
6. `inkgrain/InkgrainStats.kt`（38 行）：事件总数、拒数、非法数、钳制数、晕散数、幂等数、成功数；快照 + Empty。
7. `readingplinth/ReadingplinthModel.kt`（74 行）：`PlinthSpec(tiltDeg, bookThickMm)`、`PlinthState(spec, centerShift, needWeight)`、`ReadingplinthEvent`（SetTilt / SetThick / Reset）、`ReadingplinthMark`、`ReadingplinthStage`。
8. `readingplinth/ReadingplinthHost.kt`（238 行）：`dispatch(event): PlinthState`；可读字段同上。
9. `readingplinth/ReadingplinthStats.kt`（38 行）：事件总数、拒数、非法数、钳制数、配重数、幂等数、成功数；快照 + Empty。

测试件：

10. `shelfhinge/ShelfhingeHostTest.kt`（158 行，14 条 `@Test`）。
11. `inkgrain/InkgrainHostTest.kt`（161 行，14 条 `@Test`）。
12. `readingplinth/ReadingplinthHostTest.kt`（156 行，14 条 `@Test`）。

物理行合计 1531；测试合计 42 条 `@Test`；无 `@Ignore`，无占位断言。

## 2. 契约（判据编号 ↔ 文件:行）

### 2.1 包 A shelfhinge（书铰）

- 判据①（openDeg 钳到 [0,180]，越界计 clamped）：`ShelfhingeHost.kt:119-120`（越界判定 → `coerceIn(OPEN_MIN, OPEN_MAX)`）；钳制计数归集 `133`（SetOpen）/ `171`（SetWeight）；常量 `OPEN_MIN = 0f` / `OPEN_MAX = 180f` 见 `28/31`。
- 判据②（bookWeightKg 钳到 [0.05,8]，越界计 clamped）：`ShelfhingeHost.kt:158-159`；钳制计数归集 `171`；常量 `WEIGHT_MIN = 0.05f` / `WEIGHT_MAX = 8f` 见 `34/37`。
- 判据③（loadRatio = min(1, 书重/6 × (1 + 角度/180 × 0.6))）：`recompute` `189-191`（`min(LOAD_CAP, bookWeightKg / WEIGHT_DIVISOR * (1f + openDeg / OPEN_FULL * OPEN_FACTOR))`）；除数 `WEIGHT_DIVISOR = 6f` 见 `40`。
- 判据④（openDeg > 150 且 bookWeightKg > 4.5 时 doubleHinge=true，计 doubleHinge）：`ShelfhingeHost.kt:193`；双铰计数归集 `137`（SetOpen）/ `175`（SetWeight）；阈值 `DOUBLE_OPEN = 150f` / `DOUBLE_WEIGHT = 4.5f` 见 `50/53`。
- 判据⑤（同 open+weight 幂等，计 idempotent）：`ShelfhingeHost.kt:123-126`（SetOpen 分支）与 `162-165`（SetWeight 分支）。
- 判据⑥（Ready / Degraded(有 clamped/doubleHinge) / Empty(未设角度) / Failed）：`refreshStage` `212-217`；Empty 分支 `214`；Degraded 分支 `215`；降级置位 `133/137/171/175`。

### 2.2 包 B inkgrain（墨纹粒）

- 判据①（inkLoad 钳到 [0,1]，越界计 clamped）：`InkgrainHost.kt:121-122`；钳制计数归集 `135`（SetInk）/ `173`（SetPaper）；常量 `INK_MIN = 0f` / `INK_MAX = 1f` 见 `28/31`。
- 判据②（paperGrain 钳到 [0,1]，越界计 clamped）：`InkgrainHost.kt:160-161`；钳制计数归集 `173`；常量 `PAPER_MIN = 0f` / `PAPER_MAX = 1f` 见 `34/37`。
- 判据③（grainSize = 1 + 墨量×2.5 + 纸纹×1.5，钳到 [1,5]）：`recompute` `191-192`；基数 / 系数 `GRAIN_BASE = 1f` / `INK_FACTOR = 2.5f` / `PAPER_FACTOR = 1.5f` 见 `40/43/46`。
- 判据④（inkLoad > 0.85 且 paperGrain > 0.6 时 blooming=true，计 blooming）：`InkgrainHost.kt:193`；晕散计数归集 `139`（SetInk）/ `177`（SetPaper）；阈值 `BLOOM_INK = 0.85f` / `BLOOM_PAPER = 0.6f` 见 `52/55`。
- 判据⑤（同 ink+paper 幂等，计 idempotent）：`InkgrainHost.kt:125-128`（SetInk 分支）与 `164-167`（SetPaper 分支）。
- 判据⑥（Ready / Degraded(有 clamped/blooming) / Empty(未设墨量) / Failed）：`refreshStage` `212-217`；Empty 分支 `214`；Degraded 分支 `215`；降级置位 `135/139/173/177`。

### 2.3 包 C readingplinth（读台座）

- 判据①（tiltDeg 钳到 [0,60]，越界计 clamped）：`ReadingplinthHost.kt:118-119`；钳制计数归集 `132`（SetTilt）/ `170`（SetThick）；常量 `TILT_MIN = 0f` / `TILT_MAX = 60f` 见 `28/31`。
- 判据②（bookThickMm 钳到 [3,80]，越界计 clamped）：`ReadingplinthHost.kt:157-158`；钳制计数归集 `170`；常量 `THICK_MIN = 3f` / `THICK_MAX = 80f` 见 `34/37`。
- 判据③（centerShift = (书厚/80) × (倾角/60) × 1.6，钳到 [0,1.6]）：`recompute` `188-189`；分母 / 系数 `SHIFT_FULL_THICK = 80f` / `SHIFT_FULL_TILT = 60f` / `SHIFT_FACTOR = 1.6f` 见 `40/43/46`。
- 判据④（centerShift > 1.0 时 needWeight=true，计 needWeight）：`ReadingplinthHost.kt:190`；配重计数归集 `136`（SetTilt）/ `174`（SetThick）；阈值 `NEED_WEIGHT = 1.0f` 见 `52`。
- 判据⑤（同 tilt+thick 幂等，计 idempotent）：`ReadingplinthHost.kt:122-125`（SetTilt 分支）与 `161-164`（SetThick 分支）。
- 判据⑥（Ready / Degraded(有 clamped/needWeight) / Empty(未设倾角) / Failed）：`refreshStage` `209-214`；Empty 分支 `211`；Degraded 分支 `212`；降级置位 `132/136/170/174`。

## 3. 查重记录（五层）

### 3.1 目录层

命令：
```
find core/src -type d \( -name shelfhinge -o -name inkgrain -o -name readingplinth \)
```
输出：
```
core/src/main/java/io/legado/app/core/host/inkgrain
core/src/main/java/io/legado/app/core/host/readingplinth
core/src/main/java/io/legado/app/core/host/shelfhinge
core/src/test/java/io/legado/app/core/host/inkgrain
core/src/test/java/io/legado/app/core/host/readingplinth
core/src/test/java/io/legado/app/core/host/shelfhinge
```
仅命中本单新建的三个 main 目录 + 三个 test 目录；开工前已实测三 main 目录不存在。

### 3.2 类名层

命令：
```
grep -rnE 'class (ShelfhingeHost|ShelfhingeStats|InkgrainHost|InkgrainStats|ReadingplinthHost|ReadingplinthStats)\b|(data )?class (HingeSpec|HingeState|GrainSpec|GrainState|PlinthSpec|PlinthState)\b|enum class (ShelfhingeMark|ShelfhingeStage|InkgrainMark|InkgrainStage|ReadingplinthMark|ReadingplinthStage)\b' core/src app/src | grep -vE '/(shelfhinge|inkgrain|readingplinth)/'
```
输出：仅 `core/src/main/java/io/legado/app/core/host/papergrain/PaperGrainModel.kt:16` 的 `data class GrainSpec` 与 `:29` 的 `data class GrainState`（papergrain 包内自有类型，字段为 `scale/fiberDensity/contrast` 与 `grainVisible/seed`，与本包 B 的 `inkLoad/paperGrain`、`grainSize/blooming` 不同）；本单三包之外无其他同名 Host / Stats / Spec / State / Mark / Stage 声明。

### 3.3 符号层

命令（逐个新公开符号，core/src + app/src，排除本单三包目录）：
```
grep -rnE '\b(HingeSpec|HingeState|ShelfhingeEvent|ShelfhingeMark|ShelfhingeStage|ShelfhingeHost|ShelfhingeStats|GrainSpec|GrainState|InkgrainEvent|InkgrainMark|InkgrainStage|InkgrainHost|InkgrainStats|PlinthSpec|PlinthState|ReadingplinthEvent|ReadingplinthMark|ReadingplinthStage|ReadingplinthHost|ReadingplinthStats)\b' core/src app/src | grep -vE '/(shelfhinge|inkgrain|readingplinth)/'
```
输出：命中项全部位于 `papergrain/` 包内，引用的是该包自有的 `GrainSpec` / `GrainState`（见 3.2）；本单新符号在三包之外无任何代码引用，属待接线契约，非死链路。

### 3.4 已入库层（HEAD）

命令：
```
git ls-tree -r --name-only HEAD | grep -E 'shelfhinge|inkgrain|readingplinth'
```
输出：空（0 行，grep 退出码 1）；本单 12 个文件在 HEAD 中不存在。

### 3.5 远支层（origin/green）

命令：
```
git ls-tree -r --name-only origin/green | grep -E 'shelfhinge|inkgrain|readingplinth'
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
过程备注：Host / Test 文件头已加显式同包 import；枚举条目各占一行；`when` 分支为单表达式分发；未 import 不存在的顶层函数；无 `minByOrNull` / `maxByOrNull`；Stats 全部为 data class，未手写 `copy/equals/hashCode/toString`；无 Int×Long、Int/Float 混算（折算处 Float 全程显式）；命名参数与 data class 字段逐字一致；`data object` 事件在测试中写作 `XxxEvent.Reset`，不带括号；companion 内只放 `val Empty`，无嵌套 class。

### 4.2 core 纯净度（六个目录分包各跑一次）

命令：
```
python3 data_scripts/check-core-purity.py core/src/main/java/io/legado/app/core/host/shelfhinge
python3 data_scripts/check-core-purity.py core/src/main/java/io/legado/app/core/host/inkgrain
python3 data_scripts/check-core-purity.py core/src/main/java/io/legado/app/core/host/readingplinth
python3 data_scripts/check-core-purity.py core/src/test/java/io/legado/app/core/host/shelfhinge
python3 data_scripts/check-core-purity.py core/src/test/java/io/legado/app/core/host/inkgrain
python3 data_scripts/check-core-purity.py core/src/test/java/io/legado/app/core/host/readingplinth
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
12 件全部 IN-BAND：Model 有效行 29、Host 有效行 164-167、Stats 有效行 23、Test 有效行 137-142；物理行均远低于 600 行单文件上限。

## 5. 三节自检

### 5.1 二阶三阶影响

- 直接效果：三包各自产出不可变状态快照（`HingeState` / `GrainState` / `PlinthState`）与事件封闭集合，Host 是纯迁移器；视觉 / 壳层只消费快照、把动作翻译成事件，不能就地改状态。
- 谁将来消费：书箱开合控件接包 A（负荷比与双铰建议），宣纸纹理渲染接包 B（颗粒粗细与晕散提示），阅读支架渲染接包 C（重心偏移与配重建议）；`Stats.snapshot(): Map<String, Int>` 供后续接线观测打点。
- 二阶后果：三包物理隔离、互不 import，单包改坏不会经引用链把另外两包带红；不可变快照让接线侧无需担心并发改状态。三阶后果：`Mark / Stage / Stats` 三件套在三包同构，后续第四个宿主状态机可照此模板，但按既有 siblingFree 口径不预先抽公共基类；三包公开简单名与仓内其他宿主包无跨包同名冲突（见 §3.2），接线时仍应按全限定名引用。
- 回收面：三包参数都在 Host 内内存持有，不落盘；后续若要跨会话保留，应另起持久化件，不要在本 Host 内引入 IO。包 A 的 [0,180] 角度、[0.05,8] 重量、150°/4.5kg 双铰阈值，包 B 的 [0,1] 墨量 / 纸纹、0.85/0.6 晕散阈值，包 C 的 [0,60] 倾角、[3,80] 书厚、1.0 配重阈值，都是 companion 常量，接线侧不应在外部复刻一份数值口径。

### 5.2 反例与边界

1. 空数据：包 A 未设角度落 Empty，`SetWeight` 先到只暂存重量、不崩；包 B 未设墨量落 Empty，`SetPaper` 先到不崩；包 C 未设倾角落 Empty，`SetThick` 先到不崩。三包空态不计 rejected、不留空白态。
2. 越界与非法入参：三包两个输入通道各自双向钳制（区间见 §2）；NaN / Infinite 显式拒入进 Failed，Failed 态后续业务事件计 rejected 不抛异常。`Stage.Failed` 枚举保留供后续扩展。
3. 重复与一次性：三包同一归一化规格重复投递计 idempotent、不计 success；`Reset` 只清状态与降级标记，累计统计（eventTotal / rejected 等）保留，跨 Reset 可对账。
4. 浮点边界：包 A 负荷比在 Heavy 宽开下被 `min(1, …)` 封顶；包 B 颗粒粗细在墨量 / 纸纹满档时恰为 5、双零时恰为 1；包 C 偏移在满倾角 50mm 书厚时恰为 1.0，`>1.0` 判定不取等号，故恰好 1.0 不触发配重。测试以 1e-4 容差断言。
5. 能力回落：三包只做单维参数到单维结果的折算，不承担铰链结构强度校核、纸张洇墨扩散建模、台座机械稳定性校核；后续若需要物理仿真口径，应另起模型件。
6. 模式迁移死路：三包 Failed 态不响应任何业务事件；降级标记是一次性置位，复位只走 Reset 或重建 Host，不在常规事件里清零。

### 5.3 认知成本

- 本单延续既有 HostState/HostAction 口径，每包再加 `Mark`（事件处置标记）、`Stage`（宿主显式状态）、`Stats`（只读累计）三件套；三包枚举各自独立声明，前缀区分。
- 命名澄清：`Stats` 各包只取自己的统计子集——包 A 无 blooming / needWeight 键位，包 B 无 doubleHinge / needWeight 键位，包 C 无 doubleHinge / blooming 键位；缺省键位恒为 0 不是漏实现，接线读 Stats 时勿误读为「应有非零值」。
- 概念数量可控：每包一个 Host 迁移器、一份 Model 数据契约、一份 Stats，上手只需理解「事件进、快照出」一条主线。各包 `degraded` 是一次性置位的降级标记，复位只走 Reset 或重建 Host。
- 保留位说明：三包 `Stage.Failed` 当前内部触发路径仅限 NaN / Infinite 输入；验收勿把「常规态不可达」误读为缺迁移分支。

## 6. 未验证项

- 编译：未验证，待云端 CI（green-next）。本地未跑 `gradlew` / `gradle` / `javac` / `kotlinc`，未污染工作区与缓存。
- 单测运行：42 条 `@Test` 未在本地执行通过，待云端 CI 跑全量单测后确认；本报告不采信自评，验收代理将独立重算每条判据。
- 壳层接线：三包公开状态机暂无生产调用方，待后续接线单。
- 未执行任何 git 写操作：未 add / commit / push / restore。

## 7. 交接

- 待壳层接线：`ShelfhingeHost` / `InkgrainHost` / `ReadingplinthHost` 及各自 State/Stats 公开符号暂无外部引用，建议接线单点名为书箱开合控件域、宣纸纹理渲染域、阅读支架渲染域；接线单应给 `check-orphan-entries.py` 补 `--roots core/src/main/java/io/legado/app/core/host` 复扫，避免重蹈「写完没人调」三绿事故。
- 观察项（非本单缺陷）：`check-orphan-entries.py` 默认根不含 `core/host` 新子目录，新层写码期间孤儿闸对本层天然失明，建议主控在闸配置里补 host 根目录。
- 跨模块问题记录：包 A 的开合角 / 书重、包 B 的墨量 / 纸纹、包 C 的倾角 / 书厚口径都是本包内收口，壳层不要再另立一套钳制或阈值算法；渲染层只消费 `loadRatio / grainSize / centerShift` 与布尔建议位。
- 同名提示：本包 B 的 `GrainSpec` / `GrainState` 简单名与 `papergrain` 包自有类型同形不同义（§3.2 已核），后续若新增同名类型，接线单按全限定名区分。

## 8. 回执

域: core/host/{shelfhinge,inkgrain,readingplinth}
未验证: 编译+单测，待 green-next
state: 待验
RECEIPT: W443 | 新建 12 | 测试 42 条 | 判废 0 | 对照组 0
