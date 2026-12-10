package io.legado.app.ui.map.sandbox

import kotlin.math.min

/**
 * 投影后的地表落点（纯数值，不绑 Compose 类型，便于纯 JVM 单测）。
 *
 * @param x 画布横坐标（像素）
 * @param y 画布纵坐标（像素，已按地形高度做垂直抬升；高处向上浮）
 * @param height 采样到的地形高度（世界单位，未叠加箭头净空）
 */
data class ProjectedGround(val x: Float, val y: Float, val height: Double)

/**
 * 沙盘软渲染平面投影（纯 JVM，切片-06 软渲染兜底；U10 D10）。
 *
 * 不走 GLES：经纬度先按等距圆柱近似收成以 [focus] 为原点的局部平面（公里，口径同
 * [LatLng.toLocalKm]），再等比缩进画布矩形内居中摆放，北在上。地形高度在屏幕上换算成
 * 垂直抬升（像素 / 世界单位见 [GROUND_LIFT_PX_PER_UNIT]），与回放棋子
 * 基座贴地抬升同一口径。
 *
 * 兜底铁律：锚点为空 / 包围盒退化（单点或 NaN 输入）时投影回落画布中心，
 * 不抛异常、不产出 NaN、不留空白态。
 */

/** 地形高度 → 屏幕垂直抬升换算系数（px / 世界单位）。 */
private const val GROUND_LIFT_PX_PER_UNIT: Double = 1.0
class SandboxProjection private constructor(
    private val viewportW: Float,
    private val viewportH: Float,
    private val originX: Float,
    private val originY: Float,
    /** 投影比例尺：像素 / 公里。 */
    private val scale: Float,
    private val focus: LatLng,
    private val centerEast: Double,
    private val centerNorth: Double,
) {

    /** 经纬度 + 地表高度 → 画布落点；高度按净空口径换算成向上的像素抬升。 */
    fun project(lat: Double, lng: Double, height: Double): ProjectedGround {
        val safeLat = if (lat.isFinite()) lat else focus.lat
        val safeLng = if (lng.isFinite()) lng else focus.lng
        val (east, north) = LatLng(safeLat, safeLng).toLocalKm(focus)
        val x = originX + ((east - centerEast) * scale.toDouble()).toFloat()
        val y = originY + ((centerNorth - north) * scale.toDouble()).toFloat()
        val liftPx = (height * GROUND_LIFT_PX_PER_UNIT).toFloat()
        return ProjectedGround(x, y - liftPx, height)
    }

    companion object {

        /** 包围盒退化兜底跨度（公里）。 */
        const val MIN_SPAN_KM: Double = 1e-6

        /** 画布四周默认留白（dp）。 */
        const val DEFAULT_PADDING_DP: Float = 18f

        /**
         * 由可见河流锚点构造投影；锚点为空时回落画布中心，比例尺取 1px/km 兜底。
         */
        fun from(
            anchors: List<LatLng>,
            viewportW: Float,
            viewportH: Float,
            focus: LatLng,
            padding: Float = DEFAULT_PADDING_DP,
        ): SandboxProjection {
            if (anchors.isEmpty()) {
                return SandboxProjection(
                    viewportW, viewportH, viewportW / 2f, viewportH / 2f, 1f, focus, 0.0, 0.0,
                )
            }
            var minEast = 0.0
            var maxEast = 0.0
            var minNorth = 0.0
            var maxNorth = 0.0
            var first = true
            anchors.forEach { p ->
                if (!p.lat.isFinite() || !p.lng.isFinite()) return@forEach
                val (east, north) = p.toLocalKm(focus)
                if (first) {
                    minEast = east; maxEast = east; minNorth = north; maxNorth = north
                    first = false
                } else {
                    if (east < minEast) minEast = east
                    if (east > maxEast) maxEast = east
                    if (north < minNorth) minNorth = north
                    if (north > maxNorth) maxNorth = north
                }
            }
            if (first) {
                return SandboxProjection(
                    viewportW, viewportH, viewportW / 2f, viewportH / 2f, 1f, focus, 0.0, 0.0,
                )
            }

            val spanEast = (maxEast - minEast).coerceAtLeast(MIN_SPAN_KM)
            val spanNorth = (maxNorth - minNorth).coerceAtLeast(MIN_SPAN_KM)
            val scale = min(
                (viewportW - padding * 2f).toDouble() / spanEast,
                (viewportH - padding * 2f).toDouble() / spanNorth,
            ).toFloat()
            val centerEast = (minEast + maxEast) / 2.0
            val centerNorth = (minNorth + maxNorth) / 2.0
            val contentEast = (spanEast * scale.toDouble()).toFloat()
            val contentNorth = (spanNorth * scale.toDouble()).toFloat()
            val originX = padding + (viewportW - padding * 2f - contentEast) / 2f
            val originY = padding + (viewportH - padding * 2f - contentNorth) / 2f
            return SandboxProjection(
                viewportW, viewportH, originX, originY, scale, focus, centerEast, centerNorth,
            )
        }
    }
}
