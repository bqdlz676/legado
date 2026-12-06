# core / reading/model 类清单（机检）

类 4 个，跨文件 4 个，其中简单类名在他处另有同名 1 个。

- `ChapterRef` data class，`core/reading/model/ChapterRef.kt:15`，文件 34 行 ⚠同名3处 —— 章节只读引用：章序号、标题、全书字符偏移半开区间 `[startOffset, endOffset)`。 半开口径与排版分页对齐：左端点属于
- `ReadingBookmark` data class，`core/reading/model/ReadingBookmark.kt:16`，文件 23 行 —— 书签快照：挂在「章号 + 章内偏移」上的一条笔记。 时间口径：[createdAt] 一律由上层入参（`nowMs: Long`）传入，本层
- `ReadingPosition` data class，`core/reading/model/ReadingPosition.kt:14`，文件 45 行 —— 阅读位置：章号 + 章内字符偏移 + 全书进度百分比。 三层定位各管一段：[chapterIndex] 选章、[charOffset] 定位
- `ReadingSettings` data class，`core/reading/model/ReadingSettings.kt:16`，文件 33 行 —— 阅读排版偏好：字号倍率、行距、两端对齐、主题槽位、保持常亮。 本类只存偏好快照，不触碰视图  主题资源；主题用槽位 id（如 `silkIn
