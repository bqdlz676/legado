package io.legado.app.core.text.layout.symmetry

/**
 * 页码落位结果。
 *
 * @property leftYPx 左页页码盒顶边 y（px）；横排两页同高。
 * @property rightYPx 右页页码盒顶边 y（px）；与左页相等。
 * @property leftXPx 左页页码外侧 x（px）；竖排对齐轴时使用，横排留 0。
 * @property rightXPx 右页页码外侧 x（px）；竖排对齐轴时使用，横排留 0。
 * @property footerHeightPx 钳后页码盒高（px）。
 * @property clamped 盒高 ≤0 兜底默认值，或超过页高 1/4 被钳到 1/4。
 * @property verticalAxis 竖排：页码改沿 x 槽位对齐，y 仅作备份。
 * @property invalid 坏规格或页高非正：坐标全零。
 */
data class FooterResult(
    val leftYPx: Int,
    val rightYPx: Int,
    val leftXPx: Int,
    val rightXPx: Int,
    val footerHeightPx: Int,
    val clamped: Boolean,
    val verticalAxis: Boolean,
    val invalid: Boolean,
)

/**
 * 对开页码对齐：左右页码落在同一高度；竖排时改按 x 外侧槽位对齐。
 *
 * 为什么盒高先兜底再封顶：≤0 的盒高没有版面意义，先落默认值；默认值若仍超过页高 1/4
 * （极小页），再封到 1/4，保证页码盒不吞掉正文地脚。页高由上层注入，本件不绑画布。
 */
object FooterAlign {

    /** 盒高兜底值（px）；规格切片未给，按常规页码条高取。 */
    const val DEFAULT_FOOTER_HEIGHT = 24

    /** 盒高上限系数：不超过页高的 1/4，防止页码盒吃掉正文。 */
    const val MAX_HEIGHT_RATIO = 4

    /**
     * @param spec 对开规格；[SpreadSpec.invalid] 时退零坐标。
     * @param pageHeightPx 单页高（px）；≤0 退 invalid。
     * @param footerHeightPx 请求页码盒高（px）。
     */
    fun footer(
        spec: SpreadSpec,
        pageHeightPx: Int,
        footerHeightPx: Int,
    ): FooterResult {
        if (spec.invalid || pageHeightPx <= 0) {
            return FooterResult(
                leftYPx = 0,
                rightYPx = 0,
                leftXPx = 0,
                rightXPx = 0,
                footerHeightPx = 0,
                clamped = false,
                verticalAxis = spec.vertical,
                invalid = true,
            )
        }

        val maxH = pageHeightPx / MAX_HEIGHT_RATIO
        var h = footerHeightPx
        var clamped = false

        if (h <= 0) {
            h = DEFAULT_FOOTER_HEIGHT
            clamped = true
        }
        if (h > maxH) {
            h = maxH
            clamped = true
        }

        // 横排：地脚盒顶边 y，左右同高。
        val y = pageHeightPx - h
        val spreadW = spec.leftW + spec.gutter + spec.rightW

        // 竖排：页码靠外侧，左页外侧在左、右页外侧在右；横排 x 不参与落位，留 0。
        val leftX: Int
        val rightX: Int
        if (spec.vertical) {
            leftX = 0
            rightX = spreadW
        } else {
            leftX = 0
            rightX = 0
        }

        return FooterResult(
            leftYPx = y,
            rightYPx = y,
            leftXPx = leftX,
            rightXPx = rightX,
            footerHeightPx = h,
            clamped = clamped,
            verticalAxis = spec.vertical,
            invalid = false,
        )
    }
}
