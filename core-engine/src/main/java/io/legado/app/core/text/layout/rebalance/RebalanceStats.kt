package io.legado.app.core.text.layout.rebalance

/**
 * 重平衡一轮的计数快照。
 *
 * @property pageCount 入参页数。
 * @property invalidCount 容量 <=0 的无效页数。
 * @property clampedCount 探针阈值被回落默认的命中条数。
 * @property partialCount 回拨只拉一部分的条数。
 * @property stuckCount 回拨未拉动的条数。
 * @property thinCount 末页均摊后仍薄（1 / 0）。
 * @property totalPulledLines 回拨实际挪行总数。
 * @property tailLinesBefore 均摊前末页行数。
 * @property tailLinesAfter 均摊后末页行数。
 */
data class RebalanceStats(
    val pageCount: Int,
    val invalidCount: Int,
    val clampedCount: Int,
    val partialCount: Int,
    val stuckCount: Int,
    val thinCount: Int,
    val totalPulledLines: Int,
    val tailLinesBefore: Int,
    val tailLinesAfter: Int,
) {
    companion object {
        /** 从一轮探针、回拨、均摊结果单趟汇总；不复制页表，只累加计数器。 */
        fun of(
            pages: List<RebalancePage>,
            probes: List<OrphanHit>,
            pulls: List<PullResult>,
            even: EvenTailResult,
        ): RebalanceStats {
            val invalid = pages.count { it.fill.invalid }
            val clamped = probes.count { it.clamped }
            val partial = pulls.count { it.status == PullStatus.PARTIAL }
            val stuck = pulls.count { it.status == PullStatus.STUCK }
            val thin = if (even.status == TailStatus.THIN) 1 else 0
            val pulled = pulls.sumOf { it.linesPulled }
            return RebalanceStats(
                pageCount = pages.size,
                invalidCount = invalid,
                clampedCount = clamped,
                partialCount = partial,
                stuckCount = stuck,
                thinCount = thin,
                totalPulledLines = pulled,
                tailLinesBefore = even.beforeLines,
                tailLinesAfter = even.afterLines,
            )
        }
    }
}
