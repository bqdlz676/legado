package io.legado.app.core.text.layout.paraspacing

import kotlin.math.floor

/**
 * 段首缩进回执。
 *
 * @property pixels 钳后缩进（px）；[invalid] 时为 0。
 * @property chars 钳后缩进字数；按钳后像素反推整字数。
 * @property firstOnly 只在首行缩进；与 [wholePara] 互斥。
 * @property wholePara 整段每行缩进；与 [firstOnly] 互斥。
 * @property tooDeep 缩进超过可注入行宽半数、被压到半数的留痕——缩进超过半行，读者会找不到段首。
 * @property invalid 字宽入参非法，结果不可信。
 */
data class IndentResult(
    val pixels: Float,
    val chars: Int,
    val firstOnly: Boolean,
    val wholePara: Boolean,
    val tooDeep: Boolean,
    val invalid: Boolean,
)

/**
 * 缩进量算件。尺寸由调用方注入，本件不测量字形、不读版心宽。
 */
object Indent {

    /** 行宽未注入时的参考满行字数（全宽字计）：仅作封顶兜底，真实行宽由上层回灌。 */
    const val REFERENCE_LINE_CHARS: Int = 20

    /**
     * 出段首缩进：`indentChars × 字宽`，超过半行宽压到半数。
     *
     * @param spec 段落规格；取钳后缩进字数与首行标记。
     * @param charWidthPx 一字宽（px）；≤0 或非有限判 [IndentResult.invalid] 返 0。
     * @param lineWidthPx 可注入行宽（px）；≤0 或非有限时按 [REFERENCE_LINE_CHARS] 字宽估算满行。
     */
    fun indent(
        spec: ParaSpec,
        charWidthPx: Float,
        lineWidthPx: Float = 0f,
    ): IndentResult {
        if (!charWidthPx.isFinite() || charWidthPx <= 0f) {
            return IndentResult(
                pixels = 0f,
                chars = 0,
                firstOnly = spec.firstLineOnly,
                wholePara = !spec.firstLineOnly,
                tooDeep = false,
                invalid = true,
            )
        }

        val indentChars = spec.indentChars.coerceAtLeast(0)
        val rawPx = indentChars * charWidthPx

        val referenceWidth = if (lineWidthPx.isFinite() && lineWidthPx > 0f) {
            lineWidthPx
        } else {
            REFERENCE_LINE_CHARS * charWidthPx
        }
        val halfLine = referenceWidth / 2f

        val tooDeep = rawPx > halfLine
        val pixels = if (tooDeep) halfLine else rawPx
        val chars = floor(pixels / charWidthPx).toInt().coerceAtLeast(0)

        return IndentResult(
            pixels = pixels,
            chars = chars,
            firstOnly = spec.firstLineOnly,
            wholePara = !spec.firstLineOnly,
            tooDeep = tooDeep,
            invalid = false,
        )
    }
}
