# 写码 W615 批单：shelfmeniscus4 / inkpalegreen4 / readingchartarium4（20261207）

## 一、范围与白名单

本单只新建以下 12 个文件，未修改、未删除任何既有文件，未动其它包目录，未改 Gradle / 配置 / 脚本。

main（纯 JVM 宿主状态机三件套）：

- `core/src/main/java/io/legado/app/core/host/shelfmeniscus4/Model.kt`
- `core/src/main/java/io/legado/app/core/host/shelfmeniscus4/Host.kt`
- `core/src/main/java/io/legado/app/core/host/shelfmeniscus4/Stats.kt`
- `core/src/main/java/io/legado/app/core/host/inkpalegreen4/Model.kt`
- `core/src/main/java/io/legado/app/core/host/inkpalegreen4/Host.kt`
- `core/src/main/java/io/legado/app/core/host/inkpalegreen4/Stats.kt`
- `core/src/main/java/io/legado/app/core/host/readingchartarium4/Model.kt`
- `core/src/main/java/io/legado/app/core/host/readingchartarium4/Host.kt`
- `core/src/main/java/io/legado/app/core/host/readingchartarium4/Stats.kt`

test（每包 18 条 @Test，共 54）：

- `core/src/test/java/io/legado/app/core/host/shelfmeniscus4/RimEdgeHostTest.kt`
- `core/src/test/java/io/legado/app/core/host/inkpalegreen4/ChalkTintHostTest.kt`
- `core/src/test/java/io/legado/app/core/host/readingchartarium4/SheetSealHostTest.kt`

白名单依赖：仅 kotlin 标准库（`kotlin.math.floor`）与 JUnit4（`org.junit.Test` / `org.junit.Assert.*`）。三包互不 import，也不引用仓内既有类；无 android/androidx/java.io/java.nio/Date/currentTimeMillis/println/日志/反射/线程/协程/kotlin.random。

## 二、三包判据逐字复述

公共形态：Model 为全 val 不可变 data class；Host 持有 `private var model` 与 `private val stats`，暴露 `dispatch(e)` / `snapshot()` / `statsSnapshot()` / `score(): Double` / `state()`，companion 内仅 `val Empty`；Stats 为 data class，字段全 `var xxx: Int = 0`，未手写 copy/equals/hashCode/toString/componentN。

计数口径：`eventTotal` 每个 dispatch +1；`rejectedCount` 非法入参被拒 +1，状态与其余计数不变；`clampedCount` 入参或增量被钳到边界且事件被接受 +1，一次事件至多一次（同一事件多字段同时被钳也只算 1）；`<flag>Count` 接受且非幂等后回读该 flag 为 true +1；`idempotentCount` 接受但归一化后状态与之前完全相等（无钳制）+1，不加 success；`successCount` 接受且产生状态变化 +1。不变式：`eventTotal == successCount + idempotentCount + rejectedCount`。`scorePermille = floor(score*10000 + 0.5).toInt()`，snapshot 键序 = Model 字段声明顺序（三数值在前、三 flag 在后），收尾追加 `scorePermille`。

### A 包 shelfmeniscus4（液面边缘三维：缘/弯/唇）

- Model `RimEdgeModel(rim: Int, bow: Int, lip: Int, sharp: Boolean, bowed: Boolean, lipped: Boolean)`，区间 rim [0,160]、bow [0,48]、lip [0,8]，Empty 全 0/false。
- 事件 `sealed class RimEdgeEvent`：`Seat(rim: Int, bow: Int, lip: Int)`、`File(delta: Int)`（加到 rim）、`Depress(delta: Int)`（加到 bow）、`Lip(delta: Int)`（加到 lip）、`object Reset : RimEdgeEvent()`。
- Seat：任一 <0 拒绝；否则各自 coerce 到区间，任一被改 clampedCount+1（只加 1）。
- File/Depress/Lip：加法后按各自区间 coerce，负 delta 合法，越界才 clampedCount+1；delta==0 且无越界 → 幂等。
- flag：`sharp = rim >= 120`、`bowed = bow >= 36`、`lipped = lip >= 6`，分别用 rimSet/bowSet/lipSet 守卫回读；只回读本次被改写字段所对应的 flag，未改写的 flag 保持旧值，不重算；三个 flag 均可回落。
- `score = 0.4*(rim/160.0) + 0.4*(bow/48.0) + 0.2*(lip/8.0)`。Reset 回全零/false，本来即空态计幂等。
- Host `RimEdgeHost`，测试 `RimEdgeHostTest`。

### B 包 inkpalegreen4（淡绿釉三维：白垩/水洗/罩色，含 NaN/Inf）

- Model `ChalkTintModel(chalk: Double, wash: Double, tint: Double, matte: Boolean, fluid: Boolean, tinted: Boolean)`，区间 chalk [0.0,10.0]、wash [0.0,2.0]、tint [0.0,1.0]，Empty 全 0.0/false。
- 事件 `sealed class ChalkTintEvent`：`Blend(chalk: Double, wash: Double, tint: Double)`、`Add(delta: Double)`（加到 chalk）、`Thin(delta: Double)`（加到 wash）、`Tone(delta: Double)`（加到 tint）、`object Reset : ChalkTintEvent()`。
- 任一 Double 入参 `!isFinite()`（NaN 与 ±Inf）→ 拒绝；NaN 一条、+Inf 一条真实可达分支测试。
- 其余：加法后按区间 coerce，负 delta 合法，上下界可达，越界才 clampedCount+1。
- flag：`matte = chalk >= 7.5`、`fluid = wash >= 1.5`、`tinted = tint >= 0.6`，setter 守卫，口径同 A；三个 flag 均可回落。
- `score = 0.5*(chalk/10.0) + 0.3*(wash/2.0) + 0.2*tint`。
- Host `ChalkTintHost`，测试 `ChalkTintHostTest`。

### C 包 readingchartarium4（图表厅三维：页/边/封，含 latch）

- Model `SheetSealModel(sheets: Int, margin: Int, seal: Int, packed: Boolean, wideMargin: Boolean, sealed: Boolean)`，区间 sheets [0,42]、margin [0,14]、seal [0,6]，Empty 全 0/false。
- 事件 `sealed class SheetSealEvent`：`Stock(sheets: Int, margin: Int, seal: Int)`、`Add(delta: Int)`（加到 sheets）、`Inset(delta: Int)`（加到 margin）、`Press(delta: Int)`（加到 seal）、`object Reset : SheetSealEvent()`。
- Stock：任一 <0 拒绝；其余加法后按区间 coerce，负 delta 合法，上下界可达。
- latch：`packed`（sheets>=34）一旦 true 不回落，仅 Reset 清零；`wideMargin`（margin>=10）与 `sealed`（seal>=4）可回落。latch 置真那一事件计 `packedCount`（仅 false→true 翻沿计一次，后续保持真不重复计）。
- `score = 0.5*(sheets/42.0) + 0.3*(margin/14.0) + 0.2*(seal/6.0)`，不受 latch 影响。
- Host `SheetSealHost`，测试 `SheetSealHostTest`。

## 三、文件与行数清单

shelfmeniscus4：Model.kt 46 行；Stats.kt 27 行；Host.kt 173 行；RimEdgeHostTest.kt 230 行。
inkpalegreen4：Model.kt 46 行；Stats.kt 27 行；Host.kt 188 行；ChalkTintHostTest.kt 231 行。
readingchartarium4：Model.kt 46 行；Stats.kt 27 行；Host.kt 174 行；SheetSealHostTest.kt 230 行。

合计：12 个新文件，main 九件 754 行，test 三件 691 行，总计 1445 行。

## 四、四闸末行原文

闸1 依赖：`forbidden_import=[]` `forbidden_body_token=[]` `cross_host_import=[]` `app_pkg_import=[]`。
闸2 占位：`ignore_total=0` `placeholder_assertions=[]`。
闸3 契约：`test_total=54 per_pkg=18/18/18 test_class_match=3/3`。
闸4 红线：`handwritten_override=[]` `minByOrNull_pair=0` `Reset_paren=0`。

GATE: PASS（四闸全过，五层查重无重复）

自检脚本：`/tmp/w615_check.py`，脚本内写死 12 个显式路径，无 glob、无整仓扫描。

## 五、五层查重结果

1. 包内方法名重复：`dup_method_in_pkg=[]`，无重复。
2. 跨包同名单测：`dup_test_name={}`，无同名测试方法（测试名带 rim4/chalk4/seal4 前缀）。
3. 相同断言行：11 组跨包相同行，全部为 JUnit 脚手架与空态/拒绝/幂等/钳制的通用断言骨架（如 `assertEquals(0.0, host.score(), 1e-6)`、`assertEquals(0, host.snapshot()["scorePermille"])`、不变式求和式）；业务值、事件名、Model 字段名、计数键名各包不同，无业务断言照抄。
4. Model 三字段+三 flag 与 snapshot 键同序同集：三包全 `True`——
   - shelfmeniscus4：`[rim, bow, lip, sharp, bowed, lipped]` 与 snapshot 键同序同集；
   - inkpalegreen4：`[chalk, wash, tint, matte, fluid, tinted]` 与 snapshot 键同序同集；
   - readingchartarium4：`[sheets, margin, seal, packed, wideMargin, sealed]` 与 snapshot 键同序同集。
5. 跨文件大段重复：重合行均为固定 API 骨架（snapshot/statsSnapshot/scorePermille 结构、Stats 字段声明骨架、Model sealed/data class 骨架、测试类脚手架）；三包业务分支、区间常量、阈值、事件名互不相同，无大段业务逻辑重复。

## 六、基准复算（python，公式为准）

A `Seat(80,24,4)`：`0.4*(80/160.0) + 0.4*(24/48.0) + 0.2*(4/8.0) = 0.2 + 0.2 + 0.1 = 0.5`，permille `floor(0.5*10000+0.5)=5000`；sharp=false（80<120）、bowed=false（24<36）、lipped=false（4<6）。再 `File(200)`：rim 80+200=280 钳 160，`0.4*(160/160.0) + 0.4*(24/48.0) + 0.2*(4/8.0) = 0.4 + 0.2 + 0.1 = 0.7`，permille 7000，clamped=1，sharp=true。

B `Blend(7.5,1.0,0.5)`：`0.5*(7.5/10.0) + 0.3*(1.0/2.0) + 0.2*0.5 = 0.375 + 0.15 + 0.1 = 0.625`，permille 6250；matte=true（7.5>=7.5）、fluid=false（1.0<1.5）、tinted=false（0.5<0.6）。再 `Thin(5.0)`：wash 1.0+5.0=6.0 钳 2.0，`0.375 + 0.3*(2.0/2.0) + 0.1 = 0.775`，permille 7750，fluid=true。

C `Stock(34,10,4)`：`0.5*(34/42.0) + 0.3*(10/14.0) + 0.2*(4/6.0) = 0.4047619 + 0.2142857 + 0.1333333 = 0.7523810`，permille 7524；packed=true、wideMargin=true、sealed=true。再 `Stock(8,4,1)`：packed latch 保持 true，wideMargin=false、sealed=false，`0.5*(8/42.0) + 0.3*(4/14.0) + 0.2*(1/6.0) = 0.0952381 + 0.0857143 + 0.0333333 = 0.2142857`，permille 2143。

复算结果与派单参考基准逐项一致，无出入。

## 七、新发现问题

- 从属判定二阶陷阱：已识别并按守卫口径落地。每包三个 flag 各由一个数值字段决定；增量事件只改写一个字段，对应 flag 用 `xxxSet` 守卫回读，未改写字段保留旧值、不重算。若在未改写时重算派生判定，旧值低于阈值会被新计算误判回落（或反之误判置真）。三包增量分支（File/Depress/Lip、Add/Thin/Tone、Add/Inset/Press）均只回读本字段对应 flag；Stock/Blend 三字段同时改写，三个 flag 各自回读。
- 阈值来源：全部阈值（rim 120 / bow 36 / lip 6；chalk 7.5 / wash 1.5 / tint 0.6；sheets 34 / margin 10 / seal 4）、区间上下界与权重系数均逐字取自派单，未自拟或外推。
- 参考基准出入：无；python 复算与派单基准一致（A 0.5/5000、0.7/7000；B 0.625/6250、0.775/7750；C 0.752381/7524、0.214286/2143）。
- 附带口径：B 包 snapshot 的 Double 字段按万分之一缩放取整入 Int 快照（沿用仓内既有 Double 快照口径），不参与 score 与 permille 计算；`state()` 返回的仍是原始 Double Model。
- 边界兜底：拒绝路径不改动状态与其它计数；NaN/±Inf 在任何比较之前先 `!isFinite()` 拦截；负 delta 一律「加到当前值后再按区间钳制」，不拒绝、不一律钳到 0；空态 Reset 计幂等；Reset 一并清零 latch 与全部 flag。

## 八、未验证项与 state

本地未编译、未跑单测（禁本地编译，编译执行与测试结果留云端 CI）；Host/Model/Stats/Test 的语义正确性由四闸静态检查与 python 基准复算兜底，运行时行为待 CI 验证。

域: core/host 纯 JVM
未验证: 编译与单测（禁本地编译，留云端 CI）
state: 待验
RECEIPT: shelfmeniscus4 / inkpalegreen4 / readingchartarium4
