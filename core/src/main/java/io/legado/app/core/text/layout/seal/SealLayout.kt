package io.legado.app.core.text.layout.seal

/**
 * 字格在印面芯区的落位槽位；一字居中，两字上下竖排，三字上一下二，四字走回文 2×2。
 */
enum class SealSlot {
    CENTER,
    TOP,
    BOTTOM,
    TOP_LEFT,
    TOP_RIGHT,
    BOTTOM_LEFT,
    BOTTOM_RIGHT,
}

/**
 * 单个印文字格：一个码位字形 + 落位槽位。字形按码位存字符串，避免把代理对拆成半个字。
 *
 * @property glyph 本格字形（单个码位）。
 * @property slot 落位槽位。
 * @property row 栅格行号：0 上、1 下；居中字为 0。
 * @property col 栅格列号：0 左、1 右；居中字为 0。
 */
data class SealCell(
    val glyph: String,
    val slot: SealSlot,
    val row: Int,
    val col: Int,
)

/**
 * 单次排版回执：字格序列（按印文读序）、字格边长、截断与空文标记。
 *
 * @property cells 字格；空文 / 塌陷规格下为空列表。
 * @property cellSizePx 字格边长（px）；一字占满内空，多字按 2 等分芯区。
 * @property truncated 印文超过四字、只取前四时为真。
 * @property empty 印文去空白后为空时为真。
 */
data class SealLayoutResult(
    val cells: List<SealCell>,
    val cellSizePx: Int,
    val truncated: Boolean,
    val empty: Boolean,
)

/**
 * 印文排法：按字数分档落格，本件只出字格与槽位，不量字形宽高、不画印面。
 *
 * 〔排法口径〕
 *  - 1 字：居中占满内空；
 *  - 2 字：上下竖排，上字 / 下字；
 *  - 3 字：上一下二，上字居中，下字左右分列；
 *  - 4 字：回文序「右上 → 右下 → 左上 → 左下」，与传统印章顺时针回文读法对齐。
 *
 * 〔截断口径〕印文最多排四字；超出只取前四并标 [SealLayoutResult.truncated]，不抛、不缩字硬塞。
 * 〔空文口径〕去空白后为空直接回空列表并标 [SealLayoutResult.empty]，不生成幽灵空格格。
 */
object SealLayout {

    /** 印面容纳的最大字数；四字是传统方印的标准格数。 */
    const val MAX_CHARS: Int = 4

    /**
     * 排印文。
     *
     * @param text 印文；空白串判空。
     * @param spec 印面规格；芯区边长取 [SealSpec.innerPx]。
     */
    fun layout(text: String, spec: SealSpec): SealLayoutResult {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) {
            return SealLayoutResult(emptyList(), cellSizePx = spec.innerPx, truncated = false, empty = true)
        }

        val glyphs = collectCodePoints(trimmed)
        val truncated = glyphs.size > MAX_CHARS
        val picked = glyphs.take(MAX_CHARS)
        val cellSize = if (picked.size == 1) spec.innerPx else spec.innerPx / 2

        val cells = when (picked.size) {
            1 -> listOf(cell(picked[0], SealSlot.CENTER, row = 0, col = 0))
            2 -> listOf(
                cell(picked[0], SealSlot.TOP, row = 0, col = 0),
                cell(picked[1], SealSlot.BOTTOM, row = 1, col = 0),
            )
            3 -> listOf(
                cell(picked[0], SealSlot.TOP, row = 0, col = 0),
                cell(picked[1], SealSlot.BOTTOM_LEFT, row = 1, col = 0),
                cell(picked[2], SealSlot.BOTTOM_RIGHT, row = 1, col = 1),
            )
            else -> fourCharOrder(picked)
        }
        return SealLayoutResult(cells, cellSizePx = cellSize, truncated = truncated, empty = false)
    }

    /** 四字回文：第 1 字右上、第 2 字右下、第 3 字左上、第 4 字左下。 */
    private fun fourCharOrder(glyphs: List<String>): List<SealCell> = listOf(
        cell(glyphs[0], SealSlot.TOP_RIGHT, row = 0, col = 1),
        cell(glyphs[1], SealSlot.BOTTOM_RIGHT, row = 1, col = 1),
        cell(glyphs[2], SealSlot.TOP_LEFT, row = 0, col = 0),
        cell(glyphs[3], SealSlot.BOTTOM_LEFT, row = 1, col = 0),
    )

    private fun cell(glyph: String, slot: SealSlot, row: Int, col: Int): SealCell =
        SealCell(glyph = glyph, slot = slot, row = row, col = col)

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
