# core / host/readingstatschart 类清单（机检）

类 8 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ReadingStatsChartHost` class，`core/host/readingstatschart/ReadingStatsChartHost.kt:25`，文件 201 行 —— 阅读时长统计图迁移器（纯 JVM，可单测）。 迁移要点（对应派单判据）： - 桶数按档位：WEEK 7  MONTH 30  YEAR 12
- `RangeKind` enum class，`core/host/readingstatschart/ReadingStatsChartModel.kt:20`，文件 97 行 —— 统计范围档位：周  月  年。 *
- `DayReading` data class，`core/host/readingstatschart/ReadingStatsChartModel.kt:32`，文件 97 行 —— 单日阅读记录。 @property dayIndex 范围起点内的序号（周 0..6  月 0..29  年 0..365）。 @prope
- `ChartState` data class，`core/host/readingstatschart/ReadingStatsChartModel.kt:45`，文件 97 行 —— 图表快照（不可变，外部只读）。 @property range 当前档位。 @property points 聚合后的桶序列，长度恒等于 [
- `ChartEvent` sealed interface，`core/host/readingstatschart/ReadingStatsChartModel.kt:64`，文件 97 行 —— 图表事件封闭集合：迁移规则收口在 [ReadingStatsChartHost]。 *
- `ChartStage` enum class，`core/host/readingstatschart/ReadingStatsChartModel.kt:80`，文件 97 行 —— 宿主显式状态：Ready  Degraded(有 invalid 或 padded)  Empty  Failed。 *
- `ChartMark` enum class，`core/host/readingstatschart/ReadingStatsChartModel.kt:88`，文件 97 行 —— 最近一次事件的处置标记，供观测打点与单测断言。 *
- `ReadingStatsChartStats` data class，`core/host/readingstatschart/ReadingStatsChartStats.kt:16`，文件 42 行 —— 阅读时长统计图统计只读快照（累计计数，不参与状态判定）。 口径（对齐三包统计契约，按本包取子集）： - 事件总数 = Host 收到的每一条
