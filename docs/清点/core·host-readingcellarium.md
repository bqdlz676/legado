# core / host/readingcellarium 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ReadingcellariumHost` class，`core/host/readingcellarium/ReadingcellariumHost.kt:18`，文件 253 行 —— 阅读酒窖藏书状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，架数钳制、 陈年安定感折算与霉湿判定收口在本类，接线侧只能发事件
- `CellariumSpec` data class，`core/host/readingcellarium/ReadingcellariumModel.kt:14`，文件 73 行 —— 酒窖规格（不可变，外部只读）。 @property rackCount 藏书架数，钳到 [2, 60]（判据①）。 @property ce
- `CellariumState` data class，`core/host/readingcellarium/ReadingcellariumModel.kt:26`，文件 73 行 —— 酒窖状态快照（不可变，外部只读）。 @property spec 当前酒窖规格；未设架数时架数恒 0、窖温 0（判据⑥ Empty 口径）。
- `ReadingcellariumEvent` sealed interface，`core/host/readingcellarium/ReadingcellariumModel.kt:33`，文件 73 行 —— 事件封闭集合：酒窖藏书发动作，窖藏规则收口在 [ReadingcellariumHost]。 *
- `ReadingcellariumMark` enum class，`core/host/readingcellarium/ReadingcellariumModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  霉湿  同参幂等  空态拒入  非有限输入进 Failed。 *
- `ReadingcellariumStage` enum class，`core/host/readingcellarium/ReadingcellariumModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  musty） Empty（未设架数） Failed。 *
- `ReadingcellariumStats` data class，`core/host/readingcellarium/ReadingcellariumStats.kt:12`，文件 36 行 —— 阅读酒窖藏书统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snaps
