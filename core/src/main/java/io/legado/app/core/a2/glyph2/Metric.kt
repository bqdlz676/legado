package io.legado.app.core.a2.glyph2

import kotlin.math.max

/**
 * 字形度量结果。
 *
 * @param advanceWidth 前进宽（排版走格宽度）；缺字形返豆腐宽，非法时恒 0
 * @param boxLeft 包围盒左缘
 * @param boxTop 包围盒上缘
 * @param boxRight 包围盒右缘
 * @param boxBottom 包围盒下缘
 * @param missing true＝字体里缺这个字形，走豆腐支路
 * @param invalid true＝码点非法或字号非正，度量值不可信
 */
data class GlyphMetric(
    val advanceWidth: Double,
    val boxLeft: Int,
    val boxTop: Int,
    val boxRight: Int,
    val boxBottom: Int,
    val missing: Boolean,
    val invalid: Boolean,
)

/**
 * 字形度量：前进宽与包围盒。
 *
 * 本层是纯 JVM 内核，不接字体引擎轮廓解析；宽度按字号比例给占位度量，
 * 真实字形轮廓由装配端接字体引擎后回填。缺字形标 missing 返豆腐宽度，
 * 绝不返回 0——前进宽为 0 会让排版把下一个字叠上来，比豆腐框更难排查。
 */
object GlyphMetrics {

    /** 豆腐宽占字号比例：等宽占位，保证缺字也占一格不压后排。 */
    const val TOFU_FRACTION = 0.5

    /** 常规字形前进宽占字号比例的占位估值。 */
    private const val DEFAULT_ADVANCE_FRACTION = 0.55

    /**
     * 度量单个字形。
     *
     * @param font 字体标识；纯内核不解析字体，仅留作上层装配与缓存键位
     * @param codePoint 码点；越界或代理区判 invalid
     * @param sizePx 字号（像素）；≤0 判 invalid
     * @param present 字体里是否存在该字形；false 走缺字豆腐支路
     * @param recorder 可选画像累加器；不传则只返回结果不计数
     */
    fun measure(
        font: String,
        codePoint: Int,
        sizePx: Int,
        present: Boolean = true,
        recorder: GlyphStatsRecorder? = null,
    ): GlyphMetric {
        if (sizePx <= 0 || !isValidCodePoint(codePoint)) {
            recorder?.recordInvalid()
            return GlyphMetric(0.0, 0, 0, 0, 0, missing = false, invalid = true)
        }

        if (!present) {
            recorder?.recordMissing()
            val tofuWidth = max(sizePx * TOFU_FRACTION, 1.0)
            recorder?.recordAdvance(tofuWidth)
            return GlyphMetric(
                advanceWidth = tofuWidth,
                boxLeft = 0,
                boxTop = 0,
                boxRight = tofuWidth.toInt(),
                boxBottom = sizePx,
                missing = true,
                invalid = false,
            )
        }

        val advance = sizePx * DEFAULT_ADVANCE_FRACTION
        recorder?.recordAdvance(advance)
        return GlyphMetric(
            advanceWidth = advance,
            boxLeft = 0,
            boxTop = 0,
            boxRight = advance.toInt(),
            boxBottom = sizePx,
            missing = false,
            invalid = false,
        )
    }
}
