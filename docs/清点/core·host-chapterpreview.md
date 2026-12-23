# core / host/chapterpreview 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ChapterPreviewHost` class，`core/host/chapterpreview/ChapterPreviewHost.kt:26`，文件 197 行 —— 章节预览状态机迁移器（纯 JVM，可单测）。 迁移要点（对应派单判据）： - 条目按 index 升序稳定排序，重复 index 保留先到者
- `PreviewEntry` data class，`core/host/chapterpreview/ChapterPreviewModel.kt:26`，文件 90 行 —— 单条章节预览。 @property index 章节序号，同一份清单内唯一。 @property title 章节标题；空白由 Host 兜
- `PreviewState` data class，`core/host/chapterpreview/ChapterPreviewModel.kt:38`，文件 90 行 —— 预览状态快照（不可变，外部只读）。 @property entries 已排序去重后的条目清单。 @property currentInde
- `ChapterPreviewEvent` sealed interface，`core/host/chapterpreview/ChapterPreviewModel.kt:50`，文件 90 行 —— 预览事件封闭集合：迁移规则收口在 [ChapterPreviewHost]。 *
- `ChapterPreviewMark` enum class，`core/host/chapterpreview/ChapterPreviewModel.kt:69`，文件 90 行 —— 最近一次事件的处置标记，供观测打点与单测断言。 *
- `ChapterPreviewStage` enum class，`core/host/chapterpreview/ChapterPreviewModel.kt:78`，文件 90 行 —— 宿主显式状态：[Ready] 正常；[Degraded] 有去重  兜底填充；[Empty] 无条目；[Failed] 失败预留。 *
- `ChapterPreviewStats` data class，`core/host/chapterpreview/ChapterPreviewStats.kt:14`，文件 38 行 —— 章节预览统计只读快照（累计计数，不参与状态判定）。 口径（对齐三包统计契约，按本包取子集）： - 事件总数 = Host 收到的每一条事件；
