package io.legado.app.core.pageflip.fold

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * 卷角所在页角。
 *
 * 〔为什么分四档〕四角的弧心方向、起止角度各不相同；枚举收口几何参数，避免调用方
 * 拼坐标时写错镜像。
 */
enum class FoldCorner {
    TOP_LEFT,
    TOP_RIGHT,
    BOTTOM_LEFT,
    BOTTOM_RIGHT,
}

/**
 * 卷角多边形生成：按卷角半径算多边形顶点（角点 + 两切边点 + 圆弧采样点）。
 *
 * 〔为什么需要本件〕卷角外形由页角、半径与弧段数决定；本件只出几何顶点，不绘图、
 * 不接渲染层，渲染方自行连线填色。
 *
 * 〔规则〕
 * - 半径先经 [FoldRadius] 收口；页面尺寸非法时返回空轮廓，不产半成品顶点。
 * - 弧段数 <1 收敛到 1（至少一段弧，不能零段）。
 * - 顶点顺序：角点 → 切边点一 → 弧采样 → 切边点二，沿轮廓单向行进，便于拓扑校验。
 */
object FoldPolygon {

    /** 默认弧段数：视觉上圆顺即可，再多分段属过度采样。 */
    const val DEFAULT_ARC: Int = 6

    /** 弧段数下限：至少一段，否则弧退化成单点。 */
    const val MIN_ARC: Int = 1

    /** 卷角几何帧：角点、两切点、弧心、弧起止角。 */
    private data class Frame(
        val anchor: FoldVertex,
        val tangentA: FoldVertex,
        val tangentB: FoldVertex,
        val centerX: Double,
        val centerY: Double,
        val angle0: Double,
        val angle1: Double,
    )

    fun outline(
        pageW: Double,
        pageH: Double,
        corner: FoldCorner,
        radius: Double,
        arcSegments: Int = DEFAULT_ARC,
    ): List<FoldVertex> {
        val rr = FoldRadius.resolve(radius, pageW, pageH)
        if (rr.illegalPage) return emptyList()
        val r = rr.radius
        val segments = arcSegments.coerceAtLeast(MIN_ARC)
        val frame = frame(pageW, pageH, corner, r)

        val vertices = ArrayList<FoldVertex>()
        vertices.add(frame.anchor)
        vertices.add(frame.tangentA)
        // 弧采样跳过首尾：首尾即两切点，避免重复顶点把边拉长。
        for (i in 1 until segments) {
            val t = i.toDouble() / segments
            val angle = frame.angle0 + (frame.angle1 - frame.angle0) * t
            vertices.add(
                FoldVertex(
                    frame.centerX + r * cos(angle),
                    frame.centerY + r * sin(angle),
                )
            )
        }
        vertices.add(frame.tangentB)
        return vertices
    }

    /** 按页角展开几何帧；坐标 y 向下。 */
    private fun frame(w: Double, h: Double, corner: FoldCorner, r: Double): Frame = when (corner) {
        FoldCorner.TOP_LEFT -> Frame(
            anchor = FoldVertex(0.0, 0.0),
            tangentA = FoldVertex(r, 0.0),
            tangentB = FoldVertex(0.0, r),
            centerX = r, centerY = r,
            angle0 = PI / 2.0, angle1 = PI,
        )
        FoldCorner.TOP_RIGHT -> Frame(
            anchor = FoldVertex(w, 0.0),
            tangentA = FoldVertex(w - r, 0.0),
            tangentB = FoldVertex(w, r),
            centerX = w - r, centerY = r,
            angle0 = -PI / 2.0, angle1 = 0.0,
        )
        FoldCorner.BOTTOM_LEFT -> Frame(
            anchor = FoldVertex(0.0, h),
            tangentA = FoldVertex(0.0, h - r),
            tangentB = FoldVertex(r, h),
            centerX = r, centerY = h - r,
            angle0 = PI, angle1 = PI / 2.0,
        )
        FoldCorner.BOTTOM_RIGHT -> Frame(
            anchor = FoldVertex(w, h),
            tangentA = FoldVertex(w, h - r),
            tangentB = FoldVertex(w - r, h),
            centerX = w - r, centerY = h - r,
            angle0 = 0.0, angle1 = -PI / 2.0,
        )
    }
}
