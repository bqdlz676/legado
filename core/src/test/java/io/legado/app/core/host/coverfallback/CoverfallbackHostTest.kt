package io.legado.app.core.host.coverfallback

import io.legado.app.core.host.coverfallback.CoverfallbackEvent
import io.legado.app.core.host.coverfallback.CoverfallbackHost
import io.legado.app.core.host.coverfallback.CoverfallbackStage
import io.legado.app.core.host.coverfallback.FallbackQuery
import io.legado.app.core.host.coverfallback.GlyphShape
import io.legado.app.core.host.coverfallback.MAX_SIZE
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 无封面降级单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class CoverfallbackHostTest {

    private fun render(host: CoverfallbackHost, title: String, baseSize: Int, nowMs: Long = 0L) {
        host.dispatch(CoverfallbackEvent.Render(FallbackQuery(title, baseSize, nowMs)))
    }

    @Test
    fun `cjk first char shape and hue`() {
        val h = CoverfallbackHost()
        render(h, "红楼梦", 40)
        assertEquals("红", h.state.result?.firstChar)
        assertEquals(GlyphShape.Cjk, h.state.result?.shape)
        assertEquals(18, h.state.result?.hue)
    }

    @Test
    fun `latin first char classified`() {
        val h = CoverfallbackHost()
        render(h, "ABC", 32)
        assertEquals(GlyphShape.Latin, h.state.result?.shape)
        assertEquals(65, h.state.result?.hue)
    }

    @Test
    fun `digit first char classified`() {
        val h = CoverfallbackHost()
        render(h, "1984", 32)
        assertEquals(GlyphShape.Digit, h.state.result?.shape)
        // 首字「1」码点 49，hue=码点 mod 360=49（CoverfallbackHost:63-65）
        assertEquals(49, h.state.result?.hue)
    }

    @Test
    fun `symbol first char classified`() {
        val h = CoverfallbackHost()
        render(h, "《史记》", 32)
        assertEquals(GlyphShape.Symbol, h.state.result?.shape)
    }

    @Test
    fun `palette stable for same title`() {
        val h = CoverfallbackHost()
        render(h, "儒林外史", 32)
        val firstBg = h.state.result?.bgColor
        val firstFg = h.state.result?.fgColor
        render(h, "儒林外史", 32)
        assertEquals(firstBg, h.state.result?.bgColor)
        assertEquals(firstFg, h.state.result?.fgColor)
    }

    @Test
    fun `long title degrades and shrinks font`() {
        val h = CoverfallbackHost()
        val long = "书".repeat(16)
        render(h, long, 30)
        assertEquals(CoverfallbackStage.Degraded, h.stage)
        assertEquals(27, h.state.result?.fontSize)
        assertEquals(1, h.stats.degradedCount)
    }

    @Test
    fun `blank title enters empty`() {
        val h = CoverfallbackHost()
        render(h, "", 32)
        assertEquals(CoverfallbackStage.Empty, h.stage)
        assertEquals(1, h.stats.emptyCount)
        assertEquals(null, h.state.result)
    }

    @Test
    fun `zero base size enters failed`() {
        val h = CoverfallbackHost()
        render(h, "史记", 0)
        assertEquals(CoverfallbackStage.Failed, h.stage)
        assertEquals(1, h.stats.failedCount)
    }

    @Test
    fun `negative base size enters failed`() {
        val h = CoverfallbackHost()
        render(h, "史记", -8)
        assertEquals(CoverfallbackStage.Failed, h.stage)
    }

    @Test
    fun `leading spaces trimmed before first char`() {
        val h = CoverfallbackHost()
        render(h, "  史记", 32)
        assertEquals("史", h.state.result?.firstChar)
    }

    @Test
    fun `stats snapshot carries stable keys`() {
        val h = CoverfallbackHost()
        render(h, "史记", 32)
        val snap = h.stats.snapshot()
        assertEquals(6, snap.size)
        assertEquals(1, snap["readyCount"])
        assertEquals(0, snap["failedCount"])
    }

    @Test
    fun `reset returns to empty`() {
        val h = CoverfallbackHost()
        render(h, "史记", 32)
        h.dispatch(CoverfallbackEvent.Reset)
        assertEquals(CoverfallbackStage.Empty, h.stage)
        assertEquals(null, h.state.result)
    }

    @Test
    fun `hue always within range`() {
        val h = CoverfallbackHost()
        val titles = listOf("a", "汉", "9", "Z", "!")
        for (title in titles) {
            render(h, title, 32)
            val hue = h.state.result?.hue ?: -1
            assertTrue(hue in 0..359)
        }
    }

    @Test
    fun `cjk count recorded`() {
        val h = CoverfallbackHost()
        render(h, "诗经", 32)
        render(h, "abc", 32)
        assertEquals(1, h.stats.cjkCount)
    }

    @Test
    fun `packed colors carry alpha byte`() {
        val h = CoverfallbackHost()
        render(h, "史记", 32)
        assertEquals(255, h.state.result?.bgColor?.ushr(24))
        assertEquals(255, h.state.result?.fgColor?.ushr(24))
    }

    @Test
    fun `reset retains cumulative counters and clears result`() {
        val h = CoverfallbackHost()
        render(h, "史记", 32)
        render(h, "", 32)
        render(h, "史记", 0)
        h.dispatch(CoverfallbackEvent.Reset)
        assertEquals(1, h.stats.readyCount)
        assertEquals(1, h.stats.emptyCount)
        assertEquals(1, h.stats.failedCount)
        assertEquals(null, h.state.result)
        assertEquals(CoverfallbackStage.Empty, h.stage)
        assertEquals(CoverfallbackMark.EMPTY, h.lastMark)
    }

    @Test
    fun `snapshot event total mixed and empty snapshot zero`() {
        val h = CoverfallbackHost()
        render(h, "史记", 32)
        render(h, "", 32)
        render(h, "史记", 0)
        assertEquals(3, h.stats.snapshot()["eventTotal"])
        assertTrue(CoverfallbackStats.Empty.snapshot().values.all { it == 0 })
    }

    @Test
    fun `marks plain long empty invalid`() {
        val plain = CoverfallbackHost(); render(plain, "史记", 32)
        assertEquals(CoverfallbackMark.PLAIN, plain.lastMark)
        val long = CoverfallbackHost(); render(long, "书".repeat(16), 30)
        assertEquals(CoverfallbackMark.LONG, long.lastMark)
        val empty = CoverfallbackHost(); render(empty, "", 32)
        assertEquals(CoverfallbackMark.EMPTY, empty.lastMark)
        val failed = CoverfallbackHost(); render(failed, "史记", 0)
        assertEquals(CoverfallbackMark.INVALID, failed.lastMark)
    }

    @Test
    fun `font size clamped to bounds`() {
        val high = CoverfallbackHost(); render(high, "史记", 500)
        assertEquals(MAX_SIZE, high.state.result?.fontSize)
        val low = CoverfallbackHost(); render(low, "史记", 0)
        assertEquals(CoverfallbackStage.Failed, low.stage)
    }
}
