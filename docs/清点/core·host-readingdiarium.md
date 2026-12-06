# core / host/readingdiarium 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ReadingdiariumHost` class，`core/host/readingdiarium/ReadingdiariumHost.kt:17`，文件 242 行 —— 日志房状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，册数钳制、 检索脉络折算与断档判定收口在本类，接线侧只能发事件不能就地
- `DiariumSpec` data class，`core/host/readingdiarium/ReadingdiariumModel.kt:14`，文件 73 行 —— 日志房规格（不可变，外部只读）。 @property journalCount 日志册数，钳到 [1, 200]（判据①）。 @proper
- `DiariumState` data class，`core/host/readingdiarium/ReadingdiariumModel.kt:26`，文件 73 行 —— 日志房状态快照（不可变，外部只读）。 @property spec 当前日志房规格；未设册数时两值恒 0（判据⑥ Empty 口径）。 @p
- `ReadingdiariumEvent` sealed interface，`core/host/readingdiarium/ReadingdiariumModel.kt:33`，文件 73 行 —— 事件封闭集合：日志房发动作，脉络规则收口在 [ReadingdiariumHost]。 *
- `ReadingdiariumMark` enum class，`core/host/readingdiarium/ReadingdiariumModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  断档  同参幂等  空态拒入  非有限输入进 Failed。 *
- `ReadingdiariumStage` enum class，`core/host/readingdiarium/ReadingdiariumModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  gapped） Empty（未设册数） Failed。 *
- `ReadingdiariumStats` data class，`core/host/readingdiarium/ReadingdiariumStats.kt:12`，文件 36 行 —— 日志房统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapshot
