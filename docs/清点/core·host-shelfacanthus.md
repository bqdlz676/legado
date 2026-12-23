# core / host/shelfacanthus 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ShelfacanthusHost` class，`core/host/shelfacanthus/ShelfacanthusHost.kt:23`，文件 255 行 —— 茛苕叶状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，叶裂  卷曲钳制、 繁密折算与板滞判定收口在本类，接线侧只能发事件不能
- `AcanthusSpec` data class，`core/host/shelfacanthus/ShelfacanthusModel.kt:14`，文件 73 行 —— 茛苕叶规格（不可变，外部只读）。 @property lobeCount 叶裂数，钳到 [3, 18]（判据①）。 @property cu
- `AcanthusState` data class，`core/host/shelfacanthus/ShelfacanthusModel.kt:26`，文件 73 行 —— 茛苕叶状态快照（不可变，外部只读）。 @property spec 当前茛苕叶规格；未设叶裂时叶裂恒 3、卷曲恒 0（判据⑥ Empty 口
- `ShelfacanthusEvent` sealed interface，`core/host/shelfacanthus/ShelfacanthusModel.kt:33`，文件 73 行 —— 事件封闭集合：雕饰发动作，繁密与板滞规则收口在 [ShelfacanthusHost]。 *
- `ShelfacanthusMark` enum class，`core/host/shelfacanthus/ShelfacanthusModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  板滞  同参幂等  空态拒入  非有限输入进 Failed。 *
- `ShelfacanthusStage` enum class，`core/host/shelfacanthus/ShelfacanthusModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  stiff） Empty（未设叶裂） Failed。 *
- `ShelfacanthusStats` data class，`core/host/shelfacanthus/ShelfacanthusStats.kt:12`，文件 36 行 —— 茛苕叶统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapshot
