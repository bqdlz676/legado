package io.legado.app.core.host.readingbarrow

import io.legado.app.core.host.readingbarrow.ReadingbarrowEvent
import io.legado.app.core.host.readingbarrow.ReadingbarrowHost
import io.legado.app.core.host.readingbarrow.ReadingbarrowMark
import io.legado.app.core.host.readingbarrow.ReadingbarrowStage
import io.legado.app.core.host.readingbarrow.ReadingbarrowStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 阅读书车状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ReadingbarrowHostTest {

    @Test
    fun `fresh host starts empty with zero resistance and not needing wheel`() {
        val h = ReadingbarrowHost()
        assertEquals(ReadingbarrowStage.Empty, h.stage)
        assertEquals(0f, h.state.resistance, 1e-4f)
        assertFalse(h.state.needsWheel)
    }

    @Test
    fun `data ready seeds condition and lands ready`() {
        val h = ReadingbarrowHost()
        h.dispatch(ReadingbarrowEvent.DataReady(30))
        assertEquals(ReadingbarrowStage.Ready, h.stage)
        // 30 / 90 × 100 / 100 ≈ 0.3333，阻力不高。
        assertEquals(0.3333f, h.state.resistance, 1e-3f)
        assertFalse(h.state.needsWheel)
    }

    @Test
    fun `wheel below thirty clamps to thirty and counts clamped`() {
        val h = ReadingbarrowHost()
        h.dispatch(ReadingbarrowEvent.DataReady(30))
        h.dispatch(ReadingbarrowEvent.SetWheel(20f))
        assertEquals(30f, h.state.spec.wheelMm, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ReadingbarrowMark.CLAMPED, h.lastMark)
        assertEquals(ReadingbarrowStage.Degraded, h.stage)
    }

    @Test
    fun `wheel above two hundred clamps to two hundred`() {
        val h = ReadingbarrowHost()
        h.dispatch(ReadingbarrowEvent.DataReady(30))
        h.dispatch(ReadingbarrowEvent.SetWheel(260f))
        assertEquals(200f, h.state.spec.wheelMm, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `load above one twenty clamps to one twenty`() {
        val h = ReadingbarrowHost()
        h.dispatch(ReadingbarrowEvent.DataReady(130))
        assertEquals(120, h.state.spec.loadCount)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `negative load clamps to zero and counts clamped`() {
        val h = ReadingbarrowHost()
        h.dispatch(ReadingbarrowEvent.DataReady(-5))
        assertEquals(0, h.state.spec.loadCount)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ReadingbarrowMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `heavy load on small wheel needs wheel and counts needs wheel`() {
        val h = ReadingbarrowHost()
        h.dispatch(ReadingbarrowEvent.DataReady(120))
        h.dispatch(ReadingbarrowEvent.SetWheel(30f))
        assertTrue(h.state.needsWheel)
        assertEquals(1f, h.state.resistance, 1e-4f)
        assertEquals(1, h.stats.needsWheelCount)
        assertEquals(ReadingbarrowMark.NEEDS_WHEEL, h.lastMark)
        assertEquals(ReadingbarrowStage.Degraded, h.stage)
    }

    @Test
    fun `light load keeps low resistance`() {
        val h = ReadingbarrowHost()
        h.dispatch(ReadingbarrowEvent.DataReady(10))
        assertFalse(h.state.needsWheel)
        assertEquals(0.1111f, h.state.resistance, 1e-3f)
    }

    @Test
    fun `resistance exactly seventy does not need wheel`() {
        val h = ReadingbarrowHost()
        h.dispatch(ReadingbarrowEvent.DataReady(63))
        // 63 / 90 × 100 / 100 = 0.7，恰等于阈值，严格大于才加轮。
        assertFalse(h.state.needsWheel)
        assertEquals(0.7f, h.state.resistance, 1e-4f)
    }

    @Test
    fun `repeating same count and wheel is idempotent`() {
        val h = ReadingbarrowHost()
        h.dispatch(ReadingbarrowEvent.DataReady(30))
        h.dispatch(ReadingbarrowEvent.SetWheel(100f))
        h.dispatch(ReadingbarrowEvent.SetWheel(100f))
        h.dispatch(ReadingbarrowEvent.DataReady(30))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(ReadingbarrowMark.IDEMPOTENT, h.lastMark)
        assertEquals(0.3333f, h.state.resistance, 1e-3f)
    }

    @Test
    fun `set wheel before load is rejected and stays empty`() {
        val h = ReadingbarrowHost()
        h.dispatch(ReadingbarrowEvent.SetWheel(100f))
        assertEquals(ReadingbarrowStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ReadingbarrowMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite wheel enters failed and later events are rejected`() {
        val h = ReadingbarrowHost()
        h.dispatch(ReadingbarrowEvent.DataReady(30))
        h.dispatch(ReadingbarrowEvent.SetWheel(Float.POSITIVE_INFINITY))
        assertEquals(ReadingbarrowStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(ReadingbarrowEvent.DataReady(40))
        // 主件 fail()（非有限值落 Failed）与 reject()（Failed 后再入）各计一次 rejectedCount（ReadingbarrowHost.kt L234-244），故为 2。
        assertEquals(2, h.stats.rejectedCount)
        assertEquals(ReadingbarrowMark.REJECTED, h.lastMark)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ReadingbarrowHost()
        h.dispatch(ReadingbarrowEvent.DataReady(30))
        h.dispatch(ReadingbarrowEvent.SetWheel(100f))
        h.dispatch(ReadingbarrowEvent.Reset)
        assertEquals(ReadingbarrowStage.Empty, h.stage)
        assertEquals(0f, h.state.resistance, 1e-4f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = ReadingbarrowHost()
        h.dispatch(ReadingbarrowEvent.DataReady(130))
        h.dispatch(ReadingbarrowEvent.DataReady(130))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = ReadingbarrowStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `needs wheel not re-counted on second load event while still needed`() {
        val h = ReadingbarrowHost()
        h.dispatch(ReadingbarrowEvent.DataReady(120))
        h.dispatch(ReadingbarrowEvent.SetWheel(30f))
        h.dispatch(ReadingbarrowEvent.DataReady(100))
        assertTrue(h.state.needsWheel)
        assertEquals(1, h.stats.needsWheelCount)
    }

    @Test
    fun `needs wheel clears when wheel enlarged`() {
        val h = ReadingbarrowHost()
        h.dispatch(ReadingbarrowEvent.DataReady(120))
        h.dispatch(ReadingbarrowEvent.SetWheel(30f))
        assertTrue(h.state.needsWheel)
        h.dispatch(ReadingbarrowEvent.SetWheel(200f))
        assertFalse(h.state.needsWheel)
        assertEquals(1, h.stats.needsWheelCount)
        assertEquals(0.6667f, h.state.resistance, 1e-3f)
        assertEquals(ReadingbarrowStage.Degraded, h.stage)
    }

    @Test
    fun `event total accumulates across events`() {
        val h = ReadingbarrowHost()
        h.dispatch(ReadingbarrowEvent.DataReady(30))
        h.dispatch(ReadingbarrowEvent.SetWheel(100f))
        h.dispatch(ReadingbarrowEvent.SetWheel(100f))
        assertEquals(3, h.stats.eventTotal)
    }
}
