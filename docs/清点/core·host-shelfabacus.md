# core / host/shelfabacus 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ShelfabacusHost` class，`core/host/shelfabacus/ShelfabacusHost.kt:17`，文件 249 行 —— 书架柱顶板状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，板宽钳制、 承托余量折算与翘曲判定收口在本类，接线侧只能发事件不能
- `AbacusSpec` data class，`core/host/shelfabacus/ShelfabacusModel.kt:14`，文件 73 行 —— 顶板规格（不可变，外部只读）。 @property plateSpanMm 顶板边长（mm），钳到 [80, 400]（判据①）。 @pro
- `AbacusState` data class，`core/host/shelfabacus/ShelfabacusModel.kt:26`，文件 73 行 —— 顶板状态快照（不可变，外部只读）。 @property spec 当前顶板规格；未设板宽时边长恒 0、出檐 0（判据⑥ Empty 口径）。
- `ShelfabacusEvent` sealed interface，`core/host/shelfabacus/ShelfabacusModel.kt:33`，文件 73 行 —— 事件封闭集合：书架柱顶板发动作，承托规则收口在 [ShelfabacusHost]。 *
- `ShelfabacusMark` enum class，`core/host/shelfabacus/ShelfabacusModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  翘曲  同参幂等  空态拒入  非有限输入进 Failed。 *
- `ShelfabacusStage` enum class，`core/host/shelfabacus/ShelfabacusModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  warped） Empty（未设板宽） Failed。 *
- `ShelfabacusStats` data class，`core/host/shelfabacus/ShelfabacusStats.kt:12`，文件 36 行 —— 书架柱顶板统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapsh
