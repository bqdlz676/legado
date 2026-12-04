package io.legado.app.core.text.layout.atlas

/** 世界坐标点（地图位置以平面化世界像素记）。 */
data class WorldPoint(val x: Double, val y: Double)

/** 屏幕坐标点；以视口左上为原点，x 向右、y 向下。 */
data class ScreenPoint(val x: Double, val y: Double)

/** 世界坐标矩形（左 / 上 / 右 / 下闭合区间）。 */
data class WorldRect(
    val left: Double,
    val top: Double,
    val right: Double,
    val bottom: Double,
) {
    /** 点是否落在矩形内（含边界）；贴边界即视为未越界。 */
    fun contains(point: WorldPoint): Boolean =
        point.x >= left && point.x <= right && point.y >= top && point.y <= bottom
}

/**
 * 地图视口：世界注视点 + 缩放倍率 + 屏幕尺寸，负责世界 ↔ 屏幕坐标互逆换算。
 *
 * 〔口径〕屏幕像素 = 世界距离 × zoom；视口中心 `(centerX, centerY)` 落在屏幕中点。
 * zoom 低于 [MIN_ZOOM] 钳到最小值并由 [clamped] 留痕；钳制之后两套换算仍互逆。
 */
data class Viewport(
    val centerX: Double,
    val centerY: Double,
    val widthPx: Double,
    val heightPx: Double,
    private val rawZoom: Double,
) {
    val zoom: Double = rawZoom.coerceAtLeast(MIN_ZOOM)

    /** 请求的 zoom 曾被钳到 [MIN_ZOOM]。 */
    val clamped: Boolean = rawZoom < MIN_ZOOM

    /** 世界坐标 → 屏幕坐标。 */
    fun worldToScreen(px: Double, py: Double): ScreenPoint =
        ScreenPoint(
            x = (px - centerX) * zoom + widthPx / 2.0,
            y = (py - centerY) * zoom + heightPx / 2.0,
        )

    /** 屏幕坐标 → 世界坐标；与 [worldToScreen] 互逆。 */
    fun screenToWorld(sx: Double, sy: Double): WorldPoint =
        WorldPoint(
            x = (sx - widthPx / 2.0) / zoom + centerX,
            y = (sy - heightPx / 2.0) / zoom + centerY,
        )

    /** 视口在世界坐标中的覆盖矩形，供瓦片覆盖与路线裁剪判定。 */
    fun worldRect(): WorldRect {
        val halfW = widthPx / (2.0 * zoom)
        val halfH = heightPx / (2.0 * zoom)
        return WorldRect(centerX - halfW, centerY - halfH, centerX + halfW, centerY + halfH)
    }

    companion object {
        /** 最低缩放倍率；低于此值整图退化成无法平移的整块，故钳回下限。 */
        const val MIN_ZOOM: Double = 1.0
    }
}
