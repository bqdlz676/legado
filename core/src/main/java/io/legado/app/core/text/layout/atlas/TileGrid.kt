package io.legado.app.core.text.layout.atlas

import kotlin.math.floor

/**
 * 视口覆盖的瓦片行列范围（闭区间，含起止列 / 行）。
 *
 * @property clamped 请求范围有行列索引落在网格之外、已钳回网格内。
 */
data class TileRange(
    val colStart: Int,
    val colEnd: Int,
    val rowStart: Int,
    val rowEnd: Int,
    val clamped: Boolean,
) {
    /** 范围是否为空（视口整体落在网格之外时成立）。 */
    val isEmpty: Boolean get() = colStart > colEnd || rowStart > rowEnd

    /** 覆盖瓦片数；空范围记 0。 */
    val tileCount: Int
        get() = if (isEmpty) 0 else (colEnd - colStart + 1) * (rowEnd - rowStart + 1)
}

/**
 * 瓦片网格：世界矩形按 [tileSizePx] 见方切块，行列从 0 起计；原点 [originX] / [originY]。
 *
 * 〔口径〕瓦片索引 = floor((世界坐标 − 原点) / 边长)；负向坐标按 floor 取整，不向零截断，
 * 否则左侧半块瓦片会被错并进相邻块。
 */
data class TileGrid(
    val tileSizePx: Int,
    val cols: Int,
    val rows: Int,
    val originX: Int,
    val originY: Int,
) {
    /**
     * 求视口覆盖的瓦片范围。越界行列钳到 `[0, cols-1]` / `[0, rows-1]` 并标
     * [TileRange.clamped]；视口整体在网格之外返回空范围。
     */
    fun tilesIn(viewport: Viewport): TileRange {
        val rect = viewport.worldRect()
        val colStart = tileIndex(rect.left - originX)
        val colEnd = tileIndex(rect.right - originX)
        val rowStart = tileIndex(rect.top - originY)
        val rowEnd = tileIndex(rect.bottom - originY)

        val outsideCols = colEnd < 0 || colStart > cols - 1
        val outsideRows = rowEnd < 0 || rowStart > rows - 1
        if (outsideCols || outsideRows) {
            return TileRange(-1, -1, -1, -1, clamped = true)
        }

        val clamped = colStart < 0 || colEnd > cols - 1 ||
            rowStart < 0 || rowEnd > rows - 1
        return TileRange(
            colStart = colStart.coerceIn(0, cols - 1),
            colEnd = colEnd.coerceIn(0, cols - 1),
            rowStart = rowStart.coerceIn(0, rows - 1),
            rowEnd = rowEnd.coerceIn(0, rows - 1),
            clamped = clamped,
        )
    }

    private fun tileIndex(offset: Double): Int = floor(offset / tileSizePx).toInt()
}
