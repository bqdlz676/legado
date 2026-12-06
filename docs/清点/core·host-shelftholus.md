# core / host/shelftholus 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ShelftholusHost` class，`core/host/shelftholus/ShelftholusHost.kt:24`，文件 265 行 —— 圆顶饰状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，穹径  分肋数钳制、 收束聚顶度折算与凹陷判定收口在本类，接线侧只能发
- `TholusSpec` data class，`core/host/shelftholus/ShelftholusModel.kt:14`，文件 73 行 —— 圆顶饰规格（不可变，外部只读）。 @property domeRadiusMm 穹顶半径（毫米），钳到 [20, 400]（判据①）。 @p
- `TholusState` data class，`core/host/shelftholus/ShelftholusModel.kt:26`，文件 73 行 —— 圆顶饰状态快照（不可变，外部只读）。 @property spec 当前圆顶饰规格；未设穹径时半径恒下限 20、分肋数恒下限 4（判据⑥ E
- `ShelftholusEvent` sealed interface，`core/host/shelftholus/ShelftholusModel.kt:33`，文件 73 行 —— 事件封闭集合：圆顶饰发动作，半径  分肋数规则收口在 [ShelftholusHost]。 *
- `ShelftholusMark` enum class，`core/host/shelftholus/ShelftholusModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  凹陷  同参幂等  空态拒入  非有限输入进 Failed。 *
- `ShelftholusStage` enum class，`core/host/shelftholus/ShelftholusModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  sunken） Empty（未设穹径） Failed。 *
- `ShelftholusStats` data class，`core/host/shelftholus/ShelftholusStats.kt:13`，文件 39 行 —— 圆顶饰统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapshot
