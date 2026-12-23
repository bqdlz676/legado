# core / host/readingscriptorium 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ReadingscriptoriumHost` class，`core/host/readingscriptorium/ReadingscriptoriumHost.kt:23`，文件 257 行 —— 缮写室状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，抄手数  案台长钳制、 产能折算与拥挤判定收口在本类，接线侧只能发事件
- `ScriptoriumSpec` data class，`core/host/readingscriptorium/ReadingscriptoriumModel.kt:14`，文件 73 行 —— 缮写室规格（不可变，外部只读）。 @property scribeCount 抄手数，钳到 [1, 24]（判据①）。 @property 
- `ScriptoriumState` data class，`core/host/readingscriptorium/ReadingscriptoriumModel.kt:26`，文件 73 行 —— 缮写室状态快照（不可变，外部只读）。 @property spec 当前缮写室规格；未设抄手时抄手数恒下限 1、案台长恒下限 600（判据⑥
- `ReadingscriptoriumEvent` sealed interface，`core/host/readingscriptorium/ReadingscriptoriumModel.kt:33`，文件 73 行 —— 事件封闭集合：缮写室发动作，抄手数  案台长规则收口在 [ReadingscriptoriumHost]。 *
- `ReadingscriptoriumMark` enum class，`core/host/readingscriptorium/ReadingscriptoriumModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  拥挤  同参幂等  空态拒入  非有限输入进 Failed。 *
- `ReadingscriptoriumStage` enum class，`core/host/readingscriptorium/ReadingscriptoriumModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  crowded） Empty（未设抄手） Failed。 *
- `ReadingscriptoriumStats` data class，`core/host/readingscriptorium/ReadingscriptoriumStats.kt:12`，文件 36 行 —— 缮写室统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapshot
