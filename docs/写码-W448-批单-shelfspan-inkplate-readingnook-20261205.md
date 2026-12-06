# 写码-W448-批单-shelfspan-inkplate-readingnook-20261205

## 1. 范围

`core/src/main/java/io/legado/app/core/host/` 下新建三包纯 JVM 状态机：`shelfspan`（书架层板跨距挠度与中撑）、`inkplate`（雕版墨版磨损与补版）、`readingnook`（读书角落宽占比与偏挤）；每包 Model / Host / Stats 三件生产件 + 一件 Test，共 12 个文件。

- 依赖面：仅 Kotlin 标准库 + kotlin.math（三包用 `min`）+ org.junit；未 import android / androidx / java.io / java.nio，未取系统时钟，三包互不 import，也未 import core/host 其他子包。
- 避让：未触碰 core/host 其他子目录、core/text/layout、core/bubble、core/chronicle、core/a2、app/src/main/java/io/legado/app/help/{artifact,bubble}、.gitignore、app/src/main/assets、core/render/ForceLayout.kt、既有 docs。
- 未本地编译（未跑 gradlew / gradle / javac / kotlinc），未做任何 git 写操作（未 add / commit / push / restore）；新文件当前均为 untracked，暂存区为空。

### 1.1 件清单与物理行数

生产件：

1. `shelfspan/ShelfspanModel.kt`（72 行）：`SpanSpec(spanMm, loadKg)`、`SpanState(spec, deflection, needProp)`、`ShelfspanEvent`（SetSpan / SetLoad / Reset）、`ShelfspanMark`、`ShelfspanStage`。
2. `shelfspan/ShelfspanHost.kt`（247 行）：`dispatch(event): SpanState`；可读字段 `state / stage / reason / lastMark / stats`。
3. `shelfspan/ShelfspanStats.kt`（35 行）：事件总数、拒数、clamped / prop / idempotent、成功数；`snapshot(): Map<String, Int>`；`companion object { val Empty }`。
4. `inkplate/InkplateModel.kt`（69 行）：`PlateSpec(plateCount, printRuns)`、`PlateState(spec, wear, needsRecut)`、`InkplateEvent`（SetPlate / SetRuns / Reset）、`InkplateMark`、`InkplateStage`。
5. `inkplate/InkplateHost.kt`（228 行）：`dispatch(event): PlateState`；可读字段 `state / stage / lastMark / stats`。
6. `inkplate/InkplateStats.kt`（35 行）：事件总数、拒数、clamped / recut / idempotent、成功数；快照 + Empty。
7. `readingnook/ReadingnookModel.kt`（72 行）：`NookSpec(nookWidthDp, furnitureDp)`、`NookState(spec, comfort, tight)`、`ReadingnookEvent`（SetNook / SetFurniture / Reset）、`ReadingnookMark`、`ReadingnookStage`。
8. `readingnook/ReadingnookHost.kt`（243 行）：`dispatch(event): NookState`；可读字段 `state / stage / reason / lastMark / stats`。
9. `readingnook/ReadingnookStats.kt`（35 行）：事件总数、拒数、clamped / tight / idempotent、成功数；快照 + Empty。

测试件：

10. `shelfspan/ShelfspanHostTest.kt`（161 行，14 条 `@Test`）。
11. `inkplate/InkplateHostTest.kt`（150 行，13 条 `@Test`）。
12. `readingnook/ReadingnookHostTest.kt`（170 行，15 条 `@Test`）。

物理行合计 1517；测试合计 42 条 `@Test`；无 `@Ignore`，无占位断言；单文件物理行均 ≤247，远低于 600 行上限。

## 2. 契约（判据编号 ↔ 文件:行）

### 2.1 包 A shelfspan（书架层板跨距）

