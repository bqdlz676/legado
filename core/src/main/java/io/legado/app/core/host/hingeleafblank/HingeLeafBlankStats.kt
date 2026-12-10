package io.legado.app.core.host.hingeleafblank

import kotlin.math.max
import kotlin.math.min

/**
 * 绕开木作—兜底汇总 Stats。
 * 职责：按类别计数、统计回填条数与合法条数；空列表返回零值口径，不抛异常。
 */
object HingeLeafBlankStats {

    /** 汇总主入口：类别分布 + 合法/回填两条计数线。 */
    fun summarize(results: List<HingeLeafBlankResult>): HingeLeafBlankSummary {
        if (results.isEmpty()) {
            return HingeLeafBlankSummary(
                sampleCount = 0,
                validCount = 0,
                recoveredCount = 0,
                categoryCounts = emptyMap()
            )
        }

        val valid = results.count { it.ok }
        val recovered = results.count { it.clamped }
        val counts = results.groupingBy { it.category }.eachCount()

        return HingeLeafBlankSummary(
            sampleCount = results.size,
            validCount = valid,
            recoveredCount = recovered,
            categoryCounts = counts
        )
    }

    /** 指定类别条数；未出现返回 0。 */
    fun countOfCategory(
        results: List<HingeLeafBlankResult>,
        category: HingeLeafBlankCategory
    ): Int = results.count { it.category == category }

    /** 回填率：经过钳制或回填的样本占比；空列表返回 0.0。 */
    fun recoveryRatio(results: List<HingeLeafBlankResult>): Double {
        if (results.isEmpty()) return 0.0
        return results.count { it.clamped }.toDouble() / results.size.toDouble()
    }

    /** 合法直通率：未做任何归一化的样本占比；空列表返回 0.0。 */
    fun validRatio(results: List<HingeLeafBlankResult>): Double {
        if (results.isEmpty()) return 0.0
        return results.count { it.ok }.toDouble() / results.size.toDouble()
    }

    /** 全部结果是否都归一化为有限值：兜底口径的硬验收线。 */
    fun allFinite(results: List<HingeLeafBlankResult>): Boolean = results.all {
        it.normalizedLength.isFinite() &&
            it.normalizedWidth.isFinite() &&
            it.normalizedHeight.isFinite() &&
            it.normalizedThickness.isFinite()
    }

    /** 是否存在指定类别：报表筛异常口径时用。 */
    fun hasCategory(
        results: List<HingeLeafBlankResult>,
        category: HingeLeafBlankCategory
    ): Boolean = results.any { it.category == category }

    /** 各类别中最大归一化边长：回填后形制分布的上沿参考；空列表返回 0.0。 */
    fun maxNormalizedSide(results: List<HingeLeafBlankResult>): Double {
        if (results.isEmpty()) return 0.0
        return results.maxOf {
            max(max(it.normalizedLength, it.normalizedWidth), it.normalizedHeight)
        }
    }

    /** 各类别中最小归一化边长：回填后形制分布的下沿参考；空列表返回 0.0。 */
    fun minNormalizedSide(results: List<HingeLeafBlankResult>): Double {
        if (results.isEmpty()) return 0.0
        return results.minOf {
            min(min(it.normalizedLength, it.normalizedWidth), it.normalizedHeight)
        }
    }

    /** 指定类别占比：该类条数占全部样本比例；空列表返回 0.0。 */
    fun categoryRatio(
        results: List<HingeLeafBlankResult>,
        category: HingeLeafBlankCategory
    ): Double {
        if (results.isEmpty()) return 0.0
        return countOfCategory(results, category).toDouble() / results.size.toDouble()
    }

    /** 出现次数最多的类别：批次性异常口径定位；全空返回 null。 */
    fun mostFrequentCategory(results: List<HingeLeafBlankResult>): HingeLeafBlankCategory? =
        results.groupingBy { it.category }
            .eachCount()
            .maxByOrNull { it.value }
            ?.key

    /** 归一化板厚清单：逐件列出回填/钳制后的板厚，供板厚分布核对。 */
    fun normalizedThicknesses(results: List<HingeLeafBlankResult>): List<Double> =
        results.map { it.normalizedThickness }

    /** 平均归一化板厚：合法与回填样本一并计入；空列表返回 0.0。 */
    fun avgNormalizedThickness(results: List<HingeLeafBlankResult>): Double {
        if (results.isEmpty()) return 0.0
        return results.sumOf { it.normalizedThickness } / results.size
    }

    /** 回填条数：经过钳制或默认值回填的样本数；与汇总 recoveredCount 对齐。 */
    fun clampedCount(results: List<HingeLeafBlankResult>): Int =
        results.count { it.clamped }

    /** 合法直通条数：未做任何归一化的样本数；与汇总 validCount 对齐。 */
    fun validCount(results: List<HingeLeafBlankResult>): Int =
        results.count { it.ok }
}
