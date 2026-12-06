# core / host/inkcarmine 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `InkcarmineHost` class，`core/host/inkcarmine/InkcarmineHost.kt:23`，文件 267 行 —— 洋红墨状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，酸浓度  媒染剂比例钳制、 饱和指数折算与渗化判定收口在本类，接线侧只
- `CarmineSpec` data class，`core/host/inkcarmine/InkcarmineModel.kt:14`，文件 73 行 —— 洋红墨规格（不可变，外部只读）。 @property acidRatio 胭脂红酸浓度比，钳到 [0, 1]（判据①）。 @property
- `CarmineState` data class，`core/host/inkcarmine/InkcarmineModel.kt:26`，文件 73 行 —— 洋红墨状态快照（不可变，外部只读）。 @property spec 当前洋红墨规格；未设胭脂酸时浓度恒 0、媒染剂恒 0（判据⑥ Empty
- `InkcarmineEvent` sealed interface，`core/host/inkcarmine/InkcarmineModel.kt:33`，文件 73 行 —— 事件封闭集合：洋红墨发动作，酸浓度  媒染剂规则收口在 [InkcarmineHost]。 *
- `InkcarmineMark` enum class，`core/host/inkcarmine/InkcarmineModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  渗化  同参幂等  空态拒入  非有限输入进 Failed。 *
- `InkcarmineStage` enum class，`core/host/inkcarmine/InkcarmineModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  bled） Empty（未设胭脂酸） Failed。 *
- `InkcarmineStats` data class，`core/host/inkcarmine/InkcarmineStats.kt:12`，文件 36 行 —— 洋红墨统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapshot
