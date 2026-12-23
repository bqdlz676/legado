# core / host/readingarmarium 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ReadingarmariumHost` class，`core/host/readingarmarium/ReadingarmariumHost.kt:21`，文件 246 行 —— 阅读藏书橱状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，格层与卷册 钳制、检索可达折算与受潮判定收口在本类，接线侧只能发事
- `ArmariumSpec` data class，`core/host/readingarmarium/ReadingarmariumModel.kt:15`，文件 74 行 —— 藏书橱规格（不可变，外部只读）。 @property shelfCount 格层数，钳到 [1, 8]（判据①）。 @property vo
- `ArmariumState` data class，`core/host/readingarmarium/ReadingarmariumModel.kt:27`，文件 74 行 —— 藏书橱状态快照（不可变，外部只读）。 @property spec 当前藏书橱规格；未设格层时限取下限、卷册数取下限（判据⑥ Empty）。
- `ReadingarmariumEvent` sealed interface，`core/host/readingarmarium/ReadingarmariumModel.kt:34`，文件 74 行 —— 事件封闭集合：排版侧发动作，藏书橱规则收口在 [ReadingarmariumHost]。 *
- `ReadingarmariumMark` enum class，`core/host/readingarmarium/ReadingarmariumModel.kt:47`，文件 74 行 —— 本包内收口标记：常规接受  越界钳制  受潮  同参幂等  拒入  非有限输入进 Failed。 *
- `ReadingarmariumStage` enum class，`core/host/readingarmarium/ReadingarmariumModel.kt:68`，文件 74 行 —— 宿主四态：Ready  Degraded（有 clamped  damp） Empty（未设格层） Failed。 *
- `ReadingarmariumStats` data class，`core/host/readingarmarium/ReadingarmariumStats.kt:13`，文件 39 行 —— 藏书橱统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapshot
