package io.legado.app.core.host.canopytopblank

/**
 * 兜底统计快照。
 * defectCounts 下标与 BlankDefect.values() 顺序一致；fallbackCount 为触发兜底的次数。
 * data class 不手写 equals/hashCode。
 */
data class BlankStats(
    val samples: Int,
    val okCount: Int,
    val fallbackCount: Int,
    val defectCounts: List<Int>,
) {
    /** 快照：当前对象即不可变快照，原样返回。 */
    fun snapshot(): BlankStats = this

    /** 指定缺陷类别的计数，类别未知返回 0。 */
    fun countOf(defect: BlankDefect): Int {
        val index = BlankDefect.values().indexOf(defect)
        return if (index >= 0) defectCounts[index] else 0
    }

    /** 指定缺陷占全部样本的比例，无样本记 0。 */
    fun shareOf(defect: BlankDefect): Double =
        if (samples == 0) 0.0 else countOf(defect).toDouble() / samples

    /** 触发兜底的样本占比：无样本记 0。 */
    val fallbackRate: Double
        get() = if (samples == 0) 0.0 else fallbackCount.toDouble() / samples

    /** 正常样本占比：无样本记 0。 */
    val okRate: Double
        get() = if (samples == 0) 0.0 else okCount.toDouble() / samples

    /** 出现过的不同缺陷类别数（不含无缺陷）。 */
    val distinctDefects: Int
        get() = defectCounts.take(BlankDefect.values().size - 1).count { it > 0 }

    /** 是否出现过兜底样本。 */
    val hasFallback: Boolean
        get() = fallbackCount > 0

    /** 是否尚无任何样本记录。 */
    val empty: Boolean
        get() = samples == 0

    /** 正常样本占比的别名口径，便于界面直出。 */
    val normalShare: Double
        get() = okRate

    /** 兜底样本占比的别名口径，便于界面直出。 */
    val fallbackShare: Double
        get() = fallbackRate

    /** 兜底与正常的条数比：无正常样本记 0，避免除零。 */
    val fallbackToNormal: Double
        get() = if (okCount == 0) 0.0 else fallbackCount.toDouble() / okCount

    companion object {
        /** 空态缺省：七类全零确定对象，禁止 null。 */
        val Empty = BlankStats(0, 0, 0, listOf(0, 0, 0, 0, 0, 0, 0))
    }
}
