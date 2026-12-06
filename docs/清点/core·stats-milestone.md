# core / stats/milestone 类清单（机检）

类 6 个，跨文件 4 个，其中简单类名在他处另有同名 1 个。

- `Metric` enum class，`core/stats/milestone/ChartSeries.kt:8`，文件 54 行 ⚠同名2处 —— 图表指标口径：分钟数或字数。仅标注取哪一列，不决定图表样式。
- `ChartPoint` data class，`core/stats/milestone/ChartSeries.kt:19`，文件 54 行 —— 图表单点（不可变）。 @param dayIndex 日序数；序列内相邻点日序差恒为 1（缺日补零），保证横轴等距。 @param valu
- `ChartSeries` object，`core/stats/milestone/ChartSeries.kt:30`，文件 54 行 —— 日桶列表 → 等距图表序列。 缺日补零：从最早有阅读的日序到最晚日序逐日取点，中间没有日桶的日子补 0；不把缺日 跳过，否则折线横轴不等距、
- `MilestoneCatalog` object，`core/stats/milestone/MilestoneCatalog.kt:17`，文件 44 行 —— 里程碑阈值目录：四类口径各三档，未达成时 [Milestone.reachedAtMs] 一律为 `null`。 阈值表（单位随类别）： -
- `MilestoneEngine` class，`core/stats/milestone/MilestoneEngine.kt:21`，文件 49 行 —— 里程碑裁决引擎：对照目录与摘要快照，标出刚达成的里程碑。 为什么幂等：裁决是纯映射，不就地改目录、不记内部状态。已达成条目（[Milesto
- `StatsExport` object，`core/stats/milestone/StatsExport.kt:11`，文件 53 行 —— 统计结果导出：CSV 与 Markdown 表格两种纯文本形态。 导出只做格式化，不碰 IO（写文件、挂网络归上层）；字段全是整数，天然不含
