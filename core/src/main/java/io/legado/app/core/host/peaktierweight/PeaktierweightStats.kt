package io.legado.app.core.host.peaktierweight

/**
 * 架笔量·汇总：把多条排序报告聚合成方案分布与得分汇总。
 * 适用条件：只统计报告内已出的条目，不重算分数；汇总字段可逐项回源。
 */

/** 排序汇总报告：条目总量、方案分布、平均分、首尾编号、两段贡献均值。 */
data class PeaktierweightStatsReport(
    val totalEntries: Int,
    val schemeCounts: Map<PeaktierweightScheme, Int>,
    val avgScore: Double,
    val bestId: String,
    val worstId: String,
    val avgCapacityShare: Double,
    val avgHourShare: Double,
)

/** 汇总器：record 追加报告，summarize 出报告，reset 清空。 */
class PeaktierweightStats {

    // 已记录报告：只追加不修改。
    private val reports = mutableListOf<PeaktierweightReport>()

    /** 追加一份排序报告。 */
    fun record(report: PeaktierweightReport) {
        reports.add(report)
    }

    /** 批量追加：口径与单条一致。 */
    fun recordAll(items: List<PeaktierweightReport>) {
        reports.addAll(items)
    }

    /** 清空记录：供新一轮排序汇总前复位。 */
    fun reset() {
        reports.clear()
    }

    /** 已记录报告份数。 */
    fun reportCount(): Int {
        return reports.size
    }

    /** 全部条目拉平：跨报告合并统计。 */
    private fun allEntries(): List<PeaktierweightEntry> {
        return reports.flatMap { it.entries }
    }

    /**
     * 生成汇总报告。
     * 均值防除零：无条目时平均分与两段均值回退 0.0，首尾编号回退空串。
     */
    fun summarize(): PeaktierweightStatsReport {
        val all = allEntries()
        val total = all.size
        // 方案分布：按报告所用方案计数。
        val schemeCounts = reports.groupingBy { it.scheme }.eachCount()
        // 平均分：总分合计 / 条目数，除零兜底。
        val avgScore = if (total > 0) all.map { it.score }.sum() / total else 0.0
        // 榜首编号：总分最高；并列取编号最小者，与排序口径一致。
        val bestId = all.maxByOrNull { it.score }?.id ?: ""
        // 榜尾编号：总分最低；并列取编号最大者，保证可复现。
        val worstId = all.minByOrNull { it.score }?.id ?: ""
        // 笔位段贡献均值：除零兜底。
        val avgCapacityShare = if (total > 0) all.map { it.capacityShare }.sum() / total else 0.0
        // 工时段贡献均值：除零兜底。
        val avgHourShare = if (total > 0) all.map { it.hourShare }.sum() / total else 0.0
        return PeaktierweightStatsReport(
            totalEntries = total,
            schemeCounts = schemeCounts,
            avgScore = avgScore,
            bestId = bestId,
            worstId = worstId,
            avgCapacityShare = avgCapacityShare,
            avgHourShare = avgHourShare,
        )
    }

    /**
     * 校验条目贡献分解是否闭合：笔位段占比 + 工时段占比应等于总分。
     * 容差 1e-9：浮点累加可能有末位误差，超出容差说明加权口径被改坏。
     */
    fun sharesClosed(entry: PeaktierweightEntry, tolerance: Double = 1e-9): Boolean {
        val sum = entry.capacityShare + entry.hourShare
        return kotlin.math.abs(sum - entry.score) <= tolerance
    }

    /** 指定方案的报告份数：无记录回退 0，供看方案使用分布。 */
    fun countOfScheme(scheme: PeaktierweightScheme): Int {
        return reports.count { it.scheme == scheme }
    }

    /** 指定方案下的全部条目：供单方案维度复查贡献分解。 */
    fun entriesOfScheme(scheme: PeaktierweightScheme): List<PeaktierweightEntry> {
        return reports.filter { it.scheme == scheme }.flatMap { it.entries }
    }

    /** 最高总分：无条目回退 0.0，供看榜首水平。 */
    fun topScore(): Double {
        return allEntries().maxOfOrNull { it.score } ?: 0.0
    }

    /** 最低总分：无条目回退 0.0，供看榜尾水平。 */
    fun lowestScore(): Double {
        return allEntries().minOfOrNull { it.score } ?: 0.0
    }
}
