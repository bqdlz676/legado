# core / host/shelfgutta 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ShelfguttaHost` class，`core/host/shelfgutta/ShelfguttaHost.kt:23`，文件 262 行 —— 檐口滴水状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，间距  槽深钳制、 排水效率折算与溢出判定收口在本类，接线侧只能发事
- `GuttaSpec` data class，`core/host/shelfgutta/ShelfguttaModel.kt:14`，文件 73 行 —— 滴水规格（不可变，外部只读）。 @property dropSpacingMm 滴水间距（毫米），钳到 [4, 80]（判据①）。 @pro
- `GuttaState` data class，`core/host/shelfgutta/ShelfguttaModel.kt:26`，文件 73 行 —— 滴水状态快照（不可变，外部只读）。 @property spec 当前滴水规格；未设间距时间距恒 4mm、槽深恒 2mm（判据⑥ Empty
- `ShelfguttaEvent` sealed interface，`core/host/shelfgutta/ShelfguttaModel.kt:33`，文件 73 行 —— 事件封闭集合：檐口侧发动作，间距  槽深规则收口在 [ShelfguttaHost]。 *
- `ShelfguttaMark` enum class，`core/host/shelfgutta/ShelfguttaModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  溢出  同参幂等  空态拒入  非有限输入进 Failed。 *
- `ShelfguttaStage` enum class，`core/host/shelfgutta/ShelfguttaModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  overflowing） Empty（未设间距） Failed。 *
- `ShelfguttaStats` data class，`core/host/shelfgutta/ShelfguttaStats.kt:12`，文件 36 行 —— 檐口滴水统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapsho
