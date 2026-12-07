package io.legado.app.core.host.themepal

import io.legado.app.core.host.themepal.PalEvent
import io.legado.app.core.host.themepal.PalMark
import io.legado.app.core.host.themepal.PalStage
import io.legado.app.core.host.themepal.ThemepalHost
import io.legado.app.core.host.themepal.ThemepalStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 主题五色位单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ThemepalHostTest {

    private fun red(p: Int): Int = (p ushr 16) and 0xFF

    private fun green(p: Int): Int = (p ushr 8) and 0xFF

    private fun blue(p: Int): Int = p and 0xFF

    private fun pal(
        base: Int = 0x808080,
        paper: Int = 0xF2EAD8,
        ink: Int = 0x2A241C,
        gold: Int = 0xC9A24B,
        vermilion: Int = 0x9E2B25,
        edge: Int = 0x6B5D4F,
        nowMs: Long = 1000L,
    ): ThemepalHost {
        val h = ThemepalHost()
        h.dispatch(PalEvent.Pal(base, paper, ink, gold, vermilion, edge, nowMs))
        return h
    }

    @Test
    fun `fresh host starts empty with no palettes`() {
        val h = ThemepalHost()
        assertEquals(PalStage.Empty, h.stage)
        assertTrue(h.state.entries.isEmpty())
        assertEquals(0, h.state.paletted)
    }

    @Test
    fun `all five supplied slots are accepted and stay ready`() {
        val h = pal()
        val e = h.state.entries[0]
        assertEquals(0xF2EAD8, e.paper)
        assertEquals(0x2A241C, e.ink)
        assertEquals(0xC9A24B, e.gold)
        assertEquals(0x9E2B25, e.vermilion)
        assertEquals(0x6B5D4F, e.edge)
        assertEquals(PalStage.Ready, h.stage)
        assertEquals(5, e.supplied)
        assertEquals(0, e.derived)
    }

    @Test
    fun `missing paper is lightened from base`() {
        val h = pal(paper = -1)
        val e = h.state.entries[0]
        assertEquals(166, red(e.paper))
        assertEquals(PalMark.DERIVED_FILL, h.lastMark)
        assertEquals(PalStage.Degraded, h.stage)
    }

    @Test
    fun `missing ink is darkened from base`() {
        val h = pal(ink = -1)
        val e = h.state.entries[0]
        assertEquals(89, red(e.ink))
        assertEquals(89, green(e.ink))
        assertEquals(89, blue(e.ink))
    }

    @Test
    fun `missing gold warms the base`() {
        val h = pal(gold = -1)
        val e = h.state.entries[0]
        assertEquals(168, red(e.gold))
        assertEquals(128, green(e.gold))
        assertEquals(88, blue(e.gold))
    }

    @Test
    fun `missing vermilion boosts red and halves green blue`() {
        val h = pal(vermilion = -1)
        val e = h.state.entries[0]
        assertEquals(248, red(e.vermilion))
        assertEquals(64, green(e.vermilion))
        assertEquals(64, blue(e.vermilion))
    }

    @Test
    fun `missing edge averages channels to neutral gray`() {
        val h = pal(edge = -1)
        val e = h.state.entries[0]
        assertEquals(128, red(e.edge))
        assertEquals(128, green(e.edge))
        assertEquals(128, blue(e.edge))
    }

    @Test
    fun `all five missing derive five slots with zero supplied`() {
        val h = pal(paper = -1, ink = -1, gold = -1, vermilion = -1, edge = -1)
        val e = h.state.entries[0]
        assertEquals(0, e.supplied)
        assertEquals(5, e.derived)
        assertEquals(PalStage.Degraded, h.stage)
    }

    @Test
    fun `illegal supplied slot above white is rejected`() {
        val h = pal(gold = 0x1000000)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(PalMark.REJECTED, h.lastMark)
        assertTrue(h.state.entries.isEmpty())
    }

    @Test
    fun `negative slot other than missing sentinel is rejected`() {
        val h = pal(edge = -7)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(PalStage.Empty, h.stage)
    }

    @Test
    fun `negative now ms moves host to failed stage`() {
        val h = ThemepalHost()
        h.dispatch(PalEvent.Pal(0x808080, -1, -1, -1, -1, -1, -1L))
        assertEquals(PalStage.Failed, h.stage)
        assertTrue(h.reason.isNotEmpty())
    }

    @Test
    fun `invalid base color is rejected`() {
        val h = ThemepalHost()
        h.dispatch(PalEvent.Pal(-3, 0xF2EAD8, 0x2A241C, 0xC9A24B, 0x9E2B25, 0x6B5D4F, 1L))
        assertEquals(1, h.stats.rejectedCount)
        assertTrue(h.state.entries.isEmpty())
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = pal()
        h.dispatch(PalEvent.Reset)
        assertEquals(PalStage.Empty, h.stage)
        assertTrue(h.state.entries.isEmpty())
        assertEquals(2, h.stats.eventTotal)
        assertEquals(1, h.stats.successCount)
    }

    @Test
    fun `same base derives same palette deterministically`() {
        val first = pal(base = 0x406080, paper = -1, ink = -1, gold = -1, vermilion = -1, edge = -1)
        val second = pal(base = 0x406080, paper = -1, ink = -1, gold = -1, vermilion = -1, edge = -1)
        val a = first.state.entries[0]
        val b = second.state.entries[0]
        assertEquals(a.paper, b.paper)
        assertEquals(a.ink, b.ink)
        assertEquals(a.gold, b.gold)
        assertEquals(a.vermilion, b.vermilion)
        assertEquals(a.edge, b.edge)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = pal()
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["paletteCount"])
        val emptySnap = ThemepalStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }
}
