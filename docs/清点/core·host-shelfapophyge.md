# core / host/shelfapophyge 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ShelfapophygeHost` class，`core/host/shelfapophyge/ShelfapophygeHost.kt:24`，文件 262 行 —— 柱脚起弧状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，半径  过渡比钳制、 落柱缓冲折算与断弧判定收口在本类，接线侧只能发
- `ApophygeSpec` data class，`core/host/shelfapophyge/ShelfapophygeModel.kt:15`，文件 74 行 —— 柱脚起弧规格（不可变，外部只读）。 @property radiusMm 起弧半径（毫米），钳到 [2, 50]（判据①）。 @proper
- `ApophygeState` data class，`core/host/shelfapophyge/ShelfapophygeModel.kt:27`，文件 74 行 —— 柱脚起弧状态快照（不可变，外部只读）。 @property spec 当前起弧规格；未设半径时半径恒 2、过渡比恒 0（判据⑥ Empty 
- `ShelfapophygeEvent` sealed interface，`core/host/shelfapophyge/ShelfapophygeModel.kt:34`，文件 74 行 —— 事件封闭集合：柱脚发起动作，起弧规则收口在 [ShelfapophygeHost]。 *
- `ShelfapophygeMark` enum class，`core/host/shelfapophyge/ShelfapophygeModel.kt:47`，文件 74 行 —— 本包内收口标记：常规接受  越界钳制  断弧  同参幂等  空态拒入  非有限输入进 Failed。 *
- `ShelfapophygeStage` enum class，`core/host/shelfapophyge/ShelfapophygeModel.kt:68`，文件 74 行 —— 宿主四态：Ready  Degraded（有 clamped  broken） Empty（未设半径） Failed。 *
- `ShelfapophygeStats` data class，`core/host/shelfapophyge/ShelfapophygeStats.kt:12`，文件 36 行 —— 柱脚起弧统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapsho
