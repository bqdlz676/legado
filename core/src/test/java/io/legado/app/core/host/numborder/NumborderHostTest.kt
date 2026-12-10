package io.legado.app.core.host.numborder

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 排序边界单测：逐条对照派单判据，断言比较码、插入位置与重排标记均为具体值——
 * 改坏同键分组或倒挂判定即变红。
 */
class NumborderHostTest {

    private fun host() = NumborderHost()

    @Test
    fun `first entry lands at zero with none relation`() {
        val h = host()
        val s = h.place(5, 30, 1L)
        assertEquals(0, s.insertIndex)
        assertEquals(0, s.relationCode)
        assertFalse(s.needReorder)
        assertEquals(0, s.neighborNumber)
        assertEquals(0, s.neighborKey)
        assertEquals(0, s.existingCount)
        assertEquals(1, h.registeredCount())
        assertEquals(BorderStage.Ready, h.stage())
    }

    @Test
    fun `higher key appends after predecessor`() {
        val h = host()
        h.place(1, 10, 1L)
        val s = h.place(2, 20, 1L)
        assertEquals(1, s.insertIndex)
        assertEquals(1, s.relationCode)
        assertEquals(1, s.neighborNumber)
        assertEquals(10, s.neighborKey)
        assertFalse(s.needReorder)
    }

    @Test
    fun `lower key inserts before all`() {
        val h = host()
        h.place(2, 20, 1L)
        val s = h.place(1, 10, 1L)
        assertEquals(0, s.insertIndex)
        assertEquals(-1, s.relationCode)
        assertEquals(0, s.neighborNumber)
    }

    @Test
    fun `equal key kept in ascending number order`() {
        val h = host()
        h.place(1, 10, 1L)
        val s = h.place(2, 10, 1L)
        assertEquals(1, s.insertIndex)
        assertEquals(0, s.relationCode)
        assertFalse(s.needReorder)
        assertEquals(1, s.neighborNumber)
    }

    @Test
    fun `equal key reversed number flagged reorder`() {
        val h = host()
        h.place(2, 10, 1L)
        val s = h.place(1, 10, 1L)
        assertTrue(s.needReorder)
        assertEquals(0, s.insertIndex)
        assertEquals(0, s.neighborNumber)
        assertEquals(BorderStage.Degraded, h.stage())
    }

    @Test
    fun `negative number rejected as failed`() {
        val h = host()
        val s = h.place(-1, 10, 1L)
        assertEquals("number or key invalid", s.reason)
        assertEquals(BorderStage.Failed, h.stage())
        assertEquals(1L, h.stats().snapshot()["invalid"])
    }

    @Test
    fun `negative key rejected as failed`() {
        val h = host()
        h.place(1, -5, 1L)
        assertEquals(BorderStage.Failed, h.stage())
    }

    @Test
    fun `reset clears registry and empty stage`() {
        val h = host()
        h.place(1, 10, 1L)
        h.place(2, 20, 1L)
        h.accept(BorderEvent.Reset)
        assertEquals(0, h.registeredCount())
        assertEquals(BorderStage.Empty, h.stage())
    }

    @Test
    fun `middle key inserts between neighbors`() {
        val h = host()
        h.place(1, 10, 1L)
        h.place(2, 30, 1L)
        val s = h.place(3, 20, 1L)
        assertEquals(1, s.insertIndex)
        assertEquals(1, s.relationCode)
        assertEquals(1, s.neighborNumber)
        assertEquals(10, s.neighborKey)
    }

    @Test
    fun `three entries stay registered`() {
        val h = host()
        h.place(1, 10, 1L)
        h.place(2, 30, 1L)
        h.place(3, 20, 1L)
        assertEquals(3, h.registeredCount())
    }

    @Test
    fun `third equal key splits group and reorders`() {
        val h = host()
        h.place(1, 10, 1L)
        h.place(3, 10, 1L)
        val s = h.place(2, 10, 1L)
        assertTrue(s.needReorder)
        assertEquals(1, s.insertIndex)
        assertEquals(1, s.neighborNumber)
    }

    @Test
    fun `big list insert position by key`() {
        val h = host()
        h.place(1, 5, 1L)
        h.place(2, 15, 1L)
        h.place(3, 25, 1L)
        h.place(4, 35, 1L)
        val s = h.place(5, 20, 1L)
        assertEquals(2, s.insertIndex)
        assertEquals(2, s.neighborNumber)
        assertEquals(15, s.neighborKey)
    }

    @Test
    fun `existing count counts before insertion`() {
        val h = host()
        h.place(1, 10, 1L)
        val s = h.place(2, 20, 1L)
        assertEquals(1, s.existingCount)
    }

    @Test
    fun `stats count placed tie reorder invalid and stamp`() {
        val h = host()
        h.place(1, 10, 1700000000001L)
        h.place(2, 10, 1700000000002L)
        h.place(2, 20, 1700000000003L)
        h.place(1, 20, 1700000000004L)
        h.place(-1, 5, 1700000000005L)
        val snap = h.stats().snapshot()
        assertEquals(5, snap["placed"])
        assertEquals(1, snap["tie"])
        assertEquals(1, snap["reorder"])
        assertEquals(1, snap["invalid"])
        assertEquals(1700000000005L, snap["lastStamp"])
    }
}
