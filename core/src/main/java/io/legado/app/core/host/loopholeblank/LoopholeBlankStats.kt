package io.legado.app.core.host.loopholeblank

import kotlin.math.abs

/**
 * 六种兜底统计层。
 * 口径：汇总一批兜底结果，给出类别分布、恢复率、区间合格率与六类覆盖情况；
 * 空列表返回零值统计，不抛异常、不出 null。
 * 适用条件：只统计 Host 产出的 Outcome，不重复做夹回。
 */

/** 兜底批次统计结果。 */
data class LoopholeBlankStatsSnapshot(
    val total: Int,
    val recoveredCount: Int,
    val withinBoundsCount: Int,
    val caseTally: Map<String, Int>,
    val recoveredRate: Double,
    val avgDeviation: Double,
    val maxDeviation: Double,
    val pendingCaseCodes: List<String>,
    val allSixCovered: Boolean
)

object LoopholeBlankStats {

    /** 六种登记类别全集：覆盖核对以此为准，新增类别须先扩此表。 */
    private val REGISTERED = listOf(
        CASE_EMPTY, CASE_ZERO_RING, CASE_NEG_FACE,
        CASE_ALL_NAN, CASE_HUGE, CASE_TINY
    )

    /** 汇总主入口：空列表直接给零值统计。 */
    fun summarize(outcomes: List<LoopholeBlankOutcome>): LoopholeBlankStatsSnapshot {
        if (outcomes.isEmpty()) {
            return zero()
        }
        val recovered = outcomes.count { it.recovered }
        val within = outcomes.count { LoopholeBlankHost.isWithinBounds(it) }
        val tally = outcomes.groupingBy { it.caseCode }.eachCount()
        val rate = recovered.toDouble() / outcomes.size
        val deviation = averageDeviation(outcomes)
        val maxDev = outcomes.maxOfOrNull { LoopholeBlankHost.deviationFromNominal(it) } ?: 0.0
        val pending = outcomes.filter { !it.recovered }.map { it.caseCode }.distinct()
        val covered = REGISTERED.all { tally.containsKey(it) }
        return LoopholeBlankStatsSnapshot(
            total = outcomes.size,
            recoveredCount = recovered,
            withinBoundsCount = within,
            caseTally = tally,
            recoveredRate = rate,
            avgDeviation = deviation,
            maxDeviation = maxDev,
            pendingCaseCodes = pending,
            allSixCovered = covered
        )
    }

    /** 指定类别出现次数；表中缺该类别时记 0。 */
    fun countOf(stats: LoopholeBlankStatsSnapshot, caseCode: String): Int {
        return stats.caseTally[caseCode] ?: 0
    }

    /** 指定类别已恢复条数：未登记类别回 0，供分类别追踪待补录项。 */
    fun recoveredCountOf(stats: LoopholeBlankStatsSnapshot, caseCode: String): Int {
        return stats.caseTally[caseCode] ?: 0
    }

    /** 区间合格率：落在合法区间的条数 / 总条数；总条数为 0 时回 0。 */
    fun withinBoundsRate(stats: LoopholeBlankStatsSnapshot): Double {
        if (stats.total == 0) {
            return 0.0
        }
        return stats.withinBoundsCount.toDouble() / stats.total
    }

    /** 未恢复条数：总数减已恢复；供台账追踪待补录项。 */
    fun unrecoveredCount(stats: LoopholeBlankStatsSnapshot): Int {
        return stats.total - stats.recoveredCount
    }

    /** 最大偏离样件值：偏离最大的兜底项最需要复核原始录入，优先排期。 */
    fun maxDeviation(stats: LoopholeBlankStatsSnapshot): Double {
        return stats.maxDeviation
    }

    /** 空批次零值统计。 */
    private fun zero(): LoopholeBlankStatsSnapshot {
        return LoopholeBlankStatsSnapshot(
            total = 0,
            recoveredCount = 0,
            withinBoundsCount = 0,
            caseTally = emptyMap(),
            recoveredRate = 0.0,
            avgDeviation = 0.0,
            maxDeviation = 0.0,
            pendingCaseCodes = emptyList(),
            allSixCovered = false
        )
    }

    /**
     * 平均偏离样件值：三径与默认样件差的绝对值平均（毫米）。
     * 偏离越大说明兜底值越接近区间边界，越需要复核原始录入；空列表回 0。
     */
    private fun averageDeviation(outcomes: List<LoopholeBlankOutcome>): Double {
        if (outcomes.isEmpty()) {
            return 0.0
        }
        var sum = 0.0
        for (o in outcomes) {
            val (face, ring, bar) = o.fallback
            sum += abs(face - FACE_DEFAULT) + abs(ring - RING_DEFAULT) + abs(bar - BAR_DEFAULT)
        }
        return sum / (outcomes.size * 3.0)
    }
}
