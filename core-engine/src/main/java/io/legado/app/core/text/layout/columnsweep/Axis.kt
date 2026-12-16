package io.legado.app.core.text.layout.columnsweep

import kotlin.math.abs

/**
 * 视口平面坐标（阅读系 / 屏幕系通用载体，分量为 px）。
 */
data class Point(val x: Double, val y: Double)

/**
 * 坐标系转置回执。
 *
 * @property point 转换后坐标；[valid] 为 false 时保留原点。
 * @property valid 输入坐标或页高非有限判 invalid；横排原样直返。
 */
data class AxisResult(val point: Point, val valid: Boolean)

/**
 * 阅读系 ↔ 屏幕系坐标转置。
 *
 * 〔为什么整体转置一次〕竖排下「行」是横的、「列」是竖的，阅读系与屏幕系互为 90° 转置；
 * 若在各绘制入口分别写横竖特例，两套逻辑会随排版迭代漂移，故转置只在本件收口。
 * 〔口径〕横排两系一致原样返回；竖排阅读→屏幕：(x, y) → (pageH − y, x)，
 * 屏幕→阅读为其逆映射：(x, y) → (y, pageH − x)，两次往返逐位相等。
 * 〔兜底〕坐标或页高非有限判 invalid 返原点，不替调用方猜落点；页高由上层视口注入，不写死。
 */
object Axis {

    /** 默认页高（px），仅作可注入缺省；真实页高由上层视口回灌。 */
    const val DEFAULT_PAGE_H: Double = 1024.0

    /** 往返逐位相等的默认浮点容差。 */
    const val DEFAULT_TOLERANCE: Double = 1e-9

    /** 阅读系坐标 → 屏幕系坐标。 */
    fun toScreen(p: Point, vertical: Boolean, pageH: Double = DEFAULT_PAGE_H): AxisResult =
        convert(p, vertical, pageH, toScreen = true)

    /** 屏幕系坐标 → 阅读系坐标（[toScreen] 的逆映射）。 */
    fun toReading(p: Point, vertical: Boolean, pageH: Double = DEFAULT_PAGE_H): AxisResult =
        convert(p, vertical, pageH, toScreen = false)

    /**
     * 往返一致性：屏幕→阅读→屏幕后与原坐标逐位相等，误差 ≤ [tolerance]。
     * 任一段回执 invalid 即判不等；容差可注入，便于收紧测试或放宽高精度坐标。
     */
    fun roundtripEqual(
        p: Point,
        vertical: Boolean,
        pageH: Double = DEFAULT_PAGE_H,
        tolerance: Double = DEFAULT_TOLERANCE,
    ): Boolean {
        val screen = toScreen(p, vertical, pageH)
        if (!screen.valid) return false
        val back = toReading(screen.point, vertical, pageH)
        if (!back.valid) return false
        return abs(back.point.x - p.x) <= tolerance && abs(back.point.y - p.y) <= tolerance
    }

    private fun convert(p: Point, vertical: Boolean, pageH: Double, toScreen: Boolean): AxisResult {
        if (!finite(p.x) || !finite(p.y) || !finite(pageH) || pageH <= 0.0) {
            return AxisResult(Point(0.0, 0.0), valid = false)
        }
        if (!vertical) return AxisResult(p, valid = true)
        val out = if (toScreen) Point(pageH - p.y, p.x) else Point(p.y, pageH - p.x)
        return AxisResult(out, valid = true)
    }

    /** 非有限（NaN / ±Inf）一律不收，避免转置后把脏坐标带进分页与命中判定。 */
    private fun finite(v: Double): Boolean = !v.isNaN() && !v.isInfinite()
}
