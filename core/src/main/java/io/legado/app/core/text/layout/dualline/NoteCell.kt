package io.legado.app.core.text.layout.dualline

import kotlin.math.floor
import kotlin.math.maxOf
import kotlin.math.min

/**
 * 双行小注的注格规格：正文字号、小注字号、正文行高、注行间距。
 *
 * 〔为什么全部注入〕字号阶与主题换肤在上层；本层只做几何与比例裁决，换一套规格不改本包，
 * 同一份注文可在不同字号阶下重算列宽与行高。本件不持字体度量表、不读资产、不联网；
 * 字宽按单字估宽，真实字形度量与半字标点占位归渲染接线层。
 *
 * @property bodyCharPx 正文字身单字前进量（px）。
 * @property noteCharPx 小注单字前进量（px）。
 * @property bodyLineHeightPx 一行正文行高（px）。
 * @property noteGapPx 注行之间的间距（px）。
 * @property maxNoteRatio 小注字号对正文字号的可注入上限比；默认 0.75，小注不许跟正文一样大。
 */
data class NoteCell(
    val bodyCharPx: Float,
    val noteCharPx: Float,
    val bodyLineHeightPx: Float,
    val noteGapPx: Float,
    val maxNoteRatio: Float = DEFAULT_MAX_NOTE_RATIO,
) {

    /** 规格无效：任一尺寸 ≤0 或 NaN；无效时四项几何全部回落默认，不产零字号 / 非字号注格。 */
    val invalid: Boolean

    /** 小注字号超过 正文 × 上限比；生效字号已钳到上限。 */
    val tooBig: Boolean

    /** 一行正文容不下一行小字，容注行数被抬到 1。 */
    val raised: Boolean

    /** 生效正文字号（px）；无效回落默认。 */
    val effectiveBodyCharPx: Float

    /** 生效小注字号（px）；tooBig 时钳到 正文 × 上限比。 */
    val effectiveNoteCharPx: Float

    /** 生效正文行高（px）；无效回落默认。 */
    val effectiveBodyLineHeightPx: Float

    /** 生效注行间距（px）；无效回落默认。 */
    val effectiveNoteGapPx: Float

    /** 一行正文能容纳的小字行数；恒 ≥1。 */
    val linesPerBodyLine: Int

    init {
        val bad = bodyCharPx.isNaN() || noteCharPx.isNaN() ||
            bodyLineHeightPx.isNaN() || noteGapPx.isNaN() ||
            bodyCharPx <= 0f || noteCharPx <= 0f ||
            bodyLineHeightPx <= 0f || noteGapPx <= 0f
        invalid = bad
        if (bad) {
            effectiveBodyCharPx = DEFAULT_BODY_CHAR_PX
            effectiveNoteCharPx = DEFAULT_NOTE_CHAR_PX
            effectiveBodyLineHeightPx = DEFAULT_BODY_LINE_HEIGHT_PX
            effectiveNoteGapPx = DEFAULT_NOTE_GAP_PX
            tooBig = false
            raised = false
            linesPerBodyLine = DEFAULT_LINES_PER_BODY_LINE
        } else {
            effectiveBodyCharPx = bodyCharPx
            effectiveBodyLineHeightPx = bodyLineHeightPx
            effectiveNoteGapPx = noteGapPx
            val cap = bodyCharPx * maxNoteRatio
            tooBig = noteCharPx > cap
            effectiveNoteCharPx = if (tooBig) min(noteCharPx, cap) else noteCharPx
            // 注行高 = 小注字号 + 注间距；正文行高末尾不保留尾间距，故分子补一个 noteGap。
            val raw = floor(
                (effectiveBodyLineHeightPx + effectiveNoteGapPx) /
                    (effectiveNoteCharPx + effectiveNoteGapPx)
            ).toInt()
            raised = raw <= 0
            linesPerBodyLine = maxOf(1, raw)
        }
    }

    /** 注行高（px）：小注字号 + 注间距；供高度联动对账。 */
    val noteLineHeightPx: Float get() = effectiveNoteCharPx + effectiveNoteGapPx

    /** 单列每行可容字数：按单字估宽折算（正文单字宽 / 小注单字宽）；非正兜底 1。 */
    val charsPerColumnLine: Int
        get() = floor(effectiveBodyCharPx / effectiveNoteCharPx).toInt().coerceAtLeast(1)

    companion object {

        /** 默认上限比：小注字号不超过正文的四分之三。 */
        const val DEFAULT_MAX_NOTE_RATIO: Float = 0.75f
        const val DEFAULT_BODY_CHAR_PX: Float = 16f
        const val DEFAULT_NOTE_CHAR_PX: Float = 8f
        const val DEFAULT_BODY_LINE_HEIGHT_PX: Float = 28f
        const val DEFAULT_NOTE_GAP_PX: Float = 4f
        const val DEFAULT_LINES_PER_BODY_LINE: Int = 2

        /** 默认可排版注格；上层缺规格时回落此值。 */
        val Default: NoteCell = NoteCell(
            bodyCharPx = DEFAULT_BODY_CHAR_PX,
            noteCharPx = DEFAULT_NOTE_CHAR_PX,
            bodyLineHeightPx = DEFAULT_BODY_LINE_HEIGHT_PX,
            noteGapPx = DEFAULT_NOTE_GAP_PX,
        )
    }
}
