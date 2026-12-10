# 写码-CLEAN-G4：第 4 组 37 包编译错误清零

- CI 来源：run 47970376545 / job 147156876331 / head 7b1ba5f6a，错误原文落 `/tmp/errs.txt`，本组筛分 `/tmp/grp4.txt`（37 包，89 条 `e:`）。
- 分支：`wip/q549-q553-20261129`；只改本组包目录内文件，未碰 `app/` 与台账文档。
- 路径前缀（下表简写 `P`）：`/home/user/Doubao/chats/38454122521460994/legado/core/src/main/java/io/legado/app`

## ① 逐包修复台账

### 1. core/host/toneweight（9 条，HEAD 已修，本轮复核）

- 错误原文：`ToneWeightStats.kt:22:12 Redeclaration`；`:38:7 Redeclaration`；`:140:24`/`:141:25`/`:142:23`/`:151:21`/`:152:23`/`:154:26`/`:155:31 Unresolved reference`（averageScore、averageBrightnessShare、averageWoodShare、topId、topBand、bandCounts、dominanceCounts）。
- 修法：结果 data class 与统计器 class 同名撞声明，结果类已改名 `ToneWeightStatsSnapshot`；类声明被编译器取消导致的成员解析失败随撞名解除一并消除。
- 改后行号：`P/core/host/toneweight/ToneWeightStats.kt:14`（Snapshot 声明）、`:30`（统计器 `class ToneWeightStats`）、成员方法 `:116` 起。
- 状态：HEAD 提交 `f7057f417` 已落地，本轮回读确认无旧名残留。

### 2. core/host/aromakeepweight（7 条，HEAD 已修，本轮复核）

- 错误原文：`AromakeepweightModel.kt:50:12 Redeclaration`；`AromakeepweightStats.kt:7:7 Redeclaration`；`Stats.kt:74:20`/`:75:21`/`:76:29 Unresolved reference 'rankMap'`；`:76:29` 推断/解构歧义。
- 修法：结果类改名 `AromakeepweightStatsSnapshot`，统计器 `class AromakeepweightStats` 保留；`rankMap` 为统计器内既有成员，撞名解除后正常解析。
- 改后行号：`P/core/host/aromakeepweight/AromakeepweightModel.kt:50`；`P/core/host/aromakeepweight/AromakeepweightStats.kt:7`（统计器）、`:62`（`rankMap`）、`:74`/`:75`/`:76` 调用点。
- 状态：HEAD 提交 `fa106ecbf` 已落地，本轮回读确认。

### 3. core/host/woodfishform（7 条，HEAD 已修，本轮复核）

- 错误原文：`WoodfishFormStats.kt:18:12 Redeclaration`；`:63:7 Redeclaration`；`:166:23`/`:167:20`/`:168:25`/`:169:21`/`:170:20 Unresolved reference`（volumePerLength、classifyWall、classifyResonance、classifyShape、riskNote）。
- 修法：结果类改名 `WoodfishFormStatsSnapshot`，统计器 `class WoodfishFormStats` 保留；未解析成员均为统计器自有方法，撞名解除后恢复解析。
- 改后行号：`P/core/host/woodfishform/WoodfishFormStats.kt:18`（Snapshot）、`:63`（统计器）、`:71`（`volumePerLength`）起。
- 状态：HEAD 提交 `1c5c23a1e` 已落地，本轮回读确认。

### 4. core/host/brushwasherform（5 条，本轮新修）

- 错误原文：`BrushWasherStats.kt:33:12 Redeclaration`；`:47:8 Redeclaration`；`:54:22`/`:55:22 Unresolved reference`（LOW_CAPACITY_ML、HIGH_CAPACITY_ML）；`:91:27 Unresolved reference 'capacityTier'`。
- 修法：data class 与统计器 object 同名撞名；测试经 `BrushWasherStats.summarize(...)` 调统计器，故保留 object，结果类改名 `BrushWasherStatsSnapshot`，同步返回类型与两处构造调用。常量与 `capacityTier` 为 object 内成员，撞名解除后恢复解析。
- 改后行号：`P/core/host/brushwasherform/BrushWasherStats.kt:33`（Snapshot）、`:47`（object）、`:64`（返回类型）、`:70`/`:97`（构造调用）。

### 5. core/host/ringcaststep（5 条，本轮新修）

- 错误原文：`RingcastStepStats.kt:11:12 Redeclaration`；`:23:8 Redeclaration`；`:28:20`/`:35:23`/`:36:24 Unresolved reference`（zero、average×2）。
- 修法：data class 与统计器 object 同名；测试走 object 入口，保留 object，结果类改名 `RingcastStepStatsSnapshot`，同步 summarize/zero/形参/返回类型共 7 处引用。
- 改后行号：`P/core/host/ringcaststep/RingcastStepStats.kt:11`（Snapshot）、`:23`（object）、`:26`、`:41`、`:55`、`:87`、`:92`、`:100`、`:105`、`:106`。

### 6. core/host/gestureswipe（4 条，本轮新修）

- 错误原文：`GestureswipeHost.kt:131:34 Argument type mismatch: actual Float, but Double expected`；`:135:41 Receiver Number & Comparable<*> star projection`；`:139:26 Argument mismatch: actual Double, Float expected`；`:140:31 Number star → Float`。
- 修法：`Math.sqrt` 入参/回值统一为 Double 导致链路 Common 类型退化为 `Number & Comparable<*>`；改为 `Math.sqrt((dx*dx+dy*dy).toDouble()).toFloat()`，distance/velocity 全程 Float，与 `SwipeState.distancePx/velocityPxPerMs` 的 Float 字段对齐；未用 `as` 硬转。
- 改后行号：`P/core/host/gestureswipe/GestureswipeHost.kt:131`、`:132`。

### 7. core/host/pressgridweight（4 条，本轮新修）

- 错误原文：`PressgridWeightModel.kt:156:17 None of the candidates applicable`；`:156:30 Unresolved 'score'`；`:160:17 None of the candidates applicable`；`:160:30 Unresolved 'score'`。
- 修法：`PressgridEntry` 非 Comparable，`maxOrNull()/minOrNull()` 无候选；按家族规则改为 `maxOfOrNull { it.score }` / `minOfOrNull { it.score }`，空表回 0.0。
- 改后行号：`P/core/host/pressgridweight/PressgridWeightModel.kt:156`、`:160`。

### 8. core/host/fanleafblank（3 条，本轮新修）

- 错误原文：`FanleafblankStats.kt:99:22 Cannot infer type parameter R`；`:99:31 Cannot infer R`；`:99:33 Return type mismatch: expected Comparable<R>?, actual Pair<Int,Int>`。
- 修法：`sortKey` 为 `Pair<Int,Int>` 不可直接比较；`sortedBy { it.sortKey }` 改为 `sortedWith(compareBy<BlankRepairNote> { it.sortKey.first }.thenBy { it.sortKey.second })`，两级依次比较。
- 改后行号：`P/core/host/fanleafblank/FanleafblankStats.kt:99-101`。

### 9. core/host/heatcell（3 条，本轮新修）

- 错误原文：`HeatCellStats.kt:6:12 Redeclaration`；`:24:7 Redeclaration`；`:56:19 Unresolved reference 'levelBucket'`。
- 修法：data class 与统计器 class 同名；测试实例化 `HeatCellStats()` 走统计器，保留 class，结果类改名 `HeatCellStatsSnapshot`，同步 summarize 返回类型与构造调用。`levelBucket` 为统计器内成员，撞名解除后恢复解析。
- 改后行号：`P/core/host/heatcell/HeatCellStats.kt:6`（Snapshot）、`:24`（class）、`:35`、`:67`。

### 10. core/host/tautweight（3 条，本轮新修）

- 错误原文：`TautWeightModel.kt:101:37 Only safe (?.) calls allowed on nullable receiver DrumHitItem?`；`:101:69` 同；`:107:59` 同。
- 修法：榜首链 `firstOrNull()?.item.id` 中间接收方可空，补全安全链为 `firstOrNull()?.item?.id`；未用 `!!`。
- 改后行号：`P/core/host/tautweight/TautWeightModel.kt:101`、`:107`。

### 11. core/timelinedeepen/density（3 条，本轮新修）

- 错误原文：`DensityBand.kt:102:23 None of the candidates applicable`（ArrayList 容量 Long 不匹配 Int）；`:122:21 Unresolved reference 'add'`；`:124:35 Argument mismatch: actual Long, Int expected`。
- 修法：`ceilDiv` 返回 Long，桶数应按 Int 计；`bucketCount` 两处 `.toInt()`，容量入参、循环下标、桶下标随之归 Int；`place` 比较处二次 `.toLong()` 后 `.toInt()`，消除 Long/Int 混比。
- 改后行号：`P/core/timelinedeepen/density/DensityBand.kt:94`、`:99`、`:102`、`:111`。

### 12. core/host/bambooladderform（2 条，本轮新修）

- 错误原文：`BambooLadderFormStats.kt:45:32 No value passed for parameter 'totalWeightKg'`；`:45:63 Argument mismatch: actual Double, but Long expected`。
- 修法：空态 `FormStats(...)` 少传一个 Long 形参（第八位 `totalStileStockLengthMm` 被 `0.0` 占据）；补齐为前八个 Long 零值 + 末位 `0.0`。
- 改后行号：`P/core/host/bambooladderform/BambooLadderFormStats.kt:45`。

### 13. core/host/cliffstep（2 条，本轮新修）

- 错误原文：`CliffStepModel.kt:91:39 Only safe (?.) calls on nullable receiver Double?`；`:107:50 Unresolved reference 'averageOrNull'`。
- 修法：`getOrNull(c)` 可空，先取 `value` 判非空再判 `isNaN()`；`averageOrNull` 非 stdlib，改为先判空再 `seq.average()`，空表回 `Double.NaN`。
- 改后行号：`P/core/host/cliffstep/CliffStepModel.kt:91-92`、`:108-111`。

### 14. core/host/drainholeweight（2 条，本轮新修）

- 错误原文：`DrainholeWeightStats.kt:24:24 None of the candidates applicable`；`:24:37 Unresolved 'score'`。
- 修法：行类型非 Comparable；`maxOrNull()?.score` 改为 `maxOfOrNull { it.score } ?: 0.0`。
- 改后行号：`P/core/host/drainholeweight/DrainholeWeightStats.kt:24`。

### 15. core/host/flattenblank（2 条，本轮新修）

- 错误原文：`FlattenBlankStats.kt:8:12 Redeclaration`；`:19:7 Redeclaration`。
- 修法：data class 与统计器 class 同名；测试实例化统计器，保留 class，结果类改名 `FlattenBlankStatsSnapshot`，同步 summarize 返回类型与构造调用。
- 改后行号：`P/core/host/flattenblank/FlattenBlankStats.kt:8`（Snapshot）、`:19`（class）、`:24`、`:39`。

### 16. core/host/jadeweight（2 条，本轮新修）

- 错误原文：`JadeweightStats.kt:107:79 Only safe (?.) calls on nullable receiver WeightContribution?`；`:112:79` 同。
- 修法：`maxByOrNull/minByOrNull` 结果可空，贡献对象链补全安全调用 `?.contribution?.total`；未用 `as`。
- 改后行号：`P/core/host/jadeweight/JadeweightStats.kt:106-107`、`:111-112`。

### 17. core/host/moatstep（2 条，本轮新修）

- 错误原文：`MoatStepStats.kt:66:95 Unresolved reference 'first' on receiver DefenseStage`；`:138:94` 同。
- 修法：`maxWith/minWith` 结果为 `Pair<DefenseStage, Int>`，链式 `.first.first` 第二个 `.first` 误加；去掉冗余 `.first`，只取阶段键。
- 改后行号：`P/core/host/moatstep/MoatStepStats.kt:66`、`:138`。

### 18. core/host/relichunt（2 条，本轮新修）

- 错误原文：`RelichuntHost.kt:96:35 Return type mismatch: expected RelichuntStage, actual Any`；`:100:52 Classifier 'data class Failed : RelichuntState' does not have a companion object`。
- 修法：`stage()` when 分支把 State 当 Stage 返回；Empty/Failed 两支改映射 `RelichuntStage.Empty` / `RelichuntStage.Failed`。
- 改后行号：`P/core/host/relichunt/RelichuntHost.kt:99`、`:100`。

### 19. core/host/rootpolishstep（2 条，本轮新修）

- 错误原文：`RootpolishstepStats.kt:56:29 Argument mismatch: Number star, Double expected`；`:59:32 Number star, Double expected`。
- 修法：空表分支 `0.0` 与 Int 相除分支公共类型退化为 `Number`；两段累加和 `.toDouble()` 再除，归 Double。
- 改后行号：`P/core/host/rootpolishstep/RootpolishstepStats.kt:40`、`:43`。

### 20. core/host/skeltonblank（2 条，本轮新修）

- 错误原文：`SkeltonblankHost.kt:111:35 Return type mismatch: expected BlankSkipStage, actual Any`；`:115:60 Classifier 'data class Failed : BlankSkipHostState' has no companion object`。
- 修法：Failed 分支误返 State；改映射 `BlankSkipStage.Failed`。Empty 分支经回读已正确。
- 改后行号：`P/core/host/skeltonblank/SkeltonblankHost.kt:115`。

### 21. core/host/thumbslide（2 条，本轮新修）

- 错误原文：`ThumbslideHost.kt:63:17 No value passed for parameter 'rawPage'`；`:63:25 No parameter named 'page'`。
- 修法：`compute` 形参名为 `rawPage`，具名实参 `page = 1` 改为 `rawPage = 1`。
- 改后行号：`P/core/host/thumbslide/ThumbslideHost.kt:63`。

### 22. core/stats/hourband/slot（2 条，本轮新修）

- 错误原文：`HourOfMs.kt:5:20 Unresolved reference 'floorMod'`（非法/不可解析的 math 导入）；`:46:20 Unresolved reference 'floorMod'`。
- 修法：删除 `import kotlin.math.floorMod`；包内补私有纯算术实现 `floorMod(a, b) = ((a % b) + b) % b`，负毫秒取正余数语义不变。
- 改后行号：`P/core/stats/hourband/slot/HourOfMs.kt:45`（调用）、`:51`（helper）。

### 23. core/host/bmkblank2（1 条，本轮新修）

- 错误原文：`Bmkblank2Host.kt:41:9 'public' property exposes its private-in-file type Bmkblank2Mark`。
- 修法：`lastMark` 为公开只读属性，其类型不能是 file-private；`private enum class` 去掉 `private`，与属性同可见性。
- 改后行号：`P/core/host/bmkblank2/Bmkblank2Host.kt:4`。

### 24. core/host/boreholestep（1 条，本轮新修）

- 错误原文：`BoreholeStepStats.kt:107:16 Return type mismatch: expected Map<String,Double>, actual Map<BoreholeStepDirection,Double>`。
- 修法：`byDirection` 键为枚举；`mapKeys { it.key.label }` 转中文标签键后再 `mapValues` 算占比。
- 改后行号：`P/core/host/boreholestep/BoreholeStepStats.kt:108-109`。

### 25. core/host/errorblanky（1 条，本轮新修）

- 错误原文：`ErrorblankyHost.kt:37:9 'public' property exposes its private-in-file type ErrorblankyMark`。
- 修法：枚举去 `private`，与公开 `lastMark` 属性同可见性。
- 改后行号：`P/core/host/errorblanky/ErrorblankyHost.kt:4`。

### 26. core/host/floatsinkweight（1 条，本轮新修）

- 错误原文：`FloatsinkWeightStats.kt:81:44 Unresolved reference 'avgScore'`。
- 修法：累加器只持有 `scoreSum` 与 `totalItems`，没有 `avgScore` 字段；`scoreSpread` 改为内联 `maxScore - (if (totalItems > 0) scoreSum / totalItems else 0.0)`。
- 改后行号：`P/core/host/floatsinkweight/FloatsinkWeightStats.kt:81`。

### 27. core/host/importcheck（1 条，本轮新修）

- 错误原文：`ImportcheckHost.kt:41:9 'public' property exposes its private-in-file type ImportcheckMark`。
- 修法：枚举去 `private`。
- 改后行号：`P/core/host/importcheck/ImportcheckHost.kt:4`。

### 28. core/host/inkirisblue（1 条，本轮新修）

- 错误原文：`InkirisblueHost.kt:127:24 Unresolved reference 'min'`。
- 修法：无 `kotlin.math.min` 导入且属 Float 运算；改为成员形式 `raw.coerceAtMost(1f)`，再 `coerceIn(MIN, MAX)`。
- 改后行号：`P/core/host/inkirisblue/InkirisblueHost.kt:127`。

### 29. core/host/lorepin（1 条，本轮新修）

- 错误原文：`LorepinHost.kt:96:33 Return type mismatch: expected LorepinStage, actual Any`。
- 修法：Empty 分支误返 `LorepinState.Empty`；改映射 `LorepinStage.Empty`。
- 改后行号：`P/core/host/lorepin/LorepinHost.kt:99`。

### 30. core/host/readingandron（1 条，本轮新修）

- 错误原文：`ReadingandronHost.kt:117:23 Unresolved reference 'min'`。
- 修法：Float 运算改成员 `raw.coerceAtMost(1f)`，再 `coerceIn(0f, 1f)`。
- 改后行号：`P/core/host/readingandron/ReadingandronHost.kt:117`。

### 31. core/host/shadowblank（1 条，本轮新修）

- 错误原文：`ShadowblankHost.kt:154:30 Unresolved reference 'REJECTED'`。
- 修法：`reject()` 计入 `rejectedCount`，语义独立于 `INVALID`；`BlankMark` 枚举补 `REJECTED` 成员（注释注明区别于非法入参）。
- 改后行号：`P/core/host/shadowblank/ShadowblankModel.kt:67`；调用点 `ShadowblankHost.kt:154`。

### 32. core/host/sieveform（1 条，本轮新修）

- 错误原文：`SieveFrameStats.kt:45:13 Argument type mismatch: Map<SieveSizeGrade?,Int> vs Map<SieveSizeGrade,Int>`。
- 修法：`gradeOf` 可空；`groupingBy` 前 `mapNotNull { gradeOf(it) }` 滤掉空级，键归非空枚举。
- 改后行号：`P/core/host/sieveform/SieveFrameStats.kt:33`。

### 33. core/host/sootbeatingstep（1 条，本轮新修）

- 错误原文：`SootBeatingStepHost.kt:184:91 Unresolved reference 'reason' on receiver StepResult`。
- 修法：`if (is Ok) … else result.reason` 未能把密封类智能收窄到 `Fail`；改为穷尽 `when`：`is Ok -> …` / `is Fail -> result.reason`，分支内智能收窄合法。
- 改后行号：`P/core/host/sootbeatingstep/SootBeatingStepHost.kt:183-186`。

### 34. core/host/tabblank（1 条，本轮新修）

- 错误原文：`TabblankHost.kt:157:33 Unresolved reference 'REJECTED'`。
- 修法：`reject()` 计入 `rejectedCount`；`TabblankMark` 枚举补 `REJECTED` 成员。
- 改后行号：`P/core/host/tabblank/TabblankModel.kt:68`；调用点 `TabblankHost.kt:157`。

### 35. core/host/tochit（1 条，本轮新修）

- 错误原文：`TocHitHost.kt:52:83 Unresolved reference 'nowMs' on receiver HitEvent`。
- 修法：`nowMs` 只在三个子事件上声明，密封接口本身缺成员；`HitEvent` 接口提升 `val nowMs: Long`，子事件构造属性改 `override val nowMs`。
- 改后行号：`P/core/host/tochit/TocHitModel.kt:33`、`:36`、`:39`、`:42`；调用点 `TocHitHost.kt:52`。

### 36. core/host/typeline2（1 条，本轮新修）

- 错误原文：`Typeline2Host.kt:42:9 'public' property exposes its private-in-file type Typeline2Mark`。
- 修法：枚举去 `private`。
- 改后行号：`P/core/host/typeline2/Typeline2Host.kt:4`。

### 37. core/host/zhushablank（0 条）

- 错误原文：本组错误清单中无该包条目。
- 修法：回读三文件，未发现 `maxOrNull/minOrNull/averageOrNull`、非法 math 导入、同名撞声明等遗留家族问题；未改动。
- 改后行号：无改动。

## ② 未解项与原因

- 未解包：0。89 条清单错误均在本轮或 HEAD 前序提交中落有对应修复；本轮回读逐一定位到声明/调用点。
- 说明：`toneweight`、`aromakeepweight`、`woodfishform` 三包的修复在 HEAD 已含提交（晚于 CI head 7b1ba5f6a），本轮只做回读复核，未重复改动。
- 边界留口：密度桶数 `toInt()` 依赖“桶数有界（`maxBuckets` 上限保护）”的既有前提；若后续放开 `maxBuckets` 上限需再核 Int 取值范围。

## ③ 改动文件绝对路径（本轮新修 33 个 + 前序工作树已改并复核 5 个，共 38 个）

本轮新修：

1. `/home/user/Doubao/chats/38454122521460994/legado/core/src/main/java/io/legado/app/core/host/brushwasherform/BrushWasherStats.kt`
2. `/home/user/Doubao/chats/38454122521460994/legado/core/src/main/java/io/legado/app/core/host/ringcaststep/RingcastStepStats.kt`
3. `/home/user/Doubao/chats/38454122521460994/legado/core/src/main/java/io/legado/app/core/host/gestureswipe/GestureswipeHost.kt`
4. `/home/user/Doubao/chats/38454122521460994/legado/core/src/main/java/io/legado/app/core/host/pressgridweight/PressgridWeightModel.kt`
5. `/home/user/Doubao/chats/38454122521460994/legado/core/src/main/java/io/legado/app/core/host/fanleafblank/FanleafblankStats.kt`
6. `/home/user/Doubao/chats/38454122521460994/legado/core/src/main/java/io/legado/app/core/host/heatcell/HeatCellStats.kt`
7. `/home/user/Doubao/chats/38454122521460994/legado/core/src/main/java/io/legado/app/core/timelinedeepen/density/DensityBand.kt`
8. `/home/user/Doubao/chats/38454122521460994/legado/core/src/main/java/io/legado/app/core/host/bambooladderform/BambooLadderFormStats.kt`
9. `/home/user/Doubao/chats/38454122521460994/legado/core/src/main/java/io/legado/app/core/host/cliffstep/CliffStepModel.kt`
10. `/home/user/Doubao/chats/38454122521460994/legado/core/src/main/java/io/legado/app/core/host/drainholeweight/DrainholeWeightStats.kt`
11. `/home/user/Doubao/chats/38454122521460994/legado/core/src/main/java/io/legado/app/core/host/flattenblank/FlattenBlankStats.kt`
12. `/home/user/Doubao/chats/38454122521460994/legado/core/src/main/java/io/legado/app/core/host/jadeweight/JadeweightStats.kt`
13. `/home/user/Doubao/chats/38454122521460994/legado/core/src/main/java/io/legado/app/core/host/moatstep/MoatStepStats.kt`
14. `/home/user/Doubao/chats/38454122521460994/legado/core/src/main/java/io/legado/app/core/host/relichunt/RelichuntHost.kt`
15. `/home/user/Doubao/chats/38454122521460994/legado/core/src/main/java/io/legado/app/core/host/rootpolishstep/RootpolishstepStats.kt`
16. `/home/user/Doubao/chats/38454122521460994/legado/core/src/main/java/io/legado/app/core/host/skeltonblank/SkeltonblankHost.kt`
17. `/home/user/Doubao/chats/38454122521460994/legado/core/src/main/java/io/legado/app/core/host/thumbslide/ThumbslideHost.kt`
18. `/home/user/Doubao/chats/38454122521460994/legado/core/src/main/java/io/legado/app/core/stats/hourband/slot/HourOfMs.kt`
19. `/home/user/Doubao/chats/38454122521460994/legado/core/src/main/java/io/legado/app/core/host/bmkblank2/Bmkblank2Host.kt`
20. `/home/user/Doubao/chats/38454122521460994/legado/core/src/main/java/io/legado/app/core/host/boreholestep/BoreholeStepStats.kt`
21. `/home/user/Doubao/chats/38454122521460994/legado/core/src/main/java/io/legado/app/core/host/errorblanky/ErrorblankyHost.kt`
22. `/home/user/Doubao/chats/38454122521460994/legado/core/src/main/java/io/legado/app/core/host/floatsinkweight/FloatsinkWeightStats.kt`
23. `/home/user/Doubao/chats/38454122521460994/legado/core/src/main/java/io/legado/app/core/host/importcheck/ImportcheckHost.kt`
24. `/home/user/Doubao/chats/38454122521460994/legado/core/src/main/java/io/legado/app/core/host/inkirisblue/InkirisblueHost.kt`
25. `/home/user/Doubao/chats/38454122521460994/legado/core/src/main/java/io/legado/app/core/host/lorepin/LorepinHost.kt`
26. `/home/user/Doubao/chats/38454122521460994/legado/core/src/main/java/io/legado/app/core/host/readingandron/ReadingandronHost.kt`
27. `/home/user/Doubao/chats/38454122521460994/legado/core/src/main/java/io/legado/app/core/host/shadowblank/ShadowblankModel.kt`
28. `/home/user/Doubao/chats/38454122521460994/legado/core/src/main/java/io/legado/app/core/host/sieveform/SieveFrameStats.kt`
29. `/home/user/Doubao/chats/38454122521460994/legado/core/src/main/java/io/legado/app/core/host/sootbeatingstep/SootBeatingStepHost.kt`
30. `/home/user/Doubao/chats/38454122521460994/legado/core/src/main/java/io/legado/app/core/host/tabblank/TabblankModel.kt`
31. `/home/user/Doubao/chats/38454122521460994/legado/core/src/main/java/io/legado/app/core/host/tochit/TocHitModel.kt`
32. `/home/user/Doubao/chats/38454122521460994/legado/core/src/main/java/io/legado/app/core/host/typeline2/Typeline2Host.kt`
33. `/home/user/Doubao/chats/38454122521460994/legado/core/src/main/java/io/legado/app/core/host/tautweight/TautWeightModel.kt`

