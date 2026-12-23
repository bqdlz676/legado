# core / host/shelfnecking 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ShelfneckingHost` class，`core/host/shelfnecking/ShelfneckingHost.kt:23`，文件 258 行 —— 书架柱颈箍状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，颈高  箍数钳制、 收分过渡折算与脱箍判定收口在本类，接线侧只能发
- `NeckingSpec` data class，`core/host/shelfnecking/ShelfneckingModel.kt:14`，文件 73 行 —— 柱颈箍规格（不可变，外部只读）。 @property neckHeightMm 颈高（毫米），钳到 [8, 120]（判据①）。 @prop
- `NeckingState` data class，`core/host/shelfnecking/ShelfneckingModel.kt:26`，文件 73 行 —— 柱颈箍状态快照（不可变，外部只读）。 @property spec 当前柱颈箍规格；未设颈高时颈高恒下限 8、箍数恒下限 1（判据⑥ Emp
- `ShelfneckingEvent` sealed interface，`core/host/shelfnecking/ShelfneckingModel.kt:33`，文件 73 行 —— 事件封闭集合：柱颈箍发动作，颈高  箍数规则收口在 [ShelfneckingHost]。 *
- `ShelfneckingMark` enum class，`core/host/shelfnecking/ShelfneckingModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  脱箍  同参幂等  空态拒入  非有限输入进 Failed。 *
- `ShelfneckingStage` enum class，`core/host/shelfnecking/ShelfneckingModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  slipped） Empty（未设颈高） Failed。 *
- `ShelfneckingStats` data class，`core/host/shelfnecking/ShelfneckingStats.kt:12`，文件 36 行 —— 书架柱颈箍统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapsh
