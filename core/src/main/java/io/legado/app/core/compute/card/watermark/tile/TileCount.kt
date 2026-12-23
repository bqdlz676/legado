package io.legado.app.core.compute.card.watermark.tile

/**
 * 为什么需要它：平铺预算要一份不可变的格数快照——总格、保留格、剔除格与剔除占比；
 * 供上层决定是否需要降档（加密 / 减格）。空网格不除零，占比记 0。
 */
data class TileCount(
    val totalCells: Int,
    val keptCells: Int,
    val skippedCells: Int,
) {
    /** 剔除格占总格比例（0..1）；空网格记 0。 */
    val skippedRatio: Float
        get() = if (totalCells <= 0) 0f else skippedCells.toFloat() / totalCells.toFloat()

    companion object {
        /** 空网格快照。 */
        val EMPTY: TileCount = TileCount(0, 0, 0)

        /** 由总格与剔除格汇总快照；剔除格钳在 0..总格之间。 */
        fun from(total: Int, skipped: Int): TileCount {
            val t = total.coerceAtLeast(0)
            val s = skipped.coerceAtLeast(0).coerceAtMost(t)
            return TileCount(totalCells = t, keptCells = t - s, skippedCells = s)
        }
    }
}
