package io.legado.app.core.text.layout.silk

/**
 * 屏幕坐标 → 平铺纹理坐标的映射口径：只算相位与铺砖数量，不做绘制。
 *
 * 〔原点口径〕纹理从 (originX, originY) 起铺，屏幕点先减原点再回绕；原点平移时
 * 整张纹理随之平移，相位差保持一致，上层滚动 / 缩放只改原点不改样本。
 */
object TileMap {

    /**
     * 屏幕点 (screenX, screenY) 对应的纹理相位坐标，返回 (列, 行)，均落在 [0, sizePx)。
     * sizePx ≤ 0 时按 1 兜底，避免除零；负坐标回绕后不为负。
     */
    fun phaseFor(
        screenX: Int,
        screenY: Int,
        originX: Int,
        originY: Int,
        sizePx: Int,
    ): Pair<Int, Int> {
        val size = if (sizePx <= 0) 1 else sizePx
        val rx = wrap(screenX - originX, size)
        val ry = wrap(screenY - originY, size)
        return rx to ry
    }

    /**
     * 视口 (viewportW, viewportH) 需要铺的砖数，返回 (列数, 行数)。
     * 先按边长向上取整铺满视口，再各 +1 兜接缝：视口边缘若正好落在砖缝上，
     * 多铺一块盖住边缘半块，避免屏幕边缘露出一像素白线。
     */
    fun repeatCount(viewportW: Int, viewportH: Int, sizePx: Int): Pair<Int, Int> {
        val size = if (sizePx <= 0) 1 else sizePx
        val cols = ceilDiv(viewportW, size) + 1
        val rows = ceilDiv(viewportH, size) + 1
        return cols to rows
    }

    private fun wrap(value: Int, size: Int): Int = ((value % size) + size) % size

    /** 整数向上取整除法；视口边长非正时按 0 起算。 */
    private fun ceilDiv(viewport: Int, size: Int): Int {
        if (viewport <= 0) return 0
        return (viewport + size - 1) / size
    }
}
