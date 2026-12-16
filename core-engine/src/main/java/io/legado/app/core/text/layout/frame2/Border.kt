package io.legado.app.core.text.layout.frame2

/**
 * 版框四面方位；UNKNOWN 为脏方位兜底面，组合层跳过该面。
 */
enum class BorderSide { TOP, BOTTOM, LEFT, RIGHT, UNKNOWN }

/**
 * 单面版框线规格：方位、线宽、内缩、是否双线。
 *
 * 〔归一〕脏输入就地兜底不抛异常：
 * - side 不属四面判 [invalid]，跳过该面并标 [assumed]；
 * - thicknessPx ≤0 回落 1px 标 [assumed]；线宽为零或负在屏上等于没框；
 * - insetPx <0 钳到 0 标 [clamped]；内缩为负会把线画进版心；
 * - 双线间距默认 3px，间距小于线宽两倍判 [tooClose] 并抬到两倍——内外两线贴到一起，
 *   屏上看起来就是一条粗线，双线语义作废。
 *
 * 本件只算几何与留痕，不画线、不绑平台。
 */
class Border(
    side: String?,
    val thicknessPx: Double,
    val insetPx: Double,
    val doubleLine: Boolean,
    gapPx: Double? = null,
) {
    /** 归一后面位；UNKNOWN 表示脏方位。 */
    val side: BorderSide

    /** 规格含脏成分：方位不认，组合层不出该面。 */
    val invalid: Boolean

    /** 方位 / 线宽脏值已回落默认档的留痕。 */
    val assumed: Boolean

    /** 内缩为负已钳到 0 的留痕。 */
    val clamped: Boolean

    /** 双线间距小于两倍线宽、已被抬到两倍的留痕。 */
    val tooClose: Boolean

    /** 归一后线宽 px。 */
    val effectiveThicknessPx: Double

    /** 归一后内缩 px。 */
    val effectiveInsetPx: Double

    /** 归一后内外两线间距 px。 */
    val effectiveGapPx: Double

    init {
        val parsed = when (side?.trim()?.uppercase()) {
            "TOP" -> BorderSide.TOP
            "BOTTOM" -> BorderSide.BOTTOM
            "LEFT" -> BorderSide.LEFT
            "RIGHT" -> BorderSide.RIGHT
            else -> BorderSide.UNKNOWN
        }
        this.side = parsed
        val thicknessAssumed = thicknessPx <= 0.0
        invalid = parsed == BorderSide.UNKNOWN || thicknessAssumed
        assumed = invalid
        val baseThickness = if (thicknessAssumed) DEFAULT_THICKNESS_PX else thicknessPx
        effectiveThicknessPx = baseThickness

        clamped = insetPx < 0.0
        effectiveInsetPx = if (clamped) DEFAULT_INSET_PX else insetPx

        val rawGap = gapPx ?: DEFAULT_GAP_PX
        val minGap = baseThickness * MIN_GAP_RATIO
        tooClose = doubleLine && rawGap < minGap
        effectiveGapPx = if (tooClose) minGap else rawGap
    }

    companion object {
        /** 线宽脏值回落档：1px 是多数屏上不断线的最低整数线宽。 */
        const val DEFAULT_THICKNESS_PX: Double = 1.0

        /** 内缩默认档：贴边画，不缩进版心。 */
        const val DEFAULT_INSET_PX: Double = 0.0

        /** 双线内外间距默认档：3px 留出一眼可辨的缝。 */
        const val DEFAULT_GAP_PX: Double = 3.0

        /** 双线间距下限倍数：小于两倍线宽，两线会黏成一条粗线。 */
        const val MIN_GAP_RATIO: Double = 2.0
    }
}
