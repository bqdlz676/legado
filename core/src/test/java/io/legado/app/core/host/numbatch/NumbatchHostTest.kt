package io.legado.app.core.host.numbatch

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 分批单测：逐条对照派单判据，断言批数、末批个数与补齐缺口均为具体值——
 * 改坏向上取整或缺口公式即变红。
 */
class NumbatchHostTest {

    private fun host() = NumbatchHost()

    @Test
    fun `ten in five batches two full`() {
        val h = host()
        val s = h.split(1, 10, 5, 1L)
        assertEquals(2, s.batches)
        assertEquals(5, s.lastBatchCount)
        assertFalse(s.needFill)
        assertEquals(0, s.fillCount)
        assertEquals(10, s.endNumber)
        assertEquals(BatchStage.Ready, h.stage())
    }

    @Test
    fun `twelve in five leaves short last batch`() {
        val h = host()
        val s = h.split(1, 12, 5, 1L)
        assertEquals(3, s.batches)
        assertEquals(2, s.lastBatchCount)
        assertTrue(s.needFill)
        assertEquals(3, s.fillCount)
        assertEquals(12, s.endNumber)
        assertEquals(BatchStage.Degraded, h.stage())
    }

    @Test
    fun `single item in batch of five needs four fill`() {
        val h = host()
        val s = h.split(1, 1, 5, 1L)
        assertEquals(1, s.batches)
        assertEquals(1, s.lastBatchCount)
        assertEquals(4, s.fillCount)
    }

    @Test
    fun `twenty five in five divides evenly`() {
        val h = host()
        val s = h.split(1, 25, 5, 1L)
        assertEquals(5, s.batches)
        assertEquals(5, s.lastBatchCount)
        assertFalse(s.needFill)
    }

    @Test
    fun `seven in three leaves one in last`() {
        val h = host()
        val s = h.split(1, 7, 3, 1L)
        assertEquals(3, s.batches)
        assertEquals(1, s.lastBatchCount)
        assertEquals(2, s.fillCount)
    }

    @Test
    fun `start at hundred end number`() {
        val h = host()
        val s = h.split(100, 10, 4, 1L)
        assertEquals(109, s.endNumber)
        assertEquals(3, s.batches)
        assertEquals(2, s.lastBatchCount)
        assertEquals(2, s.fillCount)
    }

    @Test
    fun `zero batch size rejected as failed`() {
        val h = host()
        val s = h.split(1, 10, 0, 1L)
        assertEquals("batch size or start number invalid", s.reason)
        assertEquals(BatchStage.Failed, h.stage())
        assertEquals(1, h.stats().snapshot()["invalid"])
    }

    @Test
    fun `negative batch size rejected as failed`() {
        val h = host()
        h.split(1, 10, -1, 1L)
        assertEquals(BatchStage.Failed, h.stage())
    }

    @Test
    fun `zero total rejected as empty`() {
        val h = host()
        val s = h.split(1, 0, 5, 1L)
        assertEquals("total count empty", s.reason)
        assertEquals(BatchStage.Empty, h.stage())
        assertEquals(1, h.stats().snapshot()["empty"])
    }

    @Test
    fun `negative total rejected as empty`() {
        val h = host()
        h.split(1, -3, 5, 1L)
        assertEquals(BatchStage.Empty, h.stage())
    }

    @Test
    fun `negative start number rejected as failed`() {
        val h = host()
        h.split(-1, 10, 5, 1L)
        assertEquals(BatchStage.Failed, h.stage())
    }

    @Test
    fun `reset returns empty stage`() {
        val h = host()
        h.split(1, 10, 5, 1L)
        h.accept(BatchEvent.Reset)
        assertEquals(BatchStage.Empty, h.stage())
    }

    @Test
    fun `six in one batch of six full`() {
        val h = host()
        val s = h.split(1, 6, 6, 1L)
        assertEquals(1, s.batches)
        assertEquals(6, s.lastBatchCount)
        assertFalse(s.needFill)
        assertEquals(0, s.fillCount)
    }

    @Test
    fun `thousand in seven leaves six in last`() {
        val h = host()
        val s = h.split(1, 1000, 7, 1L)
        assertEquals(143, s.batches)
        assertEquals(6, s.lastBatchCount)
        assertEquals(1, s.fillCount)
        assertTrue(s.needFill)
    }

    @Test
    fun `stats count split short invalid empty and stamp`() {
        val h = host()
        h.split(1, 10, 5, 1700000000001L)
        h.split(1, 12, 5, 1700000000002L)
        h.split(1, 10, 0, 1700000000003L)
        h.split(1, 0, 5, 1700000000004L)
        val snap = h.stats().snapshot()
        assertEquals(4, snap["split"])
        assertEquals(1, snap["short"])
        assertEquals(1, snap["invalid"])
        assertEquals(1, snap["empty"])
        assertEquals(1700000000004L, snap["lastStamp"])
    }
}
