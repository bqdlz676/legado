package io.legado.app.core.pagefold.crease

import kotlin.math.hypot

/**
 * 二次贝塞尔控制点求解回执。
 *
 * @property cx 控制点 x（页坐标系）
 * @property cy 控制点 y（页坐标系）
 * @property bulge 收口后的拱高：折痕相对弦线的隆起量，≥0
 * @property valid 端点与弦长是否成立；false 时控制点不可用
 * @property degenerate 弦长退化（两端重合），法向无定义
 * @property clampedBulge 原拱高非有限或为负，已钳到 0
 */
data class BezierControl(
    val cx: Double,
    val cy: Double,
    val bulge: Double,
    val valid: Boolean,
    val degenerate: Boolean,
    val clampedBulge: Boolean,
)

/**
 * 折痕贝塞尔控制点求解：由折痕两端点与拱高求二次贝塞尔单控制点。
 *
 * 〔为什么需要本件〕折痕隆起不是直线，需要一条带弧的曲线；二次贝塞尔只凭一个控制点
 * 即可定弧，控制点落在弦线中垂线方向，拱高决定隆起幅度。求解与渲染解耦，本件不绘图。
 *
 * 〔几何口径〕二次贝塞尔 B(t)=(1-t)²P0+2(1-t)tP1+t²P2，t=0.5 处弧顶到弦线的距离
 * 恰为控制点到弦线距离的一半；故控制点相对弦中点沿单位法向偏移 2·h。
 *
 * 〔规则〕
 * - 端点任一非有限：[valid]=false，控制点记 0。
 * - 弦长 ≤ [DEGENERATE_EPS]：[degenerate]=true，法向无定义，[valid]=false。
 * - 拱高非有限或为负：钳到 0 并标 [clampedBulge]（负拱高等于反向隆起，侧别由上层
 *   镜像端点表达，不在本件用负号）。
 *
 * 〔纯度承诺〕纯函数；无 IO、无 clock、无随机；浮点比较见 [DEGENERATE_EPS] 注释。
 */
object CreaseBezier {

    /** 弦长退化容差：短于该值视为两端重合，法向方向由数值噪声主导，不可信。 */
    const val DEGENERATE_EPS: Double = 1e-12

    /**
     * 求解控制点。
     *
     * @param ax 折痕起点 x
     * @param ay 折痕起点 y
     * @param bx 折痕终点 x
     * @param by 折痕终点 y
     * @param bulge 拱高 h ≥0；隆起幅度，单位同页面尺寸
     */
    fun control(
        ax: Double,
        ay: Double,
        bx: Double,
        by: Double,
        bulge: Double,
    ): BezierControl {
        val endpointsFinite = ax.isFinite() && ay.isFinite() && bx.isFinite() && by.isFinite()
        if (!endpointsFinite) {
            return BezierControl(0.0, 0.0, 0.0, valid = false, degenerate = false, clampedBulge = false)
        }
        val dx = bx - ax
        val dy = by - ay
        val chord = hypot(dx, dy)
        if (chord <= DEGENERATE_EPS) {
            // 两端重合：弦线方向不存在，法向无从取，不能硬算一个方向带进渲染。
            return BezierControl(0.0, 0.0, 0.0, valid = false, degenerate = true, clampedBulge = false)
        }
        // 拱高收口：脏值与负值一律落 0，平弦不隆起。
        val bulgeClamped = !bulge.isFinite() || bulge < 0.0
        val h = if (bulgeClamped) 0.0 else bulge
        val nx = -dy / chord
        val ny = dx / chord
        val mx = (ax + bx) / 2.0
        val my = (ay + by) / 2.0
        // 控制点 = 弦中点 + 2h·单位法向（弧顶高度 = 控制点偏移 / 2）。
        val cx = mx + 2.0 * h * nx
        val cy = my + 2.0 * h * ny
        return BezierControl(
            cx = cx,
            cy = cy,
            bulge = h,
            valid = true,
            degenerate = false,
            clampedBulge = bulgeClamped,
        )
    }
}
