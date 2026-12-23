# core / host/shelfacroterion 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ShelfacroterionHost` class，`core/host/shelfacroterion/ShelfacroterionHost.kt:18`，文件 249 行 —— 山花顶饰状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，高度  宽度钳制、 檐口收束力折算与失衡判定收口在本类，接线侧只能发
- `AcroterionSpec` data class，`core/host/shelfacroterion/ShelfacroterionModel.kt:15`，文件 74 行 —— 山花顶饰规格（不可变，外部只读）。 @property heightMm 顶饰高度（毫米），钳到 [20, 600]（判据①）。 @prop
- `AcroterionState` data class，`core/host/shelfacroterion/ShelfacroterionModel.kt:27`，文件 74 行 —— 山花顶饰状态快照（不可变，外部只读）。 @property spec 当前规格；未设高度时高度恒取下限、宽度恒取下限（判据⑥ Empty 口
- `ShelfacroterionEvent` sealed interface，`core/host/shelfacroterion/ShelfacroterionModel.kt:34`，文件 74 行 —— 事件封闭集合：山花顶饰发动作，高度  宽度规则收口在 [ShelfacroterionHost]。 *
- `ShelfacroterionMark` enum class，`core/host/shelfacroterion/ShelfacroterionModel.kt:47`，文件 74 行 —— 本包内收口标记：常规接受  越界钳制  失衡  同参幂等  空态拒入  非有限输入进 Failed。 *
- `ShelfacroterionStage` enum class，`core/host/shelfacroterion/ShelfacroterionModel.kt:68`，文件 74 行 —— 宿主四态：Ready  Degraded（有 clamped  unbalanced） Empty（未设高度） Failed。 *
- `ShelfacroterionStats` data class，`core/host/shelfacroterion/ShelfacroterionStats.kt:12`，文件 36 行 —— 山花顶饰统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapsho
