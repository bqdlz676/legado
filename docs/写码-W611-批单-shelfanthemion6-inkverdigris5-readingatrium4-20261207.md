# 写码 W611 批单：shelfanthemion6 / inkverdigris5 / readingatrium4（20261207）

## 一、范围与白名单

本单只新建以下 12 个文件，未修改、未删除任何既有文件，未动其它包目录，未改 Gradle / 配置 / 脚本。

main（纯 JVM 宿主状态机三件套）：

- `core/src/main/java/io/legado/app/core/host/shelfanthemion6/Model.kt`
- `core/src/main/java/io/legado/app/core/host/shelfanthemion6/Host.kt`
- `core/src/main/java/io/legado/app/core/host/shelfanthemion6/Stats.kt`
- `core/src/main/java/io/legado/app/core/host/inkverdigris5/Model.kt`
- `core/src/main/java/io/legado/app/core/host/inkverdigris5/Host.kt`
- `core/src/main/java/io/legado/app/core/host/inkverdigris5/Stats.kt`
- `core/src/main/java/io/legado/app/core/host/readingatrium4/Model.kt`
- `core/src/main/java/io/legado/app/core/host/readingatrium4/Host.kt`
- `core/src/main/java/io/legado/app/core/host/readingatrium4/Stats.kt`

test（每包 18 条 @Test）：

- `core/src/test/java/io/legado/app/core/host/shelfanthemion6/AnthemionHostTest.kt`
- `core/src/test/java/io/legado/app/core/host/inkverdigris5/VerdigrisHostTest.kt`
- `core/src/test/java/io/legado/app/core/host/readingatrium4/AtriumHostTest.kt`

白名单依赖：仅 kotlin 标准库（`kotlin.math.floor`）与 JUnit4（`org.junit.Test` / `org.junit.Assert.*`）。三包互不 import，也不引用仓内既有类；三包私有常量以文件级 `private const val` 收口，Host 的 companion 内只放 `val Empty`。

## 二、三包判据逐字复述

公共形态：Model 为全 val 不可变 data class；Host 持有 `private var model` 与 `private var stats`，暴露 `dispatch(e)` / `snapshot(): Map<String,Int>` / `statsSnapshot(): Map<String,Int>` / `score(): Double` / `state()`，companion 内仅 `val Empty`；Stats 为 data class，字段全 `var xxx: Int = 0`。

计数口径：`eventTotal` 每个 dispatch +1（成功 / 拒绝 / 幂等均计）；`rejectedCount` 非法入参被拒 +1，状态与其余计数不动；`clampedCount` 入参或增量被钳到边界且事件被接受 +1，一次事件只算一次；`<flag>Count` 事件被接受且非幂等后读回该 flag 为 true 时 +1；`idempotentCount` 被接受但归一化后状态与之前完全相等（无钳制）时 +1，successCount 不加；`successCount` 被接受且状态确有变化 +1。不变式：`eventTotal == successCount + idempotentCount + rejectedCount`。`scorePermille = floor(score*10000 + 0.5).toInt()`，snapshot 键序 = Model 字段声明顺序（数值在前、flag 在后），末位追加 `scorePermille`。

### A 包 shelfanthemion6（花带与花瓣）

- Model `AnthemionModel(band: Int, petal: Int, denseBand: Boolean, fullPetal: Boolean)`，区间 band [0,320]、petal [0,24]，Empty 全 0/false。
- 事件 `sealed class AnthemionEvent`：`Lay(band: Int, petal: Int)`、`Extend(delta: Int)`（加到 band，只增语义，delta<0 拒绝）、`Widen(delta: Int)`（加到 petal，只增语义，delta<0 拒绝）、`object Reset : AnthemionEvent()`。
- Lay：任一 <0 拒绝；否则各 coerce，任一被改则 clamped+1。
- Extend：delta<0 拒绝；越上界钳 320 且 clamped+1；delta==0 幂等。
- Widen：delta<0 拒绝；越上界钳 24 且 clamped+1；delta==0 幂等。
- flag：`denseBand = band >= 256`、`fullPetal = petal >= 20`，用 bandSet/petalSet 守卫回读。
- `score = 0.45*(band/320.0) + 0.55*(petal/24.0)`。Reset 回空态；空态再 Reset 计幂等。
- Host `AnthemionHost`，测试 `AnthemionHostTest`。

### B 包 inkverdigris5（铜绿釉，含 NaN/Inf）

