package io.legado.app.core.map3ddeepen.cull

/**
 * 视口矩形（纯 JVM 不可变，左上原点，宽高非负）。
 *
 * 为什么判定用闭区间：贴在视口边框上的点 / 框属于「跨边界」一侧，按规格计入可见；
 * 若用开区间，边框上的条目会被误剔，滚动边界处标注成片闪丢。
 */
data class CullRect(
    val x: Double,
    val y: Double,
    val width: Double,
    val height: Double,
) {
    init {
        require(width >= 0.0) { "视口宽度不得为负: $width" }
        require(height >= 0.0) { "视口高度不得为负: $height" }
    }

    /** 右边界 x 坐标（含）。 */
    val right: Double get() = x + width

    /** 下边界 y 坐标（含）。 */
    val bottom: Double get() = y + height

    /** 点是否在矩形内或贴边；非有限坐标返回 false，交引擎记 INVALID_PROJECTION。 */
    fun contains(px: Double, py: Double): Boolean {
        if (!px.isFinite() || !py.isFinite()) return false
        return px >= x && px <= right && py >= y && py <= bottom
    }

    /** 点是否恰在四条边框之一上；跨边界判定据此把贴边条计入可见。 */
    fun onEdge(px: Double, py: Double): Boolean {
        if (!contains(px, py)) return false
        return px == x || px == right || py == y || py == bottom
    }

    companion object {

        /** 以原点为左上的整屏视口矩形。 */
        fun viewport(width: Double, height: Double): CullRect = CullRect(0.0, 0.0, width, height)
    }
}
