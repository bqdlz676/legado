package io.legado.app.core.host.citywallform

/**
 * 围合度批次汇总快照。
 * 为什么把有效样本与异常样本分开计数：形制注记只在合法折线上取均值，
 * 异常样本单列计数，避免坏数据拉低总长或围合度口径。
 */
data class CitywallFormStatsSnapshot(
    val sampleSize: Int,
    val validCount: Int,
    val invalidCount: Int,
    val avgLength: Double,
    val avgTurns: Double,
    val avgClosure: Double,
    val maxClosure: Double,
    val minClosure: Double,
    val openCount: Int,
    val halfCount: Int,
    val closedCount: Int,
    val maxLength: Double,
    val minLength: Double,
    val lengthSpread: Double,
    val avgTurnsPerSegment: Double,
    val validRate: Double
)

/**
 * 围合度批次统计宿主。
 * 口径：只对 ERR_OK 的结果做均值与分档；异常结果计入 invalidCount 备查。
 */
object CitywallFormStats {

    /** 档位 0：敞开，围合度低于 0.33，城垣未形成环抱。 */
    const val BAND_OPEN = 0

    /** 档位 1：半围合，围合度 0.33 到 0.66 之间。 */
    const val BAND_HALF = 1

    /** 档位 2：闭合，围合度不低于 0.66，接近完整城圈。 */
    const val BAND_CLOSED = 2

    /** 筛出合法结果：错误码非 0 的样本不参与几何均值。 */
    fun validResults(results: List<CitywallFormResult>): List<CitywallFormResult> =
        results.filter { it.errorCode == CitywallFormHost.ERR_OK }

    /**
     * 围合度分档。
     * 边界归属写死：0.33 与 0.66 都归高档，即闭区间向右衔接，避免两档争抢边界值。
     */
    fun bandOf(closure: Double): Int = when {
        closure < 0.33 -> BAND_OPEN
        closure < 0.66 -> BAND_HALF
        else -> BAND_CLOSED
    }

    /** 合法样本平均总长；空批次返回 0.0，不抛异常。 */
    fun averageLength(valid: List<CitywallFormResult>): Double {
        if (valid.isEmpty()) return 0.0
        return valid.sumOf { it.totalLength } / valid.size
    }

    /** 合法样本平均转折数；空批次返回 0.0。 */
    fun averageTurns(valid: List<CitywallFormResult>): Double {
        if (valid.isEmpty()) return 0.0
        return valid.sumOf { it.turnCount.toDouble() } / valid.size
    }

    /** 合法样本平均围合度；空批次返回 0.0。 */
    fun averageClosure(valid: List<CitywallFormResult>): Double {
        if (valid.isEmpty()) return 0.0
        return valid.sumOf { it.closureRatio } / valid.size
    }

    /** 最大围合度；空批次返回 0.0。 */
    fun maxClosure(valid: List<CitywallFormResult>): Double {
        if (valid.isEmpty()) return 0.0
        return valid.maxOf { it.closureRatio }
    }

    /** 最小围合度；空批次返回 0.0。 */
    fun minClosure(valid: List<CitywallFormResult>): Double {
        if (valid.isEmpty()) return 0.0
        return valid.minOf { it.closureRatio }
    }

    /** 围合度极差：最大减最小，用于判断一批折线形制是否齐整。 */
    fun closureSpread(valid: List<CitywallFormResult>): Double {
        if (valid.isEmpty()) return 0.0
        return maxClosure(valid) - minClosure(valid)
    }

    /** 分档计数：返回敞开、半围合、闭合三档数量，顺序固定便于落榜。 */
    fun bandCounts(valid: List<CitywallFormResult>): Triple<Int, Int, Int> {
        var open = 0
        var half = 0
        var closed = 0
        for (r in valid) {
            when (bandOf(r.closureRatio)) {
                BAND_OPEN -> open += 1
                BAND_HALF -> half += 1
                BAND_CLOSED -> closed += 1
            }
        }
        return Triple(open, half, closed)
    }

    /** 异常样本占比：错误样本数 / 总样本数；空批次返回 0.0。 */
    fun invalidRate(results: List<CitywallFormResult>): Double {
        if (results.isEmpty()) return 0.0
        val invalid = results.count { it.errorCode != CitywallFormHost.ERR_OK }
        return invalid.toDouble() / results.size
    }

    /** 合法样本最长折线；空批次返回 0.0。 */
    fun maxLength(valid: List<CitywallFormResult>): Double {
        if (valid.isEmpty()) return 0.0
        return valid.maxOf { it.totalLength }
    }

    /** 合法样本最短折线；空批次返回 0.0。 */
    fun minLength(valid: List<CitywallFormResult>): Double {
        if (valid.isEmpty()) return 0.0
        return valid.minOf { it.totalLength }
    }

    /** 长度极差：最长减最短，用于判断一批城垣规模是否齐整。 */
    fun lengthSpread(valid: List<CitywallFormResult>): Double {
        if (valid.isEmpty()) return 0.0
        return maxLength(valid) - minLength(valid)
    }

    /** 单条折线均段转折数：转折数 / 段数；段数为零返回 0.0。 */
    fun turnsPerSegment(result: CitywallFormResult): Double {
        if (result.segmentCount <= 0) return 0.0
        return result.turnCount.toDouble() / result.segmentCount
    }

    /** 批次均段转折数：先逐条算再取均值，避免总长与总转折口径错位。 */
    fun avgTurnsPerSegment(valid: List<CitywallFormResult>): Double {
        if (valid.isEmpty()) return 0.0
        return valid.sumOf { turnsPerSegment(it) } / valid.size
    }

    /** 合法样本占比；空批次返回 0.0。 */
    fun validRate(results: List<CitywallFormResult>): Double {
        if (results.isEmpty()) return 0.0
        return validResults(results).size.toDouble() / results.size
    }

    /**
     * 批次汇总主入口。
     * 先筛合法样本再算均值；分档只在合法样本内进行，异常样本单独计入 invalidCount。
     */
    fun summarize(results: List<CitywallFormResult>): CitywallFormStatsSnapshot {
        val valid = validResults(results)
        val (open, half, closed) = bandCounts(valid)
        return CitywallFormStatsSnapshot(
            sampleSize = results.size,
            validCount = valid.size,
            invalidCount = results.size - valid.size,
            avgLength = averageLength(valid),
            avgTurns = averageTurns(valid),
            avgClosure = averageClosure(valid),
            maxClosure = maxClosure(valid),
            minClosure = minClosure(valid),
            openCount = open,
            halfCount = half,
            closedCount = closed,
            maxLength = maxLength(valid),
            minLength = minLength(valid),
            lengthSpread = lengthSpread(valid),
            avgTurnsPerSegment = avgTurnsPerSegment(valid),
            validRate = validRate(results)
        )
    }
}
