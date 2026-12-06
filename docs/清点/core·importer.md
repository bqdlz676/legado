# core / importer 类清单（机检）

类 2 个，跨文件 2 个，其中简单类名在他处另有同名 0 个。

- `ChapterSplitRules` object，`core/importer/ChapterSplitRules.kt:19`，文件 311 行 —— 导入切章规则内核（纯规则，零平台依赖）。 为什么归 core：纯文本全书导入时「哪些行是章节标题、在哪一行切开」是纯字符串与 拓扑判定，不碰
- `ImportChunkPlanner` object，`core/importer/ImportChunkPlanner.kt:18`，文件 437 行 —— 书籍导入「分块推进与失败续跑裁决」纯规则内核（零平台依赖）。 为什么归 core：切块、已完成  失败分流、本次调度序列、双口径进度、中断续
