# core / host/inkmiltos 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `InkmiltosHost` class，`core/host/inkmiltos/InkmiltosHost.kt:24`，文件 256 行 —— 红赭状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，含铁量与时长钳制、 砖红折算与发暗判定收口在本类，接线侧只能发事件不能就
- `MiltosSpec` data class，`core/host/inkmiltos/InkmiltosModel.kt:14`，文件 73 行 —— 红赭规格（不可变，外部只读）。 @property hematiteRatio 赤铁矿含铁量比例，钳到 [0, 1]（判据①）。 @prop
- `MiltosState` data class，`core/host/inkmiltos/InkmiltosModel.kt:26`，文件 73 行 —— 红赭状态快照（不可变，外部只读）。 @property spec 当前红赭规格；未设含铁量时比例恒 0、时长恒 0（判据⑥ Empty 口径
- `InkmiltosEvent` sealed interface，`core/host/inkmiltos/InkmiltosModel.kt:33`，文件 73 行 —— 事件封闭集合：红赭发动作，含铁量  煅烧时长规则收口在 [InkmiltosHost]。 *
- `InkmiltosMark` enum class，`core/host/inkmiltos/InkmiltosModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  发暗  同参幂等  空态拒入  非有限输入进 Failed。 *
- `InkmiltosStage` enum class，`core/host/inkmiltos/InkmiltosModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  dimmed） Empty（未设含铁量） Failed。 *
- `InkmiltosStats` data class，`core/host/inkmiltos/InkmiltosStats.kt:13`，文件 39 行 —— 红赭统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapshot]
