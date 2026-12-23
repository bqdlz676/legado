package io.legado.app.core.host.progressrepair.report

import io.legado.app.core.host.progressrepair.repair.RepairOption

/**
 * 一批书的修复汇总计数。空批兜底：分母为 0 时各比率记 0，不除零。
 *
 * @property totalBooks 批内书数。
 * @property anomalyBooks 命中异常的书数。
 * @property repairedBooks 实际产出修复结果的书数（保旧不动不计入）。
 * @property keptBooks 保持原进度未改动的书数。
 */
data class RepairSummary(
    val totalBooks: Int,
    val anomalyBooks: Int,
    val repairedBooks: Int,
    val keptBooks: Int,
) {
    /** 修复率：修复书数 / 总书数；空批为 0f，不做分母为零的除法。 */
    val repairRate: Float
        get() = if (totalBooks <= 0) 0f else repairedBooks.toFloat() / totalBooks

    companion object {
        /** 空批汇总：全零，比率兜底 0。 */
        val EMPTY = RepairSummary(0, 0, 0, 0)

        /** 从一批报告聚合计数；报告清单为空时返回 [EMPTY] 口径。 */
        fun from(reports: List<RepairReport>): RepairSummary {
            val total = reports.size
            if (total == 0) return EMPTY
            val anomaly = reports.count { it.hasAnomaly }
            val repaired = reports.count { it.result != null && it.option != RepairOption.KEEP_OLD }
            val kept = total - repaired
            return RepairSummary(total, anomaly, repaired, kept)
        }
    }
}