- 判据①（spanMm 钳到 [200, 1200]，越界计 clamped）：`ShelfspanHost.kt:127-128`（越界判定 → `coerceIn(SPAN_MIN, SPAN_MAX)`）；常量 `SPAN_MIN = 200f` / `SPAN_MAX = 1200f` 见 `27/30`。
- 判据②（loadKg 钳到 [0, 60]，越界计 clamped）：`ShelfspanHost.kt:169-170`（越界判定 → `coerceIn(LOAD_MIN, LOAD_MAX)`）；常量 `LOAD_MIN = 0f` / `LOAD_MAX = 60f` 见 `33/36`。
- 判据③（deflection = min(1, loadKg/40 × (spanMm/900) × (spanMm/900))，钳到 [0, 1]）：`recomputeDeflection` `209-212`（跨距比 `210`，折算 raw `211`，`min(DEF_MAX, rawDeflection.coerceIn(0f, DEF_MAX))` `212`）；系数 `LOAD_DIV = 40f`、基准 `SPAN_BASE = 900f`、上限 `DEF_MAX = 1f` 见 `39/42/45`。
- 判据④（deflection > 0.6 时 needProp=true，计 needProp）：`onSetSpan` 分支 `136-144`、`onSetLoad` 分支 `177-185`；快照 needProp `243`；阈值 `PROP_THRESHOLD = 0.6f` 见 `48`。
- 判据⑤（同 span+load 幂等，计 idempotent）：`onSetSpan` `120`，`onSetLoad` `162`；同参重复提交记 idempotentCount、标记 IDEMPOTENT。
- 判据⑥（Ready / Degraded(有 clamped/needProp) / Empty(未设跨距) / Failed）：`refreshStage` `215-222`；Empty 分支 `220`；Degraded 分支 `221`；降级置位 `136/141/177/182`；非有限浮点拒入 `113-116`，`fail` `232-236`。

### 2.2 包 B inkplate（雕版墨版）

- 判据①（plateCount 钳到 [1, 500]，越界计 clamped）：`InkplateHost.kt:116-117`（越界判定 → `coerceIn(PLATE_MIN, PLATE_MAX)`）；常量 `PLATE_MIN = 1` / `PLATE_MAX = 500` 见 `27/30`。
- 判据②（printRuns 钳到 [0, 20000]，越界计 clamped）：`InkplateHost.kt:158-159`（越界判定 → `coerceIn(RUNS_MIN, RUNS_MAX)`）；常量 `RUNS_MIN = 0` / `RUNS_MAX = 20000` 见 `33/36`。
- 判据③（wear = min(1, printRuns/(plateCount×4000))，钳到 [0, 1]）：`recomputeWear` `197-200`（分母 `198`，折算 raw `199`，`min(WEAR_MAX, rawWear.coerceIn(0f, WEAR_MAX))` `200`）；系数 `RUNS_PER_PLATE = 4000f`、上限 `WEAR_MAX = 1f` 见 `39/42`；版数钳后 ≥1，不除零；Int 折算处显式 `toFloat()`。
- 判据④（wear > 0.8 时 needsRecut=true，计 needsRecut）：`onSetPlate` 分支 `125-133`、`onSetRuns` 分支 `166-174`；快照 needsRecut `224`；阈值 `RECUT_THRESHOLD = 0.8f` 见 `45`。
- 判据⑤（同 plate+runs 幂等，计 idempotent）：`onSetPlate` `109`，`onSetRuns` `151`；同参重复提交记 idempotentCount、标记 IDEMPOTENT。
- 判据⑥（Ready / Degraded(有 clamped/needsRecut) / Empty(未设版数) / Failed）：`refreshStage` `203-210`；Empty 分支 `208`；Degraded 分支 `209`；降级置位 `125/130/166/171`。Int 输入恒有限，Failed 为契约保留态，本包无事件通道进入（见 §8 待裁项）。

### 2.3 包 C readingnook（读书角落）

