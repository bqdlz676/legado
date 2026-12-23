# core / host/readinglocutory 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ReadinglocutoryHost` class，`core/host/readinglocutory/ReadinglocutoryHost.kt:17`，文件 241 行 —— 阅读对谈室状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，隔间数与吸音率 钳制、交谈清晰折算与串音判定收口在本类，接线侧只能
- `LocutorySpec` data class，`core/host/readinglocutory/ReadinglocutoryModel.kt:14`，文件 73 行 —— 对谈室规格（不可变，外部只读）。 @property cellCount 隔间数，钳到 [1, 12]，越界计 clamped（判据①）。 
- `LocutoryState` data class，`core/host/readinglocutory/ReadinglocutoryModel.kt:26`，文件 73 行 —— 对谈室状态快照（不可变，外部只读）。 @property spec 当前隔间数与吸音率；未设隔间时隔间取下限、吸音率取下限（判据⑥ Empt
- `ReadinglocutoryEvent` sealed interface，`core/host/readinglocutory/ReadinglocutoryModel.kt:33`，文件 73 行 —— 事件封闭集合：排版侧发动作，对谈室规则收口在 [ReadinglocutoryHost]。 *
- `ReadinglocutoryMark` enum class，`core/host/readinglocutory/ReadinglocutoryModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  串音  同参幂等  拒入  非有限输入进 Failed。 *
- `ReadinglocutoryStage` enum class，`core/host/readinglocutory/ReadinglocutoryModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  crosstalk） Empty（未设隔间） Failed。 *
- `ReadinglocutoryStats` data class，`core/host/readinglocutory/ReadinglocutoryStats.kt:12`，文件 36 行 —— 对谈室统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapshot
