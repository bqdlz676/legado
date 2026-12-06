# core / host/shelfcoverflow 类清单（机检）

类 8 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ShelfCoverFlowHost` class，`core/host/shelfcoverflow/ShelfCoverFlowHost.kt:21`，文件 203 行 —— 书架封面流布局状态机迁移器（纯 JVM，可单测）。 迁移要点（对应派单判据）： - 列数只允许 2  3，其它值回落三列并计 invalid
- `ColumnCount` enum class，`core/host/shelfcoverflow/ShelfCoverFlowModel.kt:9`，文件 90 行 —— 列数档位：两列  三列。 *
- `CoverItem` data class，`core/host/shelfcoverflow/ShelfCoverFlowModel.kt:21`，文件 90 行 —— 封面条目。 @property id 条目稳定标识，切列数时据此锚定首个可见项。 @property title 条目标题。 @proper
- `CoverState` data class，`core/host/shelfcoverflow/ShelfCoverFlowModel.kt:34`，文件 90 行 —— 封面流布局快照（不可变，外部只读）。 @property items 当前条目列表；占位条目仍保留在列表中占格位。 @property co
- `CoverFlowEvent` sealed interface，`core/host/shelfcoverflow/ShelfCoverFlowModel.kt:41`，文件 90 行 —— 事件封闭集合：视觉侧发动作，迁移规则收口在 [ShelfCoverFlowHost]。 *
- `CoverMark` enum class，`core/host/shelfcoverflow/ShelfCoverFlowModel.kt:56`，文件 90 行 —— 本包内收口标记：最近一条事件的处置结果。 *
- `CoverStage` enum class，`core/host/shelfcoverflow/ShelfCoverFlowModel.kt:84`，文件 90 行 —— 宿主显式状态。 - [Ready] 常规； - [Degraded] 有封面缺失占位； - [Empty] 未加载  空表； - [Fail
- `ShelfCoverFlowStats` data class，`core/host/shelfcoverflow/ShelfCoverFlowStats.kt:11`，文件 35 行 —— 书架封面流统计快照（只读累计，不参与状态判定）。 口径：事件总数 = Host 收到的每一条事件；拒数 = 数据缺失被拒收的次数； 非法数 
