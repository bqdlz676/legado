# core / host/shelfbeading 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ShelfbeadingHost` class，`core/host/shelfbeading/ShelfbeadingHost.kt:17`，文件 253 行 —— 书架串珠线脚状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，珠径钳制、 匀珠节奏折算与断线判定收口在本类，接线侧只能发事件不
- `BeadingSpec` data class，`core/host/shelfbeading/ShelfbeadingModel.kt:14`，文件 73 行 —— 串珠规格（不可变，外部只读）。 @property beadDiameterMm 珠径（mm），钳到 [2, 20]（判据①）。 @prop
- `BeadingState` data class，`core/host/shelfbeading/ShelfbeadingModel.kt:26`，文件 73 行 —— 串珠状态快照（不可变，外部只读）。 @property spec 当前串珠规格；未设珠径时珠径恒 0、珠距 0（判据⑥ Empty 口径）。
- `ShelfbeadingEvent` sealed interface，`core/host/shelfbeading/ShelfbeadingModel.kt:33`，文件 73 行 —— 事件封闭集合：书架串珠发动作，串珠规则收口在 [ShelfbeadingHost]。 *
- `ShelfbeadingMark` enum class，`core/host/shelfbeading/ShelfbeadingModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  断线  同参幂等  空态拒入  非有限输入进 Failed。 *
- `ShelfbeadingStage` enum class，`core/host/shelfbeading/ShelfbeadingModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  broken） Empty（未设珠径） Failed。 *
- `ShelfbeadingStats` data class，`core/host/shelfbeading/ShelfbeadingStats.kt:12`，文件 36 行 —— 书架串珠统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapsho
