# core / host/shelfregula 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ShelfregulaHost` class，`core/host/shelfregula/ShelfregulaHost.kt:23`，文件 262 行 —— 规线状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，线宽  分格钳制、 层间分隔折算与跑线判定收口在本类，接线侧只能发事件不
- `RegulaSpec` data class，`core/host/shelfregula/ShelfregulaModel.kt:14`，文件 73 行 —— 规线规格（不可变，外部只读）。 @property lineWidthMm 线宽（毫米），钳到 [1, 24]（判据①）。 @propert
- `RegulaState` data class，`core/host/shelfregula/ShelfregulaModel.kt:26`，文件 73 行 —— 规线状态快照（不可变，外部只读）。 @property spec 当前规格；未设线宽时线宽恒下限 1、分格数恒下限 2（判据⑥ Empty 
- `ShelfregulaEvent` sealed interface，`core/host/shelfregula/ShelfregulaModel.kt:33`，文件 73 行 —— 事件封闭集合：规线发动作，线宽  分格规则收口在 [ShelfregulaHost]。 *
- `ShelfregulaMark` enum class，`core/host/shelfregula/ShelfregulaModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  跑线  同参幂等  空态拒入  预留非有限输入进 Failed。 *
- `ShelfregulaStage` enum class，`core/host/shelfregula/ShelfregulaModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  drifted） Empty（未设线宽） Failed。 *
- `ShelfregulaStats` data class，`core/host/shelfregula/ShelfregulaStats.kt:12`，文件 36 行 —— 规线统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapshot]