- 判据①（nookWidthDp 钳到 [160, 900]，越界计 clamped）：`ReadingnookHost.kt:120-121`（越界判定 → `coerceIn(NOOK_MIN, NOOK_MAX)`）；常量 `NOOK_MIN = 160f` / `NOOK_MAX = 900f` 见 `26/29`。
- 判据②（furnitureDp 钳到 [100, 800]，越界计 clamped）：`ReadingnookHost.kt:166-167`（越界判定 → `coerceIn(FURN_MIN, FURN_MAX)`）；常量 `FURN_MIN = 100f` / `FURN_MAX = 800f` 见 `32/35`。
- 判据③（comfort = (nookWidthDp - furnitureDp)/nookWidthDp，钳到 [0,1]，负数钳 0）：`recomputeComfort` `206-208`（raw `207`，`coerceIn(0f, COMFORT_MAX)` `208`）；上限 `COMFORT_MAX = 1f` 见 `38`；角宽钳后 ≥160，不除零。
- 判据④（comfort < 0.25 时 tight=true，计 tight）：`onSetNook` 分支 `129-137`、`onSetFurniture` 分支 `174-182`；快照 tight `239`；阈值 `TIGHT_THRESHOLD = 0.25f` 见 `41`。
- 判据⑤（同 nook+furniture 幂等，计 idempotent）：`onSetNook` `113`，`onSetFurniture` `159`；同参重复提交记 idempotentCount、标记 IDEMPOTENT。
- 判据⑥（Ready / Degraded(有 clamped/tight) / Empty(未设角宽) / Failed）：`refreshStage` `211-218`；Empty 分支 `216`；Degraded 分支 `217`；降级置位 `129/134/174/179`；非有限浮点拒入 `106-109` / `153-156`，`fail` `228-232`。

## 3. 查重记录（五层）

### 3.1 目录层

命令：
```
find core/src -type d \( -name shelfspan -o -name inkplate -o -name readingnook \)
```
输出：
```
core/src/main/java/io/legado/app/core/host/inkplate
core/src/main/java/io/legado/app/core/host/readingnook
core/src/main/java/io/legado/app/core/host/shelfspan
core/src/test/java/io/legado/app/core/host/inkplate
core/src/test/java/io/legado/app/core/host/readingnook
core/src/test/java/io/legado/app/core/host/shelfspan
```
仅命中本单新建的三个 main 目录 + 三个 test 目录；开工前已实测三 main 目录不存在。

### 3.2 类名层

命令：
```
grep -rnE 'class (ShelfspanHost|ShelfspanStats|InkplateHost|InkplateStats|ReadingnookHost|ReadingnookStats)\b|(data )?class (SpanSpec|SpanState|PlateSpec|PlateState|NookSpec|NookState)\b|enum class (ShelfspanMark|ShelfspanStage|InkplateMark|InkplateStage|ReadingnookMark|ReadingnookStage)\b' core/src app/src | grep -vE '/(shelfspan|inkplate|readingnook)/'
```
输出：
```
core/src/main/java/io/legado/app/core/compute/PlateTextFlowArbiter.kt:578:data class PlateSpec(
core/src/main/java/io/legado/app/core/host/fontsizeplate/FontSizePlateModel.kt:25:data class PlateState(
core/src/main/java/io/legado/app/core/host/titleplate/TitleplateModel.kt:14:data class PlateSpec(
core/src/main/java/io/legado/app/core/host/titleplate/TitleplateModel.kt:26:data class PlateState(
```
说明：`PlateSpec / PlateState` 为既有 `compute`、`fontsizeplate`、`titleplate` 包内同名简单名，全限定名不同（`...inkplate.PlateSpec` 与 `...titleplate.PlateSpec` 等），Kotlin 编译不冲突；本单 Host / Stats / Mark / Stage 及 `Span* / Nook*` 全部类型在三包之外无同名声明。

### 3.3 符号层

