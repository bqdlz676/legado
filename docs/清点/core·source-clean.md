# core / source/clean 类清单（机检）

类 4 个，跨文件 4 个，其中简单类名在他处另有同名 0 个。

- `AdFilter` class，`core/source/clean/AdFilter.kt:18`，文件 40 行 —— 广告行过滤器：子串命中 + 短行无汉字兜底（纯字符串判定，纯 JVM）。 〔判定口径〕一行被判为广告行（应丢弃）当且仅当满足任一： - 命中
- `ChapterText` data class，`core/source/clean/ChapterText.kt:9`，文件 44 行 —— 章节文本快照：标题 + 正文（纯数据，不含平台类型、不含 IO 句柄）。 @param title 章节标题，已去首尾空白与全角空格 @pa
- `DuplicateLineRemover` object，`core/source/clean/DuplicateLineRemover.kt:14`，文件 30 行 —— 相邻重复行合并器（纯列表处理，纯 JVM）。 〔为什么只去重相邻、不做全局去重〕正文里同一句对白、同一句定场诗在不同章节反复出现 是正常行文
- `TextCleaner` object，`core/source/clean/TextCleaner.kt:21`，文件 60 行 —— 正文纯文本清洗器（纯字符串处理，纯 JVM）。 〔为什么不实现 HTML 解析器〕本层面向的是「书源已摘出的正文片段」做去噪，不需要 DOM
