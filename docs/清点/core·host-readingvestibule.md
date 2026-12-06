# core / host/readingvestibule 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ReadingvestibuleHost` class，`core/host/readingvestibule/ReadingvestibuleHost.kt:24`，文件 256 行 —— 阅读门厅状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，进深与换气次数钳制、 过渡舒适折算与闷滞判定收口在本类，接线侧只能发
- `VestibuleSpec` data class，`core/host/readingvestibule/ReadingvestibuleModel.kt:14`，文件 73 行 —— 门厅规格（不可变，外部只读）。 @property depthDp 门厅进深（dp），钳到 [300, 1500]（判据①）。 @prope
- `VestibuleState` data class，`core/host/readingvestibule/ReadingvestibuleModel.kt:26`，文件 73 行 —— 门厅状态快照（不可变，外部只读）。 @property spec 当前门厅规格；未设进深时进深 300、换气 0（判据⑥ Empty 口径）
- `ReadingvestibuleEvent` sealed interface，`core/host/readingvestibule/ReadingvestibuleModel.kt:33`，文件 73 行 —— 事件封闭集合：门厅侧发动作，过渡规则收口在 [ReadingvestibuleHost]。 *
- `ReadingvestibuleMark` enum class，`core/host/readingvestibule/ReadingvestibuleModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  闷滞  同参幂等  空态拒入  非有限输入进 Failed。 *
- `ReadingvestibuleStage` enum class，`core/host/readingvestibule/ReadingvestibuleModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  stagnant） Empty（未设进深） Failed。 *
- `ReadingvestibuleStats` data class，`core/host/readingvestibule/ReadingvestibuleStats.kt:12`，文件 36 行 —— 阅读门厅统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapsho
