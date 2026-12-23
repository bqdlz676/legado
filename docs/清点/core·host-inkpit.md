# core / host/inkpit 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `InkpitHost` class，`core/host/inkpit/InkpitHost.kt:23`，文件 237 行 —— 墨池坑状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，坑深  水量钳制与 溢出判定收口在本类，接线侧只能发事件不能就地改状态
- `PitSpec` data class，`core/host/inkpit/InkpitModel.kt:14`，文件 70 行 —— 砚池规格（不可变，外部只读）。 @property depthMm 坑深（mm），钳到 [1, 12]，越界计 clamped（判据①）。 
- `PitState` data class，`core/host/inkpit/InkpitModel.kt:26`，文件 70 行 —— 砚池状态快照（不可变，外部只读）。 @property spec 当前砚池规格。 @property reserve 储墨余量 = min(
- `InkpitEvent` sealed interface，`core/host/inkpit/InkpitModel.kt:33`，文件 70 行 —— 事件封闭集合：书案侧发动作，坑深  水量钳制与溢出判定规则收口在 [InkpitHost]。 *
- `InkpitMark` enum class，`core/host/inkpit/InkpitModel.kt:46`，文件 70 行 —— 本包内收口标记：常规接受  层级钳制  墨池溢出  空态或 Failed 拒入  重复幂等。 *
- `InkpitStage` enum class，`core/host/inkpit/InkpitModel.kt:64`，文件 70 行 —— 宿主四态：Ready  Degraded（有 clamped  overflow） Empty（未设坑深） Failed。 *
- `InkpitStats` data class，`core/host/inkpit/InkpitStats.kt:11`，文件 35 行 —— 墨池坑统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapshot
