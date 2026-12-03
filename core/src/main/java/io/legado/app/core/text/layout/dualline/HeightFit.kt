package io.legado.app.core.text.layout.dualline

import kotlin.math.ceil

/**
 * 字号与行高联动校验：注文总高不得超过其占用的正文行高总和。
 *
 * 〔为什么在本层裁决〕注文比正文长得多，一行正文的高度要装下两行小字；
 * 字号与行高不联动，注文就会压到下一行正文上。本层只比总高与算缺口行数，
 * 不回收字号、不删注行；回收与降级归上层接线件。
 */
object DualHeightFit {

    /**
     * 校验一块注文的高度是否装得下分配到的正文行高。
     *
     * @param cell 注格规格；取生效正文行高算需增行数。
     * @param bodyTextPx 占用正文块总高（px）：分配到的正文行高总和。
     * @param noteTextPx 注文所需总高（px）：注行数 × 注行高累加。
     */
    fun fit(cell: NoteCell, bodyTextPx: Float, noteTextPx: Float): HeightFitResult {
        val invalid = bodyTextPx.isNaN() || noteTextPx.isNaN() ||
            bodyTextPx <= 0f || noteTextPx <= 0f
        if (invalid) {
            return HeightFitResult(
                bodyBlockHeightPx = bodyTextPx,
                noteBlockHeightPx = noteTextPx,
                invalid = true,
                overHeight = false,
                exact = false,
                rowsToAdd = 0,
            )
        }

        val overHeight = noteTextPx > bodyTextPx
        val exact = noteTextPx == bodyTextPx
        val rowsToAdd = if (overHeight) {
            val lineHeight = cell.effectiveBodyLineHeightPx.coerceAtLeast(1f)
            ceil((noteTextPx - bodyTextPx) / lineHeight).toInt().coerceAtLeast(1)
        } else {
            0
        }

        return HeightFitResult(
            bodyBlockHeightPx = bodyTextPx,
            noteBlockHeightPx = noteTextPx,
            invalid = false,
            overHeight = overHeight,
            exact = exact,
            rowsToAdd = rowsToAdd,
        )
    }
}

/**
 * 一块注文的高度联动裁决结果。
 *
 * @property bodyBlockHeightPx 分配到的正文块总高（px）。
 * @property noteBlockHeightPx 注文所需总高（px）。
 * @property invalid 输入高度 ≤0 或 NaN；不参与超高判定。
 * @property overHeight 注高超正文块高，需增排正文行。
 * @property exact 注文总高与正文块高恰好相等。
 * @property rowsToAdd 超高时需增加的正文行数；未超高记 0。
 */
data class HeightFitResult(
    val bodyBlockHeightPx: Float,
    val noteBlockHeightPx: Float,
    val invalid: Boolean,
    val overHeight: Boolean,
    val exact: Boolean,
    val rowsToAdd: Int,
)
