package io.legado.app.ui2.page.curl

import kotlin.math.PI
import kotlin.math.hypot
import kotlin.math.min

/** 可卷曲的四个页角。 */
enum class Corner { TopLeft, TopRight, BottomLeft, BottomRight }

/**
 * 翻页折角的几何快照：折起的角、锚点（该角在页面上的原始坐标）、卷起半径与折角弧度。
 * 纯数据，零 Compose 依赖，可在单测里直接比对。
 *
 * @param anchorX 折角锚点 x（页面坐标）。
 * @param anchorY 折角锚点 y（页面坐标）。
 * @param radius 自锚点沿两条邻边卷起的半径，随拖拽距离递增，上限为页面短边。
 * @param angle 折角弧度，夹在 [0, π/4]；0 为平页，π/4 为最卷。
 */
data class CurlGeometry(
    val corner: Corner,
    val anchorX: Float,
    val anchorY: Float,
    val radius: Float,
    val angle: Float,
) {
    companion object {
        /** 折角弧度上限：再卷也不超过 45°，避免纸面翻面全黑。 */
        const val MAX_ANGLE: Float = (PI / 4.0).toFloat()
    }
}

/** 四角锚点坐标表，顺序与判定一一对应。 */
private data class Anchor(val corner: Corner, val x: Float, val y: Float)

/**
 * 由拖拽位置推导折角几何。
 *
 * 规则：指针位置先夹回页面边界；取距离最近的页角；
 * 距该角不足 [threshold]（px）返回 null（判定为误触，不卷曲）；
 * 够阈值后卷起半径 = 距离 − 阈值，弧度按卷起进度在 [0, π/4] 间线性增长。
 *
 * 宽 / 高非法（≤0）时返回 null，不抛异常、不留空白态。
 */
fun curlFrom(
    dragX: Float,
    dragY: Float,
    width: Float,
    height: Float,
    threshold: Float,
): CurlGeometry? {
    if (width <= 0f || height <= 0f) return null
    val x = dragX.coerceIn(0f, width)
    val y = dragY.coerceIn(0f, height)
    val safeThreshold = threshold.coerceAtLeast(0f)

    val anchors = listOf(
        Anchor(Corner.TopLeft, 0f, 0f),
        Anchor(Corner.TopRight, width, 0f),
        Anchor(Corner.BottomLeft, 0f, height),
        Anchor(Corner.BottomRight, width, height),
    )

    var best: Anchor? = null
    var bestDist = Float.MAX_VALUE
    for (a in anchors) {
        val d = hypot((x - a.x).toDouble(), (y - a.y).toDouble()).toFloat()
        if (d < bestDist) {
            bestDist = d
            best = a
        }
    }
    val anchor = best ?: return null

    if (bestDist < safeThreshold) return null

    val maxReach = min(width, height)
    val radius = (bestDist - safeThreshold).coerceIn(0f, maxReach)
    val progress = if (maxReach <= 0f) 0f else (radius / maxReach).coerceIn(0f, 1f)
    val angle = CurlGeometry.MAX_ANGLE * progress

    return CurlGeometry(
        corner = anchor.corner,
        anchorX = anchor.x,
        anchorY = anchor.y,
        radius = radius,
        angle = angle,
    )
}
