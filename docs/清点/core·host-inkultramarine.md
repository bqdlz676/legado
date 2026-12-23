# core / host/inkultramarine 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `InkultramarineHost` class，`core/host/inkultramarine/InkultramarineHost.kt:23`，文件 264 行 —— 群青墨状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，纯度  研磨时长钳制、 发色深度折算与返碱判定收口在本类，接线侧只能发
- `UltramarineSpec` data class，`core/host/inkultramarine/InkultramarineModel.kt:14`，文件 73 行 —— 群青墨规格（不可变，外部只读）。 @property purity 青金石纯度，钳到 [0, 1]（判据①）。 @property grin
- `UltramarineState` data class，`core/host/inkultramarine/InkultramarineModel.kt:26`，文件 73 行 —— 群青墨状态快照（不可变，外部只读）。 @property spec 当前规格；未设纯度时纯度恒 0、研磨时长恒 0（判据⑥ Empty 口径
- `InkultramarineEvent` sealed interface，`core/host/inkultramarine/InkultramarineModel.kt:33`，文件 73 行 —— 事件封闭集合：制墨侧发动作，纯度  研磨时长规则收口在 [InkultramarineHost]。 *
- `InkultramarineMark` enum class，`core/host/inkultramarine/InkultramarineModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  返碱  同参幂等  空态拒入  非有限输入进 Failed。 *
- `InkultramarineStage` enum class，`core/host/inkultramarine/InkultramarineModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  effloresced） Empty（未设纯度） Failed。 *
- `InkultramarineStats` data class，`core/host/inkultramarine/InkultramarineStats.kt:12`，文件 36 行 —— 群青墨统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapshot
