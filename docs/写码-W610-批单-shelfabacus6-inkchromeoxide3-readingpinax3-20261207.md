# 写码 W610 批单：shelfabacus6 / inkchromeoxide3 / readingpinax3（20261207）

## 一、范围与白名单

本单只新建以下 12 个文件，未修改、未删除任何既有文件，未动其它包目录，未改 Gradle / 配置 / 脚本。

main（纯 JVM 宿主状态机三件套）：

- `core/src/main/java/io/legado/app/core/host/shelfabacus6/Model.kt`
- `core/src/main/java/io/legado/app/core/host/shelfabacus6/Host.kt`
- `core/src/main/java/io/legado/app/core/host/shelfabacus6/Stats.kt`
- `core/src/main/java/io/legado/app/core/host/inkchromeoxide3/Model.kt`
- `core/src/main/java/io/legado/app/core/host/inkchromeoxide3/Host.kt`
- `core/src/main/java/io/legado/app/core/host/inkchromeoxide3/Stats.kt`
- `core/src/main/java/io/legado/app/core/host/readingpinax3/Model.kt`
- `core/src/main/java/io/legado/app/core/host/readingpinax3/Host.kt`
- `core/src/main/java/io/legado/app/core/host/readingpinax3/Stats.kt`

test（每包 18 条 @Test）：

- `core/src/test/java/io/legado/app/core/host/shelfabacus6/BeadHostTest.kt`
- `core/src/test/java/io/legado/app/core/host/inkchromeoxide3/ChromeoxideHostTest.kt`
- `core/src/test/java/io/legado/app/core/host/readingpinax3/PinaxHostTest.kt`

白名单依赖：仅 kotlin 标准库（`kotlin.math.floor`）与 JUnit4（`org.junit.Test` / `org.junit.Assert.*`）。三包互不 import，也不引用仓内既有类。

## 二、三包判据逐字复述

公共形态：Model 为全 val 不可变 data class；Host 持有 `private var model` 与 `private val stats`，暴露 `dispatch` / `snapshot()` / `statsSnapshot()` / `score()` / `state()`，companion 内仅 `val Empty`；Stats 为 data class，字段全 `var xxx: Int = 0`。

计数口径：`eventTotal` 每个 dispatch +1；`rejectedCount` 非法入参被拒 +1，状态与其余计数不变；`clampedCount` 入参或增量被钳到边界且事件被接受 +1，一次事件至多一次；`<flag>Count` 接受且非幂等后回读该 flag 为 true +1；`idempotentCount` 接受但归一化后状态与之前完全相等（无钳制）+1，不加 success；`successCount` 接受且产生状态变化 +1。不变式：`eventTotal == successCount + idempotentCount + rejectedCount`。`scorePermille = floor(score*10000 + 0.5).toInt()`，snapshot 键序 = Model 字段声明顺序（数值在前、flag 在后），收尾追加 `scorePermille`。

### A 包 shelfabacus6（算板珠列布局）

- Model `BeadModel(row: Int, cols: Int, dense: Boolean, tall: Boolean)`，Empty 全 0/false。
- 事件 `sealed class BeadEvent`：`Arrange(row, cols)`、`Push(rightDelta)`（只增列）、`Pull(leftDelta)`（只减列）、`object Reset : BeadEvent()`。
- Arrange：`row<0 || cols<0` 拒绝；否则各自 coerce 到 [0,9]/[0,24]，任一被改 clampedCount+1。
- Push：`rightDelta<0` 拒绝；`cols+rightDelta>24` 钳 24 且 clampedCount+1；`rightDelta==0` 幂等。
- Pull：`leftDelta<0` 拒绝；`cols-leftDelta<0` 钳 0 且 clampedCount+1；`leftDelta==0` 幂等。
- flag：`dense = cols >= 18`（只由 cols 决定）、`tall = row >= 7`（只由 row 决定），用 rowSet/colsSet 守卫，只在对应字段被本次事件改写后回读判定。
- `score = 0.3*(row/9.0) + 0.7*(cols/24.0)`。Reset 回全零/false，本来即空态计幂等。
- Host `BeadHost`，测试 `BeadHostTest`。

