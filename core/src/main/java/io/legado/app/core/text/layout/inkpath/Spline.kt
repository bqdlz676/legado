package io.legado.app.core.text.layout.inkpath

import kotlin.math.isFinite
import kotlin.math.max
import kotlin.math.min

/**
 * 一段二次贝塞尔：起点 [p0]、控制点 [cp]、终点 [p2]。
 *
 * 〔为什么存在〕二次贝塞尔只需一个控制点即可表达一段圆滑转场；点列直接连折线在拐点处
 * 出尖角，拟合后笔画过渡圆润。本件只出几何骨架，不建 `Path`、不碰画布。
 */
data class BezierSeg(
    val p0: CleanSample,
    val cp: CleanSample,
    val p2: CleanSample,
)

/**
 * 拟合结果：贝塞尔段列 + 两类留痕计数。
 *
 * @property segments 与锚点相邻对一一对应的段列，顺序与点列一致。
 * @property linear 退化为直线段的段数（点数 <3 时出现）。
 * @property clamped 控制点越出包围盒外扩范围、被钳回的段数。
 */
data class SplineOut(
    val segments: List<BezierSeg>,
    val linear: Int,
    val clamped: Int,
)

/**
 * 贝塞尔拟合内核（纯 JVM，零平台依赖）。
 *
 * 〔干什么〕把抽稀后的锚点列拟合成一串二次贝塞尔段：相邻锚点对为一段的起终点，控制点
 * 由段外前后两锚点的中点推出，沿切线方向把段间过渡拉顺。点数不足三点时无从取前后邻居，
 * 退化为直线段（控制点落在线段中点）并标 [linear]。
 *
 * 〔为什么控制点要钳回包围盒〕控制点若被邻居拉得过远，贝塞尔曲线会向控制点方向甩出一个
 * 大弧，笔画飞出触点轨迹之外（甩笔出界）。故控制点只允许落在起终点包围盒、按比例外扩的
 * 范围内；越界即钳回并标 [clamped]，曲线幅度有界。
 */
object Spline {

    /** 默认控制点外扩比例：包围盒各轴按自身边长的此比例向外放宽。 */
    const val DEFAULT_CONTROL_EXPAND_RATIO: Float = 0.5f

    /**
     * 入口：锚点列 → 二次贝塞尔段列；不足三点退化为直线段。
     *
     * @param points 抽稀后锚点列。
     * @param expandRatio 控制点外扩比例；非有限或 <0 时回落 [DEFAULT_CONTROL_EXPAND_RATIO]。
     */
    fun spline(points: List<CleanSample>, expandRatio: Float = DEFAULT_CONTROL_EXPAND_RATIO): SplineOut {
        val ratio = if (expandRatio.isFinite() && expandRatio >= 0f) expandRatio else DEFAULT_CONTROL_EXPAND_RATIO
        val n = points.size
        if (n < 2) {
            return SplineOut(segments = emptyList(), linear = 0, clamped = 0)
        }
        if (n < 3) {
            // 两点：无前后邻居可取，控制点落线段中点，段即直线。
            val segment = BezierSeg(p0 = points[0], cp = mid(points[0], points[1]), p2 = points[1])
            return SplineOut(segments = listOf(segment), linear = 1, clamped = 0)
        }
        var clamped = 0
        val segments = mutableListOf<BezierSeg>()
        for (i in 0 until n - 1) {
            val p0 = points[i]
            val p2 = points[i + 1]
            // 段外前后邻居：缺侧退回起终点本身，避免控制点凭空外推。
            val prev = if (i > 0) points[i - 1] else p0
            val next = if (i + 2 < n) points[i + 2] else p2
            val rawControl = mid(prev, next)
            val boxed = clampControl(p0, p2, rawControl, ratio)
            if (boxed.wasClamped) {
                clamped += 1
            }
            segments += BezierSeg(p0 = p0, cp = boxed.point, p2 = p2)
        }
        return SplineOut(segments = segments, linear = 0, clamped = clamped)
    }

    /** 两锚点中点：坐标与压感取算术平均，时间戳随起点（中点不承担速度口径）。 */
    private fun mid(a: CleanSample, b: CleanSample): CleanSample = CleanSample(
        x = (a.x + b.x) / 2f,
        y = (a.y + b.y) / 2f,
        tMs = a.tMs,
        pressure = (a.pressure + b.pressure) / 2f,
        pressureClamped = false,
        timeFixed = false,
    )

    /**
     * 控制点钳回包围盒外扩范围。
     *
     * 〔口径〕包围盒各轴边长乘比例得外扩量；起终点重合（边长为 0）时外扩量为 0，控制点
     * 钉在该重合点上。钳回只动控制点坐标，压感与时间戳沿用中点值。
     */
    private fun clampControl(
        p0: CleanSample,
        p2: CleanSample,
        control: CleanSample,
        ratio: Float,
    ): ClampedControl {
        val minX = min(p0.x, p2.x)
        val maxX = max(p0.x, p2.x)
        val minY = min(p0.y, p2.y)
        val maxY = max(p0.y, p2.y)
        val expandX = (maxX - minX) * ratio
        val expandY = (maxY - minY) * ratio
        val cx = control.x.coerceIn(minX - expandX, maxX + expandX)
        val cy = control.y.coerceIn(minY - expandY, maxY + expandY)
        val wasClamped = cx != control.x || cy != control.y
        return ClampedControl(
            point = control.copy(x = cx, y = cy),
            wasClamped = wasClamped,
        )
    }

    /** 钳回结果：控制点 + 是否发生过钳制。 */
    private data class ClampedControl(val point: CleanSample, val wasClamped: Boolean)
}
