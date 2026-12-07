package io.legado.app.core.host.jumplist

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 跳转历史栈单测：逐条对照派单判据，断言栈序、可后退/可前进步数均为具体值——
 * 改坏栈序、清空口径或淘汰规则即变红。
 */
class JumplistHostTest {

    private fun host() = JumplistHost()

    @Test
    fun `single push keeps current and zero back count`() {
        val h = host()
        val s = h.push(1, 10, 1L)
        assertTrue(s.hasCurrent)
        assertEquals(0, s.backCount)
        assertEquals(0, s.forwardCount)
        assertEquals(1, h.current().chapter)
        assertEquals(ListStage.Ready, h.stage())
    }

    @Test
    fun `two pushes give one back step`() {
        val h = host()
        h.push(1, 10, 1L)
        val s = h.push(2, 20, 2L)
        assertEquals(1, s.backCount)
        assertEquals(2, h.current().chapter)
    }

    @Test
    fun `back moves current into forward stack`() {
        val h = host()
        h.push(1, 10, 1L)
        h.push(2, 20, 2L)
        val s = h.goBack()
        assertEquals(1, h.current().chapter)
        assertEquals(1, s.forwardCount)
        assertEquals(0, s.backCount)
    }

    @Test
    fun `forward restores current and empties forward stack`() {
        val h = host()
        h.push(1, 10, 1L)
        h.push(2, 20, 2L)
        h.goBack()
        val s = h.goForward()
        assertEquals(2, h.current().chapter)
        assertEquals(0, s.forwardCount)
    }

    @Test
    fun `new push clears forward stack`() {
        val h = host()
        h.push(1, 10, 1L)
        h.push(2, 20, 2L)
        h.goBack()
        val s = h.push(3, 30, 3L)
        assertEquals(0, s.forwardCount)
        assertEquals(3, h.current().chapter)
    }

    @Test
    fun `capacity overflow evicts oldest entry`() {
        val h = JumplistHost(capacity = 2)
        h.push(1, 10, 1L)
        h.push(2, 20, 2L)
        val s = h.push(3, 30, 3L)
        assertEquals(2, s.entries.size)
        assertEquals(2, s.entries[0].chapter)
        assertEquals(3, s.entries[1].chapter)
        assertEquals(1, h.stats().snapshot()["evicted"])
        assertEquals(ListStage.Degraded, h.stage())
    }

    @Test
    fun `zero chapter rejected as failed and stacks unchanged`() {
        val h = host()
        h.push(1, 10, 1L)
        val s = h.push(0, 20, 2L)
        assertEquals("entry invalid", s.reason)
        assertEquals(1, s.entries.size)
        assertEquals(ListStage.Failed, h.stage())
        assertEquals(1, h.stats().snapshot()["invalid"])
    }

    @Test
    fun `negative chapter rejected as failed`() {
        val h = host()
        h.push(-2, 20, 1L)
        assertEquals(ListStage.Failed, h.stage())
        assertFalse(h.state().hasCurrent)
    }

    @Test
    fun `negative percent clamped to zero`() {
        val h = host()
        val s = h.push(1, -3, 1L)
        assertEquals(0, h.current().percent)
        assertEquals(ListStage.Degraded, h.stage())
        assertTrue(s.hasCurrent)
    }

    @Test
    fun `reset returns empty stage and clears both stacks`() {
        val h = host()
        h.push(1, 10, 1L)
        h.push(2, 20, 2L)
        h.goBack()
        h.accept(ListEvent.Reset)
        assertEquals(ListStage.Empty, h.stage())
        assertEquals(0, h.state().entries.size)
        assertEquals(0, h.state().forwardCount)
    }

    @Test
    fun `stats count pushed back and forward`() {
        val h = host()
        h.push(1, 10, 1L)
        h.push(2, 20, 2L)
        h.goBack()
        h.goForward()
        val snap = h.stats().snapshot()
        assertEquals(2, snap["pushed"])
        assertEquals(1, snap["back"])
        assertEquals(1, snap["forward"])
    }

    @Test
    fun `back on single entry does nothing`() {
        val h = host()
        h.push(1, 10, 1L)
        val s = h.goBack()
        assertEquals(0, s.forwardCount)
        assertEquals(1, s.entries.size)
    }

    @Test
    fun `forward on empty forward stack does nothing`() {
        val h = host()
        h.push(1, 10, 1L)
        val s = h.goForward()
        assertEquals(0, s.forwardCount)
        assertEquals(1, h.current().chapter)
    }
}
