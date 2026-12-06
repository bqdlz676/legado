# core / host/shelfrosette 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ShelfrosetteHost` class，`core/host/shelfrosette/ShelfrosetteHost.kt:23`，文件 255 行 —— 圆花饰状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，花瓣  凸起钳制、 饱满折算与失圆判定收口在本类，接线侧只能发事件不能
- `RosetteSpec` data class，`core/host/shelfrosette/ShelfrosetteModel.kt:14`，文件 73 行 —— 圆花饰规格（不可变，外部只读）。 @property petalCount 花瓣数，钳到 [4, 24]（判据①）。 @property b
- `RosetteState` data class，`core/host/shelfrosette/ShelfrosetteModel.kt:26`，文件 73 行 —— 圆花饰状态快照（不可变，外部只读）。 @property spec 当前圆花饰规格；未设花瓣时花瓣恒 4、凸起恒 0（判据⑥ Empty 口
- `ShelfrosetteEvent` sealed interface，`core/host/shelfrosette/ShelfrosetteModel.kt:33`，文件 73 行 —— 事件封闭集合：圆花饰发动作，花饰规则收口在 [ShelfrosetteHost]。 *
- `ShelfrosetteMark` enum class，`core/host/shelfrosette/ShelfrosetteModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  失圆  同参幂等  空态拒入  非有限输入进 Failed。 *
- `ShelfrosetteStage` enum class，`core/host/shelfrosette/ShelfrosetteModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  offRound） Empty（未设花瓣） Failed。 *
- `ShelfrosetteStats` data class，`core/host/shelfrosette/ShelfrosetteStats.kt:12`，文件 36 行 —— 圆花饰统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapshot
