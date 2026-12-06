# core / host/shelfhelix 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ShelfhelixHost` class，`core/host/shelfhelix/ShelfhelixHost.kt:23`，文件 252 行 —— 涡卷饰状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，螺距  卷数钳制、 缠绕密度折算与纠缠判定收口在本类，接线侧只能发事件
- `HelixSpec` data class，`core/host/shelfhelix/ShelfhelixModel.kt:14`，文件 73 行 —— 涡卷饰规格（不可变，外部只读）。 @property pitchMm 螺距（毫米），钳到 [2, 40]（判据①）。 @property t
- `HelixState` data class，`core/host/shelfhelix/ShelfhelixModel.kt:26`，文件 73 行 —— 涡卷饰状态快照（不可变，外部只读）。 @property spec 当前涡卷饰规格；未设螺距时螺距恒 2、卷数恒 1（判据⑥ Empty 口
- `ShelfhelixEvent` sealed interface，`core/host/shelfhelix/ShelfhelixModel.kt:33`，文件 73 行 —— 事件封闭集合：涡卷饰发动作，螺距  卷数规则收口在 [ShelfhelixHost]。 *
- `ShelfhelixMark` enum class，`core/host/shelfhelix/ShelfhelixModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  纠缠  同参幂等  空态拒入  非有限输入进 Failed。 *
- `ShelfhelixStage` enum class，`core/host/shelfhelix/ShelfhelixModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  tangled） Empty（未设螺距） Failed。 *
- `ShelfhelixStats` data class，`core/host/shelfhelix/ShelfhelixStats.kt:12`，文件 36 行 —— 涡卷饰统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapshot
