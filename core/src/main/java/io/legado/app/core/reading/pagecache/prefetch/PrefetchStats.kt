package io.legado.app.core.reading.pagecache.prefetch

/**
 * 预取统计快照：请求数 [requests]、命中 [hits]（预取页随后被阅读）、
 * 浪费 [wasted]（未读即淘汰）；不可变纯数据。
 *
 * 〔口径〕比率在空样本（请求数 ≤ 0）时返 0.0，不除零；计数由调用方累加，本层不计时钟。
 */
data class PrefetchStats(
    val requests: Int,
    val hits: Int,
    val wasted: Int,
) {
    companion object {
        val Empty: PrefetchStats = PrefetchStats(0, 0, 0)

        /** 命中率 = 命中 / 请求；空样本返 0.0。 */
        fun hitRate(requests: Int, hits: Int): Double =
            if (requests <= 0) 0.0 else hits.toDouble() / requests

        /** 浪费率 = 浪费 / 请求；空样本返 0.0。 */
        fun wasteRatio(wasted: Int, requests: Int): Double =
            if (requests <= 0) 0.0 else wasted.toDouble() / requests
    }
}

/**
 * 可变计数器：累加请求 / 命中 / 浪费，[snapshot] 落不可变快照。
 * 纯 JVM，无时钟、无 IO；负值不由本层产生，入参计数只增不减。
 */
class PrefetchStatsRecorder {
    private var requests = 0
    private var hits = 0
    private var wasted = 0

    fun recordRequest() { requests++ }
    fun recordHit() { hits++ }
    fun recordWaste() { wasted++ }

    fun snapshot(): PrefetchStats = PrefetchStats(requests, hits, wasted)

    fun hitRate(): Double = PrefetchStats.hitRate(requests, hits)

    fun wasteRatio(): Double = PrefetchStats.wasteRatio(wasted, requests)
}
