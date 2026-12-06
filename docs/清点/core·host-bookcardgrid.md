# core / host/bookcardgrid 类清单（机检）

类 8 个，跨文件 3 个，其中简单类名在他处另有同名 3 个。

- `BookCardGridHost` class，`core/host/bookcardgrid/BookCardGridHost.kt:25`，文件 200 行 —— 书架卡片网格状态机迁移器（纯 JVM，可单测）。 迁移要点（对应派单判据）： - 判据①：spanCount 按宽度与档位推导（COMPAC
- `CardSize` enum class，`core/host/bookcardgrid/BookCardGridModel.kt:4`，文件 95 行 —— 卡片尺寸档位：紧凑  常规  大卡。 *
- `CardItem` data class，`core/host/bookcardgrid/BookCardGridModel.kt:18`，文件 95 行 —— 书架卡片条目（不可变）。 @property id 条目唯一标识。 @property title 书名；null 或空白由面板兜底为「未知
- `GridState` data class，`core/host/bookcardgrid/BookCardGridModel.kt:33`，文件 95 行 ⚠同名2处 —— 网格快照（不可变，外部只读）。 @property items 当前条目（原始值，兜底文案在展示侧解析）。 @property size 当
- `GridEvent` sealed interface，`core/host/bookcardgrid/BookCardGridModel.kt:41`，文件 95 行 —— 事件封闭集合：视觉侧发动作，迁移规则收口在 [BookCardGridHost]。 *
- `GridMark` enum class，`core/host/bookcardgrid/BookCardGridModel.kt:59`，文件 95 行 ⚠同名2处 —— 本包内收口标记：最近一条事件的处置结果。 *
- `GridStage` enum class，`core/host/bookcardgrid/BookCardGridModel.kt:89`，文件 95 行 ⚠同名2处 —— 宿主显式状态： - [Ready] 常规； - [Degraded] 出现过兜底或钳制； - [Empty] 空表； - [Failed] 
- `BookCardGridStats` data class，`core/host/bookcardgrid/BookCardGridStats.kt:11`，文件 37 行 —— 书架网格统计快照（只读累计，不参与状态判定）。 口径：事件总数 = Host 收到的每一条事件；拒数 = 宽度非法等被拒收次数； 非法数本包
