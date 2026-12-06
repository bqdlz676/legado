# core / host/readingcapitulum 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ReadingcapitulumHost` class，`core/host/readingcapitulum/ReadingcapitulumHost.kt:26`，文件 264 行 —— 议事厅状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，环数  时长钳制、 定议折算与僵持判定收口在本类，接线侧只能发事件不能
- `CapitulumSpec` data class，`core/host/readingcapitulum/ReadingcapitulumModel.kt:14`，文件 73 行 —— 议事厅规格（不可变，外部只读）。 @property seatRings 座次环数，钳到 [1, 8]（判据①）。 @property se
- `CapitulumState` data class，`core/host/readingcapitulum/ReadingcapitulumModel.kt:26`，文件 73 行 —— 议事厅状态快照（不可变，外部只读）。 @property spec 当前议事厅规格；未设座次时环数恒 1、时长恒 15（判据⑥ Empty 
- `ReadingcapitulumEvent` sealed interface，`core/host/readingcapitulum/ReadingcapitulumModel.kt:33`，文件 73 行 —— 事件封闭集合：议事厅发动作，定议规则收口在 [ReadingcapitulumHost]。 *
- `ReadingcapitulumMark` enum class，`core/host/readingcapitulum/ReadingcapitulumModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  僵持  同参幂等  空态拒入  预留非有限输入 Failed。 *
- `ReadingcapitulumStage` enum class，`core/host/readingcapitulum/ReadingcapitulumModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  deadlock） Empty（未设座次） Failed。 *
- `ReadingcapitulumStats` data class，`core/host/readingcapitulum/ReadingcapitulumStats.kt:12`，文件 36 行 —— 议事厅统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapshot
