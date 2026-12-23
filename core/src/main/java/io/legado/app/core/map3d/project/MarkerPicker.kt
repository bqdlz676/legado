package io.legado.app.core.map3d.project

import kotlin.math.sqrt

/**
 * 屏幕标记（不可变快照）：下标 + 屏幕像素坐标。
 * @param index 标记在原列表中的下标，回源定位用
 * @param x 屏幕像素 x（左→右）
 * @param y 屏幕像素 y（上→下）
 */
data class ScreenMarker(
    val index: Int,
    val x: Double,
    val y: Double,
)

/**
 * 命中回执：最近标记下标与屏幕距离（像素）。无命中时 [MarkerPicker.pick] 返 null。
 */
data class PickedMarker(
    val index: Int,
    val distancePx: Double,
)

/**
 * 屏幕点反查内核（纯函数，无状态）：阈值距离内取最近标记。
 *
 * 口径：
 *  - 欧氏屏幕距离；距离 ≤ [thresholdPx]（含等号）才算命中；
 *  - 并列同距保先出现的标记（严格小于才替换），结果可回源；
 *  - 空列表、阈值非有限 / 负、查询点非有限、标记坐标非有限，一律返 null（安全不命中），
 *    不凭空造命中、不抛异常。
 */
object MarkerPicker {

    fun pick(
        screenX: Double,
        screenY: Double,
        markers: List<ScreenMarker>,
        thresholdPx: Double,
    ): PickedMarker? {
        if (!screenX.isFinite() || !screenY.isFinite()) return null
        if (!thresholdPx.isFinite() || thresholdPx < 0.0) return null

        var best: PickedMarker? = null
        for (marker in markers) {
            if (!marker.x.isFinite() || !marker.y.isFinite()) continue
            val dx = marker.x - screenX
            val dy = marker.y - screenY
            val distance = sqrt(dx * dx + dy * dy)
            if (distance <= thresholdPx && (best == null || distance < best.distancePx)) {
                best = PickedMarker(marker.index, distance)
            }
        }
        return best
    }
}
