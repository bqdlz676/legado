package io.legado.app.core.host.splitedgeblank

/**
 * 兜底批量统计：按六种标签计数，记回补条数与回补率；空批量回落零值。
 */
data class SplitedgeblankStats(
    val total: Int,
    val recovered: Int,
    val normal: Int,
    val emptyCount: Int,
    val zeroCount: Int,
    val negHandleCount: Int,
    val nanCount: Int,
    val hugeCount: Int,
    val tinyCount: Int
)

/**
 * 兜底统计归集器：逐条按标签累加；回补率分母先判零，避免空批除零。
 */
class SplitedgeblankStatsCollector {

    fun tally(items: List<SplitedgeblankModel>): SplitedgeblankStats {
        val total = items.size
        var recovered = 0
        var normal = 0
        var empty = 0
        var zero = 0
        var negHandle = 0
        var nan = 0
        var huge = 0
        var tiny = 0

        for (item in items) {
            if (item.isRecovered()) {
                recovered += 1
            } else {
                normal += 1
            }
            when (item.tag) {
                TAG_EMPTY -> empty += 1
                TAG_ZERO -> zero += 1
                TAG_NEG_HANDLE -> negHandle += 1
                TAG_ALL_NAN -> nan += 1
                TAG_HUGE -> huge += 1
                TAG_TINY -> tiny += 1
                TAG_NORMAL -> normal += 1
                else -> tiny += 1
            }
        }

        return SplitedgeblankStats(
            total = total,
            recovered = recovered,
            normal = normal,
            emptyCount = empty,
            zeroCount = zero,
            negHandleCount = negHandle,
            nanCount = nan,
            hugeCount = huge,
            tinyCount = tiny
        )
    }

    // 回补率：已回补条目占比；空批量回落零。
    fun recoveryRate(stats: SplitedgeblankStats): Double {
        if (stats.total == 0) return 0.0
        return stats.recovered.toDouble() / stats.total
    }

    // 标签计数查表：未登记标签回落零，供外部按成因取数。
    fun countOf(stats: SplitedgeblankStats, tag: String): Int {
        return when (tag) {
            TAG_EMPTY -> stats.emptyCount
            TAG_ZERO -> stats.zeroCount
            TAG_NEG_HANDLE -> stats.negHandleCount
            TAG_ALL_NAN -> stats.nanCount
            TAG_HUGE -> stats.hugeCount
            TAG_TINY -> stats.tinyCount
            TAG_NORMAL -> stats.normal
            else -> 0
        }
    }

    // 正常率：未回补条目占比；空批回落零，分母先判零。
    fun normalRate(stats: SplitedgeblankStats): Double {
        if (stats.total == 0) return 0.0
        return stats.normal.toDouble() / stats.total
    }

    // 占比最高的兜底标签：并列时取表内靠前标签，结果确定可复现；全空回落正常态。
    fun dominantTag(stats: SplitedgeblankStats): String {
        val pairs = listOf(
            TAG_EMPTY to stats.emptyCount,
            TAG_ZERO to stats.zeroCount,
            TAG_NEG_HANDLE to stats.negHandleCount,
            TAG_ALL_NAN to stats.nanCount,
            TAG_HUGE to stats.hugeCount,
            TAG_TINY to stats.tinyCount
        )
        var best = TAG_NORMAL
        var bestCount = 0
        for ((tag, count) in pairs) {
            if (count > bestCount) {
                best = tag
                bestCount = count
            }
        }
        return best
    }
}
