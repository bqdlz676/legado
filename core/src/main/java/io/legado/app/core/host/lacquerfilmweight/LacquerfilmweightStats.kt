package io.legado.app.core.host.lacquerfilmweight

/**
 * 双权重排序统计快照。
 * rankedCount 为成功排序次数；totalItems 为累计参与打分的条目数；
 * balancedCount/areaFirstCount 分方案计数；bestComposite 为历次最高总分。
 * data class 自带 copy/equals/hashCode，不手写。
 */
data class WeightStats(
    val rankedCount: Int,
    val topKCalls: Int,
    val totalItems: Int,
    val bestComposite: Double,
    val balancedCount: Int,
    val areaFirstCount: Int,
) {
    /** 快照：当前对象即不可变快照，原样返回。 */
    fun snapshot(): WeightStats = this

    /** 方案调用总数：两套方案计数之和。 */
    val schemeCalls: Int
        get() = balancedCount + areaFirstCount

    /** 每次排序平均条目数：无成功排序记 0，避免除零。 */
    val averageItems: Double
        get() = if (rankedCount == 0) 0.0 else totalItems.toDouble() / rankedCount

    /** 排序与取 TopK 的累计调用次数。 */
    val totalCalls: Int
        get() = topKCalls

    /** 面积优先方案调用占比：无方案调用记 0。 */
    val areaFirstShare: Double
        get() = if (schemeCalls == 0) 0.0 else areaFirstCount.toDouble() / schemeCalls

    /** 是否已有成功排序。 */
    val hasRanking: Boolean
        get() = rankedCount > 0

    /** 是否尚无任何排序记录。 */
    val empty: Boolean
        get() = rankedCount == 0

    /** 是否用过面积优先方案。 */
    val hasAreaFirst: Boolean
        get() = areaFirstCount > 0

    /** 均衡方案调用占比：无方案调用记 0。 */
    val balancedShare: Double
        get() = if (schemeCalls == 0) 0.0 else balancedCount.toDouble() / schemeCalls

    companion object {
        /** 空态缺省：全零确定对象，禁止 null。 */
        val Empty = WeightStats(0, 0, 0, 0.0, 0, 0)
    }
}
