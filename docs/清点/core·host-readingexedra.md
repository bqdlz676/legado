# core / host/readingexedra 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ReadingexedraHost` class，`core/host/readingexedra/ReadingexedraHost.kt:23`，文件 252 行 —— 阅读半圆座谈室状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，座位数  进深钳制、 私密度折算与串音判定收口在本类，接线侧只
- `ExedraSpec` data class，`core/host/readingexedra/ReadingexedraModel.kt:14`，文件 73 行 —— 座谈室规格（不可变，外部只读）。 @property seatCount 座位数，钳到 [2, 24]，越界计 clamped（判据①）。 
- `ExedraState` data class，`core/host/readingexedra/ReadingexedraModel.kt:26`，文件 73 行 —— 座谈室状态快照（不可变，外部只读）。 @property spec 当前座谈室规格；未设座位时座位恒下限、进深恒下限（判据⑥ Empty 口
- `ReadingexedraEvent` sealed interface，`core/host/readingexedra/ReadingexedraModel.kt:33`，文件 73 行 —— 事件封闭集合：座谈室发动作，座位数  进深钳制与串音判定规则收口在 [ReadingexedraHost]。 *
- `ReadingexedraMark` enum class，`core/host/readingexedra/ReadingexedraModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  座谈串音  同参幂等  空态或 Failed 拒入  非有限输入。 *
- `ReadingexedraStage` enum class，`core/host/readingexedra/ReadingexedraModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  crosstalk） Empty（未设座位） Failed。 *
- `ReadingexedraStats` data class，`core/host/readingexedra/ReadingexedraStats.kt:12`，文件 36 行 —— 阅读半圆座谈室统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snap
