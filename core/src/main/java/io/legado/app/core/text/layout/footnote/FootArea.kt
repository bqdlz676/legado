package io.legado.app.core.text.layout.footnote

import kotlin.math.floor

/**
 * 页脚可用区：尺寸全部由上层注入，本层不读全局字号、行距与版心边距。
 *
 * @property maxHeight 页脚可用总高（px）：从正文区下沿到版心底。
 * @property lineHeight 注文单行行高（px）；与正文行高解耦，可单独调。
 * @property separatorHeight 注文与正文之间分隔线的占位高（px）；有注时必占，无注时不留。
 */
data class FootArea(
    val maxHeight: Float,
    val lineHeight: Float,
    val separatorHeight: Float,
) {

    /**
     * 可容纳的注文行数：先扣分隔线占位，余下高度按注文行高向下取整。
     *
     * 为什么向下取整：半行高的余量排不下一整行注文，硬塞会让注文下半截贴到版心底沿；
     * 取整后每行注文整行落位，边界干净。lineHeight 非正或高度不足时记 0，不除零。
     */
    fun capacityOf(): Int {
        if (lineHeight <= 0f || maxHeight <= 0f) return 0
        val noteBlockHeight = maxHeight - separatorHeight
        if (noteBlockHeight <= 0f) return 0
        return floor(noteBlockHeight / lineHeight).toInt().coerceAtLeast(0)
    }

    /** 单条注按行数折算的占用高（px）；行数非正或行高非正记 0。 */
    fun noteHeightOf(rows: Int): Float =
        if (rows <= 0 || lineHeight <= 0f) 0f else rows * lineHeight
}
