package io.legado.app.ui2.shelf.parallax

/**
 * 一阶低通阻尼：`new = previous + (raw - previous) * damping`。
 * 纯函数，可单测；不持有帧间状态，上一帧值由调用点传入。
 *
 * @param raw 本帧原始滚动量。
 * @param previous 上一帧阻尼后的滚动量。
 * @param damping 平滑系数，默认 0.18f：0f 完全保留历史（不动），1f 直接取原始值；
 * 超出 0f..1f 夹回区间，不抛异常。
 */
fun dampedScroll(raw: Float, previous: Float, damping: Float = 0.18f): Float {
    val k = damping.coerceIn(0f, 1f)
    return previous + (raw - previous) * k
}
