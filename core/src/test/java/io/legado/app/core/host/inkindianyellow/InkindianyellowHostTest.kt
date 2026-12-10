package io.legado.app.core.host.inkindianyellow

import io.legado.app.core.host.inkindianyellow.InkindianyellowEvent
import io.legado.app.core.host.inkindianyellow.InkindianyellowHost
import io.legado.app.core.host.inkindianyellow.InkindianyellowMark
import io.legado.app.core.host.inkindianyellow.InkindianyellowStage
import io.legado.app.core.host.inkindianyellow.InkindianyellowStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 印度黄墨状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class InkindianyellowHostTest {

    @Test
    fun `fresh host starts empty with zero radiance and no skin`() {
        val h = InkindianyellowHost()
        assertEquals(InkindianyellowStage.Empty, h.stage)
        assertEquals(0f, h.state.radiance, 1e-4f)
        assertFalse(h.state.skinned)
    }

    @Test
    fun `set concentrate seeds condition and leaves host non empty`() {
        val h = InkindianyellowHost()
        h.dispatch(InkindianyellowEvent.SetConcentrate(0.5f))
        assertTrue(h.stage != InkindianyellowStage.Empty)
        assertEquals(0.5f, h.state.spec.concentrateRatio, 1e-4f)
    }

    @Test
    fun `moderate concentrate and minutes land ready without skin`() {
        val h = InkindianyellowHost()
        h.dispatch(InkindianyellowEvent.SetConcentrate(0.5f))
        h.dispatch(InkindianyellowEvent.SetMinutes(120))
        // 0.5×0.6 + 120/240×0.4 = 0.3 + 0.2 = 0.5，时长 120 分钟不判结皮。
        assertEquals(0.5f, h.state.radiance, 1e-4f)
        assertFalse(h.state.skinned)
        assertEquals(InkindianyellowStage.Ready, h.stage)
    }

    @Test
    fun `radiance blends concentrate and minute parts`() {
        val h = InkindianyellowHost()
        h.dispatch(InkindianyellowEvent.SetConcentrate(0.25f))
        h.dispatch(InkindianyellowEvent.SetMinutes(60))
        // 0.25×0.6 + 60/240×0.4 = 0.15 + 0.1 = 0.25。
        assertEquals(0.25f, h.state.radiance, 1e-4f)
    }

    @Test
    fun `ratio below zero clamps to zero and counts clamped`() {
        val h = InkindianyellowHost()
        h.dispatch(InkindianyellowEvent.SetConcentrate(-0.2f))
        assertEquals(0f, h.state.spec.concentrateRatio, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(InkindianyellowMark.CLAMPED, h.lastMark)
        assertEquals(InkindianyellowStage.Degraded, h.stage)
    }

    @Test
    fun `ratio above one clamps to one`() {
        val h = InkindianyellowHost()
        h.dispatch(InkindianyellowEvent.SetConcentrate(1.5f))
        assertEquals(1f, h.state.spec.concentrateRatio, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `minutes below zero clamps to zero`() {
        val h = InkindianyellowHost()
        h.dispatch(InkindianyellowEvent.SetConcentrate(0.5f))
        h.dispatch(InkindianyellowEvent.SetMinutes(-10))
        assertEquals(0, h.state.spec.evaporateMinutes)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `minutes above two hundred forty clamps to two forty`() {
        val h = InkindianyellowHost()
        h.dispatch(InkindianyellowEvent.SetConcentrate(0.5f))
        h.dispatch(InkindianyellowEvent.SetMinutes(300))
        assertEquals(240, h.state.spec.evaporateMinutes)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `minutes under sixty are flagged skinned`() {
        val h = InkindianyellowHost()
        h.dispatch(InkindianyellowEvent.SetConcentrate(0.5f))
        h.dispatch(InkindianyellowEvent.SetMinutes(30))
        assertTrue(h.state.skinned)
        assertEquals(1, h.stats.skinnedCount)
        assertEquals(InkindianyellowMark.SKINNED, h.lastMark)
        assertEquals(InkindianyellowStage.Degraded, h.stage)
    }

    @Test
    fun `minutes exactly sixty do not skin`() {
        val h = InkindianyellowHost()
        h.dispatch(InkindianyellowEvent.SetConcentrate(0.5f))
        h.dispatch(InkindianyellowEvent.SetMinutes(60))
        assertFalse(h.state.skinned)
        assertEquals(0, h.stats.skinnedCount)
    }

    @Test
    fun `repeating same concentrate and minutes is idempotent`() {
        val h = InkindianyellowHost()
        h.dispatch(InkindianyellowEvent.SetConcentrate(0.5f))
        h.dispatch(InkindianyellowEvent.SetMinutes(120))
        h.dispatch(InkindianyellowEvent.SetConcentrate(0.5f))
        h.dispatch(InkindianyellowEvent.SetMinutes(120))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(InkindianyellowMark.IDEMPOTENT, h.lastMark)
        assertEquals(0.5f, h.state.radiance, 1e-4f)
    }

    @Test
    fun `minutes before concentrate is rejected and stays empty`() {
        val h = InkindianyellowHost()
        h.dispatch(InkindianyellowEvent.SetMinutes(120))
        assertEquals(InkindianyellowStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InkindianyellowMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite concentrate enters failed and later events are rejected`() {
        val h = InkindianyellowHost()
        h.dispatch(InkindianyellowEvent.SetConcentrate(0.5f))
        h.dispatch(InkindianyellowEvent.SetConcentrate(Float.NaN))
        assertEquals(InkindianyellowStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(InkindianyellowEvent.SetMinutes(120))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InkindianyellowMark.REJECTED, h.lastMark)
    }

    @Test
    fun `infinite concentrate enters failed`() {
        val h = InkindianyellowHost()
        h.dispatch(InkindianyellowEvent.SetConcentrate(0.5f))
        h.dispatch(InkindianyellowEvent.SetConcentrate(Float.POSITIVE_INFINITY))
        assertEquals(InkindianyellowStage.Failed, h.stage)
        assertTrue(h.reason != null)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = InkindianyellowHost()
        h.dispatch(InkindianyellowEvent.SetConcentrate(0.5f))
        h.dispatch(InkindianyellowEvent.SetMinutes(120))
        h.dispatch(InkindianyellowEvent.Reset)
        assertEquals(InkindianyellowStage.Empty, h.stage)
        assertEquals(0f, h.state.radiance, 1e-4f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `degraded persists after later compliant input`() {
        val h = InkindianyellowHost()
        h.dispatch(InkindianyellowEvent.SetConcentrate(1.5f))
        h.dispatch(InkindianyellowEvent.SetConcentrate(0.5f))
        assertEquals(InkindianyellowStage.Degraded, h.stage)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = InkindianyellowHost()
        h.dispatch(InkindianyellowEvent.SetConcentrate(1.5f))
        h.dispatch(InkindianyellowEvent.SetMinutes(120))
        h.dispatch(InkindianyellowEvent.SetMinutes(120))
        val snap = h.stats.snapshot()
        assertEquals(3, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = InkindianyellowStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `failed reason names concentrate field`() {
        val h = InkindianyellowHost()
        h.dispatch(InkindianyellowEvent.SetConcentrate(0.5f))
        h.dispatch(InkindianyellowEvent.SetConcentrate(Float.NaN))
        assertTrue(h.reason!!.contains("浓缩度"))
    }

    @Test
    fun `reset after failed clears reason and mark`() {
        val h = InkindianyellowHost()
        h.dispatch(InkindianyellowEvent.SetConcentrate(0.5f))
        h.dispatch(InkindianyellowEvent.SetConcentrate(Float.POSITIVE_INFINITY))
        h.dispatch(InkindianyellowEvent.Reset)
        assertEquals(InkindianyellowStage.Empty, h.stage)
        assertEquals(null, h.reason)
        assertEquals(InkindianyellowMark.PLAIN, h.lastMark)
    }

    @Test
    fun `second concentrate dispatch does not double count skinned`() {
        val h = InkindianyellowHost()
        h.dispatch(InkindianyellowEvent.SetConcentrate(0.5f))
        h.dispatch(InkindianyellowEvent.SetMinutes(30))
        assertEquals(1, h.stats.skinnedCount)
        h.dispatch(InkindianyellowEvent.SetConcentrate(0.8f))
        assertEquals(1, h.stats.skinnedCount)
    }
}
