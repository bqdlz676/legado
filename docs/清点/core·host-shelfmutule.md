# core / host/shelfmutule 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ShelfmutuleHost` class，`core/host/shelfmutule/ShelfmutuleHost.kt:17`，文件 254 行 —— 书架托块状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，托块钳制、 悬挑承载折算与脱空判定收口在本类，接线侧只能发事件不能就
- `MutuleSpec` data class，`core/host/shelfmutule/ShelfmutuleModel.kt:14`，文件 73 行 —— 托块规格（不可变，外部只读）。 @property blockCount 托块数，钳到 [1, 20]（判据①）。 @property in
- `MutuleState` data class，`core/host/shelfmutule/ShelfmutuleModel.kt:26`，文件 73 行 —— 托块状态快照（不可变，外部只读）。 @property spec 当前规格；未设托块时数恒 0、嵌墙深 0（判据⑥ Empty 口径）。 @
- `ShelfmutuleEvent` sealed interface，`core/host/shelfmutule/ShelfmutuleModel.kt:33`，文件 73 行 —— 事件封闭集合：书架托块发动作，悬挑规则收口在 [ShelfmutuleHost]。 *
- `ShelfmutuleMark` enum class，`core/host/shelfmutule/ShelfmutuleModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  脱空  同参幂等  空态拒入  非有限输入进 Failed。 *
- `ShelfmutuleStage` enum class，`core/host/shelfmutule/ShelfmutuleModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  hollow） Empty（未设托块） Failed。 *
- `ShelfmutuleStats` data class，`core/host/shelfmutule/ShelfmutuleStats.kt:12`，文件 36 行 —— 书架托块统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapsho
