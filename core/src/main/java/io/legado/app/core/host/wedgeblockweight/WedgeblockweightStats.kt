package io.legado.app.core.host.wedgeblockweight

/**
 * 双权重排序统计件：承载合法 / 非法条数、最近方案、榜首、两维均值与极值。
 * 不可变 data class，不手写 copy / equals / hashCode。
 */
data class WedgeblockweightStats(
    val rankedCount: Int,
    val rejectedCount: Int,
    val lastScheme: WeightScheme,
    val top1Id: String?,
    val averageYield: Double,
    val averageTime: Double,
    val topYield: Double,
    val fastestTime: Double,
    val snapshotAtMs: Long
) {
    /** 产出当前快照本身：data class 不可变，snapshot 即自身。 */
    fun snapshot(): WedgeblockweightStats = this

    /** 合法条目占比：合法 / 整批（合法 + 非法）；整批为零时取 0.0，避免除零。 */
    fun validRatio(): Double {
        val total = rankedCount + rejectedCount
        if (total <= 0) return 0.0
        return rankedCount.toDouble() / total.toDouble()
    }

    /** 榜首出油率是否高于整批均值：供判断榜首是否靠实力领先；无合法条目时取 false。 */
    fun topAboveAverage(): Boolean {
        if (rankedCount <= 0) return false
        return topYield >= averageYield
    }

    companion object {
        /** 空统计：尚未排序时使用，计数全零、榜首为空、方案默认均衡。 */
        val Empty: WedgeblockweightStats = WedgeblockweightStats(
            rankedCount = 0,
            rejectedCount = 0,
            lastScheme = WeightScheme.BALANCED,
            top1Id = null,
            averageYield = 0.0,
            averageTime = 0.0,
            topYield = 0.0,
            fastestTime = 0.0,
            snapshotAtMs = 0L
        )
    }
}
