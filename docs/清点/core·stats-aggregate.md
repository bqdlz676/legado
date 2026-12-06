# core / stats/aggregate 类清单（机检）

类 4 个，跨文件 4 个，其中简单类名在他处另有同名 0 个。

- `DailyRollup` object，`core/stats/aggregate/DailyRollup.kt:20`，文件 87 行 —— 日桶归并：把阅读区间按自然日切片汇总成 [DailyBucket] 列表。 为什么跨天按毫秒切片：一条区间可能跨过零点（深夜读到凌晨），整段
- `SpanAggregator` class，`core/stats/aggregate/SpanAggregator.kt:17`，文件 55 行 —— 阅读区间归并器：把陆续上报的区间去重合并成一段段连续阅读记录。 合并口径：新书入表后逐条与已存区间比对，同书且空当 ≤ 60 秒（默认）即并
- `StreakCounter` object，`core/stats/aggregate/StreakCounter.kt:16`，文件 41 行 —— 连续阅读天数计数器。 口径：日桶按 [DailyBucket.dayIndex] 升序后逐段扫描；当日分钟数 > 0 记为活跃，相邻日序 差
- `SummaryBuilder` object，`core/stats/aggregate/SummaryBuilder.kt:16`，文件 38 行 —— 日桶列表 → [StatsSummary] 摘要组装器。 汇总口径：总分钟数  总字数逐项求和；单日最高分钟数取各日桶最大值（空表为 0）；
