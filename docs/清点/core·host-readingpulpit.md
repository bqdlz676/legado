# core / host/readingpulpit 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ReadingpulpitHost` class，`core/host/readingpulpit/ReadingpulpitHost.kt:24`，文件 265 行 —— 讲经台状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，倾角  扶手钳制、 舒适度折算与压腕判定收口在本类，接线侧只能发事件不
- `PulpitSpec` data class，`core/host/readingpulpit/ReadingpulpitModel.kt:14`，文件 73 行 —— 讲经台规格（不可变，外部只读）。 @property topTiltDeg 台面倾角（度），钳到 [0, 45]（判据①）。 @proper
- `PulpitState` data class，`core/host/readingpulpit/ReadingpulpitModel.kt:26`，文件 73 行 —— 讲经台状态快照（不可变，外部只读）。 @property spec 当前讲经台规格；未设倾角时倾角恒下限 0、扶手高恒下限 600（判据⑥ 
- `ReadingpulpitEvent` sealed interface，`core/host/readingpulpit/ReadingpulpitModel.kt:33`，文件 73 行 —— 事件封闭集合：讲经台发动作，倾角  扶手规则收口在 [ReadingpulpitHost]。 *
- `ReadingpulpitMark` enum class，`core/host/readingpulpit/ReadingpulpitModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  压腕  同参幂等  空态拒入  非有限输入进 Failed。 *
- `ReadingpulpitStage` enum class，`core/host/readingpulpit/ReadingpulpitModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  wristPressed） Empty（未设倾角） Failed。 *
- `ReadingpulpitStats` data class，`core/host/readingpulpit/ReadingpulpitStats.kt:12`，文件 36 行 —— 讲经台统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapshot
