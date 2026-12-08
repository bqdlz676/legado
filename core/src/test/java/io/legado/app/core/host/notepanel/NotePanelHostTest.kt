package io.legado.app.core.host.notepanel

import io.legado.app.core.host.notepanel.NoteEntry
import io.legado.app.core.host.notepanel.NotePanelHost
import io.legado.app.core.host.notepanel.NotePanelStats
import io.legado.app.core.host.notepanel.NotePanelEvent
import io.legado.app.core.host.notepanel.NoteMark
import io.legado.app.core.host.notepanel.NoteStage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * 笔记面板状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class NotePanelHostTest {

    private fun host() = NotePanelHost()

    private fun entry(id: String, chapter: Int, offset: Int, text: String = id) =
        NoteEntry(id = id, chapterIndex = chapter, charOffset = offset, text = text)

    private fun readyThree(): NotePanelHost {
        val h = host()
        h.dispatch(
            NotePanelEvent.DataReady(
                listOf(
                    entry("b", chapter = 1, offset = 30),
                    entry("a", chapter = 0, offset = 10),
                    entry("c", chapter = 1, offset = 12),
                ),
            ),
        )
        return h
    }

    @Test
    fun `fresh host starts in empty stage`() {
        val h = host()
        assertEquals(NoteStage.Empty, h.stage)
        assertNull(h.state.selectedId)
        assertNull(h.state.jumpTarget)
    }

    @Test
    fun `data ready loads entries ready`() {
        val h = readyThree()
        assertEquals(NoteStage.Ready, h.stage)
        assertEquals(3, h.state.entries.size)
    }

    @Test
    fun `entries sorted by chapter then char offset`() {
        val h = readyThree()
        assertEquals(listOf("a", "c", "b"), h.state.entries.map { it.id })
    }

    @Test
    fun `duplicate offset within chapter merged and degrades`() {
        val h = host()
        h.dispatch(
            NotePanelEvent.DataReady(
                listOf(
                    entry("x", chapter = 0, offset = 10),
                    entry("y", chapter = 0, offset = 10),
                    entry("z", chapter = 0, offset = 20),
                ),
            ),
        )
        assertEquals(2, h.state.entries.size)
        assertEquals(1, h.stats.mergedCount)
        assertEquals(NoteMark.MERGED, h.lastMark)
        assertEquals(NoteStage.Degraded, h.stage)
    }

    @Test
    fun `data ready empty lands empty not failed`() {
        val h = host()
        h.dispatch(NotePanelEvent.DataReady(emptyList()))
        assertEquals(NoteStage.Empty, h.stage)
    }

    @Test
    fun `select existing sets selected id`() {
        val h = readyThree()
        h.dispatch(NotePanelEvent.Select("c"))
        assertEquals("c", h.state.selectedId)
    }

    @Test
    fun `select unknown rejected without throwing`() {
        val h = readyThree()
        h.dispatch(NotePanelEvent.Select("ghost"))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(NoteMark.REJECTED, h.lastMark)
        assertEquals("UNKNOWN_NOTE", h.lastHint)
        assertNull(h.state.selectedId)
    }

    @Test
    fun `jump sets target chapter and retains selection`() {
        val h = readyThree()
        h.dispatch(NotePanelEvent.Select("a"))
        h.dispatch(NotePanelEvent.Jump("b"))
        assertEquals(1, h.state.jumpTarget)
        assertEquals("a", h.state.selectedId)
    }

    @Test
    fun `consume jump clears target once`() {
        val h = readyThree()
        h.dispatch(NotePanelEvent.Jump("b"))
        h.dispatch(NotePanelEvent.ConsumeJump)
        assertNull(h.state.jumpTarget)
    }

    @Test
    fun `consume without target rejected as non-repeatable`() {
        val h = readyThree()
        h.dispatch(NotePanelEvent.Jump("b"))
        h.dispatch(NotePanelEvent.ConsumeJump)
        h.dispatch(NotePanelEvent.ConsumeJump)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals("NO_JUMP", h.lastHint)
    }

    @Test
    fun `delete unknown rejected without throwing`() {
        val h = readyThree()
        h.dispatch(NotePanelEvent.Delete("ghost"))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals("UNKNOWN_NOTE", h.lastHint)
        assertEquals(3, h.state.entries.size)
    }

    @Test
    fun `delete selected entry clears selection`() {
        val h = readyThree()
        h.dispatch(NotePanelEvent.Select("c"))
        h.dispatch(NotePanelEvent.Delete("c"))
        assertNull(h.state.selectedId)
        assertEquals(2, h.state.entries.size)
    }

    @Test
    fun `data missing with existing data fails and keeps entries`() {
        val h = readyThree()
        h.dispatch(NotePanelEvent.DataMissing("network down"))
        assertEquals(NoteStage.Failed, h.stage)
        assertEquals(3, h.state.entries.size)
        assertEquals("network down", h.reason)
    }

    @Test
    fun `data missing without data lands empty`() {
        val h = host()
        h.dispatch(NotePanelEvent.DataMissing("offline"))
        assertEquals(NoteStage.Empty, h.stage)
    }

    @Test
    fun `delete last entry lands empty`() {
        val h = host()
        h.dispatch(NotePanelEvent.DataReady(listOf(entry("only", chapter = 0, offset = 1))))
        h.dispatch(NotePanelEvent.Delete("only"))
        assertEquals(NoteStage.Empty, h.stage)
        assertNull(h.state.selectedId)
    }

    @Test
    fun `jump unknown rejected keeps prior target`() {
        val h = readyThree()
        h.dispatch(NotePanelEvent.Jump("b"))
        h.dispatch(NotePanelEvent.Jump("ghost"))
        assertEquals(1, h.state.jumpTarget)
        assertEquals(1, h.stats.rejectedCount)
    }

    @Test
    fun `stats snapshot carries stable keys`() {
        val h = readyThree()
        val snap: Map<String, Int> = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(0, snap["rejectedCount"])
        assertEquals(0, snap["invalidCount"])
        assertEquals(0, snap["clampedCount"])
        assertEquals(0, snap["mergedCount"])
        assertEquals(NotePanelStats.Empty.eventTotal, 0)
        assertNull(h.reason)
    }

    @Test
    fun `snapshot five keys and delete non-selected keeps selection`() {
        val h = readyThree()
        h.dispatch(NotePanelEvent.Select("a"))
        assertEquals(5, h.stats.snapshot().size)
        h.dispatch(NotePanelEvent.Delete("b"))
        assertEquals("a", h.state.selectedId)
        assertEquals(2, h.state.entries.size)
    }
}
