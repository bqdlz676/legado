# core / core/source 类清单（机检）

类 11 个，跨文件 11 个，其中简单类名在他处另有同名 0 个。

- `AdFilter` class，`core/source/clean/AdFilter.kt:18`，文件 40 行 —— 广告行过滤器：子串命中 + 短行无汉字兜底（纯字符串判定，纯 JVM）。 〔判定口径〕一行被判为广告行（应丢弃）当且仅当满足任一： - 命中
- `ChapterText` data class，`core/source/clean/ChapterText.kt:9`，文件 44 行 —— 章节文本快照：标题 + 正文（纯数据，不含平台类型、不含 IO 句柄）。 @param title 章节标题，已去首尾空白与全角空格 @pa
- `DuplicateLineRemover` object，`core/source/clean/DuplicateLineRemover.kt:14`，文件 30 行 —— 相邻重复行合并器（纯列表处理，纯 JVM）。 〔为什么只去重相邻、不做全局去重〕正文里同一句对白、同一句定场诗在不同章节反复出现 是正常行文
- `TextCleaner` object，`core/source/clean/TextCleaner.kt:21`，文件 60 行 —— 正文纯文本清洗器（纯字符串处理，纯 JVM）。 〔为什么不实现 HTML 解析器〕本层面向的是「书源已摘出的正文片段」做去噪，不需要 DOM
- `ChapterDedup` object，`core/source/merge/ChapterDedup.kt:18`，文件 38 行 —— 按正文内容去重器（纯列表处理，纯 JVM）。 〔判定口径〕取每章正文前 [sampleLen] 个字作指纹：指纹相同即视为同一章，保留首次出
- `ChapterMerge` object，`core/source/merge/ChapterMerge.kt:19`，文件 56 行 —— 章节合并器：同名章节归并 + 相邻同标题正文拼接（纯列表处理，纯 JVM）。 〔两条口径，按位置关系区分〕 - **相邻同标题**：连续两章
- `SourceHealth` data class，`core/source/merge/SourceHealth.kt:14`，文件 38 行 —— 书源健康度快照（纯数值，纯 JVM）。 @param total 章节总数 @param degraded 规则链中降级为 [RuleExp
- `RuleExpr` sealed interface，`core/source/rule/RuleExpr.kt:15`，文件 83 行 —— 单步取数规则表达式（sealed 封闭四态）。 〔分工边界〕本层只做**规则表达**：把一条规则原文归类成带前缀的表达式并留存原文， **不
- `RuleStats` data class，`core/source/rule/RuleStats.kt:19`，文件 43 行 —— 规则计数单体（monoid）：正常解析步数 [parsed] 与降级 Literal 步数 [degraded] 的纯数值累加。 〔代数口径
- `SelectorChain` data class，`core/source/rule/SelectorChain.kt:12`，文件 41 行 —— 规则选择链：一条取数规则拆成多步表达式，按顺序串联（纯表达，不执行链式取值）。 〔分工边界〕本件只做 `>>` 切分、逐步 [parseEx
- `UrlTemplate` data class，`core/source/rule/UrlTemplate.kt:15`，文件 53 行 —— URL 模板：把 `{key}` 占位符按变量表展开为最终地址（纯字符串替换，纯 JVM）。 〔分工边界〕本件只做占位符替换与绝对地址判定，