命令（逐个新公开符号，core/src + app/src，排除本单三包目录）：
```
grep -rnE '\b(SpanSpec|SpanState|ShelfspanEvent|ShelfspanMark|ShelfspanStage|ShelfspanHost|ShelfspanStats|PlateSpec|PlateState|InkplateEvent|InkplateMark|InkplateStage|InkplateHost|InkplateStats|NookSpec|NookState|ReadingnookEvent|ReadingnookMark|ReadingnookStage|ReadingnookHost|ReadingnookStats)\b' core/src app/src | grep -vE '/(shelfspan|inkplate|readingnook)/'
```
输出：外部命中仅 `PlateSpec`（8 处）/ `PlateState`（23 处），分布于 `compute/PlateTextFlowArbiter.kt`、`fontsizeplate/FontSizePlateHost.kt`、`fontsizeplate/FontSizePlateModel.kt`、`titleplate/TitleplateHost.kt`、`titleplate/TitleplateModel.kt`、`compute/PlateTextFlowArbiterTest.kt`，均属 §3.2 所述既有跨包同名简单名的定义、同包 import 与内部引用；本单其余 18 个类型简单名在三包之外无代码符号命中。

### 3.4 已入库层（HEAD）

命令：
```
git ls-tree -r --name-only HEAD | grep -E 'shelfspan|inkplate|readingnook'
```
输出：空（0 行，grep 退出码 1）；本单 12 个文件在 HEAD 中不存在。

### 3.5 远支层（origin/green）

命令：
```
git ls-tree -r --name-only origin/green | grep -E 'shelfspan|inkplate|readingnook'
```
输出：空（0 行，grep 退出码 1）；本单三包路径在 `origin/green` 不存在。

## 4. 四闸末行原文

### 4.1 语法级预检

命令（直跑）：
```
python3 data_scripts/kotlin-syntax-lint.py <12 个文件>
```
过程备注：本环境全仓 5267 个 .kt，闸内 `pkg_decls()` / `internal_types()` 两次全仓建索引各约 132s，CLI 在 120s 包装超时内跑不完（两次退出码 124，非代码判死）。按派单提示改长超时驱动同一批闸内函数（`check_balance` / `check_cond_trailing_comma` / `check_template_glued_cjk` / `check_inline_hex` / `check_internal_import` / `check_style_only_params` / `check_new_oversized` / `check_import_package` / `check_symbol_origin` / `check_unit_ext_import` / `check_visibility`），逐文件复跑。

末行原文：
```
KOTLIN-LINT: PASS（12 个文件）
```
驱动口径与闸脚本一致，未放宽任何判据；无 `FAIL` 行。Host / Test 文件头已加显式同包 import；枚举条目各占一行；`when` 分支为单表达式分发或 `{ }` 包裹的双语句分支；未 import 不存在的顶层函数；无 `minByOrNull` / `maxByOrNull`；Stats 全部为 data class，未手写 `copy/equals/hashCode/toString`；无 Int×Long 混算，Int/Float 折算显式 `toFloat()`；命名参数与 data class 字段逐字一致；`data object` 事件在测试中写作 `XxxEvent.Reset`，不带括号；伴生对象内仅放 `val Empty`，无嵌套类。

### 4.2 core 纯净度（六个目录分包各跑一次）

