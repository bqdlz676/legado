# core / host/readingcollegium 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 5 个。

- `ReadingcollegiumHost` class，`core/host/readingcollegium/ReadingcollegiumHost.kt:20`，文件 248 行 ⚠同名2处 —— 阅读学人共读厅状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，座圈钳制、 讨论热度折算与喧闹判定收口在本类，接线侧只能发事件
- `CollegiumSpec` data class，`core/host/readingcollegium/ReadingcollegiumModel.kt:14`，文件 73 行 ⚠同名2处 —— 共读厅规格（不可变，外部只读）。 @property seatRingCount 座圈数，钳到 [1, 12]（判据①）。 @propert
- `CollegiumState` data class，`core/host/readingcollegium/ReadingcollegiumModel.kt:26`，文件 73 行 ⚠同名2处 —— 共读厅状态快照（不可变，外部只读）。 @property spec 当前共读厅规格；未设座圈时座圈恒 0、册数 0（判据⑥ Empty 口径
- `ReadingcollegiumEvent` sealed interface，`core/host/readingcollegium/ReadingcollegiumModel.kt:33`，文件 73 行 ⚠同名2处 —— 事件封闭集合：阅读学人共读厅发动作，共读厅规则收口在 [ReadingcollegiumHost]。 *
- `ReadingcollegiumMark` enum class，`core/host/readingcollegium/ReadingcollegiumModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  喧闹  同参幂等  空态拒入  终态保留位。 *
- `ReadingcollegiumStage` enum class，`core/host/readingcollegium/ReadingcollegiumModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  noisy） Empty（未设座圈） Failed（保留终态）。 *
- `ReadingcollegiumStats` data class，`core/host/readingcollegium/ReadingcollegiumStats.kt:12`，文件 36 行 ⚠同名2处 —— 阅读学人共读厅统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snap
