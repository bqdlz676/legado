package io.legado.app.core.text.layout.piece

/**
 * 居中裁决：居中、随落款块对齐、普通左对齐块、超长不居中。
 */
enum class CenterMode {

    /** CENTERED：短篇无落款，版面居中才好看。 */
    CENTERED,

    /** SIGNATURE_BLOCKS：带落款，正文块贴底对齐，不许居中。 */
    SIGNATURE_BLOCKS,

    /** BLOCK：不成居中队列的普通左对齐块（不居中、不落款贴底）。 */
    BLOCK,

    /** TOO_LONG：篇长超过一页容量，不参与居中。 */
    TOO_LONG,
}

/**
 * 居中裁决回执：方式与非法留痕。
 *
 * @property mode 实际对齐方式。
 * @property invalid 页容量非法、散篇非法，或篇长超过一页。
 */
data class CenterDecision(
    val mode: CenterMode,
    val invalid: Boolean,
)

/**
 * 居中裁决入口：短篇是否居中。
 */
object Center {

    /** 短篇居中队列上限：不超过一页三成行。 */
    const val SHORT_RATIO_NUM: Int = 3

    /** 短篇居中队列上限分母：一成一档。 */
    const val SHORT_RATIO_DEN: Int = 10

    /**
     * 裁决一篇散篇是否居中。
     *
     * 口径：lineCount ≤ 页容量三成且无落款 → [CenterMode.CENTERED]；带落款 →
     * [CenterMode.SIGNATURE_BLOCKS]（落款要贴底对齐，居中会把落款挤到版面中间）；
     * lineCount 超页容量 → [CenterMode.TOO_LONG] 不居中；其余落普通 [CenterMode.BLOCK]。
     *
     * @param piece 待裁散篇；[Piece.invalid] 不参与居中。
     * @param pageLines 一页容量（行）；≤0 判非法。
     */
    fun center(piece: Piece, pageLines: Int): CenterDecision {
        if (pageLines <= 0) {
            return CenterDecision(mode = CenterMode.TOO_LONG, invalid = true)
        }
        if (piece.invalid) {
            return CenterDecision(mode = CenterMode.TOO_LONG, invalid = true)
        }
        if (piece.lineCount > pageLines) {
            return CenterDecision(mode = CenterMode.TOO_LONG, invalid = true)
        }
        if (piece.hasSignature) {
            return CenterDecision(mode = CenterMode.SIGNATURE_BLOCKS, invalid = false)
        }
        val shortEnough = piece.lineCount * SHORT_RATIO_DEN <= pageLines * SHORT_RATIO_NUM
        val mode = if (shortEnough) CenterMode.CENTERED else CenterMode.BLOCK
        return CenterDecision(mode = mode, invalid = false)
    }
}