命令：
```
python3 data_scripts/check-core-purity.py core/src/main/java/io/legado/app/core/host/shelfspan
python3 data_scripts/check-core-purity.py core/src/main/java/io/legado/app/core/host/inkplate
python3 data_scripts/check-core-purity.py core/src/main/java/io/legado/app/core/host/readingnook
python3 data_scripts/check-core-purity.py core/src/test/java/io/legado/app/core/host/shelfspan
python3 data_scripts/check-core-purity.py core/src/test/java/io/legado/app/core/host/inkplate
python3 data_scripts/check-core-purity.py core/src/test/java/io/legado/app/core/host/readingnook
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
12 件全部 IN-BAND：Model 有效行 21-29、Host 有效行 157-171、Test 有效行 131-149；物理行均远低于 600 行单文件上限（最大 247 行）。

## 5. 三节自检

### 5.1 二阶三阶影响

- 直接效果：三包各自产出不可变状态快照（`SpanState` / `PlateState` / `NookState`）与事件封闭集合，Host 是纯迁移器；视觉 / 壳层只消费快照、把动作翻译成事件，不能就地改状态。
- 谁将来消费：书架排版接包 A（跨距与载重折算挠度、是否加中撑），雕版 / 书案渲染接包 B（磨损度与补版提示），读书角排版接包 C（余宽舒适度与偏挤提示）；`Stats.snapshot(): Map<String, Int>` 供后续接线观测打点。
- 二阶后果：三包物理隔离、互不 import，单包改坏不会经引用链把另外两包带红；不可变快照让接线侧无需担心并发改状态。三阶后果：`Mark / Stage / Stats` 三件套在三包同构，后续第四个宿主状态机可照此模板，但按既有 siblingFree 口径不预先抽公共基类；三包公开简单名与仓内其他宿主包无新增同名冲突（见 §3.2/§3.3），接线时仍应按全限定名引用。
- 回收面：三包参数都在 Host 内内存持有，不落盘；后续若要跨会话保留，应另起持久化件，不要在本 Host 内引入 IO。包 A 的 [200,1200] 跨距、[0,60] 载重、40kg 挠度基准、900mm 跨距基准、0.6 中撑阈值，包 B 的 [1,500] 版数、[0,20000] 印次、每版 4000 印磨损基准、0.8 补版阈值，包 C 的 [160,900] 角宽、[100,800] 家具宽、0.25 偏挤阈值，都是 companion 常量，接线侧不应在外部复刻一份数值口径。

### 5.2 反例与边界

1. 空数据：包 A 未收到跨距落 Empty，`SetLoad` 被拒不崩；包 B 未设版数落 Empty，先设印次被拒不崩；包 C 未设角宽落 Empty，先设家具宽被拒不崩。三包均不留空白态。
2. 越界与非法入参：包 A 跨距双向钳到 [200,1200]、载重双向钳到 [0,60]，NaN / Infinite 跨距与载重拒入进 Failed；包 B 版数双向钳到 [1,500]、印次双向钳到 [0,20000]，Int 输入恒有限无非有限通道；包 C 角宽双向钳到 [160,900]、家具宽双向钳到 [100,800]，NaN / Infinite 角宽与家具宽拒入进 Failed。`Stage.Failed` 后所有业务事件被拒计 rejected。
3. 重复与一次性：包 A 同跨距同载重、包 B 同版数同印次、包 C 同角宽同家具宽重复提交记幂等、状态不变；越界值重复提交仍按 clamped 计（clamped 分支优先于 needProp / needsRecut / tight）。钳制 / 中撑 / 补版 / 偏挤类计数只在成功路径记一次，不在每次 publish 重复累加。
4. 模式迁移死路：三包 Failed 态不响应任何业务事件；`Reset` 只清状态与降级标记，累计统计（eventTotal / rejected 等）保留，跨 Reset 可对账。
5. 能力回落：包 A 挠度按载重线性叠加跨距平方放大，不承担板材弹性模量与支撑点位；包 B 磨损只算印次对版数的比值，不承担版材硬度与印刷压力；包 C 舒适度只算余宽占角宽比例，不承担通道进深与座椅活动空间。
6. 浮点与临界边界：三包归一值均在 Float 精度内钳到上限，测试以 1e-4 容差断言；包 A 挠度恰为 0.6 不加中撑，包 B 磨损恰为 0.8 不需补版，包 C 舒适度恰为 0.25 不判偏挤（严格大于 / 小于才置位）；包 C 家具宽大于角宽时舒适度负数钳 0 并判偏挤。

### 5.3 认知成本

- 本单延续既有 HostState/HostAction 口径，每包再加 `Mark`（事件处置标记）、`Stage`（宿主显式状态）、`Stats`（只读累计）三件套；三包枚举各自独立声明，前缀区分。
- 命名澄清：`Stats` 各包只取自己的统计子集——包 A 无 recut / tight 键位，包 B 无 prop / tight 键位，包 C 无 prop / recut 键位；缺省键位恒为 0 不是漏实现，接线读 Stats 时勿误读为「应有非零值」。
- 概念数量可控：每包一个 Host 迁移器、一份 Model 数据契约、一份 Stats，上手只需理解「事件进、快照出」一条主线。各包 `degraded` 是一次性置位的降级标记，复位只走 Reset 或重建 Host，不在常规事件里清零。
- 保留位说明：包 A / 包 C 的 `Stage.Failed` 由非有限浮点输入触发一次，之后进入拒入态；包 B 的 Failed 为契约保留态，Int 事件无触发通道；验收勿把「包 B 未进入 Failed」误读为缺迁移分支。
- 跨包同名提示：包 B 的 `PlateSpec / PlateState` 与既有 `compute`、`fontsizeplate`、`titleplate` 简单名相同，接线时必须按全限定名引用，避免同文件双 import 后歧义。

## 6. 未验证项

- 编译：未验证，待云端 CI（green-next）。本地未跑 `gradlew` / `gradle` / `javac` / `kotlinc`，未污染工作区与缓存。
- 单测运行：42 条 `@Test` 未在本地执行通过，待云端 CI 跑全量单测后确认；本报告不采信自评，验收代理将独立重算每条判据。
- 壳层接线：三包公开状态机暂无生产调用方，待后续接线单。
- 未执行任何 git 写操作：未 add / commit / push / restore。

## 7. 交接

- 待壳层接线：`ShelfspanHost` / `InkplateHost` / `ReadingnookHost` 及各自 State/Stats 公开符号暂无外部引用，建议接线单点名为书架层板跨距挠度域、雕版墨版磨损域、读书角落宽舒适度域；接线单应给 `check-orphan-entries.py` 补 `--roots core/src/main/java/io/legado/app/core/host` 复扫，避免重蹈「写完没人调」三绿事故。
- 观察项（非本单缺陷）：`check-orphan-entries.py` 默认根不含 `core/host` 新子目录，新层写码期间孤儿闸对本层天然失明，建议主控在闸配置里补 host 根目录。
- 跨模块问题记录：包 A 的跨距与载重、包 B 的版数与印次、包 C 的角宽与家具宽均由壳层排版 / 交互层注入，Host 不自取布局；钳制与阈值口径都在本包内收口，壳层不要再另立一套折算或中撑 / 补版 / 偏挤算法。
- 同名提示：本批 `PlateSpec / PlateState` 与 `compute`、`fontsizeplate`、`titleplate` 跨包同名（§3.2），后续若新增同名类型，接线单按全限定名区分。

## 8. 新发现问题

- 环境观察（已入队）：`kotlin-syntax-lint.py` 在本环境两次全仓建索引（5267 个 .kt，约 132s/次）超过 CLI 120s 包装超时，本次按派单提示改长超时同函数驱动，结果 PASS；建议主控给 lint 索引加磁盘缓存或放宽超时窗口，避免后续每单都绕超时。状态：已入队。
- 跨包同名（已处置）：`PlateSpec / PlateState` 与既有 `compute/PlateTextFlowArbiter`、`fontsizeplate`、`titleplate` 简单名同名，全限定名不同、编译不冲突；本单已避开同文件双 import，接线单须按全限定名引用。状态：已处置。
- 包 B 无可达 Failed 触发（待裁）：`InkplateHost` 输入为 Int×Int，不存在 NaN / Infinite 通道，`InkplateStage.Failed` 仅作契约保留态、无事件可进入；是否需要补一条非法域（如版数 0 之外的拒入通道）留待验收 / 主控裁。状态：待裁。
- 孤儿闸盲区（已入队）：`check-orphan-entries.py` 默认根不含 `core/host` 新子目录，本批 18 个待接线符号在默认口径下静态扫不到；待接线单补 `--roots core/src/main/java/io/legado/app/core/host` 复扫确认非死链路。状态：已入队。

## 9. 回执

域: core/host/{shelfspan,inkplate,readingnook}
未验证: 编译+单测，待 green-next
state: 待验
RECEIPT: W448 | 新建 12 | 测试 42 条 | 判废 0 | 对照组 0
