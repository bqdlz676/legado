# core / host/shelfquoin 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ShelfquoinHost` class，`core/host/shelfquoin/ShelfquoinHost.kt:23`，文件 259 行 —— 书架隅石状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，石数  咬合度钳制、 稳固度折算与松动判定收口在本类，接线侧只能发事
- `QuoinSpec` data class，`core/host/shelfquoin/ShelfquoinModel.kt:14`，文件 73 行 —— 隅石规格（不可变，外部只读）。 @property quoinCount 隅石数，钳到 [1, 24]（判据①）。 @property in
- `QuoinState` data class，`core/host/shelfquoin/ShelfquoinModel.kt:26`，文件 73 行 —— 隅石状态快照（不可变，外部只读）。 @property spec 当前隅石规格；未设石数时石数恒 1、咬合度恒 0（判据⑥ Empty 口径
- `ShelfquoinEvent` sealed interface，`core/host/shelfquoin/ShelfquoinModel.kt:33`，文件 73 行 —— 事件封闭集合：书架隅石发动作，石数  咬合度规则收口在 [ShelfquoinHost]。 *
- `ShelfquoinMark` enum class，`core/host/shelfquoin/ShelfquoinModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  松动  同参幂等  空态拒入  非有限输入进 Failed。 *
- `ShelfquoinStage` enum class，`core/host/shelfquoin/ShelfquoinModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  loose） Empty（未设石数） Failed。 *
- `ShelfquoinStats` data class，`core/host/shelfquoin/ShelfquoinStats.kt:12`，文件 36 行 —— 书架隅石统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapsho
