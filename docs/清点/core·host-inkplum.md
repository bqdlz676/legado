# core / host/inkplum 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `InkplumHost` class，`core/host/inkplum/InkplumHost.kt:23`，文件 255 行 —— 墨梅状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，折数  墨焦钳制、 清峭度折算与板结判定收口在本类，接线侧只能发事件不能
- `PlumSpec` data class，`core/host/inkplum/InkplumModel.kt:14`，文件 73 行 —— 墨梅规格（不可变，外部只读）。 @property branchZigzag 梅枝折数，钳到 [3, 12]（判据①）。 @property
- `PlumState` data class，`core/host/inkplum/InkplumModel.kt:26`，文件 73 行 —— 墨梅状态快照（不可变，外部只读）。 @property spec 当前墨梅规格；未设折数时折数恒 0、墨焦 0（判据⑥ Empty 口径）。
- `InkplumEvent` sealed interface，`core/host/inkplum/InkplumModel.kt:33`，文件 73 行 —— 事件封闭集合：墨梅发动作，折数  墨焦规则收口在 [InkplumHost]。 *
- `InkplumMark` enum class，`core/host/inkplum/InkplumModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  板结  同参幂等  空态拒入  非有限输入进 Failed。 *
- `InkplumStage` enum class，`core/host/inkplum/InkplumModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  clotted） Empty（未设折数） Failed。 *
- `InkplumStats` data class，`core/host/inkplum/InkplumStats.kt:12`，文件 36 行 —— 墨梅统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapshot]
