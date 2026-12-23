# core / host/booksummary 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `BookSummaryHost` class，`core/host/booksummary/BookSummaryHost.kt:28`，文件 179 行 —— 书籍摘要状态机迁移器（纯 JVM，可单测）。 迁移要点（对应派单判据）： - 简介超 [ABSTRACT_MAX_LEN] 字截断并补省略号
- `SummaryMeta` data class，`core/host/booksummary/BookSummaryModel.kt:27`，文件 100 行 —— 书籍元信息（规范化后的快照；非法字段已由 Host 回落到合法值）。 @property title 书名，原样保留，不做空白兜底。 @pr
- `SummaryState` data class，`core/host/booksummary/BookSummaryModel.kt:41`，文件 100 行 —— 摘要状态快照（不可变，外部只读）。 @property meta 当前书籍元信息；null 表示尚未载入任何书籍。 @property ab
- `BookSummaryEvent` sealed interface，`core/host/booksummary/BookSummaryModel.kt:54`，文件 100 行 —— 摘要事件封闭集合：迁移规则收口在 [BookSummaryHost]。 *
- `BookSummaryMark` enum class，`core/host/booksummary/BookSummaryModel.kt:73`，文件 100 行 —— 最近一次事件的处置标记，供观测打点与单测断言。 *
- `BookSummaryStage` enum class，`core/host/booksummary/BookSummaryModel.kt:82`，文件 100 行 —— 宿主显式状态：[Ready] 正常；[Degraded] 有截断  空白  非法回落；[Empty] 无 meta；[Failed] 失败预
- `BookSummaryStats` data class，`core/host/booksummary/BookSummaryStats.kt:15`，文件 39 行 —— 摘要统计只读快照（累计计数，不参与状态判定）。 口径（对齐三包统计契约，按本包取子集）： - 事件总数 = Host 收到的每一条事件； -