复核并随包交付的前序工作树改动（5 个，本轮未再编辑）：

- `/home/user/Doubao/chats/38454122521460994/legado/core/src/main/java/io/legado/app/core/host/toneweight/ToneWeightStats.kt`
- `/home/user/Doubao/chats/38454122521460994/legado/core/src/main/java/io/legado/app/core/host/toneweight/ToneWeightHost.kt`
- `/home/user/Doubao/chats/38454122521460994/legado/core/src/main/java/io/legado/app/core/host/aromakeepweight/AromakeepweightModel.kt`
- `/home/user/Doubao/chats/38454122521460994/legado/core/src/main/java/io/legado/app/core/host/aromakeepweight/AromakeepweightStats.kt`
- `/home/user/Doubao/chats/38454122521460994/legado/core/src/main/java/io/legado/app/core/host/woodfishform/WoodfishFormStats.kt`

## ④ lint-unit 末行原文

本组 109 个 main 文件一次性跑 `python3 data_scripts/lint-unit.py <文件>`，末两行：

```
[OK] core 纯净：109 个 main 文件无平台依赖
[FAIL] 行预算：有效 7861 行 / 总 12263 行（有效档 1000–1600，1600–2000 只报不拦，超 2000 判红）
LINT-UNIT: FAIL（109 文件 · FAIL 1 · WARN 0）
```

- 该唯一 FAIL 为跨批总量行预算闸（7861 有效行），非单文件缺陷；本轮新修的 33 个文件分批 lint 均为 `LINT-UNIT: PASS（…FAIL 0…）`，无超长、尾逗号、括号不平衡、平台依赖告警。

## ⑤ 未验证项

未验证项：云端 CI 未跑、无法本地编译。
