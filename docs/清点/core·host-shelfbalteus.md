# core / host/shelfbalteus 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ShelfbalteusHost` class，`core/host/shelfbalteus/ShelfbalteusHost.kt:24`，文件 259 行 —— 腰线状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，腰高与接缝数钳制、 束腰折算与错台判定收口在本类，接线侧只能发事件不能就
- `BalteusSpec` data class，`core/host/shelfbalteus/ShelfbalteusModel.kt:14`，文件 73 行 —— 腰线规格（不可变，外部只读）。 @property waistHeightMm 腰高（毫米），钳到 [8, 160]（判据①）。 @prop
- `BalteusState` data class，`core/host/shelfbalteus/ShelfbalteusModel.kt:26`，文件 73 行 —— 腰线状态快照（不可变，外部只读）。 @property spec 当前腰线规格；未设腰高时腰高恒下限、接缝数恒下限（判据⑥ Empty 口径
- `ShelfbalteusEvent` sealed interface，`core/host/shelfbalteus/ShelfbalteusModel.kt:33`，文件 73 行 —— 事件封闭集合：腰线发动作，腰高  接缝数规则收口在 [ShelfbalteusHost]。 *
- `ShelfbalteusMark` enum class，`core/host/shelfbalteus/ShelfbalteusModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  错台  同参幂等  空态拒入  非有限输入进 Failed。 *
- `ShelfbalteusStage` enum class，`core/host/shelfbalteus/ShelfbalteusModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  stepped） Empty（未设腰高） Failed。 *
- `ShelfbalteusStats` data class，`core/host/shelfbalteus/ShelfbalteusStats.kt:13`，文件 39 行 —— 腰线统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapshot]
