package io.legado.app.core.host.readinghorreum

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 阅读谷仓状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ReadinghorreumHostTest {

    @Test
    fun `fresh host starts empty with zero dryness and no mould`() {
        val h = ReadinghorreumHost()
        assertEquals(ReadinghorreumStage.Empty, h.stage)
        assertEquals(0f, h.state.dryness, 1e-4f)
        assertFalse(h.state.mouldy)
    }

    @Test
    fun `set bays seeds condition and lands ready`() {
        val h = ReadinghorreumHost()
        h.dispatch(ReadinghorreumEvent.SetBays(6))
        assertEquals(ReadinghorreumStage.Ready, h.stage)
        assertEquals(6, h.state.spec.bayCount)
    }

    @Test
    fun `standard bays and vents compute expected dryness without mould`() {
        val h = ReadinghorreumHost()
        h.dispatch(ReadinghorreumEvent.SetBays(6))
        h.dispatch(ReadinghorreumEvent.SetVents(8))
        // 6/12×0.4 + 8/16×0.6 = 0.2 + 0.3 = 0.5，气窗 8 不判霉变。
        assertEquals(0.5f, h.state.dryness, 1e-4f)
        assertFalse(h.state.mouldy)
        assertEquals(ReadinghorreumStage.Ready, h.stage)
    }

    @Test
    fun `bays below one clamp to one and above twelve clamp to twelve`() {
        val h = ReadinghorreumHost()
        h.dispatch(ReadinghorreumEvent.SetBays(0))
        assertEquals(1, h.state.spec.bayCount)
        assertEquals(1, h.stats.clampedCount)
        h.dispatch(ReadinghorreumEvent.SetBays(20))
        assertEquals(12, h.state.spec.bayCount)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `vents below zero clamp to zero and above sixteen clamp to sixteen`() {
        val h = ReadinghorreumHost()
        h.dispatch(ReadinghorreumEvent.SetBays(6))
        h.dispatch(ReadinghorreumEvent.SetVents(-1))
        assertEquals(0, h.state.spec.ventCount)
        assertEquals(1, h.stats.clampedCount)
        h.dispatch(ReadinghorreumEvent.SetVents(24))
        assertEquals(16, h.state.spec.ventCount)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `vents below three mark mouldy and degrades`() {
        val h = ReadinghorreumHost()
        h.dispatch(ReadinghorreumEvent.SetBays(6))
        h.dispatch(ReadinghorreumEvent.SetVents(2))
        assertTrue(h.state.mouldy)
        assertEquals(1, h.stats.mouldyCount)
        assertEquals(ReadinghorreumMark.MOULDY, h.lastMark)
        assertEquals(ReadinghorreumStage.Degraded, h.stage)
    }

    @Test
    fun `vents exactly three does not mould`() {
        val h = ReadinghorreumHost()
        h.dispatch(ReadinghorreumEvent.SetBays(6))
        h.dispatch(ReadinghorreumEvent.SetVents(3))
        assertFalse(h.state.mouldy)
        assertEquals(ReadinghorreumMark.PLAIN, h.lastMark)
    }

    @Test
    fun `max bays and vents yield full dryness`() {
        val h = ReadinghorreumHost()
        h.dispatch(ReadinghorreumEvent.SetBays(12))
        h.dispatch(ReadinghorreumEvent.SetVents(16))
        assertEquals(1f, h.state.dryness, 1e-4f)
        assertFalse(h.state.mouldy)
    }

    @Test
    fun `repeating same bays and vents is idempotent`() {
        val h = ReadinghorreumHost()
        h.dispatch(ReadinghorreumEvent.SetBays(6))
        h.dispatch(ReadinghorreumEvent.SetVents(8))
        h.dispatch(ReadinghorreumEvent.SetBays(6))
        h.dispatch(ReadinghorreumEvent.SetVents(8))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(ReadinghorreumMark.IDEMPOTENT, h.lastMark)
        assertEquals(0.5f, h.state.dryness, 1e-4f)
    }

    @Test
    fun `set vents before bays is rejected and stays empty`() {
        val h = ReadinghorreumHost()
        h.dispatch(ReadinghorreumEvent.SetVents(8))
        assertEquals(ReadinghorreumStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ReadinghorreumMark.REJECTED, h.lastMark)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ReadinghorreumHost()
        h.dispatch(ReadinghorreumEvent.SetBays(6))
        h.dispatch(ReadinghorreumEvent.SetVents(8))
        h.dispatch(ReadinghorreumEvent.Reset)
        assertEquals(ReadinghorreumStage.Empty, h.stage)
        assertEquals(0f, h.state.dryness, 1e-4f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `minimum bays and zero vents give low dryness and stay mouldy`() {
        val h = ReadinghorreumHost()
        h.dispatch(ReadinghorreumEvent.SetBays(1))
        h.dispatch(ReadinghorreumEvent.SetVents(0))
        // 1/12×0.4 + 0 = 0.0333，气窗 0 判霉变。
        assertEquals(0.0333f, h.state.dryness, 1e-4f)
        assertTrue(h.state.mouldy)
        assertEquals(ReadinghorreumStage.Degraded, h.stage)
    }

    @Test
    fun `two clamped vents above sixteen count clamped twice`() {
        val h = ReadinghorreumHost()
        h.dispatch(ReadinghorreumEvent.SetBays(6))
        h.dispatch(ReadinghorreumEvent.SetVents(24))
        h.dispatch(ReadinghorreumEvent.SetVents(30))
        assertEquals(16, h.state.spec.ventCount)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = ReadinghorreumHost()
        h.dispatch(ReadinghorreumEvent.SetBays(0))
        h.dispatch(ReadinghorreumEvent.SetBays(0))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = ReadinghorreumStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }
}
