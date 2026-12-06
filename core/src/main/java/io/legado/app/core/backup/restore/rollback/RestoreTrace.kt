package io.legado.app.core.backup.restore.rollback

/**
 * 一次恢复留痕（不可变快照）：步数、覆盖数、冲突数、回滚数；比率在空样本下回 0，不除零。
 */
data class RestoreTrace(
    val stepCount: Int,
    val overwriteCount: Int,
    val conflictCount: Int,
    val rollbackCount: Int,
) {
    /** 是否空样本（步数 ≤ 0）。 */
    fun isEmpty(): Boolean = stepCount <= 0

    /** 冲突占比：空样本 0.0；否则冲突数 / 步数。 */
    fun conflictRate(): Double =
        if (stepCount <= 0) 0.0 else conflictCount.toDouble() / stepCount

    /** 回滚占比：空样本 0.0；否则回滚数 / 步数。 */
    fun rollbackRate(): Double =
        if (stepCount <= 0) 0.0 else rollbackCount.toDouble() / stepCount

    companion object {
        /** 空样本：四项计数全 0。 */
        val EMPTY = RestoreTrace(0, 0, 0, 0)

        /** 留痕累加：计数逐字段相加（结合律：累加顺序不影响结果）。 */
        fun merge(a: RestoreTrace, b: RestoreTrace): RestoreTrace = RestoreTrace(
            stepCount = a.stepCount + b.stepCount,
            overwriteCount = a.overwriteCount + b.overwriteCount,
            conflictCount = a.conflictCount + b.conflictCount,
            rollbackCount = a.rollbackCount + b.rollbackCount,
        )
    }
}
