# core / host/shelfastragal 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ShelfastragalHost` class，`core/host/shelfastragal/ShelfastragalHost.kt:17`，文件 249 行 —— 书架半圆线脚状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，半径钳制、 圆润节奏折算与磨圆判定收口在本类，接线侧只能发事件不
- `AstragalSpec` data class，`core/host/shelfastragal/ShelfastragalModel.kt:14`，文件 73 行 —— 半圆线脚规格（不可变，外部只读）。 @property mouldRadiusMm 线脚半径（mm），钳到 [1, 20]（判据①）。 @p
- `AstragalState` data class，`core/host/shelfastragal/ShelfastragalModel.kt:26`，文件 73 行 —— 半圆线脚状态快照（不可变，外部只读）。 @property spec 当前线脚规格；未设半径时半径恒 0、凹槽 0（判据⑥ Empty 口径
- `ShelfastragalEvent` sealed interface，`core/host/shelfastragal/ShelfastragalModel.kt:33`，文件 73 行 —— 事件封闭集合：书架线脚发动作，线脚规则收口在 [ShelfastragalHost]。 *
- `ShelfastragalMark` enum class，`core/host/shelfastragal/ShelfastragalModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  磨圆  同参幂等  空态拒入  非有限输入进 Failed。 *
- `ShelfastragalStage` enum class，`core/host/shelfastragal/ShelfastragalModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  blunted） Empty（未设半径） Failed。 *
- `ShelfastragalStats` data class，`core/host/shelfastragal/ShelfastragalStats.kt:12`，文件 36 行 —— 书架半圆线脚统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snaps
