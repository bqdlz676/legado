package io.legado.app.core.text.layout.spread

/**
 * 对开请求模式：单页通栏 / 摊开双页。
 */
enum class SpreadMode {

    /** 单页：整屏一块版心，无书脊。 */
    SINGLE,

    /** 对开：左右两页沿书脊并列。 */
    SPREAD,
}

/**
 * 页方位（本包自洽，不引 grid 包的同名词）。
 */
enum class SpreadSide {

    /** 对开左页：书脊在本页右沿。 */
    LEFT,

    /** 对开右页：书脊在本页左沿。 */
    RIGHT,

    /** 单页：无跨页镜像。 */
    SINGLE,
}

/**
 * 页面内矩形：原点左上，x 向右、y 向下，单位与页面同系；纯几何不可变。
 */
data class SpreadRect(
    val x: Float,
    val y: Float,
    val width: Float,
    val height: Float,
    val side: SpreadSide,
) {

    /** 右沿 x（不含）。 */
    val right: Float get() = x + width

    /** 底沿 y（不含）。 */
    val bottom: Float get() = y + height
}

/**
 * 对开布局：按页面宽高推出单页 / 对开两套落点。
 *
 * 〔书脊口径〕对开时书脊落在页面中线，中线两侧各留一道内白（[spineInset]），
 * 左页右沿不越过中线减内白，右页左沿不越过中线加内白；两页矩形不重叠。
 *
 * 〔降级口径〕请求对开，但扣完外白与书脊内白后半幅宽仍不足最小页宽时，
 * 退化为单页并置 [singleOnly]；降级只改落点，不改页面尺寸与留白。上层接到
 * 降级标记须作废已按对开排好的分页结果重算，本层不静默回写请求模式。
 */
data class SpreadLayout(
    val mode: SpreadMode,
    /** 请求对开被宽幅压回单页时为 `true`；请求即单页时为 `false`。 */
    val singleOnly: Boolean,
    /** 书脊中线 x；单页记 0，不参与落位。 */
    val spineCenterX: Float,
    /** 书脊两侧内白（每侧，单位同页面）。 */
    val spineInset: Float,
    val single: SpreadRect,
    val left: SpreadRect?,
    val right: SpreadRect?,
) {

    /** 对开是否成立：模式为 SPREAD 且左右矩形齐备。 */
    val isSpread: Boolean
        get() = mode == SpreadMode.SPREAD && left != null && right != null

    companion object {

        /**
         * 求解布局。
         *
         * @param pageWidth 页面宽；非正按 0 钳制。
         * @param pageHeight 页面高；非正按 0 钳制。
         * @param requested 请求模式。
         * @param spineInset 书脊每侧内白；负值按 0 钳制。
         * @param minPageWidth 单页最小宽；低于此宽的半幅不允许成立对开。
         * @param outerMargin 页面四边外白（上下左右同值）；负值按 0 钳制。
         */
        fun of(
            pageWidth: Float,
            pageHeight: Float,
            requested: SpreadMode,
            spineInset: Float,
            minPageWidth: Float,
            outerMargin: Float = 0f,
        ): SpreadLayout {
            val w = pageWidth.coerceAtLeast(0f)
            val h = pageHeight.coerceAtLeast(0f)
            val inset = spineInset.coerceAtLeast(0f)
            val minW = minPageWidth.coerceAtLeast(0f)
            val outer = outerMargin.coerceAtLeast(0f)

            val singleRect = SpreadRect(
                x = outer,
                y = outer,
                width = (w - outer * 2f).coerceAtLeast(0f),
                height = (h - outer * 2f).coerceAtLeast(0f),
                side = SpreadSide.SINGLE,
            )

            if (requested == SpreadMode.SINGLE) {
                return SpreadLayout(
                    mode = SpreadMode.SINGLE,
                    singleOnly = false,
                    spineCenterX = 0f,
                    spineInset = inset,
                    single = singleRect,
                    left = null,
                    right = null,
                )
            }

            // 可行性：扣完外白与书脊两侧内白后，半幅宽仍够最小页宽才摊得开。
            val usable = w - outer * 2f - inset * 2f
            val half = usable / 2f
            val feasible = w > 0f && h > 0f && usable > 0f && half >= minW

            if (!feasible) {
                return SpreadLayout(
                    mode = SpreadMode.SINGLE,
                    singleOnly = true,
                    spineCenterX = 0f,
                    spineInset = inset,
                    single = singleRect,
                    left = null,
                    right = null,
                )
            }

            val spineX = w / 2f
            val left = SpreadRect(
                x = outer,
                y = outer,
                width = spineX - inset - outer,
                height = h - outer * 2f,
                side = SpreadSide.LEFT,
            )
            val right = SpreadRect(
                x = spineX + inset,
                y = outer,
                width = w - outer - spineX - inset,
                height = h - outer * 2f,
                side = SpreadSide.RIGHT,
            )
            return SpreadLayout(
                mode = SpreadMode.SPREAD,
                singleOnly = false,
                spineCenterX = spineX,
                spineInset = inset,
                single = singleRect,
                left = left,
                right = right,
            )
        }
    }
}
