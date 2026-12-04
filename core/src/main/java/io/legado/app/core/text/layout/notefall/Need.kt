package io.legado.app.core.text.layout.notefall

import kotlin.math.ceil

/**
 * 注文分档需求：同一条注文在各档下各占多少宽、多少行。
 *
 * 〔口径〕
 * - [inlineWidthPx]：INLINE 档需宽 = 字数 × 字宽；行内只比宽度，不折行。
 * - [footLines]：FOOT 档需行 = ceil(字数 / 每行可容字)；章末注池沿用同一行宽口径。
 * - [charsPerLine]：每行可容字 = floor(可注入行长 / 字宽)；行长由上层按版心宽注入，
 *   本层不区分行内宽与脚注宽，脚注宽不同时由上层换算成同口径宽传入。
 * - 字数按码点计，切点不劈代理对；空注标 [empty]；几何入参 ≤0 标 [invalid]。
 */
data class NoteNeed(
    val codePoints: Int,
    val inlineWidthPx: Double,
    val footLines: Int,
    val charsPerLine: Int,
    val empty: Boolean,
    val invalid: Boolean,
)

/**
 * 注文需求折算：只做算术，不排版、不折行、不改写注文。
 *
 * 为什么需求与裁决分离：同一注文的宽 / 行需求要在阶梯遍历里被多档反复比，
 * 先一次性算好冻结成回执，裁决层只比数，避免各档各算一遍口径漂移。
 */
class Need {

    /**
     * 折算一条注文的分档需求。
     *
     * @param note 注文原文；空串标 [NoteNeed.empty]。
     * @param inlineWidthPx 可注入行长（px）；≤0 或非有限判 invalid。
     * @param charPx 单字宽（px）；≤0 或非有限判 invalid。
     */
    fun need(note: String, inlineWidthPx: Double, charPx: Double): NoteNeed {
        val codePoints = note.codePointCount(0, note.length)
        if (codePoints == 0) {
            return NoteNeed(0, 0.0, 0, 0, empty = true, invalid = false)
        }

        val geometryBad = !inlineWidthPx.isFinite() || inlineWidthPx <= 0.0 ||
            !charPx.isFinite() || charPx <= 0.0
        if (geometryBad) {
            // 几何口径不可信时需求置零并标 invalid；裁决层不得拿零需求当真放得下。
            return NoteNeed(codePoints, 0.0, 0, 0, empty = false, invalid = true)
        }

        val charsPerLine = (inlineWidthPx / charPx).toInt().coerceAtLeast(1)
        val footLines = ceil(codePoints.toDouble() / charsPerLine).toInt()
        return NoteNeed(
            codePoints = codePoints,
            inlineWidthPx = codePoints * charPx,
            footLines = footLines,
            charsPerLine = charsPerLine,
            empty = false,
            invalid = false,
        )
    }
}
