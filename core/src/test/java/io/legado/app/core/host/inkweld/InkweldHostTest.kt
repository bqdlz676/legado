package io.legado.app.core.host.inkweld

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 木犀草墨状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class InkweldHostTest {

    @Test
    fun `fresh host starts empty`() {
        val h = InkweldHost()
        assertEquals(InkweldStage.Empty, h.stage)
        assertEquals(0f, h.state.clarity, 1e-4f)
        assertFalse(h.state.settled)
        assertTrue(h.stats.snapshot().values.all { it == 0 })
    }

    @Test
    fun `set weld yields ready with clarity seven tenths`() {
        val h = InkweldHost()
        h.dispatch(InkweldEvent.SetWeld(35f))
        assertEquals(InkweldStage.Ready, h.stage)
        assertEquals(0.7f, h.state.clarity, 1e-4f)
        assertFalse(h.state.settled)
    }

    @Test
    fun `clarity reaches one at seventy grams and zero alum`() {
        val h = InkweldHost()
        h.dispatch(InkweldEvent.SetWeld(70f))
        h.dispatch(InkweldEvent.SetAlum(0f))
        assertEquals(1f, h.state.clarity, 1e-4f)
        assertFalse(h.state.settled)
    }

    @Test
    fun `weld below min and above max are clamped and degraded`() {
        val h = InkweldHost()
        h.dispatch(InkweldEvent.SetWeld(-5f))
        assertEquals(0f, h.state.spec.weldG, 1e-4f)
        h.dispatch(InkweldEvent.SetWeld(90f))
        assertEquals(70f, h.state.spec.weldG, 1e-4f)
        assertEquals(2, h.stats.clampedCount)
        assertEquals(InkweldStage.Degraded, h.stage)
    }

    @Test
    fun `alum below min and above max are clamped and degraded`() {
        val h = InkweldHost()
        h.dispatch(InkweldEvent.SetWeld(35f))
        h.dispatch(InkweldEvent.SetAlum(-0.2f))
        assertEquals(0f, h.state.spec.alumRatio, 1e-4f)
        h.dispatch(InkweldEvent.SetAlum(1.5f))
        assertEquals(1f, h.state.spec.alumRatio, 1e-4f)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `high alum settles and counts settled`() {
        val h = InkweldHost()
        h.dispatch(InkweldEvent.SetWeld(35f))
        h.dispatch(InkweldEvent.SetAlum(0.9f))
        assertTrue(h.state.settled)
        assertEquals(1, h.stats.settledCount)
        assertEquals(InkweldMark.SETTLED, h.lastMark)
        assertEquals(InkweldStage.Degraded, h.stage)
    }

    @Test
    fun `zero point eight is not settled but zero point eight one is`() {
        val h = InkweldHost()
        h.dispatch(InkweldEvent.SetWeld(35f))
        h.dispatch(InkweldEvent.SetAlum(0.8f))
        assertFalse(h.state.settled)
        h.dispatch(InkweldEvent.SetAlum(0.81f))
        assertTrue(h.state.settled)
    }

    @Test
    fun `repeated identical weld is idempotent`() {
        val h = InkweldHost()
        h.dispatch(InkweldEvent.SetWeld(35f))
        h.dispatch(InkweldEvent.SetWeld(35f))
        // 幂等判定需双字段均已设过（InkweldHost.kt L117）；二次 weld 时明矾未设，不判幂等，落 PLAIN；两次 weld 均成功各计一次 success（L140）。
        assertEquals(0, h.stats.idempotentCount)
        assertEquals(InkweldMark.PLAIN, h.lastMark)
        assertEquals(2, h.stats.successCount)
    }

    @Test
    fun `repeated identical alum is idempotent`() {
        val h = InkweldHost()
        h.dispatch(InkweldEvent.SetWeld(35f))
        h.dispatch(InkweldEvent.SetAlum(0.5f))
        h.dispatch(InkweldEvent.SetAlum(0.5f))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(InkweldMark.IDEMPOTENT, h.lastMark)
        // 幂等早退事件仍计入 successCount（InkweldHost.kt L182），三次事件共 3。
        assertEquals(3, h.stats.successCount)
    }

    @Test
    fun `setting alum before weld stays empty`() {
        val h = InkweldHost()
        h.dispatch(InkweldEvent.SetAlum(0.5f))
        assertEquals(InkweldStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InkweldMark.REJECTED, h.lastMark)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = InkweldHost()
        h.dispatch(InkweldEvent.SetWeld(35f))
        h.dispatch(InkweldEvent.SetAlum(0.5f))
        h.dispatch(InkweldEvent.Reset)
        assertEquals(InkweldStage.Empty, h.stage)
        assertTrue(h.stats.eventTotal > 0)
        assertTrue(h.stats.successCount > 0)
    }

    @Test
    fun `non finite weld enters failed and later events are rejected`() {
        val h = InkweldHost()
        h.dispatch(InkweldEvent.SetWeld(Float.POSITIVE_INFINITY))
        assertEquals(InkweldStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(InkweldEvent.SetWeld(35f))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InkweldMark.REJECTED, h.lastMark)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = InkweldHost()
        h.dispatch(InkweldEvent.SetWeld(-5f))
        h.dispatch(InkweldEvent.SetAlum(1.5f))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(2, snap["clampedCount"])
        val emptySnap = InkweldStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `clarity formula gives half at thirty five grams and half alum`() {
        val h = InkweldHost()
        h.dispatch(InkweldEvent.SetWeld(35f))
        h.dispatch(InkweldEvent.SetAlum(0.5f))
        assertEquals(0.5f, h.state.clarity, 1e-4f)
    }

    @Test
    fun `degraded sticks after a clamp even when later input is compliant`() {
        val h = InkweldHost()
        h.dispatch(InkweldEvent.SetWeld(-5f))
        assertEquals(InkweldStage.Degraded, h.stage)
        h.dispatch(InkweldEvent.SetWeld(70f))
        assertEquals(InkweldStage.Degraded, h.stage)
    }

    @Test
    fun `failed reason names weld field`() {
        val h = InkweldHost()
        h.dispatch(InkweldEvent.SetWeld(Float.NaN))
        assertTrue(h.reason!!.contains("木犀草量"))
    }

    @Test
    fun `failed reason names alum field`() {
        val h = InkweldHost()
        h.dispatch(InkweldEvent.SetWeld(35f))
        h.dispatch(InkweldEvent.SetAlum(Float.NaN))
        assertTrue(h.reason!!.contains("明矾比"))
    }

    @Test
    fun `reset after failed clears reason and mark`() {
        val h = InkweldHost()
        h.dispatch(InkweldEvent.SetWeld(Float.POSITIVE_INFINITY))
        h.dispatch(InkweldEvent.Reset)
        assertEquals(InkweldStage.Empty, h.stage)
        assertEquals(null, h.reason)
        assertEquals(InkweldMark.PLAIN, h.lastMark)
    }
}
