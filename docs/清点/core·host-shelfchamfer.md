# core / host/shelfchamfer 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ShelfchamferHost` class，`core/host/shelfchamfer/ShelfchamferHost.kt:23`，文件 257 行 —— 书架倒角状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，倒角尺寸  棱边数钳制、 握持手感折算与割手判定收口在本类，接线侧只
- `ChamferSpec` data class，`core/host/shelfchamfer/ShelfchamferModel.kt:14`，文件 73 行 —— 倒角规格（不可变，外部只读）。 @property chamferMm 倒角尺寸（毫米），钳到 [0, 15]（判据①）。 @propert
- `ChamferState` data class，`core/host/shelfchamfer/ShelfchamferModel.kt:26`，文件 73 行 —— 倒角状态快照（不可变，外部只读）。 @property spec 当前倒角规格；未设倒角时倒角尺寸恒 0、棱边数恒 0（判据⑥ Empty 
- `ShelfchamferEvent` sealed interface，`core/host/shelfchamfer/ShelfchamferModel.kt:33`，文件 73 行 —— 事件封闭集合：书架倒角发动作，倒角尺寸  棱边数规则收口在 [ShelfchamferHost]。 *
- `ShelfchamferMark` enum class，`core/host/shelfchamfer/ShelfchamferModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  割手  同参幂等  空态拒入  非有限输入进 Failed。 *
- `ShelfchamferStage` enum class，`core/host/shelfchamfer/ShelfchamferModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  burred） Empty（未设倒角） Failed。 *
- `ShelfchamferStats` data class，`core/host/shelfchamfer/ShelfchamferStats.kt:12`，文件 36 行 —— 书架倒角统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapsho
