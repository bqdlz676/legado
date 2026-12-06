# core / search/query 类清单（机检）

类 6 个，跨文件 4 个，其中简单类名在他处另有同名 3 个。

- `QueryEvaluator` class，`core/search/query/QueryEvaluator.kt:21`，文件 89 行 —— 查询求值器：语法树 → 命中文档 id 列表（纯内存，无 IO、无协程）。 〔为什么排序必须确定〕所有分支返回的 docId 都按字典序升序
- `Query` sealed interface，`core/search/query/QueryParser.kt:15`，文件 152 行 ⚠同名2处 —— 查询语法树（纯数据，零平台依赖）。 〔节点语义〕 - [Term]：普通词项，走倒排表 postings 召回； - [Phrase]：精确
- `QueryParser` object，`core/search/query/QueryParser.kt:46`，文件 152 行 —— 查询解析器：把检索框原始串编译成 [Query] 语法树。 〔语法〕 - `"…"`：双引号包裹为精确短语，引号内空白保留为短语的一部分； 
- `Scorer` object，`core/search/query/Scorer.kt:20`，文件 70 行 —— 相关度打分纯函数：不读索引、不持有可变状态，同一文档同一词项两次打分一致。 〔打分构成〕 1. **词频**：词项在正文中的出现次数 × [
- `SearchHit` data class，`core/search/query/SearchResult.kt:16`，文件 114 行 ⚠同名3处 —— 一条检索命中结果（纯数据载体）。 @param docId 命中文档 id，与倒排表键一致 @param bookId 归属书籍 id @p
- `Hit` private data class，`core/search/query/SearchResult.kt:60`，文件 114 行 ⚠同名6处 —— 首个命中：起始下标 + 命中词项长度；未命中返回 null。 *
