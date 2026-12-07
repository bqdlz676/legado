package io.legado.app.core.host.orchidblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 兰叶空态收口纯 JVM 单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class OrchidBlankHostTest {

    private fun host() = OrchidBlankHost()

    private fun inspect(h: OrchidBlankHost, leaves: Int, length: Int, width: Int, nowMs: Long = 0L) {
        h.dispatch(BlankEvent.Inspect(leafCount = leaves, leafLength = length, pageWidth = width, nowMs = nowMs))
    }

    @Test
    fun `initial state empty with none kind`() {
        val h = host()
        assertEquals(BlankKind.NONE, h.state.blankKind)
        assertEquals("", h.state.copyKey)
        assertEquals("", h.state.advice)
        assertEquals(BlankStage.Empty, h.stage)
        assertEquals(0, h.stats.eventTotal)
    }

    @Test
    fun `valid inspect leaves ready result`() {
        val h = host()
        inspect(h, 6, 20, 100)
        assertEquals(BlankKind.NONE, h.state.blankKind)
        assertEquals("", h.state.copyKey)
        assertEquals("", h.state.advice)
        assertEquals(BlankMark.NONE, h.lastMark)
        assertEquals(BlankStage.Ready, h.stage)
    }

    @Test
    fun `zero leaf count lands empty with copy and advice`() {
        val h = host()
        inspect(h, 0, 20, 100)
        assertEquals(BlankKind.LEAF_ZERO, h.state.blankKind)
        assertEquals("orchidblank-leaf-zero", h.state.copyKey)
        assertEquals("orchidblank-advice-leaf", h.state.advice)
        assertEquals(BlankMark.LEAF_ZERO, h.lastMark)
        assertEquals(BlankStage.Empty, h.stage)
        assertEquals(1, h.stats.emptyCount)
        assertEquals(1, h.stats.leafZeroCount)
    }

    @Test
    fun `zero length illegal fails with copy and advice`() {
        val h = host()
        inspect(h, 6, 0, 100)
        assertEquals(BlankKind.LENGTH_ILLEGAL, h.state.blankKind)
        assertEquals("orchidblank-length-illegal", h.state.copyKey)
        assertEquals("orchidblank-advice-length", h.state.advice)
        assertEquals(BlankMark.LENGTH_ILLEGAL, h.lastMark)
        assertEquals(BlankStage.Failed, h.stage)
        assertEquals(2, h.reasonCode)
        assertEquals(1, h.stats.lengthIllegalCount)
    }

    @Test
    fun `zero width lands empty with copy and advice`() {
        val h = host()
        inspect(h, 6, 20, 0)
        assertEquals(BlankKind.WIDTH_ZERO, h.state.blankKind)
        assertEquals("orchidblank-width-zero", h.state.copyKey)
        assertEquals("orchidblank-advice-width", h.state.advice)
        assertEquals(BlankMark.WIDTH_ZERO, h.lastMark)
        assertEquals(BlankStage.Empty, h.stage)
        assertEquals(1, h.stats.widthZeroCount)
    }

    @Test
    fun `negative leaf count fails invalid`() {
        val h = host()
        inspect(h, -1, 20, 100)
        assertEquals(BlankMark.INVALID, h.lastMark)
        assertEquals("orchidblank-invalid-input", h.lastHint)
        assertEquals(BlankStage.Failed, h.stage)
        assertEquals(1, h.reasonCode)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `negative length fails invalid`() {
        val h = host()
        inspect(h, 6, -1, 100)
        assertEquals(BlankStage.Failed, h.stage)
        assertEquals(BlankMark.INVALID, h.lastMark)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `negative width fails invalid`() {
        val h = host()
        inspect(h, 6, 20, -1)
        assertEquals(BlankStage.Failed, h.stage)
        assertEquals(BlankMark.INVALID, h.lastMark)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `leaf zero takes precedence over length zero`() {
        val h = host()
        inspect(h, 0, 0, 100)
        assertEquals(BlankKind.LEAF_ZERO, h.state.blankKind)
        assertEquals(BlankMark.LEAF_ZERO, h.lastMark)
        assertEquals(BlankStage.Empty, h.stage)
    }

    @Test
    fun `reset clears result and restores empty`() {
        val h = host()
        inspect(h, 6, 20, 100)
        h.dispatch(BlankEvent.Reset)
        assertEquals(BlankKind.NONE, h.state.blankKind)
        assertEquals("", h.state.copyKey)
        assertEquals(BlankStage.Empty, h.stage)
        assertEquals(BlankMark.NONE, h.lastMark)
    }

    @Test
    fun `stats snapshot carries concrete counters`() {
        val h = host()
        inspect(h, 6, 20, 100)
        inspect(h, 0, 20, 100)
        inspect(h, 6, 0, 100)
        inspect(h, 6, 20, 0)
        val snap = h.stats.snapshot()
        assertEquals(4, snap["eventTotal"])
        assertEquals(2, snap["emptyCount"])
        assertEquals(1, snap["invalidCount"])
        assertEquals(1, snap["leafZeroCount"])
        assertEquals(1, snap["lengthIllegalCount"])
        assertEquals(1, snap["widthZeroCount"])
    }

    @Test
    fun `leaf zero counter accumulates`() {
        val h = host()
        inspect(h, 0, 20, 100)
        inspect(h, 0, 20, 100)
        assertEquals(2, h.stats.leafZeroCount)
        assertEquals(2, h.stats.emptyCount)
    }

    @Test
    fun `length illegal counter accumulates with reason code`() {
        val h = host()
        inspect(h, 6, 0, 100)
        inspect(h, 6, 0, 100)
        assertEquals(2, h.stats.lengthIllegalCount)
        assertEquals(2, h.stats.invalidCount)
        assertEquals(2, h.reasonCode)
    }

    @Test
    fun `width zero counter accumulates`() {
        val h = host()
        inspect(h, 6, 20, 0)
        inspect(h, 6, 20, 0)
        assertEquals(2, h.stats.widthZeroCount)
        assertEquals(2, h.stats.emptyCount)
    }

    @Test
    fun `inspected inputs echoed in state`() {
        val h = host()
        inspect(h, 6, 20, 100)
        assertEquals(6, h.state.leafCount)
        assertEquals(20, h.state.leafLength)
        assertEquals(100, h.state.pageWidth)
        assertEquals(0L, h.state.nowMs)
    }

    @Test
    fun `event total counts every dispatched event including reset`() {
        val h = host()
        inspect(h, 6, 20, 100)
        inspect(h, 0, 20, 100)
        h.dispatch(BlankEvent.Reset)
        assertEquals(3, h.stats.eventTotal)
    }
}
