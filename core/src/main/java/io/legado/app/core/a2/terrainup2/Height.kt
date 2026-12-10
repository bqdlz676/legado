package io.legado.app.core.a2.terrainup2

/**
 * 一次高度采样的只读结果。
 *
 * @param value 隆升放大后的高度；非法时回平缓基底 0
 * @param clamped 采样坐标越界、沿边缘格钳位取到值时为 true
 * @param invalid 系数非法或源高度非有限值时为 true，结果不参与地势累计
 */
data class HeightSample(
    val value: Double,
    val clamped: Boolean,
    val invalid: Boolean,
) {

    companion object {
        /** 空高度图兜底：无格可取时给平缓基底，而不是让上层拿到 null 再判空。 */
        val Empty: HeightSample = HeightSample(0.0, clamped = false, invalid = true)
    }
}

/**
 * 地形隆升采样器：从高度图取一格，按隆升系数放大。
 *
 * 为什么越界走边缘钳位而不是回 0：回 0 会在山体外沿打出一圈高度黑洞，
 * 视觉上像一圈断崖；钳到最近格保留边缘地势，外推平滑交上层渲染层处理。
 */
object Height {

    /** 系数非法时回退的默认倍率：1 表示原样保留高度，不放大也不压低。 */
    const val DEFAULT_FACTOR: Double = 1.0

    /**
     * 采样 [grid] 中 ([row], [col]) 一格并乘 [factor]。
     *
     * 系数 ≤0 或非有限值判 invalid，倍率回退 1；源高度非有限值同样判 invalid。
     */
    fun sample(
        grid: List<List<Double>>,
        row: Int,
        col: Int,
        factor: Double,
    ): HeightSample {
        val rows = grid.size
        if (rows == 0) return HeightSample.Empty
        val rowList = grid[row.coerceIn(0, rows - 1)]
        val cols = rowList.size
        if (cols == 0) return HeightSample.Empty

        val factorInvalid = factor <= 0.0 || !factor.isFinite()
        val effectiveFactor = if (factorInvalid) DEFAULT_FACTOR else factor

        val clampedRow = row.coerceIn(0, rows - 1)
        val clampedCol = col.coerceIn(0, cols - 1)
        val clamped = clampedRow != row || clampedCol != col

        val raw = grid[clampedRow][clampedCol]
        if (!raw.isFinite()) {
            return HeightSample(value = 0.0, clamped = clamped, invalid = true)
        }
        return HeightSample(
            value = raw * effectiveFactor,
            clamped = clamped,
            invalid = factorInvalid,
        )
    }
}
