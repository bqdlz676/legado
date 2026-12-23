# core / search/service 类清单（机检）

类 4 个，跨文件 3 个，其中简单类名在他处另有同名 1 个。

- `SearchAnalytics` data class，`core/search/service/SearchAnalytics.kt:10`，文件 56 行 —— 检索统计只读快照：查询次数  命中总条数  零结果次数。 @param queries 发起的检索次数 @param hits 累计命中条数
- `SearchAnalyticsRecorder` class，`core/search/service/SearchAnalytics.kt:30`，文件 56 行 —— 检索统计累加器：bump 逐次上报，snapshot 冻结快照，merge 合并两份计数。 〔monoid 性质〕合并只做分量相加，满足结合
- `SearchHistory` class，`core/search/service/SearchHistory.kt:15`，文件 43 行 ⚠同名2处 —— 检索历史：最近优先的有容量去重队列（纯内存，无 IO、无持久化）。 〔口径〕 - [push]：先去掉同名旧记录，再插到最前；重复搜索同一句
- `SearchService` class，`core/search/service/SearchService.kt:25`，文件 92 行 —— 全库检索门面：索引挂接 + 查询求值 + 打分排名 + 结果出 [SearchHit]。 〔分工边界〕本件只串链路：解析语法树、求值召回、打
