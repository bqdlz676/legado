package io.legado.app.core.a2.bbox2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * bbox2 三件（BBox2 / BBox2Clip2 / BBox2Stats2）纯 JVM 单测。
 *
 * 断言回源生产件 KDoc 口径：点集包围盒；盒交并；包含判定；贴边 / 在内 / 在外
 * 三态命中；退化盒按空盒收口；点集裁剪保序；统计分桶对账。
 */
class BBox2Test {

    private val box = BBox2(0, 0, 4, 4)

    /** 正常：点集包围盒取各轴极值，宽高按闭区间格点数计。 */
    @Test
    fun ofPointsBounds() {
        val points = listOf(
            BBox2Point2(1, 2),
            BBox2Point2(4, 0),
            BBox2Point2(2, 3),
        )
        val bounds = BBox2.ofPoints(points)
        assertEquals(BBox2(1, 0, 4, 3), bounds)
        assertEquals(4, bounds!!.width)
        assertEquals(4, bounds.height)
    }

    /** 正常：盒内点包含判定为真，探针标 ASSUMED。 */
    @Test
    fun containsInside() {
        assertTrue(box.contains(2, 2))
        val outcome = BBox2Clip2.probe(box, 2, 2)
        assertEquals(BBox2Probe2.ASSUMED, outcome.probe)
        assertEquals(BBox2Point2(2, 2), outcome.point)
    }

    /** 正常：两盒重叠部分求交，交盒取各轴较大左界 / 较小右界。 */
    @Test
    fun intersectOverlap() {
        val other = BBox2(2, 2, 6, 6)
        assertEquals(BBox2(2, 2, 4, 4), box.intersect(other))
    }

    /** 正常：两盒求并取各轴较小左界 / 较大右界。 */
    @Test
    fun unionTwoBoxes() {
        val other = BBox2(3, 3, 5, 5)
        assertEquals(BBox2(0, 0, 5, 5), box.union(other))
    }

    /** 正常：内盒被外盒完全包含判真。 */
    @Test
    fun containsBoxTrue() {
        val inner = BBox2(1, 1, 3, 3)
        assertTrue(box.containsBox(inner))
        assertFalse(box.containsBox(BBox2(2, 2, 5, 5)))
    }

    /** 边界：落在边界线上的点探针标 CLAMPED，四角贴边同样收口。 */
    @Test
    fun borderPointProbeClamped() {
        assertEquals(BBox2Probe2.CLAMPED, BBox2Clip2.probe(box, 0, 2).probe)
        assertEquals(BBox2Probe2.CLAMPED, BBox2Clip2.probe(box, 4, 4).probe)
    }

    /** 边界：点集裁剪只留盒内点，保持原序。 */
    @Test
    fun clipPointsKeepsInside() {
        val points = listOf(
            BBox2Point2(1, 1),
            BBox2Point2(5, 5),
            BBox2Point2(0, 2),
            BBox2Point2(-1, 0),
            BBox2Point2(3, 3),
        )
        assertEquals(
            listOf(BBox2Point2(1, 1), BBox2Point2(0, 2), BBox2Point2(3, 3)),
            BBox2Clip2.clipPoints(box, points),
        )
    }

    /** 边界：退化盒宽高记 0，不包含任何点。 */
    @Test
    fun degenerateBoxDimensionsZero() {
        val bad = BBox2(3, 0, 1, 2)
        assertTrue(bad.isDegenerate)
        assertEquals(0, bad.width)
        assertEquals(0, bad.height)
        assertFalse(bad.contains(1, 1))
    }

    /** 边界：单点集包围盒为 1×1 盒，只含该点。 */
    @Test
    fun singlePointBox() {
        val bounds = BBox2.ofPoints(listOf(BBox2Point2(5, 5)))
        assertEquals(1, bounds!!.width)
        assertEquals(1, bounds.height)
        assertTrue(bounds.contains(5, 5))
    }

    /** 边界：边相切的两盒交于共享边列，交盒为 1 像素宽。 */
    @Test
    fun touchingEdgesIntersect() {
        // 依主件 KDoc 闭区间口径：other 贴 box 右界 x=4，交盒取共享列 x=4、纵向 [0,4]。
        val other = BBox2(4, 0, 6, 4)
        val hit = box.intersect(other)
        assertEquals(BBox2(4, 0, 4, 4), hit)
        assertEquals(1, hit!!.width)
    }

    /** 非法：空点集无法定界，返 null。 */
    @Test
    fun emptyPointsNull() {
        assertNull(BBox2.ofPoints(emptyList()))
    }

    /** 非法：两盒无交返 null，不产出颠倒的退化交盒。 */
    @Test
    fun disjointIntersectionNull() {
        // 依主件闭区间口径：other 整体位于 box 右下方（min 5 > max 4），两轴均无重叠。
        val other = BBox2(5, 5, 7, 7)
        assertNull(box.intersect(other))
    }

    /** 非法：盒外点探针标 INVALID，落点为 null。 */
    @Test
    fun outsideProbeInvalid() {
        val outcome = BBox2Clip2.probe(box, 5, 5)
        assertEquals(BBox2Probe2.INVALID, outcome.probe)
        assertNull(outcome.point)
    }

    /** 非法：退化盒上探针与点集裁剪都收口为空 / INVALID，不抛异常。 */
    @Test
    fun degenerateBoxProbeInvalid() {
        val bad = BBox2(3, 0, 1, 2)
        assertEquals(BBox2Probe2.INVALID, BBox2Clip2.probe(bad, 1, 1).probe)
        assertTrue(BBox2Clip2.clipPoints(bad, listOf(BBox2Point2(1, 1))).isEmpty())
    }

    /** 正常：累加器对账盒轮次、退化计数、交并调用与三态分桶；Empty 基线全零。 */
    @Test
    fun recorderSnapshotCountersAndEmptyBaseline() {
        val recorder = BBox2Stats2Recorder()
        recorder.recordBox(box)
        recorder.recordBox(BBox2(3, 0, 1, 2))
        recorder.recordProbe(BBox2Clip2.probe(box, 2, 2))
        recorder.recordProbe(BBox2Clip2.probe(box, 0, 2))
        recorder.recordProbe(BBox2Clip2.probe(box, 5, 5))
        recorder.recordPoints(3)
        recorder.recordIntersection()
        recorder.recordUnion()
        val stats = recorder.snapshot()
        assertEquals(2, stats.boxRounds)
        assertEquals(1, stats.degenerateCount)
        assertEquals(3, stats.pointCount)
        assertEquals(1, stats.intersectionCalls)
        assertEquals(1, stats.unionCalls)
        assertEquals(1, stats.assumedCount)
        assertEquals(1, stats.clampedCount)
        assertEquals(1, stats.invalidCount)
        assertEquals(0, BBox2Stats2.Empty.boxRounds)
        assertEquals(0, BBox2Stats2.Empty.degenerateCount)
    }
}
