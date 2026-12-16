package io.legado.app.core.text.layout.colophon

import kotlin.math.floor

/**
 * 三段留白回执：上部留白、落款区、下部余白三段整数高度，取整余量与各段塌陷标记。
 *
 * @property topPx 上部留白（px，向下取整）。
 * @property signaturePx 落款区预留高（px）。
 * @property bottomPx 下部余白（px）。
 * @property remainderPx 取整丢掉的零头（px）；不摊进任一段，供上层按页序轮补。
 * @property topCollapsed 上部留白 ≤0。
 * @property signatureCollapsed 落款区 ≤0。
 * @property bottomCollapsed 下部余白 ≤0。
 */
data class WhitespaceSplit(
    val topPx: Int,
    val signaturePx: Int,
    val bottomPx: Int,
    val remainderPx: Int,
    val topCollapsed: Boolean,
    val signatureCollapsed: Boolean,
    val bottomCollapsed: Boolean,
)

/**
 * 版心纵向三段反算：上部留白按规格比例向下取整；落款区按满额单列柱高预留；下部余白
 * 吃剩余高。整数不累积误差：比例分配丢掉的零头记 [WhitespaceSplit.remainderPx]，不摊进任一段——
 * 余量必须可回源，否则多页逐页取整会累积错位。
 */
object Whitespace {

    /**
     * 反算三段高度。
     *
     * @param pageW 版心宽（px）；横向装配归落款块，本件只反算纵向三段。
     * @param pageH 版心高（px）；≤0 三段全塌陷记 0，不吐负高、不除零。
     * @param spec 排版规格；比例与字身取规格钳定值。
     */
    fun split(pageW: Int, pageH: Int, spec: ColophonSpec): WhitespaceSplit {
        if (pageH <= 0) {
            return WhitespaceSplit(
                topPx = 0,
                signaturePx = 0,
                bottomPx = 0,
                remainderPx = 0,
                topCollapsed = true,
                signatureCollapsed = true,
                bottomCollapsed = true,
            )
        }

        val topPx = floor(pageH * spec.topWhitespaceRatio).toInt().coerceAtLeast(0)
        val signaturePx = signatureBandHeight(spec)
        val bottomRaw = pageH - topPx - signaturePx
        val bottomPx = bottomRaw.coerceAtLeast(0)
        // 预留band超页高时bottom已钳0，余量兜回0，不吐负余量。
        val remainderPx = (pageH - topPx - signaturePx - bottomPx).coerceAtLeast(0)

        return WhitespaceSplit(
            topPx = topPx,
            signaturePx = signaturePx,
            bottomPx = bottomPx,
            remainderPx = remainderPx,
            topCollapsed = topPx <= 0,
            signatureCollapsed = signaturePx <= 0,
            bottomCollapsed = bottomPx <= 0,
        )
    }

    /** 落款区预留高：满额单列（[SignatureBlock.SINGLE_COLUMN_LIMIT] 字）柱高；实际块更高由上层判另页。 */
    private fun signatureBandHeight(spec: ColophonSpec): Int {
        val n = SignatureBlock.SINGLE_COLUMN_LIMIT
        val size = spec.charSizePx
        val gap = spec.lineGapPx
        return (n * size + (n - 1) * gap).coerceAtLeast(0)
    }
}
