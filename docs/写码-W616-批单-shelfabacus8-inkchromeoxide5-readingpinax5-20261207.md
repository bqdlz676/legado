# 写码 W616 批单：shelfabacus8 / inkchromeoxide5 / readingpinax5（20261207）

## 一、范围与白名单

本单只新建以下 12 个文件，未修改、未删除任何既有文件，未动其它包目录，未改 Gradle / 配置 / 脚本。

main（纯 JVM 宿主状态机三件套）：

- `core/src/main/java/io/legado/app/core/host/shelfabacus8/Model.kt`
- `core/src/main/java/io/legado/app/core/host/shelfabacus8/Host.kt`
- `core/src/main/java/io/legado/app/core/host/shelfabacus8/Stats.kt`
- `core/src/main/java/io/legado/app/core/host/inkchromeoxide5/Model.kt`
- `core/src/main/java/io/legado/app/core/host/inkchromeoxide5/Host.kt`
- `core/src/main/java/io/legado/app/core/host/inkchromeoxide5/Stats.kt`
- `core/src/main/java/io/legado/app/core/host/readingpinax5/Model.kt`
- `core/src/main/java/io/legado/app/core/host/readingpinax5/Host.kt`
- `core/src/main/java/io/legado/app/core/host/readingpinax5/Stats.kt`

test（每包 18 条 @Test，共 54）：

- `core/src/test/java/io/legado/app/core/host/shelfabacus8/BeadLoadHostTest.kt`
- `core/src/test/java/io/legado/app/core/host/inkchromeoxide5/ChromeGlazeHostTest.kt`
- `core/src/test/java/io/legado/app/core/host/readingpinax5/SlipGapHostTest.kt`

白名单依赖：仅 kotlin 标准库（`kotlin.math.floor`）与 JUnit4（`org.junit.Test` / `org.junit.Assert.*`）。三包互不 import，也不引用仓内既有类；无 android/androidx/java.io/java.nio/Date/currentTimeMillis/println/日志/反射/线程/协程/kotlin.random。

## 二、三包判据逐字复述

公共形态：Model 为全 val 不可变 data class；Host 持有 `private var model` 与 `private val stats`，暴露 `dispatch(e)` / `snapshot()` / `statsSnapshot()` / `score(): Double` / `state()`，companion 内仅 `val Empty`；Stats 为 data class，字段全 `var xxx: Int = 0`，未手写 copy/equals/hashCode/toString/componentN。

计数口径：`eventTotal` 每个 dispatch +1；`rejectedCount` 非法入参被拒 +1，状态与其余计数不变；`clampedCount` 入参或增量被钳到边界且事件被接受 +1，一次事件至多一次；`<flag>Count` 接受且非幂等后回读该 flag 为 true +1；`idempotentCount` 接受但归一化后状态与之前完全相等（无钳制）+1，不加 success；`successCount` 接受且产生状态变化 +1。不变式：`eventTotal == successCount + idempotentCount + rejectedCount`。`scorePermille = floor(score*10000 + 0.5).toInt()`，snapshot 键序 = Model 字段声明顺序（数值在前、flag 在后），收尾追加 `scorePermille`。

### A 包 shelfabacus8（算板负载）

- Model `BeadLoadModel(rail: Int, bead: Int, fullRail: Boolean, heavyBead: Boolean, loaded: Boolean)`，区间 rail [0,14]、bead [0,22]，Empty 全 0/false。
- 事件 `sealed class BeadLoadEvent`：`Set(rail: Int, bead: Int)`、`Slide(delta: Int)`（加到 bead）、`Lift(delta: Int)`（加到 rail）、`object Reset : BeadLoadEvent()`。
- Set：任一 <0 拒绝；否则各自 coerce 到区间，任一被改 clampedCount+1（只加 1）。
- Slide/Lift：先把 delta 加到当前值再 coerce 到区间；负 delta 合法，不是拒绝、也不一律钳到 0；越界 clampedCount+1；delta==0 且无越界 → 幂等。
- flag：`fullRail = rail >= 11`（railSet 守卫）、`heavyBead = bead >= 18`（beadSet 守卫）、`loaded = rail >= 9 && bead >= 14`（组合，`railSet || beadSet` 守卫）。
- `score = 0.45*(rail/14.0) + 0.55*(bead/22.0)`。Reset 回全零/false，本来即空态计幂等。
- Host `BeadLoadHost`，测试 `BeadLoadHostTest`。

### B 包 inkchromeoxide5（铬绿釉，含 NaN/Inf 与组合 flag）

