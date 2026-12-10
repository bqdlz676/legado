package io.legado.app.core.host.yanform

/**
 * 墨滴落纸采样环 · 数据层。
 * 本层只做纯数据装载与不变量校验，不做计算与状态推进；
 * 校验失败一律返回错误码枚举，不抛异常，保证纯 JVM 链路可被测试逐分支覆盖。
 */

/** 采样环校验错误码：调用方按码分支处理，错误路径也产出确定快照。 */
enum class RingErrorCode {
    /** 校验通过，可进入计算。 */
    OK,
    /** 半径为负：纸面尺度不允许反向。 */
    RADIUS_NEGATIVE,
    /** 半径是 NaN：NaN 大小比较恒 false，必须先于区间判断单独拦截。 */
    RADIUS_NAN,
    /** 不透明度是 NaN：同上，先拦 NaN 再拦区间。 */
    OPACITY_NAN,
    /** 不透明度落在 [0,1] 之外：0 全透、1 全遮，超出即非法。 */
    OPACITY_OUT_OF_RANGE,
    /** 环带采样列表为空：没有样本就谈不上锐度与晕散。 */
    SAMPLE_EMPTY,
    /** 环带采样全部为 NaN：有效样本数为 0，单独成码便于定位是“空”还是“脏”。 */
    SAMPLE_ALL_NAN
}

/** 采样阈值常量：集中放本对象，调阈值只改一处，避免散落魔法数。 */
object RingThreshold {
    /** 半径下限：0 为几何原点。 */
    const val MIN_RADIUS = 0.0
    /** 不透明度下限：全透。 */
    const val OPACITY_LOW = 0.0
    /** 不透明度上限：全遮。 */
    const val OPACITY_HIGH = 1.0
    /** 单滴样本条数。 */
    const val SINGLE_SAMPLE = 1
    /** 紧边 / 中等晕散分界（外晕比）。 */
    const val HALO_TIGHT = 0.35
    /** 中等 / 宽晕分界（外晕比）。 */
    const val HALO_WIDE = 0.8
    /** 模糊 / 柔和锐度分界。 */
    const val SHARP_SOFT = 0.33
    /** 柔和 / 锐利锐度分界。 */
    const val SHARP_SHARP = 0.66
}

/** 浓度带宽三档：按内环均值归一值划分，供界面着色。 */
enum class ConcentrationBand {
    /** 浓：均值 ≥ 0.66。 */
    DENSE,
    /** 中：均值 [0.33, 0.66)。 */
    MID,
    /** 淡：均值 < 0.33。 */
    FAINT;

    companion object {
        /** 归一值落档：上闭下开，边界值归高档。 */
        fun of(value: Double): ConcentrationBand = when {
            value >= 0.66 -> DENSE
            value >= 0.33 -> MID
            else -> FAINT
        }
    }
}

/**
 * 采样环原始输入。
 * @param radius 墨滴半径，纸面像素尺度，必须 ≥ 0。
 * @param opacity 不透明度，归一化 [0,1]。
 * @param ringSamples 由内而外排列的环带浓度采样，取值约定 [0,1]，允许混入 NaN 由 Host 过滤。
 */
data class RingInput(
    val radius: Double,
    val opacity: Double,
    val ringSamples: List<Double>
) {

    /**
     * 不变量校验：顺序为 NaN → 区间 → 样本。
     * 为什么先判 NaN：除 isNaN 外的任何大小比较遇到 NaN 都返回 false，
     * 若先写 `radius < 0`，NaN 会漏到区间判断里给出“合法”假象。
     * 适用条件：所有进入 Host 的输入都先过本方法，错误码原样带到快照。
     */
    fun validate(): RingErrorCode {
        if (!radius.isFinite()) return RingErrorCode.RADIUS_NAN
        if (radius < RingThreshold.MIN_RADIUS) return RingErrorCode.RADIUS_NEGATIVE
        if (opacity.isNaN()) return RingErrorCode.OPACITY_NAN
        if (opacity < RingThreshold.OPACITY_LOW || opacity > RingThreshold.OPACITY_HIGH) {
            return RingErrorCode.OPACITY_OUT_OF_RANGE
        }
        if (ringSamples.isEmpty()) return RingErrorCode.SAMPLE_EMPTY
        val hasReal = ringSamples.any { !it.isNaN() }
        if (!hasReal) return RingErrorCode.SAMPLE_ALL_NAN
        return RingErrorCode.OK
    }

    /** 有效样本数：剔除 NaN 后的个数，供 Host 做均值与兜底判断。 */
    fun validSampleCount(): Int = ringSamples.count { !it.isNaN() }

    /** 是否存在至少一个有效样本；空列表与全 NaN 都判否。 */
    fun hasValidSample(): Boolean = ringSamples.any { !it.isNaN() }

    /** 归一化样本：剔除 NaN 后钳到 [0,1]，供下游做不依赖原始脏值的统计。 */
    fun normalizedSamples(): List<Double> = ringSamples
        .filter { !it.isNaN() }
        .map { if (it < 0.0) 0.0 else if (it > 1.0) 1.0 else it }

    /** 是否成环：至少两个样本才能分出内外环。 */
    fun isMultiRing(): Boolean = validSampleCount() >= 2

    /**
     * 样本间距：半径 / (样本数 - 1)。
     * 为什么除样本数减一：n 个点把半径分成 n-1 段；单滴或半径 0 时间距记 0，不除零。
     */
    fun sampleSpacing(): Double {
        val n = ringSamples.size
        return if (radius > 0.0 && n > 1) radius / (n - 1) else 0.0
    }
}

/**
 * 校验通过后的不可变采样记录。
 * 为什么单独成类：Host 状态机只持有过滤后的干净数据，避免每次计算重复判 NaN。
 */
data class RingValidSample(
    val radius: Double,
    val opacity: Double,
    val samples: List<Double>,
    val validCount: Int
) {

    /** 内环样本：列表前半段，靠近墨心；奇数个样本时中点归内环，保证中心浓度有取值。 */
    fun innerSamples(): List<Double> = samples.subList(0, (samples.size + 1) / 2)

    /** 外环样本：列表后半段，靠近晕边；与内环不重叠。 */
    fun outerSamples(): List<Double> = samples.subList((samples.size + 1) / 2, samples.size)

    /** 内环样本个数；供测试核对环带切分是否符合预期。 */
    fun innerCount(): Int = innerSamples().size

    /** 外环样本个数；单滴样本时外环为空，Host 按空均值 0 兜底。 */
    fun outerCount(): Int = outerSamples().size

    /** 全环均值：空列表返回 0，避免除零。 */
    fun mean(): Double {
        if (samples.isEmpty()) return 0.0
        var sum = 0.0
        for (v in samples) sum += v
        return sum / samples.size
    }

    /** 环带极差：最大减最小，刻画整圈浓度起伏；空列表返回 0。 */
    fun spread(): Double {
        if (samples.isEmpty()) return 0.0
        var max = samples[0]
        var min = samples[0]
        for (v in samples) {
            if (v > max) max = v
            if (v < min) min = v
        }
        return max - min
    }

    /** 中位数：偶数个取中间两值均值；空列表返回 0。 */
    fun median(): Double {
        if (samples.isEmpty()) return 0.0
        val sorted = samples.sorted()
        val mid = sorted.size / 2
        return if (sorted.size % 2 == 1) sorted[mid] else (sorted[mid - 1] + sorted[mid]) / 2.0
    }

    /**
     * 内外环浓淡方向：1 内浓外淡，-1 外浓内淡，0 持平。
     * 为什么记方向：界面画墨边收敛时需要知道墨心是聚还是散。
     */
    fun innerOuterDirection(): Int {
        val inner = innerSamples().averageOrZero()
        val outer = outerSamples().averageOrZero()
        return when {
            inner > outer -> 1
            outer > inner -> -1
            else -> 0
        }
    }

    private fun List<Double>.averageOrZero(): Double {
        if (isEmpty()) return 0.0
        var sum = 0.0
        for (v in this) sum += v
        return sum / size
    }
}

/** 晕散程度分级：由外晕半径与墨滴半径的比值落入三档。 */
enum class HaloLevel {
    /** 紧边：比值 ≤ 0.35，墨聚而不散。 */
    TIGHT,
    /** 中等渗化：比值 (0.35, 0.8]。 */
    MODERATE,
    /** 宽晕：比值 > 0.8，淡墨大片洇开。 */
    WIDE
}

/** 边缘锐度分级：由锐度归一值落入三档。 */
enum class SharpLevel {
    /** 模糊：锐度 < 0.33。 */
    BLUR,
    /** 柔和：锐度 [0.33, 0.66)。 */
    SOFT,
    /** 锐利：锐度 ≥ 0.66。 */
    SHARP
}
