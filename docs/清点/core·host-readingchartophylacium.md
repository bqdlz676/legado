# core / host/readingchartophylacium 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ReadingchartophylaciumHost` class，`core/host/readingchartophylacium/ReadingchartophylaciumHost.kt:21`，文件 249 行 —— 文书库状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，卷盒钳制、 查检效率折算与遗漏判定收口在本类，接线侧只能发事件不能就地
- `ChartophylaciumSpec` data class，`core/host/readingchartophylacium/ReadingchartophylaciumModel.kt:15`，文件 74 行 —— 文书库规格（不可变，外部只读）。 @property capsae 卷盒数，钳到 [1, 240]（判据①）。 @property cata
- `ChartophylaciumState` data class，`core/host/readingchartophylacium/ReadingchartophylaciumModel.kt:27`，文件 74 行 —— 文书库状态快照（不可变，外部只读）。 @property spec 当前规格；未设卷盒时卷盒恒取下限、深度恒取下限（判据⑥ Empty 口径
- `ReadingchartophylaciumEvent` sealed interface，`core/host/readingchartophylacium/ReadingchartophylaciumModel.kt:34`，文件 74 行 —— 事件封闭集合：文书库发动作，卷盒  深度规则收口在 [ReadingchartophylaciumHost]。 *
- `ReadingchartophylaciumMark` enum class，`core/host/readingchartophylacium/ReadingchartophylaciumModel.kt:47`，文件 74 行 —— 本包内收口标记：常规接受  越界钳制  遗漏  同参幂等  空态拒入  异常输入进 Failed。 *
- `ReadingchartophylaciumStage` enum class，`core/host/readingchartophylacium/ReadingchartophylaciumModel.kt:68`，文件 74 行 —— 宿主四态：Ready  Degraded（有 clamped  missing） Empty（未设卷盒） Failed。 *
- `ReadingchartophylaciumStats` data class，`core/host/readingchartophylacium/ReadingchartophylaciumStats.kt:12`，文件 36 行 —— 文书库统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapshot
