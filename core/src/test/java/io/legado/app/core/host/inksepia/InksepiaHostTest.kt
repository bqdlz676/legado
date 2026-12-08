package io.legado.app.core.host.inksepia

import io.legado.app.core.host.inksepia.InksepiaEvent
import io.legado.app.core.host.inksepia.InksepiaHost
import io.legado.app.core.host.inksepia.InksepiaMark
import io.legado.app.core.host.inksepia.InksepiaStage
import io.legado.app.core.host.inksepia.InksepiaStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 墨褐状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class InksepiaHostTest {

    @Test
    fun `fresh host starts empty with zero stability and no fade`() {
        val h = InksepiaHost()
        assertEquals(InksepiaStage.Empty, h.stage)
        assertEquals(0f, h.state.stability, 1e-4f)
        assertFalse(h.state.faded)
    }

    @Test
    fun `set sepia seeds condition and leaves host non empty`() {
        val h = InksepiaHost()
        h.dispatch(InksepiaEvent.SetSepia(25f))
        assertTrue(h.stage != InksepiaStage.Empty)
        assertEquals(25f, h.state.spec.sepiaMl, 1e-4f)
    }

    @Test
    fun `compliant spec reaches ready stage`() {
        val h = InksepiaHost()
        h.dispatch(InksepiaEvent.SetSepia(25f))
        h.dispatch(InksepiaEvent.SetTemp(18f))
        assertEquals(InksepiaStage.Ready, h.stage)
        assertFalse(h.state.faded)
        assertEquals(2, h.stats.successCount)
    }

    @Test
    fun `stability blends sepia and temperature parts`() {
        val h = InksepiaHost()
        h.dispatch(InksepiaEvent.SetSepia(25f))
        h.dispatch(InksepiaEvent.SetTemp(18f))
        // 25/50×0.5 + (1 − 0)×0.5 = 0.25 + 0.5 = 0.75。
        assertEquals(0.75f, h.state.stability, 1e-3f)
    }

    @Test
    fun `sepia below minimum clamps to zero and counts clamped`() {
        val h = InksepiaHost()
        h.dispatch(InksepiaEvent.SetSepia(-5f))
        assertEquals(0f, h.state.spec.sepiaMl, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(InksepiaMark.CLAMPED, h.lastMark)
        assertEquals(InksepiaStage.Degraded, h.stage)
    }

    @Test
    fun `sepia above maximum clamps to fifty`() {
        val h = InksepiaHost()
        h.dispatch(InksepiaEvent.SetSepia(60f))
        assertEquals(50f, h.state.spec.sepiaMl, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `temp below minimum clamps to minus ten`() {
        val h = InksepiaHost()
        h.dispatch(InksepiaEvent.SetSepia(25f))
        h.dispatch(InksepiaEvent.SetTemp(-20f))
        assertEquals(-10f, h.state.spec.storeTempC, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(InksepiaMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `temp above maximum clamps to forty`() {
        val h = InksepiaHost()
        h.dispatch(InksepiaEvent.SetSepia(25f))
        h.dispatch(InksepiaEvent.SetTemp(50f))
        assertEquals(40f, h.state.spec.storeTempC, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `temp above gate is flagged faded`() {
        val h = InksepiaHost()
        h.dispatch(InksepiaEvent.SetSepia(25f))
        h.dispatch(InksepiaEvent.SetTemp(35f))
        assertTrue(h.state.faded)
        assertEquals(1, h.stats.fadedCount)
        assertEquals(InksepiaMark.FADED, h.lastMark)
        assertEquals(InksepiaStage.Degraded, h.stage)
    }

    @Test
    fun `temp exactly thirty two does not fade`() {
        val h = InksepiaHost()
        h.dispatch(InksepiaEvent.SetSepia(25f))
        h.dispatch(InksepiaEvent.SetTemp(32f))
        assertFalse(h.state.faded)
        assertEquals(0, h.stats.fadedCount)
    }

    @Test
    fun `temp just above gate fades`() {
        val h = InksepiaHost()
        h.dispatch(InksepiaEvent.SetSepia(25f))
        h.dispatch(InksepiaEvent.SetTemp(33f))
        assertTrue(h.state.faded)
    }

    @Test
    fun `repeating same sepia and temp is idempotent`() {
        val h = InksepiaHost()
        h.dispatch(InksepiaEvent.SetSepia(25f))
        h.dispatch(InksepiaEvent.SetTemp(18f))
        h.dispatch(InksepiaEvent.SetSepia(25f))
        h.dispatch(InksepiaEvent.SetTemp(18f))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(InksepiaMark.IDEMPOTENT, h.lastMark)
    }

    @Test
    fun `temp before sepia is rejected and stays empty`() {
        val h = InksepiaHost()
        h.dispatch(InksepiaEvent.SetTemp(18f))
        assertEquals(InksepiaStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InksepiaMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite temp enters failed and later events are rejected`() {
        val h = InksepiaHost()
        h.dispatch(InksepiaEvent.SetSepia(25f))
        h.dispatch(InksepiaEvent.SetTemp(Float.NaN))
        assertEquals(InksepiaStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(InksepiaEvent.SetTemp(18f))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InksepiaMark.REJECTED, h.lastMark)
    }

    @Test
    fun `infinite sepia enters failed`() {
        val h = InksepiaHost()
        h.dispatch(InksepiaEvent.SetSepia(Float.POSITIVE_INFINITY))
        assertEquals(InksepiaStage.Failed, h.stage)
        assertTrue(h.reason != null)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = InksepiaHost()
        h.dispatch(InksepiaEvent.SetSepia(25f))
        h.dispatch(InksepiaEvent.SetTemp(18f))
        h.dispatch(InksepiaEvent.Reset)
        assertEquals(InksepiaStage.Empty, h.stage)
        assertEquals(0f, h.state.stability, 1e-4f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `degraded persists after later compliant input`() {
        val h = InksepiaHost()
        h.dispatch(InksepiaEvent.SetSepia(60f))
        h.dispatch(InksepiaEvent.SetSepia(25f))
        assertEquals(InksepiaStage.Degraded, h.stage)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = InksepiaHost()
        h.dispatch(InksepiaEvent.SetSepia(60f))
        h.dispatch(InksepiaEvent.SetTemp(35f))
        h.dispatch(InksepiaEvent.SetTemp(35f))
        val snap = h.stats.snapshot()
        assertEquals(3, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["fadedCount"])
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = InksepiaStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `failed reason names sepia field`() {
        val h = InksepiaHost()
        h.dispatch(InksepiaEvent.SetSepia(Float.NaN))
        assertTrue(h.reason!!.contains("乌贼墨量"))
    }

    @Test
    fun `failed reason names temp field`() {
        val h = InksepiaHost()
        h.dispatch(InksepiaEvent.SetSepia(25f))
        h.dispatch(InksepiaEvent.SetTemp(Float.NaN))
        assertTrue(h.reason!!.contains("保存温度"))
    }

    @Test
    fun `reset after failed clears reason and mark`() {
        val h = InksepiaHost()
        h.dispatch(InksepiaEvent.SetSepia(Float.POSITIVE_INFINITY))
        h.dispatch(InksepiaEvent.Reset)
        assertEquals(InksepiaStage.Empty, h.stage)
        assertEquals(null, h.reason)
        assertEquals(InksepiaMark.PLAIN, h.lastMark)
    }
}
