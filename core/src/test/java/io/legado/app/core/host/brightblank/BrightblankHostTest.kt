package io.legado.app.core.host.brightblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 亮度空态识别单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 * 三类空态文案键与建议默认值直接钉死在断言里。
 */
class BrightblankHostTest {

    private fun probe(ambientKnown: Boolean, paramsValid: Boolean, scheduleKnown: Boolean, ms: Long = 0L) =
        BlankProbe(ambientKnown = ambientKnown, paramsValid = paramsValid, scheduleKnown = scheduleKnown, nowMs = ms)

    private fun accept(p: BlankProbe): BrightblankHost {
        val h = BrightblankHost()
        h.accept(BrightblankEvent.Probe(p))
        return h
    }

    @Test
    fun `all signals present yields none ready with zero defaults`() {
        val h = accept(probe(true, true, true))
        assertEquals(BlankKind.None, h.snapshot().kind)
        assertEquals("", h.snapshot().copyKey)
        assertFalse(h.snapshot().blank)
        assertEquals(BrightblankStage.Ready, h.stage())
        assertEquals(BrightblankMark.Ok, h.lastMark())
        assertEquals(0, h.snapshot().suggestedAmbient)
        assertEquals(0, h.snapshot().suggestedFloorBoost)
    }

    @Test
    fun `ambient unknown returns copy key and ambient default`() {
        val h = accept(probe(false, true, true))
        assertEquals(BlankKind.AmbientUnknown, h.snapshot().kind)
        assertEquals(BlankCopyKeys.AmbientUnknown, h.snapshot().copyKey)
        assertTrue(h.snapshot().blank)
        assertEquals(50, h.snapshot().suggestedAmbient)
        assertEquals(6, h.snapshot().suggestedFloorBoost)
        assertEquals(20, h.snapshot().suggestedKnee)
        assertEquals(BrightblankStage.Empty, h.stage())
        assertEquals(BrightblankMark.EmptySource, h.lastMark())
    }

    @Test
    fun `params invalid returns params copy key`() {
        val h = accept(probe(true, false, true))
        assertEquals(BlankKind.ParamsInvalid, h.snapshot().kind)
        assertEquals(BlankCopyKeys.ParamsInvalid, h.snapshot().copyKey)
        assertTrue(h.snapshot().blank)
        assertEquals(1, h.stats().paramsInvalid)
    }

    @Test
    fun `schedule missing returns schedule copy key`() {
        val h = accept(probe(true, true, false))
        assertEquals(BlankKind.ScheduleMissing, h.snapshot().kind)
        assertEquals(BlankCopyKeys.ScheduleMissing, h.snapshot().copyKey)
        assertEquals(360, h.snapshot().suggestedSunrise)
        assertEquals(1140, h.snapshot().suggestedSunset)
        assertEquals(1, h.stats().scheduleMissing)
    }

    @Test
    fun `priority picks params first when two signals missing`() {
        val h = accept(probe(false, false, true))
        assertEquals(BlankKind.ParamsInvalid, h.snapshot().kind)
        assertEquals(BrightblankMark.Degraded, h.lastMark())
        assertEquals(1, h.stats().degraded)
        assertEquals(BrightblankStage.Empty, h.stage())
    }

    @Test
    fun `ambient and schedule missing marks degraded`() {
        val h = accept(probe(false, true, false))
        assertEquals(BlankKind.AmbientUnknown, h.snapshot().kind)
        assertEquals(BrightblankMark.Degraded, h.lastMark())
        assertEquals(1, h.stats().degraded)
    }

    @Test
    fun `three signals missing still picks params and degrades`() {
        val h = accept(probe(false, false, false))
        assertEquals(BlankKind.ParamsInvalid, h.snapshot().kind)
        assertEquals(BrightblankMark.Degraded, h.lastMark())
        assertEquals(1, h.stats().degraded)
    }

    @Test
    fun `negative now ms fails with invalid mark`() {
        val h = accept(probe(true, true, true, -1L))
        assertEquals(BrightblankStage.Failed, h.stage())
        assertEquals(BrightblankMark.Invalid, h.lastMark())
        assertEquals(1, h.stats().invalid)
    }

    @Test
    fun `reset returns to baseline none state`() {
        val h = BrightblankHost()
        h.accept(BrightblankEvent.Probe(probe(false, true, true)))
        h.accept(BrightblankEvent.Reset)
        assertEquals(BlankKind.None, h.snapshot().kind)
        assertEquals(BrightblankStage.Empty, h.stage())
        assertFalse(h.snapshot().blank)
    }

    @Test
    fun `events counter increments on each probe`() {
        val h = BrightblankHost()
        h.accept(BrightblankEvent.Probe(probe(true, true, true)))
        h.accept(BrightblankEvent.Probe(probe(false, true, true)))
        assertEquals(2, h.stats().events)
        assertEquals(1, h.stats().ambientUnknown)
    }

    @Test
    fun `copy key constants are stable dotted keys`() {
        assertEquals("bright.blank.ambient_unknown", BlankCopyKeys.AmbientUnknown)
        assertEquals("bright.blank.params_invalid", BlankCopyKeys.ParamsInvalid)
        assertEquals("bright.blank.schedule_missing", BlankCopyKeys.ScheduleMissing)
    }

    @Test
    fun `empty stats baseline carries all zero`() {
        val emptySnap = BrightblankStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }
}
