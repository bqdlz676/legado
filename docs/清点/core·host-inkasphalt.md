# core / host/inkasphalt 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `InkasphaltHost` class，`core/host/inkasphalt/InkasphaltHost.kt:23`，文件 255 行 —— 地沥青状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，纯度  目数钳制、 沉厚折算与起霜判定收口在本类，接线侧只能发事件不能
- `AsphaltSpec` data class，`core/host/inkasphalt/InkasphaltModel.kt:14`，文件 73 行 —— 地沥青规格（不可变，外部只读）。 @property purity 沥青纯度，钳到 [0, 1]（判据①）。 @property grind
- `AsphaltState` data class，`core/host/inkasphalt/InkasphaltModel.kt:26`，文件 73 行 —— 地沥青状态快照（不可变，外部只读）。 @property spec 当前地沥青规格；未设纯度时纯度恒 0、目数恒 80（判据⑥ Empty 
- `InkasphaltEvent` sealed interface，`core/host/inkasphalt/InkasphaltModel.kt:33`，文件 73 行 —— 事件封闭集合：地沥青发动作，沥青规则收口在 [InkasphaltHost]。 *
- `InkasphaltMark` enum class，`core/host/inkasphalt/InkasphaltModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  起霜  同参幂等  空态拒入  非有限输入进 Failed。 *
- `InkasphaltStage` enum class，`core/host/inkasphalt/InkasphaltModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  bloom） Empty（未设纯度） Failed。 *
- `InkasphaltStats` data class，`core/host/inkasphalt/InkasphaltStats.kt:12`，文件 36 行 —— 地沥青统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapshot
