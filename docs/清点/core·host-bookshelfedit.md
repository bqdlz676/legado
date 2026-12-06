# core / host/bookshelfedit 类清单（机检）

类 8 个，跨文件 3 个，其中简单类名在他处另有同名 1 个。

- `BookshelfEditHost` class，`core/host/bookshelfedit/BookshelfEditHost.kt:22`，文件 199 行 —— 书架批量编辑迁移器（纯 JVM，可单测）。 迁移要点（对应派单判据）： - NONE 态下 [ShelfEditEvent.ToggleSe
- `EditMode` enum class，`core/host/bookshelfedit/BookshelfEditModel.kt:12`，文件 97 行 —— 编辑模式：NONE 浏览  SELECT 点选  MOVE 待搬组。 *
- `ShelfRow` data class，`core/host/bookshelfedit/BookshelfEditModel.kt:30`，文件 97 行 ⚠同名2处 —— 书架行。 @property id 行唯一标识。 @property title 书名，不参与判定。 @property groupId 所
- `EditState` data class，`core/host/bookshelfedit/BookshelfEditModel.kt:44`，文件 97 行 —— 编辑面板快照（不可变）。 @property mode 当前编辑模式。 @property selected 已勾选行 id 集合。 @pr
- `ShelfEditEvent` sealed interface，`core/host/bookshelfedit/BookshelfEditModel.kt:52`，文件 97 行 —— 事件封闭集合：动作只经此进入 Host，不允许外部就地改 [EditState]。 *
- `EditMark` enum class，`core/host/bookshelfedit/BookshelfEditModel.kt:76`，文件 97 行 —— 事件处置标记：最近一次事件被 Host 如何收口。 *
- `EditStage` enum class，`core/host/bookshelfedit/BookshelfEditModel.kt:91`，文件 97 行 —— 宿主显式状态：Ready  Degraded（全选有截断） Empty（无可编辑项） Failed（不可解释的坏状态）。 *
- `BookshelfEditStats` data class，`core/host/bookshelfedit/BookshelfEditStats.kt:15`，文件 37 行 —— 书架编辑统计快照（只读累计，不参与状态判定）。 口径（本包子集）： - eventTotal：Host 收到的每一条事件； - reject
