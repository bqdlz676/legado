# core / host/readingcoffer 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ReadingcofferHost` class，`core/host/readingcoffer/ReadingcofferHost.kt:23`，文件 257 行 —— 阅读藻井状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，井格  井深钳制、 回响折算与嘈杂判定收口在本类，接线侧只能发事件不
- `CofferSpec` data class，`core/host/readingcoffer/ReadingcofferModel.kt:14`，文件 73 行 —— 藻井规格（不可变，外部只读）。 @property cofferCells 井格数，钳到 [4, 64]（判据①）。 @property c
- `CofferState` data class，`core/host/readingcoffer/ReadingcofferModel.kt:26`，文件 73 行 —— 藻井状态快照（不可变，外部只读）。 @property spec 当前藻井规格；未设井格时格数恒 0、井深恒 0（判据⑥ Empty 口径）
- `ReadingcofferEvent` sealed interface，`core/host/readingcoffer/ReadingcofferModel.kt:33`，文件 73 行 —— 事件封闭集合：藻井发动作，井格  井深规则收口在 [ReadingcofferHost]。 *
- `ReadingcofferMark` enum class，`core/host/readingcoffer/ReadingcofferModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  嘈杂  同参幂等  空态拒入  非有限输入进 Failed。 *
- `ReadingcofferStage` enum class，`core/host/readingcoffer/ReadingcofferModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  noisy） Empty（未设井格） Failed。 *
- `ReadingcofferStats` data class，`core/host/readingcoffer/ReadingcofferStats.kt:12`，文件 36 行 —— 阅读藻井统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapsho
