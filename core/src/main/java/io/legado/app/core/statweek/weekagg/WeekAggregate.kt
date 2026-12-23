package io.legado.app.core.statweek.weekagg

/**
 * 一周统计聚合结果（不可变输出）。
 *
 * 为什么缺日单独计数：周报要同时回答「平均每天读多久」和「这周实际有几天有记录」；
 * 缺日不进日均分母，但必须显式报出 [missingDays]，前端才能提示样本不足。
 *
 * @param validDays 计入聚合的有效样本天数；负值样本已剔除，不计入此数
 * @param missingDays 预期天数中缺席的天数；恒 ≥ 0，由预期天数减有效天数兜底
 * @param totalMs 有效样本统计量之和（毫秒）
 * @param avgMs 有效日均值（毫秒 / 有效天数）；有效天数为 0 时恒为 0.0，不除零
 * @param medianMs 有效样本中位数（毫秒）；偶数样本取两中值平均；无有效样本时恒为 0.0
 * @param peakMs 有效样本峰值（毫秒）；无有效样本时恒为 0
 * @param peakDayKey 峰值对应的日键；并列时取输入顺序最先出现的一天；无有效样本时为 null
 * @param zeroValueDays 取值为 0 的有效样本天数；零值日仍计入分母，单列便于区分「没读」与「没记录」
 * @param negativeSkipped 被剔除的负值样本条数
 */
data class WeekAggregate(
    val validDays: Int,
    val missingDays: Int,
    val totalMs: Long,
    val avgMs: Double,
    val medianMs: Double,
    val peakMs: Long,
    val peakDayKey: String?,
    val zeroValueDays: Int,
    val negativeSkipped: Int,
)
