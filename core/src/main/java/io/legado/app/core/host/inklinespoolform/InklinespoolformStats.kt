package io.legado.app.core.host.inklinespoolform

/**
 * 形制批次汇总：把一批斗具的测算结果归总成可复核的统计视图。
 * 只做只读聚合，不回写单条结果；空批次返回零值汇总，调用方仍拿到确定对象。
 */
data class InklinespoolformBatchStats(
    val total: Int,
    val okCount: Int,
    val failCount: Int,
    val totalStored: Double,
    val totalInk: Double,
    val totalPaintable: Double,
    val maxPaintable: Double,
    val minPaintable: Double,
    val errorCodeBreakdown: Map<Int, Int>
)

/**
 * 汇总宿主：输入一批 Result，输出批次统计。
 * 设计理由：Stats 不直接调 Host，避免汇总与测算耦合；
 * 先有单条结果再聚合，单条口径变动不会牵动汇总公式。
 */
class InklinespoolformStats {

    /** 逐批汇总：合法结果累加三项量纲，非法结果只计入错误码分布。 */
    fun summarize(results: List<InklinespoolformResult>): InklinespoolformBatchStats {
        var ok = 0
        var fail = 0
        var sumStored = 0.0
        var sumInk = 0.0
        var sumPaintable = 0.0
        var maxPaint = 0.0
        var minPaint = Double.POSITIVE_INFINITY
        val breakdown = mutableMapOf<Int, Int>()

        for (result in results) {
            val code = result.errorCode
            breakdown[code] = (breakdown[code] ?: 0) + 1
            if (result.ok) {
                ok += 1
                sumStored += result.storedLineLength
                sumInk += result.inkNeeded
                sumPaintable += result.paintableLineLength
                if (result.paintableLineLength > maxPaint) {
                    maxPaint = result.paintableLineLength
                }
                if (result.paintableLineLength < minPaint) {
                    minPaint = result.paintableLineLength
                }
            } else {
                fail += 1
            }
        }

        // 空批次时 minPaint 仍是无穷，这里落回零值，保证字段不携带裸无穷。
        if (results.isEmpty() || fail == results.size) {
            minPaint = 0.0
            maxPaint = 0.0
        }
        return InklinespoolformBatchStats(
            total = results.size,
            okCount = ok,
            failCount = fail,
            totalStored = sumStored,
            totalInk = sumInk,
            totalPaintable = sumPaintable,
            maxPaintable = maxPaint,
            minPaintable = minPaint,
            errorCodeBreakdown = breakdown.toMap()
        )
    }

    /** 合格率：合法条数占批次总数的比例；空批次返回 0，避免除零。 */
    fun passRate(stats: InklinespoolformBatchStats): Double {
        if (stats.total == 0) {
            return 0.0
        }
        return stats.okCount.toDouble() / stats.total
    }

    /** 墨线效率：可弹线长合计除以储线量合计，反映墨与线的匹配程度；储线为零时返回 0。 */
    fun lineEfficiency(stats: InklinespoolformBatchStats): Double {
        if (stats.totalStored <= 0.0) {
            return 0.0
        }
        return stats.totalPaintable / stats.totalStored
    }

    /** 取指定错误码的条数；码不存在记 0，调用方不必判空。 */
    fun countByCode(stats: InklinespoolformBatchStats, code: Int): Int {
        return stats.errorCodeBreakdown[code] ?: 0
    }

    /** 合法斗具平均储线量；无合法样本返回 0，避免除零。 */
    fun averageStored(stats: InklinespoolformBatchStats): Double {
        if (stats.okCount == 0) return 0.0
        return stats.totalStored / stats.okCount
    }

    /** 合法斗具平均需墨量；无合法样本返回 0。 */
    fun averageInk(stats: InklinespoolformBatchStats): Double {
        if (stats.okCount == 0) return 0.0
        return stats.totalInk / stats.okCount
    }

    /** 合法斗具平均可弹线长；无合法样本返回 0。 */
    fun averagePaintable(stats: InklinespoolformBatchStats): Double {
        if (stats.okCount == 0) return 0.0
        return stats.totalPaintable / stats.okCount
    }

    /** 墨线配比：合计需墨量除以合计可弹线长，反映每米线吃墨多少；线长为零返回 0。 */
    fun inkPerPaintableLine(stats: InklinespoolformBatchStats): Double {
        if (stats.totalPaintable <= 0.0) return 0.0
        return stats.totalInk / stats.totalPaintable
    }

    /** 批次内最好与最差可弹线长的落差；无合法样本返回 0。 */
    fun paintableSpread(stats: InklinespoolformBatchStats): Double {
        if (stats.okCount == 0) return 0.0
        return stats.maxPaintable - stats.minPaintable
    }

    /** 错误码分布转可读注记：按码逐条拼出“码:条数”，空批次返回空串。 */
    fun codeDigest(stats: InklinespoolformBatchStats): String {
        if (stats.errorCodeBreakdown.isEmpty()) return "无条目"
        return stats.errorCodeBreakdown.entries.joinToString("；") { (code, count) ->
            "$code:$count"
        }
    }
}
