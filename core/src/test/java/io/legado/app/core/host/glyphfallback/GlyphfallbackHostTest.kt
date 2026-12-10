package io.legado.app.core.host.glyphfallback

import io.legado.app.core.host.glyphfallback.GlyphfallbackEvent
import io.legado.app.core.host.glyphfallback.GlyphfallbackHost
import io.legado.app.core.host.glyphfallback.GlyphfallbackStage
import io.legado.app.core.host.glyphfallback.GlyphSlot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 槽位回退单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class GlyphfallbackHostTest {

    private fun register(host: GlyphfallbackHost, slot: GlyphSlot, family: String, ranges: List<IntRange> = emptyList()) {
        host.dispatch(GlyphfallbackEvent.Register(slot, family, ranges, 0L))
    }

    private fun resolve(host: GlyphfallbackHost, vararg codes: Int) {
        host.dispatch(GlyphfallbackEvent.Resolve(codes.toList(), 0L))
    }

    @Test
    fun `han codepoint resolves han family`() {
        val h = GlyphfallbackHost()
        register(h, GlyphSlot.Han, "song")
        resolve(h, 0x4e2d)
        assertEquals("song", h.lastOutcome?.matched?.get(0x4e2d))
        assertTrue(h.lastOutcome?.allCovered ?: false)
        assertEquals(GlyphfallbackStage.Ready, h.stage)
    }

    @Test
    fun `latin codepoint resolves latin family`() {
        val h = GlyphfallbackHost()
        register(h, GlyphSlot.Latin, "latin")
        resolve(h, 0x0061)
        assertEquals("latin", h.lastOutcome?.matched?.get(0x0061))
        assertEquals(GlyphfallbackStage.Ready, h.stage)
    }

    @Test
    fun `punct codepoint resolves punct family`() {
        val h = GlyphfallbackHost()
        register(h, GlyphSlot.Punct, "punct")
        resolve(h, 0x3001)
        assertEquals("punct", h.lastOutcome?.matched?.get(0x3001))
    }

    @Test
    fun `unregistered slot codepoint goes missing partial degraded`() {
        val h = GlyphfallbackHost()
        register(h, GlyphSlot.Han, "song")
        resolve(h, 0x4e2d, 0x0061)
        assertEquals(listOf(0x0061), h.lastOutcome?.missing)
        assertEquals(GlyphfallbackStage.Degraded, h.stage)
        assertEquals(1, h.stats.missingCount)
    }

    @Test
    fun `missing list dedup keeps first occurrence order`() {
        val h = GlyphfallbackHost()
        register(h, GlyphSlot.Han, "song")
        resolve(h, 0x0061, 0x2026, 0x0061)
        assertEquals(listOf(0x0061, 0x2026), h.lastOutcome?.missing)
    }

    @Test
    fun `empty library resolve all missing enters failed`() {
        val h = GlyphfallbackHost()
        resolve(h, 0x4e2d, 0x6587)
        assertEquals(GlyphfallbackStage.Failed, h.stage)
        assertEquals(listOf(0x4e2d, 0x6587), h.lastOutcome?.missing)
        assertFalse(h.lastOutcome?.allCovered ?: true)
    }

    @Test
    fun `blank family register enters failed`() {
        val h = GlyphfallbackHost()
        register(h, GlyphSlot.Han, "  ")
        assertEquals(GlyphfallbackStage.Failed, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertTrue(h.state.entries.isEmpty())
    }

    @Test
    fun `empty code points enters empty stage`() {
        val h = GlyphfallbackHost()
        register(h, GlyphSlot.Han, "song")
        resolve(h)
        assertEquals(GlyphfallbackStage.Empty, h.stage)
        assertTrue(h.lastOutcome?.matched?.isEmpty() ?: false)
    }

    @Test
    fun `rare codepoint matches rare slot`() {
        val h = GlyphfallbackHost()
        register(h, GlyphSlot.Rare, "rarefont")
        // 0x0500 不落在 Han/Latin/Punct 区间，归 Rare（0x2026 实归 Punct，原码点选错）
        resolve(h, 0x0500)
        assertEquals("rarefont", h.lastOutcome?.matched?.get(0x0500))
        assertEquals(GlyphSlot.Rare, GlyphfallbackHost.classify(0x0500))
    }

    @Test
    fun `duplicate register replaces prior family`() {
        val h = GlyphfallbackHost()
        register(h, GlyphSlot.Han, "song")
        register(h, GlyphSlot.Han, "hei")
        resolve(h, 0x4e2d)
        assertEquals("hei", h.lastOutcome?.matched?.get(0x4e2d))
        assertEquals(1, h.state.entries.size)
    }

    @Test
    fun `reset clears registered slots`() {
        val h = GlyphfallbackHost()
        register(h, GlyphSlot.Han, "song")
        h.dispatch(GlyphfallbackEvent.Reset)
        assertEquals(GlyphfallbackStage.Empty, h.stage)
        assertTrue(h.state.entries.isEmpty())
    }

    @Test
    fun `classify boundaries are inclusive`() {
        assertEquals(GlyphSlot.Han, GlyphfallbackHost.classify(0x4e00))
        assertEquals(GlyphSlot.Han, GlyphfallbackHost.classify(0x9fff))
        assertEquals(GlyphSlot.Latin, GlyphfallbackHost.classify(0x0041))
        assertEquals(GlyphSlot.Punct, GlyphfallbackHost.classify(0xff0c))
    }

    @Test
    fun `stats snapshot carries stable keys`() {
        val h = GlyphfallbackHost()
        register(h, GlyphSlot.Han, "song")
        val snap = h.stats.snapshot()
        assertEquals(5, snap.size)
        assertEquals(1, snap["registeredSlots"])
        assertEquals(0, snap["missingCount"])
    }

    @Test
    fun `其余分档边界数字小写标点与生僻兜底回查`() {
        assertEquals(GlyphSlot.Latin, GlyphfallbackHost.classify(0x0039))
        assertEquals(GlyphSlot.Latin, GlyphfallbackHost.classify(0x007a))
        assertEquals(GlyphSlot.Punct, GlyphfallbackHost.classify(0x303f))
        assertEquals(GlyphSlot.Rare, GlyphfallbackHost.classify(0x0001))
    }

    @Test
    fun `命中计数累计复位后统计保留`() {
        val h = GlyphfallbackHost()
        register(h, GlyphSlot.Han, "song")
        register(h, GlyphSlot.Latin, "latin")
        resolve(h, 0x4e2d, 0x0061)
        assertEquals(2, h.stats.coveredCount)
        assertEquals(0, h.stats.missingCount)
        h.dispatch(GlyphfallbackEvent.Reset)
        // eventTotal：2 Register + 1 Resolve + 1 Reset = 4 条 dispatch（Host.kt:40）
        assertEquals(4, h.stats.eventTotal)
        assertEquals(2, h.stats.coveredCount)
        assertEquals(GlyphfallbackStage.Empty, h.stage)
    }
}
