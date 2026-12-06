# core / host/shelfscamillus 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ShelfscamillusHost` class，`core/host/shelfscamillus/ShelfscamillusHost.kt:17`，文件 253 行 —— 柱础凹线状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，凹线宽钳制、 础石稳度折算与偏心判定收口在本类，接线侧只能发事件不能
- `ScamillusSpec` data class，`core/host/shelfscamillus/ShelfscamillusModel.kt:14`，文件 73 行 —— 柱础凹线规格（不可变，外部只读）。 @property channelWidthMm 凹线宽，钳到 [1, 45] 毫米（判据①）。 @pr
- `ScamillusState` data class，`core/host/shelfscamillus/ShelfscamillusModel.kt:26`，文件 73 行 —— 柱础凹线状态快照（不可变，外部只读）。 @property spec 当前柱础凹线规格；未设凹线宽时两值恒 0f（判据⑥ Empty 口径）
- `ShelfscamillusEvent` sealed interface，`core/host/shelfscamillus/ShelfscamillusModel.kt:33`，文件 73 行 —— 事件封闭集合：柱础凹线动作，稳度与偏心规则收口在 [ShelfscamillusHost]。 *
- `ShelfscamillusMark` enum class，`core/host/shelfscamillus/ShelfscamillusModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  偏心  同参幂等  空态拒入  非有限输入进 Failed。 *
- `ShelfscamillusStage` enum class，`core/host/shelfscamillus/ShelfscamillusModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  eccentric） Empty（未设凹线宽） Failed。 *
- `ShelfscamillusStats` data class，`core/host/shelfscamillus/ShelfscamillusStats.kt:12`，文件 36 行 —— 柱础凹线统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapsho
