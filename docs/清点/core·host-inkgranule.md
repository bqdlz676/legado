# core / host/inkgranule 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `InkgranuleHost` class，`core/host/inkgranule/InkgranuleHost.kt:23`，文件 252 行 —— 墨粒状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，时长  胶重比钳制、 细腻度折算与再研判定收口在本类，接线侧只能发事件不
- `GranuleSpec` data class，`core/host/inkgranule/InkgranuleModel.kt:14`，文件 73 行 —— 墨粒规格（不可变，外部只读）。 @property grindMin 研磨时长（分钟），钳到 [0, 60]，越界计 clamped（判据①
- `GranuleState` data class，`core/host/inkgranule/InkgranuleModel.kt:26`，文件 73 行 —— 墨粒状态快照（不可变，外部只读）。 @property spec 当前墨粒规格；未设时长时时长 0、胶重比 0（判据⑥ Empty 口径）。
- `InkgranuleEvent` sealed interface，`core/host/inkgranule/InkgranuleModel.kt:33`，文件 73 行 —— 事件封闭集合：制墨侧发动作，细腻度与再研规则收口在 [InkgranuleHost]。 *
- `InkgranuleMark` enum class，`core/host/inkgranule/InkgranuleModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  需再研  同参幂等  空态拒入  非有限输入进 Failed。 *
- `InkgranuleStage` enum class，`core/host/inkgranule/InkgranuleModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  grindMore） Empty（未设时长） Failed。 *
- `InkgranuleStats` data class，`core/host/inkgranule/InkgranuleStats.kt:12`，文件 36 行 —— 墨粒统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapshot]
