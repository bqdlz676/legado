package io.legado.app.core.host.statustip

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 阅读提示单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class StatusTipHostTest {

    private fun host() = StatusTipHost()

    @Test
    fun `four hundred chars leave one minute near done`() {
        val h = host()
        val out = h.resolve(readMinutes = 10, chapterChars = 400)
        assertTrue(out is TipOutcome.Ready)
        val ready = out as TipOutcome.Ready
        assertEquals(1, ready.remainMinutes)
        assertFalse(ready.restPrompt)
        assertEquals("tip.near-done", ready.textKey)
    }

    @Test
    fun `one thousand chars leave three minutes`() {
        val h = host()
        val ready = h.resolve(10, 1000) as TipOutcome.Ready
        assertEquals(3, ready.remainMinutes)
        assertEquals("tip.remain", ready.textKey)
    }

    @Test
    fun `eight hundred one chars round up to three`() {
        val h = host()
        val ready = h.resolve(10, 801) as TipOutcome.Ready
        assertEquals(3, ready.remainMinutes)
    }

    @Test
    fun `seven hundred ninety nine chars leave two`() {
        val h = host()
        val ready = h.resolve(10, 799) as TipOutcome.Ready
        assertEquals(2, ready.remainMinutes)
    }

    @Test
    fun `zero chapter chars reports empty`() {
        val h = host()
        val out = h.resolve(readMinutes = 10, chapterChars = 0)
        assertTrue(out is TipOutcome.Empty)
        val empty = out as TipOutcome.Empty
        assertEquals("tip.chapter-empty", empty.reasonKey)
        assertTrue(empty.suggestion.isNotBlank())
    }

    @Test
    fun `forty five minutes prompts rest`() {
        val h = host()
        val ready = h.resolve(45, 400) as TipOutcome.Ready
        assertTrue(ready.restPrompt)
        assertEquals("tip.rest", ready.textKey)
    }

    @Test
    fun `forty four minutes does not rest`() {
        val h = host()
        val ready = h.resolve(44, 400) as TipOutcome.Ready
        assertFalse(ready.restPrompt)
    }

    @Test
    fun `ninety minutes still prompts rest`() {
        val h = host()
        val ready = h.resolve(90, 400) as TipOutcome.Ready
        assertTrue(ready.restPrompt)
    }

    @Test
    fun `negative read minutes fails`() {
        val h = host()
        val out = h.resolve(readMinutes = -1, chapterChars = 400)
        assertTrue(out is TipOutcome.Failed)
        val failed = out as TipOutcome.Failed
        assertEquals("tip.input-negative", failed.errorKey)
    }

    @Test
    fun `negative chapter chars fails`() {
        val h = host()
        val out = h.resolve(readMinutes = 10, chapterChars = -5)
        assertTrue(out is TipOutcome.Failed)
        val failed = out as TipOutcome.Failed
        assertEquals("tip.input-negative", failed.errorKey)
    }

    @Test
    fun `minutes beyond day upper bound degrade clamped`() {
        val h = host()
        val out = h.resolve(readMinutes = 2000, chapterChars = 400)
        assertTrue(out is TipOutcome.Degraded)
        val degraded = out as TipOutcome.Degraded
        assertEquals(1440, degraded.readMinutes)
        assertEquals(1, degraded.remainMinutes)
        assertEquals("minutes-out-of-range", degraded.note)
    }

    @Test
    fun `forty thousand chars leave one hundred minutes`() {
        val h = host()
        val ready = h.resolve(10, 40_000) as TipOutcome.Ready
        assertEquals(100, ready.remainMinutes)
    }

    @Test
    fun `single char leaves one minute near done`() {
        val h = host()
        val ready = h.resolve(10, 1) as TipOutcome.Ready
        assertEquals(1, ready.remainMinutes)
        assertEquals("tip.near-done", ready.textKey)
    }

    @Test
    fun `exact multiple of speed stays that minute`() {
        val h = host()
        val ready = h.resolve(20, 1200) as TipOutcome.Ready
        assertEquals(3, ready.remainMinutes)
        assertEquals("tip.remain", ready.textKey)
    }

    @Test
    fun `stats accumulate ready empty failed`() {
        val h = host()
        h.resolve(10, 400)
        h.resolve(10, 0)
        h.resolve(-1, 400)
        assertEquals(3, h.stats.eventTotal)
        assertEquals(1, h.stats.readyCount)
        assertEquals(1, h.stats.emptyCount)
        assertEquals(1, h.stats.failedCount)
        assertEquals(0, h.stats.restCount)
    }
}
