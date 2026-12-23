# core / host/searchresult 类清单（机检）

类 8 个，跨文件 3 个，其中简单类名在他处另有同名 2 个。

- `SearchResultHost` class，`core/host/searchresult/SearchResultHost.kt:23`，文件 201 行 —— 搜索结果分组与分页状态机迁移器（纯 JVM，可单测）。 迁移要点（对应派单 §3 判据）： - 组内按 (chapterIndex, off
- `Hit` data class，`core/host/searchresult/SearchResultModel.kt:16`，文件 95 行 ⚠同名6处 —— 单条命中。 @property bookId 所属书籍标识。 @property chapterIndex 章节序号；负值视为非法命中丢弃。
- `BookGroup` data class，`core/host/searchresult/SearchResultModel.kt:30`，文件 95 行 ⚠同名2处 —— 按书籍聚合的命中分组。 @property bookId 所属书籍标识。 @property title 书籍标题；标题缺失时回退为 boo
- `ResultState` data class，`core/host/searchresult/SearchResultModel.kt:45`，文件 95 行 —— 结果分页快照（不可变，外部只读）。 @property groups 确定序分组：命中数降序，同数按 bookId 字典序。 @proper
- `ResultEvent` sealed interface，`core/host/searchresult/SearchResultModel.kt:54`，文件 95 行 —— 结果链封闭事件集合：视觉侧发动作，收口规则落在 [SearchResultHost]。 *
- `ResultMark` enum class，`core/host/searchresult/SearchResultModel.kt:80`，文件 95 行 —— 本包内收口标记。 [PLAIN] 常规；[REJECTED] 翻页到底被拒；[INVALID] 命中非法被丢弃； [DEDUPED] 重复命
- `ResultStage` enum class，`core/host/searchresult/SearchResultModel.kt:89`，文件 95 行 —— 宿主四态：[Ready] 就绪；[Degraded] 存在被丢弃的非法命中；[Empty] 零命中；[Failed] 数据源报错。 *
- `SearchResultStats` data class，`core/host/searchresult/SearchResultStats.kt:10`，文件 34 行 —— 搜索结果统计快照（只读累计，不参与状态判定）。 口径：事件总数 = Host 收到的每一条事件；拒数 = 翻页到底被拒；非法数 = 章节序号
