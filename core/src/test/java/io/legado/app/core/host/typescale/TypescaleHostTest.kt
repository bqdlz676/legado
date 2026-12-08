package io.legado.app.core.host.typescale

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 字号分级单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class TypescaleHostTest {

    private fun host() = TypescaleHost()

    private fun evaluate(h: TypescaleHost, base: Int, level: Int, nowMs: Long) {
        h.dispatch(TypescaleEvent.Evaluate(base, level, nowMs))
    }

    @Test
    fun `initial state is empty with placeholder result`() {
        val h = host()
        assertEquals(TypescaleHostState.Empty, h.hostState)
        assertEquals(0, h.state.latest.fontPx)
        assertTrue(h.state.history.isEmpty())
    }

    @Test
    fun `level zero keeps base font and two glyph indent`() {
        val h = host()
        evaluate(h, 16, 0, 100L)
        assertEquals(TypescaleHostState.Ready, h.hostState)
        assertEquals(16, h.state.latest.fontPx)
        assertEquals(32, h.state.latest.firstLineIndentPx)
        assertEquals(8, h.state.latest.punctuationSlotPx)
    }

    @Test
    fun `level minus two shrinks to 850 per mille`() {
        val h = host()
        evaluate(h, 16, -2, 110L)
        assertEquals(13, h.state.latest.fontPx)
        assertEquals(26, h.state.latest.firstLineIndentPx)
        assertEquals(6, h.state.latest.punctuationSlotPx)
    }

    @Test
    fun `level minus one shrinks to 925 per mille`() {
        val h = host()
        evaluate(h, 16, -1, 120L)
        assertEquals(14, h.state.latest.fontPx)
        assertEquals(28, h.state.latest.firstLineIndentPx)
        assertEquals(7, h.state.latest.punctuationSlotPx)
    }

    @Test
    fun `level plus one grows to 1075 per mille`() {
        val h = host()
        evaluate(h, 16, 1, 130L)
        assertEquals(17, h.state.latest.fontPx)
        assertEquals(34, h.state.latest.firstLineIndentPx)
        assertEquals(8, h.state.latest.punctuationSlotPx)
    }

    @Test
    fun `level plus two grows to 1150 per mille`() {
        val h = host()
        evaluate(h, 16, 2, 140L)
        assertEquals(18, h.state.latest.fontPx)
        assertEquals(36, h.state.latest.firstLineIndentPx)
        assertEquals(9, h.state.latest.punctuationSlotPx)
    }

    @Test
    fun `level plus three grows to 1225 per mille`() {
        val h = host()
        evaluate(h, 16, 3, 150L)
        assertEquals(19, h.state.latest.fontPx)
        assertEquals(38, h.state.latest.firstLineIndentPx)
        assertEquals(9, h.state.latest.punctuationSlotPx)
    }

    @Test
    fun `level plus four grows to 1300 per mille`() {
        val h = host()
        evaluate(h, 16, 4, 160L)
        assertEquals(20, h.state.latest.fontPx)
        assertEquals(40, h.state.latest.firstLineIndentPx)
        assertEquals(10, h.state.latest.punctuationSlotPx)
    }

    @Test
    fun `low edge base font degrades`() {
        val h = host()
        evaluate(h, 11, 0, 170L)
        assertEquals(TypescaleHostState.Degraded, h.hostState)
        assertEquals(11, h.state.latest.fontPx)
    }

    @Test
    fun `high edge base font degrades`() {
        val h = host()
        evaluate(h, 49, 0, 180L)
        assertEquals(TypescaleHostState.Degraded, h.hostState)
        assertEquals(49, h.state.latest.fontPx)
    }

    @Test
    fun `zero base font lands failed as invalid`() {
        val h = host()
        evaluate(h, 0, 0, 190L)
        assertEquals(TypescaleHostState.Failed, h.hostState)
        assertEquals(0, h.state.latest.fontPx)
        assertEquals(1, h.stats.failedCount)
    }

    @Test
    fun `base font over hard ceiling lands failed`() {
        val h = host()
        evaluate(h, 70, 0, 200L)
        assertEquals(TypescaleHostState.Failed, h.hostState)
        assertEquals(0, h.state.latest.firstLineIndentPx)
    }

    @Test
    fun `base font at hard ceiling 64 degrades as high edge`() {
        // 硬上限闭端：MAX_BASE_FONT=64，落在边缘上沿 49..64 内，判 Degraded 而非 Failed。
        val h = host()
        evaluate(h, 64, 0, 201L)
        assertEquals(TypescaleHostState.Degraded, h.hostState)
        assertEquals(64, h.state.latest.fontPx)
    }

    @Test
    fun `base font one over ceiling 65 lands failed`() {
        // 硬上限外第一值：65 > 64 越界，判 Failed，三项产物置 0。
        val h = host()
        evaluate(h, 65, 0, 202L)
        assertEquals(TypescaleHostState.Failed, h.hostState)
        assertEquals(0, h.state.latest.fontPx)
    }

    @Test
    fun `level below minus two lands failed`() {
        val h = host()
        evaluate(h, 16, -3, 210L)
        assertEquals(TypescaleHostState.Failed, h.hostState)
    }

    @Test
    fun `level above plus four lands failed`() {
        val h = host()
        evaluate(h, 16, 5, 220L)
        assertEquals(TypescaleHostState.Failed, h.hostState)
    }

    @Test
    fun `half punctuation slot truncates by integer division`() {
        val h = host()
        evaluate(h, 15, 0, 230L)
        assertEquals(15, h.state.latest.fontPx)
        assertEquals(30, h.state.latest.firstLineIndentPx)
        assertEquals(7, h.state.latest.punctuationSlotPx)
    }

    @Test
    fun `ready evaluation increments ready counter`() {
        val h = host()
        evaluate(h, 16, 0, 240L)
        assertEquals(1, h.stats.readyCount)
        assertEquals(0, h.stats.degradedCount)
        assertEquals(0, h.stats.failedCount)
    }

    @Test
    fun `reset clears history but keeps accumulated stats`() {
        val h = host()
        evaluate(h, 16, 0, 250L)
        evaluate(h, 70, 0, 260L)
        h.dispatch(TypescaleEvent.Reset)
        assertTrue(h.state.history.isEmpty())
        assertEquals(1, h.stats.readyCount)
        assertEquals(1, h.stats.failedCount)
        assertEquals(1, h.stats.resetCount)
    }

    @Test
    fun `stats snapshot exposes stable keys`() {
        val h = host()
        evaluate(h, 16, 0, 270L)
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["readyCount"])
        assertEquals(0, snap["degradedCount"])
        assertEquals(0, snap["failedCount"])
        assertEquals(0, snap["resetCount"])
    }
}
