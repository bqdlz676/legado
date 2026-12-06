# core / host/shelfanthemion 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 2 个。

- `ShelfanthemionHost` class，`core/host/shelfanthemion/ShelfanthemionHost.kt:17`，文件 251 行 —— 书架花饰带状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，单元数  线宽钳制、 韵律密度折算与壅塞判定收口在本类，接线侧只能
- `AnthemionSpec` data class，`core/host/shelfanthemion/ShelfanthemionModel.kt:14`，文件 73 行 ⚠同名2处 —— 花饰带规格（不可变，外部只读）。 @property unitCount 花饰单元数，钳到 [1, 48]（判据①）。 @property 
- `AnthemionState` data class，`core/host/shelfanthemion/ShelfanthemionModel.kt:26`，文件 73 行 ⚠同名2处 —— 花饰带状态快照（不可变，外部只读）。 @property spec 当前花饰带规格；未设单元数时单元数恒 1、线宽恒 0.5（判据⑥ Emp
- `ShelfanthemionEvent` sealed interface，`core/host/shelfanthemion/ShelfanthemionModel.kt:33`，文件 73 行 —— 事件封闭集合：花饰带发动作，单元数  线宽规则收口在 [ShelfanthemionHost]。 *
- `ShelfanthemionMark` enum class，`core/host/shelfanthemion/ShelfanthemionModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  壅塞  同参幂等  空态拒入  非有限输入进 Failed。 *
- `ShelfanthemionStage` enum class，`core/host/shelfanthemion/ShelfanthemionModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  cluttered） Empty（未设单元数） Failed。 *
- `ShelfanthemionStats` data class，`core/host/shelfanthemion/ShelfanthemionStats.kt:12`，文件 36 行 —— 书架花饰带统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapsh
