package io.legado.app.core.sourcescore.metric

/**
 * 三项指标的原始计数汇总（归一化之前的纯累加值，纯 JVM）。
 *
 * 为什么先汇总再归一：成功率 / 完整度是比率量，必须按分子分母聚合，不能把单样本分再平均；
 * 时延先求平均耗时再分档，避免短时延样本被长时延样本稀释口径。
 *
 * @param successCount 成功次数
 * @param failCount 失败次数
 * @param latencySumMs 有效时延样本耗时累加（毫秒）
 * @param latencyCount 有效时延样本条数
 * @param chaptersTotal 目录样本章节总数累加
 * @param chaptersOk 可用章节数累加（超出总数部分已夹紧）
 */
data class MetricStats(
    val successCount: Int,
    val failCount: Int,
    val latencySumMs: Long,
    val latencyCount: Int,
    val chaptersTotal: Int,
    val chaptersOk: Int,
) {

    companion object {
        /** 单位元：无任何样本。 */
        val ZERO: MetricStats = MetricStats(0, 0, 0L, 0, 0, 0)
    }
}

/**
 * 样本折叠器：把样本列表聚合为 [MetricStats]；不修改入参列表。
 *
 * 〔兜底口径〕
 * - success 非空：true 计 success，false 计 fail；null 不计入成败样本。
 * - latencyMs 非空且 ≥0：累加；负值 / null 视为脏数据丢弃，不参与平均。
 * - chaptersTotal > 0：纳入完整度样本；chaptersOk 超过 total 的部分夹紧到 total，
 *   防止上游多报可用章节把完整度顶出 1.0。
 */
object MetricStatsFold {

    /**
     * 折叠样本列表。
     *
     * @param samples 样本列表；本函数只读不写
     * @return 聚合后的计数汇总
     */
    fun fold(samples: List<MetricSample>): MetricStats {
        var successCount = 0
        var failCount = 0
        var latencySumMs = 0L
        var latencyCount = 0
        var chaptersTotal = 0
        var chaptersOk = 0
        for (sample in samples) {
            when (sample.success) {
                true -> successCount += 1
                false -> failCount += 1
                null -> Unit // 缺成败样本：不计入分子分母
            }
            val latency = sample.latencyMs
            if (latency != null && latency >= 0L) {
                latencySumMs += latency
                latencyCount += 1
            }
            val total = sample.chaptersTotal
            if (total != null && total > 0) {
                // 可用章节先夹紧到 [0, total]：负报按 0，超报按 total，单项脏数据不污染比率。
                val rawOk = sample.chaptersOk ?: 0
                val ok = when {
                    rawOk < 0 -> 0
                    rawOk > total -> total
                    else -> rawOk
                }
                chaptersTotal += total
                chaptersOk += ok
            }
        }
        return MetricStats(successCount, failCount, latencySumMs, latencyCount, chaptersTotal, chaptersOk)
    }
}
