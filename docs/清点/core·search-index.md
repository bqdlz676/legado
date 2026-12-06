# core / search/index 类清单（机检）

类 5 个，跨文件 4 个，其中简单类名在他处另有同名 1 个。

- `IndexStats` data class，`core/search/index/IndexStats.kt:10`，文件 56 行 ⚠同名2处 —— 索引计数只读快照：文档数  词项数  postings 条数。 @param docs 已索引文档数 @param terms 词典中不同词
- `IndexStatsRecorder` class，`core/search/index/IndexStats.kt:33`，文件 56 行 —— 索引计数累加器：bump 逐次上报增量，snapshot 冻结一帧只读快照，merge 与另一快照 合并。 〔为什么是 monoid〕计数只
- `InvertedIndex` class，`core/search/index/InvertedIndex.kt:17`，文件 47 行 —— 纯内存倒排表：词项 → 命中文档 id 集合（纯 JVM，无 IO、无协程、无平台类型）。 〔内部结构〕`MutableMap<String
- `SearchDoc` data class，`core/search/index/SearchDoc.kt:15`，文件 21 行 —— 一条可被全库检索的文档（纯数据载体，零平台依赖）。 〔字段口径〕 - [id]：文档全局唯一标识；倒排索引按它挂 postings，召回去重
- `Tokenizer` object，`core/search/index/Tokenizer.kt:24`，文件 108 行 —— 检索分词纯函数（纯 JVM，不依赖任何分词库、词典或网络）。 〔为什么中文用「相邻二字滑窗 + 单字」〕 中文没有空格分词边界，又不允许引入
