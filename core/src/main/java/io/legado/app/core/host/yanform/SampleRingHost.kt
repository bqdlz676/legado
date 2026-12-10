package io.legado.app.core.host.yanform

/**
 * 墨滴落纸采样环 · 宿主状态机与计算层。
 * 职责：校验输入 → 装载干净样本 → 推算边缘锐度 / 外晕半径 / 中心浓度 → 产出只读快照。
 * 本类不持有平台依赖，可在纯 JVM 单测中逐分支驱动。
 */

/** 计算结果包装：错误码与快照同出，快照永不为 null。 */
data class RingResult(
    val code: RingErrorCode,
    val stats: SampleRingStats
)

class SampleRingHost {

    /** 当前已装载的干净样本；未成功装载时为 null，对外不暴露。 */
    private var loaded: RingValidSample? = null

    /** 最近一次计算快照；初始即空态快照，保证任何时刻 currentStats() 都有确定返回。 */
    private var snapshot: SampleRingStats = SampleRingStats.empty()

    /** 晕散系数：纸纤维渗化经验倍率，外晕半径 = 半径 × (1 - 不透明度) × 本系数。 */
    private val haloGain = 1.35

    /** 均值保护分母：避免全 0 样本做除法时除零，ε 取 1e-6。 */
    private val epsilon = 1e-6

    /**
     * 主入口：分析一帧采样环。
     * 流程：validate → 过滤 NaN 装载 → 三项推算 → 写快照。
     * 校验失败时保留空态快照并把错误码带进结果，不抛异常。
     * 为什么校验与推算收口在本方法：状态只通过当前快照对外可见，外部不就地改装载记录，
     * 保证任何时刻 currentStats() 都是上一帧的确定结果，失败帧回空态快照而不留脏值。
     */
    fun analyze(input: RingInput): RingResult {
        val code = input.validate()
        if (code != RingErrorCode.OK) {
            snapshot = SampleRingStats.invalid(code)
            loaded = null
            return RingResult(code, snapshot)
        }
        val clean = input.normalizedSamples()
        val valid = RingValidSample(input.radius, input.opacity, clean, clean.size)
        loaded = valid
        val center = centerConcentration(valid)
        val sharp = edgeSharpness(valid)
        val halo = haloRadius(valid)
        val innerMean = mean(valid.innerSamples())
        val outerMean = mean(valid.outerSamples())
        val spread = valid.spread()
        val haloRatio = if (valid.radius > 0.0) halo / valid.radius else 0.0
        val slope = transitionSlope(innerMean, outerMean, valid.validCount)
        val density = ringDensity(valid.radius, valid.validCount)
        snapshot = SampleRingStats(
            valid = true,
            errorCode = RingErrorCode.OK,
            edgeSharpness = sharp,
            haloRadius = halo,
            centerConcentration = center,
            validSampleCount = valid.validCount,
            innerMean = innerMean,
            outerMean = outerMean,
            bandSpread = spread,
            haloLevel = classifyHalo(haloRatio),
            sharpLevel = classifySharp(sharp),
            transitionSlope = slope,
            ringDensity = density,
            concentrationBand = ConcentrationBand.of(innerMean),
            multiRing = valid.innerCount() + valid.outerCount() > RingThreshold.SINGLE_SAMPLE,
            meanSample = valid.mean(),
            sampleSpacing = input.sampleSpacing()
        )
        return RingResult(RingErrorCode.OK, snapshot)
    }

    /** 中心浓度：内环均值 × 不透明度。为什么乘不透明度：墨越淡，纸面留存浓度按比例折减。 */
    private fun centerConcentration(s: RingValidSample): Double {
        val inner = s.innerSamples()
        val mean = mean(inner)
        return clamp01(mean * s.opacity)
    }

    /**
     * 边缘锐度：(内环均值 - 外环均值) / (内环均值 + ε)。
     * 为什么这么算：锐边表现为内浓外淡，内外差越大锐度越高；分母用内环均值做归一，
     * 使不同浓淡量级的墨滴可横向比较。结果钳到 [0,1]，负差（外浓内淡）按 0 计。
     * 适用条件：内环、外环都有有效样本；单滴样本内外环重合，锐度自然为 0。
     */
    private fun edgeSharpness(s: RingValidSample): Double {
        val innerMean = mean(s.innerSamples())
        val outerMean = mean(s.outerSamples())
        val raw = (innerMean - outerMean) / (innerMean + epsilon)
        return clamp01(raw)
    }

    /**
     * 外晕半径：半径 × (1 - 不透明度) × 晕散系数。
     * 为什么用 (1 - 不透明度)：淡墨在纸上渗得更开，浓墨聚而不散；
     * 半径 0 时外晕恒为 0，不产生负晕。
     */
    private fun haloRadius(s: RingValidSample): Double {
        val fade = 1.0 - s.opacity
        return s.radius * fade * haloGain
    }

    /**
     * 过渡斜率：内外环均值差 / 有效样本数。
     * 为什么除以样本数：样本越多，每环浓度递降越平缓，斜率刻画单位采样步长上的落墨落差。
     */
    private fun transitionSlope(innerMean: Double, outerMean: Double, count: Int): Double {
        val steps = if (count > 0) count else 1
        return (innerMean - outerMean) / steps
    }

    /** 环面密度：有效样本数 / 半径；半径 0 时记 0，不除零。 */
    private fun ringDensity(radius: Double, count: Int): Double {
        if (radius <= 0.0) return 0.0
        return count / radius
    }

    /** 列表均值：空列表返回 0，由调用方按有效样本数兜底。 */
    private fun mean(values: List<Double>): Double {
        if (values.isEmpty()) return 0.0
        var sum = 0.0
        for (v in values) sum += v
        return sum / values.size
    }

    /** 按外晕比值分级：阈值 0.35 / 0.8 对应紧边、中等、宽晕三档经验区间。 */
    private fun classifyHalo(ratio: Double): HaloLevel = when {
        ratio <= RingThreshold.HALO_TIGHT -> HaloLevel.TIGHT
        ratio <= RingThreshold.HALO_WIDE -> HaloLevel.MODERATE
        else -> HaloLevel.WIDE
    }

    /** 按锐度归一值分级：三等分 [0,1]，边界 0.33 / 0.66 归高档。 */
    private fun classifySharp(sharp: Double): SharpLevel = when {
        sharp >= RingThreshold.SHARP_SHARP -> SharpLevel.SHARP
        sharp >= RingThreshold.SHARP_SOFT -> SharpLevel.SOFT
        else -> SharpLevel.BLUR
    }

    /** 钳到 [0,1]：浓度与锐度都是归一量，越界值不允许流出计算层。 */
    private fun clamp01(v: Double): Double {
        if (v.isNaN()) return 0.0
        if (v < 0.0) return 0.0
        if (v > 1.0) return 1.0
        return v
    }

    /** 只读快照：外部只能取当前快照引用，不能改字段。 */
    fun currentStats(): SampleRingStats = snapshot

    /** 是否已成功装载一帧干净样本；供界面层判断是否有可渲染数据。 */
    fun isLoaded(): Boolean = loaded != null

    /** 当前装载样本的内外环方向；未装载返回 0。 */
    fun loadedDirection(): Int = loaded?.innerOuterDirection() ?: 0
}
