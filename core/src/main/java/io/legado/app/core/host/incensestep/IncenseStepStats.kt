package io.legado.app.core.host.incensestep

import kotlin.math.max
import kotlin.math.min

/**
 * 燃时阶运行统计。
 * 按五阶分别计数，另记错误次数与时长汇总；不可变累加，每次 record 产出新快照。
 */
data class IncenseStepStats(
    /** 累计判定次数。 */
    val totalCalls: Long = 0,
    /** 成功落阶的次数。 */
    val matchedCalls: Long = 0,
    /** 落入错误码的次数。 */
    val errorCalls: Long = 0,
    /** 各阶命中次数，键为阶序号 1–5。 */
    val countByOrder: Map<Int, Long> = emptyMap(),
    /** 错误码计数。 */
    val errorByCode: Map<IncenseStepError, Long> = emptyMap(),
    /** 成功样本时长之和（秒），用于求平均燃时。 */
    val durationSum: Double = 0.0,
    /** 成功样本中的最长燃时，初值负无穷由首次样本落定。 */
    val longest: Double = Double.NEGATIVE_INFINITY,
    /** 成功样本中的最短燃时，初值正无穷由首次样本落定。 */
    val shortest: Double = Double.POSITIVE_INFINITY
) {

    /** 并入一次判定结果：成功按阶序号入桶并累计时长，错误按错误码入桶。 */
    fun record(outcome: IncenseStepOutcome): IncenseStepStats {
        val nextTotal = totalCalls + 1
        val isOk = outcome.errorCode == IncenseStepError.OK
        val nextMatched = if (isOk) matchedCalls + 1 else matchedCalls
        val nextError = if (isOk) errorCalls else errorCalls + 1

        val nextByOrder = if (isOk && outcome.step != null) {
            val key = outcome.order
            countByOrder + (key to (countByOrder[key] ?: 0L) + 1L)
        } else {
            countByOrder
        }

        val code = outcome.errorCode
        val nextByCode = errorByCode + (code to (errorByCode[code] ?: 0L) + 1L)

        val nextDuration = if (isOk && outcome.durationSeconds.isFinite()) {
            durationSum + outcome.durationSeconds
        } else {
            durationSum
        }
        val nextLongest = if (isOk && outcome.durationSeconds.isFinite()) {
            max(longest, outcome.durationSeconds)
        } else {
            longest
        }
        val nextShortest = if (isOk && outcome.durationSeconds.isFinite()) {
            min(shortest, outcome.durationSeconds)
        } else {
            shortest
        }

        return copy(
            totalCalls = nextTotal,
            matchedCalls = nextMatched,
            errorCalls = nextError,
            countByOrder = nextByOrder,
            errorByCode = nextByCode,
            durationSum = nextDuration,
            longest = nextLongest,
            shortest = nextShortest
        )
    }

    /** 指定阶序号的命中次数；未命中过返回 0。 */
    fun countOf(order: Int): Long = countByOrder[order] ?: 0L

    /** 指定错误码的次数；未出现过返回 0。 */
    fun countOf(code: IncenseStepError): Long = errorByCode[code] ?: 0L

    /** 平均阶序号；无成功样本时返回 0，避免除零。 */
    fun averageOrder(): Double {
        if (matchedCalls == 0L) return 0.0
        var sum = 0L
        for ((order, count) in countByOrder) {
            sum += order * count
        }
        return sum.toDouble() / matchedCalls
    }

    /** 平均燃时（秒）；无成功样本返回 0。 */
    fun averageDuration(): Double {
        if (matchedCalls == 0L) return 0.0
        return durationSum / matchedCalls
    }

    /** 燃时跨度：最长减最短；不足两个样本返回 0。 */
    fun durationSpan(): Double {
        if (matchedCalls < 2L || !longest.isFinite() || !shortest.isFinite()) return 0.0
        return longest - shortest
    }

    /** 成功率：落阶次数占总判定的比例；零调用取 0。 */
    fun matchRate(): Double {
        if (totalCalls == 0L) return 0.0
        return matchedCalls.toDouble() / totalCalls
    }

    /** 首阶（半刻）命中次数；未出现返回 0。 */
    fun firstStepCount(): Long = countOf(1)

    /** 末阶（一辰）命中次数；未出现返回 0。 */
    fun lastStepCount(): Long = countOf(5)

    /** 指定阶位占成功样本的比例；无成功样本返回 0。 */
    fun orderShare(order: Int): Double {
        if (matchedCalls == 0L) return 0.0
        return countOf(order).toDouble() / matchedCalls
    }

    /** 落阶档位是否集中在末档：末阶占比过半视为长时为主。 */
    fun dominatedByLastStep(): Boolean = lastStepCount().toDouble() > matchedCalls / 2.0

    /** 错误率：错误次数占总判定比例；零调用取 0。 */
    fun errorRate(): Double {
        if (totalCalls == 0L) return 0.0
        return errorCalls.toDouble() / totalCalls
    }

    /** 命中最多的阶序号；无成功样本返回 0。 */
    fun dominantOrder(): Int {
        if (matchedCalls == 0L) return 0
        return countByOrder.maxByOrNull { it.value }?.key ?: 0
    }

    /** 成功样本燃时中位数口径占位：返回平均燃时，供趋势对比；精确中位数后续再扩。 */
    fun centralDuration(): Double = averageDuration()
}
