package io.legado.app.core.host.tocfloat

import io.legado.app.core.host.tocfloat.FloatEntry
import io.legado.app.core.host.tocfloat.FloatMark
import io.legado.app.core.host.tocfloat.FloatStage
import io.legado.app.core.host.tocfloat.TocfloatEvent
import io.legado.app.core.host.tocfloat.TocfloatHost
import io.legado.app.core.host.tocfloat.TocfloatStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 目录浮层状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class TocfloatHostTest {

    private fun entries(range: IntRange): List<FloatEntry> =
        range.map { FloatEntry(index = it, title = "章 $it", anchored = it % 2 == 0) }

    @Test
    fun `fresh host starts empty with no entries`() {
        val h = TocfloatHost()
        assertEquals(FloatStage.Empty, h.stage)
        assertTrue(h.state.entries.isEmpty())
        assertEquals(-1, h.state.currentIndex)
        assertEquals(-1, h.state.centeredIndex)
    }

    @Test
    fun `clean data ready lands ready and centered follows current`() {
        val h = TocfloatHost()
        h.dispatch(TocfloatEvent.DataReady(entries(0..2)))
        assertEquals(FloatStage.Ready, h.stage)
        assertEquals(3, h.state.entries.size)
        assertEquals(0, h.state.currentIndex)
        assertEquals(h.state.currentIndex, h.state.centeredIndex)
    }

    @Test
    fun `entries are sorted by index ascending`() {
        val h = TocfloatHost()
        h.dispatch(TocfloatEvent.DataReady(
            listOf(FloatEntry(2, "章 2", false), FloatEntry(0, "章 0", true), FloatEntry(1, "章 1", false))
        ))
        assertEquals(listOf(0, 1, 2), h.state.entries.map { it.index })
    }

    @Test
    fun `duplicate index keeps first arrival and counts deduped`() {
        val h = TocfloatHost()
        h.dispatch(TocfloatEvent.DataReady(
            listOf(FloatEntry(1, "first", true), FloatEntry(1, "second", false))
        ))
        assertEquals(1, h.state.entries.size)
        assertEquals("first", h.state.entries[0].title)
        assertEquals(1, h.stats.dedupedCount)
        assertEquals(FloatMark.DEDUPED, h.lastMark)
        assertEquals(FloatStage.Degraded, h.stage)
    }

    @Test
    fun `blank title falls back to chapter by index plus one`() {
        val h = TocfloatHost()
        h.dispatch(TocfloatEvent.DataReady(listOf(FloatEntry(2, "", true))))
        assertEquals("第 3 章", h.state.entries[0].title)
        assertEquals(1, h.stats.filledCount)
    }

    @Test
    fun `whitespace only title falls back as blank`() {
        val h = TocfloatHost()
        h.dispatch(TocfloatEvent.DataReady(listOf(FloatEntry(0, "   ", false))))
        assertEquals("第 1 章", h.state.entries[0].title)
    }

    @Test
    fun `jump valid index updates current and centered together`() {
        val h = TocfloatHost()
        h.dispatch(TocfloatEvent.DataReady(entries(0..2)))
        h.dispatch(TocfloatEvent.Jump(2))
        assertEquals(2, h.state.currentIndex)
        assertEquals(2, h.state.centeredIndex)
    }

    @Test
    fun `jump missing index is rejected and counted`() {
        val h = TocfloatHost()
        h.dispatch(TocfloatEvent.DataReady(entries(0..2)))
        h.dispatch(TocfloatEvent.Jump(99))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(FloatMark.REJECTED, h.lastMark)
    }

    @Test
    fun `jump on empty entries is rejected`() {
        val h = TocfloatHost()
        h.dispatch(TocfloatEvent.Jump(0))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(FloatStage.Empty, h.stage)
    }

    @Test
    fun `over two hundred entries trim around current chapter`() {
        val h = TocfloatHost()
        h.dispatch(TocfloatEvent.DataReady(entries(0..249)))
        assertTrue(h.state.entries.size <= 201)
        assertEquals(149, h.stats.trimmedCount)
        assertEquals(FloatMark.TRIMMED, h.lastMark)
        assertEquals(FloatStage.Degraded, h.stage)
    }

    @Test
    fun `trimmed window still keeps current chapter`() {
        val h = TocfloatHost()
        h.dispatch(TocfloatEvent.DataReady(entries(0..249)))
        assertTrue(h.state.entries.any { it.index == h.state.currentIndex })
        assertEquals(h.state.currentIndex, h.state.centeredIndex)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = TocfloatHost()
        h.dispatch(TocfloatEvent.DataReady(entries(0..2)))
        h.dispatch(TocfloatEvent.Reset)
        assertEquals(FloatStage.Empty, h.stage)
        assertTrue(h.state.entries.isEmpty())
        assertEquals(2, h.stats.eventTotal)
    }

    @Test
    fun `filled count matches number of blank titles`() {
        val h = TocfloatHost()
        h.dispatch(TocfloatEvent.DataReady(
            listOf(FloatEntry(0, "", true), FloatEntry(1, "正常", false), FloatEntry(2, "  ", true))
        ))
        assertEquals(2, h.stats.filledCount)
        assertEquals("第 1 章", h.state.entries[0].title)
        assertEquals("第 3 章", h.state.entries[2].title)
    }

    @Test
    fun `empty list data ready stays empty`() {
        val h = TocfloatHost()
        h.dispatch(TocfloatEvent.DataReady(emptyList()))
        assertEquals(FloatStage.Empty, h.stage)
        assertEquals(0, h.stats.rejectedCount)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = TocfloatHost()
        h.dispatch(TocfloatEvent.DataReady(entries(0..2)))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(0, snap["trimmedCount"])
        val emptySnap = TocfloatStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    // 主路径：跳转首条下标 0 等号为合法下限，锚定当前与居中。
    @Test
    fun `jump zero equal lower bound anchors first`() {
        val h = TocfloatHost()
        h.dispatch(TocfloatEvent.DataReady(entries(0..2)))
        h.dispatch(TocfloatEvent.Jump(0))
        assertEquals(0, h.state.currentIndex)
        assertEquals(0, h.state.centeredIndex)
        assertEquals(FloatMark.PLAIN, h.lastMark)
    }

    // 边界：条目恰为上限 200 等号，不触发超量裁剪，原样就绪。
    @Test
    fun `two hundred entries equal max not trimmed`() {
        val h = TocfloatHost()
        h.dispatch(TocfloatEvent.DataReady(entries(0..199)))
        assertEquals(200, h.state.entries.size)
        assertEquals(0, h.stats.trimmedCount)
        assertEquals(FloatStage.Ready, h.stage)
    }
}
