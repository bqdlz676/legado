# core / host/shelfplumb 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ShelfplumbHost` class，`core/host/shelfplumb/ShelfplumbHost.kt:22`，文件 254 行 —— 书架铅垂状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，偏差  柱高钳制、 垂直度折算与校正判定收口在本类，接线侧只能发事件
- `PlumbSpec` data class，`core/host/shelfplumb/ShelfplumbModel.kt:14`，文件 73 行 —— 铅垂规格（不可变，外部只读）。 @property deviationMm 垂线偏差（mm），钳到 [0, 30]（判据①）。 @prope
- `PlumbState` data class，`core/host/shelfplumb/ShelfplumbModel.kt:26`，文件 73 行 —— 铅垂状态快照（不可变，外部只读）。 @property spec 当前铅垂规格；未设偏差时偏差恒 0、柱高 0（判据⑥ Empty 口径）。
- `ShelfplumbEvent` sealed interface，`core/host/shelfplumb/ShelfplumbModel.kt:33`，文件 73 行 —— 事件封闭集合：书架铅垂发动作，偏差  柱高规则收口在 [ShelfplumbHost]。 *
- `ShelfplumbMark` enum class，`core/host/shelfplumb/ShelfplumbModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  需校正  同参幂等  空态拒入  非有限输入进 Failed。 *
- `ShelfplumbStage` enum class，`core/host/shelfplumb/ShelfplumbModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  needsCorrection） Empty（未设偏差） Failed。 *
- `ShelfplumbStats` data class，`core/host/shelfplumb/ShelfplumbStats.kt:12`，文件 36 行 —— 书架铅垂统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapsho
