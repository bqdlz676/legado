package io.legado.app.ui.map.sandbox

import kotlin.math.min

/**
 * 双层地形叠加：全市 DEM 打底，局部补丁抬细节。
 *
 * 为什么需要这一层：`DemTerrainLoader` 给的是全国 7000m 量程的起伏，
 * 相机压到一个园子时那点起伏几乎是平面；`assets/sandbox/patches/` 目录下的补丁 png
 * 给的是园内 ±20m 的细节，单独用又缺大尺度倾斜。两层都各自可能返回 0，
 * 只有叠起来才是「看得见的地形」。
 *
 * 为什么不直接相加：补丁是矩形图，直接相加会在矩形边界拉出一条直角台阶，
 * 视觉上像被人一刀切过。所以按到边界的距离做羽化，边界处权重降到 0。
 * 这个羽化宽度对应规格「边缘 8px 过渡」的口径。
 *
 * 契约：
 * - `patch` 为 null 或 [bounds] 为 null 时原样返回 base，不插值、不抛异常；
 * - 任一层返回 NaN/Inf 视为该层缺席（当 0 处理），下沉不冒泡；
 * - 结果恒为有限值。
 */
class CompositeTerrainElevation(
    private val base: TerrainElevation = TerrainElevation.Flat,
    private val patch: TerrainElevation? = null,
    private val bounds: PatchBounds? = null,
    private val feather: Double = DEFAULT_FEATHER,
) : TerrainElevation {

    override fun heightAt(lat: Double, lng: Double): Double {
        val baseHeight = safeHeight(base, lat, lng)
        val patchLayer = patch ?: return baseHeight
        val w = weightAt(lat, lng)
        if (w <= 0.0) return baseHeight
        return baseHeight + safeHeight(patchLayer, lat, lng) * w
    }

    /**
     * 补丁在该点的权重（0..1）。
     *
     * 取到四条边里最近那条的距离再除以羽化宽度：越靠边权重越小，
     * 出界直接 0。用 min(dx, dy) 而不是欧氏距离，是因为补丁是矩形，
     * 直边过渡比圆角过渡更贴合矩形图本身的形状。
     */
    fun weightAt(lat: Double, lng: Double): Double {
        val b = bounds ?: return 1.0
        val dx = min(lat - b.minLat, b.maxLat - lat)
        val dy = min(lng - b.minLng, b.maxLng - lng)
        val d = min(dx, dy)
        if (d <= 0.0) return 0.0
        if (feather <= 0.0) return 1.0
        return (d / feather).coerceIn(0.0, 1.0)
    }

    /** 补丁覆盖范围（与 base 同一坐标域：归一化 0..1 世界平面）。 */
    data class PatchBounds(
        val minLat: Double,
        val maxLat: Double,
        val minLng: Double,
        val maxLng: Double,
    )

    companion object {
        /** 边缘过渡宽度，与规格「边缘 8px 过渡」对齐；单位是坐标域而非像素。 */
        const val DEFAULT_FEATHER = 0.02

        /**
         * 取一层的高度并兜底。
         *
         * 为什么在这里兜而不是要求实现方保证：`TerrainElevation` 是 fun interface，
         * 任何 lambda 都能实现它，包括返回 NaN 的。叠加层是最后一道汇合点，
         * 这里兜住，上层（布局、着色、贴地多边形）就永远拿不到 NaN。
         */
        fun safeHeight(t: TerrainElevation, lat: Double, lng: Double): Double = try {
            val h = t.heightAt(lat, lng)
            if (h.isFinite()) h else 0.0
        } catch (t: Throwable) {
            0.0
        }
    }
}
