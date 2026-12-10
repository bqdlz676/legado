package io.legado.app.core.host.latticeweight

// 统计件：折叠历次排序为不可变快照。data class 自带 copy/equals/hashCode，
// 按规程不手写；快照不可变，界面拿到后不会被后续记录改写。

/**
 * 双权重排序统计快照。
 * 记录候选规模、合法/非法分列、两套方案使用次数、累计入榜条目与末次榜首，
 * 供自检与界面概览使用，不保存候选历史序列。
 */
data class LatticeWeightStats(
    // 累计见到的候选总数
    val candidatesSeen: Int,
    // 合法候选次数
    val rankedCount: Int,
    // 非法候选次数
    val invalidCount: Int,
    // 均衡方案使用次数
    val schemeBalanced: Int,
    // 遮蔽优先方案使用次数
    val schemeFirst: Int,
    // 累计返回条目数（各次榜单长度之和）
    val topKServed: Int,
    // 末次榜首标识；空态为空串
    val lastTopId: String,
    // 条目总分累计求和（求平均用）
    val totalSum: Double,
    // 累计条目数（与 totalSum 配套求平均）
    val entryCount: Int
) {

    /** 返回自身作为快照：data class 不可变，引用即快照。 */
    fun snapshot(): LatticeWeightStats = this

    /** 条目平均总分：累计和除以条目数；无样本返回 0，不抛除零异常。 */
    fun averageTotal(): Double {
        return if (entryCount > 0) totalSum / entryCount else 0.0
    }

    /** 合法率：合法候选 / 见到候选；无样本返回 0。 */
    fun validRatio(): Double {
        return if (candidatesSeen > 0) rankedCount.toDouble() / candidatesSeen else 0.0
    }

    companion object {
        // 空态基准：计数归零、榜首为空串、求和为 0
        val Empty = LatticeWeightStats(
            candidatesSeen = 0,
            rankedCount = 0,
            invalidCount = 0,
            schemeBalanced = 0,
            schemeFirst = 0,
            topKServed = 0,
            lastTopId = "",
            totalSum = 0.0,
            entryCount = 0
        )
    }
}

/**
 * 统计折叠器：逐条并入排序报告。
 * 对外只暴露 snapshot()，调用方拿不到可变中间态。
 */
class LatticeWeightStatsRecorder {

    // 当前累计位置
    private var current: LatticeWeightStats = LatticeWeightStats.Empty

    /** 并入一次排序报告：累计候选、方案分列、条目总分与榜首。 */
    fun recordReport(report: LatticeWeightReport) {
        val schemeBump = if (report.scheme == LatticeWeightScheme.BALANCED) 1 else 0
        val schemeFirstBump = if (report.scheme == LatticeWeightScheme.OCCLUSION_FIRST) 1 else 0
        val sum = report.entries.sumOf { it.total }
        val topId = report.entries.firstOrNull()?.candidateId ?: current.lastTopId
        current = current.copy(
            candidatesSeen = current.candidatesSeen + report.validCount + report.invalidCount,
            rankedCount = current.rankedCount + report.validCount,
            invalidCount = current.invalidCount + report.invalidCount,
            schemeBalanced = current.schemeBalanced + schemeBump,
            schemeFirst = current.schemeFirst + schemeFirstBump,
            topKServed = current.topKServed + report.entries.size,
            lastTopId = topId,
            totalSum = current.totalSum + sum,
            entryCount = current.entryCount + report.entries.size
        )
    }

    /** 读取当前快照。 */
    fun snapshot(): LatticeWeightStats = current.snapshot()

    /** 复位到空态基准。 */
    fun reset() {
        current = LatticeWeightStats.Empty
    }
}
