package io.legado.app.core.host.drumblank

/**
 * 兜底聚合宿主：统计六类残误与有效条目计数、兜底占比。
 * 口径取舍：有效条目只进 validCount，残误按类别分别计数，不互相串档。
 */
class DrumblankStats {

    /**
     * 汇总入口：遍历兜底结果清单，按类别累加计数。
     * 空清单口径：返回全零统计，不抛异常。
     */
    fun summarize(results: List<BlankResult>): BlankStats {
        var total = 0
        var valid = 0
        var emptyDrum = 0
        var zeroCrank = 0
        var negDepth = 0
        var allNan = 0
        var huge = 0
        var tiny = 0

        for (result in results) {
            total += 1
            when (result.kind) {
                BlankKind.NONE -> valid += 1
                BlankKind.EMPTY_DRUM -> emptyDrum += 1
                BlankKind.ZERO_CRANK -> zeroCrank += 1
                BlankKind.NEG_DEPTH -> negDepth += 1
                BlankKind.ALL_NAN -> allNan += 1
                BlankKind.HUGE -> huge += 1
                BlankKind.TINY -> tiny += 1
            }
        }

        val fallback = total - valid
        // 兜底率以总条目为分母；无条目时为零
        val invalidRatio = if (total > 0) fallback.toDouble() / total else 0.0

        return BlankStats(
            total = total,
            validCount = valid,
            fallbackCount = fallback,
            emptyDrumCount = emptyDrum,
            zeroCrankCount = zeroCrank,
            negDepthCount = negDepth,
            allNanCount = allNan,
            hugeCount = huge,
            tinyCount = tiny,
            invalidRatio = invalidRatio
        )
    }

    /**
     * 单条便捷汇总：注记页只落一条时直接取统计对象。
     */
    fun summarizeOne(result: BlankResult): BlankStats {
        return summarize(listOf(result))
    }

    /**
     * 空清单兜底：与 summarize(emptyList()) 等价，显式表达"无条目可汇总"。
     */
    fun empty(): BlankStats {
        return summarize(emptyList())
    }

    /**
     * 有效条目数：总数减兜底数，供比例计算复用。
     */
    fun validCount(stats: BlankStats): Int {
        return stats.total - stats.fallbackCount
    }

    /**
     * 是否全为残误：有效条目为零且总数大于零。
     * 口径：空清单不算全残误，避免空态误报为整批残误。
     */
    fun allFallback(stats: BlankStats): Boolean {
        return stats.total > 0 && validCount(stats) == 0
    }

    /**
     * 残误主类：取计数最多的兜底类别名；无兜底条目返回空串。
     */
    fun dominantFallback(stats: BlankStats): String {
        val pairs = listOf(
            BlankKind.EMPTY_DRUM to stats.emptyDrumCount,
            BlankKind.ZERO_CRANK to stats.zeroCrankCount,
            BlankKind.NEG_DEPTH to stats.negDepthCount,
            BlankKind.ALL_NAN to stats.allNanCount,
            BlankKind.HUGE to stats.hugeCount,
            BlankKind.TINY to stats.tinyCount
        )
        val best = pairs.maxWithOrNull(compareBy({ it.second }, { it.first.errorCode }))
        return if (best == null || best.second == 0) "" else best.first.label
    }

    /**
     * 分布一行摘要：六类计数拼成"空卷筒 x、零摇柄 y"写法，供注记列表展示。
     */
    fun distributionText(stats: BlankStats): String {
        return "空卷筒 ${stats.emptyDrumCount}、零摇柄 ${stats.zeroCrankCount}、负井深 ${stats.negDepthCount}、" +
            "全 NaN ${stats.allNanCount}、极巨 ${stats.hugeCount}、极微 ${stats.tinyCount}"
    }

    /**
     * 兜底条目一句话：条数加占比，供注记列表直接落一行。
     */
    fun fallbackText(stats: BlankStats): String {
        if (stats.total == 0) return "无条目"
        return "兜底 ${stats.fallbackCount} 条，占比 %.1f%%".format(stats.invalidRatio * 100.0)
    }
}
