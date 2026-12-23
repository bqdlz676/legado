# core / host/chapterlistpane 类清单（机检）

类 8 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ChapterListPaneHost` class，`core/host/chapterlistpane/ChapterListPaneHost.kt:25`，文件 178 行 —— 章节列表面板状态机迁移器（纯 JVM，可单测）。 职责：接收 [PaneEvent]，依据本包冻结的迁移规则产出下一个 [PaneState
- `ChapterMark` enum class，`core/host/chapterlistpane/ChapterListPaneModel.kt:14`，文件 92 行 —— 单行章节标记：[NONE] 未标记；[READ] 已读；[CURRENT] 当前章节（优先于 READ）； [BOOKMARKED] 书签。
- `ChapterRow` data class，`core/host/chapterlistpane/ChapterListPaneModel.kt:28`，文件 92 行 —— 目录行。 @property index 源顺序下的章节索引（与展示顺序无关）。 @property title 章节标题。 @proper
- `PaneState` data class，`core/host/chapterlistpane/ChapterListPaneModel.kt:41`，文件 92 行 —— 面板快照。 @property rows 源顺序目录行；[reversed] 只影响展示顺序，不改 index 语义。 @property 
- `PaneEvent` sealed interface，`core/host/chapterlistpane/ChapterListPaneModel.kt:50`，文件 92 行 —— 事件封闭集合：视觉侧只发动作，Host 只认这一集合，外部不得就地改状态。
- `PaneMark` enum class，`core/host/chapterlistpane/ChapterListPaneModel.kt:75`，文件 92 行 —— 最近一次事件被 Host 如何处置。 [PLAIN] 常规通过；[REJECTED] 索引越界被驳回；[PRIORITY] 当前行 READ
- `PaneStage` enum class，`core/host/chapterlistpane/ChapterListPaneModel.kt:86`，文件 92 行 —— 宿主四态：必须显式落态。 [Ready] 常规；[Degraded] 曾有越界驳回；[Empty] 无目录数据；[Failed] 数据缺失并
- `ChapterListPaneStats` data class，`core/host/chapterlistpane/ChapterListPaneStats.kt:10`，文件 30 行 —— 章节列表面板统计快照（只读累计，不参与状态判定）。 口径：事件总数 = Host 收到的全部事件；拒数 = Jump  MarkRead 索