- Model `ChromeGlazeModel(chrome: Double, body: Double, vivid: Boolean, lean: Boolean, balanced: Boolean)`，区间 chrome [0.0,9.0]、body [0.0,4.0]，Empty 全 0.0/false。
- 事件 `sealed class ChromeGlazeEvent`：`Mix(chrome: Double, body: Double)`、`Add(delta: Double)`（加到 chrome）、`Pull(delta: Double)`（加到 body）、`object Reset : ChromeGlazeEvent()`。
- 任一 Double 入参 `!isFinite()`（NaN 与 ±Inf）拒绝；NaN 一条、+Inf 一条真实可达分支测试；Add/Pull 的 delta 同样先过 `isFinite()` 检查。
- 其余：加法后按区间 coerce，负 delta 合法，上下界可达，越界才 clampedCount+1。
- flag：`vivid = chrome >= 6.75`、`lean = body >= 3.0`、`balanced = chrome <= 3.0 && body <= 1.5`（组合，双 setter 守卫）。
- `score = 0.6*(chrome/9.0) + 0.4*(body/4.0)`。
- Host `ChromeGlazeHost`，测试 `ChromeGlazeHostTest`。

### C 包 readingpinax5（木牍条数与栏距，含 latch 与组合 flag）

- Model `SlipGapModel(slips: Int, gap: Int, tight: Boolean, spaced: Boolean, even: Boolean)`，区间 slips [0,32]、gap [0,8]，Empty 全 0/false。
- 事件 `sealed class SlipGapEvent`：`Cut(slips: Int, gap: Int)`、`Insert(delta: Int)`（加到 slips）、`Widen(delta: Int)`（加到 gap）、`object Reset : SlipGapEvent()`。
- Cut 任一 <0 拒绝；Insert/Widen 负 delta 合法只钳制，上下界可达。
- latch：`tight`（slips>=26）一旦 true 不回落；`spaced`（gap>=6）可回落；`even = slips >= 16 && gap <= 2`（组合，非 latch，双 setter 守卫）。latch 置真那一事件计 `tightCount`（仅 false→true 翻沿计一次，锁真后不重复累加）。
- `score = 0.6*(slips/32.0) + 0.4*(gap/8.0)`，不受 latch 影响。
- Host `SlipGapHost`，测试 `SlipGapHostTest`。

## 三、文件与行数清单

shelfabacus8：Model.kt 40 行；Stats.kt 27 行；Host.kt 135 行；BeadLoadHostTest.kt 220 行（main 202，test 220，合计 422）。

inkchromeoxide5：Model.kt 40 行；Stats.kt 27 行；Host.kt 143 行；ChromeGlazeHostTest.kt 214 行（main 210，test 214，合计 424）。

readingpinax5：Model.kt 40 行；Stats.kt 27 行；Host.kt 138 行；SlipGapHostTest.kt 217 行（main 205，test 217，合计 422）。

合计：12 个新文件，main 九件 617 行，test 三件 651 行，总计 1268 行。

备份：每包 main 三件与 test 一件已 `cp -r` 至 `/home/user/host-backup/<包名>/` 与 `/home/user/host-backup/<包名>-test/`，逐文件 `diff -r` 与源仓一致。

## 四、四闸末行原文

闸1 依赖：`forbidden_import=[]` `forbidden_body_token=[]` `cross_host_import=[]` `app_pkg_import=[]`。

闸2 占位：`ignore_total=0` `placeholder_assertions=[]`。

闸3 契约：`test_total=54 per_pkg=18/18/18 test_class_match=3/3`。

闸4 红线：`handwritten_override=[]` `minByOrNull_pair=0` `Reset_paren=0`。

GATE: PASS（四闸全过，五层查重无重复）

自检脚本：`/tmp/w616_check.py`，脚本内写死 12 个显式路径，无 glob、无整仓扫描。

## 五、五层查重结果

1. 包内方法名重复：`dup_method_in_pkg=[]`，无重复。
2. 三包同名测试方法：`dup_test_name={}`，无跨包同名；测试名分别带 `shelfabacus8` / `inkchromeoxide5` / `readingpinax5` 前缀。
3. 相同断言行：跨文件重复行仅为 JUnit 通用断言模板（空态 score=0.0、permille=0、eventTotal=0、success/rejected/clamped/idempotent 计数等值比对，以及多行 `assertEquals(` 解析伪影）；无相同业务算式断言重复。
4. Model 字段与 snapshot 键同序同集：三包均 `True`——A `rail, bead, fullRail, heavyBead, loaded`；B `chrome, body, vivid, lean, balanced`；C `slips, gap, tight, spaced, even`，键序与声明顺序一致，末尾 `scorePermille`。
5. 跨文件大段重复：跨 Host 三件重叠行为注释与模板方法骨架（dispatch / when / commit / snapshot / statsSnapshot 收口结构）；Stats 重叠为计数字段模板；Model 重叠为 KDoc 与主构造模板；测试间重叠为 setup 与通用断言。无整段业务算法复制。

## 六、基准复算（python 复算，公式为准）

A 包：

- `Set(9,14)`：`0.45*9/14.0 + 0.55*14/22.0 = 0.2892857 + 0.35 = 0.6392857`，permille 6393；fullRail=false（9<11）、heavyBead=false（14<18）、loaded=true（9>=9 且 14>=14）。
- 续 `Lift(6)`：rail 9+6=15 钳到 14；`0.45*14/14.0 + 0.55*14/22.0 = 0.45 + 0.35 = 0.8`，permille 8000；fullRail=true、loaded=true，clamped=1。

