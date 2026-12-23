# 写码 W612 批单：shelfmeniscus3 / inkpalegreen3 / readingchartarium3（20261207）

## 一、范围与白名单

本单只新建以下 12 个文件，未修改、未删除任何既有文件，未动其它包目录，未改 Gradle / 配置 / 脚本。

main（纯 JVM 宿主状态机三件套）：

- `core/src/main/java/io/legado/app/core/host/shelfmeniscus3/Model.kt`
- `core/src/main/java/io/legado/app/core/host/shelfmeniscus3/Host.kt`
- `core/src/main/java/io/legado/app/core/host/shelfmeniscus3/Stats.kt`
- `core/src/main/java/io/legado/app/core/host/inkpalegreen3/Model.kt`
- `core/src/main/java/io/legado/app/core/host/inkpalegreen3/Host.kt`
- `core/src/main/java/io/legado/app/core/host/inkpalegreen3/Stats.kt`
- `core/src/main/java/io/legado/app/core/host/readingchartarium3/Model.kt`
- `core/src/main/java/io/legado/app/core/host/readingchartarium3/Host.kt`
- `core/src/main/java/io/legado/app/core/host/readingchartarium3/Stats.kt`

test（每包 18 条 @Test）：

- `core/src/test/java/io/legado/app/core/host/shelfmeniscus3/RimHostTest.kt`
- `core/src/test/java/io/legado/app/core/host/inkpalegreen3/ChalkHostTest.kt`
- `core/src/test/java/io/legado/app/core/host/readingchartarium3/SheetHostTest.kt`

白名单依赖：仅 kotlin 标准库（`kotlin.math.floor`）与 JUnit4（`org.junit.Test` / `org.junit.Assert.*`）。三包互不 import，也不引用仓内既有类；无 android/androidx/java.io/java.nio/Date/currentTimeMillis/println/日志/反射/线程/协程/kotlin.random。

## 二、三包判据逐字复述

公共形态：Model 为全 val 不可变 data class；Host 持有 `private var model` 与 `private val stats`，暴露 `dispatch(e)` / `snapshot()` / `statsSnapshot()` / `score(): Double` / `state()`，companion 内仅 `val Empty`；Stats 为 data class，字段全 `var xxx: Int = 0`，未手写 copy/equals/hashCode/toString/componentN。

计数口径：`eventTotal` 每个 dispatch +1；`rejectedCount` 非法入参被拒 +1，状态与其余计数不变；`clampedCount` 入参或增量被钳到边界且事件被接受 +1，一次事件至多一次；`<flag>Count` 接受且非幂等后回读该 flag 为 true +1；`idempotentCount` 接受但归一化后状态与之前完全相等（无钳制）+1，不加 success；`successCount` 接受且产生状态变化 +1。不变式：`eventTotal == successCount + idempotentCount + rejectedCount`。`scorePermille = floor(score*10000 + 0.5).toInt()`，snapshot 键序 = Model 字段声明顺序（数值在前、flag 在后），收尾追加 `scorePermille`。

### A 包 shelfmeniscus3（液面边缘与弯度）

- Model `RimModel(rim: Int, bow: Int, sharp: Boolean, bowed: Boolean)`，区间 rim [0,200]、bow [0,64]，Empty 全 0/false。
- 事件 `sealed class RimEvent`：`Seat(rim: Int, bow: Int)`、`File(delta: Int)`（加到 rim，可为负，不拒绝）、`Depress(delta: Int)`（加到 bow，可为负，不拒绝）、`object Reset : RimEvent()`。
- Seat：任一 <0 拒绝；否则各自 coerce 到区间，任一被改 clampedCount+1。
- File/Depress：只做加法后 coerce 到区间，越界 clampedCount+1；delta==0 且无越界 → 幂等。
- flag：`sharp = rim >= 150`、`bowed = bow >= 48`，用 rimSet/bowSet 守卫回读；两个 flag 分别由不同字段决定，未改写字段保留旧值，不用默认值误判。
- `score = 0.55*(rim/200.0) + 0.45*(bow/64.0)`。Reset 回全零/false，本来即空态计幂等。
- Host `RimHost`，测试 `RimHostTest`。

### B 包 inkpalegreen3（淡绿釉，含 NaN/Inf）

