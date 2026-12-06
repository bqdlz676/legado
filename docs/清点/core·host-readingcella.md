# core / host/readingcella 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ReadingcellaHost` class，`core/host/readingcella/ReadingcellaHost.kt:17`，文件 247 行 —— 阅读内室状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，墙厚  神龛钳制、 专注隔离折算与回音判定收口在本类，接线侧只能发事
- `CellaSpec` data class，`core/host/readingcella/ReadingcellaModel.kt:14`，文件 73 行 —— 阅读内室规格（不可变，外部只读）。 @property wallThicknessMm 墙厚（毫米），钳到 [200, 2000]（判据①）
- `CellaState` data class，`core/host/readingcella/ReadingcellaModel.kt:26`，文件 73 行 —— 阅读内室状态快照（不可变，外部只读）。 @property spec 当前规格；未设墙厚时墙厚恒取下限、神龛恒 0（判据⑥ Empty 口径
- `ReadingcellaEvent` sealed interface，`core/host/readingcella/ReadingcellaModel.kt:33`，文件 73 行 —— 事件封闭集合：阅读内室发动作，墙厚  神龛规则收口在 [ReadingcellaHost]。 *
- `ReadingcellaMark` enum class，`core/host/readingcella/ReadingcellaModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  回音  同参幂等  空态拒入  预留非法收口。 *
- `ReadingcellaStage` enum class，`core/host/readingcella/ReadingcellaModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  echoing） Empty（未设墙厚） Failed。 *
- `ReadingcellaStats` data class，`core/host/readingcella/ReadingcellaStats.kt:12`，文件 36 行 —— 阅读内室统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapsho
