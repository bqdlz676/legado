# core / host/shelfnebule 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ShelfnebuleHost` class，`core/host/shelfnebule/ShelfnebuleHost.kt:23`，文件 256 行 —— 波形线状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，波齿  波深钳制、 起伏折算与呆板判定收口在本类，接线侧只能发事件不能
- `NebuleSpec` data class，`core/host/shelfnebule/ShelfnebuleModel.kt:14`，文件 73 行 —— 波形线规格（不可变，外部只读）。 @property toothCount 波齿数，钳到 [6, 60]（判据①）。 @property w
- `NebuleState` data class，`core/host/shelfnebule/ShelfnebuleModel.kt:26`，文件 73 行 —— 波形线状态快照（不可变，外部只读）。 @property spec 当前波形线规格；未设波齿时波齿恒 6、波深恒 0（判据⑥ Empty 口
- `ShelfnebuleEvent` sealed interface，`core/host/shelfnebule/ShelfnebuleModel.kt:33`，文件 73 行 —— 事件封闭集合：波形线发动作，波线规则收口在 [ShelfnebuleHost]。 *
- `ShelfnebuleMark` enum class，`core/host/shelfnebule/ShelfnebuleModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  呆板  同参幂等  空态拒入  非有限输入进 Failed。 *
- `ShelfnebuleStage` enum class，`core/host/shelfnebule/ShelfnebuleModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  dull） Empty（未设波齿） Failed。 *
- `ShelfnebuleStats` data class，`core/host/shelfnebule/ShelfnebuleStats.kt:12`，文件 36 行 —— 波形线统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapshot
