package io.legado.app.core.host.inksaffron

import io.legado.app.core.host.inksaffron.InksaffronEvent
import io.legado.app.core.host.inksaffron.InksaffronHost
import io.legado.app.core.host.inksaffron.InksaffronMark
import io.legado.app.core.host.inksaffron.InksaffronStage
import io.legado.app.core.host.inksaffron.InksaffronStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 番红花状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class InksaffronHostTest {

    @Test
    fun `fresh host is empty with zero golden`() {
        val h = InksaffronHost()
        assertEquals(InksaffronStage.Empty, h.stage)
        assertEquals(0f, h.state.golden, 1e-6f)
        assertEquals(false, h.state.browned)
    }

    @Test
    fun `set normal ratio lands ready`() {
        val h = InksaffronHost()
        h.dispatch(InksaffronEvent.SetRatio(0.5f))
        assertEquals(InksaffronStage.Ready, h.stage)
        assertEquals(0.5f, h.state.spec.threadRatio, 1e-6f)
    }

    @Test
    fun `ratio below lower bound clamps to zero`() {
        val h = InksaffronHost()
        h.dispatch(InksaffronEvent.SetRatio(-0.2f))
        assertEquals(0f, h.state.spec.threadRatio, 1e-6f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(InksaffronMark.CLAMPED, h.lastMark)
        assertEquals(InksaffronStage.Degraded, h.stage)
    }

    @Test
    fun `ratio above upper bound clamps to one`() {
        val h = InksaffronHost()
        h.dispatch(InksaffronEvent.SetRatio(1.4f))
        assertEquals(1f, h.state.spec.threadRatio, 1e-6f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `temp below lower bound clamps to thirty`() {
        val h = InksaffronHost()
        h.dispatch(InksaffronEvent.SetRatio(0.5f))
        h.dispatch(InksaffronEvent.SetTemp(10))
        assertEquals(30, h.state.spec.steepTempC)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `temp above upper bound clamps to hundred`() {
        val h = InksaffronHost()
        h.dispatch(InksaffronEvent.SetRatio(0.5f))
        h.dispatch(InksaffronEvent.SetTemp(120))
        assertEquals(100, h.state.spec.steepTempC)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `temp above eighty five marks browned`() {
        val h = InksaffronHost()
        h.dispatch(InksaffronEvent.SetRatio(0.5f))
        h.dispatch(InksaffronEvent.SetTemp(86))
        assertEquals(true, h.state.browned)
        assertEquals(1, h.stats.brownedCount)
        assertEquals(InksaffronMark.BROWNED, h.lastMark)
        assertEquals(InksaffronStage.Degraded, h.stage)
    }

    @Test
    fun `temp equal eighty five does not mark browned`() {
        val h = InksaffronHost()
        h.dispatch(InksaffronEvent.SetRatio(0.5f))
        h.dispatch(InksaffronEvent.SetTemp(85))
        assertEquals(false, h.state.browned)
        assertEquals(0, h.stats.brownedCount)
    }

    @Test
    fun `full extent yields golden one`() {
        val h = InksaffronHost()
        h.dispatch(InksaffronEvent.SetRatio(1f))
        h.dispatch(InksaffronEvent.SetTemp(30))
        assertEquals(1f, h.state.golden, 1e-6f)
    }

    @Test
    fun `no saffron at boiling yields golden zero`() {
        val h = InksaffronHost()
        h.dispatch(InksaffronEvent.SetRatio(0f))
        h.dispatch(InksaffronEvent.SetTemp(100))
        assertEquals(0f, h.state.golden, 1e-6f)
    }

    @Test
    fun `half extent yields golden half`() {
        val h = InksaffronHost()
        h.dispatch(InksaffronEvent.SetRatio(0.5f))
        h.dispatch(InksaffronEvent.SetTemp(65))
        assertEquals(0.5f, h.state.golden, 1e-6f)
    }

    @Test
    fun `repeated same ratio and temp counts idempotent`() {
        val h = InksaffronHost()
        h.dispatch(InksaffronEvent.SetRatio(0.6f))
        h.dispatch(InksaffronEvent.SetTemp(60))
        h.dispatch(InksaffronEvent.SetRatio(0.6f))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(2, h.stats.successCount)
        assertEquals(InksaffronMark.IDEMPOTENT, h.lastMark)
    }

    @Test
    fun `repeated same temp counts idempotent`() {
        val h = InksaffronHost()
        h.dispatch(InksaffronEvent.SetRatio(0.6f))
        h.dispatch(InksaffronEvent.SetTemp(60))
        h.dispatch(InksaffronEvent.SetTemp(60))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(2, h.stats.successCount)
    }

    @Test
    fun `set temp before ratio is rejected`() {
        val h = InksaffronHost()
        h.dispatch(InksaffronEvent.SetTemp(60))
        assertEquals(InksaffronStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InksaffronMark.REJECTED, h.lastMark)
    }

    @Test
    fun `nan ratio drives host to failed`() {
        val h = InksaffronHost()
        h.dispatch(InksaffronEvent.SetRatio(Float.NaN))
        assertEquals(InksaffronStage.Failed, h.stage)
        assertEquals(InksaffronMark.INVALID, h.lastMark)
        assertTrue(h.reason != null)
    }

    @Test
    fun `event after failed is rejected`() {
        val h = InksaffronHost()
        h.dispatch(InksaffronEvent.SetRatio(Float.NaN))
        h.dispatch(InksaffronEvent.SetRatio(0.6f))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InksaffronMark.REJECTED, h.lastMark)
    }

    @Test
    fun `reset clears spec but keeps accumulated stats`() {
        val h = InksaffronHost()
        h.dispatch(InksaffronEvent.SetRatio(0.6f))
        h.dispatch(InksaffronEvent.Reset)
        assertEquals(InksaffronStage.Empty, h.stage)
        assertEquals(0f, h.state.spec.threadRatio, 1e-6f)
        assertTrue(h.stats.eventTotal > 0)
        assertEquals(1, h.stats.successCount)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = InksaffronHost()
        h.dispatch(InksaffronEvent.SetRatio(0.6f))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["successCount"])
        val emptySnap = InksaffronStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `browned state survives later ratio event readback`() {
        val h = InksaffronHost()
        h.dispatch(InksaffronEvent.SetRatio(0.6f))
        h.dispatch(InksaffronEvent.SetTemp(90))
        h.dispatch(InksaffronEvent.SetRatio(0.7f))
        assertEquals(true, h.state.browned)
    }

    @Test
    fun `failed reason names ratio field`() {
        val h = InksaffronHost()
        h.dispatch(InksaffronEvent.SetRatio(Float.NaN))
        val reason = requireNotNull(h.reason) { "failed reason names ratio field 用例应产出 reason" }
        assertTrue(reason.contains("花丝占比"))
    }

    @Test
    fun `reset after failed clears reason and mark`() {
        val h = InksaffronHost()
        h.dispatch(InksaffronEvent.SetRatio(Float.POSITIVE_INFINITY))
        h.dispatch(InksaffronEvent.Reset)
        assertEquals(InksaffronStage.Empty, h.stage)
        assertEquals(null, h.reason)
        assertEquals(InksaffronMark.PLAIN, h.lastMark)
    }

    @Test
    fun `second ratio dispatch does not double count browned`() {
        val h = InksaffronHost()
        h.dispatch(InksaffronEvent.SetRatio(0.6f))
        h.dispatch(InksaffronEvent.SetTemp(90))
        assertEquals(1, h.stats.brownedCount)
        h.dispatch(InksaffronEvent.SetRatio(0.7f))
        assertEquals(1, h.stats.brownedCount)
    }
}
