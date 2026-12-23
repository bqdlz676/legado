# core / chronicle/anno2 类清单（机检）

类 4 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `AnnoStats` data class，`core/chronicle/anno2/AnnoStats.kt:11`，文件 58 行 —— 纪年批次只读统计快照。 @param spanCount 有效区间数（invalid 不计入） @param swappedCount 起止
- `AnnoStatsRecorder` class，`core/chronicle/anno2/AnnoStats.kt:29`，文件 58 行 —— 纪年区间统计累加器：规整区间就地上报，[snapshot] 冻结一帧只读快照。 为什么均值只按有效区间摊：invalid 区间长度记 0，若
- `YearGanzhi` class，`core/chronicle/anno2/Ganzhi.kt:13`，文件 45 行 —— 年干支（六十甲子）换算，纯算术：不读时钟、不联网、不引日期库、不读外部年表。 口径：锚点公元 4 年 = 甲子（序位 0）；序位 = euc
- `AnnoSpan` data class，`core/chronicle/anno2/Span.kt:16`，文件 38 行 —— 纪年区间（天文纪年口径）。 口径： - 公元前记负整数，按天文纪年：公元 1 年前一年记为 0，再前一年记 -1，不另设「公元前 0 年」。
