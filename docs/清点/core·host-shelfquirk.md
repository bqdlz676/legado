# core / host/shelfquirk 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ShelfquirkHost` class，`core/host/shelfquirk/ShelfquirkHost.kt:23`，文件 269 行 —— 书架折角状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，半径  角度钳制、 柔化折算与崩角判定收口在本类，接线侧只能发事件不
- `QuirkSpec` data class，`core/host/shelfquirk/ShelfquirkModel.kt:14`，文件 73 行 —— 折角规格（不可变，外部只读）。 @property filletRadiusMm 折角半径（毫米），钳到 [0, 25]（判据①）。 @pr
- `QuirkState` data class，`core/host/shelfquirk/ShelfquirkModel.kt:26`，文件 73 行 —— 折角状态快照（不可变，外部只读）。 @property spec 当前折角规格；未设折角时半径恒 0、角度恒 90（判据⑥ Empty 口径
- `ShelfquirkEvent` sealed interface，`core/host/shelfquirk/ShelfquirkModel.kt:33`，文件 73 行 —— 事件封闭集合：书架折角发动作，半径  角度规则收口在 [ShelfquirkHost]。 *
- `ShelfquirkMark` enum class，`core/host/shelfquirk/ShelfquirkModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  崩角  同参幂等  空态拒入  非有限输入进 Failed。 *
- `ShelfquirkStage` enum class，`core/host/shelfquirk/ShelfquirkModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  chipped） Empty（未设折角） Failed。 *
- `ShelfquirkStats` data class，`core/host/shelfquirk/ShelfquirkStats.kt:12`，文件 36 行 —— 书架折角统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapsho
