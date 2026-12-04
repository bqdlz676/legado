package io.legado.app.core.a2.contour2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * contour2 三件（Level / Trace / ContourStats）纯 JVM 单测。
 *
 * 断言回源生产件 KDoc 口径：等高距 ≤0 判 invalid 取默认 1；跨越多层标 multiCross
 * 并记层数；4 邻域拼接同层线段，断点标 open 保留开放折线，闭合环标 closed；
 * 统计层数、closed/open 条数、总长度与平均段长。每条用例标注改坏哪条规则会红。
 */
class Contour2Test {

    /** 正常：按等高距向下取整归层。 */
    @Test
    fun layerOfNormalFloorDivision() {
        val a = Level.layerOf(3.7, 2.0)
        assertFalse(a.invalid)
        assertEquals(1, a.layer)
        assertFalse(a.multiCross)
    }

    /** 非法：等高距为 0 判 invalid，回默认距 1 计层。 */
    @Test
    fun zeroIntervalIsInvalidFallsBackToOne() {
        val a = Level.layerOf(3.0, 0.0)
        assertTrue(a.invalid)
        assertEquals(3, a.layer)
    }

    /** 非法：负等高距同样判 invalid，不拿负间距反向分层。 */
    @Test
    fun negativeIntervalIsInvalid() {
        val a = Level.cross(0.0, 5.0, -2.0)
        assertTrue(a.invalid)
        assertEquals(5, a.crossedLayers)
    }

    /** 非法：高程非有限值返 Empty 兜底，层号归 0。 */
    @Test
    fun nonFiniteHeightIsInvalid() {
        val a = Level.layerOf(Double.NaN, 2.0)
        assertTrue(a.invalid)
        assertEquals(0, a.layer)
    }

    /** 边界：同一层内往返不越等高线，crossedLayers 为 0、不标 multiCross。 */
    @Test
    fun withinSameLayerCrossesZero() {
        val a = Level.cross(1.0, 1.9, 2.0)
        assertFalse(a.multiCross)
        assertEquals(0, a.crossedLayers)
    }

    /** 正常：越过一条等高线记 1 层，不到多跨阈值不标 multiCross。 */
    @Test
    fun crossOneBoundaryNotMulti() {
        val a = Level.cross(1.0, 3.0, 2.0)
        assertEquals(1, a.crossedLayers)
        assertFalse(a.multiCross)
    }

    /** 正常：越过两条及以上等高线标 multiCross，层数如实记录。 */
    @Test
    fun crossTwoBoundariesMarksMultiCross() {
        val a = Level.cross(0.0, 5.0, 2.0)
        assertEquals(2, a.crossedLayers)
        assertTrue(a.multiCross)
    }

    /** 边界：负高程按向下取整归层，截断除法会把负半层错划到上一层。 */
    @Test
    fun negativeHeightFloorsDown() {
        val a = Level.layerOf(-1.0, 2.0)
        assertEquals(-1, a.layer)
    }

    /** 边界：空网格返空表，不抛越界。 */
    @Test
    fun emptyGridTracesEmpty() {
        assertTrue(Trace.trace(emptyList()).isEmpty())
    }

    /** 正常：孤立单点度 0，作开放折线保留，不丢弃。 */
    @Test
    fun singleCellIsOpenSegment() {
        val segments = Trace.trace(listOf(listOf(1)))
        assertEquals(1, segments.size)
        assertTrue(segments[0].open)
        assertFalse(segments[0].closed)
        assertEquals(1, segments[0].points.size)
    }

    /** 正常：水平同层连成一条开放折线，两个端点度 1。 */
    @Test
    fun horizontalLineIsOpen() {
        val segments = Trace.trace(listOf(listOf(1, 1, 1)))
        assertEquals(1, segments.size)
        assertTrue(segments[0].open)
        assertEquals(3, segments[0].points.size)
    }

    /** 正常：3×3 边框同层四面连通，每点度 ≥2，判闭合环。 */
    @Test
    fun borderRingIsClosed() {
        val grid = listOf(
            listOf(1, 1, 1),
            listOf(1, 0, 1),
            listOf(1, 1, 1),
        )
        val segments = Trace.trace(grid)
        assertEquals(1, segments.size)
        assertTrue(segments[0].closed)
        assertFalse(segments[0].open)
        assertEquals(8, segments[0].points.size)
    }

    /** 正常：同层被隔断成两块，各自成段，不跨空隙拼接。 */
    @Test
    fun separatedComponentsTraceApart() {
        val grid = listOf(
            listOf(1, 0, 1),
        )
        val segments = Trace.trace(grid)
        assertEquals(2, segments.size)
    }

    /** 边界：对角相邻不算 4 邻域，斜向两点分成两段。 */
    @Test
    fun diagonalNeighborsAreNotJoined() {
        val grid = listOf(
            listOf(1, 0),
            listOf(0, 1),
        )
        val segments = Trace.trace(grid)
        assertEquals(2, segments.size)
    }

    /** 对账：闭合环补回首尾一步，开放折线按步数计；层数去重。 */
    @Test
    fun statsCountLevelsLengthAndAverage() {
        val recorder = ContourStatsRecorder()
        val ring = Trace.trace(
            listOf(
                listOf(1, 1, 1),
                listOf(1, 0, 1),
                listOf(1, 1, 1),
            )
        )[0]
        val line = Trace.trace(listOf(listOf(1, 1, 1)))[0]
        recorder.record(ring, level = 1)
        recorder.record(line, level = 1)
        val s = recorder.snapshot()
        assertEquals(1L, s.levelCount)
        assertEquals(1L, s.closedCount)
        assertEquals(1L, s.openCount)
        assertEquals(10.0, s.totalLength, 1e-9)
        assertEquals(5.0, s.avgSegmentLength, 1e-9)
    }

    /** 对账：空基线归零，平均段长无折线返 0 不除零。 */
    @Test
    fun emptyBaselineIsZeroed() {
        val s = ContourStatsRecorder().snapshot()
        assertEquals(ContourStats.Empty, s)
        assertEquals(0.0, s.avgSegmentLength, 1e-9)
    }
}
