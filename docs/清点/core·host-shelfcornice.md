# core / host/shelfcornice 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ShelfcorniceHost` class，`core/host/shelfcornice/ShelfcorniceHost.kt:25`，文件 255 行 —— 书架檐口线脚状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，层数  出挑钳制、 层次韵律折算与积尘判定收口在本类，接线侧只能
- `CorniceSpec` data class，`core/host/shelfcornice/ShelfcorniceModel.kt:14`，文件 73 行 —— 檐口线脚规格（不可变，外部只读）。 @property mouldingCount 线脚层数，钳到 [1, 7]（判据①）。 @proper
- `CorniceState` data class，`core/host/shelfcornice/ShelfcorniceModel.kt:26`，文件 73 行 —— 檐口状态快照（不可变，外部只读）。 @property spec 当前檐口规格；未设层数时层数恒下限 1、出挑恒下限 10（判据⑥ Empt
- `ShelfcorniceEvent` sealed interface，`core/host/shelfcornice/ShelfcorniceModel.kt:33`，文件 73 行 —— 事件封闭集合：檐口发动作，层数  出挑规则收口在 [ShelfcorniceHost]。 *
- `ShelfcorniceMark` enum class，`core/host/shelfcornice/ShelfcorniceModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  积尘  同参幂等  空态拒入  非有限输入进 Failed。 *
- `ShelfcorniceStage` enum class，`core/host/shelfcornice/ShelfcorniceModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  dusty） Empty（未设层数） Failed。 *
- `ShelfcorniceStats` data class，`core/host/shelfcornice/ShelfcorniceStats.kt:12`，文件 36 行 —— 檐口线脚统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapsho
