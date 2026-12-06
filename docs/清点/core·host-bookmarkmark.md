# core / host/bookmarkmark 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 2 个。

- `BookmarkMarkHost` class，`core/host/bookmarkmark/BookmarkMarkHost.kt:21`，文件 208 行 —— 书签增删状态机迁移器（纯 JVM，可单测）。 迁移要点（对应派单 §4 判据）： - 默认上限 [DEFAULT_MAX]；达上限后 Add
- `Bookmark` data class，`core/host/bookmarkmark/BookmarkMarkModel.kt:16`，文件 67 行 ⚠同名2处 —— 书签记录。 @property id 书签唯一标识。 @property chapterIndex 所在章节全量下标。 @property 
- `MarkState` data class，`core/host/bookmarkmark/BookmarkMarkModel.kt:29`，文件 67 行 ⚠同名2处 —— 书签快照（不可变，外部只读）。 @property bookmarks 按 (chapterIndex, offset, id) 确定性排序
- `MarkEvent` sealed interface，`core/host/bookmarkmark/BookmarkMarkModel.kt:35`，文件 67 行 —— 事件封闭集合：视觉侧发动作，迁移规则收口在 [BookmarkMarkHost]。 *
- `MarkMark` enum class，`core/host/bookmarkmark/BookmarkMarkModel.kt:56`，文件 67 行 —— 本包内收口标记。[PLAIN] 常规；[REJECTED] 达上限被拒；[INVALID] 目标不存在；[CLAMPED] 备注被截断；[D
- `MarkStage` enum class，`core/host/bookmarkmark/BookmarkMarkModel.kt:61`，文件 67 行 —— 宿主四态：[Ready] 常规；[Degraded] 有重复已合并；[Empty] 零书签；[Failed] 数据缺失。
- `BookmarkMarkStats` data class，`core/host/bookmarkmark/BookmarkMarkStats.kt:11`，文件 35 行 —— 书签增删统计快照（只读累计，不参与状态判定）。 口径：eventTotal = Host 收到的每一条事件；rejectedCount = 
