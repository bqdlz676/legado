package io.legado.app.core.host.reliefblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 空态判定单测：逐条对照派单判据，断言三类空态文案键、建议与四态归类均为具体值——
 * 改坏优先级或键名口径即变红。
 */
class ReliefblankHostTest {

    private fun host() = ReliefblankHost()

    @Test
    fun `valid elements ready with empty copy`() {
        val h = host()
        val s = h.inspect(4, 6, 6, 1L)
        assertEquals(BlankKind.None, s.kind)
        assertEquals("", s.copyKey)
        assertEquals("", s.suggestion)
        assertEquals(BlankStage.Ready, h.stage())
    }

    @Test
    fun `line zero returns line copy key`() {
        val h = host()
        val s = h.inspect(0, 6, 6, 1L)
        assertEquals(BlankKind.LineZero, s.kind)
        assertEquals("relief.blank.linezero", s.copyKey)
        assertEquals(BlankStage.Empty, h.stage())
    }

    @Test
    fun `depth negative returns depth invalid copy key`() {
        val h = host()
        val s = h.inspect(4, -2, 6, 1L)
        assertEquals(BlankKind.DepthInvalid, s.kind)
        assertEquals("relief.blank.depthinvalid", s.copyKey)
        assertEquals(BlankStage.Failed, h.stage())
        assertEquals(1, h.stats().snapshot()["depthInvalid"])
    }

    @Test
    fun `dot zero returns dot copy key`() {
        val h = host()
        val s = h.inspect(4, 6, 0, 1L)
        assertEquals(BlankKind.DotZero, s.kind)
        assertEquals("relief.blank.dotzero", s.copyKey)
        assertEquals(BlankStage.Empty, h.stage())
    }

    @Test
    fun `negative line width rejected`() {
        val h = host()
        val s = h.inspect(-1, 6, 6, 1L)
        assertEquals("parameter invalid", s.reason)
        assertEquals(BlankStage.Failed, h.stage())
        assertEquals(1, h.stats().snapshot()["invalid"])
    }

    @Test
    fun `negative dot diameter rejected`() {
        val h = host()
        val s = h.inspect(4, 6, -3, 1L)
        assertEquals("parameter invalid", s.reason)
        assertEquals(BlankStage.Failed, h.stage())
    }

    @Test
    fun `line zero wins over dot zero`() {
        val h = host()
        val s = h.inspect(0, 6, 0, 1L)
        assertEquals(BlankKind.LineZero, s.kind)
        assertEquals("relief.blank.linezero", s.copyKey)
    }

    @Test
    fun `depth invalid wins over line zero`() {
        val h = host()
        val s = h.inspect(0, -2, 6, 1L)
        assertEquals(BlankKind.DepthInvalid, s.kind)
        assertEquals("relief.blank.depthinvalid", s.copyKey)
    }

    @Test
    fun `invalid width wins over depth invalid`() {
        val h = host()
        val s = h.inspect(-1, -2, 6, 1L)
        assertEquals("parameter invalid", s.reason)
        assertEquals(BlankStage.Failed, h.stage())
    }

    @Test
    fun `depth invalid wins over dot zero`() {
        val h = host()
        val s = h.inspect(4, -2, 0, 1L)
        assertEquals(BlankKind.DepthInvalid, s.kind)
        assertEquals("relief.blank.depthinvalid", s.copyKey)
    }

    @Test
    fun `reset returns empty stage`() {
        val h = host()
        h.inspect(4, 6, 6, 1L)
        h.accept(BlankEvent.Reset)
        assertEquals(BlankStage.Empty, h.stage())
    }

    @Test
    fun `ready again after blank input`() {
        val h = host()
        h.inspect(0, 6, 6, 1L)
        val s = h.inspect(5, 4, 7, 1L)
        assertEquals(BlankKind.None, s.kind)
        assertEquals(BlankStage.Ready, h.stage())
    }

    @Test
    fun `line zero suggestion text concrete`() {
        val h = host()
        val s = h.inspect(0, 6, 6, 1L)
        assertEquals("补描轮廓线后再压印", s.suggestion)
    }

    @Test
    fun `depth invalid suggestion text concrete`() {
        val h = host()
        val s = h.inspect(4, -2, 6, 1L)
        assertEquals("压深须取非负整数", s.suggestion)
    }

    @Test
    fun `dot zero suggestion text concrete`() {
        val h = host()
        val s = h.inspect(4, 6, 0, 1L)
        assertEquals("补定点径后再排点阵", s.suggestion)
    }

    @Test
    fun `stats counters and stamp concrete`() {
        val h = host()
        h.inspect(4, 6, 6, 1700000000001L)
        h.inspect(0, 6, 6, 1700000000002L)
        h.inspect(4, -2, 6, 1700000000003L)
        h.inspect(4, 6, 0, 1700000000004L)
        h.inspect(-1, 6, 6, 1700000000005L)
        val snap = h.stats().snapshot()
        assertEquals(5, snap["inspected"])
        assertEquals(1, snap["lineZero"])
        assertEquals(1, snap["depthInvalid"])
        assertEquals(1, snap["dotZero"])
        assertEquals(1, snap["invalid"])
        assertEquals(1700000000005L, snap["lastStamp"])
    }

    @Test
    fun `all three blank flags surface distinct keys`() {
        val hLine = host().inspect(0, 6, 6, 1L)
        val hDepth = host().inspect(4, -2, 6, 1L)
        val hDot = host().inspect(4, 6, 0, 1L)
        assertTrue(hLine.copyKey != hDepth.copyKey)
        assertTrue(hDepth.copyKey != hDot.copyKey)
        assertTrue(hLine.copyKey != hDot.copyKey)
    }
}
