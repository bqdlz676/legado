package io.legado.app.core.text.layout.frame2

/**
 * 版框体例：QUADRUPLE 四周双边、DOUBLE_LEFT_RIGHT 左右双边、SINGLE 四周单边、
 * NONE 无框；UNKNOWN 为脏体例兜底，回落 SINGLE。
 */
enum class FrameStyle { QUADRUPLE, DOUBLE_LEFT_RIGHT, SINGLE, NONE, UNKNOWN }

/**
 * 按体例归一后的一面：线宽 / 内缩沿用输入面的归一值，双线与否由体例覆写。
 */
data class ComposedBorder(
    val side: BorderSide,
    val thicknessPx: Double,
    val insetPx: Double,
    val doubleLine: Boolean,
    val gapPx: Double,
)

/**
 * 四面组合结果。
 *
 * @param style 归一后体例；UNKNOWN 已回落 SINGLE。
 * @param borders 出场面清单；NONE 体例为空。
 * @param filled 输入缺面、已用默认面补齐的留痕；版框不许缺一边。
 * @param bare 体例为 NONE、产空框的留痕。
 * @param assumed 体例未知、回落 SINGLE 的留痕。
 */
data class ComposedFrame(
    val style: FrameStyle,
    val borders: List<ComposedBorder>,
    val filled: Boolean,
    val bare: Boolean,
    val assumed: Boolean,
)

/**
 * 四面线型组合器：按体例把输入面归一成完整四边，缺面补默认面，不画、不绑平台。
 */
object Compose {

    /** 四面固定次序；组合与角接都按这份次序落位。 */
    private val FOUR_SIDES = listOf(BorderSide.TOP, BorderSide.BOTTOM, BorderSide.LEFT, BorderSide.RIGHT)

    /**
     * 按体例组合四面。
     *
     * @param borders 输入单面清单；脏方位面在入组合前剔除。
     * @param style 体例名；未知判 invalid 回落 SINGLE 标 [ComposedFrame.assumed]。
     */
    fun compose(borders: List<Border>, style: String?): ComposedFrame {
        val parsed = when (style?.trim()?.uppercase()) {
            "QUADRUPLE" -> FrameStyle.QUADRUPLE
            "DOUBLE_LEFT_RIGHT" -> FrameStyle.DOUBLE_LEFT_RIGHT
            "SINGLE" -> FrameStyle.SINGLE
            "NONE" -> FrameStyle.NONE
            else -> FrameStyle.UNKNOWN
        }
        val assumed = parsed == FrameStyle.UNKNOWN
        val effectiveStyle = if (assumed) FrameStyle.SINGLE else parsed

        if (effectiveStyle == FrameStyle.NONE) {
            return ComposedFrame(
                style = FrameStyle.NONE,
                borders = emptyList(),
                filled = false,
                bare = true,
                assumed = assumed,
            )
        }

        val bySide = borders.filter { !it.invalid }.associateBy { it.side }
        val filled = bySide.size < FOUR_SIDES.size

        val faces = FOUR_SIDES.map { side ->
            val source = bySide[side]
            val doubleLine = when (effectiveStyle) {
                FrameStyle.QUADRUPLE -> true
                FrameStyle.DOUBLE_LEFT_RIGHT -> side == BorderSide.LEFT || side == BorderSide.RIGHT
                FrameStyle.SINGLE -> false
                FrameStyle.NONE -> false
                FrameStyle.UNKNOWN -> false
            }
            ComposedBorder(
                side = side,
                thicknessPx = source?.effectiveThicknessPx ?: Border.DEFAULT_THICKNESS_PX,
                insetPx = source?.effectiveInsetPx ?: Border.DEFAULT_INSET_PX,
                doubleLine = doubleLine,
                gapPx = source?.effectiveGapPx ?: Border.DEFAULT_GAP_PX,
            )
        }

        return ComposedFrame(
            style = effectiveStyle,
            borders = faces,
            filled = filled,
            bare = false,
            assumed = assumed,
        )
    }
}
