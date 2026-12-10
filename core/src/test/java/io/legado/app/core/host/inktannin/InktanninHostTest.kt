package io.legado.app.core.host.inktannin

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 单宁墨状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class InktanninHostTest {

    @Test
    fun `fresh host starts empty with zero depth and no greenish`() {
        val h = InktanninHost()
        assertEquals(InktanninStage.Empty, h.stage)
        assertEquals(0f, h.state.depth, 1e-4f)
        assertFalse(h.state.greenish)
    }

    @Test
    fun `set tannin seeds condition and lands ready`() {
        val h = InktanninHost()
        h.dispatch(InktanninEvent.SetTannin(45f))
        assertEquals(InktanninStage.Ready, h.stage)
        assertEquals(45f, h.state.spec.tanninG, 1e-4f)
    }

    @Test
    fun `standard tannin and ratio compute half depth without greenish`() {
        val h = InktanninHost()
        h.dispatch(InktanninEvent.SetTannin(45f))
        h.dispatch(InktanninEvent.SetMordant(0.5f))
        // 45/90×0.6 + 0.5×0.4 = 0.3 + 0.2 = 0.5，不判泛绿。
        assertEquals(0.5f, h.state.depth, 1e-4f)
        assertFalse(h.state.greenish)
        assertEquals(InktanninStage.Ready, h.stage)
    }

    @Test
    fun `tannin below zero clamps to zero and above ninety clamps to ninety`() {
        val h = InktanninHost()
        h.dispatch(InktanninEvent.SetTannin(-10f))
        assertEquals(0f, h.state.spec.tanninG, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        h.dispatch(InktanninEvent.SetTannin(120f))
        assertEquals(90f, h.state.spec.tanninG, 1e-4f)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `ratio below zero clamps to zero and above one clamps to one`() {
        val h = InktanninHost()
        h.dispatch(InktanninEvent.SetTannin(45f))
        h.dispatch(InktanninEvent.SetMordant(-0.5f))
        assertEquals(0f, h.state.spec.ironMordantRatio, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        h.dispatch(InktanninEvent.SetMordant(1.5f))
        assertEquals(1f, h.state.spec.ironMordantRatio, 1e-4f)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `ratio below two tenths marks greenish and degrades`() {
        val h = InktanninHost()
        h.dispatch(InktanninEvent.SetTannin(45f))
        h.dispatch(InktanninEvent.SetMordant(0.1f))
        assertTrue(h.state.greenish)
        assertEquals(1, h.stats.greenishCount)
        assertEquals(InktanninMark.GREENISH, h.lastMark)
        assertEquals(InktanninStage.Degraded, h.stage)
    }

    @Test
    fun `ratio exactly two tenths does not greenish`() {
        val h = InktanninHost()
        h.dispatch(InktanninEvent.SetTannin(45f))
        h.dispatch(InktanninEvent.SetMordant(0.2f))
        // 闸门严格小于，恰为 0.2 不判泛绿。
        assertFalse(h.state.greenish)
        assertEquals(InktanninMark.PLAIN, h.lastMark)
    }

    @Test
    fun `max tannin and full ratio yield full depth`() {
        val h = InktanninHost()
        h.dispatch(InktanninEvent.SetTannin(90f))
        h.dispatch(InktanninEvent.SetMordant(1f))
        assertEquals(1f, h.state.depth, 1e-4f)
        assertFalse(h.state.greenish)
    }

    @Test
    fun `repeating same tannin and ratio is idempotent`() {
        val h = InktanninHost()
        h.dispatch(InktanninEvent.SetTannin(45f))
        h.dispatch(InktanninEvent.SetMordant(0.5f))
        h.dispatch(InktanninEvent.SetTannin(45f))
        h.dispatch(InktanninEvent.SetMordant(0.5f))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(InktanninMark.IDEMPOTENT, h.lastMark)
        assertEquals(0.5f, h.state.depth, 1e-4f)
    }

    @Test
    fun `set mordant before tannin is rejected and stays empty`() {
        val h = InktanninHost()
        h.dispatch(InktanninEvent.SetMordant(0.5f))
        assertEquals(InktanninStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InktanninMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite tannin enters failed and later events are rejected`() {
        val h = InktanninHost()
        h.dispatch(InktanninEvent.SetTannin(Float.NaN))
        assertEquals(InktanninStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(InktanninEvent.SetMordant(0.5f))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InktanninMark.REJECTED, h.lastMark)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = InktanninHost()
        h.dispatch(InktanninEvent.SetTannin(45f))
        h.dispatch(InktanninEvent.SetMordant(0.5f))
        h.dispatch(InktanninEvent.Reset)
        assertEquals(InktanninStage.Empty, h.stage)
        assertEquals(0f, h.state.depth, 1e-4f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `clamped tannin recomputes depth from clamped value`() {
        val h = InktanninHost()
        h.dispatch(InktanninEvent.SetTannin(200f))
        h.dispatch(InktanninEvent.SetMordant(0.5f))
        // 单宁钳到 90：1×0.6 + 0.5×0.4 = 0.8。
        assertEquals(90f, h.state.spec.tanninG, 1e-4f)
        assertEquals(0.8f, h.state.depth, 1e-4f)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = InktanninHost()
        h.dispatch(InktanninEvent.SetTannin(120f))
        h.dispatch(InktanninEvent.SetTannin(120f))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = InktanninStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `failed reason names tannin field`() {
        val h = InktanninHost()
        h.dispatch(InktanninEvent.SetTannin(Float.NaN))
        assertTrue(h.reason!!.contains("单宁量"))
    }

    @Test
    fun `failed reason names mordant field`() {
        val h = InktanninHost()
        h.dispatch(InktanninEvent.SetTannin(45f))
        h.dispatch(InktanninEvent.SetMordant(Float.NaN))
        assertTrue(h.reason!!.contains("铁媒比"))
    }

    @Test
    fun `reset after failed clears reason and mark`() {
        val h = InktanninHost()
        h.dispatch(InktanninEvent.SetTannin(Float.POSITIVE_INFINITY))
        h.dispatch(InktanninEvent.Reset)
        assertEquals(InktanninStage.Empty, h.stage)
        assertEquals(null, h.reason)
        assertEquals(InktanninMark.PLAIN, h.lastMark)
    }
}
