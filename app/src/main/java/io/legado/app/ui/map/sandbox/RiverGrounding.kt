package io.legado.app.ui.map.sandbox

import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor

/**
 * 河流贴地采样点（纯 JVM，U10 / D10）。
 *
 * 与 [SurfacePoint] 同口径：高度由注入的 [TerrainElevation] 逐点采样（世界单位），
 * 河道样条与流向箭头都挂在这个高度上，保证与地形面咬合，不悬空、不穿地。
 */
data class GroundSample(val lat: Double, val lng: Double, val height: Double)

/**
 * 流向箭头锚点（纯数据，渲染侧只读摆放，不回写）。
 *
 * @param sample 落点地表采样（含贴地高度；净空由渲染层叠加 [RiverGrounding.ARROW_LIFT_UNITS]）
 * @param bearingDeg 沿线流向方位角（度，正北 0，顺时针）
 * @param lengthKm 箭头长度（公里，已封顶 [RiverGrounding.MAX_ARROW_LENGTH_KM]）
 * @param index 沿河流流向的顺序下标（0 起）
 */
data class FlowAnchor(
    val sample: GroundSample,
    val bearingDeg: Double,
    val lengthKm: Double,
    val index: Int,
)

/**
 * 河流 / 箭头逐点贴地几何（纯 JVM 纯函数，零平台依赖；U10 D10 缺口收口）。
 *
 * 归属理由：沙盘走 JVM 软渲染 / Canvas 自绘（D32 裁决：Android 端无 GLES shader
 * 运行时，不引入 Three.js / GL 依赖）。本内核只做几何——样条采样、逐点高程采样、
 * 沿线切片落箭头、流向切线方位角；着色 / 线型 / 流光粒子归渲染 pass。
 *
 * 边界口径（对齐回放贴地收口的兜底铁律）：河流无效（点不足 2 个）/ 坐标非法 /
 * 高程非有限或为负 → 高度兜底 0.0；全程不抛异常、不产出 NaN、不留空白态。
 */
object RiverGrounding {

    /** 箭头沿河道中心线的中心间距（公里）；对齐 core 球面口径 `RiverArrowGeometry.ARROW_SPACING_KM`。 */
    const val ARROW_SPACING_KM: Double = 250.0

    /** 可落箭头的最短河道总长（公里）；短于此值整条河方向意义不足，不落箭头。 */
    const val MIN_ARC_KM: Double = 20.0

    /** 单支箭头长度上限（公里）。 */
    const val MAX_ARROW_LENGTH_KM: Double = 120.0

    /**
     * 箭头贴地抬升净空（世界单位）。
     * 依据：对齐 core 口径 `ARROW_LIFT_M = 30m`；沙盘世界单位 = 米 ×
     * [DemTerrainElevation.VERTICAL_EXAGGERATION]，30m × 0.009 ≈ 0.27 单位，
     * 与 DEM 同一套夸张系数，不另立第二套米制换算。
     */
    const val ARROW_LIFT_UNITS: Double = 30.0 * DemTerrainElevation.VERTICAL_EXAGGERATION

    /**
     * 河道样条逐点贴地采样。
     * @param river 河流折线模型；[RiverLine.isValid] 为 false 时返回空序列，渲染 pass 跳过本河
     * @param elevation 注入地形采样器；Flat / 空数据时高度恒 0.0
     */
    fun samplePath(river: RiverLine, elevation: TerrainElevation): List<GroundSample> {
        if (!river.isValid()) return emptyList()
        val sampled = river.sampledPath()
        if (sampled.size < 2) return emptyList()
        return sampled.map { p ->
            GroundSample(p.lat, p.lng, clampedHeight(elevation.heightAt(p.lat, p.lng)))
        }
    }

    /**
     * 沿贴地采样序列落流向箭头锚点。
     *
     * 河道总长按相邻采样点 haversine 公里累计；不足 [MIN_ARC_KM] 时整条河不落箭头；
     * 间距充裕时按 [ARROW_SPACING_KM] 切槽，不足一个间距落一支居中箭头。方位角取所在
     * 折线段两端点的大圆方位，屏幕侧旋向由渲染投影链统一换算。
     */
    fun flowAnchors(points: List<GroundSample>): List<FlowAnchor> {
        if (points.size < 2) return emptyList()

        val cum = DoubleArray(points.size)
        for (i in 1 until points.size) {
            val a = LatLng(points[i - 1].lat, points[i - 1].lng)
            val b = LatLng(points[i].lat, points[i].lng)
            val segKm = a.distanceKm(b)
            cum[i] = cum[i - 1] + if (segKm.isFinite()) segKm else 0.0
        }
        val totalKm = cum.last()
        if (!totalKm.isFinite() || totalKm < MIN_ARC_KM) return emptyList()

        val slots = floor(totalKm / ARROW_SPACING_KM).toInt().coerceAtLeast(1)
        val shareKm = totalKm / slots
        val anchors = ArrayList<FlowAnchor>()
        repeat(slots) { k ->
            val target = totalKm * (k + 0.5) / slots
            var i = 1
            while (i < cum.size && cum[i] < target) i++
            val a = points[i - 1]
            val b = points[i]
            val segStart = cum[i - 1]
            val segLen = cum[i] - segStart
            val t = if (segLen <= 0.0) 0.0 else ((target - segStart) / segLen).coerceIn(0.0, 1.0)
            val lat = a.lat + (b.lat - a.lat) * t
            val lng = a.lng + (b.lng - a.lng) * t
            val height = clampedHeight(a.height + (b.height - a.height) * t)
            anchors.add(
                FlowAnchor(
                    sample = GroundSample(lat, lng, height),
                    bearingDeg = planarBearingDeg(a, b),
                    lengthKm = minOf(shareKm, MAX_ARROW_LENGTH_KM),
                    index = k,
                ),
            )
        }
        return anchors
    }

    /** 一条河一次性取贴地序列 + 箭头锚点（渲染 pass 便捷出口）。 */
    fun groundAndAnchors(
        river: RiverLine,
        elevation: TerrainElevation,
    ): Pair<List<GroundSample>, List<FlowAnchor>> {
        val ground = samplePath(river, elevation)
        return ground to flowAnchors(ground)
    }

    private fun clampedHeight(h: Double): Double = when {
        !h.isFinite() -> 0.0
        h < 0.0 -> 0.0
        else -> h
    }

    /**
     * 沙盘局部平面方位角（度，正北 0，顺时针）：与 [LatLng.toLocalKm] 同一套等距圆柱近似，
     * 不放大圆公式。纬向段（Δlat=0）恒为正东 90.0，与投影链屏幕侧换算一致。
     */
    private fun planarBearingDeg(a: GroundSample, b: GroundSample): Double {
        val east = (b.lng - a.lng) * cos(Math.toRadians(a.lat))
        val north = b.lat - a.lat
        if (east == 0.0 && north == 0.0) return 0.0
        return (Math.toDegrees(atan2(east, north)) + 360.0) % 360.0
    }
}
