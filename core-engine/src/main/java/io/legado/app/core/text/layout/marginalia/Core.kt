package io.legado.app.core.text.layout.marginalia

/**
 * 版心矩形：左上 (x, y)、宽 w、高 h，纯几何，不读资产、不做绘制。
 *
 * @property x 左沿 x（含外侧留白之后）。
 * @property y 上沿 y（含天头留白之后）。
 * @property w 可排宽（px）。
 * @property h 可排高（px）。
 */
data class CoreRect(
    val x: Float,
    val y: Float,
    val w: Float,
    val h: Float,
) {
    /** 右沿 x 坐标（不含）。 */
    val right: Float get() = x + w

    /** 底沿 y 坐标（不含）。 */
    val bottom: Float get() = y + h

    /** 可排面积（px²），供统计均值回源。 */
    val area: Float get() = w * h

    companion object {
        /** 空矩形：宽高恒 0，非法输入回落用，不被误读成跑过一趟但版心为 0。 */
        val Empty: CoreRect = CoreRect(0f, 0f, 0f, 0f)
    }
}

/**
 * 版心结算回执：矩形 + 收口留痕。
 *
 * @property rect 版心矩形；[invalid] 时为 [CoreRect.Empty]。
 * @property invalid 页宽 / 页高缺失或非法，版心不可信。
 * @property starved 原始留白扣完后版心宽或高小于最小可排门槛。
 * @property shrunk 已把留白等比压到刚好跨过最小可排门槛。
 */
data class CoreResult(
    val rect: CoreRect,
    val invalid: Boolean,
    val starved: Boolean,
    val shrunk: Boolean,
)

/**
 * 版心几何：按留白比在页体内扣出可排矩形，并处理竖排换轴与最小可排兜底。
 *
 * 〔横排〕top/bottom 作用于上下，outer/inner 作用于左右。
 * 〔竖排〕显式换轴：outer/inner 作用于上下，top/bottom 作用于左右；
 * 不换轴会把天头误摆到侧边，故竖排与横排结果必须不同。
 */
object Core {
    /** 兜底默认行高（px）：挤瘦后可排高至少留此高度。 */
    const val DEFAULT_LINE_PX: Float = 20f

    /** 兜底默认字宽（px）：挤瘦后可排宽至少留此宽度。 */
    const val DEFAULT_CHAR_PX: Float = 20f

    /**
     * 结算版心矩形。
     *
     * @param ratio 已校验收口的留白比。
     * @param pageW 页宽（px）；≤0 或非有限判 [CoreResult.invalid] 返空矩形。
     * @param pageH 页高（px）；≤0 或非有限判 [CoreResult.invalid] 返空矩形。
     * @param vertical 是否竖排；竖排时上下 / 左右比例显式换轴。
     * @param minLines 最小可排行数；可排高须不低于 minLines × 行高。
     * @param lineHeightPx 单行行高（px），缺省 [DEFAULT_LINE_PX]。
     * @param minCols 最小可排列数；可排宽须不低于 minCols × 字宽。
     * @param charWidthPx 单字宽（px），缺省 [DEFAULT_CHAR_PX]。
     */
    fun core(
        ratio: MarginRatio,
        pageW: Float,
        pageH: Float,
        vertical: Boolean = false,
        minLines: Int = 3,
        lineHeightPx: Float = DEFAULT_LINE_PX,
        minCols: Int = 3,
        charWidthPx: Float = DEFAULT_CHAR_PX,
    ): CoreResult {
        // 页体缺失：无法扣版心，判 invalid 返空矩形，不参与 starved 判定。
        if (!pageW.isFinite() || pageW <= 0f || !pageH.isFinite() || pageH <= 0f) {
            return CoreResult(CoreRect.Empty, invalid = true, starved = false, shrunk = false)
        }

        val topR: Float
        val bottomR: Float
        val leftR: Float
        val rightR: Float
        if (vertical) {
            // 竖排换轴：外/内落上下，天头/地脚落左右。
            topR = ratio.outer
            bottomR = ratio.inner
            leftR = ratio.top
            rightR = ratio.bottom
        } else {
            topR = ratio.top
            bottomR = ratio.bottom
            leftR = ratio.outer
            rightR = ratio.inner
        }

        var top = topR * pageH
        var bottom = bottomR * pageH
        var left = leftR * pageW
        var right = rightR * pageW

        val line = lineHeightPx.coerceAtLeast(0f)
        val char = charWidthPx.coerceAtLeast(0f)
        val minH = minLines.coerceAtLeast(1) * line
        val minW = minCols.coerceAtLeast(1) * char

        var availH = pageH - top - bottom
        var availW = pageW - left - right
        val starved = availW < minW || availH < minH
        var shrunk = false

        if (starved) {
            // 纵向留白压到刚好留 minH：上下按原比例同系数缩，相对肥瘦不变。
            if (availH < minH) {
                val targetH = minH.coerceAtMost(pageH)
                val roomV = (pageH - targetH).coerceAtLeast(0f)
                val occupantV = top + bottom
                if (occupantV > 0f) {
                    val k = (roomV / occupantV).coerceIn(0f, 1f)
                    top *= k
                    bottom *= k
                } else {
                    top = 0f
                    bottom = 0f
                }
                availH = pageH - top - bottom
                shrunk = true
            }
            // 横向留白压到刚好留 minW：左右按原比例同系数缩。
            if (availW < minW) {
                val targetW = minW.coerceAtMost(pageW)
                val roomH = (pageW - targetW).coerceAtLeast(0f)
                val occupantH = left + right
                if (occupantH > 0f) {
                    val k = (roomH / occupantH).coerceIn(0f, 1f)
                    left *= k
                    right *= k
                } else {
                    left = 0f
                    right = 0f
                }
                availW = pageW - left - right
                shrunk = true
            }
        }

        // 兜底：任何残留负宽 / 高压到 0，版心绝不返负尺寸。
        availW = availW.coerceAtLeast(0f)
        availH = availH.coerceAtLeast(0f)

        val rect = CoreRect(x = left, y = top, w = availW, h = availH)
        return CoreResult(rect = rect, invalid = false, starved = starved, shrunk = shrunk)
    }
}
