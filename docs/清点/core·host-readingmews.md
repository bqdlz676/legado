# core / host/readingmews 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ReadingmewsHost` class，`core/host/readingmews/ReadingmewsHost.kt:17`，文件 249 行 —— 阅读鹰舍改书库状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，格位钳制、 藏书容量折算与逼仄判定收口在本类，接线侧只能发事件
- `MewsSpec` data class，`core/host/readingmews/ReadingmewsModel.kt:14`，文件 73 行 —— 鹰舍书库规格（不可变，外部只读）。 @property stallCount 格位数，钳到 [2, 24]（判据①）。 @property 
- `MewsState` data class，`core/host/readingmews/ReadingmewsModel.kt:26`，文件 73 行 —— 鹰舍书库状态快照（不可变，外部只读）。 @property spec 当前规格；未设格位时数恒 0、廊道宽 0（判据⑥ Empty 口径）。
- `ReadingmewsEvent` sealed interface，`core/host/readingmews/ReadingmewsModel.kt:33`，文件 73 行 —— 事件封闭集合：阅读鹰舍改书库发动作，藏书规则收口在 [ReadingmewsHost]。 *
- `ReadingmewsMark` enum class，`core/host/readingmews/ReadingmewsModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  逼仄  同参幂等  空态拒入  非有限输入进 Failed。 *
- `ReadingmewsStage` enum class，`core/host/readingmews/ReadingmewsModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  cramped） Empty（未设格位） Failed。 *
- `ReadingmewsStats` data class，`core/host/readingmews/ReadingmewsStats.kt:12`，文件 36 行 —— 阅读鹰舍改书库统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snap
