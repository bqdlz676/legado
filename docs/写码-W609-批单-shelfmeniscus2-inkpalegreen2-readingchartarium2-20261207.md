# 写码 W609 批单：shelfmeniscus2 / inkpalegreen2 / readingchartarium2

日期：2026-12-07　分支：wip/q549-q553-20261129　域：core/host 纯 JVM

## 一、范围与白名单

本单一次性新建三个互不 import 的纯 JVM 宿主状态机包，每包 4 个文件，共 12 个新文件；未修改、未删除任何既有文件，未动其它包目录，未改 Gradle/配置/脚本。

白名单路径（仅允许以下 12 个）：

- `core/src/main/java/io/legado/app/core/host/shelfmeniscus2/Model.kt`
- `core/src/main/java/io/legado/app/core/host/shelfmeniscus2/Host.kt`
- `core/src/main/java/io/legado/app/core/host/shelfmeniscus2/Stats.kt`
- `core/src/test/java/io/legado/app/core/host/shelfmeniscus2/MeniscusHostTest.kt`
- `core/src/main/java/io/legado/app/core/host/inkpalegreen2/Model.kt`
- `core/src/main/java/io/legado/app/core/host/inkpalegreen2/Host.kt`
- `core/src/main/java/io/legado/app/core/host/inkpalegreen2/Stats.kt`
- `core/src/test/java/io/legado/app/core/host/inkpalegreen2/PalegreenHostTest.kt`
- `core/src/main/java/io/legado/app/core/host/readingchartarium2/Model.kt`
- `core/src/main/java/io/legado/app/core/host/readingchartarium2/Host.kt`
- `core/src/main/java/io/legado/app/core/host/readingchartarium2/Stats.kt`
- `core/src/test/java/io/legado/app/core/host/readingchartarium2/ChartariumHostTest.kt`

依赖口径：main 代码零第三方 import；test 仅 import `org.junit.Assert.*` 与 `org.junit.Test`；三包之间、与仓内既有类之间零 import。无 android/androidx、无 java.io/java.nio、无 Date/currentTimeMillis、无 println/日志/反射/线程/协程/kotlin.random；时间与随机一律不使用，状态机纯函数式、确定性。

## 二、三包判据逐字复述

### A 包 shelfmeniscus2（弯月面液位校准）

- Model：`MeniscusModel(edge: Int=0, depth: Int=0, ragged: Boolean=false, brimming: Boolean=false)`，全部 val。
- 事件 `sealed class MeniscusEvent`：`Adjust(edge: Int, depth: Int)`、`Raise(delta: Int)`（只增）、`Trim(delta: Int)`（只减，delta 正数语义）、`Reset`（object，不带括号）。
- 规则：`Adjust` 中 `edge<0 || depth<0` 拒绝；否则 edge/depth 分别 coerce 到 [0,240]/[0,96]，任一被改则 clampedCount+1。`Raise`：`delta<0` 拒绝；`depth+delta>96` 钳到 96 且 clamped+1；`delta==0` 幂等。`Trim`：`delta<0` 拒绝；`depth-delta<0` 钳到 0 且 clamped+1；`delta==0` 幂等。
- flag：`ragged = edge > 180`，`brimming = depth >= 80`；用 edgeSet/depthSet 布尔守卫，只在对应字段被本次事件改写后才回读判定。
- `score = 0.4*(edge/240.0) + 0.6*(depth/96.0)`。
- `Reset` 回 `MeniscusModel(0,0,false,false)`；本就全零全 false 计幂等。
- Host `MeniscusHost`；测试类 `MeniscusHostTest`。

### B 包 inkpalegreen2（颜料稀释，含 NaN/Inf）

- Model：`PalegreenModel(oxide: Double=0.0, dilution: Double=0.0, saturated: Boolean=false, pale: Boolean=false)`。
- 事件 `sealed class PalegreenEvent`：`Mix(oxide: Double, dilution: Double)`、`Thin(delta: Double)`（加成）、`Fortify(delta: Double)`（加成，语义同 Thin，独立事件类型）、`Reset`（object，不带括号）。
- 规则：任何 Double 入参为 NaN 或 ±Infinity（`!v.isFinite()`）拒绝；有限负数 delta 等价反向，不拒绝；区间就地 coerce，oxide [0.0,10.0]、dilution [0.0,1.0]。
- flag：`saturated = oxide >= 8.0`，`pale = dilution >= 0.75`；setter 守卫同 A。
- `score = 0.65*(oxide/10.0) + 0.35*dilution`。
- Host `PalegreenHost`；测试类 `PalegreenHostTest`。

### C 包 readingchartarium2（书板尺寸，含 latch）

- Model：`ChartariumModel(spine: Int=0, cape: Int=0, wide: Boolean=false, deepCape: Boolean=false)`。
- 事件 `sealed class ChartariumEvent`：`Fit(spine: Int, cape: Int)`、`Widen(delta: Int)`、`Deepen(delta: Int)`、`Reset`（object，不带括号）。
- 规则：负数入参拒绝；钳制同 A，spine [0,180]、cape [0,64]。
- latch 语义：`wide` 一旦为 true 不得回落（置真后后续任何事件保持 true），仅 Reset 清零；`deepCape` 不 latch，可真可假。latch 置真那一事件计 wideCount。
- `score = 0.5*(spine/180.0) + 0.5*(cape/64.0)`，score 不受 latch 影响，只由数值决定。
- Host `ChartariumHost`；测试类 `ChartariumHostTest`。

### 三包统一计数与快照口径

- `eventTotal`：每个 dispatch 事件 +1（成功/拒绝/幂等）。
- `rejectedCount`：非法入参拒绝时 +1，状态与其余计数不变（除 eventTotal）。
- `clampedCount`：入参或增量被钳到区间边界且事件被接受时 +1，一次事件只算一次。
- `<flag>Count`：事件被接受且非幂等后，读回该 flag 为 true 时 +1（C 包 wideCount 另按 latch 置真那一事件计）。
- `idempotentCount`：接受但归一化后状态与之前完全相等（含 flag 不变、无钳制）时 +1，successCount 不加。
- `successCount`：接受且产生状态变化时 +1。
- 不变式：`eventTotal == successCount + idempotentCount + rejectedCount`（每包测试各一条覆盖）。
- `scorePermille = floor(score*10000 + 0.5).toInt()`（四舍五入）；`snapshot()` 键序与 Model 字段声明顺序一致，scorePermille 收尾。

## 三、文件与行数清单

- shelfmeniscus2：Model.kt 39 行，Host.kt 140 行，Stats.kt 25 行，MeniscusHostTest.kt 208 行，包小计 412 行。
- inkpalegreen2：Model.kt 39 行，Host.kt 121 行，Stats.kt 25 行，PalegreenHostTest.kt 206 行，包小计 391 行。
- readingchartarium2：Model.kt 39 行，Host.kt 145 行，Stats.kt 25 行，ChartariumHostTest.kt 207 行，包小计 416 行。

合计 12 个文件，1219 行（main 956 行，test 619 行）。测试条数：每包 18 条，共 54 条。

## 四、四闸末行原文

```
闸1 依赖: forbidden_import=0 forbidden_body_token=0 cross_host_import=0 app_pkg_import=0
闸2 占位: ignore_total=0 placeholder_assertions=[]
闸3 契约: test_total=54 per_pkg={'shelfmeniscus2': 18, 'inkpalegreen2': 18, 'readingchartarium2': 18} test_class_match=3/3
闸4 红线: handwritten_override=[] minByOrNull_pair=0 Reset_paren=0
查重 L1=[] L2={} L3=10 L4=[] L5=4
GATE: PASS（四闸全过，五层查重无重复）
```

## 五、五层查重结果

- L1 包内方法名重复：无。
- L2 三包同名测试方法：无；测试方法名均带包前缀（meniscus / palegreen / chartarium）。
- L3 相同断言行：10 条，均为共享计数断言（eventTotal/successCount/rejectedCount/clampedCount/idempotentCount 的通用取值与空态 score 断言），无包内业务断言复制。
- L4 Model 字段与 snapshot 键同序同集：三包一致（A edge/depth/ragged/brimming；B oxide/dilution/saturated/pale；C spine/cape/wide/deepCape；末位 scorePermille）。
- L5 跨文件大段重复：4 组 8 行滑窗，均为 delta 拒绝/零增量守卫样板、commit 累加器样板、不变式断言样板；无业务规则大段复制。

## 六、基准复算（python 独立复算，不采信示例值）

### A 包 shelfmeniscus2

- Empty：`score = 0.0`，permille = 0。
- `Adjust(120,60)`：`0.4×(120/240) + 0.6×(60/96) = 0.2 + 0.375 = 0.575`，permille 5750，clamped 0，success 1。
- 续 `Raise(48)`：depth 60+48=108 钳到 96；`0.4×0.5 + 0.6×1.0 = 0.8`，permille 8000，clamped 1。
- `Trim(100)`（depth 10 起）：10-100=-90 钳到 0；`0.4×(60/240) + 0 = 0.1`，permille 1000。
- 连续序列 120/60 → Raise16 → Trim4 = 120/72：`0.4×0.5 + 0.6×0.75 = 0.65`，permille 6500。

### B 包 inkpalegreen2

- `Mix(8.0,0.5)`：`0.65×0.8 + 0.35×0.5 = 0.52 + 0.175 = 0.695`，permille 6950。
- 续 `Thin(0.5)`：dilution 0.5→1.0，pale true；`0.52 + 0.35×1.0 = 0.87`，permille 8700。
- `Mix(4.0,2.0)`：dilution 2.0 钳到 1.0；`0.65×0.4 + 0.35×1.0 = 0.26 + 0.35 = 0.61`，permille 6100。
- 连续序列 6.0/0.4 → Thin0.2 → Fortify-0.1 = 6.0/0.5：`0.39 + 0.175 = 0.565`，permille 5650。

### C 包 readingchartarium2

- `Fit(120,48)`：`0.5×(120/180) + 0.5×(48/64) = 1/3 + 3/8 = 0.708333`，permille 7083。
- 续 `Fit(60,20)`：wide  latch 保持 true，deepCape false；`1/6 + 5/16 = 0.322917`，permille 3229。
- `Widen(200)`：spine 钳到 180；`0.5×1.0 + 0 = 0.5`，permille 5000。
- 连续序列 100/20 → Widen20 → Deepen12 = 120/32：`1/3 + 1/4 = 0.583333`，permille 5833。

与派单第三节参考基准逐项交叉核对：A 0.0/0、0.575/5750、0.8/8000；B 0.695/6950、0.87/8700、0.61/6100；C 0.708333/7083、0.322917/3229，全部一致，无差异。

## 七、新发现问题与口径记录

1. **C 包阈值规格未显式给出**：派单 C 节只写 latch 语义，未给 wide/deepCape 的数值判定阈值。依据参考基准两点（spine 120→true、60→false；cape 48→true、20→false）取区间中值：`wide = spine >= 90`，`deepCape = cape >= 32`。基准 score 与 latch 行为不依赖阈值，测试内部自洽；若验收侧另有阈值口径，仅需改 Host 内两处比较式。
2. **从属判定二阶陷阱（是否触发）**：本单自查未触发误判，但风险路径已识别——flag 若由第二字段决定，在首字段刚设置、第二字段仍是默认值时直接回读会把默认值误当判定结果。规避口径：每个事件处理器内显式声明 `edgeSet/depthSet`（B：`oxideSet/dilutionSet`；C：`spineSet/capeSet`）布尔守卫，仅当对应字段被本次事件改写后才回读该 flag；未改写字段一律保留旧值。三包统一此口径；对应测试覆盖 flag 置真、flag 回落（A/B 可回落；C wide 不回落、deepCape 回落各一条）。
3. **B 包 Double 字段进 Int 快照**：快照契约为 `Map<String,Int>`，而 oxide/dilution 为 Double。采用万分位四舍五入取整 `floor(v*10000+0.5).toInt()` 编码；Double 原值一律经 `state()` 做带 delta 断言，快照只消费 flag 与 scorePermille。
4. **C 包下界钳制分支按设计不可达**：Widen/Deepen 只做正增量，Fit 负数直接拒绝，不存在越下界路径；测试以「下界守卫」用例固化 spine/cape 在零值时不被零增量或负入参拖负。
5. **Fortify 事件实现**：按派单「语义同 Thin」共用 dilution 加成私有实现，但事件类型独立（`PalegreenEvent.Fortify`），计数键分开。
6. **既有包袱排查**：本单未引用仓内任何既有 host 类，未继承历史状态机的 Ready/Degraded/Empty/Failed 四态枚举与回执模型；三包为自包含实现。

## 八、未验证项与 state

- 未验证：本地编译与单测执行（派单禁本地编译，不得跑 gradlew/gradle/javac/kotlinc/kotlin，语法靠自查 + python 结构检查）；留云端 CI 出编译与单测结论。
- 状态：待验。

域: core/host 纯 JVM
未验证: 编译与单测（禁本地编译，留云端 CI）
state: 待验
RECEIPT: shelfmeniscus2 inkpalegreen2 readingchartarium2
