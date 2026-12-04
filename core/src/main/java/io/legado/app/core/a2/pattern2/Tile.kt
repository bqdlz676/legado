package io.legado.app.core.a2.pattern2

import kotlin.math.coerceIn
import kotlin.math.floor

/**
 * 铺贴回执。
 *
 * @param rows 取整后的铺贴行数
 * @param cols 取整后的铺贴列数
 * @param seam 归一后的接缝宽度 0..1
 * @param placed 实际落位母题数 = 行 × 列
 * @param clamped true＝接缝宽度越界，已钳到 0..1
 * @param partial true＝铺贴数含非整数零头，未铺满整块区间
 * @param remainder 未铺满的零头余量（行零头 + 列零头）
 */
data class TilePlacement(
    val rows: Int,
    val cols: Int,
    val seam: Double,
    val placed: Int,
    val clamped: Boolean,
    val partial: Boolean,
    val remainder: Double,
)

/**
 * 铺贴与接缝：按行列铺贴母题。
 *
 * 为什么零头单独记 partial 而不是四舍五入：半格母题硬塞进去会压坏接缝对齐；先按整数
 * 落位，零头上报余量，由上层决定留边还是补裁，铺贴层不擅自凑整。
 */
object Tile {

    /** 接缝宽度归一上限：0 为密缝，1 为最宽接缝。 */
    private const val SEAM_MAX = 1.0

    /**
     * 排布铺贴。接缝越界钳 0..1 标 clamped；铺贴数非整数标 partial 并记余量；
     * 负铺贴数按 0 兜底，不产出负格位。
     */
    fun place(rowCount: Double, colCount: Double, seam: Double): TilePlacement {
        val seamClamped = seam !in 0.0..SEAM_MAX
        val seamNorm = seam.coerceIn(0.0, SEAM_MAX)

        val rowInt = floor(rowCount).toInt().coerceAtLeast(0)
        val colInt = floor(colCount).toInt().coerceAtLeast(0)
        val rowFrac = (rowCount - rowInt).coerceAtLeast(0.0)
        val colFrac = (colCount - colInt).coerceAtLeast(0.0)
        val partial = rowFrac > FRACTION_EPSILON || colFrac > FRACTION_EPSILON
        val remainder = rowFrac + colFrac

        return TilePlacement(
            rows = rowInt,
            cols = colInt,
            seam = seamNorm,
            placed = rowInt * colInt,
            clamped = seamClamped,
            partial = partial,
            remainder = remainder,
        )
    }

    /** 分数零头小于此值视为整数，避免浮点尾差误标 partial。 */
    private const val FRACTION_EPSILON = 1e-9
}
