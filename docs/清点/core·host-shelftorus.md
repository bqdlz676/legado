# core / host/shelftorus 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ShelftorusHost` class，`core/host/shelftorus/ShelftorusHost.kt:17`，文件 249 行 —— 圆凸线脚状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，直径钳制、 体量节奏折算与错缝判定收口在本类，接线侧只能发事件不能就
- `TorusSpec` data class，`core/host/shelftorus/ShelftorusModel.kt:14`，文件 73 行 —— 线脚规格（不可变，外部只读）。 @property diameterMm 断面直径（mm），钳到 [4, 80]（判据①）。 @proper
- `TorusState` data class，`core/host/shelftorus/ShelftorusModel.kt:26`，文件 73 行 —— 线脚状态快照（不可变，外部只读）。 @property spec 当前线脚规格；未设直径时直径恒 0、分段 0（判据⑥ Empty 口径）。
- `ShelftorusEvent` sealed interface，`core/host/shelftorus/ShelftorusModel.kt:33`，文件 73 行 —— 事件封闭集合：圆凸线脚发动作，节奏规则收口在 [ShelftorusHost]。 *
- `ShelftorusMark` enum class，`core/host/shelftorus/ShelftorusModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  错缝  同参幂等  空态拒入  非有限输入进 Failed。 *
- `ShelftorusStage` enum class，`core/host/shelftorus/ShelftorusModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  misaligned） Empty（未设直径） Failed。 *
- `ShelftorusStats` data class，`core/host/shelftorus/ShelftorusStats.kt:12`，文件 36 行 —— 圆凸线脚统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapsho
