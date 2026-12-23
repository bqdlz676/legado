package io.legado.app.core.sky

import io.legado.app.core.sky.SolarDialGeometryContract2.Contract
import io.legado.app.core.sky.SolarDialGeometryContract2.DialPoint
import io.legado.app.core.sky.SolarDialGeometryContract2.GeometryResult
import io.legado.app.core.sky.SolarDialGeometryContract2.GuaSegment
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [SolarDialGeometryContract2] 节气盘 24 点 + 卦条 12 段几何纯计算单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件 KDoc 口径：0° = 冬至、逆时针 15° / 节点、夏至对面 180°；卦段 30° / 段、
 * 半开 [start, end)、复卦自 0° 起；查表未命中落 Invalidated 不就近猜测。每条用例标注
 * 「改坏哪条生产规则会让它红」。
 */
class SolarDialGeometry2Test {

    /** 取点位解得结论；非 PointResolved 直接失败。 */
    private fun pointOf(name: String): DialPoint {
        return when (val r = Contract.pointAngleOf(name)) {
            is GeometryResult.PointResolved -> r.point
            is GeometryResult.SegmentResolved,
            is GeometryResult.Invalidated ->
                error("期望点位解得，实得 $r")
        }
    }

    /** 取卦段解得结论；非 SegmentResolved 直接失败。 */
    private fun segmentOf(name: String): GuaSegment {
        return when (val r = Contract.segmentOf(name)) {
            is GeometryResult.SegmentResolved -> r.segment
            is GeometryResult.PointResolved,
            is GeometryResult.Invalidated ->
                error("期望卦段解得，实得 $r")
        }
    }

    // ---- 正例 3 ----

    /** 正例 1：24 点位；冬至 0°、夏至 180°，相邻步长恒 15°。 */
    @Test
    fun `二十四点位冬至起逆时针十五度`() {
        val points = Contract.dialPoints()
        assertEquals(24, points.size)
        assertEquals(0.0, points.first().angleDeg, 1e-9)
        assertEquals("冬至", points.first().termName)
        val summer = points.first { it.termName == "夏至" }
        assertEquals(180.0, summer.angleDeg, 1e-9)
        points.zipWithNext().forEach { (a, b) ->
            assertEquals(Contract.POINT_STEP_DEG, b.angleDeg - a.angleDeg, 1e-9)
        }
    }

    /** 正例 2：12 卦段；复 [0,30)、乾 [150,180)、坤 [330,360)，每段 30°。 */
    @Test
    fun `十二卦段复卦起三十度一段`() {
        val segments = Contract.guaSegments()
        assertEquals(12, segments.size)
        assertEquals(GuaSegment(0, "复", 0.0, 30.0), segments.first())
        val qian = segments.first { it.guaName == "乾" }
        assertEquals(GuaSegment(5, "乾", 150.0, 180.0), qian)
        assertEquals(GuaSegment(11, "坤", 330.0, 360.0), segments.last())
        segments.forEach {
            assertEquals(Contract.GUA_SEGMENT_DEG, it.endDeg - it.startDeg, 1e-9)
        }
    }

    /** 正例 3：按名查表——春分 90°，泰卦段 [60,90)。 */
    @Test
    fun `按名查表春分与泰卦`() {
        assertEquals(90.0, pointOf("春分").angleDeg, 1e-9)
        assertEquals(GuaSegment(2, "泰", 60.0, 90.0), segmentOf("泰"))
    }

    // ---- 边界 2 ----

    /** 边界 1：点位角度全落 [0,360) 且互不重合；大雪 345°、立冬 315° 回绕正确。 */
    @Test
    fun `点位角度互不重合且不越界`() {
        val points = Contract.dialPoints()
        assertTrue(points.all { it.angleDeg >= 0.0 && it.angleDeg < 360.0 })
        assertEquals(points.size, points.map { it.angleDeg }.toSet().size)
        assertEquals(345.0, pointOf("大雪").angleDeg, 1e-9)
        assertEquals(315.0, pointOf("立冬").angleDeg, 1e-9)
    }

    /** 边界 2：卦段首尾相接铺满周天——前段 end 即后段 start，末段收尾 360°。 */
    @Test
    fun `卦段首尾相接铺满三百六十度`() {
        val segments = Contract.guaSegments()
        segments.zipWithNext().forEach { (a, b) ->
            assertEquals(a.endDeg, b.startDeg, 1e-9)
        }
        assertEquals(0.0, segments.first().startDeg, 1e-9)
        assertEquals(360.0, segments.last().endDeg, 1e-9)
    }

    // ---- 反例 1 ----

    /** 反例：节气名 / 卦名不在表内落 Invalidated，不就近取最近刻度或相邻卦段。 */
    @Test
    fun `未知名称查表失效不就近猜测`() {
        assertTrue(Contract.pointAngleOf("春节") is GeometryResult.Invalidated)
        assertTrue(Contract.segmentOf("乾卦") is GeometryResult.Invalidated)
        assertTrue(Contract.pointAngleOf("") is GeometryResult.Invalidated)
    }
}
