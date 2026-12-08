package io.legado.app.core.host.dawnblank

import kotlin.math.abs

/**
 * 空态兜底 Host：六种输入各返回确定对象，不返回 null，不抛异常。
 * 纯数学判定，不依赖系统时钟与平台类型。
 */
class SolarBlankHost {

    private val polarNightThreshold = -6.0
    private val equalTolerance = 1e-9

    /**
     * 分类并兜底。判定优先级写死：空 → 单点 → 全 NaN → 极昼 → 极夜 → 等角 → 正常。
     * 前序类别命中即返回，保证同输入类别唯一、结果确定可复现。
     */
    fun resolve(samples: List<BlankSample>): BlankSafeResult {
        val diagnosis = diagnose(samples)
        val category = categoryOf(diagnosis)
        val valid = samples.filter { it.altitude.isFinite() }
        val maxAltitude = if (valid.isEmpty()) Double.NaN else valid.maxOf { it.altitude }
        val dayLength = dayLengthOf(samples, valid, category)
        val fallback = category != BlankCategory.NORMAL
        return BlankSafeResult(
            category,
            samples.size,
            dayLength,
            maxAltitude,
            fallback,
            hintFor(category).hint
        )
    }

    /**
     * 诊断入口：逐项计算六类标志位，互不覆盖。
     * 标志位与最终类别解耦，便于测试单独核对每一类判据。
     */
    fun diagnose(samples: List<BlankSample>): BlankDiagnosis {
        val valid = samples.filter { it.altitude.isFinite() }
        val allNan = samples.isNotEmpty() && valid.isEmpty()
        val polarDay = valid.isNotEmpty() && valid.all { it.altitude > 0.0 }
        val polarNight = valid.isNotEmpty() && valid.all { it.altitude < polarNightThreshold }
        val allEqual = valid.isNotEmpty() &&
            valid.all { abs(it.altitude - valid[0].altitude) <= equalTolerance }
        val normal = !samples.isEmpty() && samples.size > 1 && !allNan &&
            !polarDay && !polarNight && !allEqual
        return BlankDiagnosis(
            isEmpty = samples.isEmpty(),
            isSingle = samples.size == 1,
            allNan = allNan,
            polarDay = polarDay,
            polarNight = polarNight,
            allEqual = allEqual,
            normal = normal
        )
    }

    /** 按写死优先级把诊断标志位映射为唯一类别。 */
    private fun categoryOf(d: BlankDiagnosis): BlankCategory = when {
        d.isEmpty -> BlankCategory.EMPTY_SAMPLES
        d.isSingle -> BlankCategory.SINGLE_POINT
        d.allNan -> BlankCategory.ALL_NAN
        d.polarDay -> BlankCategory.POLAR_DAY
        d.polarNight -> BlankCategory.POLAR_NIGHT
        d.allEqual -> BlankCategory.ALL_EQUAL_ANGLE
        else -> BlankCategory.NORMAL
    }

    /** 昼长兜底：极昼取满一日；极夜与等角记 0；正常态取高于地平线样本首末差。 */
    private fun dayLengthOf(
        samples: List<BlankSample>,
        valid: List<BlankSample>,
        category: BlankCategory
    ): Int {
        if (category == BlankCategory.POLAR_DAY) return 1440
        if (category == BlankCategory.POLAR_NIGHT) return 0
        if (category == BlankCategory.ALL_EQUAL_ANGLE) return 0
        if (valid.isEmpty()) return 0
        val above = valid.filter { it.altitude > 0.0 }
        if (above.isEmpty()) return 0
        return above.maxOf { it.minute } - above.minOf { it.minute }
    }

    /** 类别对应处置提示；正常态提示数据可直接进入主流程。 */
    fun hintFor(category: BlankCategory): BlankFallbackHint = when (category) {
        BlankCategory.EMPTY_SAMPLES -> BlankFallbackHint(category, "缺少采样，等待补点后再算")
        BlankCategory.SINGLE_POINT -> BlankFallbackHint(category, "仅单点，昼长与走势不可判")
        BlankCategory.ALL_EQUAL_ANGLE -> BlankFallbackHint(category, "高度角持平，按等角兜底")
        BlankCategory.ALL_NAN -> BlankFallbackHint(category, "高度角缺失，需换源重采")
        BlankCategory.POLAR_DAY -> BlankFallbackHint(category, "极昼形态，昼长取满一日")
        BlankCategory.POLAR_NIGHT -> BlankFallbackHint(category, "极夜形态，昼长记零")
        BlankCategory.NORMAL -> BlankFallbackHint(category, "采样正常，进入主流程")
    }
}
