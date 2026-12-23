# core / host/shelfguttae 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ShelfguttaeHost` class，`core/host/shelfguttae/ShelfguttaeHost.kt:23`，文件 264 行 —— 檐底滴水状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，水滴数  垂距钳制、 落水秩序折算与溅散判定收口在本类，接线侧只能发
- `GuttaeSpec` data class，`core/host/shelfguttae/ShelfguttaeModel.kt:14`，文件 73 行 —— 滴水规格（不可变，外部只读）。 @property dropCount 水滴数，钳到 [1, 36]（判据①）。 @property dro
- `GuttaeState` data class，`core/host/shelfguttae/ShelfguttaeModel.kt:26`，文件 73 行 —— 滴水状态快照（不可变，外部只读）。 @property spec 当前滴水规格；未设水滴数时水滴数恒 1、垂距恒 1mm（判据⑥ Empty
- `ShelfguttaeEvent` sealed interface，`core/host/shelfguttae/ShelfguttaeModel.kt:33`，文件 73 行 —— 事件封闭集合：檐口侧发动作，落水规则收口在 [ShelfguttaeHost]。 *
- `ShelfguttaeMark` enum class，`core/host/shelfguttae/ShelfguttaeModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  溅散  同参幂等  空态拒入  非有限输入进 Failed。 *
- `ShelfguttaeStage` enum class，`core/host/shelfguttae/ShelfguttaeModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  splashing） Empty（未设水滴数） Failed。 *
- `ShelfguttaeStats` data class，`core/host/shelfguttae/ShelfguttaeStats.kt:12`，文件 36 行 —— 檐底滴水统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapsho
