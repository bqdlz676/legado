# core / host/readingambulacrum 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ReadingambulacrumHost` class，`core/host/readingambulacrum/ReadingambulacrumHost.kt:24`，文件 247 行 —— 廊段通行状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，廊段数  转角节点 钳制、回廊流畅度折算与淤塞判定收口在本类，接线侧
- `AmbulacrumSpec` data class，`core/host/readingambulacrum/ReadingambulacrumModel.kt:15`，文件 74 行 —— 廊段规格（不可变，外部只读）。 @property bays 廊段数，钳到 [1, 80]（判据①）。 @property turnNode
- `AmbulacrumState` data class，`core/host/readingambulacrum/ReadingambulacrumModel.kt:27`，文件 74 行 —— 廊段状态快照（不可变，外部只读）。 @property spec 当前廊段规格；未设廊段时廊段数恒 1、转角数恒 0（判据⑥ Empty 口
- `ReadingambulacrumEvent` sealed interface，`core/host/readingambulacrum/ReadingambulacrumModel.kt:34`，文件 74 行 —— 事件封闭集合：廊段发起动作，折算规则收口在 [ReadingambulacrumHost]。 *
- `ReadingambulacrumMark` enum class，`core/host/readingambulacrum/ReadingambulacrumModel.kt:47`，文件 74 行 —— 本包内收口标记：常规接受  越界钳制  淤塞  同参幂等  空态拒入  非有限输入进 Failed。 *
- `ReadingambulacrumStage` enum class，`core/host/readingambulacrum/ReadingambulacrumModel.kt:68`，文件 74 行 —— 宿主四态：Ready  Degraded（有 clamped  congested） Empty（未设廊段） Failed。 *
- `ReadingambulacrumStats` data class，`core/host/readingambulacrum/ReadingambulacrumStats.kt:12`，文件 36 行 —— 廊段通行统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapsho
