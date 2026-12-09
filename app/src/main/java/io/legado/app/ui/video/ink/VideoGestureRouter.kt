package io.legado.app.ui.video.ink

import java.util.Locale

/**
 * 手势分区口径：左半屏亮度，右半屏音量；与 gsy 内核原有左右分区保持一致，
 * 避免老用户肌肉记忆失效。左右分界取屏宽中点，不设边缘死区。
 */
enum class VideoGestureZone { LeftBrightness, RightVolume }

/** 按触点横坐标判定分区；width 为壳层像素宽，调用方传入实测宽度。 */
fun zoneOf(x: Float, width: Float): VideoGestureZone =
    if (x < width / 2f) VideoGestureZone.LeftBrightness else VideoGestureZone.RightVolume

/**
 * 毫秒 → 时间轴文案。
 * 常规走 mm:ss；超过一小时兜底 hh:mm:ss；未知时长（≤0）落 00:00，不展示负号。
 */
fun formatTime(ms: Long): String {
    if (ms <= 0) return "00:00"
    val totalSec = ms / 1000
    val h = totalSec / 3600
    val m = (totalSec % 3600) / 60
    val s = totalSec % 60
    return if (h > 0) String.format(Locale.US, "%02d:%02d:%02d", h, m, s)
    else String.format(Locale.US, "%02d:%02d", m, s)
}
