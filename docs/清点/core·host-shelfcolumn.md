# core / host/shelfcolumn 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 1 个。

- `ShelfcolumnHost` class，`core/host/shelfcolumn/ShelfcolumnHost.kt:25`，文件 263 行 —— 书架立柱状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，截面  层高钳制、 承重折算与双柱判定收口在本类，接线侧只能发事件不
- `ColumnSpec` data class，`core/host/shelfcolumn/ShelfcolumnModel.kt:14`，文件 73 行 ⚠同名2处 —— 立柱规格（不可变，外部只读）。 @property sectionMm 立柱截面边长（mm），钳到 [30, 200]（判据①）。 @pro
- `ColumnState` data class，`core/host/shelfcolumn/ShelfcolumnModel.kt:26`，文件 73 行 —— 立柱状态快照（不可变，外部只读）。 @property spec 当前立柱规格；未设截面时截面恒 0、层高 0（判据⑥ Empty 口径）。
- `ShelfcolumnEvent` sealed interface，`core/host/shelfcolumn/ShelfcolumnModel.kt:33`，文件 73 行 —— 事件封闭集合：书架立柱发动作，截面  层高规则收口在 [ShelfcolumnHost]。 *
- `ShelfcolumnMark` enum class，`core/host/shelfcolumn/ShelfcolumnModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  需双柱  同参幂等  空态拒入  非有限输入进 Failed。 *
- `ShelfcolumnStage` enum class，`core/host/shelfcolumn/ShelfcolumnModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  doubleColumn） Empty（未设截面） Failed。 *
- `ShelfcolumnStats` data class，`core/host/shelfcolumn/ShelfcolumnStats.kt:12`，文件 36 行 —— 书架立柱统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapsho
