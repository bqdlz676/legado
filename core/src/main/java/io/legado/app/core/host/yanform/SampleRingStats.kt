package io.legado.app.core.host.yanform

/**
 * 采样环 · 只读快照。
 * 所有字段为 val，构造后不可变；错误路径也产出字段齐全的快照，禁止 null 流出。
 */
data class SampleRingStats(
    val valid: Boolean,
    val errorCode: RingErrorCode,
    val edgeSharpness: Double,
    val haloRadius: Double,
    val centerConcentration: Double,
    val validSampleCount: Int,
    val innerMean: Double,
    val outerMean: Double,
    val bandSpread: Double,
    val haloLevel: HaloLevel,
    val sharpLevel: SharpLevel,
    val transitionSlope: Double,
    val ringDensity: Double,
    val concentrationBand: ConcentrationBand,
    val multiRing: Boolean,
    val meanSample: Double,
    val sampleSpacing: Double
) {

    companion object {

        /** 空态快照：未分析任何输入时的确定初始值，分级落最保守档。 */
        fun empty(): SampleRingStats = SampleRingStats(
            valid = false,
            errorCode = RingErrorCode.SAMPLE_EMPTY,
            edgeSharpness = 0.0,
            haloRadius = 0.0,
            centerConcentration = 0.0,
            validSampleCount = 0,
            innerMean = 0.0,
            outerMean = 0.0,
            bandSpread = 0.0,
            haloLevel = HaloLevel.TIGHT,
            sharpLevel = SharpLevel.BLUR,
            transitionSlope = 0.0,
            ringDensity = 0.0,
            concentrationBand = ConcentrationBand.FAINT,
            multiRing = false,
            meanSample = 0.0,
            sampleSpacing = 0.0
        )

        /** 非法输入快照：错误码原样带入，三项指标归零，避免界面读到脏值。 */
        fun invalid(code: RingErrorCode): SampleRingStats = SampleRingStats(
            valid = false,
            errorCode = code,
            edgeSharpness = 0.0,
            haloRadius = 0.0,
            centerConcentration = 0.0,
            validSampleCount = 0,
            innerMean = 0.0,
            outerMean = 0.0,
            bandSpread = 0.0,
            haloLevel = HaloLevel.TIGHT,
            sharpLevel = SharpLevel.BLUR,
            transitionSlope = 0.0,
            ringDensity = 0.0,
            concentrationBand = ConcentrationBand.FAINT,
            multiRing = false,
            meanSample = 0.0,
            sampleSpacing = 0.0
        )
    }

    /** 内外环均值差：正值表示内浓外淡，供界面画墨边收敛方向。 */
    fun innerOuterGap(): Double = innerMean - outerMean

    /** 是否可渲染：有效且至少有一个有效样本。 */
    fun renderable(): Boolean = valid && validSampleCount > 0

    /** 是否内浓外淡：内外环差为正且成环。 */
    fun innerDenser(): Boolean = multiRing && innerOuterGap() > 0.0

    /** 晕散是否偏宽：落 MODERATE 或 WIDE 即偏宽。 */
    fun haloWide(): Boolean = haloLevel != HaloLevel.TIGHT
}
