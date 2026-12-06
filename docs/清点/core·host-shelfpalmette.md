# core / host/shelfpalmette 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ShelfpalmetteHost` class，`core/host/shelfpalmette/ShelfpalmetteHost.kt:17`，文件 244 行 —— 书架棕叶饰状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，叶瓣数与展开角 钳制、放射层次折算与折瓣判定收口在本类，接线侧只能
- `PalmetteSpec` data class，`core/host/shelfpalmette/ShelfpalmetteModel.kt:14`，文件 73 行 —— 棕叶饰规格（不可变，外部只读）。 @property leafCount 叶瓣数，钳到 [3, 15]（判据①）。 @property sp
- `PalmetteState` data class，`core/host/shelfpalmette/ShelfpalmetteModel.kt:26`，文件 73 行 —— 棕叶饰状态快照（不可变，外部只读）。 @property spec 当前棕叶饰规格；未设叶瓣数时叶瓣取下限 3、展开角取下限 30（判据⑥ 
- `ShelfpalmetteEvent` sealed interface，`core/host/shelfpalmette/ShelfpalmetteModel.kt:33`，文件 73 行 —— 事件封闭集合：棕叶饰发动作，放射层次规则收口在 [ShelfpalmetteHost]。 *
- `ShelfpalmetteMark` enum class，`core/host/shelfpalmette/ShelfpalmetteModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  折瓣  同参幂等  空态拒入  非有限输入进 Failed。 *
- `ShelfpalmetteStage` enum class，`core/host/shelfpalmette/ShelfpalmetteModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  folded） Empty（未设叶瓣） Failed。 *
- `ShelfpalmetteStats` data class，`core/host/shelfpalmette/ShelfpalmetteStats.kt:12`，文件 36 行 —— 棕叶饰统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapshot
