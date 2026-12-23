package io.legado.app.core.host.tochit

import io.legado.app.core.host.tochit.HitEvent
import io.legado.app.core.host.tochit.HitMark
import io.legado.app.core.host.tochit.HitStage
import io.legado.app.core.host.tochit.TocHitEntry
import io.legado.app.core.host.tochit.TocHitHost
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 目录点击反查单测：行下标 → 章节号 / 卷序号 / 卷内偏移，越界与非法输入逐条断言。
 */
class TocHitHostTest {

    private fun host() = TocHitHost()

    private fun sample(): List<TocHitEntry> = listOf(
        TocHitEntry("c0", 1, 0, 0),
        TocHitEntry("c1", 2, 0, 1),
        TocHitEntry("c2", 3, 1, 0),
    )

    @Test
    fun `set entries settles ready`() {
        val h = host()
        h.dispatch(HitEvent.SetEntries(sample(), nowMs = 20L))
        assertEquals(HitStage.Ready, h.stage)
        assertEquals(3, h.state.rows.size)
    }

    @Test
    fun `pick first row resolves chapter number and volume offset`() {
        val h = host()
        h.dispatch(HitEvent.SetEntries(sample()))
        h.dispatch(HitEvent.Pick(0))
        assertEquals(0, h.state.hitRowIndex)
        assertEquals("c0", h.state.hit.chapterId)
        assertEquals(1, h.state.hit.chapterNo)
        assertEquals(0, h.state.hit.volumeIndex)
        assertEquals(0, h.state.hit.offsetInVolume)
    }

    @Test
    fun `pick last row resolves second volume offset`() {
        val h = host()
        h.dispatch(HitEvent.SetEntries(sample()))
        h.dispatch(HitEvent.Pick(2))
        assertEquals("c2", h.state.hit.chapterId)
        assertEquals(3, h.state.hit.chapterNo)
        assertEquals(1, h.state.hit.volumeIndex)
        assertEquals(0, h.state.hit.offsetInVolume)
    }

    @Test
    fun `pick negative index invalid keeps prior hit`() {
        val h = host()
        h.dispatch(HitEvent.SetEntries(sample()))
        h.dispatch(HitEvent.Pick(1))
        h.dispatch(HitEvent.Pick(-1))
        assertEquals(HitMark.INVALID, h.lastMark)
        assertEquals(1, h.stats.invalidCount)
        assertEquals("c1", h.state.hit.chapterId)
    }

    @Test
    fun `pick over range invalid`() {
        val h = host()
        h.dispatch(HitEvent.SetEntries(sample()))
        h.dispatch(HitEvent.Pick(9))
        assertEquals(HitMark.INVALID, h.lastMark)
        assertEquals(1, h.stats.invalidCount)
        assertEquals(-1, h.state.hitRowIndex)
    }

    @Test
    fun `pick on empty entries invalid`() {
        val h = host()
        h.dispatch(HitEvent.Pick(0))
        assertEquals(HitStage.Empty, h.stage)
        assertEquals(HitMark.INVALID, h.lastMark)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `duplicate id degrades and keeps first occurrence`() {
        val h = host()
        val raw = listOf(
            TocHitEntry("dup", 1, 0, 0),
            TocHitEntry("c1", 2, 0, 1),
            TocHitEntry("dup", 3, 1, 0),
        )
        h.dispatch(HitEvent.SetEntries(raw))
        assertEquals(HitStage.Degraded, h.stage)
        assertEquals(1, h.stats.dedupedCount)
        h.dispatch(HitEvent.Pick(0))
        assertEquals("dup", h.state.hit.chapterId)
        assertEquals(1, h.state.hit.chapterNo)
    }

    @Test
    fun `empty entries settles empty`() {
        val h = host()
        h.dispatch(HitEvent.SetEntries(emptyList()))
        assertEquals(HitStage.Empty, h.stage)
        assertEquals(0, h.state.rows.size)
    }

    @Test
    fun `data missing settles failed with reason`() {
        val h = host()
        h.dispatch(HitEvent.DataMissing("toc offline"))
        assertEquals(HitStage.Failed, h.stage)
        assertEquals("toc offline", h.reason)
    }

    @Test
    fun `missing placeholder carries negative markers before any pick`() {
        val h = host()
        assertEquals("", h.state.hit.chapterId)
        assertEquals(-1, h.state.hit.chapterNo)
        assertEquals(-1, h.state.hit.volumeIndex)
        assertEquals(-1, h.state.hit.offsetInVolume)
    }

    @Test
    fun `second pick overwrites prior hit`() {
        val h = host()
        h.dispatch(HitEvent.SetEntries(sample()))
        h.dispatch(HitEvent.Pick(0))
        h.dispatch(HitEvent.Pick(2))
        assertEquals(2, h.state.hitRowIndex)
        assertEquals("c2", h.state.hit.chapterId)
    }

    @Test
    fun `event total counts dispatches and records timestamp`() {
        val h = host()
        h.dispatch(HitEvent.SetEntries(sample(), nowMs = 5L))
        h.dispatch(HitEvent.Pick(1, nowMs = 9L))
        assertEquals(2, h.stats.eventTotal)
        assertEquals(9L, h.stats.lastEventMs)
    }
}
