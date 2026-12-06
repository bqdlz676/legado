# core / host/inkblot 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `InkblotHost` class，`core/host/inkblot/InkblotHost.kt:24`，文件 261 行 —— 墨点状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，点径  墨浓钳制、 点睛度折算与脏点判定收口在本类，接线侧只能发事件不能
- `BlotSpec` data class，`core/host/inkblot/InkblotModel.kt:14`，文件 73 行 —— 墨点规格（不可变，外部只读）。 @property dotRadiusMm 点径（毫米），钳到 [0.2, 8]（判据①）。 @proper
- `BlotState` data class，`core/host/inkblot/InkblotModel.kt:26`，文件 73 行 —— 墨点状态快照（不可变，外部只读）。 @property spec 当前墨点规格；未设点径时点径恒下限 0.2、墨浓恒 0（判据⑥ Empty
- `InkblotEvent` sealed interface，`core/host/inkblot/InkblotModel.kt:33`，文件 73 行 —— 事件封闭集合：墨点发动作，点径  墨浓规则收口在 [InkblotHost]。 *
- `InkblotMark` enum class，`core/host/inkblot/InkblotModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  脏点  同参幂等  空态拒入  非有限输入进 Failed。 *
- `InkblotStage` enum class，`core/host/inkblot/InkblotModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  dirty） Empty（未设点径） Failed。 *
- `InkblotStats` data class，`core/host/inkblot/InkblotStats.kt:12`，文件 36 行 —— 墨点统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapshot]
