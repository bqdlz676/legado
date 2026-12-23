# core / reading/session 类清单（机检）

类 4 个，跨文件 4 个，其中简单类名在他处另有同名 0 个。

- `ChapterIndex` class，`core/reading/session/ChapterIndex.kt:14`，文件 61 行 —— 章表只读索引：按全书字符偏移定位章节，供会话推进  进度换算复用。 章表约定按 [ChapterRef.startOffset] 升序排列；
- `ReadingSession` class，`core/reading/session/ReadingSession.kt:18`，文件 88 行 —— 阅读会话：持有当前位置，提供翻章、定位、页内推进的纯状态机。 〔为什么以章为推进边界〕字号、行距、两端对齐一变，章内分页线就整体漂移；而章号
- `SessionHistory` class，`core/reading/session/SessionHistory.kt:14`，文件 42 行 —— 会话位置环形历史：记录最近翻过的阅读位置，支持回退一页。 容量满了丢最旧一条，保留最近 [capacity] 条；只存位置快照，不做跨章合并
- `SessionTimeline` class，`core/reading/session/SessionTimeline.kt:16`，文件 61 行 —— 阅读时长时间线：按入参时间戳累计有效阅读时长，空闲超过窗口不计入。 〔为什么不读系统钟〕时长统计必须可离线、可重放、可在测试里固定时间戳断言
