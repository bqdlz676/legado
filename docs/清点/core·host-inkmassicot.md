# core / host/inkmassicot 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `InkmassicotHost` class，`core/host/inkmassicot/InkmassicotHost.kt:17`，文件 246 行 —— 铅黄状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，纯度钳制、 遮盖折算与结块判定收口在本类，接线侧只能发事件不能就地改状态
- `MassicotSpec` data class，`core/host/inkmassicot/InkmassicotModel.kt:14`，文件 73 行 —— 铅黄规格（不可变，外部只读）。 @property oxideRatio 氧化铅纯度，钳到 [0, 1]（判据①）。 @property g
- `MassicotState` data class，`core/host/inkmassicot/InkmassicotModel.kt:26`，文件 73 行 —— 铅黄状态快照（不可变，外部只读）。 @property spec 当前铅黄规格；未设氧化铅时纯度恒 0、遍数 0（判据⑥ Empty 口径）
- `InkmassicotEvent` sealed interface，`core/host/inkmassicot/InkmassicotModel.kt:33`，文件 73 行 —— 事件封闭集合：铅黄发动作，遮盖与结块规则收口在 [InkmassicotHost]。 *
- `InkmassicotMark` enum class，`core/host/inkmassicot/InkmassicotModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  结块  同参幂等  空态拒入  非有限输入进 Failed。 *
- `InkmassicotStage` enum class，`core/host/inkmassicot/InkmassicotModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  clumped） Empty（未设氧化铅） Failed。 *
- `InkmassicotStats` data class，`core/host/inkmassicot/InkmassicotStats.kt:12`，文件 36 行 —— 铅黄统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapshot]
