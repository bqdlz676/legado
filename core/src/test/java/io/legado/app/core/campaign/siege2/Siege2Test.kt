package io.legado.app.core.campaign.siege2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * siege2 三件（Wall / SiegeLadder / SiegeStats）纯 JVM 单测。
 *
 * 每条用例标注「正常 / 边界 / 非法」：正常走主路径，边界兜退化输入，
 * 非法校验脏参数不抛异常且退回默认口径。断言回源生产件 KDoc。
 */
class Siege2Test {

    /** 正常：总长 10 分 5 段，每段 2。 */
    @Test
    fun wallEqualSegments() {
        val w = Wall.split(10.0, 5)
        assertFalse(w.invalid)
        assertEquals(5, w.segmentCount)
        assertEquals(5, w.parts.size)
        assertTrue(w.parts.all { it == 2.0 })
    }

    /** 正常：墙高 3、仰角 30°，梯长 = 3 / sin30° = 6。 */
    @Test
    fun ladderThirtyDegrees() {
        val l = SiegeLadder.length(3.0, 30.0)
        assertFalse(l.invalid)
        assertEquals(6.0, l.length, 1.0e-12)
    }

    /** 正常：城墙与梯长一并上报，平均段长可对账。 */
    @Test
    fun statsRecordWallAndLadder() {
        val rec = SiegeStatsRecorder()
        rec.recordWall(Wall.split(10.0, 5))
        rec.recordLadder(SiegeLadder.length(3.0, 30.0))
        val s = rec.snapshot()
        assertEquals(5, s.segmentCount)
        assertEquals(1, s.ladderCount)
        assertEquals(2.0, s.avgPartLength, 1.0e-12)
    }

    /** 非法：段数 0 判 invalid，回退单段整墙。 */
    @Test
    fun wallZeroSegmentsInvalidFallback() {
        val w = Wall.split(10.0, 0)
        assertTrue(w.invalid)
        assertEquals(1, w.segmentCount)
        assertEquals(10.0, w.parts[0], 1.0e-12)
    }

    /** 非法：段数为负同样判 invalid，不除零。 */
    @Test
    fun wallNegativeSegmentsInvalid() {
        val w = Wall.split(10.0, -3)
        assertTrue(w.invalid)
        assertEquals(1, w.segmentCount)
    }

    /** 非法：仰角 0° 判 invalid，梯长回退墙高。 */
    @Test
    fun ladderAngleZeroInvalid() {
        val l = SiegeLadder.length(4.0, 0.0)
        assertTrue(l.invalid)
        assertEquals(4.0, l.length, 1.0e-12)
    }

    /** 非法：仰角 90° 判 invalid，梯长回退墙高。 */
    @Test
    fun ladderAngleNinetyInvalid() {
        val l = SiegeLadder.length(4.0, 90.0)
        assertTrue(l.invalid)
        assertEquals(4.0, l.length, 1.0e-12)
    }

    /** 边界：统计空基线四项归零。 */
    @Test
    fun statsEmptyBaseline() {
        val s = SiegeStats.Empty
        assertEquals(0, s.segmentCount)
        assertEquals(0, s.ladderCount)
        assertEquals(0, s.invalidCount)
        assertEquals(0.0, s.avgPartLength, 1.0e-12)
    }

    /** 非法：总长为负按 0 计，段长全 0。 */
    @Test
    fun wallNegativeLengthZero() {
        val w = Wall.split(-8.0, 4)
        assertTrue(w.parts.all { it == 0.0 })
    }

    /** 非法：墙高为负按 0 计，梯长 0。 */
    @Test
    fun ladderNegativeHeightZero() {
        val l = SiegeLadder.length(-3.0, 45.0)
        assertEquals(0.0, l.length, 1.0e-12)
        assertFalse(l.invalid)
    }

    /** 边界：段数 1 即整墙一段。 */
    @Test
    fun wallSingleSegment() {
        val w = Wall.split(7.0, 1)
        assertEquals(1, w.segmentCount)
        assertEquals(7.0, w.parts[0], 1.0e-12)
    }

    /** 正常：仰角 45°，墙高 1，梯长 = √2。 */
    @Test
    fun ladderFortyFiveDegrees() {
        val l = SiegeLadder.length(1.0, 45.0)
        assertEquals(1.4142135623730951, l.length, 1.0e-12)
    }

    /** 边界：城墙非法与梯长非法都累计进 invalid 计数。 */
    @Test
    fun statsInvalidCountAccumulates() {
        val rec = SiegeStatsRecorder()
        rec.recordWall(Wall.split(10.0, 0))
        rec.recordLadder(SiegeLadder.length(4.0, 0.0))
        val s = rec.snapshot()
        assertEquals(2, s.invalidCount)
        assertEquals(1, s.ladderCount)
    }
}
