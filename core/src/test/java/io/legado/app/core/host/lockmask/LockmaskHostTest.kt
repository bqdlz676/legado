package io.legado.app.core.host.lockmask

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 擦除计划判定层单测：逐条对照判据，断言均为具体值——改坏行为即变红。
 */
class LockmaskHostTest {

    private fun sample(): List<MaskBlock> = listOf(
        MaskBlock(id = 1, kind = BlockKind.CIPHERTEXT, bytes = 16, dirty = false),
        MaskBlock(id = 2, kind = BlockKind.CIPHERTEXT, bytes = 16, dirty = true),
        MaskBlock(id = 3, kind = BlockKind.PLAINTEXT, bytes = 32, dirty = false),
        MaskBlock(id = 4, kind = BlockKind.PLAINTEXT, bytes = 32, dirty = true),
    )

    @Test
    fun `fresh host has empty plan marked all cleared`() {
        val h = LockmaskHost()
        assertEquals(LockmaskStage.Empty, h.stage)
        assertTrue(h.state.order.isEmpty())
        assertTrue(h.state.allCleared)
        assertEquals(MaskReason.EMPTY_PLAN, h.state.reason)
    }

    @Test
    fun `plan ready keeps four blocks and splits kinds`() {
        val h = LockmaskHost()
        h.dispatch(LockmaskEvent.PlanReady(sample()))
        assertEquals(LockmaskStage.Ready, h.stage)
        assertEquals(4, h.state.order.size)
        assertEquals(2, h.stats.ciphertextCount)
        assertEquals(2, h.stats.plaintextCount)
    }

    @Test
    fun `ciphertext blocks precede plaintext blocks`() {
        val h = LockmaskHost()
        h.dispatch(LockmaskEvent.PlanReady(sample()))
        val cipher = h.state.order.filter { it.kind == BlockKind.CIPHERTEXT }
        val plain = h.state.order.filter { it.kind == BlockKind.PLAINTEXT }
        assertEquals(2, cipher.size)
        assertEquals(2, plain.size)
        assertTrue(h.state.order.indexOf(cipher.last()) < h.state.order.indexOf(plain.first()))
    }

    @Test
    fun `dirty block goes first inside each kind`() {
        val h = LockmaskHost()
        h.dispatch(LockmaskEvent.PlanReady(sample()))
        assertEquals(2, h.state.order[0].id)
        assertEquals(1, h.state.order[1].id)
        assertEquals(4, h.state.order[2].id)
        assertEquals(3, h.state.order[3].id)
    }

    @Test
    fun `advance clears current block and moves index`() {
        val h = LockmaskHost()
        h.dispatch(LockmaskEvent.PlanReady(sample()))
        h.dispatch(LockmaskEvent.Advance)
        assertEquals(1, h.state.clearedCount)
        assertEquals(1, h.state.nextIndex)
        assertFalse(h.state.allCleared)
    }

    @Test
    fun `four advances finish the whole plan`() {
        val h = LockmaskHost()
        h.dispatch(LockmaskEvent.PlanReady(sample()))
        repeat(4) { h.dispatch(LockmaskEvent.Advance) }
        assertTrue(h.state.allCleared)
        assertEquals(4, h.state.clearedCount)
        assertEquals(4, h.stats.advanceCount)
    }

    @Test
    fun `advance after completion is rejected`() {
        val h = LockmaskHost()
        h.dispatch(LockmaskEvent.PlanReady(sample()))
        repeat(4) { h.dispatch(LockmaskEvent.Advance) }
        h.dispatch(LockmaskEvent.Advance)
        assertEquals(MaskReason.ADVANCE_EMPTY, h.state.reason)
        assertEquals(1, h.stats.rejectedCount)
    }

    @Test
    fun `empty plan ready stays empty`() {
        val h = LockmaskHost()
        h.dispatch(LockmaskEvent.PlanReady(emptyList()))
        assertEquals(LockmaskStage.Empty, h.stage)
        assertEquals(MaskReason.EMPTY_PLAN, h.state.reason)
    }

    @Test
    fun `zero byte block enters failed`() {
        val h = LockmaskHost()
        val bad = listOf(MaskBlock(id = 1, kind = BlockKind.CIPHERTEXT, bytes = 0, dirty = true))
        h.dispatch(LockmaskEvent.PlanReady(bad))
        assertEquals(LockmaskStage.Failed, h.stage)
        assertEquals(MaskReason.BAD_BYTES, h.state.reason)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `negative byte block enters failed`() {
        val h = LockmaskHost()
        val bad = listOf(MaskBlock(id = 1, kind = BlockKind.PLAINTEXT, bytes = -8, dirty = false))
        h.dispatch(LockmaskEvent.PlanReady(bad))
        assertEquals(LockmaskStage.Failed, h.stage)
    }

    @Test
    fun `duplicate id is rejected and old plan kept`() {
        val h = LockmaskHost()
        h.dispatch(LockmaskEvent.PlanReady(sample()))
        val dup = listOf(
            MaskBlock(id = 5, kind = BlockKind.CIPHERTEXT, bytes = 16, dirty = true),
            MaskBlock(id = 5, kind = BlockKind.PLAINTEXT, bytes = 16, dirty = false),
        )
        h.dispatch(LockmaskEvent.PlanReady(dup))
        assertEquals(MaskReason.DUPLICATE_ID, h.state.reason)
        assertEquals(4, h.state.order.size)
        assertEquals(LockmaskStage.Degraded, h.stage)
    }

    @Test
    fun `advance on empty plan rejected`() {
        val h = LockmaskHost()
        h.dispatch(LockmaskEvent.Advance)
        assertEquals(MaskReason.ADVANCE_EMPTY, h.state.reason)
        assertEquals(1, h.stats.rejectedCount)
    }

    @Test
    fun `one byte block is valid boundary`() {
        val h = LockmaskHost()
        val one = listOf(MaskBlock(id = 9, kind = BlockKind.CIPHERTEXT, bytes = 1, dirty = false))
        h.dispatch(LockmaskEvent.PlanReady(one))
        assertEquals(LockmaskStage.Ready, h.stage)
        assertEquals(1, h.state.order.size)
    }

    @Test
    fun `reset clears plan and progress`() {
        val h = LockmaskHost()
        h.dispatch(LockmaskEvent.PlanReady(sample()))
        h.dispatch(LockmaskEvent.Advance)
        h.dispatch(LockmaskEvent.Reset)
        assertEquals(LockmaskStage.Empty, h.stage)
        assertTrue(h.state.order.isEmpty())
        assertEquals(0, h.state.nextIndex)
        assertEquals(0, h.state.clearedCount)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = LockmaskHost()
        h.dispatch(LockmaskEvent.PlanReady(sample()))
        h.dispatch(LockmaskEvent.Advance)
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["advanceCount"])
        assertTrue(LockmaskStats.Empty.snapshot().values.all { it == 0 })
    }
}
