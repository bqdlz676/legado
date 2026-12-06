# core / host/shelffrieze 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ShelffriezeHost` class，`core/host/shelffrieze/ShelffriezeHost.kt:18`，文件 244 行 —— 檐壁状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，壁高与浮雕块数 钳制、叙事节奏折算与断裂判定收口在本类，接线侧只能发事件
- `FriezeSpec` data class，`core/host/shelffrieze/ShelffriezeModel.kt:15`，文件 74 行 —— 檐壁规格（不可变，外部只读）。 @property bandHeightMm 壁带高度（毫米），钳到 [40, 400]（判据①）。 @pr
- `FriezeState` data class，`core/host/shelffrieze/ShelffriezeModel.kt:27`，文件 74 行 —— 檐壁状态快照（不可变，外部只读）。 @property spec 当前檐壁规格；未设壁高时高度取下限、块数取下限（判据⑥ Empty）。 @
- `ShelffriezeEvent` sealed interface，`core/host/shelffrieze/ShelffriezeModel.kt:34`，文件 74 行 —— 事件封闭集合：排版侧发动作，檐壁规则收口在 [ShelffriezeHost]。 *
- `ShelffriezeMark` enum class，`core/host/shelffrieze/ShelffriezeModel.kt:47`，文件 74 行 —— 本包内收口标记：常规接受  越界钳制  叙事断裂  同参幂等  拒入  非有限输入进 Failed。 *
- `ShelffriezeStage` enum class，`core/host/shelffrieze/ShelffriezeModel.kt:68`，文件 74 行 —— 宿主四态：Ready  Degraded（有 clamped  interrupted） Empty（未设壁高） Failed。 *
- `ShelffriezeStats` data class，`core/host/shelffrieze/ShelffriezeStats.kt:13`，文件 39 行 —— 檐壁统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapshot]
