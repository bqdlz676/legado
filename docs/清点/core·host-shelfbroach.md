# core / host/shelfbroach 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ShelfbroachHost` class，`core/host/shelfbroach/ShelfbroachHost.kt:24`，文件 270 行 —— 书架尖锥顶饰状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，锥角  出挑钳制、 锐利感折算与易折判定收口在本类，接线侧只能发
- `BroachSpec` data class，`core/host/shelfbroach/ShelfbroachModel.kt:14`，文件 73 行 —— 尖锥顶饰规格（不可变，外部只读）。 @property coneAngleDeg 锥角（度），钳到 [30, 120]（判据①）。 @pro
- `BroachState` data class，`core/host/shelfbroach/ShelfbroachModel.kt:26`，文件 73 行 —— 尖锥顶饰状态快照（不可变，外部只读）。 @property spec 当前尖锥规格；未设锥角时锥角恒下限 30、出挑恒 0（判据⑥ Empt
- `ShelfbroachEvent` sealed interface，`core/host/shelfbroach/ShelfbroachModel.kt:33`，文件 73 行 —— 事件封闭集合：顶饰发动作，锥角  出挑规则收口在 [ShelfbroachHost]。 *
- `ShelfbroachMark` enum class，`core/host/shelfbroach/ShelfbroachModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  易折  同参幂等  空态拒入  非有限输入进 Failed。 *
- `ShelfbroachStage` enum class，`core/host/shelfbroach/ShelfbroachModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  fragile） Empty（未设锥角） Failed。 *
- `ShelfbroachStats` data class，`core/host/shelfbroach/ShelfbroachStats.kt:12`，文件 36 行 —— 书架尖锥顶饰统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snaps
