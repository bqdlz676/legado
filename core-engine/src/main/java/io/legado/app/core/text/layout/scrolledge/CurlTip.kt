package io.legado.app.core.text.layout.scrolledge

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** 卷起端圆周上的二维点（页面系：x 向右、y 向下）。 */
data class CurlPoint(val x: Double, val y: Double)

/**
 * 卷起末端几何：圆心与弧终点。
 *
 * @property center 卷圆中心（px）。
 * @property tip 弧终点（px）；恒落在卷圆圆周上，到圆心距离等于 [radius]。
 * @property radius 卷圆半径（px）；被钳制后为 1。
 * @property clamped 半径被钳制过。
 */
data class CurlArc(
    val center: CurlPoint,
    val tip: CurlPoint,
    val radius: Double,
    val clamped: Boolean,
)

/**
 * 卷边末端：由边沿卷起端推卷圆圆心与弧终点。
 *
 * 〔几何口径〕默认底边卷起：走向切线 +x，内法向 −y（向上卷）；卷圆过卷起点，
 * 圆心自起点沿内法向偏移一个半径；卷角 θ = 卷起深度 / 半径，弧终点在圆周上转过 θ。
 * 边的朝向映射（顶边 / 左右边）由渲染层另做，本件只出底边约定下的几何。
 *
 * 〔失效口径〕curlPx <0 视为不卷，返回 null（记账记 none）；radiusPx ≤0 / 非有限值
 * 钳 1 并标 [CurlArc.clamped]，不猜默认卷深。
 */
object CurlTip {

    /** 半径兜底值（px）；注入非正时退回，避免零半径除零。 */
    const val DEFAULT_RADIUS: Double = 1.0

    private const val TWO_PI: Double = 2.0 * PI

    /**
     * @param edgeEnd 边沿卷起端（卷起点，在卷圆圆周上）。
     * @param curlPx 卷起深度（弧长，px）；<0 不卷返回 null。
     * @param radiusPx 卷圆半径（px）；≤0 钳 [DEFAULT_RADIUS]。
     */
    fun curl(edgeEnd: CurlPoint, curlPx: Double, radiusPx: Double): CurlArc? {
        if (!curlPx.isFinite() || curlPx < 0.0) return null

        val clamped = !radiusPx.isFinite() || radiusPx <= 0.0
        val r = if (clamped) DEFAULT_RADIUS else radiusPx

        // 圆心：自卷起点沿内法向（−y）偏移 r；起点相对圆心为 (0, r)。
        val center = CurlPoint(x = edgeEnd.x, y = edgeEnd.y - r)
        val theta = (curlPx / r).coerceIn(0.0, TWO_PI)
        val tip = CurlPoint(
            x = center.x + r * sin(theta),
            y = center.y + r * cos(theta),
        )
        return CurlArc(center = center, tip = tip, radius = r, clamped = clamped)
    }
}