- Model `ChalkModel(chalk: Double, wash: Double, matte: Boolean, fluid: Boolean)`，区间 chalk [0.0,12.0]、wash [0.0,1.5]，Empty 全 0.0/false。
- 事件 `sealed class ChalkEvent`：`Blend(chalk: Double, wash: Double)`、`Add(delta: Double)`（加到 chalk）、`Thin(delta: Double)`（加到 wash）、`object Reset : ChalkEvent()`。
- 任一 Double 入参 `!isFinite()`（NaN 与 ±Inf）拒绝；NaN 一条、+Inf 一条真实可达分支测试。
- 其余钳制语义同 A；delta 允许负数，等价反向，不拒绝；上下界可达。
- flag：`matte = chalk >= 9.0`、`fluid = wash >= 1.0`，setter 守卫。
- `score = 0.6*(chalk/12.0) + 0.4*(wash/1.5)`。
- Host `ChalkHost`，测试 `ChalkHostTest`。

### C 包 readingchartarium3（图表厅，含 latch）

- Model `SheetModel(sheet: Int, margin: Int, packed: Boolean, wideMargin: Boolean)`，区间 sheet [0,48]、margin [0,16]，Empty 全 0/false。
- 事件 `sealed class SheetEvent`：`Stock(sheet: Int, margin: Int)`、`Add(delta: Int)`（加到 sheet）、`Inset(delta: Int)`（加到 margin）、`object Reset : SheetEvent()`。
- 拒绝路径仅一条：Stock 任一字段 <0；Add/Inset 的 delta 允许负数，不拒绝，只钳制；上下界可达。
- latch：`packed`（sheet>=40）一旦 true 不回落；`wideMargin`（margin>=12）可回落。latch 置真那一事件计 `packedCount`（仅 false→true 翻沿计一次）。
- `score = 0.65*(sheet/48.0) + 0.35*(margin/16.0)`，不受 latch 影响。
- Host `SheetHost`，测试 `SheetHostTest`。

## 三、文件与行数清单

shelfmeniscus3：Model.kt 39 行；Stats.kt 25 行；Host.kt 118 行；RimHostTest.kt 209 行。
inkpalegreen3：Model.kt 39 行；Stats.kt 25 行；Host.kt 126 行；ChalkHostTest.kt 205 行。
readingchartarium3：Model.kt 39 行；Stats.kt 25 行；Host.kt 118 行；SheetHostTest.kt 210 行。

合计：12 个新文件，main 九件 554 行，test 三件 624 行，总计 1178 行。

## 四、四闸末行原文

闸1 依赖：`forbidden_import=[]` `forbidden_body_token=[]` `cross_host_import=[]` `app_pkg_import=[]`。
闸2 占位：`ignore_total=0` `placeholder_assertions=[]`。
闸3 契约：`test_total=54 per_pkg=18/18/18 test_class_match=3/3`。
闸4 红线：`handwritten_override=[]` `minByOrNull_pair=0` `Reset_paren=0`。

GATE: PASS（四闸全过，五层查重无重复）

自检脚本：`/tmp/w612_check.py`，脚本内写死 12 个显式路径，无 glob、无整仓扫描。

## 五、五层查重结果

1. 包内方法名重复：`dup_method_in_pkg=[]`，无重复。
2. 三包同名测试方法：`dup_test_name={}`，无跨包同名；测试名分别带 `rim3` / `chalk3` / `sheet3` 前缀。
3. 相同断言行：重复行仅为 JUnit 通用断言模板（空态 score=0.0、permille=0、eventTotal=0、success/rejected/clamped/idempotent 计数等值比对），无相同业务算式断言重复。
4. Model 字段与 snapshot 键同序同集：三包均 `True`——A `rim, bow, sharp, bowed`；B `chalk, wash, matte, fluid`；C `sheet, margin, packed, wideMargin`，键序与声明顺序一致，末尾 `scorePermille`。
5. 跨文件大段重复：跨 Host 三件重叠行为注释与模板方法骨架（dispatch / when / commit / snapshot 收口结构），测试间重叠为 setup 与通用断言；无整段业务算法复制。

## 六、基准复算（python 复算，公式为准）

A 包：

- Empty：`0.55*0/200.0 + 0.45*0/64.0 = 0.0`，permille 0。
- `Seat(150,48)`：`0.55*150/200.0 + 0.45*48/64.0 = 0.4125 + 0.3375 = 0.75`，permille 7500；sharp=true、bowed=true。
- 多事件终态 `Seat(100,32) File(20) Depress(16)` → rim120/bow48：`0.55*120/200.0 + 0.45*48/64.0 = 0.33 + 0.3375 = 0.6675`，permille 6675；sharp=false、bowed=true。

