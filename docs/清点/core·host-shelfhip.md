# core / host/shelfhip 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ShelfhipHost` class，`core/host/shelfhip/ShelfhipHost.kt:23`，文件 261 行 —— 书架脊木状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，厚  长钳制、 抗弯折算与分段判定收口在本类，接线侧只能发事件不能就
- `HipSpec` data class，`core/host/shelfhip/ShelfhipModel.kt:14`，文件 73 行 —— 脊木规格（不可变，外部只读）。 @property hipThicknessMm 脊木厚（mm），钳到 [8, 50]（判据①）。 @pro
- `HipState` data class，`core/host/shelfhip/ShelfhipModel.kt:26`，文件 73 行 —— 脊木状态快照（不可变，外部只读）。 @property spec 当前脊木规格；未设脊木厚时厚恒 0、长恒 0（判据⑥ Empty 口径）。
- `ShelfhipEvent` sealed interface，`core/host/shelfhip/ShelfhipModel.kt:33`，文件 73 行 —— 事件封闭集合：脊木发动作，厚  长规则收口在 [ShelfhipHost]。 *
- `ShelfhipMark` enum class，`core/host/shelfhip/ShelfhipModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  需分段  同参幂等  空态拒入  非有限输入进 Failed。 *
- `ShelfhipStage` enum class，`core/host/shelfhip/ShelfhipModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  needsSegment） Empty（未设脊木厚） Failed。 *
- `ShelfhipStats` data class，`core/host/shelfhip/ShelfhipStats.kt:12`，文件 36 行 —— 书架脊木统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapsho
