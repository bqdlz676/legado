# core / host/readingcalefactory 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ReadingcalefactoryHost` class，`core/host/readingcalefactory/ReadingcalefactoryHost.kt:24`，文件 261 行 —— 取暖室状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，炉口  室温钳制、 舒适折算与燥热判定收口在本类，接线侧只能发事件不能
- `CalefactorySpec` data class，`core/host/readingcalefactory/ReadingcalefactoryModel.kt:14`，文件 73 行 —— 取暖室规格（不可变，外部只读）。 @property hearthCount 炉口数，钳到 [0, 6]（判据①）。 @property r
- `CalefactoryState` data class，`core/host/readingcalefactory/ReadingcalefactoryModel.kt:26`，文件 73 行 —— 取暖室状态快照（不可变，外部只读）。 @property spec 当前取暖室规格；未设炉口时炉口恒 0、室温恒 5（判据⑥ Empty 口
- `ReadingcalefactoryEvent` sealed interface，`core/host/readingcalefactory/ReadingcalefactoryModel.kt:33`，文件 73 行 —— 事件封闭集合：取暖室发动作，舒适与燥热规则收口在 [ReadingcalefactoryHost]。 *
- `ReadingcalefactoryMark` enum class，`core/host/readingcalefactory/ReadingcalefactoryModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  燥热  同参幂等  空态拒入  非有限输入进 Failed。 *
- `ReadingcalefactoryStage` enum class，`core/host/readingcalefactory/ReadingcalefactoryModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  stuffy） Empty（未设炉口） Failed。 *
- `ReadingcalefactoryStats` data class，`core/host/readingcalefactory/ReadingcalefactoryStats.kt:12`，文件 36 行 —— 取暖室统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapshot
