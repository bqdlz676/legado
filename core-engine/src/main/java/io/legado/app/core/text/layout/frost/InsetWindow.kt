package io.legado.app.core.text.layout.frost

/**
 * 内收后可采样区域矩形：整层四周各内收 [FrostSpec.insetPx]，模糊只在该矩形内采样。
 * 卷积核探到矩形外会取层外补边，边距不够就透出一圈黑边，故采样区必须先内收。
 *
 * 〔塌陷口径〕采样区宽或高 ≤0 判 [collapsed]：浮层太小、内收把可用面积吃光，
 * 此时模糊退化为纯色叠层，不再卷积；上层应回头降模糊半径，而不是硬探层外。
 *
 * @property leftX 采样区左沿（含）。
 * @property topY 采样区上沿（含）。
 * @property rightX 采样区右沿（半开）。
 * @property bottomY 采样区下沿（半开）。
 * @property widthPx 采样区宽（px）。
 * @property heightPx 采样区高（px）。
 * @property collapsed 宽或高 ≤0；退化纯色，不再采样。
 */
data class InsetWindow(
    val leftX: Int,
    val topY: Int,
    val rightX: Int,
    val bottomY: Int,
    val widthPx: Int,
    val heightPx: Int,
    val collapsed: Boolean,
) {

    companion object {

        /**
         * 由整层宽高与规格算内收矩形。层宽 / 层高为负按 0 兜底；塌陷时矩形落全零，
         * 不吐负宽、不抛。区间半开：[leftX, rightX) × [topY, bottomY)。
         */
        fun window(layerW: Int, layerH: Int, spec: FrostSpec): InsetWindow {
            val safeW = layerW.coerceAtLeast(0)
            val safeH = layerH.coerceAtLeast(0)
            val inset = spec.insetPx.coerceAtLeast(0)

            val left = inset
            val top = inset
            val right = safeW - inset
            val bottom = safeH - inset
            val width = right - left
            val height = bottom - top

            if (width <= 0 || height <= 0) {
                return InsetWindow(0, 0, 0, 0, 0, 0, collapsed = true)
            }
            return InsetWindow(left, top, right, bottom, width, height, collapsed = false)
        }
    }
}