B 包：

- Empty：`0.0`，permille 0。
- `Blend(9.0,1.0)`：`0.6*9/12.0 + 0.4*1.0/1.5 = 0.45 + 0.2666667 = 0.7166667`，permille 7167；matte=true、fluid=true。
- 续 `Thin(1.0)` → wash 钳 1.5：`0.6*9/12.0 + 0.4*1.5/1.5 = 0.45 + 0.4 = 0.85`，permille 8500。

C 包：

- Empty：`0.0`，permille 0。
- `Stock(40,12)`：`0.65*40/48.0 + 0.35*12/16.0 = 0.5416667 + 0.2625 = 0.8041667`，permille 8042；packed=true、wideMargin=true。
- 续 `Stock(10,4)`：`0.65*10/48.0 + 0.35*4/16.0 = 0.1354167 + 0.0875 = 0.2229167`，permille 2229；packed latch 保持 true、wideMargin=false。
- 多事件终态 `Stock(24,8) Add(8) Inset(4)` → sheet32/margin12：`0.65*32/48.0 + 0.35*12/16.0 = 0.4333333 + 0.2625 = 0.6958333`，permille 6958；packed=false、wideMargin=true。

参考基准交叉核对：B 7167/8500、C 8042/2229 与公式复算一致，无差异。

## 七、新发现问题

1. 参考基准 A 第二步存在内部不一致：派单参考写「再 `File(-100)` → rim 钳 0、sharp=false、bowed 仍 true、0.3375、3375」，但按判据「File 加法后 coerce」公式，rim = 150 + (-100) = 50（仍在 [0,200]，不触下界），对应 score = `0.55*50/200.0 + 0.45*48/64.0 = 0.1375 + 0.3375 = 0.475`，permille 4750。二者冲突，按规格「冲突以公式为准」实现；本单测试未引用该参考第二步数值，另以自洽多事件序列收口。请验收时留意此参考条目与公式的出入。
2. 从属判定二阶陷阱：本单未触发误判。守卫口径记录——sharp/matte/packed 只在 rim/chalk/sheet 本次被改写后回读；bowed/fluid/wideMargin 只在 bow/wash/margin 改写后回读；File/Depress/Add/Thin/Inset 路径中未改写字段对应的旧 flag 原样保留，绝不用默认值（false/0）回读。W586 教训（第二字段未设前拿默认值误判）在本三包均以 `xxxSet` 守卫收口。
3. 阈值来源：三包全部阈值（区间上下界、flag 闸门 150/48、9.0/1.0、40/12、权重 0.55/0.45、0.6/0.4、0.65/0.35）均逐字来自派单，无自拟、无改动；规格未留白阈值项。
4. B 包 Double 钳制比较用 `new != raw`；NaN/±Infinity 在 `isFinite()` 检查处先拒绝，不进入钳制与幂等分支，避免 NaN 比较污染状态。
5. C 包 latch 计数口径：仅 `!model.packed && next.packed` 翻沿那一事件计 `packedCount`；重复保持 true 不再累加；Reset 把 latch 一并清零，并有专项测试覆盖。wideMargin 不 latch，随边距可真可假。
6. 二阶影响推演：三包状态机互相独立、无共享可变状态；Stats 计数只增不参与判定；Reset 不清累计统计（与同族体例一致）。flag 回落路径（A/B 双 flag 回落、C 仅 wideMargin 回落）均有对应测试。

## 八、未验证项与 state

- 未在本地编译与跑单测：禁本地编译（不跑 gradlew/gradle/javac/kotlinc/kotlin，不跑 kotlin-syntax-lint），编译与 JUnit 结果留云端 CI 验证。
- 状态机确定性、边界钳制、拒绝/幂等/latch 分支已由 54 条单测断言收口，但断言是否全部通过待 CI 实跑确认。
- 空数据、断网等运行期边界不在本纯 JVM 包职责内；本包不持有任何平台资源。

域: core/host 纯 JVM
未验证: 编译与单测（禁本地编译，留云端 CI）
state: 待验
RECEIPT: shelfmeniscus3, inkpalegreen3, readingchartarium3
