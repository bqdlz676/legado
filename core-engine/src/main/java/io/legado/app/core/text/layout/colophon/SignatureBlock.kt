package io.legado.app.core.text.layout.colophon

import kotlin.math.ceil

/**
 * 落款单字格：码位字形 + 竖排列序 / 行序 + 格矩形。字形按码位存字符串，代理对不拆半字。
 *
 * @property column 列序：0 右列（先读），1 左列；单列时恒 0。
 * @property row 柱内行号：0 起向下。
 * @property x 格左沿（块内局部坐标，px）。
 * @property y 格上沿（块内局部坐标，px）。
 */
data class ColophonCell(
    val glyph: String,
    val column: Int,
    val row: Int,
    val x: Int,
    val y: Int,
    val widthPx: Int,
    val heightPx: Int,
)

/**
 * 落款块回执：字格序列（按读序：右列自上而下，再左列自上而下）、列数、块矩形、
 * 实际落格字数、截断与空文标记。坐标为块内局部坐标，原点在块左上角；绝对落位由留白层偏移。
 */
data class SignatureBlockResult(
    val cells: List<ColophonCell>,
    val columns: Int,
    val blockX: Int,
    val blockY: Int,
    val blockWidthPx: Int,
    val blockHeightPx: Int,
    val charCount: Int,
    val truncated: Boolean,
    val empty: Boolean,
)

/**
 * 落款竖排挤版：字数不超单列上限走单柱；超上限或单柱装不下分两列，右列先读；
 * 两列仍装不下只取前 N 并标 [SignatureBlockResult.truncated]。本件只出字格与坐标，
 * 不量真实字形宽高、不绘制。
 */
object SignatureBlock {

    /** 单列可注入字数上限：传统落款一柱八字以内，超此分两列。 */
    const val SINGLE_COLUMN_LIMIT: Int = 8

    /** 列间距折算除数：两柱之间留半字气口，避免左右柱字面相贴。 */
    private const val COLUMN_GAP_DIVISOR: Int = 2

    /**
     * 排落款字格。
     *
     * @param text 落款；去空白后为空判 [SignatureBlockResult.empty]。
     * @param spec 排版规格；字身 / 行距取规格钳定值。
     * @param pageW 版心宽（px）；单列宽放不下一字即无落格空间，双列宽不足时退回单柱。
     * @param pageH 版心高（px）；超高位数按柱高反算容量。
     */
    fun layout(
        text: String,
        spec: ColophonSpec,
        pageW: Int,
        pageH: Int,
    ): SignatureBlockResult {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) {
            return SignatureBlockResult(
                cells = emptyList(),
                columns = 0,
                blockX = 0,
                blockY = 0,
                blockWidthPx = 0,
                blockHeightPx = 0,
                charCount = 0,
                truncated = false,
                empty = true,
            )
        }

        val glyphs = collectCodePoints(trimmed)
        val size = spec.charSizePx
        val gap = spec.lineGapPx
        val colGap = size / COLUMN_GAP_DIVISOR

        // 宽护栏：一字都排不进版心宽则无落格空间；双列宽不足退回单柱，纵向装不下再截断。
        if (size > pageW) {
            return SignatureBlockResult(
                cells = emptyList(),
                columns = 0,
                blockX = 0,
                blockY = 0,
                blockWidthPx = 0,
                blockHeightPx = 0,
                charCount = 0,
                truncated = true,
                empty = false,
            )
        }

        val perColumnFit = capacityByHeight(pageH, size, gap)
        val doubleWidthFits = size * 2 + colGap <= pageW

        val singleFitsHeight = columnHeight(glyphs.size, size, gap) <= pageH
        val preferSingle = glyphs.size <= SINGLE_COLUMN_LIMIT && singleFitsHeight
        val columns = if (preferSingle || !doubleWidthFits) 1 else 2
        val capacity = if (columns == 1) {
            perColumnFit.coerceAtMost(SINGLE_COLUMN_LIMIT)
        } else {
            perColumnFit * 2
        }

        val truncated = glyphs.size > capacity
        val picked = glyphs.take(capacity)
        if (picked.isEmpty()) {
            // 版心高连一字都容不下：不造幽灵格，留截断痕交上层降档字号或另页。
            return SignatureBlockResult(
                cells = emptyList(),
                columns = 0,
                blockX = 0,
                blockY = 0,
                blockWidthPx = 0,
                blockHeightPx = 0,
                charCount = 0,
                truncated = true,
                empty = false,
            )
        }

        val blockWidth = if (columns == 1) size else size * 2 + colGap

        val rightCount = if (columns == 1) picked.size else ceil(picked.size / 2.0).toInt()
        val right = picked.subList(0, rightCount)
        val left = if (columns == 1) emptyList() else picked.subList(rightCount, picked.size)

        val rightX = blockWidth - size
        val leftX = rightX - colGap - size

        val cells = ArrayList<ColophonCell>(picked.size)
        right.forEachIndexed { row, glyph ->
            cells += ColophonCell(
                glyph = glyph,
                column = 0,
                row = row,
                x = rightX,
                y = row * (size + gap),
                widthPx = size,
                heightPx = size,
            )
        }
        left.forEachIndexed { row, glyph ->
            cells += ColophonCell(
                glyph = glyph,
                column = 1,
                row = row,
                x = leftX,
                y = row * (size + gap),
                widthPx = size,
                heightPx = size,
            )
        }

        val blockHeight = maxOf(
            columnHeight(right.size, size, gap),
            columnHeight(left.size, size, gap),
        )
        return SignatureBlockResult(
            cells = cells,
            columns = columns,
            blockX = 0,
            blockY = 0,
            blockWidthPx = blockWidth,
            blockHeightPx = blockHeight,
            charCount = picked.size,
            truncated = truncated,
            empty = false,
        )
    }

    /** n 字柱高：n 个字身 + (n−1) 道行距气口；空柱记 0。 */
    private fun columnHeight(n: Int, size: Int, gap: Int): Int =
        if (n <= 0) 0 else n * size + (n - 1) * gap

    /** 版心高内单柱可容字数：解 n·size + (n−1)·gap ≤ pageH；尺度非法回落 0。 */
    private fun capacityByHeight(pageH: Int, size: Int, gap: Int): Int {
        if (pageH <= 0 || size <= 0) return 0
        val step = size + gap
        if (step <= 0) return 0
        return ((pageH + gap) / step).coerceAtLeast(0)
    }

    /** 按码位切分，代理对整体成一个字形，不按 UTF-16 字符硬拆。 */
    private fun collectCodePoints(text: String): List<String> {
        val out = ArrayList<String>()
        var i = 0
        while (i < text.length) {
            val codePoint = text.codePointAt(i)
            out.add(String(Character.toChars(codePoint)))
            i += Character.charCount(codePoint)
        }
        return out
    }
}
