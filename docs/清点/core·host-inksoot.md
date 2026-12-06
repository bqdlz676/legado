# core / host/inksoot 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `InksootHost` class，`core/host/inksoot/InksootHost.kt:17`，文件 249 行 —— 松烟墨状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，纯度  次数钳制、 黑度折算与发灰判定收口在本类，接线侧只能发事件不能
- `SootSpec` data class，`core/host/inksoot/InksootModel.kt:14`，文件 73 行 —— 松烟墨规格（不可变，外部只读）。 @property lampblackRatio 烟料纯度（油烟占比），钳到 [0, 1]（判据①）。 @
- `SootState` data class，`core/host/inksoot/InksootModel.kt:26`，文件 73 行 —— 松烟墨状态快照（不可变，外部只读）。 @property spec 当前松烟墨规格；未设烟料时纯度恒 0、次数恒 0（判据⑥ Empty 口
- `InksootEvent` sealed interface，`core/host/inksoot/InksootModel.kt:33`，文件 73 行 —— 事件封闭集合：松烟墨发动作，黑度规则收口在 [InksootHost]。 *
- `InksootMark` enum class，`core/host/inksoot/InksootModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  发灰  同参幂等  空态拒入  非有限输入进 Failed。 *
- `InksootStage` enum class，`core/host/inksoot/InksootModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  ashed） Empty（未设烟料） Failed。 *
- `InksootStats` data class，`core/host/inksoot/InksootStats.kt:12`，文件 36 行 —— 松烟墨统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapshot
