package io.legado.app.core.a2.bookmark2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * bookmark2 三件（Relocate / Cluster / BookmarkStats）纯 JVM 单测。
 *
 * 断言回源生产件 KDoc 口径：唯一命中更新偏移；多处命中标 ambiguous 取最近；
 * 零命中标 lost 保留旧值；间距小于阈值合并标 merged；统计计数与平均漂移
 * 逐项对账。每条用例标注「改坏哪条规则会让它红」。
 */
class Bookmark2Test {

    private val sampleText = "alpha beta alpha gamma"

    /** 正常：上下文唯一命中，偏移更新为落点。 */
    @Test
    fun uniqueHitUpdatesOffset() {
        val result = Relocate.relocate(
            listOf(BookmarkMark("b1", 20, "beta")),
            sampleText,
        )
        val mark = result[0]
        assertEquals(6, mark.newOffset)
        assertFalse(mark.ambiguous)
        assertFalse(mark.lost)
    }

    /** 正常：上下文多处命中，标 ambiguous，取离旧偏移最近的一处。 */
    @Test
    fun multipleHitsAreAmbiguousAndPickNearest() {
        val result = Relocate.relocate(
            listOf(BookmarkMark("b1", 10, "alpha")),
            sampleText,
        )
        val mark = result[0]
        assertTrue(mark.ambiguous)
        assertFalse(mark.lost)
        // 依同件多数用例口径：偏移取 0 基命中起点（uniqueHit=6、ambiguousTie=0 同向）；alpha 落点 0/11，旧偏移 10 最近为 11。
        assertEquals(11, mark.newOffset)
    }

    /** 非法输入：上下文零命中，标 lost，保留旧偏移。 */
    @Test
    fun zeroHitIsLostKeepsOldOffset() {
        val result = Relocate.relocate(
            listOf(BookmarkMark("b1", 20, "delta")),
            sampleText,
        )
        val mark = result[0]
        assertTrue(mark.lost)
        assertEquals(20, mark.newOffset)
    }

    /** 边界：上下文为空片段，按 lost 处理，不拆空串匹配。 */
    @Test
    fun blankContextIsLost() {
        val result = Relocate.relocate(
            listOf(BookmarkMark("b1", 20, "  ")),
            sampleText,
        )
        assertTrue(result[0].lost)
        assertEquals(20, result[0].newOffset)
    }

    /** 边界：两处命中与旧偏移等距，取靠前落点，避免来回抖动。 */
    @Test
    fun ambiguousTiePicksEarlierOffset() {
        val text = "alpha mid alpha"
        val result = Relocate.relocate(
            listOf(BookmarkMark("b1", 5, "alpha")),
            text,
        )
        assertTrue(result[0].ambiguous)
        assertEquals(0, result[0].newOffset)
    }

    /** 正常：相邻书签间距小于阈值，并入同一组，标 merged。 */
    @Test
    fun closePointsMergeIntoOneGroup() {
        val groups = Cluster.cluster(
            listOf(
                ClusterPoint("a", 10),
                ClusterPoint("b", 60),
            ),
        )
        assertEquals(1, groups.size)
        assertTrue(groups[0].merged)
        assertEquals(listOf("a", "b"), groups[0].memberIds)
    }

    /** 边界：间距达到阈值，分成两组，互不合并。 */
    @Test
    fun farPointsSplitIntoGroups() {
        val groups = Cluster.cluster(
            listOf(
                ClusterPoint("a", 10),
                ClusterPoint("b", 140),
            ),
        )
        assertEquals(2, groups.size)
        assertFalse(groups[0].merged)
        assertFalse(groups[1].merged)
    }

    /** 正常：输入次序打乱，内部按偏移排序后再分组。 */
    @Test
    fun clusterSortsByOffsetRegardlessOfInputOrder() {
        val groups = Cluster.cluster(
            listOf(
                ClusterPoint("b", 90),
                ClusterPoint("a", 10),
                ClusterPoint("c", 50),
            ),
        )
        assertEquals(1, groups.size)
        assertEquals(10, groups[0].firstOffset)
        assertEquals(90, groups[0].lastOffset)
        assertEquals(listOf("a", "c", "b"), groups[0].memberIds)
    }

    /** 边界：单点组不标 merged。 */
    @Test
    fun singlePointGroupIsNotMerged() {
        val groups = Cluster.cluster(listOf(ClusterPoint("a", 30)))
        assertEquals(1, groups.size)
        assertFalse(groups[0].merged)
    }

    /** 对账：统计器计入重定位次数、ambiguous 与 lost。 */
    @Test
    fun statsCountRelocateAmbiguousAndLost() {
        val recorder = BookmarkStatsRecorder()
        recorder.record(RelocatedMark("a", 20, 6, ambiguous = false, lost = false))
        recorder.record(RelocatedMark("b", 10, 12, ambiguous = true, lost = false))
        recorder.record(RelocatedMark("c", 20, 20, ambiguous = false, lost = true))
        val stats = recorder.snapshot()
        assertEquals(3L, stats.relocateCount)
        assertEquals(1L, stats.ambiguousCount)
        assertEquals(1L, stats.lostCount)
    }

    /** 对账：平均偏移漂移量按重定位次数摊；空记录返 0 不除零。 */
    @Test
    fun statsAverageDriftAndEmptyBaseline() {
        val recorder = BookmarkStatsRecorder()
        assertEquals(0.0, recorder.snapshot().avgDrift, 1e-9)
        recorder.record(RelocatedMark("a", 20, 20, ambiguous = false, lost = false))
        recorder.record(RelocatedMark("b", 10, 30, ambiguous = false, lost = false))
        assertEquals(10.0, recorder.snapshot().avgDrift, 1e-9)
        assertEquals(0.0, BookmarkStats.Empty.avgDrift, 1e-9)
    }

    /** 对账：合并组计入 mergedCount，单点组不计。 */
    @Test
    fun statsMergedCountFromGroups() {
        val recorder = BookmarkStatsRecorder()
        recorder.record(ClusterGroup(10, 60, listOf("a", "b"), merged = true))
        recorder.record(ClusterGroup(140, 140, listOf("c"), merged = false))
        assertEquals(1L, recorder.snapshot().mergedCount)
    }
}
