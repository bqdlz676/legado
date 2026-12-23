package io.legado.app.core.host.shelfdentil2

import org.junit.Test
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue

/**
 * 檐齿状态机单测：逐条对照派单判据①–⑥，断言均为具体值——改坏行为即变红。
 */
class Shelfdentil2HostTest {

    private fun fresh(seed: DentilSpec = DentilSpec(toothDepth = 0.5f, spacing = 4)) =
        Shelfdentil2Host(seed)

    @Test
    fun `fresh host starts blank with seed rhythm`() {
        val h = fresh()
        assertEquals(DentilStage.Blank, h.stage)
        assertEquals(0.5f, h.state.spec.toothDepth, 1e-6f)
        assertEquals(4, h.state.spec.spacing)
        assertEquals(0, h.state.teeth)
    }

    @Test
    fun `depth outside zero one is clamped`() {
        val h = fresh()
        h.dispatch(Shelfdentil2Event.SetDepth(-0.2f))
        assertEquals(0f, h.state.spec.toothDepth, 1e-6f)
        h.dispatch(Shelfdentil2Event.SetDepth(1.3f))
        assertEquals(1f, h.state.spec.toothDepth, 1e-6f)
        assertEquals(2, h.stats.clampedCount)
        assertEquals(DentilMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `spacing outside one ten is clamped`() {
        val h = fresh()
        h.dispatch(Shelfdentil2Event.SetSpacing(0))
        assertEquals(1, h.state.spec.spacing)
        h.dispatch(Shelfdentil2Event.SetSpacing(11))
        assertEquals(10, h.state.spec.spacing)
        assertEquals(2, h.stats.clampedCount)
        assertEquals(DentilMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `rhythm follows depth weight eighty five and spacing weight one`() {
        val h = fresh(DentilSpec(toothDepth = 1f, spacing = 10))
        // 判据③：min(1, 1×0.85 + 10×0.01) = 0.95
        assertEquals(0.95f, h.state.rhythm, 1e-6f)
    }

    @Test
    fun `carve increments teeth and crosses spacing into rhythmical`() {
        val h = fresh(DentilSpec(toothDepth = 0.6f, spacing = 2))
        h.dispatch(Shelfdentil2Event.Carve)
        assertEquals(1, h.state.teeth)
        assertEquals(DentilStage.Marked, h.stage)
        h.dispatch(Shelfdentil2Event.Carve)
        assertEquals(2, h.state.teeth)
        assertFalse(h.state.teeth > 2)
        h.dispatch(Shelfdentil2Event.Carve)
        assertEquals(3, h.state.teeth)
        assertEquals(DentilStage.Rhythmical, h.stage)
        assertEquals(DentilMark.RHYTHMICAL, h.lastMark)
        assertEquals(1, h.stats.rhythmicalCount)
    }

    @Test
    fun `repeated identical depth and spacing are idempotent`() {
        val h = fresh()
        h.dispatch(Shelfdentil2Event.SetDepth(0.5f))
        h.dispatch(Shelfdentil2Event.SetSpacing(4))
        h.dispatch(Shelfdentil2Event.SetDepth(0.5f))
        h.dispatch(Shelfdentil2Event.SetSpacing(4))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(DentilMark.IDEMPOTENT, h.lastMark)
        assertEquals(2, h.stats.successCount)
    }

    @Test
    fun `four stages blank marked rhythmical reset are reachable`() {
        val h = fresh(DentilSpec(toothDepth = 0.5f, spacing = 1))
        assertEquals(DentilStage.Blank, h.stage)
        h.dispatch(Shelfdentil2Event.SetDepth(0.5f))
        assertEquals(DentilStage.Marked, h.stage)
        h.dispatch(Shelfdentil2Event.Carve)
        h.dispatch(Shelfdentil2Event.Carve)
        assertEquals(DentilStage.Rhythmical, h.stage)
        h.dispatch(Shelfdentil2Event.Reset)
        assertEquals(DentilStage.Reset, h.stage)
    }

    @Test
    fun `lower edge depth zero spacing one yields minimal rhythm`() {
        val h = fresh(DentilSpec(toothDepth = 0f, spacing = 1))
        // 判据③下界：0×0.85 + 1×0.01 = 0.01
        assertEquals(0.01f, h.state.rhythm, 1e-6f)
        assertEquals(0, h.state.teeth)
    }

    @Test
    fun `upper edge depth one spacing ten stays within band`() {
        val h = fresh(DentilSpec(toothDepth = 1f, spacing = 10))
        assertEquals(1f, h.state.spec.toothDepth, 1e-6f)
        assertEquals(10, h.state.spec.spacing)
        assertTrue(h.state.rhythm <= 1f)
    }

    @Test
    fun `non finite depth enters invalid`() {
        val h = fresh()
        h.dispatch(Shelfdentil2Event.SetDepth(Float.NaN))
        assertEquals(DentilMark.INVALID, h.lastMark)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `reset restores seed but keeps accumulated stats`() {
        val h = fresh()
        h.dispatch(Shelfdentil2Event.SetDepth(0.8f))
        h.dispatch(Shelfdentil2Event.Carve)
        h.dispatch(Shelfdentil2Event.Reset)
        assertEquals(DentilStage.Reset, h.stage)
        assertEquals(0, h.state.teeth)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `stats snapshot carries counters and merge is associative`() {
        val h = fresh()
        h.dispatch(Shelfdentil2Event.SetDepth(1.3f))
        h.dispatch(Shelfdentil2Event.Carve)
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        val a = Shelfdentil2Stats.Empty.bump("successCount").bump("clampedCount")
        val b = Shelfdentil2Stats.Empty.bump("successCount")
        val c = Shelfdentil2Stats.Empty.bump("idempotentCount")
        assertEquals(a.merge(b).merge(c), a.merge(b.merge(c)))
        assertEquals(a, Shelfdentil2Stats.Empty.merge(a))
        assertTrue(Shelfdentil2Stats.Empty.snapshot().values.all { it == 0 })
    }
}
