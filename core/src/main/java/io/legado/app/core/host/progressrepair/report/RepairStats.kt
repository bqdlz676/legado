package io.legado.app.core.host.progressrepair.report

/**
 * 修复率与回退次数快照；不可变。空批比率兜底 0，不除零。
 *
 * @property totalCount 纳入统计的进度处置总次数。
 * @property repairedCount 实际产出修复结果的次数。
 * @property rollbackCount 修复后被自检拦下、回退为原进度的次数。
 */
data class RepairStats(
    val totalCount: Int,
    val repairedCount: Int,
    val rollbackCount: Int,
) {
    /** 修复率：修复次数 / 总次数；总次数为 0 时记 0f。 */
    val repairRate: Float
        get() = if (totalCount <= 0) 0f else repairedCount.toFloat() / totalCount

    /** 回退率：回退次数 / 总次数；总次数为 0 时记 0f。 */
    val rollbackRate: Float
        get() = if (totalCount <= 0) 0f else rollbackCount.toFloat() / totalCount

    companion object {
        /** 空批快照：全零，比率兜底 0。 */
        val EMPTY = RepairStats(0, 0, 0)
    }
}
