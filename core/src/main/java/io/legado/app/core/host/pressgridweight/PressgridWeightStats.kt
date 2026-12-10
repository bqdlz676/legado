package io.legado.app.core.host.pressgridweight

/**
 * 双权重排序统计快照（只读累计，不参与排序判定）。
 *
 * 口径：eventTotal = Host 收到的每一批排序请求；balancedCount / pressFirstCount = 各方案批次数；
 * emptyBatchCount = 无有效条目的批次数；validItemTotal / invalidItemTotal = 累计有效与剔除条目；
 * entryTotal = 累计进入 TopK 展示的条目数。
 */
data class PressgridWeightStats(
    val eventTotal: Int = 0,
    val balancedCount: Int = 0,
    val pressFirstCount: Int = 0,
    val emptyBatchCount: Int = 0,
    val validItemTotal: Int = 0,
    val invalidItemTotal: Int = 0,
    val nanItemTotal: Int = 0,
    val negativeItemTotal: Int = 0,
    val blankIdTotal: Int = 0,
    val entryTotal: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点，不改累计口径。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "balancedCount" to balancedCount,
        "pressFirstCount" to pressFirstCount,
        "emptyBatchCount" to emptyBatchCount,
        "validItemTotal" to validItemTotal,
        "invalidItemTotal" to invalidItemTotal,
        "nanItemTotal" to nanItemTotal,
        "negativeItemTotal" to negativeItemTotal,
        "blankIdTotal" to blankIdTotal,
        "entryTotal" to entryTotal,
    )

    /** 有效条目占比：录入总条目为零时返回零，避免空批次除零得到 NaN 占比。 */
    fun validRatio(): Double {
        val total = validItemTotal + invalidItemTotal
        return if (total == 0) 0.0 else validItemTotal.toDouble() / total
    }

    /** 剔除条目占比：分母与 validRatio 一致，便于同屏对比有效与剔除口径。 */
    fun invalidRatio(): Double {
        val total = validItemTotal + invalidItemTotal
        return if (total == 0) 0.0 else invalidItemTotal.toDouble() / total
    }

    /** 每批平均展示条目：批次数为零时返回零，禁除零。 */
    fun averageEntriesPerBatch(): Double =
        if (eventTotal == 0) 0.0 else entryTotal.toDouble() / eventTotal

    /** 均衡方案批次占比：分母为批次数，便于观察两套方案的使用分布。 */
    fun balancedRatio(): Double =
        if (eventTotal == 0) 0.0 else balancedCount.toDouble() / eventTotal

    /** 压纸优先方案批次占比：与 balancedRatio 互补，两者之和应回到 1。 */
    fun pressFirstRatio(): Double =
        if (eventTotal == 0) 0.0 else pressFirstCount.toDouble() / eventTotal

    /** 空批占比：无有效条目的批次占总批次，分母为零返回零。 */
    fun emptyRatio(): Double =
        if (eventTotal == 0) 0.0 else emptyBatchCount.toDouble() / eventTotal

    /** 非数条目占比：分母为录入总条目，与 validRatio 同一口径。 */
    fun nanRatio(): Double {
        val total = validItemTotal + invalidItemTotal
        return if (total == 0) 0.0 else nanItemTotal.toDouble() / total
    }

    /** 空编号条目占比：分母同上，便于登记侧定位编号缺失问题。 */
    fun blankIdRatio(): Double {
        val total = validItemTotal + invalidItemTotal
        return if (total == 0) 0.0 else blankIdTotal.toDouble() / total
    }

    /** 负值条目占比：分母同上，与非数、空编号三类剔除口径并排。 */
    fun negativeRatio(): Double {
        val total = validItemTotal + invalidItemTotal
        return if (total == 0) 0.0 else negativeItemTotal.toDouble() / total
    }

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: PressgridWeightStats = PressgridWeightStats()
    }
}
