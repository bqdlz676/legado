package io.legado.app.core.stats.model

/**
 * 阅读统计摘要（不可变纯数据）。由聚合层从日桶汇总得出，作为里程碑引擎的唯一输入快照。
 *
 * 字段全部是已算好的标量：本摘要不持有区间列表、不读时钟、不查库；上层换一批日桶重新
 * 汇总即可得到新快照，旧快照原样保留，不就地回写。
 *
 * @param totalMinutes 累计阅读分钟数（各日桶分钟数之和）。
 * @param totalChars 累计阅读字数（各日桶字数之和，Long 防长周期溢出）。
 * @param totalBooks 累计读过的书籍数；由入参给定，日桶不重复计书。
 * @param streakDays 连续阅读天数；断档计数，详见连击计数器口径。
 * @param bestDayMinutes 单日最高阅读分钟数；无日桶时为 0。
 */
data class StatsSummary(
    val totalMinutes: Int,
    val totalChars: Long,
    val totalBooks: Int,
    val streakDays: Int,
    val bestDayMinutes: Int,
)
