# core / host/inkvermilion 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `InkvermilionHost` class，`core/host/inkvermilion/InkvermilionHost.kt:26`，文件 260 行 —— 朱砂墨状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，粒径  胶矾钳制、 正色饱和折算与滞笔判定收口在本类，接线侧只能发事件
- `VermilionSpec` data class，`core/host/inkvermilion/InkvermilionModel.kt:14`，文件 73 行 —— 朱砂墨规格（不可变，外部只读）。 @property grainMicron 银朱粒径（微米），钳到 [5, 60]（判据①）。 @prop
- `VermilionState` data class，`core/host/inkvermilion/InkvermilionModel.kt:26`，文件 73 行 —— 朱砂墨状态快照（不可变，外部只读）。 @property spec 当前墨规格；未设粒径时粒径恒下限 5、胶矾比恒下限 0（判据⑥ Empt
- `InkvermilionEvent` sealed interface，`core/host/inkvermilion/InkvermilionModel.kt:33`，文件 73 行 —— 事件封闭集合：朱砂墨发动作，粒径  胶矾规则收口在 [InkvermilionHost]。 *
- `InkvermilionMark` enum class，`core/host/inkvermilion/InkvermilionModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  滞笔  同参幂等  空态拒入  非有限输入进 Failed。 *
- `InkvermilionStage` enum class，`core/host/inkvermilion/InkvermilionModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  clogging） Empty（未设粒径） Failed。 *
- `InkvermilionStats` data class，`core/host/inkvermilion/InkvermilionStats.kt:12`，文件 36 行 —— 朱砂墨统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapshot
