package io.legado.app.core.emptystate.ornament.dot

/**
 * 墨点：圆心与半径。纯几何数据，不渲染、不碰平台画布。
 *
 * @param cx 圆心横坐标（抽象像素）。
 * @param cy 圆心纵坐标（抽象像素）。
 * @param radius 墨点半径；≤0 兜底为 [MIN_RADIUS]，不画零径残点。
 */
data class InkDot(
    val cx: Int,
    val cy: Int,
    val radius: Int,
) {

    companion object {

        /** 墨点允许的最小半径，过细时钳到此值，避免画成一个像素噪点。 */
        const val MIN_RADIUS: Int = 1

        /** 建点：半径非法时向内兜底，坐标原样落位。 */
        fun create(cx: Int, cy: Int, radius: Int): InkDot =
            InkDot(cx = cx, cy = cy, radius = radius.coerceAtLeast(MIN_RADIUS))
    }
}
