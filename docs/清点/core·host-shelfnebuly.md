# core / host/shelfnebuly 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ShelfnebulyHost` class，`core/host/shelfnebuly/ShelfnebulyHost.kt:17`，文件 249 行 —— 波浪饰状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，波峰  系数钳制、 起伏折算与断续判定收口在本类，接线侧只能发事件不能
- `NebulySpec` data class，`core/host/shelfnebuly/ShelfnebulyModel.kt:14`，文件 73 行 —— 波浪饰规格（不可变，外部只读）。 @property crestCount 波峰数，钳到 [2, 40]（判据①）。 @property a
- `NebulyState` data class，`core/host/shelfnebuly/ShelfnebulyModel.kt:26`，文件 73 行 —— 波浪饰状态快照（不可变，外部只读）。 @property spec 当前波浪饰规格；未设波峰时波峰恒 2、非对称恒 0（判据⑥ Empty 
- `ShelfnebulyEvent` sealed interface，`core/host/shelfnebuly/ShelfnebulyModel.kt:33`，文件 73 行 —— 事件封闭集合：波浪饰发动作，起伏规则收口在 [ShelfnebulyHost]。 *
- `ShelfnebulyMark` enum class，`core/host/shelfnebuly/ShelfnebulyModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  断续  同参幂等  空态拒入  非有限输入进 Failed。 *
- `ShelfnebulyStage` enum class，`core/host/shelfnebuly/ShelfnebulyModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  broken） Empty（未设波峰） Failed。 *
- `ShelfnebulyStats` data class，`core/host/shelfnebuly/ShelfnebulyStats.kt:12`，文件 36 行 —— 波浪饰统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapshot
