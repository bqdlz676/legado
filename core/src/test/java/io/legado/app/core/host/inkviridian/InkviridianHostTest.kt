package io.legado.app.core.host.inkviridian

import io.legado.app.core.host.inkviridian.InkviridianEvent
import io.legado.app.core.host.inkviridian.InkviridianHost
import io.legado.app.core.host.inkviridian.InkviridianMark
import io.legado.app.core.host.inkviridian.InkviridianStage
import io.legado.app.core.host.inkviridian.InkviridianStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 铬绿墨状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class InkviridianHostTest {

    @Test
    fun `fresh host starts empty with zero depth and no blackening`() {
        val h = InkviridianHost()
        assertEquals(InkviridianStage.Empty, h.stage)
        assertEquals(0f, h.state.depth, 1e-4f)
        assertFalse(h.state.blackened)
    }

    @Test
    fun `set oxide seeds condition and leaves host non empty`() {
        val h = InkviridianHost()
        h.dispatch(InkviridianEvent.SetOxide(0.6f))
        assertTrue(h.stage != InkviridianStage.Empty)
        assertEquals(0.6f, h.state.spec.chromeOxideRatio, 1e-4f)
    }

    @Test
    fun `full oxide with mild grinding reaches high depth without blackening`() {
        val h = InkviridianHost()
        h.dispatch(InkviridianEvent.SetOxide(1f))
        h.dispatch(InkviridianEvent.SetMinutes(100))
        // 1×0.7 + 100/150×0.3 = 0.7 + 0.2 = 0.9；100 不大于 120。
        assertEquals(0.9f, h.state.depth, 1e-4f)
        assertFalse(h.state.blackened)
        assertEquals(InkviridianStage.Ready, h.stage)
        assertEquals(2, h.stats.successCount)
    }

    @Test
    fun `over ground oxide is flagged blackened`() {
        val h = InkviridianHost()
        h.dispatch(InkviridianEvent.SetOxide(0.3f))
        h.dispatch(InkviridianEvent.SetMinutes(150))
        // 0.3×0.7 + 150/150×0.3 = 0.21 + 0.3 = 0.51；150 > 120 判发黑。
        assertEquals(0.51f, h.state.depth, 1e-3f)
        assertTrue(h.state.blackened)
        assertEquals(1, h.stats.blackenedCount)
        assertEquals(InkviridianMark.BLACKENED, h.lastMark)
        assertEquals(InkviridianStage.Degraded, h.stage)
    }

    @Test
    fun `minutes exactly one twenty does not blacken`() {
        val h = InkviridianHost()
        h.dispatch(InkviridianEvent.SetOxide(0.5f))
        h.dispatch(InkviridianEvent.SetMinutes(120))
        // 闸门严格大于，等号不成立。
        assertFalse(h.state.blackened)
        // 0.5×0.7 + 120/150×0.3 = 0.35 + 0.24 = 0.59。
        assertEquals(0.59f, h.state.depth, 1e-3f)
    }

    @Test
    fun `minutes just above gate is blackened`() {
        val h = InkviridianHost()
        h.dispatch(InkviridianEvent.SetOxide(0.5f))
        h.dispatch(InkviridianEvent.SetMinutes(121))
        assertTrue(h.state.blackened)
    }

    @Test
    fun `oxide below zero clamps to zero and counts clamped`() {
        val h = InkviridianHost()
        h.dispatch(InkviridianEvent.SetOxide(-0.2f))
        assertEquals(0f, h.state.spec.chromeOxideRatio, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(InkviridianMark.CLAMPED, h.lastMark)
        assertEquals(InkviridianStage.Degraded, h.stage)
    }

    @Test
    fun `oxide above one clamps to one`() {
        val h = InkviridianHost()
        h.dispatch(InkviridianEvent.SetOxide(1.4f))
        assertEquals(1f, h.state.spec.chromeOxideRatio, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `minutes below zero clamps to zero`() {
        val h = InkviridianHost()
        h.dispatch(InkviridianEvent.SetOxide(0.6f))
        h.dispatch(InkviridianEvent.SetMinutes(-10))
        assertEquals(0, h.state.spec.grindMinutes)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(InkviridianMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `minutes above one fifty clamps to one fifty`() {
        val h = InkviridianHost()
        h.dispatch(InkviridianEvent.SetOxide(0.6f))
        h.dispatch(InkviridianEvent.SetMinutes(180))
        assertEquals(150, h.state.spec.grindMinutes)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `repeating same oxide and minutes is idempotent`() {
        val h = InkviridianHost()
        h.dispatch(InkviridianEvent.SetOxide(0.6f))
        h.dispatch(InkviridianEvent.SetMinutes(60))
        h.dispatch(InkviridianEvent.SetOxide(0.6f))
        h.dispatch(InkviridianEvent.SetMinutes(60))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(InkviridianMark.IDEMPOTENT, h.lastMark)
        // 0.6×0.7 + 60/150×0.3 = 0.42 + 0.12 = 0.54。
        assertEquals(0.54f, h.state.depth, 1e-3f)
    }

    @Test
    fun `minutes before oxide are rejected and stay empty`() {
        val h = InkviridianHost()
        h.dispatch(InkviridianEvent.SetMinutes(60))
        assertEquals(InkviridianStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InkviridianMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite oxide enters failed and later events are rejected`() {
        val h = InkviridianHost()
        h.dispatch(InkviridianEvent.SetOxide(0.6f))
        h.dispatch(InkviridianEvent.SetOxide(Float.NaN))
        assertEquals(InkviridianStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(InkviridianEvent.SetOxide(0.8f))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InkviridianMark.REJECTED, h.lastMark)
    }

    @Test
    fun `infinite oxide enters failed`() {
        val h = InkviridianHost()
        h.dispatch(InkviridianEvent.SetOxide(Float.POSITIVE_INFINITY))
        assertEquals(InkviridianStage.Failed, h.stage)
        assertTrue(h.reason != null)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = InkviridianHost()
        h.dispatch(InkviridianEvent.SetOxide(1f))
        h.dispatch(InkviridianEvent.SetMinutes(100))
        h.dispatch(InkviridianEvent.Reset)
        assertEquals(InkviridianStage.Empty, h.stage)
        assertEquals(0f, h.state.depth, 1e-4f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `degraded persists after later compliant input`() {
        val h = InkviridianHost()
        h.dispatch(InkviridianEvent.SetOxide(-0.2f))
        h.dispatch(InkviridianEvent.SetOxide(0.6f))
        assertEquals(InkviridianStage.Degraded, h.stage)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = InkviridianHost()
        h.dispatch(InkviridianEvent.SetOxide(-0.2f))
        h.dispatch(InkviridianEvent.SetMinutes(60))
        h.dispatch(InkviridianEvent.SetMinutes(60))
        val snap = h.stats.snapshot()
        assertEquals(3, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = InkviridianStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `failed reason names oxide field`() {
        val h = InkviridianHost()
        h.dispatch(InkviridianEvent.SetOxide(Float.NaN))
        assertTrue(h.reason!!.contains("氧化铬比例"))
    }

    @Test
    fun `reset after failed clears reason and mark`() {
        val h = InkviridianHost()
        h.dispatch(InkviridianEvent.SetOxide(Float.POSITIVE_INFINITY))
        h.dispatch(InkviridianEvent.Reset)
        assertEquals(InkviridianStage.Empty, h.stage)
        assertEquals(null, h.reason)
        assertEquals(InkviridianMark.PLAIN, h.lastMark)
    }
}
