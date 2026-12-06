# core / host/notepanel 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 2 个。

- `NotePanelHost` class，`core/host/notepanel/NotePanelHost.kt:22`，文件 171 行 —— 笔记面板迁移器（纯 JVM，可单测）。 迁移要点（对应派单判据）： - [NotePanelEvent.Jump] 产出 jumpTarge
- `NoteEntry` data class，`core/host/notepanel/NotePanelModel.kt:19`，文件 82 行 ⚠同名2处 —— 单条笔记。 @property id 条目唯一标识。 @property chapterIndex 所属章节序号。 @property ch
- `NotePanelState` data class，`core/host/notepanel/NotePanelModel.kt:33`，文件 82 行 —— 笔记面板快照（不可变）。 @property entries 当前条目表（已排序、已合并重复偏移）。 @property selectedI
- `NotePanelEvent` sealed interface，`core/host/notepanel/NotePanelModel.kt:40`，文件 82 行 —— 事件封闭集合：动作只经此进入 Host，不允许外部就地改 [NotePanelState]。 *
- `NoteMark` enum class，`core/host/notepanel/NotePanelModel.kt:61`，文件 82 行 ⚠同名2处 —— 事件处置标记：最近一次事件被 Host 如何收口。 *
- `NoteStage` enum class，`core/host/notepanel/NotePanelModel.kt:76`，文件 82 行 —— 宿主显式状态：Ready  Degraded（有重复偏移已合并） Empty（无条目） Failed（数据缺失且已有数据）。 *
- `NotePanelStats` data class，`core/host/notepanel/NotePanelStats.kt:15`，文件 37 行 —— 笔记面板统计快照（只读累计，不参与状态判定）。 口径（本包子集）： - eventTotal：Host 收到的每一条事件； - reject
