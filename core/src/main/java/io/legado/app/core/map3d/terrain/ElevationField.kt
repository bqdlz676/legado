package io.legado.app.core.map3d.terrain

import kotlin.math.floor

/**
 * 高度场内核（纯 JVM 纯函数，零平台依赖，无视觉产出）。
 *
 * 归属理由：规则格网控制点的双线性取高、越界钳边、控制点不足回落常量，全是只吃
 * Double 标量与不可变二维表的纯数学；网格三角化、顶点抬升、着色归渲染层，本类不持
 * GL 类型、不读画布 / 相机上下文、不做 IO。
 *
 * 坐标约定（逐字对齐 core/globe/TerrainElevationField 口径，不另立轴系）：
 *  - 纬度 lat ∈ [-90, 90]，经度 lng ∈ (-180, 180]；
 *  - 归一化 u ∈ [0,1] 西→东、v ∈ [0,1] 北→南；`heights[y][x]`，y=0 为最北行。
 *
 * 边界口径：
 *  - 越界 u/v 钳到 [0,1] 后按边格取值（钳边，不外推补零）；
 *  - 控制点不足（空表 / 列数 <2 / 行数 <2，构不成双线性四边形）回落 [fallbackConstant]；
 *  - 非有限坐标（NaN / 无穷）回落常量；网格内非有限高程在建场时置换为常量，不把 NaN 带进插值。
 */
class ElevationField private constructor(
    private val heights: List<List<Double>>,
    val west: Double,
    val east: Double,
    val north: Double,
    val south: Double,
    /** 控制点不足 / 非法输入时的回落常量（与高程同单位）。 */
    val fallbackConstant: Double,
) {

    /** 网格列数（西→东）。 */
    val cols: Int = heights.firstOrNull()?.size ?: 0

    /** 网格行数（北→南）。 */
    val rows: Int = heights.size

    /**
     * 归一化坐标双线性取高。u/v 越界钳边；控制点不足或坐标非有限回落 [fallbackConstant]。
     */
    fun sample(u: Double, v: Double): Double {
        if (!u.isFinite() || !v.isFinite()) return fallbackConstant
        if (cols < 2 || rows < 2) return fallbackConstant

        val cu = u.coerceIn(0.0, 1.0)
        val cv = v.coerceIn(0.0, 1.0)

        val fx = (cu * (cols - 1)).coerceIn(0.0, (cols - 1).toDouble())
        val fy = (cv * (rows - 1)).coerceIn(0.0, (rows - 1).toDouble())
        val x0 = floor(fx).toInt().coerceIn(0, cols - 2)
        val x1 = x0 + 1
        val y0 = floor(fy).toInt().coerceIn(0, rows - 2)
        val y1 = y0 + 1
        val tx = (fx - x0).coerceIn(0.0, 1.0)
        val ty = (fy - y0).coerceIn(0.0, 1.0)

        val h00 = heights[y0][x0]
        val h01 = heights[y0][x1]
        val h10 = heights[y1][x0]
        val h11 = heights[y1][x1]
        val top = h00 + (h01 - h00) * tx
        val bottom = h10 + (h11 - h10) * tx
        return top + (bottom - top) * ty
    }

    /**
     * 经纬度取高：先映射到 u/v 再双线性插值；边界退化（西≥东、北≤南）或坐标非有限回落常量。
     */
    fun sampleLatLng(lat: Double, lng: Double): Double {
        if (!lat.isFinite() || !lng.isFinite()) return fallbackConstant
        if (east <= west || north <= south) return fallbackConstant
        val u = (lng - west) / (east - west)
        val v = (north - lat) / (north - south)
        return sample(u, v)
    }

    companion object {

        /**
         * 构建不可变高度场快照。
         *
         * @param heights 规则矩形高程表 `heights[y][x]`，y=0 最北；函数内不就地修改
         * @param west 西边界经度（度）
         * @param east 东边界经度（度）
         * @param north 北边界纬度（度）
         * @param south 南边界纬度（度）
         * @param fallbackConstant 控制点不足 / 非法输入的回落常量；非有限按 0.0 兜底
         */
        fun create(
            heights: List<List<Double>>,
            west: Double,
            east: Double,
            north: Double,
            south: Double,
            fallbackConstant: Double = 0.0,
        ): ElevationField {
            val constant = if (fallbackConstant.isFinite()) fallbackConstant else 0.0
            val cols = heights.firstOrNull()?.size ?: 0
            val normalized = heights.map { row ->
                List(cols) { ix ->
                    val cell = row.getOrElse(ix) { constant }
                    if (cell.isFinite()) cell else constant
                }
            }
            return ElevationField(normalized, west, east, north, south, constant)
        }
    }
}
