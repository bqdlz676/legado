# core / host/shelfglow 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ShelfglowHost` class，`core/host/shelfglow/ShelfglowHost.kt:24`，文件 132 行 —— 书架柔光状态机迁移器（纯 JVM，可单测）。 职责：接收 [ShelfglowEvent]，依据本包冻结的迁移规则产出下一个 [Shelfg
- `GlowSpot` data class，`core/host/shelfglow/ShelfglowModel.kt:16`，文件 68 行 —— 单个背板光斑。 @property index 光斑对应书序下标。 @property radius 柔光半径，全书架统一恒为 1.0（判据
- `ShelfglowState` data class，`core/host/shelfglow/ShelfglowModel.kt:28`，文件 68 行 —— 书架柔光状态快照（不可变，外部只读）。 @property spots 当前背板光斑序列；无书时为空。 @property selected
- `ShelfglowEvent` sealed interface，`core/host/shelfglow/ShelfglowModel.kt:34`，文件 68 行 —— 事件封闭集合：视觉侧只发事件，衰减  钳制  重算规则收口在 [ShelfglowHost]。 *
- `ShelfglowMark` enum class，`core/host/shelfglow/ShelfglowModel.kt:47`，文件 68 行 —— 本包内收口标记：常规接受  强度钳制  选中切换全量重算  越界输入拒入。 *
- `ShelfglowStage` enum class，`core/host/shelfglow/ShelfglowModel.kt:62`，文件 68 行 —— 宿主四态：Ready  Degraded（有 clamped  reflowed） Empty（无书） Failed。 *
- `ShelfglowStats` data class，`core/host/shelfglow/ShelfglowStats.kt:10`，文件 30 行 —— 书架柔光统计快照（只读累计，不参与状态判定）。 口径：eventTotal = Host 收到的事件总数；rejectedCount = c
