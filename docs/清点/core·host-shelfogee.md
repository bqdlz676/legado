# core / host/shelfogee 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ShelfogeeHost` class，`core/host/shelfogee/ShelfogeeHost.kt:24`，文件 261 行 —— 葱形拱状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，拱高  矢跨比钳制、 优雅度折算与失稳判定收口在本类，接线侧只能发事件
- `OgeeSpec` data class，`core/host/shelfogee/ShelfogeeModel.kt:14`，文件 73 行 —— 葱形拱规格（不可变，外部只读）。 @property archRiseMm 拱高（毫米），钳到 [40, 240]（判据①）。 @prope
- `OgeeState` data class，`core/host/shelfogee/ShelfogeeModel.kt:26`，文件 73 行 —— 葱形拱状态快照（不可变，外部只读）。 @property spec 当前葱形拱规格；未设拱高时拱高恒下限 40、矢跨比恒下限 0.1（判据⑥
- `ShelfogeeEvent` sealed interface，`core/host/shelfogee/ShelfogeeModel.kt:33`，文件 73 行 —— 事件封闭集合：葱形拱发动作，拱高  矢跨比规则收口在 [ShelfogeeHost]。 *
- `ShelfogeeMark` enum class，`core/host/shelfogee/ShelfogeeModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  失稳  同参幂等  空态拒入  非有限输入进 Failed。 *
- `ShelfogeeStage` enum class，`core/host/shelfogee/ShelfogeeModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  unstable） Empty（未设拱高） Failed。 *
- `ShelfogeeStats` data class，`core/host/shelfogee/ShelfogeeStats.kt:12`，文件 36 行 —— 葱形拱统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapshot
