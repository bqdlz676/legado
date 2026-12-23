# core / host/readingbouleuterion 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ReadingbouleuterionHost` class，`core/host/readingbouleuterion/ReadingbouleuterionHost.kt:26`，文件 257 行 —— 阅读议事厅状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，圈数  讲台钳制、 声场辐射折算与视线遮挡判定收口在本类，接线侧只
- `BouleuterionSpec` data class，`core/host/readingbouleuterion/ReadingbouleuterionModel.kt:14`，文件 73 行 —— 议事厅规格（不可变，外部只读）。 @property seatRings 席位圈数，钳到 [2, 16]（判据①）。 @property d
- `BouleuterionState` data class，`core/host/readingbouleuterion/ReadingbouleuterionModel.kt:26`，文件 73 行 —— 议事厅状态快照（不可变，外部只读）。 @property spec 当前厅座规格；未设圈数时圈数恒 2、讲台恒 200mm（判据⑥ Empt
- `ReadingbouleuterionEvent` sealed interface，`core/host/readingbouleuterion/ReadingbouleuterionModel.kt:33`，文件 73 行 —— 事件封闭集合：议事厅侧发动作，圈数  讲台规则收口在 [ReadingbouleuterionHost]。 *
- `ReadingbouleuterionMark` enum class，`core/host/readingbouleuterion/ReadingbouleuterionModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  遮挡视线  同参幂等  空态拒入  非有限输入进 Failed。 *
- `ReadingbouleuterionStage` enum class，`core/host/readingbouleuterion/ReadingbouleuterionModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  sightBlocked） Empty（未设圈数） Failed。 *
- `ReadingbouleuterionStats` data class，`core/host/readingbouleuterion/ReadingbouleuterionStats.kt:12`，文件 36 行 —— 阅读议事厅统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapsh
