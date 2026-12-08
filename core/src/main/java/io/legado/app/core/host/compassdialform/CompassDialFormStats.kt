package io.legado.app.core.host.compassdialform

import kotlin.math.max
import kotlin.math.min

/**
 * 形制结果统计：累计提交次数、成功失败数、面积与弧长、环宽合计及均值。
 *
 * 口径：失败提交计入提交总数（成功率分母必须含全部提交），几何量合计只收成功推算。
 */
class CompassDialFormStats {

    private var submissions: Int = 0
    private var successCount: Int = 0
    private var errorCount: Int = 0
    private var areaSum: Double = 0.0
    private var arcSum: Double = 0.0
    private var ringWidthSum: Double = 0.0
    private var measuredCount: Int = 0
    private var minArea: Double = 0.0
    private var maxArea: Double = 0.0
    private var areaExtremesSet: Boolean = false

    /** 记录一次形制推算结果。
     *  为什么错误结果也计 submissions：提交成功率是工艺校验收口质量指标，
     *  分母必须含全部提交；面积弧长类合计只收成功条目，避免错误量污染均值。 */
    fun record(result: CompassDialFormResult) {
        submissions += 1
        if (result.ok) {
            successCount += 1
            areaSum += result.measure.dialAreaMm2
            arcSum += result.measure.arcPerTickMm
            ringWidthSum += result.measure.ringWidthMm
            measuredCount += 1
            val area = result.measure.dialAreaMm2
            if (!areaExtremesSet) {
                minArea = area
                maxArea = area
                areaExtremesSet = true
            } else {
                minArea = min(minArea, area)
                maxArea = max(maxArea, area)
            }
        } else {
            errorCount += 1
        }
    }

    /** 批量记录：逐条委托 [record]。 */
    fun recordAll(results: List<CompassDialFormResult>) {
        results.forEach { record(it) }
    }

    /** 成功率：成功提交 / 全部提交；空账回落 0.0。 */
    fun successRate(): Double {
        if (submissions == 0) return 0.0
        return successCount.toDouble() / submissions.toDouble()
    }

    /** 成功推算条数。 */
    fun measuredCount(): Int = measuredCount

    /** 平均盘面面积：面积合计 / 成功条数；无条目回落 0.0。 */
    fun averageArea(): Double {
        if (measuredCount == 0) return 0.0
        return areaSum / measuredCount.toDouble()
    }

    /** 平均每刻弧长：弧长合计 / 成功条数；无条目回落 0.0。 */
    fun averageArcPerTick(): Double {
        if (measuredCount == 0) return 0.0
        return arcSum / measuredCount.toDouble()
    }

    /** 平均字圈环宽：环宽合计 / 成功条数；无条目回落 0.0。 */
    fun averageRingWidth(): Double {
        if (measuredCount == 0) return 0.0
        return ringWidthSum / measuredCount.toDouble()
    }

    /** 最小盘面面积；无成功条目回落 0.0。 */
    fun minDialArea(): Double = minArea

    /** 最大盘面面积；无成功条目回落 0.0。 */
    fun maxDialArea(): Double = maxArea

    /** 导出只读快照。 */
    fun snapshot(): CompassDialFormStatsSnapshot {
        return CompassDialFormStatsSnapshot(
            submissions = submissions,
            successCount = successCount,
            errorCount = errorCount,
            successRate = successRate(),
            measuredCount = measuredCount,
            averageArea = averageArea(),
            averageArcPerTick = averageArcPerTick(),
            averageRingWidth = averageRingWidth(),
            minArea = minArea,
            maxArea = maxArea
        )
    }

    /** 清空累计：复位全部计数与合计。 */
    fun reset() {
        submissions = 0
        successCount = 0
        errorCount = 0
        areaSum = 0.0
        arcSum = 0.0
        ringWidthSum = 0.0
        measuredCount = 0
        minArea = 0.0
        maxArea = 0.0
        areaExtremesSet = false
    }

    /** 合并另一统计：合计项逐项相加，计数同步累加。 */
    fun merge(other: CompassDialFormStats) {
        submissions += other.submissions
        successCount += other.successCount
        errorCount += other.errorCount
        areaSum += other.areaSum
        arcSum += other.arcSum
        ringWidthSum += other.ringWidthSum
        measuredCount += other.measuredCount
        if (other.areaExtremesSet) {
            if (!areaExtremesSet) {
                minArea = other.minArea
                maxArea = other.maxArea
                areaExtremesSet = true
            } else {
                minArea = min(minArea, other.minArea)
                maxArea = max(maxArea, other.maxArea)
            }
        }
    }
}

/** 统计只读快照：字段全部为 val，调用方不可回写。 */
data class CompassDialFormStatsSnapshot(
    val submissions: Int,
    val successCount: Int,
    val errorCount: Int,
    val successRate: Double,
    val measuredCount: Int,
    val averageArea: Double,
    val averageArcPerTick: Double,
    val averageRingWidth: Double,
    val minArea: Double,
    val maxArea: Double
) {
    companion object {
        /** 空账快照：字段全零，供初次进入注记层时占位。 */
        val Empty: CompassDialFormStatsSnapshot = CompassDialFormStatsSnapshot(
            submissions = 0,
            successCount = 0,
            errorCount = 0,
            successRate = 0.0,
            measuredCount = 0,
            averageArea = 0.0,
            averageArcPerTick = 0.0,
            averageRingWidth = 0.0,
            minArea = 0.0,
            maxArea = 0.0
        )
    }

    /** 是否空账：一次提交都没有。 */
    fun isEmpty(): Boolean = submissions == 0
}