B 包：

- `Mix(6.75,2.0)`：`0.6*6.75/9.0 + 0.4*2.0/4.0 = 0.45 + 0.2 = 0.65`，permille 6500；vivid=true、lean=false、balanced=false。
- 续 `Add(5.0)`：chrome 6.75+5.0=11.75 钳到 9.0；`0.6*9.0/9.0 + 0.4*2.0/4.0 = 0.6 + 0.2 = 0.8`，permille 8000。
- 空态 `Mix(2.0,1.0)`：`0.6*2.0/9.0 + 0.4*1.0/4.0 = 0.1333333 + 0.1 = 0.2333333`，permille 2333；balanced=true。

C 包：

- `Cut(26,6)`：`0.6*26/32.0 + 0.4*6/8.0 = 0.4875 + 0.3 = 0.7875`，permille 7875；tight=true、spaced=true、even=false（gap 6>2）。
- 续 `Cut(16,2)`：tight latch 保持 true；spaced=false；even=true（16>=16 且 2<=2）；`0.6*16/32.0 + 0.4*2/8.0 = 0.3 + 0.1 = 0.4`，permille 4000。

参考基准交叉核对：A 6393/8000、B 6500/8000/2333、C 7875/4000 与公式复算逐项吻合，无出入。

## 七、新发现问题

1. 单体 flag 与组合 flag 的守卫口径差异：单体 flag（fullRail/heavyBead、vivid/lean、tight/spaced）只在其对应字段本次被改写后回读，未改写字段的旧 flag 原样保留；组合 flag（loaded/balanced/even）由两个字段共同决定，守卫放宽为「本次改写过任一相关字段」（`railSet||beadSet`、`chromeSet||bodySet`、`slipsSet||gapSet`）即按新值与另一字段当前值共同回读。组合 flag 不能用旧字段值拼出新 flag，也不能在字段未被改写时用默认值（false/0）误判；未触发守卫时沿用旧值。
2. 从属判定二阶陷阱：本单未触发误判。Slide/Add/Insert 只改第一字段、Lift/Pull/Widen 只改第二字段，未改写字段对应单体 flag 保留旧值；组合 flag 回读时另一字段取当前 model 值，不取默认零值。W586 教训（第二字段未设前拿默认值误判）在本三包均以 `xxxSet` 守卫收口。
3. 阈值来源：三包全部阈值（区间上下界 0..14/0..22、0.0..9.0/0.0..4.0、0..32/0..8；flag 闸门 11/18/9-14、6.75/3.0/3.0-1.5、26/6/16-2；权重 0.45/0.55、0.6/0.4、0.6/0.4）均逐字来自派单，无自拟、无改动；规格未留白阈值项。
4. 参考基准出入：无。派单六条参考算式与公式复算逐项吻合；负 delta 一律按「加法后 coerce」实现，未按拒绝或一律钳 0 处理。
5. B 包 Double 钳制比较用 `new != raw`；NaN/±Infinity 在 `isFinite()` 检查处先拒绝，不进入钳制与幂等分支，避免 NaN 比较污染状态。snapshot 中 Double 字段按前驱体例以 `toInt()` 截断入 `Map<String,Int>`，状态比较与 score 计算仍用 Double 原值。
6. C 包 latch 计数口径：仅 `!model.tight && next.tight` 翻沿那一事件计 `tightCount`；重复保持 true 不再累加；Reset 把 latch 一并清零，并有专项测试覆盖。spaced 与 even 不 latch，随对应字段可真可假；even 为组合非 latch，每次守卫命中都按当前两字段重新回读。
7. 幂等与钳制交集：若一次事件被钳制后状态恰与旧态相等（如已在上界再正向增量），按规格「无钳制才计幂等」口径计入 success 与 clamped，不计 idempotent。
8. 二阶影响推演：三包状态机互相独立、无共享可变状态；Stats 计数只增不参与判定；Reset 不清累计统计（与同族体例一致）。flag 回落路径（A/B 三 flag 均可回落、C 仅 spaced/even 可回落、tight 不回落）均有对应测试。

## 八、未验证项与 state

- 未在本地编译与跑单测：禁本地编译（不跑 gradlew/gradle/javac/kotlinc/kotlin，不跑 kotlin-syntax-lint），编译与 JUnit 结果留云端 CI 验证。
- 状态机确定性、边界钳制、拒绝/幂等/latch/组合 flag 分支已由 54 条单测断言收口，但断言是否全部通过待 CI 实跑确认。
- 空数据、断网等运行期边界不在本纯 JVM 包职责内；本包不持有任何平台资源。

域: core/host 纯 JVM
未验证: 编译与单测（禁本地编译，留云端 CI）
state: 待验
RECEIPT: shelfabacus8, inkchromeoxide5, readingpinax5
