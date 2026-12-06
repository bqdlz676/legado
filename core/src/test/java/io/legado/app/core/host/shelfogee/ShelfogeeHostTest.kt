package io.legado.app.core.host.shelfogee

import io.legado.app.core.host.shelfogee.ShelfogeeEvent
import io.legado.app.core.host.shelfogee.ShelfogeeHost
import io.legado.app.core.host.shelfogee.ShelfogeeMark
import io.legado.app.core.host.shelfogee.ShelfogeeStage
import io.legado.app.core.host.shelfogee.ShelfogeeStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 葱形拱状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ShelfogeeHostTest {

    @Test
    fun `fresh host starts empty with zero elegance and no instability`() {
        val h = ShelfogeeHost()
        assertEquals(ShelfogeeStage.Empty, h.stage)
        assertEquals(0f, h.state.elegance, 1e-4f)
        assertFalse(h.state.unstable)
    }

    @Test
    fun `set rise seeds condition and leaves host non empty`() {
        val h = ShelfogeeHost()
        h.dispatch(ShelfogeeEvent.SetRise(120f))
        assertTrue(h.stage != ShelfogeeStage.Empty)
        assertEquals(120f, h.state.spec.archRiseMm, 1e-4f)
    }

    @Test
    fun `tall balanced arch reaches full elegance without instability`() {
        val h = ShelfogeeHost()
        h.dispatch(ShelfogeeEvent.SetRise(240f))
        h.dispatch(ShelfogeeEvent.SetRatio(0.5f))
        // (1−|0.5−0.5|/1.0)×0.6 + 240/240×0.4 = 0.6 + 0.4 = 1.0，不判失稳。
        assertEquals(1f, h.state.elegance, 1e-4f)
        assertFalse(h.state.unstable)
        assertEquals(ShelfogeeStage.Ready, h.stage)
        assertEquals(2, h.stats.successCount)
    }

    @Test
    fun `short slender arch is flagged unstable`() {
        val h = ShelfogeeHost()
        h.dispatch(ShelfogeeEvent.SetRise(40f))
        h.dispatch(ShelfogeeEvent.SetRatio(0.1f))
        // (1−0.4)×0.6 + 40/240×0.4 = 0.36 + 0.0666667 ≈ 0.4266667；0.1 < 0.2 判失稳。
        assertEquals(0.4266667f, h.state.elegance, 1e-3f)
        assertTrue(h.state.unstable)
        assertEquals(1, h.stats.unstableCount)
        assertEquals(ShelfogeeMark.UNSTABLE, h.lastMark)
        assertEquals(ShelfogeeStage.Degraded, h.stage)
    }

    @Test
    fun `ratio exactly zero point two does not go unstable`() {
        val h = ShelfogeeHost()
        h.dispatch(ShelfogeeEvent.SetRise(120f))
        h.dispatch(ShelfogeeEvent.SetRatio(0.2f))
        // 闸门严格小于，等号不成立。
        assertFalse(h.state.unstable)
        assertEquals(0.62f, h.state.elegance, 1e-3f)
    }

    @Test
    fun `ratio just below gate is unstable`() {
        val h = ShelfogeeHost()
        h.dispatch(ShelfogeeEvent.SetRise(120f))
        h.dispatch(ShelfogeeEvent.SetRatio(0.19f))
        assertTrue(h.state.unstable)
    }

    @Test
    fun `rise below forty clamps to forty and counts clamped`() {
        val h = ShelfogeeHost()
        h.dispatch(ShelfogeeEvent.SetRise(-10f))
        assertEquals(40f, h.state.spec.archRiseMm, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ShelfogeeMark.CLAMPED, h.lastMark)
        assertEquals(ShelfogeeStage.Degraded, h.stage)
    }

    @Test
    fun `rise above two forty clamps to two forty`() {
        val h = ShelfogeeHost()
        h.dispatch(ShelfogeeEvent.SetRise(300f))
        assertEquals(240f, h.state.spec.archRiseMm, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `ratio below zero point one clamps to zero point one`() {
        val h = ShelfogeeHost()
        h.dispatch(ShelfogeeEvent.SetRise(120f))
        h.dispatch(ShelfogeeEvent.SetRatio(-0.05f))
        assertEquals(0.1f, h.state.spec.riseSpanRatio, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ShelfogeeMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `ratio above one clamps to one`() {
        val h = ShelfogeeHost()
        h.dispatch(ShelfogeeEvent.SetRise(120f))
        h.dispatch(ShelfogeeEvent.SetRatio(1.5f))
        assertEquals(1f, h.state.spec.riseSpanRatio, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `repeating same rise and ratio is idempotent`() {
        val h = ShelfogeeHost()
        h.dispatch(ShelfogeeEvent.SetRise(120f))
        h.dispatch(ShelfogeeEvent.SetRatio(0.6f))
        h.dispatch(ShelfogeeEvent.SetRise(120f))
        h.dispatch(ShelfogeeEvent.SetRatio(0.6f))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(ShelfogeeMark.IDEMPOTENT, h.lastMark)
        // (1−0.1)×0.6 + 120/240×0.4 = 0.54 + 0.2 = 0.74。
        assertEquals(0.74f, h.state.elegance, 1e-3f)
    }

    @Test
    fun `ratio before rise is rejected and stays empty`() {
        val h = ShelfogeeHost()
        h.dispatch(ShelfogeeEvent.SetRatio(0.6f))
        assertEquals(ShelfogeeStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ShelfogeeMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite rise enters failed and later events are rejected`() {
        val h = ShelfogeeHost()
        h.dispatch(ShelfogeeEvent.SetRise(120f))
        h.dispatch(ShelfogeeEvent.SetRise(Float.NaN))
        assertEquals(ShelfogeeStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(ShelfogeeEvent.SetRise(240f))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ShelfogeeMark.REJECTED, h.lastMark)
    }

    @Test
    fun `infinite rise enters failed`() {
        val h = ShelfogeeHost()
        h.dispatch(ShelfogeeEvent.SetRise(Float.POSITIVE_INFINITY))
        assertEquals(ShelfogeeStage.Failed, h.stage)
        assertTrue(h.reason != null)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ShelfogeeHost()
        h.dispatch(ShelfogeeEvent.SetRise(240f))
        h.dispatch(ShelfogeeEvent.SetRatio(0.5f))
        h.dispatch(ShelfogeeEvent.Reset)
        assertEquals(ShelfogeeStage.Empty, h.stage)
        assertEquals(0f, h.state.elegance, 1e-4f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `degraded persists after later compliant input`() {
        val h = ShelfogeeHost()
        h.dispatch(ShelfogeeEvent.SetRise(-10f))
        h.dispatch(ShelfogeeEvent.SetRise(120f))
        assertEquals(ShelfogeeStage.Degraded, h.stage)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = ShelfogeeHost()
        h.dispatch(ShelfogeeEvent.SetRise(-10f))
        h.dispatch(ShelfogeeEvent.SetRatio(0.6f))
        h.dispatch(ShelfogeeEvent.SetRatio(0.6f))
        val snap = h.stats.snapshot()
        assertEquals(3, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = ShelfogeeStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }
}
