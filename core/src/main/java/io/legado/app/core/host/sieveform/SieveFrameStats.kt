package io.legado.app.core.host.sieveform

import kotlin.math.abs
import kotlin.math.max

/** 筛框形制统计宿主：汇总一批形制结果的有效率、派生量均值/极值与档位分布。 */
class SieveFrameStats {

    /** 汇总载体：有效与非法分列，派生量只在有效样本上取均值，避免零值拉低。 */
    data class Summary(
        val total: Int,
        val valid: Int,
        val invalid: Int,
        val avgAreaMm2: Double,
        val avgThroughput: Double,
        val maxThroughput: Double,
        val minThroughput: Double,
        val totalStripWeightG: Double,
        val avgLaborMinutes: Double,
        val gradeDistribution: Map<SieveSizeGrade, Int>,
        val errorBreakdown: Map<SieveFrameErr, Int>
    )

    /** 汇总主入口：空批次返回全零汇总，不抛异常、不返回 null。 */
    fun summarize(results: List<SieveFrameResult>): Summary {
        val valid = results.filter { it.isValid }
        val invalid = results.size - valid.size
        val areaAvg = avg(valid.map { it.areaMm2 })
        val tpAvg = avg(valid.map { it.throughputPerHour })
        val tpMax = valid.maxByOrNull { it.throughputPerHour }?.throughputPerHour ?: 0.0
        val tpMin = valid.minByOrNull { it.throughputPerHour }?.throughputPerHour ?: 0.0
        val weightSum = valid.sumOf { it.stripWeightG }
        val laborAvg = avg(valid.map { laborOf(it) })
        val grades = valid.mapNotNull { gradeOf(it) }.filterNotNull().groupingBy { it }.eachCount()
        val breakdown = results.groupingBy { it.err }.eachCount()
        return Summary(
            results.size,
            valid.size,
            invalid,
            areaAvg,
            tpAvg,
            tpMax,
            tpMin,
            weightSum,
            laborAvg,
            grades,
            breakdown
        )
    }

    /** 有效率：非法批次计入分母，避免用有效样本自比虚高。 */
    fun validRate(results: List<SieveFrameResult>): Double {
        if (results.isEmpty()) return 0.0
        return results.count { it.isValid }.toDouble() / results.size
    }

    /** 平均过筛量排名：只排有效样本，非法批次不进入名次表。 */
    fun throughputRanking(results: List<SieveFrameResult>): List<SieveFrameResult> =
        results.filter { it.isValid }.sortedByDescending { it.throughputPerHour }

    /** 同口径复核：两条结果面积差在容差内视为等值，供边界归属断言。 */
    fun sameArea(a: SieveFrameResult, b: SieveFrameResult, tolerance: Double = 1e-6): Boolean =
        abs(a.areaMm2 - b.areaMm2) <= tolerance

    /** 同口径复核：过筛量等值判定，容差随量级放大，避免浮点尾差误判。 */
    fun sameThroughput(a: SieveFrameResult, b: SieveFrameResult): Boolean {
        val scale = max(max(1.0, abs(a.throughputPerHour)), abs(b.throughputPerHour))
        return abs(a.throughputPerHour - b.throughputPerHour) <= 1e-6 * scale
    }

    /** 幂等复核：同一入参连算两次，派生量必须逐条等值。 */
    fun isIdempotent(host: SieveFrameHost, inputs: List<SieveFrameInput>): Boolean {
        val first = host.computeAll(inputs)
        val second = host.computeAll(inputs)
        return first.size == second.size && first.zip(second).all { (x, y) ->
            x.err == y.err &&
                sameArea(x, y) &&
                sameThroughput(x, y) &&
                abs(x.stripWeightG - y.stripWeightG) <= 1e-6
        }
    }

    /** 档位归属：复用 Host 口径；非法直径返回 null，不计入档位分布。 */
    private fun gradeOf(result: SieveFrameResult): SieveSizeGrade? =
        SieveSizeGrade.values().firstOrNull { it.matches(result.input.diameterMm) }

    /** 用工派生：Stats 不重复实现公式，按结果字段反推面积与目数。 */
    private fun laborOf(result: SieveFrameResult): Double {
        val areaFactor = result.areaMm2 / 10000.0
        val meshFactor = 1.0 + result.input.meshPerInch / 80.0
        return 24.0 * areaFactor * meshFactor
    }

    /** 均值工具：空列表回落零值，杜绝除零。 */
    private fun avg(values: List<Double>): Double {
        if (values.isEmpty()) return 0.0
        return values.sum() / values.size
    }
}
