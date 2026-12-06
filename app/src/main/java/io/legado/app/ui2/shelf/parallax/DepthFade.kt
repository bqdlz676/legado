package io.legado.app.ui2.shelf.parallax

/**
 * 纵深衰减透明度：越深越淡，但不低于 [FLOOR]（0.35），保证远景层不消失、不留空白态。
 * 纯函数，可单测。
 *
 * @param depth 当前层纵深。
 * @param maxDepth 纵深满量程；≤0 时按 0 处理（不除零）。
 */
fun depthAlpha(depth: Float, maxDepth: Float = 1f): Float {
    val t = if (maxDepth <= 0f) 0f else (depth / maxDepth).coerceIn(0f, 1f)
    return (1f - (1f - FLOOR) * t).coerceAtLeast(FLOOR)
}

/** 远景透明度下限：再淡也保留 0.35，避免远层隐没。 */
private const val FLOOR = 0.35f
