package io.legado.app.core.text.layout.ruling2

/**
 * 栏间缝宽裁决结果（不可变快照）。
 *
 * 〔避让口径〕正文可把缝宽压到下限，但不得压住界行线：缝宽容不下「一线 + 两侧避让」
 * 即为压线，标 [overTight] 并回弹到安全值。裁决只出建议值，不改写上层排版偏好。
 *
 * @property requestedPx 上层申请的缝宽（px），原样留痕。
 * @property settledPx 裁决落定的缝宽（px），压线时回弹到安全值。
 * @property overTight 申请缝宽压到线、已回弹时置真。
 */
data class GutterPlan(
    val requestedPx: Int,
    val settledPx: Int,
    val overTight: Boolean,
) {

    companion object {

        /** 缝宽下限：再窄正文就要贴住界行线。 */
        const val MIN_GUTTER_PX = 2

        /** 缝宽上限：再宽栏缝喧宾夺主，竖排列数会被挤塌。 */
        const val MAX_GUTTER_PX = 16

        /**
         * 裁决申请缝宽。安全值 = 下限与「线宽 + 两侧各一像素避让」取大者；
         * 申请值小于安全值即压线，[overTight] 置真、settled 回弹到安全值；
         * 落在上下限之间原样落；超上限收回到上限；负申请值按零计再判压线。
         */
        fun settle(requestedPx: Int, lineWidthPx: Int): GutterPlan {
            val safe = MIN_GUTTER_PX.coerceAtLeast(lineWidthPx + 1)
            val floor = requestedPx.coerceAtLeast(0)
            val overTight = floor < safe
            val settled = when {
                overTight -> safe
                floor > MAX_GUTTER_PX -> MAX_GUTTER_PX
                else -> floor
            }
            return GutterPlan(requestedPx = requestedPx, settledPx = settled, overTight = overTight)
        }
    }
}
