# core / host/readingrefectory 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ReadingrefectoryHost` class，`core/host/readingrefectory/ReadingrefectoryHost.kt:23`，文件 246 行 —— 阅读膳堂状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，座数  翻台钳制、 续航折算与翻台紧判定收口在本类，接线侧只能发事件
- `RefectorySpec` data class，`core/host/readingrefectory/ReadingrefectoryModel.kt:14`，文件 70 行 —— 膳堂规格（不可变，外部只读）。 @property seatCount 座数，钳到 [4, 60]（判据①）。 @property tabl
- `RefectoryState` data class，`core/host/readingrefectory/ReadingrefectoryModel.kt:26`，文件 70 行 —— 膳堂状态快照（不可变，外部只读）。 @property spec 当前膳堂规格；未设座数前座数取下限、翻台次数取下限（判据⑥ Empty 口
- `ReadingrefectoryEvent` sealed interface，`core/host/readingrefectory/ReadingrefectoryModel.kt:33`，文件 70 行 —— 事件封闭集合：膳堂发动作，座数  翻台规则收口在 [ReadingrefectoryHost]。 *
- `ReadingrefectoryMark` enum class，`core/host/readingrefectory/ReadingrefectoryModel.kt:46`，文件 70 行 —— 本包内收口标记：常规接受  越界钳制  翻台紧  同参幂等  空态拒入。 *
- `ReadingrefectoryStage` enum class，`core/host/readingrefectory/ReadingrefectoryModel.kt:64`，文件 70 行 —— 宿主四态：Ready  Degraded（有 clamped  pressed） Empty（未设座数） Failed。 *
- `ReadingrefectoryStats` data class，`core/host/readingrefectory/ReadingrefectoryStats.kt:12`，文件 36 行 —— 阅读膳堂统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapsho
