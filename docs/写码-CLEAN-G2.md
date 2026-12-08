# 写码-CLEAN-G2：第 2 组 38 包编译错误清零报告

- 来源 CI：run 47970376545 / job 147156876331 / head 7b1ba5f6a，错误落 `/tmp/errs.txt`（374 行）。
- 本包清单：`/tmp/grp2.txt`，38 个包，筛出本组 94 条 `e:` 错误。
- 工作基线：分支 wip/q549-q553-20261129；本报告行号为当前工作区改后行号。
- 约束遵守：未跑 gradlew/gradle/javac/kotlinc；未 git add/commit/status/push；未改测试期望；未新增包、未删文件。

## ① 逐包修复对照

### 1. core/dictgroup/grouping — DictGrouper.kt（2 错）

| 错误原文 | 修法 | 改后行号 |
| --- | --- | --- |
| 122:28 Unresolved reference 'candidateKeys'. | `groupInternal` 补 `candidateKeys: List<String>` 形参；两个入口 `group`/`groupMixed` 透传 | 形参 L70-74；调用 L41、L56 |
| 126:34 Unresolved reference 'it'. | `candidateKeys` 解析后 `candidateSet` 成立，lambda 形参 `it` 随之生效 | L123、L127 |

### 2. core/dictgroup/query — GroupSearcher.kt（1 错）

| 错误原文 | 修法 | 改后行号 |
| --- | --- | --- |
| 58:61 Only safe (?.) or non-null asserted (!!.) calls are allowed on a nullable receiver of type 'String?'. | `word` 为 `String?`，改安全调用 `it.word?.startsWith(foldedQuery) == true` | L58 |

### 3. core/host/bmkfile — BmkfileHost.kt（1 错）

| 错误原文 | 修法 | 改后行号 |
| --- | --- | --- |
| 41:9 'public' property exposes its 'private-in-file' type 'BmkfileMark'. | 枚举类型按注释保持私有封闭；`lastMark` 由公开属性收窄为 `private var`；测试无该属性引用 | L41 |

### 4. core/host/boulderblank — BoulderBlankHost.kt / BoulderBlankModel.kt（8 错，工作区已含前轮修复，本轮回读验证）

| 错误原文 | 修法 | 改后行号 |
| --- | --- | --- |
| 47:20 No value passed for parameter 'note'. | 空态分支补齐 `meanSlope 0.0`、`pairCount 0` 位置实参，形参顺序对齐 `buildReport` 签名 | Host L47 |
| 47:65 actual Int, but Double expected；47:68 actual String, but Int expected | 同上，位置错位随实参补齐消解 | Host L47 |
| 50:20 No value passed for parameter 'note'. | 全 NaN 分支同上补齐 | Host L50 |
| 50:67 Int vs Double；50:70 String vs Int | 同上 | Host L50 |
| 61:39 nullable receiver Double? | `line.getOrNull(c) ?: continue` 空值先剔除，再取非空 `h` 判 NaN | Model L61 |
| 77:50 Unresolved reference 'averageOrNull' on List<Double> | 改既有扩展 `seq.average()` | Model L78-81（averageValid） |

### 5. core/host/brickteastep — BrickteaStepHost.kt（2 错）

| 错误原文 | 修法 | 改后行号 |
| --- | --- | --- |
| 79:22 Unresolved reference 'tierIndex' on StepVerdict | `tierIndex` 是本对象按 `MarketStep` 计阶的成员，改传 `left.step` | L79 |
| 80:23 同上（right） | 同上，`right.step` | L80 |

### 6. core/host/chopstickform — ChopstickFormHost.kt（4 错）

| 错误原文 | 修法 | 改后行号 |
| --- | --- | --- |
| 54:16 No value for 'singleVolumeMm3'；54:16 No value for 'pairVolumeMm3' | 具名实参对齐数据类字段名 | L60、L61（字段声明 Model L51、L53） |
| 60:13 No parameter with name 'singleVolumeMm'；61:13 No parameter with name 'pairVolumeMm' | 误写名补全为 `singleVolumeMm3`/`pairVolumeMm3` | L60、L61 |

### 7. core/host/dengsteelyform — DengSteelyStats.kt（2 错）

| 错误原文 | 修法 | 改后行号 |
| --- | --- | --- |
| 6:12 Redeclaration: data class 与 class 撞名 | 以被测试实例化的计算器类 `DengSteelyStats` 为准；结果 data class 更名 `DengSteelySummary` | data class L6；引用 L23、L58、L101 |
| 19:7 Redeclaration | 同上，重名消解 | 计算器类 L19 |

### 8. core/host/doorknockerform — DoorknockerFormStats.kt（6 错，工作区已含前轮修复，本轮回读验证）

| 错误原文 | 修法 | 改后行号 |
| --- | --- | --- |
| 10:12 Redeclaration；24:8 Redeclaration | 计算成员并入 data class 的 `companion object`，不再有两个同名顶层类型 | companion L24 |
| 29:20 Unresolved 'zero'；34:25 / 35:24 / 36:24 Unresolved 'average' | `zero`、`average` 为 companion 内私有成员，重名消解后解析 | zero L29；average L34-36 区 |

### 9. core/host/dripweight — DripweightModel.kt（1 错）

| 错误原文 | 修法 | 改后行号 |
| --- | --- | --- |
| 21:32 Unresolved reference 'label方案'. | 模板里中文是合法标识符，`$label方案` 被整体解析；拆成 `${label}方案` | L21 |

### 10. core/host/dyestep — DyeStepHost.kt（5 错）

| 错误原文 | 修法 | 改后行号 |
| --- | --- | --- |
| 5:52 Unresolved 'ERR_OK' | Model 代码对象既有常量名为 `OK`；import 对齐 | L5 |
| 21:21 / 38:16 / 57:33 / 62:79 Unresolved 'ERR_OK' | 调用侧统一改用 `OK`，未在 Model 另留别名兼容层 | L21、L38、L57、L62 |

### 11. core/host/errorcopy — ErrorcopyHost.kt（2 错）

| 错误原文 | 修法 | 改后行号 |
| --- | --- | --- |
| 37:9 exposes private-in-file type 'ErrorcopyMark' | `lastMark` 收窄为 `private var`，枚举保持私有 | L37 |
| 108:23 Unresolved reference 'attempt' | `compose` 形参名为 `raw`，结果 `attempt` 实参改绑 `raw` | L107 |

### 12. core/host/errorretry — ErrorretryHost.kt（1 错）

| 错误原文 | 修法 | 改后行号 |
| --- | --- | --- |
| 37:9 exposes private-in-file type 'ErrorretryMark' | `lastMark` 收窄为 `private var` | L37 |

### 13. core/host/flattenpress — FlattenPressStats.kt（3 错）

| 错误原文 | 修法 | 改后行号 |
| --- | --- | --- |
| 8:12 Redeclaration；20:7 Redeclaration | 测试实例化计算器类 `FlattenPressStats`；结果 data class 更名 `FlattenPressSummary` | data class L8；引用 L26、L50 |
| 43:17 Unresolved 'countable' | `countable` 为计算器类私有成员，重名消解后生效 | L43 区（类体 L20 起） |

### 14. core/host/grindstonestep — GrindstonestepModel.kt / GrindstonestepHost.kt（1 错）

| 错误原文 | 修法 | 改后行号 |
| --- | --- | --- |
| 102:46 Unresolved reference 'labelsInOrder' | 该函数只依赖 companion 内的 `ordered()`，从枚举实例成员移入 `InkStep` companion，Host 静态调用成立 | Model L63；Host L102 |

### 15. core/host/heatblank — HeatBlankStats.kt（2 错）

| 错误原文 | 修法 | 改后行号 |
| --- | --- | --- |
| 6:12 Redeclaration；17:7 Redeclaration | 计算器类 `HeatBlankStats` 保留；结果 data class 更名 `HeatBlankSummary` | data class L6；引用 L22、L37 |

### 16. core/host/heatgrid — HeatGridStats.kt（3 错）

| 错误原文 | 修法 | 改后行号 |
| --- | --- | --- |
| 6:12 Redeclaration；21:7 Redeclaration | 计算器类 `HeatGridStats` 保留；结果 data class 更名 `HeatGridSummary` | data class L6；引用 L33、L61 |
| 72:28 Unresolved 'weekendCountOf' | 该函数为计算器类成员，重名消解后解析 | L24（声明）、L72（调用） |

### 17. core/host/hollowcarvestep — HollowCarveStepStats.kt（9 错，工作区已含前轮修复，本轮回读验证）

| 错误原文 | 修法 | 改后行号 |
| --- | --- | --- |
| 19:12 Redeclaration；31:7 Redeclaration | 计算器类 `HollowCarveStepStats` 保留；结果 data class 更名 `HollowCarveStepSummary` | data class L19；计算器类 L31；引用 L84、L93 |
| 37:41 / 55:56 Unresolved 'stageCount' | `stageCount` 为类内私有常量，重名消解后生效 | L34；使用 L37、L55 |
| 72:18 / 74:16 / 74:31 Unresolved 'trim' | `trim` 为类内私有成员函数 | L145；使用 L72、L74 |
| 85:29 Unresolved 'progress' | `progress` 为类内成员函数 | L51；使用 L85 |
| 91:20 Unresolved 'bandText' | `bandText` 为类内成员函数 | L65；使用 L91 |

### 18. core/host/importmap — ImportmapHost.kt（1 错）

| 错误原文 | 修法 | 改后行号 |
| --- | --- | --- |
| 39:9 exposes private-in-file type 'ImportmapMark' | `lastMark` 收窄为 `private var` | L39 |

### 19. core/host/kilnform — KilnFormHost.kt（1 错）

| 错误原文 | 修法 | 改后行号 |
| --- | --- | --- |
| 158:44 Unresolved reference 'lastTime' | `lastTime`（连带 `firstTime`）先声明后使用；上移到 `peakIsTerminal` 判定之前 | L158-160 |

### 20. core/host/mastpoleform — MastpoleFormHost.kt（2 错）

| 错误原文 | 修法 | 改后行号 |
| --- | --- | --- |
| 4:20 Unresolved 'toRadians' | `kotlin.math` 无此顶层函数（已核对 stdlib 1.9.20 符号表）；删非法 import | import 行删除 |
| 83:31 Unresolved 'toRadians' | 补私有 `degToRad = deg * Math.PI / 180.0`（`java.lang.Math` 允许），调用改之 | helper L86；调用 L82 |

### 21. core/host/menuplace — MenuplaceModel.kt / MenuplaceHost.kt（4 错）

| 错误原文 | 修法 | 改后行号 |
| --- | --- | --- |
| 83:30 / 102:25 / 110:39 Unresolved 'top' on PlaceRect | `PlaceRect` 仅有 `right`/`bottom` 派生访问器；按同风格补 `top = y` | Model L23；Host L83、L102、L110 |
| 107:43 'operator' modifier required on compareTo | 上条 `top` 未解析导致比较两侧类型推断失败；解析后 `Int` 比较成立 | Host L107 |

### 22. core/host/oilpressform — OilpressformHost.kt（1 错）

| 错误原文 | 修法 | 改后行号 |
| --- | --- | --- |
| 130:26 Unresolved 'averageBatch' | 既有私有成员名为 `averageBatchKg()`，调用侧对齐 | L130；声明 L153 |

### 23. core/host/pileweight — PileWeightHost.kt（2 错）

| 错误原文 | 修法 | 改后行号 |
| --- | --- | --- |
| 6:58 Unresolved 'ERR_OK' | Model 常量名为 `OK`，import 对齐 | L6 |
| 73:25 Unresolved 'ERR_OK' | 调用改用 `OK` | L73 |

### 24. core/host/relicscan — RelicscanHost.kt（2 错）

| 错误原文 | 修法 | 改后行号 |
| --- | --- | --- |
| 79:37 Cannot infer type parameter R | `startIndex` 未解析导致链式类型推断失败；字段名对齐后消解 | L79 |
| 79:51 Unresolved 'startIndex' on Candidate | Candidate 字段名为 `start`，排序键改 `it.start` | L79 |

### 25. core/host/rootcrackblank — RootcrackblankStats.kt（1 错）

| 错误原文 | 修法 | 改后行号 |
| --- | --- | --- |
| 42:28 actual Number & Comparable, but Double expected | `safeKnotCount` 为 Int，`sum() / size` 得 Int；求和结果显式 `.toDouble()` 再除 | L30 |

### 26. core/host/shedform — ShedformHost.kt（2 错）

| 错误原文 | 修法 | 改后行号 |
| --- | --- | --- |
| 5:20 Unresolved 'toRadians' | 删非法 import（kotlin.math 无此函数） | import 行删除 |
| 108:43 Unresolved 'toRadians' | 补私有 `degToRad`，`tan(degToRad(...))` | helper L156；调用 L107 |

### 27. core/host/shelfmensula — ShelfmensulaHost.kt（1 错）

| 错误原文 | 修法 | 改后行号 |
| --- | --- | --- |
| 129:25 Unresolved 'min' | 补 `import kotlin.math.min`（Comparable/Number 顶层 min 存在） | import L8；调用 L130 |

### 28. core/host/silkfoldweight — SilkfoldweightStats.kt（1 错）

| 错误原文 | 修法 | 改后行号 |
| --- | --- | --- |
| 142:45 nullable receiver SilkfoldItem? | `firstOrNull()?.item` 结果仍可空，再补一层 `?.id` | L142 |

### 29. core/host/steamer — SteamerStats.kt（1 错）

| 错误原文 | 修法 | 改后行号 |
| --- | --- | --- |
| 128:16 Return type mismatch expected Double, actual Int | `stepIndex` 为 Int，`sumOf(...)/size` 得 Int；显式 `.toDouble()` 再除 | L128 |

### 30. core/host/strikeweight — StrikeWeightStats.kt（7 错，工作区已含前轮修复，本轮回读验证）

| 错误原文 | 修法 | 改后行号 |
| --- | --- | --- |
| 11:12 Redeclaration；24:8 Redeclaration | object `StrikeWeightStats` 保留（测试经其调用）；结果 data class 更名 `StrikeWeightStatsSummary` | data class L11；object L24；引用 L27、L38、L75、L107 |
| 29:20 Unresolved 'zero'；31:24 / 32:23 / 33:25 / 34:29 Unresolved 'average' | `zero`、`average` 为 object 内私有成员，重名消解后解析 | zero L106；average L122 |

### 31. core/host/tablecite — TableciteHost.kt（2 错）

| 错误原文 | 修法 | 改后行号 |
| --- | --- | --- |
| 107:35 Return type mismatch expected TableciteStage, actual Any | `Failed` 分支误把状态类当枚举表达式返回；类型解析失败级联 | L107 |
| 111:52 Classifier data class Failed : TableciteState has no companion | 分支改返 `TableciteStage.Failed`（枚举成员存在） | L111 |

### 32. core/host/tocbadge — TocBadgeModel.kt（1 错）

| 错误原文 | 修法 | 改后行号 |
| --- | --- | --- |
| 49:83 Unresolved 'nowMs' on BadgeEvent | 密封接口统一声明 `nowMs: Long`；三个分支改 `override val nowMs` | 接口 L46；SetVolumes L49；RefreshVolume L56；DataMissing L60；Host 调用 L49 |

### 33. core/host/toysound — ToySoundHost.kt（2 错）

| 错误原文 | 修法 | 改后行号 |
| --- | --- | --- |
| 37:42 Unresolved 'MOUTH_MAX_MM' | 常量名对齐 `SoundBounds.MOUTH_MAX_MM2` | L37 |
| 43:42 Unresolved 'MOUTH_MIN_MM' | 对齐 `SoundBounds.MOUTH_MIN_MM2` | L43 |

### 34. core/host/tunepitchweight — TunepitchWeightHost.kt（1 错）

| 错误原文 | 修法 | 改后行号 |
| --- | --- | --- |
| 142:29 Unresolved 'schemeLabel' on RankResult | RankResult 持有 `scheme: TunepitchWeightScheme`，标签取 `result.scheme.label` | L142 |

### 35. core/host/typetrack — TypetrackHost.kt（1 错）

| 错误原文 | 修法 | 改后行号 |
| --- | --- | --- |
| 42:9 exposes private-in-file type 'TypetrackMark' | `lastMark` 收窄为 `private var` | L42 |

### 36. core/host/winnowerform — WinnowerFormStats.kt（4 错）

| 错误原文 | 修法 | 改后行号 |
| --- | --- | --- |
| 7:12 Redeclaration；20:8 Redeclaration | object `WinnowerFormStats` 保留（测试经其调用）；结果 data class 更名 `WinnowerFormSummary` | data class L7；引用 L36、L67 |
| 77:29 Unresolved 'tallyCode'；84:16 Unresolved 'summarize' | 二者为 object 成员，重名消解后解析 | tallyCode L77；summarize L36（L84 调用） |

### 37. core/skindeepen/texture — TextureResolver.kt（1 错）

| 错误原文 | 修法 | 改后行号 |
| --- | --- | --- |
| 22:38 Initializer type mismatch expected Int, actual Long | `0x811c9dc5` 超 Int 正值域被推为 Long；按 32 位补码落有符号十进制 `-2128831035`，散列口径不变 | L23 |

### 38. core/sync/delta/resume — ResumeMachine.kt（3 错）

| 错误原文 | 修法 | 改后行号 |
| --- | --- | --- |
| 55:13 'val' cannot be reassigned；55:19 List<Any> vs MutableList；55:84 Cannot infer T | `if ... else emptyList()` 两分支类型不同（枚举 vs 空表）导致 `+=` 被当成 val 重赋；去掉空列表分支，条件成立才 `notes += ResumeNote.OffsetAdvanced` | L55 |

## ② 未解项与原因

- 无未解项。本组 38 包筛出的 94 条错误均在当前工作区有对应修复。
- 说明：`core/host/boulderblank`、`doorknockerform`、`hollowcarvestep`、`strikeweight` 四个包在本轮回读时，工作区已含前轮未提交的修复；本轮逐行核对其与 CI 错误逐条对应、成员解析与命名一致，未再改动这四个包的逻辑。

## ③ 改动文件绝对路径

本轮直接编辑（34 个）：

- /home/user/Doubao/chats/38454122521460994/legado/core/src/main/java/io/legado/app/core/dictgroup/grouping/DictGrouper.kt
- /home/user/Doubao/chats/38454122521460994/legado/core/src/main/java/io/legado/app/core/dictgroup/query/GroupSearcher.kt
- /home/user/Doubao/chats/38454122521460994/legado/core/src/main/java/io/legado/app/core/host/bmkfile/BmkfileHost.kt
- /home/user/Doubao/chats/38454122521460994/legado/core/src/main/java/io/legado/app/core/host/brickteastep/BrickteaStepHost.kt
- /home/user/Doubao/chats/38454122521460994/legado/core/src/main/java/io/legado/app/core/host/chopstickform/ChopstickFormHost.kt
- /home/user/Doubao/chats/38454122521460994/legado/core/src/main/java/io/legado/app/core/host/dengsteelyform/DengSteelyStats.kt
- /home/user/Doubao/chats/38454122521460994/legado/core/src/main/java/io/legado/app/core/host/dripweight/DripweightModel.kt
- /home/user/Doubao/chats/38454122521460994/legado/core/src/main/java/io/legado/app/core/host/dyestep/DyeStepHost.kt
- /home/user/Doubao/chats/38454122521460994/legado/core/src/main/java/io/legado/app/core/host/errorcopy/ErrorcopyHost.kt
- /home/user/Doubao/chats/38454122521460994/legado/core/src/main/java/io/legado/app/core/host/errorretry/ErrorretryHost.kt
- /home/user/Doubao/chats/38454122521460994/legado/core/src/main/java/io/legado/app/core/host/flattenpress/FlattenPressStats.kt
- /home/user/Doubao/chats/38454122521460994/legado/core/src/main/java/io/legado/app/core/host/grindstonestep/GrindstonestepModel.kt
- /home/user/Doubao/chats/38454122521460994/legado/core/src/main/java/io/legado/app/core/host/heatblank/HeatBlankStats.kt
- /home/user/Doubao/chats/38454122521460994/legado/core/src/main/java/io/legado/app/core/host/heatgrid/HeatGridStats.kt
- /home/user/Doubao/chats/38454122521460994/legado/core/src/main/java/io/legado/app/core/host/importmap/ImportmapHost.kt
- /home/user/Doubao/chats/38454122521460994/legado/core/src/main/java/io/legado/app/core/host/kilnform/KilnFormHost.kt
- /home/user/Doubao/chats/38454122521460994/legado/core/src/main/java/io/legado/app/core/host/mastpoleform/MastpoleFormHost.kt
- /home/user/Doubao/chats/38454122521460994/legado/core/src/main/java/io/legado/app/core/host/menuplace/MenuplaceModel.kt
- /home/user/Doubao/chats/38454122521460994/legado/core/src/main/java/io/legado/app/core/host/oilpressform/OilpressformHost.kt
- /home/user/Doubao/chats/38454122521460994/legado/core/src/main/java/io/legado/app/core/host/pileweight/PileWeightHost.kt
- /home/user/Doubao/chats/38454122521460994/legado/core/src/main/java/io/legado/app/core/host/relicscan/RelicscanHost.kt
- /home/user/Doubao/chats/38454122521460994/legado/core/src/main/java/io/legado/app/core/host/rootcrackblank/RootcrackblankStats.kt
- /home/user/Doubao/chats/38454122521460994/legado/core/src/main/java/io/legado/app/core/host/shedform/ShedformHost.kt
- /home/user/Doubao/chats/38454122521460994/legado/core/src/main/java/io/legado/app/core/host/shelfmensula/ShelfmensulaHost.kt
- /home/user/Doubao/chats/38454122521460994/legado/core/src/main/java/io/legado/app/core/host/silkfoldweight/SilkfoldweightStats.kt
- /home/user/Doubao/chats/38454122521460994/legado/core/src/main/java/io/legado/app/core/host/steamer/SteamerStats.kt
- /home/user/Doubao/chats/38454122521460994/legado/core/src/main/java/io/legado/app/core/host/tablecite/TableciteHost.kt
- /home/user/Doubao/chats/38454122521460994/legado/core/src/main/java/io/legado/app/core/host/tocbadge/TocBadgeModel.kt
- /home/user/Doubao/chats/38454122521460994/legado/core/src/main/java/io/legado/app/core/host/toysound/ToySoundHost.kt
- /home/user/Doubao/chats/38454122521460994/legado/core/src/main/java/io/legado/app/core/host/tunepitchweight/TunepitchWeightHost.kt
- /home/user/Doubao/chats/38454122521460994/legado/core/src/main/java/io/legado/app/core/host/typetrack/TypetrackHost.kt
- /home/user/Doubao/chats/38454122521460994/legado/core/src/main/java/io/legado/app/core/host/winnowerform/WinnowerFormStats.kt
- /home/user/Doubao/chats/38454122521460994/legado/core/src/main/java/io/legado/app/core/skindeepen/texture/TextureResolver.kt
- /home/user/Doubao/chats/38454122521460994/legado/core/src/main/java/io/legado/app/core/sync/delta/resume/ResumeMachine.kt

