# core / host/shelfniche 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ShelfnicheHost` class，`core/host/shelfniche/ShelfnicheHost.kt:23`，文件 257 行 —— 壁龛位状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，龛深  龛宽钳制、 余裕度折算与塞满判定收口在本类，接线侧只能发事件不
- `NicheSpec` data class，`core/host/shelfniche/ShelfnicheModel.kt:14`，文件 73 行 —— 壁龛规格（不可变，外部只读）。 @property nicheDepthMm 龛深（毫米），钳到 [100, 500]（判据①）。 @pro
- `NicheState` data class，`core/host/shelfniche/ShelfnicheModel.kt:26`，文件 73 行 —— 壁龛状态快照（不可变，外部只读）。 @property spec 当前壁龛规格；未设龛深时龛深恒下限 100、龛宽恒下限 100（判据⑥ E
- `ShelfnicheEvent` sealed interface，`core/host/shelfniche/ShelfnicheModel.kt:33`，文件 73 行 —— 事件封闭集合：壁龛发动作，龛深  龛宽规则收口在 [ShelfnicheHost]。 *
- `ShelfnicheMark` enum class，`core/host/shelfniche/ShelfnicheModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  塞满  同参幂等  空态拒入  非有限输入进 Failed。 *
- `ShelfnicheStage` enum class，`core/host/shelfniche/ShelfnicheModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  jammed） Empty（未设龛深） Failed。 *
- `ShelfnicheStats` data class，`core/host/shelfniche/ShelfnicheStats.kt:12`，文件 36 行 —— 壁龛统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapshot]
