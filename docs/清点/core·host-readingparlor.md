# core / host/readingparlor 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ReadingparlorHost` class，`core/host/readingparlor/ReadingparlorHost.kt:24`，文件 262 行 —— 起居室状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，座距  书墙比钳制、 舒适度折算与局促判定收口在本类，接线侧只能发事件
- `ParlorSpec` data class，`core/host/readingparlor/ReadingparlorModel.kt:14`，文件 73 行 —— 起居室规格（不可变，外部只读）。 @property seatingDistanceDp 沙发距（dp），钳到 [400, 2000]（判据
- `ParlorState` data class，`core/host/readingparlor/ReadingparlorModel.kt:26`，文件 73 行 —— 起居室状态快照（不可变，外部只读）。 @property spec 当前起居室规格；未设座距时座距恒下限 400、书墙比恒 0（判据⑥ Em
- `ReadingparlorEvent` sealed interface，`core/host/readingparlor/ReadingparlorModel.kt:33`，文件 73 行 —— 事件封闭集合：起居室发动作，座距  书墙比规则收口在 [ReadingparlorHost]。 *
- `ReadingparlorMark` enum class，`core/host/readingparlor/ReadingparlorModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  局促  同参幂等  空态拒入  非有限输入进 Failed。 *
- `ReadingparlorStage` enum class，`core/host/readingparlor/ReadingparlorModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  cramped） Empty（未设座距） Failed。 *
- `ReadingparlorStats` data class，`core/host/readingparlor/ReadingparlorStats.kt:12`，文件 36 行 —— 起居室统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapshot
