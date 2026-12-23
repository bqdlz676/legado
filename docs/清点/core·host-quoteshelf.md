# core / host/quoteshelf 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `QuoteShelfHost` class，`core/host/quoteshelf/QuoteShelfHost.kt:22`，文件 235 行 —— 书摘架状态机迁移器（纯 JVM，可单测）。 迁移要点（对应派单 §2 判据）： - 去重按 `(bookId, chapterIndex, 
- `Quote` data class，`core/host/quoteshelf/QuoteShelfModel.kt:18`，文件 90 行 —— 一条书摘。 @property id 书摘唯一标识；同三键重复时以先到者为准。 @property bookId 所属书籍标识。 @prop
- `QuoteState` data class，`core/host/quoteshelf/QuoteShelfModel.kt:34`，文件 90 行 —— 书摘快照（不可变，外部只读）。 @property quotes 当前筛选后可见的书摘；原始全量列表保存在 Host 内部，清筛选即恢复。 
- `QuoteEvent` sealed interface，`core/host/quoteshelf/QuoteShelfModel.kt:41`，文件 90 行 —— 事件封闭集合：采集  筛选侧发动作，迁移规则收口在 [QuoteShelfHost]。 *
- `QuoteMark` enum class，`core/host/quoteshelf/QuoteShelfModel.kt:73`，文件 90 行 —— 本包内收口标记。 [PLAIN] 常规通过；[REJECTED] 空白文本被拒收；[INVALID] 目标不存在； [DEGRADED] 有
- `QuoteStage` enum class，`core/host/quoteshelf/QuoteShelfModel.kt:84`，文件 90 行 —— 宿主四态：[Ready] 常规；[Degraded] 有重复已合并或空文本已拒；[Empty] 零书摘 或筛选后零结果；[Failed] 数
- `QuoteShelfStats` data class，`core/host/quoteshelf/QuoteShelfStats.kt:11`，文件 35 行 —— 书摘架统计只读快照（累计计数，不参与状态判定）。 口径（对齐 §5 统计契约，按本包取子集）：eventTotal = Host 收到的每一
