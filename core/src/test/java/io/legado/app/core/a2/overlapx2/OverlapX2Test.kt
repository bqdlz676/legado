package io.legado.app.core.a2.overlapx2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * overlapx2 三件（OverlapXKernel2 / Model / OverlapX2Stats2）纯 JVM 单测。
 *
 * 断言回源生产件 KDoc 口径：相离 / 相邻 / 真相交 / 包含 / 被包含 / 相等 / 非法七类关系；
 * 重叠长度 = max(0, min(ea,eb) - max(sa,sb))；相交相邻包含相等连边成簇；反向区间标注非法。
 */
class OverlapX2Test {

    /** 相离：[0,1) 与 [2,3) 无重叠、端点不相接。 */
    @Test
    fun relationDisjoint() {
        val rel = OverlapXKernel2.relation(OverlapX2Interval2(0, 1), OverlapX2Interval2(2, 3))
        assertEquals(OverlapX2Relation2.DISJOINT, rel)
        assertEquals(0, OverlapXKernel2.overlapLen(OverlapX2Interval2(0, 1), OverlapX2Interval2(2, 3)))
    }

    /** 相邻：[0,2) 与 [2,4) 端点相接，重叠长度 0。 */
    @Test
    fun relationAdjacent() {
        val rel = OverlapXKernel2.relation(OverlapX2Interval2(0, 2), OverlapX2Interval2(2, 4))
        assertEquals(OverlapX2Relation2.ADJACENT, rel)
        assertEquals(0, OverlapXKernel2.overlapLen(OverlapX2Interval2(0, 2), OverlapX2Interval2(2, 4)))
    }

    /** 真相交：[0,3) 与 [2,5) 重叠段 [2,3)，长度 1。 */
    @Test
    fun relationOverlap() {
        val rel = OverlapXKernel2.relation(OverlapX2Interval2(0, 3), OverlapX2Interval2(2, 5))
        assertEquals(OverlapX2Relation2.OVERLAP, rel)
        assertEquals(1, OverlapXKernel2.overlapLen(OverlapX2Interval2(0, 3), OverlapX2Interval2(2, 5)))
    }

    /** 包含：外层 [0,10) 包含内层 [3,5)，重叠长度 2。 */
    @Test
    fun relationContains() {
        val rel = OverlapXKernel2.relation(OverlapX2Interval2(0, 10), OverlapX2Interval2(3, 5))
        assertEquals(OverlapX2Relation2.CONTAINS, rel)
        assertEquals(2, OverlapXKernel2.overlapLen(OverlapX2Interval2(0, 10), OverlapX2Interval2(3, 5)))
    }

    /** 被包含：内层 [3,5) 落于外层 [0,10) 内。 */
    @Test
    fun relationContained() {
        val rel = OverlapXKernel2.relation(OverlapX2Interval2(3, 5), OverlapX2Interval2(0, 10))
        assertEquals(OverlapX2Relation2.CONTAINED, rel)
    }

    /** 相等：两端点完全相同，重叠长度等于区间长度 4。 */
    @Test
    fun relationEqual() {
        val rel = OverlapXKernel2.relation(OverlapX2Interval2(0, 4), OverlapX2Interval2(0, 4))
        assertEquals(OverlapX2Relation2.EQUAL, rel)
        assertEquals(4, OverlapXKernel2.overlapLen(OverlapX2Interval2(0, 4), OverlapX2Interval2(0, 4)))
    }

    /** 非法：任一端点反向，关系判 INVALID，重叠长度 0。 */
    @Test
    fun relationInvalidReversed() {
        val rel = OverlapXKernel2.relation(OverlapX2Interval2(5, 2), OverlapX2Interval2(0, 4))
        assertEquals(OverlapX2Relation2.INVALID, rel)
        assertEquals(0, OverlapXKernel2.overlapLen(OverlapX2Interval2(5, 2), OverlapX2Interval2(0, 4)))
    }

    /** 重叠长度精确：[1,6) 与 [3,8) 交 [3,6)，长度 3。 */
    @Test
    fun overlapLenExact() {
        assertEquals(
            3,
            OverlapXKernel2.overlapLen(OverlapX2Interval2(1, 6), OverlapX2Interval2(3, 8)),
        )
    }

    /** 相邻重叠长度为 0：[0,2) 与 [2,4)。 */
    @Test
    fun overlapLenZeroAdjacent() {
        assertEquals(0, OverlapXKernel2.overlapLen(OverlapX2Interval2(0, 2), OverlapX2Interval2(2, 4)))
    }

    /** 相离重叠长度为 0：[0,1) 与 [3,4)。 */
    @Test
    fun overlapLenZeroDisjoint() {
        assertEquals(0, OverlapXKernel2.overlapLen(OverlapX2Interval2(0, 1), OverlapX2Interval2(3, 4)))
    }

    /** 单簇：三段依次相交，全部并入下标 [0,1,2] 一簇。 */
    @Test
    fun clusterSingleConnected() {
        val clusters = OverlapXKernel2.cluster(
            listOf(
                OverlapX2Interval2(0, 3),
                OverlapX2Interval2(2, 5),
                OverlapX2Interval2(4, 6),
            ),
        )
        assertEquals(listOf(OverlapX2Cluster2(listOf(0, 1, 2))), clusters)
    }

    /** 两簇：左右各两段相离，划分出 [0,1] 与 [2,3] 两簇。 */
    @Test
    fun clusterTwoSeparateGroups() {
        val clusters = OverlapXKernel2.cluster(
            listOf(
                OverlapX2Interval2(0, 1),
                OverlapX2Interval2(2, 3),
                OverlapX2Interval2(5, 6),
                OverlapX2Interval2(7, 8),
            ),
        )
        assertEquals(
            listOf(OverlapX2Cluster2(listOf(0, 1)), OverlapX2Cluster2(listOf(2, 3))),
            clusters,
        )
    }

    /** 相邻连通：端点相接的两段并入同一簇 [0,1]。 */
    @Test
    fun clusterAdjacentConnected() {
        val clusters = OverlapXKernel2.cluster(
            listOf(OverlapX2Interval2(0, 2), OverlapX2Interval2(2, 4)),
        )
        assertEquals(listOf(OverlapX2Cluster2(listOf(0, 1))), clusters)
    }

    /** 非法标注：反向区间留存于 invalid，analyze 标 INVALID。 */
    @Test
    fun analyzeInvalidAnnotated() {
        val result = OverlapXKernel2.analyze(listOf(OverlapX2Interval2(5, 2)))
        assertEquals(listOf(OverlapX2Interval2(5, 2)), result.invalid)
        assertEquals(OverlapX2Probe2.INVALID, result.mark)
        assertTrue(result.clusters.isEmpty())
    }

    /** 统计：四条回执分桶 PLAIN / ASSUMED / CLAMPED / INVALID，计数逐项对账；Empty 全零；可复现。 */
    @Test
    fun recorderSnapshotCountersAndEmptyBaseline() {
        val recorder = OverlapX2Stats2Recorder()
        val plain = OverlapXKernel2.analyze(
            listOf(OverlapX2Interval2(0, 1), OverlapX2Interval2(2, 3)),
        )
        val assumed = OverlapXKernel2.analyze(
            listOf(OverlapX2Interval2(0, 2), OverlapX2Interval2(2, 4)),
        )
        val clamped = OverlapXKernel2.analyze(
            listOf(OverlapX2Interval2(1, 1), OverlapX2Interval2(0, 2)),
        )
        val invalid = OverlapXKernel2.analyze(listOf(OverlapX2Interval2(5, 2)))
        recorder.recordResult(plain, 2)
        recorder.recordResult(assumed, 2)
        recorder.recordResult(clamped, 2)
        recorder.recordResult(invalid, 1)

        val snap = recorder.snapshot()
        assertEquals(4, snap.rounds)
        assertEquals(7, snap.intervalCount)
        assertEquals(3, snap.pairCount)
        assertEquals(4, snap.clusterCount)
        assertEquals(1, snap.invalidCount)
        assertEquals(1, snap.zeroCount)
        assertEquals(1, snap.adjacentCount)
        assertEquals(0, snap.assumedBucket)
        assertEquals(1, snap.clampedBucket)
        assertEquals(1, snap.invalidBucket)
        assertEquals(0, OverlapX2Stats2.Empty.pairCount)
        assertEquals(0, OverlapX2Stats2.Empty.invalidBucket)

        val first = OverlapXKernel2.analyze(
            listOf(OverlapX2Interval2(0, 3), OverlapX2Interval2(2, 5)),
        )
        val second = OverlapXKernel2.analyze(
            listOf(OverlapX2Interval2(0, 3), OverlapX2Interval2(2, 5)),
        )
        assertEquals(first.pairs, second.pairs)
        assertEquals(first.clusters, second.clusters)
    }
}
