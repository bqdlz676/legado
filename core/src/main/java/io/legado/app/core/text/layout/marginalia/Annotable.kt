package io.legado.app.core.text.layout.marginalia

/**
 * 批注落位判定结果。
 */
enum class AnnotableFit {
    /** 外侧留白够宽，批注排外侧。 */
    FITS,

    /** 外侧不够、内侧有空间，批注移内侧。 */
    SHIFT_INNER,

    /** 两侧都不够，批注改排天头横排。 */
    STACK_TOP,
}

/**
 * 批注落位回执：判定结果 + 入参留痕。
 *
 * @property fit 三态落位。
 * @property invalid 批注最小宽度缺失或非法，已回落默认宽度。
 */
data class AnnotableResult(
    val fit: AnnotableFit,
    val invalid: Boolean,
)

/**
 * 批注可排性：按外侧 / 内侧留白宽度与批注最小宽度比较，给出落位档位。
 *
 * 〔口径〕两侧留白绝对宽由版心宽与两侧占比反推页宽：pageW = 版心宽 / (1 − outer − inner)，
 * 再乘各侧占比；本层只判横向两侧空间，竖排上下落位留待对应排版单。
 */
object Annotable {
    /** 兜底默认批注最小宽（px）：入参非法时回落。 */
    const val DEFAULT_NOTE_WIDTH: Float = 24f

    /**
     * 判定批注落位。
     *
     * @param coreRect 已结算版心矩形。
     * @param ratio 留白比；取 outer / inner 两侧占比。
     * @param minNoteWidth 批注最小宽（px）；≤0 或非有限判 [AnnotableResult.invalid] 回落默认。
     */
    fun annotable(
        coreRect: CoreRect,
        ratio: MarginRatio,
        minNoteWidth: Float,
    ): AnnotableResult {
        val invalid = !minNoteWidth.isFinite() || minNoteWidth <= 0f
        val noteW = if (invalid) DEFAULT_NOTE_WIDTH else minNoteWidth

        // 两侧占比之和兜底小正数，避免版心贴边时分母为 0 除空。
        val sideRatio = (1f - ratio.outer - ratio.inner).coerceAtLeast(1e-6f)
        val pageW = if (coreRect.w > 0f) coreRect.w / sideRatio else 0f
        val outerGap = ratio.outer * pageW
        val innerGap = ratio.inner * pageW

        val fit = when {
            outerGap >= noteW -> AnnotableFit.FITS
            innerGap >= noteW -> AnnotableFit.SHIFT_INNER
            else -> AnnotableFit.STACK_TOP
        }
        return AnnotableResult(fit = fit, invalid = invalid)
    }
}