- Model `VerdigrisModel(patina: Double, acid: Double, crusted: Boolean, etched: Boolean)`，区间 patina [0.0,6.0]、acid [0.0,3.0]，Empty 全 0.0/false。
- 事件 `sealed class VerdigrisEvent`：`Coat(patina: Double, acid: Double)`、`Drip(delta: Double)`（加到 patina，可为负）、`Wash(delta: Double)`（加到 acid，可为负）、`object Reset : VerdigrisEvent()`。
- 任一 Double 入参 `!isFinite()`（NaN 与 ±Inf）→ 拒绝；NaN 一条、+Inf 一条测试，均为真实可达分支。
- 其余钳制同 A，上下界都可达；delta 负值不拒绝。
- flag：`crusted = patina >= 4.5`、`etched = acid >= 2.0`，setter 守卫。
- `score = 0.5*(patina/6.0) + 0.5*(acid/3.0)`。
- Host `VerdigrisHost`，测试 `VerdigrisHostTest`。

### C 包 readingatrium4（中庭开间，含 latch）

- Model `AtriumModel(bays: Int, voidSpan: Int, grand: Boolean, airy: Boolean)`，区间 bays [0,16]、voidSpan [0,8]，Empty 全 0/false。
- 事件 `sealed class AtriumEvent`：`Frame(bays: Int, voidSpan: Int)`、`Add(delta: Int)`（加到 bays，可为负）、`Breathe(delta: Int)`（加到 voidSpan，可为负）、`object Reset : AtriumEvent()`。
- Frame 任一 <0 拒绝；其余同 A 钳制，上下界可达。
- latch：`grand`（bays>=12）一旦 true 不回落；`airy`（voidSpan>=6）可回落。latch 置真那一事件计 `grandCount`（仅 false→true 翻沿计一次）；`airyCount` 只在非幂等事件后、voidSpan 本次被改写并回读 true 才计。
- `score = 0.5*(bays/16.0) + 0.5*(voidSpan/8.0)`，不受 latch 影响。
- Host `AtriumHost`，测试 `AtriumHostTest`。

## 三、文件与行数清单

shelfanthemion6：Model.kt 38 行；Stats.kt 25 行；Host.kt 149 行；AnthemionHostTest.kt 219 行。

inkverdigris5：Model.kt 38 行；Stats.kt 25 行；Host.kt 150 行；VerdigrisHostTest.kt 219 行。

readingatrium4：Model.kt 38 行；Stats.kt 25 行；Host.kt 149 行；AtriumHostTest.kt 211 行。

合计：12 个新文件，main 九件 637 行，test 三件 649 行，总计 1286 行。

## 四、四闸末行原文

闸1 依赖：`forbidden_import=[]` `forbidden_body_token=[]` `cross_host_import=[]` `app_pkg_import=[]`。

闸2 占位：`ignore_total=0` `placeholder_assertions=[]`。

闸3 契约：`test_total=54 per_pkg=18/18/18 test_class_match=3/3`。

闸4 红线：`handwritten_override=[]` `minByOrNull_pair=0` `Reset_paren=0`。

GATE: PASS（四闸全过，五层查重无重复）

自检脚本：`/tmp/w611_check.py`，脚本内写死 12 个显式路径，无 glob、无整仓扫描。

## 五、五层查重结果

1. 包内方法名重复：`dup_method_in_pkg=[]`，无重复。
2. 三包同名测试方法：`dup_test_name={}`，测试名均带包前缀（anthemion / verdigris / atrium），无跨包同名。
3. 相同断言行：重复行仅为 JUnit 通用断言模板（空态 score=0.0、permille=0、eventTotal=0、success/rejected/clamped/idempotent 计数等值比对、0.75/7500 平行终态），无相同业务算式断言复制。
4. Model 字段与 snapshot 键同序同集：三包均 `True`——A `band, petal, denseBand, fullPetal`；B `patina, acid, crusted, etched`；C `bays, voidSpan, grand, airy`，键序与声明顺序一致，末尾 `scorePermille`。
5. 跨文件大段重复：跨 Host 三件重叠为 dispatch / commit / snapshot 收口结构与注释骨架；测试间重叠为 setup 与通用断言；无整段业务算法复制。

## 六、基准复算（python 复算，公式为准）

A 包（`score = 0.45*(band/320.0) + 0.55*(petal/24.0)`）：

- Empty：`0.45*0/320.0 + 0.55*0/24.0 = 0.0`，permille 0。
- `Lay(160,12)`：`0.45*160/320.0 + 0.55*12/24.0 = 0.225 + 0.275 = 0.5`，permille 5000。
- 续 `Extend(400)` → band 钳 320、petal 12：`0.45*320/320.0 + 0.55*12/24.0 = 0.45 + 0.275 = 0.725`，permille 7250，clampedCount=1，denseBand=true。
- flag 例 `Lay(300,22)`：`0.45*300/320.0 + 0.55*22/24.0 = 0.421875 + 0.504167 = 0.9260417`，permille 9260。
- 多事件终态 `Lay(120,10) Extend120 Widen8` → 240/18：`0.45*240/320.0 + 0.55*18/24.0 = 0.3375 + 0.4125 = 0.75`，permille 7500。

B 包（`score = 0.5*(patina/6.0) + 0.5*(acid/3.0)`）：

- Empty：`0.0`，permille 0。
- `Coat(4.5,1.0)`：`0.5*4.5/6.0 + 0.5*1.0/3.0 = 0.375 + 0.166667 = 0.5416667`，permille 5417，crusted=true。
- 续 `Wash(5.0)` → acid 钳 3.0、patina 4.5：`0.5*4.5/6.0 + 0.5*3.0/3.0 = 0.375 + 0.5 = 0.875`，permille 8750，etched=true，clampedCount=1。
- flag 例 `Coat(4.5,2.0)`：`0.5*4.5/6.0 + 0.5*2.0/3.0 = 0.375 + 0.333333 = 0.708333`，permille 7083。
- 多事件终态 `Coat(2.0,0.5) Drip2.5 Wash1.0` → 4.5/1.5：`0.5*4.5/6.0 + 0.5*1.5/3.0 = 0.375 + 0.25 = 0.625`，permille 6250。

C 包（`score = 0.5*(bays/16.0) + 0.5*(voidSpan/8.0)`）：

- Empty：`0.0`，permille 0。
- `Frame(12,6)`：`0.5*12/16.0 + 0.5*6/8.0 = 0.375 + 0.375 = 0.75`，permille 7500，grand=true、airy=true。
- 续 `Frame(4,2)`：`0.5*4/16.0 + 0.5*2/8.0 = 0.125 + 0.125 = 0.25`，permille 2500，grand latch 保持 true、airy=false。
- 多事件终态 `Frame(8,4) Add4 Breathe2` → 12/6：`0.5*12/16.0 + 0.5*6/8.0 = 0.75`，permille 7500。

参考基准交叉核对与差异：

- A `Lay(160,12)` 0.5/5000 与公式一致；`Extend(400)` 后派单基准写 0.775/7750，公式复算为 0.725/7250——0.775 等价于权重互换（0.55 band + 0.45 petal）。按派单「冲突以公式为准」，实现与测试断言取 0.725/7250，差异记录在此。
- B `Coat(4.5,1.0)` 0.541667/5417 与公式一致；`Wash(5.0)` 后派单基准写 1.0/10000，公式复算为 0.875/8750——1.0 等价于 patina 也到上界 6.0，但事件只动 acid。按公式为准，实现与测试断言取 0.875/8750，差异记录在此。
- C `Frame(12,6)` 0.75/7500、`Frame(4,2)` 0.25/2500 与公式一致，无差异。

## 七、新发现问题

1. 阈值来源：本单所有阈值（band 320/256、petal 24/20、patina 6.0/4.5、acid 3.0/2.0、bays 16/12、voidSpan 8/6，权重 0.45/0.55、0.5/0.5、0.5/0.5）均来自派单原文，执行方未自拟或改动任何数值；无规格留白阈值需要自决。
2. 从属判定二阶陷阱：本单未触发误判。守卫口径记录——denseBand/crusted/grand 只在 band/patina/bays 本次被改写后回读；fullPetal/etched/airy 只在 petal/acid/voidSpan 改写后回读；Extend/Widen/Drip/Wash/Add/Breathe 路径中未改写字段对应的旧 flag 原样保留，绝不用默认值（false/0）回读。W586 教训（第二字段未设前拿默认值误判）在三包均以 `xxxSet` 布尔守卫收口。
3. C 包 latch 计数口径：`grandCount` 仅在 `next.grand && !model.grand` 翻沿那一事件 +1，后续保持 true 不重复累加；`airyCount` 受 voidSet 守卫，仅净跨本次被改写且回读 true 才计；Reset 把 latch 一并清零，有专项测试覆盖。
4. B 包 Double 钳制比较用 `new != raw`；NaN/±Infinity 在 `isFinite()` 检查处先拒绝，不进入钳制与幂等分支，避免 NaN 比较污染状态。
5. 二阶影响推演：三包状态机互相独立、无共享可变状态；Stats 计数只增不参与判定；Reset 不清累计统计（与同族体例一致）。flag 回落路径（A/B 双 flag 回落、C 仅 airy 回落）均有对应测试；latch 路径（C grand 不回落）有专项测试。
6. 派单基准两处与公式冲突（见第六节），已按公式实现并留差异记录；若验收侧要求对齐基准数值，需先修订派单公式或基准，不在执行层自行改口径。

## 八、未验证项与 state

- 未在本地编译与跑单测：禁本地编译（不跑 gradlew/gradle/javac/kotlinc/kotlin，不跑语法 lint 脚本），编译与 JUnit 结果留云端 CI 验证。
- 状态机确定性、边界钳制、拒绝/幂等/latch 分支已由 54 条单测断言收口，但断言是否全部通过待 CI 实跑确认。
- 空数据、断网等运行期边界不在本纯 JVM 包职责内；本包不持有任何平台资源。

域: core/host 纯 JVM
未验证: 编译与单测（禁本地编译，留云端 CI）
state: 待验
RECEIPT: shelfanthemion6, inkverdigris5, readingatrium4
