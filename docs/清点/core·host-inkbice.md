# core / host/inkbice 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `InkbiceHost` class，`core/host/inkbice/InkbiceHost.kt:17`，文件 245 行 —— 石青状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，矿粉  胶量钳制、 青碧沉着折算与剥落判定收口在本类，接线侧只能发事件不
- `BiceSpec` data class，`core/host/inkbice/InkbiceModel.kt:14`，文件 73 行 —— 石青规格（不可变，外部只读）。 @property mineralRatio 矿粉比例，钳到 [0, 1]（判据①）。 @property 
- `BiceState` data class，`core/host/inkbice/InkbiceModel.kt:26`，文件 73 行 —— 石青状态快照（不可变，外部只读）。 @property spec 当前规格；未设矿粉时矿粉恒 0、胶量恒 0（判据⑥ Empty 口径）。 
- `InkbiceEvent` sealed interface，`core/host/inkbice/InkbiceModel.kt:33`，文件 73 行 —— 事件封闭集合：石青发动作，矿粉  胶量规则收口在 [InkbiceHost]。 *
- `InkbiceMark` enum class，`core/host/inkbice/InkbiceModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  剥落  同参幂等  空态拒入  非有限输入进 Failed。 *
- `InkbiceStage` enum class，`core/host/inkbice/InkbiceModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  flaked） Empty（未设矿粉） Failed。 *
- `InkbiceStats` data class，`core/host/inkbice/InkbiceStats.kt:12`，文件 36 行 —— 石青统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapshot]
