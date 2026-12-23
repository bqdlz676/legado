# core / host/shelffillet 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ShelffilletHost` class，`core/host/shelffillet/ShelffilletHost.kt:17`，文件 239 行 —— 书架圆角线状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，半径钳制、 柔化过渡折算与脱层判定收口在本类，接线侧只能发事件不能
- `FilletSpec` data class，`core/host/shelffillet/ShelffilletModel.kt:14`，文件 73 行 —— 圆角线规格（不可变，外部只读）。 @property radiusMm 圆角半径（mm），钳到 [1, 30]（判据①）。 @propert
- `FilletState` data class，`core/host/shelffillet/ShelffilletModel.kt:26`，文件 73 行 —— 圆角线状态快照（不可变，外部只读）。 @property spec 当前圆角线规格；未设半径时半径恒 0、角数 0（判据⑥ Empty 口径
- `ShelffilletEvent` sealed interface，`core/host/shelffillet/ShelffilletModel.kt:33`，文件 73 行 —— 事件封闭集合：书架圆角线发动作，柔化与脱层规则收口在 [ShelffilletHost]。 *
- `ShelffilletMark` enum class，`core/host/shelffillet/ShelffilletModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  脱层  同参幂等  空态拒入  非有限输入进 Failed。 *
- `ShelffilletStage` enum class，`core/host/shelffillet/ShelffilletModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  delaminated） Empty（未设半径） Failed。 *
- `ShelffilletStats` data class，`core/host/shelffillet/ShelffilletStats.kt:12`，文件 36 行 —— 书架圆角线统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapsh
