# core / host/shelfswing 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ShelfswingHost` class，`core/host/shelfswing/ShelfswingHost.kt:23`，文件 250 行 —— 书架翻板状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，翻面角与书重钳制、 阻力折算与锁止判定收口在本类，接线侧只能发事件不
- `SwingSpec` data class，`core/host/shelfswing/ShelfswingModel.kt:14`，文件 73 行 —— 翻板规格（不可变，外部只读）。 @property flipDeg 翻面角（度），钳到 [0, 90]（判据①）。 @property bo
- `SwingState` data class，`core/host/shelfswing/ShelfswingModel.kt:26`，文件 73 行 —— 翻板状态快照（不可变，外部只读）。 @property spec 当前翻板规格；未设翻角时翻面角 0、书重 0（判据⑥ Empty 口径）。
- `ShelfswingEvent` sealed interface，`core/host/shelfswing/ShelfswingModel.kt:33`，文件 73 行 —— 事件封闭集合：翻板侧发动作，阻力规则收口在 [ShelfswingHost]。 *
- `ShelfswingMark` enum class，`core/host/shelfswing/ShelfswingModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  需锁止  同参幂等  空态拒入  非有限输入进 Failed。 *
- `ShelfswingStage` enum class，`core/host/shelfswing/ShelfswingModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  latch） Empty（未设翻角） Failed。 *
- `ShelfswingStats` data class，`core/host/shelfswing/ShelfswingStats.kt:12`，文件 36 行 —— 书架翻板统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapsho
