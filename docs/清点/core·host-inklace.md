# core / host/inklace 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `InklaceHost` class，`core/host/inklace/InklaceHost.kt:23`，文件 255 行 —— 紫胶状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，胶比  熬煮钳制、 浓度折算与焦化判定收口在本类，接线侧只能发事件不能就
- `LacSpec` data class，`core/host/inklace/InklaceModel.kt:14`，文件 73 行 —— 紫胶规格（不可变，外部只读）。 @property shellacRatio 虫胶占比，钳到 [0, 1]（判据①）。 @property 
- `LacState` data class，`core/host/inklace/InklaceModel.kt:26`，文件 73 行 —— 紫胶状态快照（不可变，外部只读）。 @property spec 当前紫胶规格；未设胶比时胶比恒 0、熬煮恒 0（判据⑥ Empty 口径）
- `InklaceEvent` sealed interface，`core/host/inklace/InklaceModel.kt:33`，文件 73 行 —— 事件封闭集合：紫胶发动作，浓度规则收口在 [InklaceHost]。 *
- `InklaceMark` enum class，`core/host/inklace/InklaceModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  焦化  同参幂等  空态拒入  非有限输入进 Failed。 *
- `InklaceStage` enum class，`core/host/inklace/InklaceModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  scorched） Empty（未设胶比） Failed。 *
- `InklaceStats` data class，`core/host/inklace/InklaceStats.kt:12`，文件 36 行 —— 紫胶统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapshot]
