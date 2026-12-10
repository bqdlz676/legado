package io.legado.app.core.host.inkmummy

import io.legado.app.core.host.inkmummy.InkmummyEvent
import io.legado.app.core.host.inkmummy.InkmummyHost
import io.legado.app.core.host.inkmummy.InkmummyMark
import io.legado.app.core.host.inkmummy.InkmummyStage
import io.legado.app.core.host.inkmummy.InkmummyStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 木乃伊棕墨状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class InkmummyHostTest {

    @Test
    fun `fresh host starts empty with zero opacity and no clump`() {
        val h = InkmummyHost()
        assertEquals(InkmummyStage.Empty, h.stage)
        assertEquals(0f, h.state.opacity, 1e-4f)
        assertFalse(h.state.clumped)
    }

    @Test
    fun `set ratio seeds condition and leaves host non empty`() {
        val h = InkmummyHost()
        h.dispatch(InkmummyEvent.SetRatio(0.5f))
        assertTrue(h.stage != InkmummyStage.Empty)
        assertEquals(0.5f, h.state.spec.resinRatio, 1e-4f)
    }

    @Test
    fun `moderate ratio and passes land ready without clump`() {
        val h = InkmummyHost()
        h.dispatch(InkmummyEvent.SetRatio(0.5f))
        h.dispatch(InkmummyEvent.SetPasses(100))
        // 0.5×0.5 + 100/200×0.5 = 0.25 + 0.25 = 0.5，遍数 100 不结块。
        assertEquals(0.5f, h.state.opacity, 1e-4f)
        assertFalse(h.state.clumped)
        assertEquals(InkmummyStage.Ready, h.stage)
    }

    @Test
    fun `opacity blends ratio and passes parts`() {
        val h = InkmummyHost()
        h.dispatch(InkmummyEvent.SetRatio(0.4f))
        h.dispatch(InkmummyEvent.SetPasses(40))
        // 0.4×0.5 + 40/200×0.5 = 0.2 + 0.1 = 0.3。
        assertEquals(0.3f, h.state.opacity, 1e-4f)
    }

    @Test
    fun `ratio below zero clamps to zero and counts clamped`() {
        val h = InkmummyHost()
        h.dispatch(InkmummyEvent.SetRatio(-0.5f))
        assertEquals(0f, h.state.spec.resinRatio, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(InkmummyMark.CLAMPED, h.lastMark)
        assertEquals(InkmummyStage.Degraded, h.stage)
    }

    @Test
    fun `ratio above one clamps to one`() {
        val h = InkmummyHost()
        h.dispatch(InkmummyEvent.SetRatio(1.5f))
        assertEquals(1f, h.state.spec.resinRatio, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `passes below zero clamps to zero`() {
        val h = InkmummyHost()
        h.dispatch(InkmummyEvent.SetRatio(0.5f))
        h.dispatch(InkmummyEvent.SetPasses(-5))
        assertEquals(0, h.state.spec.grindPasses)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `passes above two hundred clamps to two hundred`() {
        val h = InkmummyHost()
        h.dispatch(InkmummyEvent.SetRatio(0.5f))
        h.dispatch(InkmummyEvent.SetPasses(260))
        assertEquals(200, h.state.spec.grindPasses)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `passes under twenty are flagged clumped`() {
        val h = InkmummyHost()
        h.dispatch(InkmummyEvent.SetRatio(0.5f))
        h.dispatch(InkmummyEvent.SetPasses(19))
        assertTrue(h.state.clumped)
        assertEquals(1, h.stats.clumpedCount)
        assertEquals(InkmummyMark.CLUMPED, h.lastMark)
        assertEquals(InkmummyStage.Degraded, h.stage)
    }

    @Test
    fun `passes exactly twenty are not clumped`() {
        val h = InkmummyHost()
        h.dispatch(InkmummyEvent.SetRatio(0.5f))
        h.dispatch(InkmummyEvent.SetPasses(20))
        assertFalse(h.state.clumped)
        assertEquals(0, h.stats.clumpedCount)
    }

    @Test
    fun `repeating same ratio and passes is idempotent`() {
        val h = InkmummyHost()
        h.dispatch(InkmummyEvent.SetRatio(0.5f))
        h.dispatch(InkmummyEvent.SetPasses(100))
        h.dispatch(InkmummyEvent.SetRatio(0.5f))
        h.dispatch(InkmummyEvent.SetPasses(100))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(InkmummyMark.IDEMPOTENT, h.lastMark)
        assertEquals(0.5f, h.state.opacity, 1e-4f)
    }

    @Test
    fun `passes before ratio is rejected and stays empty`() {
        val h = InkmummyHost()
        h.dispatch(InkmummyEvent.SetPasses(100))
        assertEquals(InkmummyStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InkmummyMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite ratio enters failed and later events are rejected`() {
        val h = InkmummyHost()
        h.dispatch(InkmummyEvent.SetRatio(Float.NaN))
        assertEquals(InkmummyStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(InkmummyEvent.SetRatio(0.5f))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InkmummyMark.REJECTED, h.lastMark)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = InkmummyHost()
        h.dispatch(InkmummyEvent.SetRatio(0.5f))
        h.dispatch(InkmummyEvent.SetPasses(100))
        h.dispatch(InkmummyEvent.Reset)
        assertEquals(InkmummyStage.Empty, h.stage)
        assertEquals(0f, h.state.opacity, 1e-4f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `degraded persists after later compliant input`() {
        val h = InkmummyHost()
        h.dispatch(InkmummyEvent.SetRatio(1.5f))
        h.dispatch(InkmummyEvent.SetRatio(0.5f))
        assertEquals(InkmummyStage.Degraded, h.stage)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = InkmummyHost()
        h.dispatch(InkmummyEvent.SetRatio(1.5f))
        h.dispatch(InkmummyEvent.SetPasses(100))
        h.dispatch(InkmummyEvent.SetPasses(100))
        val snap = h.stats.snapshot()
        assertEquals(3, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = InkmummyStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `ratio and passes both max reach full opacity`() {
        val h = InkmummyHost()
        h.dispatch(InkmummyEvent.SetRatio(1f))
        h.dispatch(InkmummyEvent.SetPasses(200))
        assertEquals(1f, h.state.opacity, 1e-4f)
        assertFalse(h.state.clumped)
    }

    @Test
    fun `failed reason names resin field`() {
        val h = InkmummyHost()
        h.dispatch(InkmummyEvent.SetRatio(Float.NaN))
        assertTrue(h.reason!!.contains("树脂"))
    }

    @Test
    fun `reset after failed clears reason and mark`() {
        val h = InkmummyHost()
        h.dispatch(InkmummyEvent.SetRatio(Float.POSITIVE_INFINITY))
        h.dispatch(InkmummyEvent.Reset)
        assertEquals(InkmummyStage.Empty, h.stage)
        assertEquals(null, h.reason)
        assertEquals(InkmummyMark.PLAIN, h.lastMark)
    }
}
