# core / host/markbatch 类清单（机检）

类 5 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `MarkBatchHost` class，`core/host/markbatch/MarkBatchHost.kt:15`，文件 112 行 —— 书签批量操作迁移器（纯 JVM，可单测；无 IO  协程  日志  随机  平台类型）。 迁移要点（对应派单判据）： - [load] 按 
- `BatchItem` data class，`core/host/markbatch/MarkBatchModel.kt:21`，文件 59 行 —— 批量候选条目：一段被圈选的书签字。 @property bookId 所属书籍唯一标识。 @property chapterIndex 所在
- `BatchOp` sealed interface，`core/host/markbatch/MarkBatchModel.kt:32`，文件 59 行 —— 批量动作封闭集合：视觉侧发动作，迁移规则收口在 [MarkBatchHost]。
- `BatchStatsSnapshot` data class，`core/host/markbatch/MarkBatchStats.kt:12`，文件 69 行 —— 批量操作统计只读快照（不可变，外部只读；为什么：快照与累计计数分离， 换副本不改原值，避免壳层观测读到中途态）。 @property loa
- `MarkBatchStats` data class，`core/host/markbatch/MarkBatchStats.kt:29`，文件 69 行 —— 书签批量统计计数（计数型 monoid，为什么这样做：累计计数与状态判定分离， Host 迁移不读统计；适用条件：后续壳层接线观测打点只消费
