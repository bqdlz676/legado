package io.legado.app.core.a2.starchart2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * starchart2 三件（Projection / Link / ChartStats）纯 JVM 单测。
 *
 * 断言回源生产件 KDoc 口径：赤经赤纬正交投影到单位圆；赤纬越界钳制标 clamped；
 * 极点除零保护返圆心标 pole；非有限入参判 invalid；成员不足 2 标 degenerate；
 * 共星跨星官留痕；画像计数与平均成员数对账。每条用例标注「改坏哪条规则会让它红」。
 */
class Starchart2Test {

    /** 正常：赤道零点投影到单位圆 (1, 0)，无任何标记。 */
    @Test
    fun normalEquatorZeroProjectsToUnitEdge() {
        val p = Projection.project(0.0, 0.0)
        assertFalse(p.invalid)
        assertFalse(p.clamped)
        assertFalse(p.pole)
        assertEquals(1.0, p.x, 1e-12)
        assertEquals(0.0, p.y, 1e-12)
    }

    /** 正常：赤经 90°、赤纬 30°，x 落 0，y = cos30°。 */
    @Test
    fun normalArbitraryCoordinates() {
        val p = Projection.project(90.0, 30.0)
        assertFalse(p.invalid)
        assertEquals(0.0, p.x, 1e-12)
        assertEquals(Math.sqrt(3.0) / 2.0, p.y, 1e-12)
    }

    /** 边界：负赤经绕到 0–360，与 270° 同点位，不越界标记。 */
    @Test
    fun negativeRaWrapsAroundCircle() {
        val p = Projection.project(-90.0, 0.0)
        assertEquals(0.0, p.x, 1e-12)
        assertEquals(-1.0, p.y, 1e-12)
    }

    /** 边界：天北极返圆心，标 pole。 */
    @Test
    fun northPoleReturnsCenter() {
        val p = Projection.project(180.0, 90.0)
        assertTrue(p.pole)
        assertEquals(0.0, p.x, 1e-12)
        assertEquals(0.0, p.y, 1e-12)
    }

    /** 边界：天南极返圆心，标 pole。 */
    @Test
    fun southPoleReturnsCenter() {
        val p = Projection.project(45.0, -90.0)
        assertTrue(p.pole)
        assertEquals(0.0, p.x, 1e-12)
        assertEquals(0.0, p.y, 1e-12)
    }

    /** 边界：赤纬 95° 钳到北极，同时标 clamped 与 pole。 */
    @Test
    fun overDecClampedAndPole() {
        val p = Projection.project(0.0, 95.0)
        assertTrue(p.clamped)
        assertTrue(p.pole)
        assertEquals(0.0, p.x, 1e-12)
    }

    /** 非法：赤纬 NaN 判 invalid，点位归零。 */
    @Test
    fun nanDecIsInvalid() {
        val p = Projection.project(10.0, Double.NaN)
        assertTrue(p.invalid)
        assertEquals(0.0, p.x, 1e-12)
        assertEquals(0.0, p.y, 1e-12)
    }

    /** 非法：赤经无穷大判 invalid。 */
    @Test
    fun infiniteRaIsInvalid() {
        val p = Projection.project(Double.POSITIVE_INFINITY, 20.0)
        assertTrue(p.invalid)
        assertFalse(p.clamped)
    }

    /** 正常：两颗成员星的星官出折线，不标 degenerate。 */
    @Test
    fun twoMembersBuildPolyline() {
        val line = Link.build(Asterism("角宿", listOf("角一", "角二")))
        assertFalse(line.degenerate)
        assertEquals("角宿", line.asterism)
        assertEquals(2, line.starIds.size)
    }

    /** 边界：单星成员标 degenerate，不连折线。 */
    @Test
    fun singleMemberDegenerate() {
        val line = Link.build(Asterism("一个", listOf("独星")))
        assertTrue(line.degenerate)
    }

    /** 边界：空成员表标 degenerate。 */
    @Test
    fun emptyMembersDegenerate() {
        val line = Link.build(Asterism("空官", emptyList()))
        assertTrue(line.degenerate)
    }

    /** 正常：同一颗星被两个星官引用，sharedStars 留痕并列双方星官。 */
    @Test
    fun sharedStarRecordedAcrossGroups() {
        val groups = listOf(
            Asterism("角宿", listOf("角一", "角二")),
            Asterism("天市左垣", listOf("角二", "左垣一")),
        )
        val shared = Link.sharedStars(groups)
        assertEquals(1, shared.size)
        assertEquals("角二", shared[0].starId)
        assertEquals(listOf("角宿", "天市左垣"), shared[0].groups)
    }

    /** 正常：只被单一星官引用的星不进 shared 清单。 */
    @Test
    fun privateStarNotShared() {
        val groups = listOf(
            Asterism("亢宿", listOf("亢一", "亢二")),
            Asterism("氐宿", listOf("氐一")),
        )
        assertTrue(Link.sharedStars(groups).isEmpty())
    }

    /** 对账：投影、星官、共星事件分别入账，平均成员数按星官摊。 */
    @Test
    fun statsRecordProjectionAsterismAndShared() {
        val recorder = ChartStatsRecorder()
        recorder.recordProjection(clamped = false, invalid = false)
        recorder.recordProjection(clamped = true, invalid = false)
        recorder.recordAsterism(memberCount = 3, degenerate = false)
        recorder.recordAsterism(memberCount = 1, degenerate = true)
        recorder.recordShared()
        val s = recorder.snapshot()
        assertEquals(2L, s.projectionCount)
        assertEquals(2L, s.asterismCount)
        assertEquals(1L, s.degenerateCount)
        assertEquals(1L, s.sharedCount)
        assertEquals(1L, s.clampedCount)
        assertEquals(0L, s.invalidCount)
        assertEquals(2.0, s.avgMembers, 1e-12)
    }

    /** 对账：空基线六项归零、均值 0；invalid 投影只计 invalid 不计 clamped。 */
    @Test
    fun emptyBaselineAndInvalidProjectionCounting() {
        val recorder = ChartStatsRecorder()
        recorder.recordProjection(clamped = false, invalid = true)
        val s = recorder.snapshot()
        assertEquals(1L, s.invalidCount)
        assertEquals(0L, s.clampedCount)
        assertEquals(0.0, s.avgMembers, 1e-12)
        assertEquals(0L, ChartStats.Empty.asterismCount)
    }
}
