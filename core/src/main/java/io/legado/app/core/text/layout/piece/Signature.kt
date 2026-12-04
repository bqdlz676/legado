package io.legado.app.core.text.layout.piece

/**
 * 落款右对齐回执：是否有落款、非法 / 过宽留痕，以及右对齐起始 x 与所需宽。
 *
 * 〔口径〕落款贴版心右沿排；所需宽 = 落款字数 × 注入字宽。派单口径的「返 null」
 * 落实为本回执内几何字段 [startX] / [width] 为 null，标记位仍可回源对账。
 *
 * @property present 有落款且版心宽、字数、字宽均可信，几何可用。
 * @property noSignature 散篇无落款。
 * @property invalid 版心宽非法，或字数 / 字宽不可信。
 * @property tooWide 落款所需宽超过版心宽的一半。
 * @property startX 右对齐起始 x（版心宽 − 所需宽，不为负）；无几何时为 null。
 * @property width 落款所需宽；无几何时为 null。
 * @property signatureChars 落款字数。
 */
data class SignatureResult(
    val present: Boolean,
    val noSignature: Boolean,
    val invalid: Boolean,
    val tooWide: Boolean,
    val startX: Double?,
    val width: Double?,
    val signatureChars: Int,
)

/**
 * 落款对齐入口：算右对齐起始 x 与所需宽。
 */
object Signature {

    /** 落款宽上限占版心宽比例：不许占半页以上。 */
    const val HALF_PAGE_RATIO: Double = 0.5

    /**
     * 算落款右对齐位置。
     *
     * @param piece 待裁散篇；[Piece.hasSignature] 为 false 标 [SignatureResult.noSignature] 返空几何。
     * @param pageW 版心宽（px）；≤0 或非有限值判非法返空几何。
     * @param signatureChars 落款字数；≤0 判非法返空几何。
     * @param charWidthPx 注入字宽（px）；≤0 或非有限值判非法返空几何。
     */
    fun signature(
        piece: Piece,
        pageW: Double,
        signatureChars: Int,
        charWidthPx: Double,
    ): SignatureResult {
        if (!piece.hasSignature) {
            return SignatureResult(
                present = false, noSignature = true, invalid = false, tooWide = false,
                startX = null, width = null, signatureChars = 0,
            )
        }

        val widthInvalid = !pageW.isFinite() || pageW <= 0.0 ||
            signatureChars <= 0 || !charWidthPx.isFinite() || charWidthPx <= 0.0
        if (widthInvalid) {
            return SignatureResult(
                present = false, noSignature = false, invalid = true, tooWide = false,
                startX = null, width = null, signatureChars = signatureChars,
            )
        }

        val width = signatureChars * charWidthPx
        val startX = (pageW - width).coerceAtLeast(0.0)
        val tooWide = width > pageW * HALF_PAGE_RATIO
        return SignatureResult(
            present = true, noSignature = false, invalid = false, tooWide = tooWide,
            startX = startX, width = width, signatureChars = signatureChars,
        )
    }
}
