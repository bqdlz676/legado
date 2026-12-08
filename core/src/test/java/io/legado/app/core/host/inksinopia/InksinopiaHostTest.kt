package io.legado.app.core.host.inksinopia

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 赭红墨状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class InksinopiaHostTest {

    @Test
    fun `fresh host starts empty with zero evenness and no gritty`() {
        val h = InksinopiaHost()
        assertEquals(InksinopiaStage.Empty, h.stage)
        assertEquals(0f, h.state.evenness, 1e-4f)
        assertFalse(h.state.gritty)
    }

    @Test
    fun `set hematite seeds condition and lands ready`() {
        val h = InksinopiaHost()
        h.dispatch(InksinopiaEvent.SetHematite(40f))
        assertEquals(InksinopiaStage.Ready, h.stage)
        assertEquals(40f, h.state.spec.hematiteG, 1e-4f)
    }

    @Test
    fun `standard hematite and turns compute half evenness without gritty`() {
        val h = InksinopiaHost()
        h.dispatch(InksinopiaEvent.SetHematite(40f))
        h.dispatch(InksinopiaEvent.SetTurns(200))
        // 40/80×0.4 + 200/400×0.6 = 0.2 + 0.3 = 0.5，不判夹晶。
        assertEquals(0.5f, h.state.evenness, 1e-4f)
        assertFalse(h.state.gritty)
        assertEquals(InksinopiaStage.Ready, h.stage)
    }

    @Test
    fun `hematite below zero clamps to zero and above eighty clamps to eighty`() {
        val h = InksinopiaHost()
        h.dispatch(InksinopiaEvent.SetHematite(-10f))
        assertEquals(0f, h.state.spec.hematiteG, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        h.dispatch(InksinopiaEvent.SetHematite(120f))
        assertEquals(80f, h.state.spec.hematiteG, 1e-4f)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `turns below zero clamp to zero and above four hundred clamp to four hundred`() {
        val h = InksinopiaHost()
        h.dispatch(InksinopiaEvent.SetHematite(40f))
        h.dispatch(InksinopiaEvent.SetTurns(-5))
        assertEquals(0, h.state.spec.grindingTurns)
        assertEquals(1, h.stats.clampedCount)
        h.dispatch(InksinopiaEvent.SetTurns(500))
        assertEquals(400, h.state.spec.grindingTurns)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `low turns marks gritty and degrades`() {
        val h = InksinopiaHost()
        h.dispatch(InksinopiaEvent.SetHematite(40f))
        h.dispatch(InksinopiaEvent.SetTurns(30))
        // 圈数 30 < 60 判夹晶；匀度 = 0.2 + 30/400×0.6 = 0.245。
        assertTrue(h.state.gritty)
        assertEquals(0.245f, h.state.evenness, 1e-4f)
        assertEquals(1, h.stats.grittyCount)
        assertEquals(InksinopiaMark.GRITTY, h.lastMark)
        assertEquals(InksinopiaStage.Degraded, h.stage)
    }

    @Test
    fun `turns exactly sixty does not gritty`() {
        val h = InksinopiaHost()
        h.dispatch(InksinopiaEvent.SetHematite(40f))
        h.dispatch(InksinopiaEvent.SetTurns(60))
        // 严格小于 60 才夹晶，临界值 60 不判。
        assertFalse(h.state.gritty)
        assertEquals(0.29f, h.state.evenness, 1e-4f)
    }

    @Test
    fun `full input reaches evenness one without gritty`() {
        val h = InksinopiaHost()
        h.dispatch(InksinopiaEvent.SetHematite(80f))
        h.dispatch(InksinopiaEvent.SetTurns(400))
        assertEquals(1f, h.state.evenness, 1e-4f)
        assertFalse(h.state.gritty)
        assertEquals(InksinopiaMark.PLAIN, h.lastMark)
    }

    @Test
    fun `evenness never exceeds one`() {
        val h = InksinopiaHost()
        h.dispatch(InksinopiaEvent.SetHematite(80f))
        h.dispatch(InksinopiaEvent.SetTurns(400))
        assertTrue(h.state.evenness <= 1f)
    }

    @Test
    fun `repeating same hematite and turns is idempotent`() {
        val h = InksinopiaHost()
        h.dispatch(InksinopiaEvent.SetHematite(40f))
        h.dispatch(InksinopiaEvent.SetTurns(200))
        h.dispatch(InksinopiaEvent.SetHematite(40f))
        h.dispatch(InksinopiaEvent.SetTurns(200))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(InksinopiaMark.IDEMPOTENT, h.lastMark)
        assertEquals(0.5f, h.state.evenness, 1e-4f)
    }

    @Test
    fun `set turns before hematite is rejected and stays empty`() {
        val h = InksinopiaHost()
        h.dispatch(InksinopiaEvent.SetTurns(200))
        assertEquals(InksinopiaStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InksinopiaMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite hematite enters failed and later events are rejected`() {
        val h = InksinopiaHost()
        h.dispatch(InksinopiaEvent.SetHematite(Float.POSITIVE_INFINITY))
        assertEquals(InksinopiaStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(InksinopiaEvent.SetTurns(200))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InksinopiaMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite nan hematite enters failed`() {
        val h = InksinopiaHost()
        h.dispatch(InksinopiaEvent.SetHematite(Float.NaN))
        assertEquals(InksinopiaStage.Failed, h.stage)
        assertTrue(h.reason != null)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = InksinopiaHost()
        h.dispatch(InksinopiaEvent.SetHematite(40f))
        h.dispatch(InksinopiaEvent.SetTurns(200))
        h.dispatch(InksinopiaEvent.Reset)
        assertEquals(InksinopiaStage.Empty, h.stage)
        assertEquals(0f, h.state.evenness, 1e-4f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `degradation stays sticky after later compliant input`() {
        val h = InksinopiaHost()
        h.dispatch(InksinopiaEvent.SetHematite(-10f))
        h.dispatch(InksinopiaEvent.SetHematite(40f))
        assertEquals(InksinopiaStage.Degraded, h.stage)
        assertEquals(40f, h.state.spec.hematiteG, 1e-4f)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = InksinopiaHost()
        h.dispatch(InksinopiaEvent.SetHematite(-10f))
        h.dispatch(InksinopiaEvent.SetHematite(-10f))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = InksinopiaStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `failed reason names hematite field`() {
        val h = InksinopiaHost()
        h.dispatch(InksinopiaEvent.SetHematite(Float.NaN))
        assertTrue(h.reason!!.contains("矿量"))
    }

    @Test
    fun `reset after failed clears reason and mark`() {
        val h = InksinopiaHost()
        h.dispatch(InksinopiaEvent.SetHematite(Float.POSITIVE_INFINITY))
        h.dispatch(InksinopiaEvent.Reset)
        assertEquals(InksinopiaStage.Empty, h.stage)
        assertEquals(null, h.reason)
        assertEquals(InksinopiaMark.PLAIN, h.lastMark)
    }
}
