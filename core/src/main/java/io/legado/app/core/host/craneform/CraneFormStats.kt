package io.legado.app.core.host.craneform

import kotlin.math.max
import kotlin.math.min

/**
 * 姿态汇总统计：把多份 FormReport 合并成均值、离散度与最差对称度。
 * 为什么只统计 errorCode == OK 的帧：无效帧的几何量不可信，混进均值会拉偏结论。
 * 适用条件：报告来自同一 CraneFormHost 口径；空列表返回零值对象，不抛异常。
 */
class CraneFormStats {

    /** 主入口：分流有效/无效帧，对有效帧算均值与对称度离散度。 */
    fun summarize(reports: List<FormReport>): FormStats {
        // 空列表直接回零值对象；适用条件：批次尚未产生任何报告，展示层按零态渲染。
        if (reports.isEmpty()) {
            return FormStats(0, 0, 0.0, 0.0, 0.0, 0.0, 1.0, FormCode.EMPTY)
        }
        // 先按错误码分流，有效帧参与统计，无效帧只计数，两类口径互不污染。
        val valid = reports.filter { it.errorCode == FormCode.OK }
        val invalidCount = reports.size - valid.size
        // 没有有效帧时所有几何量归零，但仍保留无效帧数，便于上层判断是全坏还是部分坏。
        if (valid.isEmpty()) {
            return FormStats(0, invalidCount, 0.0, 0.0, 0.0, 0.0, 1.0, FormCode.NON_FINITE)
        }
        val meanSpan = averageOf(valid) { it.span }
        val meanTilt = averageOf(valid) { it.tiltDeg }
        val meanSymmetry = averageOf(valid) { it.symmetry }
        // 对称度离散度取最大最小之差：差值越大说明姿态越不稳定，用于识别抖翅帧。
        val symmetryMax = valid.maxOf { it.symmetry }
        val symmetryMin = valid.minOf { it.symmetry }
        val spread = symmetryMax - symmetryMin
        // 最差对称度取最小值：低对称帧最值得人工复核，单独透出方便定位。
        val worst = symmetryMin
        return FormStats(valid.size, invalidCount, meanSpan, meanTilt, meanSymmetry, spread, worst, FormCode.OK)
    }

    /** 通用均值抽取：避免三个量各写一遍累加循环，口径统一为总和除以个数。 */
    private fun averageOf(items: List<FormReport>, selector: (FormReport) -> Double): Double {
        var sum = 0.0
        for (item in items) {
            sum += selector(item)
        }
        return sum / items.size
    }

    /** 有效帧占比：0~1 之间；全坏时为 0，全好时为 1，供进度条与告警阈值使用。 */
    fun validRatio(stats: FormStats): Double {
        val total = stats.validCount + stats.invalidCount
        if (total == 0) {
            return 0.0
        }
        return stats.validCount.toDouble() / total
    }

    /** 姿态是否稳定：对称度离散度小于阈值视为稳定；阈值由展示层按场景调。 */
    fun isStable(stats: FormStats, threshold: Double = 0.15): Boolean =
        stats.symmetrySpread <= threshold

    /** 最差对称度是否需要复核：低于下限即标记，阈值默认 0.4，可按物种替换。 */
    fun needsReview(stats: FormStats, floor: Double = 0.4): Boolean =
        stats.worstSymmetry < floor

    /** 合并两份已汇总结果：用于分窗统计后再总览，几何量按帧数加权平均。 */
    fun merge(first: FormStats, second: FormStats): FormStats {
        val totalValid = first.validCount + second.validCount
        if (totalValid == 0) {
            return FormStats(0, first.invalidCount + second.invalidCount, 0.0, 0.0, 0.0, 0.0, 1.0, FormCode.EMPTY)
        }
        val mergedSpan = weightedMean(first.meanSpan, first.validCount, second.meanSpan, second.validCount)
        val mergedTilt = weightedMean(first.meanTiltDeg, first.validCount, second.meanTiltDeg, second.validCount)
        val mergedSym = weightedMean(first.meanSymmetry, first.validCount, second.meanSymmetry, second.validCount)
        val mergedWorst = min(first.worstSymmetry, second.worstSymmetry)
        val mergedSpread = max(first.symmetrySpread, second.symmetrySpread)
        return FormStats(totalValid, first.invalidCount + second.invalidCount, mergedSpan, mergedTilt, mergedSym, mergedSpread, mergedWorst, FormCode.OK)
    }

    /** 加权均值：按有效帧数加权，避免短窗被长窗平均稀释。 */
    private fun weightedMean(a: Double, countA: Int, b: Double, countB: Int): Double {
        val total = countA + countB
        if (total == 0) {
            return 0.0
        }
        return (a * countA + b * countB) / total
    }

    /** 按错误码计数：有效与各类无效各有多少帧，供质量看板拆分问题来源。 */
    fun countByCode(reports: List<FormReport>): Map<Int, Int> {
        val counts = mutableMapOf<Int, Int>()
        for (report in reports) {
            counts[report.errorCode] = (counts[report.errorCode] ?: 0) + 1
        }
        return counts
    }

    /** 展幅极差：有效帧最大最小展幅之差；不足两帧回 0。 */
    fun spanSpread(reports: List<FormReport>): Double {
        val valid = reports.filter { it.errorCode == FormCode.OK }
        if (valid.size < 2) {
            return 0.0
        }
        return valid.maxOf { it.span } - valid.minOf { it.span }
    }

    /** 待复核帧清单：对称度低于下限的有效帧，按对称度升序，最该先看的排前面。 */
    fun reviewQueue(reports: List<FormReport>, floor: Double = 0.4): List<FormReport> =
        reports.filter { it.errorCode == FormCode.OK && it.symmetry < floor }
            .sortedBy { it.symmetry }

    /** 姿态是否收敛：无越界帧且对称度离散度小，视为一批稳定抓拍。 */
    fun isConverged(stats: FormStats, reports: List<FormReport>): Boolean {
        val hasOutOfRange = reports.any { it.errorCode == FormCode.OUT_OF_RANGE }
        return !hasOutOfRange && stats.symmetrySpread <= 0.15
    }
}
