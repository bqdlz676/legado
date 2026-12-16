package io.legado.app.core.text.layout.dropcap

/**
 * 下沉字占位盒：纯几何格占，不读资产、不做绘制。
 *
 * 〔坐标口径〕横排语境下盒贴版心左沿；纵向半开区间 [topY, bottomY)，行高线归属不重复计算，
 * 与图文绕排同一套纵向口径。盒宽按「占列 × 正文字宽」记，盒高按「下沉行数 × 行高」记。
 *
 * @property topY 盒顶 y（px）。
 * @property leftX 盒左沿 x（px）。
 * @property widthPx 盒宽（px）。
 * @property heightPx 盒高（px）。
 * @property sinkLines 盒覆盖的正文行数。
 */
data class DropBox(
    val topY: Float,
    val leftX: Float,
    val widthPx: Float,
    val heightPx: Float,
    val sinkLines: Int,
) {

    /** 右沿 x（不含）。 */
    val rightX: Float get() = leftX + widthPx

    /** 底沿 y（不含）。 */
    val bottomY: Float get() = topY + heightPx

    /**
     * 判某点是否落在下沉区内：含左沿 / 上沿，不含右沿 / 下沿。
     * 为什么半开：行高线同时是上一行底沿与下一行顶沿，半开区间避免一行被重复避让两次。
     */
    fun overlapsText(x: Float, y: Float): Boolean =
        x >= leftX && x < rightX && y >= topY && y < bottomY

    companion object {

        /**
         * 由规格落盒：盒顶贴首行顶，盒左沿贴版心左起。
         *
         * @param spec 下沉规格。
         * @param topY 首行顶 y（px）。
         * @param leftX 盒左沿 x（px），默认 0。
         * @param lineHeightPx 正文单行行高（px）。
         */
        fun of(spec: DropSpec, topY: Float, leftX: Float = 0f, lineHeightPx: Float): DropBox {
            val widthPx = spec.columns * spec.bodySizePx
            val heightPx = spec.sinkLines * lineHeightPx
            return DropBox(
                topY = topY,
                leftX = leftX,
                widthPx = widthPx,
                heightPx = heightPx,
                sinkLines = spec.sinkLines,
            )
        }
    }
}
