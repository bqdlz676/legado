package io.legado.app.core.emptystate.ornament.arc

/**
 * 绢纹弧：圆心、半径、起止角（整数度）。纯几何记录，不渲染。
 *
 * @param cx 圆心横坐标（抽象像素）。
 * @param cy 圆心纵坐标（抽象像素）。
 * @param radius 弧半径；≤0 兜底 [MIN_RADIUS]。
 * @param startDeg 起始角（度）。
 * @param endDeg 结束角（度）；方向约定由布局层定，本件只存角度。
 */
data class SilkArc(
    val cx: Int,
    val cy: Int,
    val radius: Int,
    val startDeg: Int,
    val endDeg: Int,
) {

    /** 弧跨角（度），按 0..359 归一；起止相同记整圆 360。 */
    val spanDeg: Int
        get() {
            val s = ((startDeg % 360) + 360) % 360
            val e = ((endDeg % 360) + 360) % 360
            val diff = e - s
            return if (diff <= 0) diff + 360 else diff
        }

    companion object {

        /** 弧半径最小兜底值。 */
        const val MIN_RADIUS: Int = 1

        /** 建弧：半径非法向内兜底，角度原样落位。 */
        fun create(cx: Int, cy: Int, radius: Int, startDeg: Int, endDeg: Int): SilkArc =
            SilkArc(
                cx = cx,
                cy = cy,
                radius = radius.coerceAtLeast(MIN_RADIUS),
                startDeg = startDeg,
                endDeg = endDeg,
            )
    }
}
