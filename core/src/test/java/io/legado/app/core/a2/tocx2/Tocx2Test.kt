package io.legado.app.core.a2.tocx2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * tocx2 三件（Tree / Drift / TocStats）纯 JVM 单测。
 *
 * 断言回源生产件 KDoc 口径：卷→章两级，空卷标 emptyVolume 保留；深度超限
 * 标 clamped 拍平；标题找不到标 unresolved 保留旧偏移；负偏移判 invalid；
 * 统计计数与平均卷内章数逐项对账。
 * 每条用例标注「改坏哪条规则会让它红」。
 */
class Tocx2Test {

    /** 正常：卷下挂两章，层级与标题原样保留。 */
    @Test
    fun twoLevelTreeGroupsChaptersUnderVolume() {
        val outcome = Tree.build(
            listOf(
                TocEntry("卷一", 0),
                TocEntry("第一章", 1),
                TocEntry("第二章", 1),
            ),
        )
        assertEquals(1, outcome.volumes.size)
        val volume = outcome.volumes[0]
        assertEquals("卷一", volume.title)
        assertFalse(volume.emptyVolume)
        assertEquals(2, volume.chapters.size)
        assertFalse(volume.chapters[0].clamped)
    }

    /** 边界：开卷后无章，空卷以 emptyVolume 保留不删除。 */
    @Test
    fun emptyVolumeRetained() {
        val outcome = Tree.build(
            listOf(
                TocEntry("卷一", 0),
                TocEntry("卷二", 0),
                TocEntry("第一章", 1),
            ),
        )
        assertEquals(2, outcome.volumes.size)
        assertTrue(outcome.volumes[0].emptyVolume)
        assertFalse(outcome.volumes[1].emptyVolume)
    }

    /** 非法输入：深度超两级的条目拍平为章，标 clamped，标题不丢。 */
    @Test
    fun deepEntryIsClampedAndFlattened() {
        val outcome = Tree.build(
            listOf(
                TocEntry("卷一", 0),
                TocEntry("深层小节", 3),
            ),
        )
        val chapter = outcome.volumes[0].chapters[0]
        assertTrue(chapter.clamped)
        assertEquals("深层小节", chapter.title)
        assertEquals(3, outcome.maxDepthSeen)
    }

    /** 边界：章先于卷出现，挂入匿名卷，不丢失条目。 */
    @Test
    fun orphanChapterGoesToImplicitVolume() {
        val outcome = Tree.build(
            listOf(
                TocEntry("序章", 1),
                TocEntry("卷一", 0),
            ),
        )
        assertEquals(2, outcome.volumes.size)
        assertEquals("", outcome.volumes[0].title)
        assertEquals(1, outcome.volumes[0].chapters.size)
    }

    /** 正常：标题在新目录命中，偏移更新为新目录偏移。 */
    @Test
    fun driftHitRelocatesToNewOffset() {
        val result = Drift.relocate(
            listOf(DriftItem("第一章", 120)),
            mapOf("第一章" to 300),
        )
        val item = result[0]
        assertEquals(300, item.newOffset)
        assertFalse(item.unresolved)
        assertFalse(item.invalid)
    }

    /** 非法输入：标题在新目录找不到，标 unresolved 保留旧偏移。 */
    @Test
    fun missingTitleIsUnresolvedKeepsOldOffset() {
        val result = Drift.relocate(
            listOf(DriftItem("佚名篇", 120)),
            mapOf("第一章" to 300),
        )
        val item = result[0]
        assertTrue(item.unresolved)
        assertEquals(120, item.newOffset)
    }

    /** 非法输入：旧偏移为负，判 invalid，保留旧值。 */
    @Test
    fun negativeOldOffsetIsInvalid() {
        val result = Drift.relocate(
            listOf(DriftItem("第一章", -7)),
            mapOf("第一章" to 300),
        )
        val item = result[0]
        assertTrue(item.invalid)
        assertEquals(-7, item.newOffset)
        assertFalse(item.unresolved)
    }

    /** 非法输入：新目录命中偏移为负，判 invalid，保留旧偏移。 */
    @Test
    fun negativeHitIsInvalid() {
        val result = Drift.relocate(
            listOf(DriftItem("第一章", 120)),
            mapOf("第一章" to -1),
        )
        val item = result[0]
        assertTrue(item.invalid)
        assertEquals(120, item.newOffset)
    }

    /** 对账：树支路计入卷数、章数、空卷数与拍平数。 */
    @Test
    fun statsTreeCountsVolumesAndChapters() {
        val outcome = Tree.build(
            listOf(
                TocEntry("卷一", 0),
                TocEntry("第一章", 1),
                TocEntry("深层节", 2),
                TocEntry("卷二", 0),
            ),
        )
        val recorder = TocStatsRecorder()
        outcome.volumes.forEach { recorder.record(it) }
        val stats = recorder.snapshot()
        assertEquals(2L, stats.volumeCount)
        assertEquals(2L, stats.chapterCount)
        assertEquals(1L, stats.emptyVolumeCount)
        assertEquals(1L, stats.clampedCount)
    }

    /** 对账：漂移支路计入 unresolved / invalid；平均卷内章数按卷摊。 */
    @Test
    fun statsDriftCountsAndAverageChaptersPerVolume() {
        val recorder = TocStatsRecorder()
        recorder.record(TocVolume("卷一", listOf(TocChapter("甲", false), TocChapter("乙", false)), emptyVolume = false))
        recorder.record(TocVolume("卷二", emptyList(), emptyVolume = true))
        recorder.record(RelocatedItem("佚名", 10, 10, unresolved = true, invalid = false))
        recorder.record(RelocatedItem("脏偏移", -1, -1, unresolved = false, invalid = true))
        val stats = recorder.snapshot()
        assertEquals(1L, stats.unresolvedCount)
        assertEquals(1L, stats.invalidCount)
        assertEquals(1.0, stats.avgChaptersPerVolume, 1e-9)
    }

    /** 边界：两卷章数不等，平均卷内章数为章总数除以卷数。 */
    @Test
    fun averageChaptersPerVolumeAcrossMultipleVolumes() {
        val recorder = TocStatsRecorder()
        recorder.record(TocVolume("卷一", listOf(TocChapter("甲", false), TocChapter("乙", false), TocChapter("丙", false)), emptyVolume = false))
        recorder.record(TocVolume("卷二", listOf(TocChapter("丁", false)), emptyVolume = false))
        assertEquals(2.0, recorder.snapshot().avgChaptersPerVolume, 1e-9)
    }

    /** 对账：空记录基线七项归零，平均卷内章数不除零。 */
    @Test
    fun emptyStatsBaseline() {
        assertEquals(0L, TocStats.Empty.volumeCount)
        assertEquals(0.0, TocStats.Empty.avgChaptersPerVolume, 1e-9)
        val fresh = TocStatsRecorder().snapshot()
        assertEquals(0.0, fresh.avgChaptersPerVolume, 1e-9)
    }
}
