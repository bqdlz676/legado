# core / source/merge 类清单（机检）

类 3 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ChapterDedup` object，`core/source/merge/ChapterDedup.kt:18`，文件 38 行 —— 按正文内容去重器（纯列表处理，纯 JVM）。 〔判定口径〕取每章正文前 [sampleLen] 个字作指纹：指纹相同即视为同一章，保留首次出
- `ChapterMerge` object，`core/source/merge/ChapterMerge.kt:19`，文件 56 行 —— 章节合并器：同名章节归并 + 相邻同标题正文拼接（纯列表处理，纯 JVM）。 〔两条口径，按位置关系区分〕 - **相邻同标题**：连续两章
- `SourceHealth` data class，`core/source/merge/SourceHealth.kt:14`，文件 38 行 —— 书源健康度快照（纯数值，纯 JVM）。 @param total 章节总数 @param degraded 规则链中降级为 [RuleExp