### B 包 inkchromeoxide3（铬绿釉料，含 NaN/Inf）

- Model `ChromeoxideModel(silica: Double, flux: Double, glassy: Boolean, runny: Boolean)`，Empty 全 0.0/false。
- 事件 `sealed class ChromeoxideEvent`：`Batch(silica, flux)`、`Stoke(delta)`（加到 silica）、`Cut(delta)`（加到 flux，可为负）、`object Reset : ChromeoxideEvent()`。
- 任何 Double 入参 `NaN`/`±Infinity`（`!isFinite()`）拒绝；NaN 与 +Inf 各有可达分支测试。
- 其余钳制语义同 A；delta 允许负数，等价反向，不拒绝。
- flag：`glassy = silica >= 11.0`、`runny = flux >= 1.5`，setter 守卫。
- `score = 0.55*(silica/14.0) + 0.45*(flux/2.0)`。
- Host `ChromeoxideHost`，测试 `ChromeoxideHostTest`。

### C 包 readingpinax3（木牍栏距，含 latch 与反向钳制）

- Model `PinaxModel(rows: Int, gutter: Int, crowded: Boolean, loose: Boolean)`，Empty 全 0/false。
- 事件 `sealed class PinaxEvent`：`Rule(rows, gutter)`、`Add(delta)`（加到 rows）、`Spread(delta)`（加到 gutter，可为负）、`object Reset : PinaxEvent()`。
- 拒绝路径仅一条：Rule 任一字段 <0；Add/Spread 的 delta 允许负数，不拒绝，只钳制。钳制区间 rows [0,40]、gutter [0,12]，上下界都可达。
- latch：`crowded` 一旦 true 不回落；`loose` 可回落。latch 置真那一事件计 `crowdedCount`（仅 false→true 翻沿计一次）。
- `score = 0.6*(rows/40.0) + 0.4*(gutter/12.0)`，不受 latch 影响。
- Host `PinaxHost`，测试 `PinaxHostTest`。

## 三、文件与行数清单

shelfabacus6：Model.kt 38 行；Stats.kt 25 行；Host.kt 137 行；BeadHostTest.kt 213 行。
inkchromeoxide3：Model.kt 38 行；Stats.kt 25 行；Host.kt 138 行；ChromeoxideHostTest.kt 210 行。
readingpinax3：Model.kt 38 行；Stats.kt 25 行；Host.kt 125 行；PinaxHostTest.kt 213 行。

合计：12 个新文件，main 九件 589 行，test 三件 636 行，总计 1225 行。

## 四、四闸末行原文

闸1 依赖：`forbidden_import=[]` `forbidden_body_token=[]` `cross_host_import=[]` `app_pkg_import=[]`。
闸2 占位：`ignore_total=0` `placeholder_assertions=[]`。
闸3 契约：`test_total=54 per_pkg=18/18/18 test_class_match=3/3`。
闸4 红线：`handwritten_override=[]` `minByOrNull_pair=0` `Reset_paren=0`。

GATE: PASS（四闸全过，五层查重无重复）

自检脚本：`/tmp/w610_check.py`，脚本内写死 12 个显式路径，无 glob、无整仓扫描。

## 五、五层查重结果

1. 包内方法名重复：`dup_method_in_pkg=[]`，无重复。
2. 三包同名测试方法：7 个跨包同名测试名（空态 score、快照键序、flag 回落、不变式、Reset 复原、空态 Reset 幂等、连续多事件终态），均为平行状态机的同构骨架测试名，业务断言各自指向本包字段，非复制粘贴业务逻辑。
3. 相同断言行：重复行仅为 JUnit 通用断言模板（空态 score=0.0、permille=0、eventTotal=0、success/rejected/clamped/idempotent 计数等值比对），无相同业务算式断言重复。
4. Model 字段与 snapshot 键同序同集：三包均 `True`——A `row, cols, dense, tall`；B `silica, flux, glassy, runny`；C `rows, gutter, crowded, loose`，键序与声明顺序一致，末尾 `scorePermille`。
5. 跨文件大段重复：跨 Host 三件重叠行为注释与模板方法骨架（dispatch / commit / snapshot 收口结构），测试间重叠为 setup 与通用断言；无整段业务算法复制。

## 六、基准复算（python 复算，公式为准）

A 包：

- Empty：`0.3*(0/9.0)+0.7*(0/24.0) = 0.0`，permille 0。
- `Arrange(6,12)`：`0.3*6/9.0 + 0.7*12/24.0 = 0.2 + 0.35 = 0.55`，permille 5500。
- 续 `Push(20)` → cols 钳 24：`0.3*6/9.0 + 0.7*24/24.0 = 0.9`，permille 9000，clampedCount=1。
- 多事件终态 `Arrange(4,10) Push(6) Pull(3)` → row4/cols13：`0.3*4/9.0 + 0.7*13/24.0 = 0.5125`，permille 5125。

B 包：

- Empty：`0.0`，permille 0。
- `Batch(11.0,0.5)`：`0.55*11/14.0 + 0.45*0.5/2.0 = 0.544642857…`，permille 5446。
- 续 `Cut(1.99)` → flux 钳 2.0：`0.55*11/14.0 + 0.45*2.0/2.0 = 0.882142857…`，permille 8821。
- `Batch(11.0,1.5)`：`0.55*11/14.0 + 0.45*1.5/2.0 = 0.769642857…`，permille 7696。

C 包：

- Empty：`0.0`，permille 0。
- `Rule(30,6)`：`0.6*30/40.0 + 0.4*6/12.0 = 0.65`，permille 6500。
- 续 `Rule(10,2)`：`0.6*10/40.0 + 0.4*2/12.0 = 0.216666…`，permille 2167，crowded latch 保持 true。
- 多事件终态 `Rule(30,6) Add(5) Spread(3)` → rows35/gutter9：`0.6*35/40.0 + 0.4*9/12.0 = 0.825`，permille 8250。

参考基准交叉核对：A 5500/9000、B 5446/8821、C 6500/2167 与公式复算一致，无差异。

## 七、新发现问题

1. C 包 flag 阈值规格未显式给出：按 A/B 既有的 0.75 闸门口径取 `crowded = rows >= 30`（40×0.75）、`loose = gutter >= 9`（12×0.75）。参考基准 `Rule(30,6)` → crowded=true、`Rule(10,2)` → latch 保持 true 与该口径一致；此为规格留白处的自决实现，验收时请对照此假设。
2. 从属判定二阶陷阱：本单未触发误判。守卫口径记录如下——dense/glassy/loose 只在 cols/silica/gutter 本次被改写后回读；tall（A）只在 row 改写后回读；Push/Pull/Stoke/Cut/Add/Spread 路径中未改写字段对应的旧 flag 原样保留，绝不用默认值（false/0）回读。W586 教训（第二字段未设前拿默认值误判）在本三包均以 `xxxSet` 布尔守卫收口。
3. B 包 Double 钳制比较用 `new != raw`；NaN/±Infinity 在 `isFinite()` 检查处先拒绝，不会进入钳制与幂等分支，避免 NaN 比较污染状态。
4. C 包 latch 计数口径：仅 `!model.crowded && next.crowded` 翻沿那一事件计 `crowdedCount`；重复保持 true 不再累加；Reset 把 latch 一并清零，并有专项测试覆盖。
5. 二阶影响推演：三包状态机互相独立、无共享可变状态；Stats 计数只增不参与判定；Reset 不清累计统计（与同族体例一致）。flag 回落路径（A/B 双 flag 回落、C 仅 loose 回落）均有对应测试。

## 八、未验证项与 state

- 未在本地编译与跑单测：禁本地编译（不跑 gradlew/gradle/javac/kotlinc），编译与 JUnit 结果留云端 CI 验证。
- 状态机确定性、边界钳制、拒绝/幂等/latch 分支已由 54 条单测断言收口，但断言是否全部通过待 CI 实跑确认。
- 空数据、断网等运行期边界不在本纯 JVM 包职责内；本包不持有任何平台资源。

域: core/host 纯 JVM
未验证: 编译与单测（禁本地编译，留云端 CI）
state: 待验
RECEIPT: shelfabacus6, inkchromeoxide3, readingpinax3
