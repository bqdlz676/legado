package io.legado.app.core.compute.card.watermark.sign

import kotlin.math.ceil
import kotlin.math.min

/**
 * 为什么需要它：底部署名条要定落位——贴底居中或贴底右下，条高按字号档折算，左右留白对称；
 * 本件只出矩形坐标，不拼文案（文案见 [SignatureTexts]）。整数 px，原点左上，x 向右 y 向下。
 */
enum class SignatureAlign {
    /** 贴底居中：条内文案水平居中，左右留白对称。 */
    CENTER,

    /** 贴底右下：文案贴右边距，左侧留白对称于右边距。 */
    BOTTOM_RIGHT,
}

data class SignatureBand(
    val x: Int,
    val y: Int,
    val width: Int,
    val height: Int,
    val align: SignatureAlign,
    val leftMarginPx: Int,
    val rightMarginPx: Int,
) {
    /** 右边 x 坐标（不含）。 */
    val rightPx: Int get() = x + width

    /** 底边 y 坐标（不含）。 */
    val bottomPx: Int get() = y + height
}

object SignatureLayouts {

    /** 署名行高系数：条高 = 字号 × 系数，留出上下呼吸。 */
    const val LINE_HEIGHT_FACTOR: Float = 1.5f

    /**
     * 排署名条。
     * @param canvasWidthPx 画布宽（px，非正当量按 1 兜底）。
     * @param canvasHeightPx 画布高（px，非正当量按 1 兜底）。
     * @param textWidthPx 署名文案估算宽（px，负按 0 兜底）。
     * @param fontSizePx 字号（px，非正当量按 1 兜底）。
     * @param paddingPx 左右与贴底安全留白（px，负钳 0）。
     * @param align 落位对齐档。
     */
    fun arrange(
        canvasWidthPx: Int,
        canvasHeightPx: Int,
        textWidthPx: Int,
        fontSizePx: Int,
        paddingPx: Int,
        align: SignatureAlign,
    ): SignatureBand {
        val w = canvasWidthPx.coerceAtLeast(1)
        val h = canvasHeightPx.coerceAtLeast(1)
        val size = fontSizePx.coerceAtLeast(1)
        val textW = textWidthPx.coerceAtLeast(0)
        val padding = paddingPx.coerceAtLeast(0).coerceAtMost(min(w, h) / 2)
        val bandH = ceil(size * LINE_HEIGHT_FACTOR).toInt().coerceAtLeast(size)
        val bandW = (w - padding * 2).coerceAtLeast(1)
        val ty = (h - padding - bandH).coerceIn(0, (h - bandH).coerceAtLeast(0))
        val textInBand = textW.coerceAtMost(bandW)
        val tx = when (align) {
            SignatureAlign.CENTER -> padding + (bandW - textInBand) / 2
            SignatureAlign.BOTTOM_RIGHT -> w - padding - textInBand
        }.coerceIn(0, w - textInBand)
        return SignatureBand(tx, ty, bandW, bandH, align, padding, padding)
    }
}
