package io.legado.app.core.text.layout.grid

/**
 * 版心矩形：正文可落排区，纯几何不可变；原点为页面左上，x 向右、y 向下，
 * 单位与 [PageInsets] 同系。
 *
 * 〔空版心口径〕宽或高 ≤ 0 不造零面积线框兜底：[fromInsets] 与 [inset] 返回 `null`，
 * 调用方按无版心分支显式处理（留白过挤、页面尺寸非法），本层不抛异常、不静默压成线框。
 */
data class TextArea(
    val x: Float,
    val y: Float,
    val width: Float,
    val height: Float,
) {

    /** 右沿 x 坐标（不含）。 */
    val right: Float get() = x + width

    /** 底沿 y 坐标（不含）。 */
    val bottom: Float get() = y + height

    /**
     * 版心中心点（页面坐标系）。
     * @return Pair(centerX, centerY)；空版心不在本件出现，调用前先判非空。
     */
    fun centerOf(): Pair<Float, Float> = x + width / 2f to y + height / 2f

    /**
     * 在本版心内再扣一圈内缩留白，得内版心。
     * 内缩后宽或高 ≤ 0 返回 `null`，不保留零面积框。
     */
    fun inset(by: PageInsets): TextArea? {
        val nextX = x + by.left
        val nextY = y + by.top
        val nextWidth = width - by.left - by.right
        val nextHeight = height - by.top - by.bottom
        if (nextWidth <= 0f || nextHeight <= 0f) return null
        return TextArea(nextX, nextY, nextWidth, nextHeight)
    }

    companion object {

        /**
         * 由页面尺寸与四边留白推版心：版心左上 = (left, top)，宽高 = 页面宽高扣四边。
         * 宽或高 ≤ 0 返回 `null`（不抛、不造空矩形）。
         */
        fun fromInsets(pageWidth: Float, pageHeight: Float, insets: PageInsets): TextArea? {
            val areaWidth = pageWidth - insets.left - insets.right
            val areaHeight = pageHeight - insets.top - insets.bottom
            if (areaWidth <= 0f || areaHeight <= 0f) return null
            return TextArea(
                x = insets.left,
                y = insets.top,
                width = areaWidth,
                height = areaHeight,
            )
        }
    }
}
