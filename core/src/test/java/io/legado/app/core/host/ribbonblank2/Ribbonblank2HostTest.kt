package io.legado.app.core.host.ribbonblank2

import io.legado.app.core.host.ribbonblank2.Blank2Kind
import io.legado.app.core.host.ribbonblank2.Ribbonblank2Event
import io.legado.app.core.host.ribbonblank2.Ribbonblank2Host
import io.legado.app.core.host.ribbonblank2.Ribbonblank2Stage
import io.legado.app.core.host.ribbonblank2.Ribbonblank2Stats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 丝带空态单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class Ribbonblank2HostTest {

    @Test
    fun `fresh host starts empty with none baseline`() {
        val h = Ribbonblank2Host()
        assertEquals(Ribbonblank2Stage.Empty, h.stage)
        assertEquals(Blank2Kind.None, h.state.kind)
        assertEquals(0, h.state.reasonCode)
    }

    @Test
    fun `healthy ribbon yields ready state with blank keys`() {
        val h = Ribbonblank2Host()
        h.dispatch(Ribbonblank2Event.Assess(length = 120, width = 16, phasePresent = true, nowMs = 1000L))
        assertEquals(Ribbonblank2Stage.Ready, h.stage)
        assertEquals(Blank2Kind.None, h.state.kind)
        assertEquals("", h.state.copyKey)
        assertEquals("", h.state.suggestion)
        assertEquals(0, h.state.reasonCode)
    }

    @Test
    fun `zero length maps to empty copy key and reason code one`() {
        val h = Ribbonblank2Host()
        h.dispatch(Ribbonblank2Event.Assess(length = 0, width = 16, phasePresent = true, nowMs = 1000L))
        assertEquals(Ribbonblank2Stage.Empty, h.stage)
        assertEquals(Blank2Kind.ZeroLength, h.state.kind)
        assertEquals("ribbon.blank2.zero", h.state.copyKey)
        assertEquals("ribbon.blank2.zero.tip", h.state.suggestion)
        assertEquals(1, h.state.reasonCode)
    }

    @Test
    fun `negative width maps to degraded width copy key and reason code two`() {
        val h = Ribbonblank2Host()
        h.dispatch(Ribbonblank2Event.Assess(length = 120, width = -2, phasePresent = true, nowMs = 1000L))
        assertEquals(Ribbonblank2Stage.Degraded, h.stage)
        assertEquals(Blank2Kind.IllegalWidth, h.state.kind)
        assertEquals("ribbon.blank2.width", h.state.copyKey)
        assertEquals("ribbon.blank2.width.tip", h.state.suggestion)
        assertEquals(2, h.state.reasonCode)
    }

    @Test
    fun `missing phase maps to degraded phase copy key and reason code three`() {
        val h = Ribbonblank2Host()
        h.dispatch(Ribbonblank2Event.Assess(length = 120, width = 16, phasePresent = false, nowMs = 1000L))
        assertEquals(Ribbonblank2Stage.Degraded, h.stage)
        assertEquals(Blank2Kind.MissingPhase, h.state.kind)
        assertEquals("ribbon.blank2.phase", h.state.copyKey)
        assertEquals("ribbon.blank2.phase.tip", h.state.suggestion)
        assertEquals(3, h.state.reasonCode)
    }

    @Test
    fun `missing phase beats illegal width in priority`() {
        val h = Ribbonblank2Host()
        h.dispatch(Ribbonblank2Event.Assess(length = 10, width = -1, phasePresent = false, nowMs = 1000L))
        assertEquals(Blank2Kind.MissingPhase, h.state.kind)
        assertEquals(3, h.state.reasonCode)
    }

    @Test
    fun `missing phase beats zero length in priority`() {
        val h = Ribbonblank2Host()
        h.dispatch(Ribbonblank2Event.Assess(length = 0, width = 10, phasePresent = false, nowMs = 1000L))
        assertEquals(Blank2Kind.MissingPhase, h.state.kind)
        assertEquals(3, h.state.reasonCode)
    }

    @Test
    fun `illegal width beats zero length in priority`() {
        val h = Ribbonblank2Host()
        h.dispatch(Ribbonblank2Event.Assess(length = 0, width = -1, phasePresent = true, nowMs = 1000L))
        assertEquals(Blank2Kind.IllegalWidth, h.state.kind)
        assertEquals(2, h.state.reasonCode)
    }

    @Test
    fun `zero width counts as illegal width`() {
        val h = Ribbonblank2Host()
        h.dispatch(Ribbonblank2Event.Assess(length = 120, width = 0, phasePresent = true, nowMs = 1000L))
        assertEquals(Blank2Kind.IllegalWidth, h.state.kind)
        assertEquals(2, h.state.reasonCode)
    }

    @Test
    fun `negative length enters failed`() {
        val h = Ribbonblank2Host()
        h.dispatch(Ribbonblank2Event.Assess(length = -1, width = 16, phasePresent = true, nowMs = 1000L))
        assertEquals(Ribbonblank2Stage.Failed, h.stage)
        assertTrue(h.reason.isNotEmpty())
    }

    @Test
    fun `failed host rejects later events`() {
        val h = Ribbonblank2Host()
        h.dispatch(Ribbonblank2Event.Assess(length = -1, width = 16, phasePresent = true, nowMs = 1000L))
        h.dispatch(Ribbonblank2Event.Assess(length = 120, width = 16, phasePresent = true, nowMs = 1001L))
        assertEquals(1, h.stats.rejectedCount)
    }

    @Test
    fun `repeated identical assessment is idempotent`() {
        val h = Ribbonblank2Host()
        h.dispatch(Ribbonblank2Event.Assess(length = 0, width = 16, phasePresent = true, nowMs = 1000L))
        h.dispatch(Ribbonblank2Event.Assess(length = 0, width = 16, phasePresent = true, nowMs = 1001L))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(1, h.stats.assessedCount)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = Ribbonblank2Host()
        h.dispatch(Ribbonblank2Event.Assess(length = 0, width = 16, phasePresent = true, nowMs = 1000L))
        h.dispatch(Ribbonblank2Event.Reset)
        assertEquals(Ribbonblank2Stage.Empty, h.stage)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `zero length suggestion key is paired with main key`() {
        val h = Ribbonblank2Host()
        h.dispatch(Ribbonblank2Event.Assess(length = 0, width = 16, phasePresent = true, nowMs = 1000L))
        assertTrue(h.state.suggestion.startsWith("ribbon.blank2.zero"))
    }

    @Test
    fun `illegal width suggestion key is paired with main key`() {
        val h = Ribbonblank2Host()
        h.dispatch(Ribbonblank2Event.Assess(length = 120, width = -3, phasePresent = true, nowMs = 1000L))
        assertTrue(h.state.suggestion.startsWith("ribbon.blank2.width"))
    }

    @Test
    fun `missing phase suggestion key is paired with main key`() {
        val h = Ribbonblank2Host()
        h.dispatch(Ribbonblank2Event.Assess(length = 120, width = 16, phasePresent = false, nowMs = 1000L))
        assertTrue(h.state.suggestion.startsWith("ribbon.blank2.phase"))
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = Ribbonblank2Host()
        h.dispatch(Ribbonblank2Event.Assess(length = 120, width = -2, phasePresent = true, nowMs = 1000L))
        val snap = h.stats.snapshot()
        assertEquals(1L, snap["eventTotal"])
        assertEquals(1L, snap["assessedCount"])
        assertEquals(1L, snap["invalidCount"])
        assertEquals(1000L, snap["lastStamp"])
        val emptySnap = Ribbonblank2Stats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0L })
    }

    @Test
    fun `ready assessment does not count invalid branch`() {
        val h = Ribbonblank2Host()
        h.dispatch(Ribbonblank2Event.Assess(length = 120, width = 16, phasePresent = true, nowMs = 1000L))
        assertEquals(0, h.stats.invalidCount)
        assertEquals(1, h.stats.successCount)
    }
}
