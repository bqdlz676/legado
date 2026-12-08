package io.legado.app.core.host.fontfallback

import io.legado.app.core.host.fontfallback.Coverage
import io.legado.app.core.host.fontfallback.FontChain
import io.legado.app.core.host.fontfallback.FontEvent
import io.legado.app.core.host.fontfallback.FontFallbackHost
import io.legado.app.core.host.fontfallback.FontStage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 字体回退状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class FontFallbackHostTest {

    private fun register(
        host: FontFallbackHost,
        primary: String,
        fallbacks: List<String>,
        ranges: List<IntRange>,
    ) {
        host.dispatch(FontEvent.Register(FontChain(primary, fallbacks), Coverage.merge(ranges)))
    }

    @Test
    fun `primary covers codepoint resolves primary`() {
        val h = FontFallbackHost()
        register(h, "serif", listOf("song"), listOf(0x4e00..0x9fff))
        h.dispatch(FontEvent.Resolve("serif", 0x4e2d))
        assertEquals("serif", h.lastResult?.family)
        assertFalse(h.lastResult?.tofu ?: true)
    }

    @Test
    fun `primary misses first fallback covers`() {
        val h = FontFallbackHost()
        register(h, "serif", listOf("song", "hei"), listOf(0x00..0x00))
        register(h, "song", emptyList(), listOf(0x4e00..0x9fff))
        register(h, "hei", emptyList(), listOf(0x01..0x01))
        h.dispatch(FontEvent.Resolve("serif", 0x4e2d))
        assertEquals("song", h.lastResult?.family)
        assertFalse(h.lastResult?.tofu ?: true)
    }

    @Test
    fun `whole chain miss returns tofu and counts miss`() {
        val h = FontFallbackHost()
        register(h, "serif", listOf("song"), listOf(0x00..0x00))
        h.dispatch(FontEvent.Resolve("serif", 0xffff))
        assertTrue(h.lastResult?.tofu ?: false)
        assertNull(h.lastResult?.family)
        assertEquals(1, h.stats.missCount)
    }

    @Test
    fun `chain over cap truncates and counts clamped`() {
        val h = FontFallbackHost()
        register(h, "serif", listOf("f1", "f2", "f3", "f4", "f5"), listOf(0x00..0x00))
        assertEquals(3, h.state.chains["serif"]?.fallbacks?.size)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(FontStage.Degraded, h.stage)
    }

    @Test
    fun `cycle fallback repeating primary is removed`() {
        val h = FontFallbackHost()
        register(h, "serif", listOf("serif", "song"), listOf(0x00..0x00))
        assertEquals(listOf("song"), h.state.chains["serif"]?.fallbacks)
        assertEquals(1, h.stats.cycleCount)
    }

    @Test
    fun `cycle fallback repeating earlier fallback is removed`() {
        val h = FontFallbackHost()
        register(h, "serif", listOf("song", "song", "hei"), listOf(0x00..0x00))
        assertEquals(listOf("song", "hei"), h.state.chains["serif"]?.fallbacks)
        assertEquals(1, h.stats.cycleCount)
    }

    @Test
    fun `out of order ranges merge into sorted ascending table`() {
        val coverage = Coverage.merge(listOf(10..20, 1..5, 5..9))
        assertEquals(listOf(1..20), coverage.ranges)
        assertTrue(coverage.contains(3))
        assertTrue(coverage.contains(15))
        assertFalse(coverage.contains(21))
    }

    @Test
    fun `adjacent ranges merge into one`() {
        val coverage = Coverage.merge(listOf(1..5, 6..10))
        assertEquals(listOf(1..10), coverage.ranges)
        assertTrue(coverage.contains(6))
    }

    @Test
    fun `unregister removes chain and later resolve misses`() {
        val h = FontFallbackHost()
        register(h, "serif", listOf("song"), listOf(0x4e00..0x9fff))
        h.dispatch(FontEvent.Unregister("serif"))
        h.dispatch(FontEvent.Resolve("serif", 0x4e2d))
        assertTrue(h.lastResult?.tofu ?: false)
        assertEquals(1, h.stats.missCount)
    }

    @Test
    fun `resolve unknown family counts miss`() {
        val h = FontFallbackHost()
        h.dispatch(FontEvent.Resolve("ghost", 1))
        assertTrue(h.lastResult?.tofu ?: false)
        assertEquals(1, h.stats.missCount)
    }

    @Test
    fun `fresh host empty and reset clears library`() {
        val h = FontFallbackHost()
        assertEquals(FontStage.Empty, h.stage)
        register(h, "serif", listOf("song"), listOf(0x00..0x00))
        h.dispatch(FontEvent.Reset)
        assertEquals(FontStage.Empty, h.stage)
        assertTrue(h.state.chains.isEmpty())
        assertNull(h.lastResult)
    }

    @Test
    fun `register replaces existing chain`() {
        val h = FontFallbackHost()
        register(h, "serif", listOf("song"), listOf(0x00..0x00))
        register(h, "serif", listOf("hei"), listOf(0x4e00..0x9fff))
        assertEquals(1, h.state.chains.size)
        assertEquals(listOf("hei"), h.state.chains["serif"]?.fallbacks)
    }

    @Test
    fun `coverage boundaries are inclusive`() {
        val coverage = Coverage.merge(listOf(10..20))
        assertTrue(coverage.contains(10))
        assertTrue(coverage.contains(20))
        assertFalse(coverage.contains(9))
        assertFalse(coverage.contains(21))
    }

    @Test
    fun `clean register reaches ready stage`() {
        val h = FontFallbackHost()
        register(h, "serif", listOf("song"), listOf(0x4e00..0x9fff))
        assertEquals(FontStage.Ready, h.stage)
    }

    @Test
    fun `blank primary enters failed`() {
        val h = FontFallbackHost()
        h.dispatch(FontEvent.Register(FontChain("  ", emptyList()), Coverage(emptyList())))
        assertEquals(FontStage.Failed, h.stage)
    }

    @Test
    fun `stats snapshot carries stable keys`() {
        val h = FontFallbackHost()
        register(h, "serif", listOf("song"), listOf(0x00..0x00))
        val snap = h.stats.snapshot()
        assertEquals(5, snap.size)
        assertEquals(0, snap["missCount"])
        assertEquals(0, snap["cycleCount"])
    }

    @Test
    fun `注销未知家族拒收空白主字体拒收截断保留首见`() {
        val h = FontFallbackHost()
        register(h, "serif", listOf("song"), listOf(0x00..0x00))
        h.dispatch(FontEvent.Unregister("ghost"))
        assertEquals(1, h.stats.rejectedCount)

        h.dispatch(FontEvent.Register(FontChain("", emptyList()), Coverage(emptyList())))
        assertEquals(2, h.stats.rejectedCount)
        assertEquals(FontStage.Failed, h.stage)

        val clip = FontFallbackHost()
        register(clip, "serif", listOf("f1", "f2", "f3", "f4", "f5"), listOf(0x00..0x00))
        assertEquals(listOf("f1", "f2", "f3"), clip.state.chains["serif"]?.fallbacks)
    }

    @Test
    fun `综合批次裁决注销截断环计数回查`() {
        val h = FontFallbackHost()
        register(h, "serif", listOf("f1", "f2", "f3", "f4"), listOf(0x00..0x00))
        register(h, "serif2", listOf("serif2", "dup"), listOf(0x00..0x00))
        h.dispatch(FontEvent.Resolve("serif", 0xffff))
        h.dispatch(FontEvent.Resolve("ghost", 1))
        h.dispatch(FontEvent.Unregister("ghost"))
        val s = h.stats
        assertEquals(5, s.eventTotal)
        assertEquals(2, s.missCount)
        assertEquals(1, s.rejectedCount)
        assertEquals(1, s.cycleCount)
        assertEquals(1, s.clampedCount)

        h.dispatch(FontEvent.Reset)
        assertEquals(5, h.stats.eventTotal)
        assertTrue(h.state.chains.isEmpty())
    }
}
