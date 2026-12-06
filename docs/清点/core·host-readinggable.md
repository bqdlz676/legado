# core / host/readinggable 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ReadinggableHost` class，`core/host/readinggable/ReadinggableHost.kt:22`，文件 243 行 —— 阅读山墙状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，山墙高与坐高钳制、 余量折算与碰头判定收口在本类，接线侧只能发事件不
- `GableSpec` data class，`core/host/readinggable/ReadinggableModel.kt:14`，文件 73 行 —— 山墙规格（不可变，外部只读）。 @property gableHeightDp 山墙高（dp），钳到 [200, 600]（判据①）。 @p
- `GableState` data class，`core/host/readinggable/ReadinggableModel.kt:26`，文件 73 行 —— 山墙状态快照（不可变，外部只读）。 @property spec 当前山墙规格；未设山墙时山墙高 0、坐高 0（判据⑥ Empty 口径）。
- `ReadinggableEvent` sealed interface，`core/host/readinggable/ReadinggableModel.kt:33`，文件 73 行 —— 事件封闭集合：读书位侧发动作，余量规则收口在 [ReadinggableHost]。 *
- `ReadinggableMark` enum class，`core/host/readinggable/ReadinggableModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  碰头  同参幂等  空态拒入  非有限输入进 Failed。 *
- `ReadinggableStage` enum class，`core/host/readinggable/ReadinggableModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  bump） Empty（未设山墙） Failed。 *
- `ReadinggableStats` data class，`core/host/readinggable/ReadinggableStats.kt:12`，文件 36 行 —— 阅读山墙统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapsho
