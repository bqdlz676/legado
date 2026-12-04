package io.legado.app.core.text.layout.waterprint

/**
 * 纹样落点：单元左上原点，相对页半平面坐标（+x 向右、+y 向下）。
 */
data class TileOrigin(
    val x: Float,
    val y: Float,
)

/**
 * 一页平铺网格结果（不可变纯数据）。
 *
 * @property origins 纹样原点序列；超上限时截断到 [Tiling.DEFAULT_CAP] 以内。
 * @property pageWidth 页面宽（px）；≤0 时 [invalid] 为 true、[origins] 为空。
 * @property pageHeight 页面高（px）；≤0 时 [invalid] 为 true、[origins] 为空。
 * @property invalid 页面尺寸不可用；原因见 [invalidReason]。
 * @property invalidReason 非法原因键；合法为 null。
 * @property overCap 截断前格数超出可注入上限。
 * @property totalSlots 截断前的完整格数（未截断时等于 origins 数）。
 */
data class TileGrid(
    val origins: List<TileOrigin>,
    val pageWidth: Float,
    val pageHeight: Float,
    val invalid: Boolean,
    val invalidReason: String?,
    val overCap: Boolean,
    val totalSlots: Int,
)

/**
 * 平铺网格：按纹样宽高与间距给覆盖整页的格点原点。
 *
 * 〔补格口径〕按步长铺不满时末格边沿可能露一条空白带，故末格右边 / 下边须越过页面边，
 * 不足再补一列一行。
 * 〔容量口径〕格数与可注入上限比较，超出截断并标 [TileGrid.overCap]，防低端机格数爆量；
 * 截断只丢格点，不改纹样尺寸与间距。
 */
object Tiling {

    /** 可注入格数上限缺省值：超过后整页纹样铺不满也不再加格。 */
    const val DEFAULT_CAP: Int = 2000

    /**
     * 求覆盖整页的纹样格点。
     *
     * @param tile 纹样单元；非法尺寸已由 [Tile.of] 回落默认。
     * @param pageWidth 页面宽（px）；≤0 返空列表并标 invalid。
     * @param pageHeight 页面高（px）；≤0 返空列表并标 invalid。
     * @param cap 可注入格数上限；负值按 [DEFAULT_CAP]。
     */
    fun tiles(
        tile: Tile,
        pageWidth: Float,
        pageHeight: Float,
        cap: Int = DEFAULT_CAP,
    ): TileGrid {
        if (pageWidth <= 0f || pageHeight <= 0f) {
            return TileGrid(
                origins = emptyList(),
                pageWidth = pageWidth,
                pageHeight = pageHeight,
                invalid = true,
                invalidReason = "page-size",
                overCap = false,
                totalSlots = 0,
            )
        }

        val safeCap = if (cap >= 0) cap else DEFAULT_CAP
        val pitchX = (tile.widthPx + tile.spacingPx).coerceAtLeast(1f)
        val pitchY = (tile.heightPx + tile.spacingPx).coerceAtLeast(1f)

        val colCount = coverCount(pageWidth, pitchX, tile.widthPx)
        val rowCount = coverCount(pageHeight, pitchY, tile.heightPx)
        val totalSlots = colCount * rowCount
        val overCap = totalSlots > safeCap

        val origins = ArrayList<TileOrigin>(minOf(totalSlots, safeCap))
        outer@ for (row in 0 until rowCount) {
            val y = row * pitchY
            for (col in 0 until colCount) {
                if (origins.size >= safeCap) break@outer
                origins += TileOrigin(col * pitchX, y)
            }
        }

        return TileGrid(
            origins = origins,
            pageWidth = pageWidth,
            pageHeight = pageHeight,
            invalid = false,
            invalidReason = null,
            overCap = overCap,
            totalSlots = totalSlots,
        )
    }

    /** 一维覆盖格数：末格边沿须越过页面边，不足补一格；步长至少 1 防死循环。 */
    private fun coverCount(pageLen: Float, pitch: Float, tileLen: Float): Int {
        var count = 0
        var cursor = 0f
        while (cursor < pageLen) {
            count += 1
            cursor += pitch
        }
        if ((count - 1) * pitch + tileLen < pageLen) count += 1
        return count.coerceAtLeast(1)
    }
}
