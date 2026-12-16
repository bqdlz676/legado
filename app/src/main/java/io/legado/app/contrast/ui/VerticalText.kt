package io.legado.app.contrast.ui

import kotlin.math.floor

/** 竖排网格里的一个字：col 自右向左，row 自上而下；index 是该字在本页文本中的下标。 */
data class VerticalCell(val index: Int, val ch: String, val col: Int, val row: Int)

/**
 * 古籍竖排网格（GL-033：列距 2.5×字宽、行距 1.8×字宽、无缩进、18sp）。
 * 纯 Kotlin、不依赖 Compose：单测可直接验证 layout / hitTest / 翻页容量。
 */
data class VerticalGrid(
    val cols: Int,
    val rows: Int,
    val colPitch: Float,
    val rowPitch: Float,
    val charSize: Float,
    val right: Float,
    val top: Float,
) {
    /** 单页容量（字）。 */
    val capacity: Int get() = cols * rows

    /**
     * 把一页文本按「先上后下、列自右向左」铺成格子。
     * 落位几何交给 Legado 排版引擎（经 GL-013 唯一门面 LayoutEngine）：本类只管页容量切页与像素换算。
     */
    fun layout(pageText: String): List<VerticalCell> {
        val page = if (pageText.length > capacity) pageText.substring(0, capacity) else pageText
        return io.legado.app.contrast.engine.LayoutEngine
            .verticalPage(page, charSize, rowPitch, colPitch, rows).cells
    }

    /** 某列字框左边界（px）。 */
    fun cellLeft(col: Int): Float = right - (col + 1) * colPitch + (colPitch - charSize) / 2f

    /** 某行基线 y（px）：drawText 的 y 是基线，故按字高下移一个 charSize。 */
    fun baselineY(row: Int): Float = top + row * rowPitch + charSize

    /** 点按命中：先由坐标反推列/行，再找回对应字。 */
    fun hitTest(cells: List<VerticalCell>, x: Float, y: Float): VerticalCell? {
        val c = floor((right - x) / colPitch).toInt()
        val r = floor((y - top) / rowPitch).toInt()
        if (c < 0 || c >= cols || r < 0 || r >= rows) return null
        return cells.firstOrNull { it.col == c && it.row == r }
    }

    companion object {
        fun of(
            width: Float,
            height: Float,
            charSize: Float,
            margin: Float,
            colSpacingRatio: Float = 2.5f,
            lineSpacingRatio: Float = 1.8f,
        ): VerticalGrid {
            val colPitch = charSize * colSpacingRatio
            val rowPitch = charSize * lineSpacingRatio
            val cols = floor((width - margin * 2f) / colPitch).toInt().coerceAtLeast(1)
            val rows = floor((height - margin * 2f) / rowPitch).toInt().coerceAtLeast(1)
            return VerticalGrid(cols, rows, colPitch, rowPitch, charSize, width - margin, margin)
        }
    }
}

/** 分页与词条覆盖：纯函数。 */
object VerticalTextPages {

    /** 去掉换行/全角空格后按容量切片；空文本返回空列表（界面走空态）。 */
    fun normalize(raw: String): String =
        raw.replace("\n", "").replace("\r", "").replace(" ", "").replace("\u3000", "")

    fun paginate(flatText: String, capacity: Int): List<String> {
        if (flatText.isEmpty()) return emptyList()
        return flatText.chunked(capacity.coerceAtLeast(1))
    }

    /** 在词表里找覆盖 index 的最长词；没有返回 null（回退单字字典卡）。 */
    fun termCovering(text: String, index: Int, terms: List<String>): String? {
        if (index !in text.indices) return null
        for (t in terms.sortedByDescending { it.length }) {
            if (t.isEmpty()) continue
            var from = 0
            while (true) {
                val at = text.indexOf(t, from)
                if (at < 0) break
                if (index >= at && index < at + t.length) return t
                from = at + 1
            }
        }
        return null
    }
}