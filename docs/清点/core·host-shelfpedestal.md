# core / host/shelfpedestal 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ShelfpedestalHost` class，`core/host/shelfpedestal/ShelfpedestalHost.kt:24`，文件 244 行 —— 书架座状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，稳定性折算与 靠墙固定判定、钳制回落规则收口在本类，接线侧只能发事件不
- `PedestalSpec` data class，`core/host/shelfpedestal/ShelfpedestalModel.kt:15`，文件 75 行 —— 书架座规格（不可变，外部只读）。 @property baseHeightMm 基座高（毫米），钳到 [40,300]，越界计 clampe
- `PedestalState` data class，`core/host/shelfpedestal/ShelfpedestalModel.kt:27`，文件 75 行 —— 书架座状态快照（不可变，外部只读）。 @property spec 当前基座高与总重；未设基座时为 Empty（判据⑥）。 @propert
- `ShelfpedestalEvent` sealed interface，`core/host/shelfpedestal/ShelfpedestalModel.kt:34`，文件 75 行 —— 事件封闭集合：设基座高  设总重  复位；钳制、靠墙固定与幂等规则收口在 [ShelfpedestalHost]。 *
- `ShelfpedestalMark` enum class，`core/host/shelfpedestal/ShelfpedestalModel.kt:47`，文件 75 行 —— 本包内收口标记：常规接受  基座或总重钳制  靠墙固定触发  连续相同幂等  拒入  非法输入。 *
- `ShelfpedestalStage` enum class，`core/host/shelfpedestal/ShelfpedestalModel.kt:69`，文件 75 行 —— 宿主四态：Ready  Degraded（有 clamped  anchorWall） Empty（未设基座） Failed。 *
- `ShelfpedestalStats` data class，`core/host/shelfpedestal/ShelfpedestalStats.kt:13`，文件 39 行 —— 书架座统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapshot
