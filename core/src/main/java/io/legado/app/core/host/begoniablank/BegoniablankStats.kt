package io.legado.app.core.host.begoniablank

/**
 * 空态批量统计只读快照：按四态计数，并按场景号汇总命中次数。
 * 纯整数；空样本恒为全零。
 */
data class BegoniablankStats(
    val total: Int = 0,
    val ready: Int = 0,
    val degraded: Int = 0,
    val empty: Int = 0,
    val failed: Int = 0,
    val codeHits: Map<Int, Int> = emptyMap(),
) {

    /** 指定场景号命中次数；未命中为 0。 */
    fun hitOf(code: Int): Int = codeHits[code] ?: 0

    /** 只读打点快照，键名稳定。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "total" to total,
        "ready" to ready,
        "degraded" to degraded,
        "empty" to empty,
        "failed" to failed,
        "hitPetalZero" to hitOf(1),
        "hitDiameterInvalid" to hitOf(2),
        "hitFlowerZero" to hitOf(3),
    )

    companion object {
        /** 空统计：全零。 */
        val Empty: BegoniablankStats = BegoniablankStats()
    }
}

/** 统计汇流器：逐态累加，并累计各场景号命中。 */
class BegoniablankStatsFunnel {

    /** 遍历全部空态，按子型分支计数。 */
    fun tally(items: List<BlankState>): BegoniablankStats {
        var total = 0
        var ready = 0
        var degraded = 0
        var empty = 0
        var failed = 0
        val hits = mutableMapOf<Int, Int>()
        for (item in items) {
            total += 1
            when (item) {
                is BlankState.Ready -> {
                    ready += 1
                    bump(hits, item.model.code)
                }
                is BlankState.Degraded -> {
                    degraded += 1
                    bump(hits, item.model.code)
                }
                is BlankState.Empty -> {
                    empty += 1
                    bump(hits, item.model.code)
                }
                is BlankState.Failed -> failed += 1
            }
        }
        return BegoniablankStats(total, ready, degraded, empty, failed, hits.toMap())
    }

    private fun bump(hits: MutableMap<Int, Int>, code: Int) {
        hits[code] = (hits[code] ?: 0) + 1
    }
}
