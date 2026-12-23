# core / host/readingtablinum 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 2 个。

- `ReadingtablinumHost` class，`core/host/readingtablinum/ReadingtablinumHost.kt:26`，文件 257 行 —— 阅读档案书房状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，层数  卷轴数钳制、 可达性折算与拥挤判定收口在本类，接线侧只能
- `TablinumSpec` data class，`core/host/readingtablinum/ReadingtablinumModel.kt:14`，文件 73 行 ⚠同名2处 —— 书房规格（不可变，外部只读）。 @property shelfTiers 架阁层数，钳到 [1, 6]（判据①）。 @property sc
- `TablinumState` data class，`core/host/readingtablinum/ReadingtablinumModel.kt:26`，文件 73 行 ⚠同名2处 —— 书房状态快照（不可变，外部只读）。 @property spec 当前书房规格；未设层数时层数恒 1、卷轴数恒 10（判据⑥ Empty 口
- `ReadingtablinumEvent` sealed interface，`core/host/readingtablinum/ReadingtablinumModel.kt:33`，文件 73 行 —— 事件封闭集合：书房侧发动作，层数  卷轴数规则收口在 [ReadingtablinumHost]。 *
- `ReadingtablinumMark` enum class，`core/host/readingtablinum/ReadingtablinumModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  拥挤  同参幂等  空态拒入  非有限输入进 Failed。 *
- `ReadingtablinumStage` enum class，`core/host/readingtablinum/ReadingtablinumModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  crowded） Empty（未设层数） Failed。 *
- `ReadingtablinumStats` data class，`core/host/readingtablinum/ReadingtablinumStats.kt:12`，文件 36 行 —— 阅读档案书房统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snaps
