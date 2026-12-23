# core / host/shelfhoop 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ShelfhoopHost` class，`core/host/shelfhoop/ShelfhoopHost.kt:23`，文件 263 行 —— 书架箍带状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，带宽  紧力钳制、 束固率折算与压伤判定收口在本类，接线侧只能发事件
- `HoopSpec` data class，`core/host/shelfhoop/ShelfhoopModel.kt:14`，文件 73 行 —— 箍带规格（不可变，外部只读）。 @property bandWidthMm 箍带宽（毫米），钳到 [5, 40]（判据①）。 @proper
- `HoopState` data class，`core/host/shelfhoop/ShelfhoopModel.kt:26`，文件 73 行 —— 箍带状态快照（不可变，外部只读）。 @property spec 当前箍带规格；未设箍带宽时宽恒 0、紧力恒 0（判据⑥ Empty 口径）
- `ShelfhoopEvent` sealed interface，`core/host/shelfhoop/ShelfhoopModel.kt:33`，文件 73 行 —— 事件封闭集合：书架侧发动作，带宽  紧力规则收口在 [ShelfhoopHost]。 *
- `ShelfhoopMark` enum class，`core/host/shelfhoop/ShelfhoopModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  压伤书脊  同参幂等  空态拒入  非有限输入进 Failed。 *
- `ShelfhoopStage` enum class，`core/host/shelfhoop/ShelfhoopModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  overCompressed） Empty（未设箍带宽） Failed。 *
- `ShelfhoopStats` data class，`core/host/shelfhoop/ShelfhoopStats.kt:12`，文件 36 行 —— 书架箍带统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapsho
