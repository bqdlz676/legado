# core / host/shelfmitre 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ShelfmitreHost` class，`core/host/shelfmitre/ShelfmitreHost.kt:24`，文件 253 行 —— 书架斜接角状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，斜接角  接缝长钳制、 严密度折算与开裂判定收口在本类，接线侧只能
- `MitreSpec` data class，`core/host/shelfmitre/ShelfmitreModel.kt:14`，文件 73 行 —— 斜接角规格（不可变，外部只读）。 @property mitreAngleDeg 斜接角（度），钳到 [30, 60]，越界计 clampe
- `MitreState` data class，`core/host/shelfmitre/ShelfmitreModel.kt:26`，文件 73 行 —— 斜接角状态快照（不可变，外部只读）。 @property spec 当前斜接角规格；未设斜接角时角度恒 0、接缝长恒 20（判据⑥ Empt
- `ShelfmitreEvent` sealed interface，`core/host/shelfmitre/ShelfmitreModel.kt:33`，文件 73 行 —— 事件封闭集合：排版侧发动作，斜接角  接缝长钳制与开裂判定规则收口在 [ShelfmitreHost]。 *
- `ShelfmitreMark` enum class，`core/host/shelfmitre/ShelfmitreModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  开裂  重复幂等  空态或 Failed 拒入  非有限输入进 Failed。 *
- `ShelfmitreStage` enum class，`core/host/shelfmitre/ShelfmitreModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  cracked） Empty（未设斜接角） Failed。 *
- `ShelfmitreStats` data class，`core/host/shelfmitre/ShelfmitreStats.kt:12`，文件 36 行 —— 书架斜接角统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapsh
