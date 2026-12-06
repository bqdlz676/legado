# core / host/shelfcartouche 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ShelfcartoucheHost` class，`core/host/shelfcartouche/ShelfcartoucheHost.kt:24`，文件 330 行 —— 卷花饰状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，外框宽  高  圈数钳制、 聚拢指数折算与挤压判定收口在本类，接线侧只
- `CartoucheSpec` data class，`core/host/shelfcartouche/ShelfcartoucheModel.kt:15`，文件 78 行 —— 卷花饰规格（不可变，外部只读）。 @property frameWidthMm 外框宽（毫米），钳到 [10, 300]（判据①）。 @pr
- `CartoucheState` data class，`core/host/shelfcartouche/ShelfcartoucheModel.kt:28`，文件 78 行 —— 卷花饰状态快照（不可变，外部只读）。 @property spec 当前卷花饰规格；未设外框宽时宽高恒 10、圈数恒 1（判据⑦ Empty
- `ShelfcartoucheEvent` sealed interface，`core/host/shelfcartouche/ShelfcartoucheModel.kt:35`，文件 78 行 —— 事件封闭集合：卷花饰发动作，宽  高  圈数规则收口在 [ShelfcartoucheHost]。 *
- `ShelfcartoucheMark` enum class，`core/host/shelfcartouche/ShelfcartoucheModel.kt:51`，文件 78 行 —— 本包内收口标记：常规接受  越界钳制  挤压  同参幂等  空态拒入  非有限输入进 Failed。 *
- `ShelfcartoucheStage` enum class，`core/host/shelfcartouche/ShelfcartoucheModel.kt:72`，文件 78 行 —— 宿主四态：Ready  Degraded（有 clamped  crushed） Empty（未设外框宽） Failed。 *
- `ShelfcartoucheStats` data class，`core/host/shelfcartouche/ShelfcartoucheStats.kt:12`，文件 36 行 —— 卷花饰统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapshot
