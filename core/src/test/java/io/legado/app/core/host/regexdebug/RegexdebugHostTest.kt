package io.legado.app.core.host.regexdebug

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 上下文映射单测：逐条对照派单判据，断言窗口文本与高亮下标均为具体值。
 */
class RegexdebugHostTest {

    private fun host() = RegexdebugHost()

    private val sample: String = "abcdefghij".repeat(5)

    @Test
    fun `middle match keeps full windows`() {
        val h = host()
        val r = h.inspect(sample, 20, 22, 100L)
        assertEquals(20, r.window.prefixLen)
        assertEquals(20, r.window.suffixLen)
        assertEquals(DebugMark.OK, r.mark)
        assertEquals(DebugStage.Ready, h.stage())
        assertEquals(20, r.highlightStart)
        assertEquals(22, r.highlightEnd)
    }

    @Test
    fun `match at text start clips prefix`() {
        val h = host()
        val r = h.inspect(sample, 0, 1, 100L)
        assertTrue(r.window.prefix.isEmpty())
        assertEquals(0, r.window.prefixLen)
        assertEquals(DebugMark.CLIPPED, r.mark)
        assertEquals(DebugStage.Degraded, h.stage())
    }

    @Test
    fun `match at text end clips suffix`() {
        val h = host()
        val r = h.inspect(sample, 49, 50, 100L)
        assertTrue(r.window.suffix.isEmpty())
        assertEquals(0, r.window.suffixLen)
        assertEquals(DebugMark.CLIPPED, r.mark)
    }

    @Test
    fun `whole single char clips both sides`() {
        val h = host()
        val r = h.inspect("风", 0, 1, 100L)
        assertTrue(r.window.prefix.isEmpty())
        assertTrue(r.window.suffix.isEmpty())
        assertEquals(DebugMark.CLIPPED, r.mark)
    }

    @Test
    fun `negative start rejected invalid`() {
        val h = host()
        val r = h.inspect(sample, -1, 2, 100L)
        assertEquals(DebugMark.INVALID, r.mark)
        assertEquals(DebugStage.Failed, h.stage())
        assertEquals(DebugSpan(0, 0), r.span)
    }

    @Test
    fun `end beyond length rejected invalid`() {
        val h = host()
        val r = h.inspect(sample, 0, 99, 100L)
        assertEquals(DebugMark.INVALID, r.mark)
        assertEquals(DebugStage.Failed, h.stage())
    }

    @Test
    fun `start after end rejected invalid`() {
        val h = host()
        val r = h.inspect(sample, 5, 3, 100L)
        assertEquals(DebugMark.INVALID, r.mark)
    }

    @Test
    fun `empty sample yields empty`() {
        val h = host()
        val r = h.inspect("", 0, 0, 100L)
        assertEquals(DebugMark.EMPTY, r.mark)
        assertEquals(DebugStage.Empty, h.stage())
    }

    @Test
    fun `window text slices exactly`() {
        val h = host()
        val r = h.inspect(sample, 20, 22, 100L)
        assertEquals(sample.substring(0, 20), r.window.prefix)
        assertEquals(sample.substring(20, 22), r.window.match)
        assertEquals(sample.substring(22, 42), r.window.suffix)
    }

    @Test
    fun `highlight range covers match inside window`() {
        val h = host()
        val r = h.inspect(sample, 10, 13, 100L)
        assertEquals(r.window.prefix.length, r.highlightStart)
        assertEquals(r.window.prefix.length + r.window.match.length, r.highlightEnd)
    }

    @Test
    fun `prefix clipped alone still marked clipped`() {
        val h = host()
        val r = h.inspect(sample, 2, 3, 100L)
        assertEquals(2, r.window.prefixLen)
        assertEquals(DebugMark.CLIPPED, r.mark)
    }

    @Test
    fun `stats accumulate inspect clipped invalid empty`() {
        val h = host()
        h.inspect(sample, 20, 22, 100L)
        h.inspect(sample, 0, 1, 100L)
        h.inspect(sample, -1, 2, 100L)
        h.inspect("", 0, 0, 100L)
        val snap = h.stats().snapshot()
        assertEquals(4, snap["inspects"])
        assertEquals(1, snap["clipped"])
        assertEquals(1, snap["invalid"])
        assertEquals(1, snap["empty"])
    }

    @Test
    fun `reset returns empty stage`() {
        val h = host()
        h.inspect(sample, 20, 22, 100L)
        h.accept(DebugEvent.Reset)
        assertEquals(DebugStage.Empty, h.stage())
    }
}
