# 写码 W614 批单 — shelfanthemion7 / inkverdigris6 / readingatrium5

日期：2026-12-07　分支：`wip/q549-q553-20261129`　域：core/host 纯 JVM 状态机

## 一、范围与白名单

- 本批只新建/落盘 12 个文件：三包各 4 件（Model / Host / Stats / Test），三包互不 import、零外部依赖。
- 白名单路径前缀：`core/src/main/java/io/legado/app/core/host/<包名>/` 与 `core/src/test/java/io/legado/app/core/host/<包名>/`。
- 未改删任何既有源码、Gradle、配置、脚本；未跑本地编译（gradlew/gradle/javac/kotlinc/kotlin 均未执行）；未执行任何 git 写命令，提交由调度侧完成。
- 纯 JVM 口径：不使用 android/androidx、java.io、java.nio、java.util.Date、System.currentTimeMillis、println、日志、反射、线程、协程、kotlin.random；仅用 kotlin 标准库纯函数（kotlin.math.floor）。
- 公共 API 固定：`dispatch(e)`、`snapshot(): Map<String,Int>`、`statsSnapshot(): Map<String,Int>`、`score(): Double`、`state()`，companion 内仅 `val Empty = <Host>()`；其余常量放类体 private const。

## 二、三包判据逐字复述

### A shelfanthemion7（花带卷须）

- Model `VoluteModel`：`band: Int`(0..360)、`scroll: Int`(0..28)、`denseBand: Boolean`、`fullScroll: Boolean`；Empty 全 0/false。
- 事件 `sealed class VoluteEvent`：`Trace(band: Int, scroll: Int)`、`Grow(delta: Int)`（加到 band）、`Curl(delta: Int)`（加到 scroll）、`Reset`（object，引用不带括号）。
- `Trace`：任一 <0 拒绝；否则各 coerce，任一被改则 clamped+1。
- `Grow`/`Curl`：加法后按区间 coerce（负 delta 合法，越界才 clamped+1），delta==0 且无越界 → 幂等。
- flag：`denseBand = band >= 288`、`fullScroll = scroll >= 24`，用 `bandSet`/`scrollSet` 守卫回读。
- `score = 0.35*(band/360.0) + 0.65*(scroll/28.0)`。
- `Reset` 回空态；空态再 Reset 计幂等。Host `VoluteHost`，测试类 `VoluteHostTest`。

### B inkverdigris6（铜绿沉积，含 NaN/Inf）

- Model `VerdigrisCoatModel`：`coat: Double`(0.0..7.0)、`damp: Double`(0.0..2.5)、`crusted: Boolean`、`humid: Boolean`；Empty 全 0.0/false。
- 事件 `sealed class CoatEvent`：`Spread(coat: Double, damp: Double)`、`Layer(delta: Double)`（加到 coat）、`Dry(delta: Double)`（加到 damp）、`Reset`（object）。
- 任一 Double 入参 `!isFinite()`（NaN 与 ±Inf）→ 拒绝；NaN 一条、+Inf 一条测试。
- 其余：加法后按区间 coerce，负 delta 合法，上下界可达，越界才 clamped+1。
- flag：`crusted = coat >= 5.25`、`humid = damp >= 1.75`，setter 守卫。
- `score = 0.45*(coat/7.0) + 0.55*(damp/2.5)`。Host `CoatHost`，测试类 `CoatHostTest`。

### C readingatrium5（中庭柱网，含 latch）

- Model `ColumnModel`：`columns: Int`(0..20)、`span: Int`(0..12)、`hall: Boolean`、`airy: Boolean`；Empty 全 0/false。
- 事件 `sealed class ColumnEvent`：`Plan(columns: Int, span: Int)`、`Raise(delta: Int)`（加到 columns）、`Widen(delta: Int)`（加到 span）、`Reset`（object）。
- `Plan` 任一 <0 拒绝；Raise/Widen 负 delta 合法只钳制，上下界可达。
- latch：`hall`（columns>=15）一旦 true 不回落；`airy`（span>=9）可回落；latch 置真那事件计 `hallCount`。
- `score = 0.7*(columns/20.0) + 0.3*(span/12.0)`（不受 latch 影响）。Host `ColumnHost`，测试类 `ColumnHostTest`。

### 统一计数语义

- `eventTotal` 每事件 +1；`rejectedCount` 非法入参被拒 +1，状态与其它计数不动；`clampedCount` 入参/增量被钳到边界且事件被接受 +1，一次事件只算一次。
- `<flag>Count` 事件被接受且非幂等后读回该 flag 为 true 时 +1；`idempotentCount` 被接受但归一化后状态与之前完全相等（无钳制）时 +1，successCount 不加；`successCount` 被接受且状态确有变化 +1。
- 不变式：`eventTotal == successCount + idempotentCount + rejectedCount`（各包一条测试）。
- `snapshot()` 键顺序 = Model 字段声明顺序（数值在前、flag 在后），末位 `"scorePermille"`；`scorePermille = floor(score*10000 + 0.5).toInt()`。

## 三、文件与行数清单（每包四件分项）

### A shelfanthemion7

- `core/src/main/java/io/legado/app/core/host/shelfanthemion7/Model.kt` — 38 行
- `core/src/main/java/io/legado/app/core/host/shelfanthemion7/Host.kt` — 129 行
- `core/src/main/java/io/legado/app/core/host/shelfanthemion7/Stats.kt` — 25 行
- `core/src/test/java/io/legado/app/core/host/shelfanthemion7/VoluteHostTest.kt` — 214 行（18 @Test）
- 小计：406 行

### B inkverdigris6

- `core/src/main/java/io/legado/app/core/host/inkverdigris6/Model.kt` — 38 行
- `core/src/main/java/io/legado/app/core/host/inkverdigris6/Host.kt` — 137 行
- `core/src/main/java/io/legado/app/core/host/inkverdigris6/Stats.kt` — 25 行
- `core/src/test/java/io/legado/app/core/host/inkverdigris6/CoatHostTest.kt` — 217 行（18 @Test）
- 小计：417 行

### C readingatrium5

- `core/src/main/java/io/legado/app/core/host/readingatrium5/Model.kt` — 38 行
- `core/src/main/java/io/legado/app/core/host/readingatrium5/Host.kt` — 130 行
- `core/src/main/java/io/legado/app/core/host/readingatrium5/Stats.kt` — 25 行
- `core/src/test/java/io/legado/app/core/host/readingatrium5/ColumnHostTest.kt` — 221 行（18 @Test）
- 小计：414 行

合计：12 文件，main 585 行，test 652 行，总计 1237 行；测试 54 条（18/18/18）。

## 四、四闸末行原文

自检脚本：`/tmp/w614_check.py`（只收 12 个显式路径，无 glob、无整仓扫描）。

闸1 依赖：`forbidden_import=0`、`forbidden_body_token=0`、`cross_host_import=0`、`app_pkg_import=0`。
闸2 占位：`ignore_total=0`、`placeholder_assertions=[]`。
闸3 契约：`test_total=54`、`per_pkg={'shelfanthemion7': 18, 'inkverdigris6': 18, 'readingatrium5': 18}`、`test_class_match=3/3`。
闸4 红线：`handwritten_override=[]`、`minByOrNull_pair=0`、`Reset_paren=0`。

末行原文：

```
GATE: PASS（四闸全过，五层查重无重复）
```

## 五、五层查重结果

- 层1 包内方法名重复：无（三包测试方法名均带包前缀 volute/coat/column，包内无重名）。
- 层2 跨包同名单测：无（`cross_dup={}`）。
- 层3 相同断言行：跨文件重复的均为空态基线断言（score 0.0、permille 0、eventTotal 0、各计数器 0/1）与不变式骨架，不含包内领域取值；领域断言行无跨包重复。
- 层4 Model 字段与 snapshot 键同序同集：三包全部 `True`。
  - A：fields=[band, scroll, denseBand, fullScroll]，keys 同序同集。
  - B：fields=[coat, damp, crusted, humid]，keys 同序同集。
  - C：fields=[columns, span, hall, airy]，keys 同序同集。
- 层5 跨文件大段重复：剥掉规格强制的通用脚手架（计数骨架、快照映射、permille、companion、JUnit import、不变式测试骨架、注释/括号）后，领域行最长公共连续段 ≤3 行，无 ≥4 行领域大段重复（`big_dup=[]`）。原始最长公共连续段：Host 之间 9 行（即 commit 计数骨架），Stats 之间 5–7 行（字段声明骨架），Test 之间 6–8 行（基线断言 + 不变式骨架），均为规格强制同构，非领域复制。

## 六、基准复算（python 复算，列算式）

permille 口径：`floor(score*10000 + 0.5).toInt()`。

### A

- `Trace(180,14)`：score = 0.35×(180/360.0) + 0.65×(14/28.0) = 0.35×0.5 + 0.65×0.5 = 0.1750 + 0.3250 = 0.5000；permille = floor(5000.5) = 5000。
- 再 `Grow(200)`：band = 180+200 = 380 → 钳 360；denseBand = 360≥288 = true；score = 0.35×(360/360.0) + 0.65×(14/28.0) = 0.3500 + 0.3250 = 0.6750；permille = 6750；clamped = 1。

### B

- `Spread(5.25,1.25)`：crusted = 5.25≥5.25 = true；score = 0.45×(5.25/7.0) + 0.55×(1.25/2.5) = 0.45×0.75 + 0.55×0.5 = 0.3375 + 0.2750 = 0.6125；permille = 6125。
- 再 `Dry(5.0)`：damp = 1.25+5.0 = 6.25 → 钳 2.5；humid = 2.5≥1.75 = true；score = 0.45×(5.25/7.0) + 0.55×(2.5/2.5) = 0.3375 + 0.5500 = 0.8875；permille = 8875。

### C

- `Plan(15,9)`：hall = 15≥15 = true，airy = 9≥9 = true；score = 0.7×(15/20.0) + 0.3×(9/12.0) = 0.7×0.75 + 0.3×0.75 = 0.5250 + 0.2250 = 0.7500；permille = 7500。
- 再 `Plan(6,3)`：hall latch 保留 true，airy = 3≥9 = false；score = 0.7×(6/20.0) + 0.3×(3/12.0) = 0.7×0.30 + 0.3×0.25 = 0.2100 + 0.0750 = 0.2850；permille = 2850。
- 再 `Raise(-40)`：columns = 6-40 = -34 → 钳 0；hall 仍 true；score = 0.7×(0/20.0) + 0.3×(3/12.0) = 0.0000 + 0.0750 = 0.0750；permille = floor(750.5) = 750。

七条基准与派单参考值全部一致，无出入。

## 七、新发现问题

- 从属判定二阶陷阱：本批未触发。守卫口径——首字段 setter 成功后才回读本字段对应 flag；第二字段本次未改写时保留旧 flag，不在首字段刚置位、第二字段仍为默认值时提前误判。A 用 `bandSet`/`scrollSet`，B 用 `coatSet`/`dampSet`，C 用 `columnsSet`/`spanSet`（hall 另走 latch 跃迁）。对应守卫测试：A `volute grow preserves fullScroll flag`；B Layer 保留 humid；C Raise 保留 airy、Widen 保留 hall latch。
- 阈值来源：区间上下界、flag 阈值（288/24、5.25/1.75、15/9）、score 权重（0.35/0.65、0.45/0.55、0.7/0.3）全部逐字来自派单，未自拟、未改动。
- 参考基准出入：无。七条基准按公式复算与派单参考值逐项相等；浮点噪声由 `+0.5` 后 floor 收口。
- HEAD 遗留核对：A/B main 六件在 HEAD 已存在，与本次落盘字节一致（`diff` 全 SAME），本次未改动其语义；C main 三件与三件测试为相对 HEAD 新增。index 中出现的 staged `D` 状态来自并行线的索引操作，本线未执行任何 git 写命令，提交由调度侧完成。
- latch 计数口径：`hallCount` 只计 latch 从 false 跃迁到 true 的那一次；保留旧真不重复计（测试 `column latch transition counts hall once` 守住）。`airyCount` 按通用口径，span 本次改写且回读 airy 为 true 即 +1。

## 八、未验证项与 state

- 未验证：编译与单测。按硬约束禁本地编译，未跑 gradlew/gradle/javac/kotlinc/kotlin，未跑 kotlin-syntax-lint；编译与 54 条单测留云端 CI 验收。
- 备份：三包 main 三件与 test 一件已分别 `cp -r` 到 `/home/user/host-backup/<包名>` 与 `/home/user/host-backup/<包名>-test`，`diff -r` 与落盘一致。
- state：待验。

---

域: core/host 纯 JVM
未验证: 编译与单测（禁本地编译，留云端 CI）
state: 待验
RECEIPT: shelfanthemion7 inkverdigris6 readingatrium5
