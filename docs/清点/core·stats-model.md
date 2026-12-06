# core / stats/model 类清单（机检）

类 5 个，跨文件 4 个，其中简单类名在他处另有同名 0 个。

- `DailyBucket` data class，`core/stats/model/DailyBucket.kt:14`，文件 41 行 —— 单日阅读聚合桶（不可变纯数据）。 日序 [dayIndex] 是纯序数（自纪元起的天数，由毫秒数整除日长得来），本层不把它渲染成 年月日；时
- `MilestoneKind` enum class，`core/stats/model/Milestone.kt:6`，文件 37 行 —— 里程碑类别。仅标注口径与阈值对照，不承担视图文案；文案、勋章图标归表现层另单。
- `Milestone` data class，`core/stats/model/Milestone.kt:31`，文件 37 行 —— 一条里程碑（不可变纯数据）。 未达成时 [reachedAtMs] 为 `null`；达成后才回填达成时刻。时刻由上层摘要裁决时入参注入， 
- `ReadingSpan` data class，`core/stats/model/ReadingSpan.kt:14`，文件 48 行 —— 一条阅读区间（不可变纯数据；聚合层只读它，不就地改字段）。 为什么不读系统钟：起点  终点一律由上层入参注入，本件不调 `System.cu
- `StatsSummary` data class，`core/stats/model/StatsSummary.kt:15`，文件 22 行 —— 阅读统计摘要（不可变纯数据）。由聚合层从日桶汇总得出，作为里程碑引擎的唯一输入快照。 字段全部是已算好的标量：本摘要不持有区间列表、不读时钟
