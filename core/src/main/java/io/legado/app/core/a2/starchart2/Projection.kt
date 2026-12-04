package io.legado.app.core.a2.starchart2

import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.toRadians

/**
 * 天球坐标到单位圆星图的正交投影（纯 JVM 内核，零平台依赖）。
 *
 * 为什么投影收口在本件：赤经赤纬到纸面点位是纯几何换算，渲染层只拿回执自贴；
 * 本件不读星表、不绑画布类型，换投影方式也只改这一件。
 */
object Projection {

    /**
     * 投影回执（不可变纯数据）。
     *
     * @param x 单位圆内横坐标 [-1,1]；invalid / pole 时为 0
     * @param y 单位圆内纵坐标 [-1,1]；invalid / pole 时为 0
     * @param clamped 赤纬越过 ±90 被钳回端点
     * @param pole 落在天南极或天北极，除零保护返圆心
     * @param invalid 入参非有限（NaN / 无穷），没有可投影的几何意义
     */
    data class Point(
        val x: Double,
        val y: Double,
        val clamped: Boolean,
        val pole: Boolean,
        val invalid: Boolean,
    )

    /**
     * 赤经（度，0–360）、赤纬（度，-90–90）投影到单位圆。
     *
     * 口径：
     * 1. 入参非有限 → invalid，点位归零，不进任何累计；
     * 2. 赤纬越界（>90 或 <-90）钳到 ±90，标 clamped；
     * 3. 极点（钳后恰为 ±90）除零保护返圆心，标 pole，避免退化成 ±0 抖动；
     * 4. 其余按正交投影：x = cos(dec)·cos(ra)，y = cos(dec)·sin(ra)，赤道压在圆周；
     * 5. 赤经只做圆周归一带（floorMod 到 0–360），不越界标记。
     */
    fun project(raDeg: Double, decDeg: Double): Point {
        if (!raDeg.isFinite() || !decDeg.isFinite()) {
            return Point(0.0, 0.0, clamped = false, pole = false, invalid = true)
        }

        var effDec = decDeg
        var clamped = false
        if (decDeg > 90.0) {
            effDec = 90.0
            clamped = true
        } else if (decDeg < -90.0) {
            effDec = -90.0
            clamped = true
        }

        if (effDec == 90.0 || effDec == -90.0) {
            return Point(0.0, 0.0, clamped = clamped, pole = true, invalid = false)
        }

        val ra = floorMod(raDeg, 360.0).toRadians()
        val dec = effDec.toRadians()
        val radial = cos(dec)
        return Point(
            x = radial * cos(ra),
            y = radial * sin(ra),
            clamped = clamped,
            pole = false,
            invalid = false,
        )
    }

    /** 双精度向下取模：负数赤经绕到 0–360 区间，截断取模会把西经甩到负侧。 */
    private fun floorMod(value: Double, modulus: Double): Double {
        var remainder = value % modulus
        if (remainder < 0.0) remainder += modulus
        return remainder
    }
}
