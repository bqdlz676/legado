# core / host/shelfmodillion 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ShelfmodillionHost` class，`core/host/shelfmodillion/ShelfmodillionHost.kt:17`，文件 249 行 —— 书架托檐石状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，托石钳制、 阴影层次折算与断裂判定收口在本类，接线侧只能发事件不能
- `ModillionSpec` data class，`core/host/shelfmodillion/ShelfmodillionModel.kt:14`，文件 73 行 —— 托檐石规格（不可变，外部只读）。 @property bracketCount 托石数，钳到 [1, 12]（判据①）。 @property
- `ModillionState` data class，`core/host/shelfmodillion/ShelfmodillionModel.kt:26`，文件 73 行 —— 托檐石状态快照（不可变，外部只读）。 @property spec 当前规格；未设托石时数恒 0、挑出 0（判据⑥ Empty 口径）。 @
- `ShelfmodillionEvent` sealed interface，`core/host/shelfmodillion/ShelfmodillionModel.kt:33`，文件 73 行 —— 事件封闭集合：书架托檐石发动作，挑檐规则收口在 [ShelfmodillionHost]。 *
- `ShelfmodillionMark` enum class，`core/host/shelfmodillion/ShelfmodillionModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  断裂  同参幂等  空态拒入  非有限输入进 Failed。 *
- `ShelfmodillionStage` enum class，`core/host/shelfmodillion/ShelfmodillionModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  cracked） Empty（未设托石） Failed。 *
- `ShelfmodillionStats` data class，`core/host/shelfmodillion/ShelfmodillionStats.kt:12`，文件 36 行 —— 书架托檐石统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapsh
