# core / host/readingchapterhouse 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ReadingchapterhouseHost` class，`core/host/readingchapterhouse/ReadingchapterhouseHost.kt:17`，文件 239 行 —— 阅读议事厅状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，座位数与议题时限 钳制、议事效率折算与超时判定收口在本类，接线侧只
- `ChapterhouseSpec` data class，`core/host/readingchapterhouse/ReadingchapterhouseModel.kt:14`，文件 73 行 —— 议事厅规格（不可变，外部只读）。 @property seatCount 座位数，钳到 [3, 40]（判据①）。 @property se
- `ChapterhouseState` data class，`core/host/readingchapterhouse/ReadingchapterhouseModel.kt:26`，文件 73 行 —— 议事厅状态快照（不可变，外部只读）。 @property spec 当前议事厅规格；未设座位数时座位取下限 3、时限取下限 10（判据⑥ E
- `ReadingchapterhouseEvent` sealed interface，`core/host/readingchapterhouse/ReadingchapterhouseModel.kt:33`，文件 73 行 —— 事件封闭集合：议事厅发动作，效率规则收口在 [ReadingchapterhouseHost]。 *
- `ReadingchapterhouseMark` enum class，`core/host/readingchapterhouse/ReadingchapterhouseModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  超时  同参幂等  空态拒入  非有限输入进 Failed。 *
- `ReadingchapterhouseStage` enum class，`core/host/readingchapterhouse/ReadingchapterhouseModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  overtime） Empty（未设座位） Failed。 *
- `ReadingchapterhouseStats` data class，`core/host/readingchapterhouse/ReadingchapterhouseStats.kt:12`，文件 36 行 —— 议事厅统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapshot
