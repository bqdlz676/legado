# core / host/readingmisericord 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ReadingmisericordHost` class，`core/host/readingmisericord/ReadingmisericordHost.kt:23`，文件 257 行 —— 怜座状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，座宽  倚靠角钳制、 耐受折算与麻木判定收口在本类，接线侧只能发事件不能
- `MisericordSpec` data class，`core/host/readingmisericord/ReadingmisericordModel.kt:14`，文件 73 行 —— 怜座规格（不可变，外部只读）。 @property seatWidthMm 翻座宽度（毫米），钳到 [120, 520]（判据①）。 @pr
- `MisericordState` data class，`core/host/readingmisericord/ReadingmisericordModel.kt:26`，文件 73 行 —— 怜座状态快照（不可变，外部只读）。 @property spec 当前怜座规格；未设座宽时座宽恒 120、倚靠角恒 0（判据⑥ Empty 
- `ReadingmisericordEvent` sealed interface，`core/host/readingmisericord/ReadingmisericordModel.kt:33`，文件 73 行 —— 事件封闭集合：怜座发动作，座宽  倚靠角规则收口在 [ReadingmisericordHost]。 *
- `ReadingmisericordMark` enum class，`core/host/readingmisericord/ReadingmisericordModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  麻木  同参幂等  空态拒入  非有限输入进 Failed。 *
- `ReadingmisericordStage` enum class，`core/host/readingmisericord/ReadingmisericordModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  numbed） Empty（未设座宽） Failed。 *
- `ReadingmisericordStats` data class，`core/host/readingmisericord/ReadingmisericordStats.kt:13`，文件 39 行 —— 怜座统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapshot]
