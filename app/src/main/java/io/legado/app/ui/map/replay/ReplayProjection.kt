package io.legado.app.ui.map.replay

import kotlin.math.cos
import kotlin.math.min

/**
 * 回放战役平面投影（纯 JVM，切片-07 软渲染兜底）。
 *
 * 回放软渲染不走 GLES：经纬度先按等距圆柱近似收成局部平面，再等比缩进画布矩形内、
 * 居中摆放。为什么本地一份：回放域不引用沙盘的投影约定（与本地复制的 [LatLng] 同口径），
 * 单测可直接喂经纬度断言落位。
 *
 * 兜底铁律：点位为空 / 包围盒退化（单点或 NaN 输入）时投影回落画布中心，
 * 不抛异常、不产出 NaN、不留空白态。
 */
class ReplayProjection(
    private val minLat: Double,
    private val maxLat: Double,
    private val minLng: Double,
    private val maxLng: Double,
    private val viewportW: Float,
    private val viewportH: Float,
    private val padding: Float,
    /** 包围盒退化（空 / 单点 / 全 NaN / 全部同点）：所有锚点落画布中心。 */
    private val centered: Boolean = false,
) {
    private val latSpan = (maxLat - minLat).coerceAtLeast(MIN_SPAN)
    private val lngSpan = (maxLng - minLng).coerceAtLeast(MIN_SPAN)
    private val cosMid = cos(Math.toRadians((minLat + maxLat) / 2))

    private val scale = min(
        (viewportW - padding * 2) / (lngSpan * cosMid),
        (viewportH - padding * 2) / latSpan,
    )
    private val contentW = (lngSpan * cosMid * scale).toFloat()
    private val contentH = (latSpan * scale).toFloat()
    private val originX = padding + (viewportW - padding * 2 - contentW) / 2
    private val originY = padding + (viewportH - padding * 2 - contentH) / 2

    /** 经度 → 画布 x（像素）；退化模式回落画布中心。 */
    fun xOf(lng: Double): Float =
        if (centered) viewportW / 2 else originX + ((lng - minLng) * cosMid * scale).toFloat()

    /** 纬度 → 画布 y（像素）；北在上，纬度越大 y 越小；退化模式回落画布中心。 */
    fun yOf(lat: Double): Float =
        if (centered) viewportH / 2 else originY + ((maxLat - lat) * scale).toFloat()

    /** 经纬度点位 → 画布二维坐标。 */
    fun project(point: LatLng): Offset2D = Offset2D(xOf(point.lng), yOf(point.lat))

    companion object {
        /** 包围盒退化兜底跨度（度）。 */
        const val MIN_SPAN: Double = 1e-6

        /** 画布四周默认留白（dp）。 */
        const val DEFAULT_PADDING_DP: Float = 18f

        /** 由战役全部锚点（棋子 + 势力多边形顶点）构造投影；空 / 单点 / 全 NaN / 同点退化回落画布中心。 */
        fun from(
            anchors: List<LatLng>,
            viewportW: Float,
            viewportH: Float,
            padding: Float = DEFAULT_PADDING_DP,
        ): ReplayProjection {
            val valid = anchors.filter { it.lat.isFinite() && it.lng.isFinite() }
            if (valid.size <= 1) {
                return ReplayProjection(0.0, 0.0, 0.0, 0.0, viewportW, viewportH, padding, centered = true)
            }
            var minLat = valid.first().lat
            var maxLat = minLat
            var minLng = valid.first().lng
            var maxLng = minLng
            valid.forEach { p ->
                if (p.lat < minLat) minLat = p.lat
                if (p.lat > maxLat) maxLat = p.lat
                if (p.lng < minLng) minLng = p.lng
                if (p.lng > maxLng) maxLng = p.lng
            }
            val degenerate = (maxLat - minLat) < MIN_SPAN && (maxLng - minLng) < MIN_SPAN
            return ReplayProjection(
                minLat, maxLat, minLng, maxLng, viewportW, viewportH, padding,
                centered = degenerate,
            )
        }
    }
}

/** 投影后的二维坐标（纯数值，不绑 Compose 类型，便于纯 JVM 单测）。 */
data class Offset2D(val x: Float, val y: Float)
