package io.legado.app.core.host.readingrefectorium

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 阅读修习食堂状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ReadingrefectoriumHostTest {

    @Test
    fun `fresh host starts empty with zero supply and no jam`() {
        val h = ReadingrefectoriumHost()
        assertEquals(ReadingrefectoriumStage.Empty, h.stage)
        assertEquals(0f, h.state.supply, 1e-4f)
        assertFalse(h.state.jammed)
    }

    @Test
    fun `set tables seeds condition and lands ready`() {
        val h = ReadingrefectoriumHost()
        h.dispatch(ReadingrefectoriumEvent.SetTables(10))
        assertEquals(ReadingrefectoriumStage.Ready, h.stage)
        assertEquals(10, h.state.spec.longTableCount)
    }

    @Test
    fun `standard tables and hatches compute half supply without jam`() {
        val h = ReadingrefectoriumHost()
        h.dispatch(ReadingrefectoriumEvent.SetTables(10))
        h.dispatch(ReadingrefectoriumEvent.SetHatches(5))
        // 10/20×0.5 + 5/10×0.5 = 0.25 + 0.25 = 0.5；桌口比 2 不拥塞。
        assertEquals(0.5f, h.state.supply, 1e-4f)
        assertFalse(h.state.jammed)
        assertEquals(ReadingrefectoriumStage.Ready, h.stage)
    }

    @Test
    fun `tables below one clamps to one and above twenty clamps to twenty`() {
        val h = ReadingrefectoriumHost()
        h.dispatch(ReadingrefectoriumEvent.SetTables(0))
        assertEquals(1, h.state.spec.longTableCount)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ReadingrefectoriumMark.CLAMPED, h.lastMark)
        h.dispatch(ReadingrefectoriumEvent.SetTables(30))
        assertEquals(20, h.state.spec.longTableCount)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `hatches below one clamps to one and above ten clamps to ten`() {
        val h = ReadingrefectoriumHost()
        h.dispatch(ReadingrefectoriumEvent.SetTables(10))
        h.dispatch(ReadingrefectoriumEvent.SetHatches(0))
        assertEquals(1, h.state.spec.pickupHatchCount)
        assertEquals(1, h.stats.clampedCount)
        h.dispatch(ReadingrefectoriumEvent.SetHatches(20))
        assertEquals(10, h.state.spec.pickupHatchCount)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `ratio above four marks jammed and degrades`() {
        val h = ReadingrefectoriumHost()
        h.dispatch(ReadingrefectoriumEvent.SetTables(20))
        h.dispatch(ReadingrefectoriumEvent.SetHatches(4))
        // 20/4 = 5，严格大于 4，判拥塞。
        assertTrue(h.state.jammed)
        assertEquals(1, h.stats.jammedCount)
        assertEquals(ReadingrefectoriumMark.JAMMED, h.lastMark)
        assertEquals(ReadingrefectoriumStage.Degraded, h.stage)
    }

    @Test
    fun `tables reseat after jam does not double count jammed`() {
        val h = ReadingrefectoriumHost()
        h.dispatch(ReadingrefectoriumEvent.SetTables(20))
        h.dispatch(ReadingrefectoriumEvent.SetHatches(4))
        assertEquals(1, h.stats.jammedCount)
        // 长桌重设：拥塞持续，计数不再增加。
        h.dispatch(ReadingrefectoriumEvent.SetTables(18))
        assertEquals(1, h.stats.jammedCount)
        assertTrue(h.state.jammed)
    }

    @Test
    fun `ratio exactly four does not jam`() {
        val h = ReadingrefectoriumHost()
        h.dispatch(ReadingrefectoriumEvent.SetTables(12))
        h.dispatch(ReadingrefectoriumEvent.SetHatches(3))
        // 12/3 = 4，闸门严格大于，不判拥塞。
        assertFalse(h.state.jammed)
        assertEquals(ReadingrefectoriumMark.PLAIN, h.lastMark)
    }

    @Test
    fun `max tables and hatches yield full supply`() {
        val h = ReadingrefectoriumHost()
        h.dispatch(ReadingrefectoriumEvent.SetTables(20))
        h.dispatch(ReadingrefectoriumEvent.SetHatches(10))
        assertEquals(1f, h.state.supply, 1e-4f)
        assertFalse(h.state.jammed)
    }

    @Test
    fun `repeating same tables and hatches is idempotent`() {
        val h = ReadingrefectoriumHost()
        h.dispatch(ReadingrefectoriumEvent.SetTables(10))
        h.dispatch(ReadingrefectoriumEvent.SetHatches(5))
        h.dispatch(ReadingrefectoriumEvent.SetTables(10))
        h.dispatch(ReadingrefectoriumEvent.SetHatches(5))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(ReadingrefectoriumMark.IDEMPOTENT, h.lastMark)
        assertEquals(0.5f, h.state.supply, 1e-4f)
    }

    @Test
    fun `set hatches before tables is rejected and stays empty`() {
        val h = ReadingrefectoriumHost()
        h.dispatch(ReadingrefectoriumEvent.SetHatches(5))
        assertEquals(ReadingrefectoriumStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ReadingrefectoriumMark.REJECTED, h.lastMark)
    }

    @Test
    fun `tables alone does not jam before hatches are known`() {
        val h = ReadingrefectoriumHost()
        h.dispatch(ReadingrefectoriumEvent.SetTables(20))
        assertFalse(h.state.jammed)
        assertEquals(ReadingrefectoriumStage.Ready, h.stage)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ReadingrefectoriumHost()
        h.dispatch(ReadingrefectoriumEvent.SetTables(10))
        h.dispatch(ReadingrefectoriumEvent.SetHatches(5))
        h.dispatch(ReadingrefectoriumEvent.Reset)
        assertEquals(ReadingrefectoriumStage.Empty, h.stage)
        assertEquals(0f, h.state.supply, 1e-4f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `clamped tables recompute supply from clamped value`() {
        val h = ReadingrefectoriumHost()
        h.dispatch(ReadingrefectoriumEvent.SetTables(30))
        h.dispatch(ReadingrefectoriumEvent.SetHatches(5))
        // 长桌钳到 20：1×0.5 + 0.5×0.5 = 0.75。
        assertEquals(20, h.state.spec.longTableCount)
        assertEquals(0.75f, h.state.supply, 1e-4f)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = ReadingrefectoriumHost()
        h.dispatch(ReadingrefectoriumEvent.SetTables(30))
        h.dispatch(ReadingrefectoriumEvent.SetTables(30))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = ReadingrefectoriumStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    // 主路径：设长桌 + 设取书口两条合规事件各计一次成功，successCount=2。
    @Test
    fun `success count accumulates on accepted events`() {
        val h = ReadingrefectoriumHost()
        h.dispatch(ReadingrefectoriumEvent.SetTables(10))
        h.dispatch(ReadingrefectoriumEvent.SetHatches(5))
        assertEquals(2, h.stats.successCount)
    }

    // 边界：只设满幅长桌 20、取书口未设取 0，补给 = 20/20×0.5 + 0/10×0.5 = 0.5；取书口未设前不判拥塞。
    @Test
    fun `tables only blends zero hatch part`() {
        val h = ReadingrefectoriumHost()
        h.dispatch(ReadingrefectoriumEvent.SetTables(20))
        assertEquals(0.5f, h.state.supply, 1e-4f)
        assertFalse(h.state.jammed)
    }
}