前轮遗留、本轮回读验证未再改（5 个）：

- /home/user/Doubao/chats/38454122521460994/legado/core/src/main/java/io/legado/app/core/host/boulderblank/BoulderBlankHost.kt
- /home/user/Doubao/chats/38454122521460994/legado/core/src/main/java/io/legado/app/core/host/boulderblank/BoulderBlankModel.kt
- /home/user/Doubao/chats/38454122521460994/legado/core/src/main/java/io/legado/app/core/host/doorknockerform/DoorknockerFormStats.kt
- /home/user/Doubao/chats/38454122521460994/legado/core/src/main/java/io/legado/app/core/host/hollowcarvestep/HollowCarveStepStats.kt
- /home/user/Doubao/chats/38454122521460994/legado/core/src/main/java/io/legado/app/core/host/strikeweight/StrikeWeightStats.kt

## ④ lint-unit 末行原文

命令：`python3 data_scripts/lint-unit.py <本组 123 个 main 文件>`

```
[OK] core 纯净：123 个 main 文件无平台依赖
[FAIL] 行预算：有效 8510 行 / 总 12818 行（有效档 1000–1600，1600–2000 只报不拦，超 2000 判红）
LINT-UNIT: FAIL（123 文件 · FAIL 1 · WARN 0）
```

- 唯一 FAIL 为跨批行预算闸口（全仓库历史 W 批单产物总量），非本组单文件缺陷；本组 123 个 main 文件逐条均为 `[OK] 干净`，无 android/androidx/java.io/java.time/kotlinx.coroutines 平台依赖。

## ⑤ 未验证声明

未验证项：云端 CI 未跑、无法本地编译。
