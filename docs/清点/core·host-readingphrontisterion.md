# core / host/readingphrontisterion 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ReadingphrontisterionHost` class，`core/host/readingphrontisterion/ReadingphrontisterionHost.kt:23`，文件 260 行 —— 思辨室状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，坐席  时段钳制、 专注深度折算与昏沉判定收口在本类，接线侧只能发事件
- `PhrontisterionSpec` data class，`core/host/readingphrontisterion/ReadingphrontisterionModel.kt:14`，文件 73 行 —— 思辨室规格（不可变，外部只读）。 @property seats 坐席数，钳到 [1, 40]（判据①）。 @property quietH
- `PhrontisterionState` data class，`core/host/readingphrontisterion/ReadingphrontisterionModel.kt:26`，文件 73 行 —— 思辨室状态快照（不可变，外部只读）。 @property spec 当前规格；未设坐席时数恒 1、时段恒 0（判据⑥ Empty 口径）。 
- `ReadingphrontisterionEvent` sealed interface，`core/host/readingphrontisterion/ReadingphrontisterionModel.kt:33`，文件 73 行 —— 事件封闭集合：思辨室发动作，专注规则收口在 [ReadingphrontisterionHost]。 *
- `ReadingphrontisterionMark` enum class，`core/host/readingphrontisterion/ReadingphrontisterionModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  昏沉  同参幂等  空态拒入  非有限输入进 Failed（预留）。 *
- `ReadingphrontisterionStage` enum class，`core/host/readingphrontisterion/ReadingphrontisterionModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  drowsy） Empty（未设坐席） Failed。 *
- `ReadingphrontisterionStats` data class，`core/host/readingphrontisterion/ReadingphrontisterionStats.kt:12`，文件 36 行 —— 思辨室统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapshot
