# 写码 W613 批单：shelfabacus7 / inkchromeoxide4 / readingpinax4（20261207）

## 一、范围与白名单

本单只新建以下 12 个文件，未修改、未删除任何既有文件，未动其它包目录，未改 Gradle / 配置 / 脚本。

main（纯 JVM 宿主状态机三件套）：

- `core/src/main/java/io/legado/app/core/host/shelfabacus7/Model.kt`
- `core/src/main/java/io/legado/app/core/host/shelfabacus7/Host.kt`
- `core/src/main/java/io/legado/app/core/host/shelfabacus7/Stats.kt`
- `core/src/main/java/io/legado/app/core/host/inkchromeoxide4/Model.kt`
- `core/src/main/java/io/legado/app/core/host/inkchromeoxide4/Host.kt`
- `core/src/main/java/io/legado/app/core/host/inkchromeoxide4/Stats.kt`
- `core/src/main/java/io/legado/app/core/host/readingpinax4/Model.kt`
- `core/src/main/java/io/legado/app/core/host/readingpinax4/Host.kt`
- `core/src/main/java/io/legado/app/core/host/readingpinax4/Stats.kt`

test（每包 18 条 @Test）：

- `core/src/test/java/io/legado/app/core/host/shelfabacus7/RailHostTest.kt`
- `core/src/test/java/io/legado/app/core/host/inkchromeoxide4/ChromeHostTest.kt`
- `core/src/test/java/io/legado/app/core/host/readingpinax4/SlipHostTest.kt`

白名单依赖：仅 kotlin 标准库（`kotlin.math.floor`）与 JUnit4（`org.junit.Test` / `org.junit.Assert.*`）。三包互不 import，也不引用仓内既有类；无 android/androidx/java.io/java.nio/Date/currentTimeMillis/println/日志/反射/线程/协程/kotlin.random。

## 二、三包判据逐字复述

公共形态：Model 为全 val 不可变 data class；Host 持有 `private var model` 与 `private val stats`，暴露 `dispatch(e)` / `snapshot()` / `statsSnapshot()` / `score(): Double` / `state()`，companion 内仅 `val Empty`；Stats 为 data class，字段全 `var xxx: Int = 0`，未手写 copy/equals/hashCode/toString/componentN。

计数口径：`eventTotal` 每个 dispatch +1；`rejectedCount` 非法入参被拒 +1，状态与其余计数不变；`clampedCount` 入参或增量被钳到边界且事件被接受 +1，一次事件至多一次；`<flag>Count` 接受且非幂等后回读该 flag 为 true +1；`idempotentCount` 接受但归一化后状态与之前完全相等（无钳制）+1，不加 success；`successCount` 接受且产生状态变化 +1。不变式：`eventTotal == successCount + idempotentCount + rejectedCount`。`scorePermille = floor(score*10000 + 0.5).toInt()`，snapshot 键序 = Model 字段声明顺序（数值在前、flag 在后），收尾追加 `scorePermille`。

### A 包 shelfabacus7（算板档位与珠数）

- Model `RailModel(rail: Int, bead: Int, fullRail: Boolean, heavyBead: Boolean)`，区间 rail [0,12]、bead [0,20]，Empty 全 0/false。
- 事件 `sealed class RailEvent`：`Set(rail: Int, bead: Int)`、`Slide(delta: Int)`（加到 bead）、`Lift(delta: Int)`（加到 rail）、`object Reset : RailEvent()`。
- Set：任一 <0 拒绝；否则各自 coerce 到区间，任一被改 clampedCount+1。
- Slide/Lift：先把 delta 加到当前值再 coerce 到区间；负 delta 合法，不是拒绝、也不一律钳到 0；越界 clampedCount+1；delta==0 且无越界 → 幂等。
- flag：`fullRail = rail >= 10`、`heavyBead = bead >= 16`，用 railSet/beadSet 守卫回读；未改写字段保留旧值，不用默认值误判。
- `score = 0.4*(rail/12.0) + 0.6*(bead/20.0)`。Reset 回全零/false，本来即空态计幂等。
- Host `RailHost`，测试 `RailHostTest`。

### B 包 inkchromeoxide4（铬绿釉，含 NaN/Inf）

- Model `ChromeModel(chrome: Double, body: Double, vivid: Boolean, lean: Boolean)`，区间 chrome [0.0,8.0]、body [0.0,5.0]，Empty 全 0.0/false。
- 事件 `sealed class ChromeEvent`：`Mix(chrome: Double, body: Double)`、`Add(delta: Double)`（加到 chrome）、`Pull(delta: Double)`（加到 body）、`object Reset : ChromeEvent()`。
- 任一 Double 入参 `!isFinite()`（NaN 与 ±Inf）拒绝；NaN 一条、+Inf 一条真实可达分支测试；Add/Pull 的 delta 同样先过 `isFinite()` 检查。
- 其余钳制语义同 A；delta 允许负数，等价反向，不拒绝；上下界可达。
- flag：`vivid = chrome >= 6.5`、`lean = body >= 3.5`，setter 守卫。
- `score = 0.5*(chrome/8.0) + 0.5*(body/5.0)`。
- Host `ChromeHost`，测试 `ChromeHostTest`。

### C 包 readingpinax4（木牍条数与栏距，含 latch）

- Model `SlipModel(slips: Int, gap: Int, tight: Boolean, spaced: Boolean)`，区间 slips [0,36]、gap [0,10]，Empty 全 0/false。
- 事件 `sealed class SlipEvent`：`Cut(slips: Int, gap: Int)`、`Insert(delta: Int)`（加到 slips）、`Widen(delta: Int)`（加到 gap）、`object Reset : SlipEvent()`。
- 拒绝路径仅一条：Cut 任一字段 <0；Insert/Widen 的 delta 允许负数，不拒绝，只钳制；上下界可达。
- latch：`tight`（slips>=30）一旦 true 不回落；`spaced`（gap>=7）可回落。latch 置真那一事件计 `tightCount`（仅 false→true 翻沿计一次，锁真后保持不重复累加）。
- `score = 0.55*(slips/36.0) + 0.45*(gap/10.0)`，不受 latch 影响。
- Host `SlipHost`，测试 `SlipHostTest`。

## 三、文件与行数清单

shelfabacus7：Model.kt 38 行；Stats.kt 25 行；Host.kt 124 行；RailHostTest.kt 216 行。

inkchromeoxide4：Model.kt 38 行；Stats.kt 24 行；Host.kt 132 行；ChromeHostTest.kt 215 行。

readingpinax4：Model.kt 38 行；Stats.kt 24 行；Host.kt 127 行；SlipHostTest.kt 220 行。

合计：12 个新文件，main 九件 570 行，test 三件 651 行，总计 1221 行。

备份：每包 main 三件与 test 一件已 `cp -r` 至 `/home/user/host-backup/<包名>/` 与 `/home/user/host-backup/<包名>-test/`，逐文件 `diff -q` 与源仓一致。

## 四、四闸末行原文

闸1 依赖：`forbidden_import=[]` `forbidden_body_token=[]` `cross_host_import=[]` `app_pkg_import=[]`。

闸2 占位：`ignore_total=0` `placeholder_assertions=[]`。

闸3 契约：`test_total=54 per_pkg=18/18/18 test_class_match=3/3`。

闸4 红线：`handwritten_override=[]` `minByOrNull_pair=0` `Reset_paren=0`。

GATE: PASS（四闸全过，五层查重无重复）

自检脚本：`/tmp/w613_check.py`，脚本内写死 12 个显式路径，无 glob、无整仓扫描。

## 五、五层查重结果

1. 包内方法名重复：`dup_method_in_pkg=[]`，无重复。
2. 三包同名测试方法：`dup_test_name={}`，无跨包同名；测试名分别带 `shelfabacus7` / `inkchromeoxide4` / `readingpinax4` 前缀。
3. 相同断言行：跨文件重复行仅为 JUnit 通用断言模板（空态 score=0.0、permille=0、eventTotal=0、success/rejected/clamped/idempotent 计数等值比对）；另有一行多行 `assertEquals(` 开头为解析伪影。无相同业务算式断言重复。
4. Model 字段与 snapshot 键同序同集：三包均 `True`——A `rail, bead, fullRail, heavyBead`；B `chrome, body, vivid, lean`；C `slips, gap, tight, spaced`，键序与声明顺序一致，末尾 `scorePermille`。
5. 跨文件大段重复：跨 Host 三件重叠行为注释与模板方法骨架（dispatch / when / commit / snapshot / statsSnapshot 收口结构）；Stats 重叠为计数字段模板；Model 重叠为 KDoc 与主构造模板；测试间重叠为 setup 与通用断言。无整段业务算法复制。

## 六、基准复算（python 复算，公式为准）

A 包：

- Empty：`0.4*0/12.0 + 0.6*0/20.0 = 0.0`，permille 0。
- `Set(6,10)`：`0.4*6/12.0 + 0.6*10/20.0 = 0.2 + 0.3 = 0.5`，permille 5000。
- 续 `Lift(5)` → rail 11（6+5=11，未越 12，本步不钳）：`0.4*11/12.0 + 0.6*10/20.0 = 0.3666667 + 0.3 = 0.6666667`，permille 6667；fullRail=true、heavyBead=false。

B 包：

- Empty：`0.0`，permille 0。
- `Mix(6.5,2.5)`：`0.5*6.5/8.0 + 0.5*2.5/5.0 = 0.40625 + 0.25 = 0.65625`，permille 6563；vivid=true。
- 续 `Pull(5.0)` → body 钳 5.0：`0.5*6.5/8.0 + 0.5*5.0/5.0 = 0.40625 + 0.5 = 0.90625`，permille 9063；lean=true。

C 包：

- Empty：`0.0`，permille 0。
- `Cut(30,7)`：`0.55*30/36.0 + 0.45*7/10.0 = 0.4583333 + 0.315 = 0.7733333`，permille 7733；tight=true、spaced=true。
- 续 `Cut(12,4)`：`0.55*12/36.0 + 0.45*4/10.0 = 0.1833333 + 0.18 = 0.3633333`，permille 3633；tight latch 保持 true、spaced=false。
- 续 `Insert(-50)` → slips 钳 0：`0.55*0/36.0 + 0.45*4/10.0 = 0.18`，permille 1800；tight 仍 true、spaced=false。

参考基准交叉核对：A 5000/6667、B 6563/9063、C 7733/3633/1800 与公式复算一致，无出入。

## 七、新发现问题

1. 从属判定二阶陷阱：本单未触发误判。守卫口径记录——fullRail/vivid/tight 只在 rail/chrome/slips 本次被改写后回读；heavyBead/lean/spaced 只在 bead/body/gap 改写后回读；Slide/Lift/Add/Pull/Insert/Widen 路径中未改写字段对应的旧 flag 原样保留，绝不用默认值（false/0）回读。W586 教训（第二字段未设前拿默认值误判）在本三包均以 `xxxSet` 守卫收口。
2. 阈值来源：三包全部阈值（区间上下界 0..12/0..20、0.0..8.0/0.0..5.0、0..36/0..10；flag 闸门 10/16、6.5/3.5、30/7；权重 0.4/0.6、0.5/0.5、0.55/0.45）均逐字来自派单，无自拟、无改动；规格未留白阈值项。
3. 参考基准出入：无。派单四条参考算式与公式复算逐项吻合；负 delta 一律按「加法后 coerce」实现，未按拒绝或一律钳 0 处理。
4. B 包 Double 钳制比较用 `new != raw`；NaN/±Infinity 在 `isFinite()` 检查处先拒绝，不进入钳制与幂等分支，避免 NaN 比较污染状态。snapshot 中 Double 字段按前驱体例以 `toInt()` 截断入 `Map<String,Int>`，状态比较与 score 计算仍用 Double 原值。
5. C 包 latch 计数口径：仅 `!model.tight && next.tight` 翻沿那一事件计 `tightCount`；重复保持 true 不再累加；Reset 把 latch 一并清零，并有专项测试覆盖。spaced 不 latch，随栏距可真可假。
6. 二阶影响推演：三包状态机互相独立、无共享可变状态；Stats 计数只增不参与判定；Reset 不清累计统计（与同族体例一致）。flag 回落路径（A/B 双 flag 回落、C 仅 spaced 回落、tight 不回落）均有对应测试。
7. 幂等与钳制交集：若一次事件被钳制后状态恰与旧态相等（如已在上界再正向增量），按规格「无钳制才计幂等」口径计入 success 与 clamped，不计 idempotent。

## 八、未验证项与 state

- 未在本地编译与跑单测：禁本地编译（不跑 gradlew/gradle/javac/kotlinc/kotlin，不跑 kotlin-syntax-lint），编译与 JUnit 结果留云端 CI 验证。
- 状态机确定性、边界钳制、拒绝/幂等/latch 分支已由 54 条单测断言收口，但断言是否全部通过待 CI 实跑确认。
- 空数据、断网等运行期边界不在本纯 JVM 包职责内；本包不持有任何平台资源。

域: core/host 纯 JVM
未验证: 编译与单测（禁本地编译，留云端 CI）
state: 待验
RECEIPT: shelfabacus7, inkchromeoxide4, readingpinax4
