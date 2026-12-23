# core / host/shelfcolophon 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 1 个。

- `ShelfcolophonHost` class，`core/host/shelfcolophon/ShelfcolophonHost.kt:23`，文件 260 行 —— 书架题签状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，签宽  墨密钳制、 辨识度折算与拥挤判定收口在本类，接线侧只能发事件
- `ColophonSpec` data class，`core/host/shelfcolophon/ShelfcolophonModel.kt:14`，文件 73 行 ⚠同名2处 —— 题签规格（不可变，外部只读）。 @property labelWidthMm 签条宽（毫米），钳到 [20, 120]（判据①）。 @pro
- `ColophonState` data class，`core/host/shelfcolophon/ShelfcolophonModel.kt:26`，文件 73 行 —— 题签状态快照（不可变，外部只读）。 @property spec 当前题签规格；未设签条宽时宽恒 0、密度恒 0（判据⑥ Empty 口径）
- `ShelfcolophonEvent` sealed interface，`core/host/shelfcolophon/ShelfcolophonModel.kt:33`，文件 73 行 —— 事件封闭集合：题签发动作，签宽  墨密规则收口在 [ShelfcolophonHost]。 *
- `ShelfcolophonMark` enum class，`core/host/shelfcolophon/ShelfcolophonModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  拥挤难辨  同参幂等  空态拒入  非有限输入进 Failed。 *
- `ShelfcolophonStage` enum class，`core/host/shelfcolophon/ShelfcolophonModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  crowded） Empty（未设签条宽） Failed。 *
- `ShelfcolophonStats` data class，`core/host/shelfcolophon/ShelfcolophonStats.kt:12`，文件 36 行 —— 书架题签统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapsho
