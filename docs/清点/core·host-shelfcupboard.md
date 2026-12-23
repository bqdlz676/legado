# core / host/shelfcupboard 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ShelfcupboardHost` class，`core/host/shelfcupboard/ShelfcupboardHost.kt:22`，文件 242 行 —— 书架柜状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，柜宽钳制、 门扇折算与双开判定收口在本类，接线侧只能发事件不能就地改状
- `CupboardSpec` data class，`core/host/shelfcupboard/ShelfcupboardModel.kt:14`，文件 73 行 —— 书柜规格（不可变，外部只读）。 @property widthMm 柜宽（毫米），钳到 [300, 2400]（判据①）。 @propert
- `CupboardState` data class，`core/host/shelfcupboard/ShelfcupboardModel.kt:26`，文件 73 行 —— 书柜状态快照（不可变，外部只读）。 @property spec 当前书柜规格；未设柜宽时柜宽恒 0、层数 0（判据⑥ Empty 口径）。
- `ShelfcupboardEvent` sealed interface，`core/host/shelfcupboard/ShelfcupboardModel.kt:33`，文件 73 行 —— 事件封闭集合：书柜发动作，柜宽钳制、门扇与双开规则收口在 [ShelfcupboardHost]。 *
- `ShelfcupboardMark` enum class，`core/host/shelfcupboard/ShelfcupboardModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  双开  同参幂等  空态拒入  非有限输入进 Failed。 *
- `ShelfcupboardStage` enum class，`core/host/shelfcupboard/ShelfcupboardModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  doubleDoor） Empty（未设柜宽） Failed。 *
- `ShelfcupboardStats` data class，`core/host/shelfcupboard/ShelfcupboardStats.kt:12`，文件 36 行 —— 书架柜统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapshot
