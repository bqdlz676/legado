package io.legado.app.core.host.inksmalt

import io.legado.app.core.host.inksmalt.InksmaltEvent
import io.legado.app.core.host.inksmalt.InksmaltHost
import io.legado.app.core.host.inksmalt.InksmaltMark
import io.legado.app.core.host.inksmalt.InksmaltStage
import io.legado.app.core.host.inksmalt.InksmaltStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 雪青墨状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class InksmaltHostTest {

    @Test
    fun `fresh host starts empty with zero clarity`() {
        val h = InksmaltHost()
        assertEquals(InksmaltStage.Empty, h.stage)
        assertEquals(0f, h.state.clarity, 0.0001f)
        assertFalse(h.state.purpling)
    }

    @Test
    fun `moderate cobalt and sweet temp lands ready`() {
        val h = InksmaltHost()
        h.dispatch(InksmaltEvent.SetCobalt(30f))
        h.dispatch(InksmaltEvent.SetTemp(900f))
        assertEquals(InksmaltStage.Ready, h.stage)
        assertEquals(0.76f, h.state.clarity, 0.0001f)
        assertFalse(h.state.purpling)
        assertEquals(2, h.stats.successCount)
    }

    @Test
    fun `cobalt above fifty clamps to max`() {
        val h = InksmaltHost()
        h.dispatch(InksmaltEvent.SetCobalt(60f))
        assertEquals(50f, h.state.spec.cobaltG, 0.0001f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(InksmaltStage.Degraded, h.stage)
    }

    @Test
    fun `cobalt below zero clamps to min`() {
        val h = InksmaltHost()
        h.dispatch(InksmaltEvent.SetCobalt(-5f))
        assertEquals(0f, h.state.spec.cobaltG, 0.0001f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `temp above twelve hundred clamps to max`() {
        val h = InksmaltHost()
        h.dispatch(InksmaltEvent.SetCobalt(30f))
        h.dispatch(InksmaltEvent.SetTemp(1300f))
        assertEquals(1200f, h.state.spec.firingTempC, 0.0001f)
        assertEquals(1, h.stats.clampedCount)
        assertTrue(h.state.purpling)
        assertEquals(InksmaltMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `temp below six hundred clamps to min`() {
        val h = InksmaltHost()
        h.dispatch(InksmaltEvent.SetCobalt(30f))
        h.dispatch(InksmaltEvent.SetTemp(500f))
        assertEquals(600f, h.state.spec.firingTempC, 0.0001f)
        assertEquals(1, h.stats.clampedCount)
        assertFalse(h.state.purpling)
    }

    @Test
    fun `high firing temp marks purpling`() {
        val h = InksmaltHost()
        h.dispatch(InksmaltEvent.SetCobalt(30f))
        h.dispatch(InksmaltEvent.SetTemp(1150f))
        assertTrue(h.state.purpling)
        assertEquals(1, h.stats.purplingCount)
        assertEquals(InksmaltMark.PURPLING, h.lastMark)
        assertEquals(InksmaltStage.Degraded, h.stage)
    }

    @Test
    fun `temp exactly eleven hundred is not purpling`() {
        val h = InksmaltHost()
        h.dispatch(InksmaltEvent.SetCobalt(30f))
        h.dispatch(InksmaltEvent.SetTemp(1100f))
        assertFalse(h.state.purpling)
        assertEquals(0, h.stats.purplingCount)
    }

    @Test
    fun `repeated cobalt event is idempotent`() {
        val h = InksmaltHost()
        h.dispatch(InksmaltEvent.SetCobalt(30f))
        h.dispatch(InksmaltEvent.SetTemp(900f))
        h.dispatch(InksmaltEvent.SetCobalt(30f))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(InksmaltMark.IDEMPOTENT, h.lastMark)
    }

    @Test
    fun `repeated temp event is idempotent`() {
        val h = InksmaltHost()
        h.dispatch(InksmaltEvent.SetCobalt(30f))
        h.dispatch(InksmaltEvent.SetTemp(900f))
        val before = h.stats.successCount
        h.dispatch(InksmaltEvent.SetTemp(900f))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(InksmaltMark.IDEMPOTENT, h.lastMark)
        assertEquals(before, h.stats.successCount)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = InksmaltHost()
        h.dispatch(InksmaltEvent.SetCobalt(30f))
        h.dispatch(InksmaltEvent.SetTemp(900f))
        h.dispatch(InksmaltEvent.Reset)
        assertEquals(InksmaltStage.Empty, h.stage)
        assertEquals(0f, h.state.clarity, 0.0001f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `snapshot carries counters and empty baseline all zero`() {
        val h = InksmaltHost()
        h.dispatch(InksmaltEvent.SetCobalt(60f))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        val emptySnap = InksmaltStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `temp event before cobalt is rejected`() {
        val h = InksmaltHost()
        h.dispatch(InksmaltEvent.SetTemp(900f))
        assertEquals(InksmaltStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InksmaltMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite cobalt lands failed and later rejected`() {
        val h = InksmaltHost()
        h.dispatch(InksmaltEvent.SetCobalt(Float.NaN))
        assertEquals(InksmaltStage.Failed, h.stage)
        assertEquals(0, h.stats.rejectedCount)
        h.dispatch(InksmaltEvent.SetCobalt(30f))
        assertEquals(InksmaltStage.Failed, h.stage)
        assertEquals(1, h.stats.rejectedCount)
    }

    @Test
    fun `full cobalt at sweet temp reaches unit clarity`() {
        val h = InksmaltHost()
        h.dispatch(InksmaltEvent.SetCobalt(50f))
        h.dispatch(InksmaltEvent.SetTemp(900f))
        assertEquals(1f, h.state.clarity, 0.0001f)
        assertFalse(h.state.purpling)
    }

    @Test
    fun `zero cobalt at low temp keeps low clarity`() {
        val h = InksmaltHost()
        h.dispatch(InksmaltEvent.SetCobalt(0f))
        h.dispatch(InksmaltEvent.SetTemp(600f))
        assertEquals(0.2f, h.state.clarity, 0.0001f)
        assertFalse(h.state.purpling)
        assertEquals(InksmaltStage.Ready, h.stage)
    }

    @Test
    fun `failed reason names cobalt field`() {
        val h = InksmaltHost()
        h.dispatch(InksmaltEvent.SetCobalt(Float.NaN))
        val reason = requireNotNull(h.reason) { "failed reason names cobalt field 用例应产出 reason" }
        assertTrue(reason.contains("钴料量"))
    }

    @Test
    fun `failed reason names temp field`() {
        val h = InksmaltHost()
        h.dispatch(InksmaltEvent.SetCobalt(30f))
        h.dispatch(InksmaltEvent.SetTemp(Float.NaN))
        val reason = requireNotNull(h.reason) { "failed reason names temp field 用例应产出 reason" }
        assertTrue(reason.contains("烧成温"))
    }

    @Test
    fun `reset after failed clears reason and mark`() {
        val h = InksmaltHost()
        h.dispatch(InksmaltEvent.SetCobalt(Float.POSITIVE_INFINITY))
        h.dispatch(InksmaltEvent.Reset)
        assertEquals(InksmaltStage.Empty, h.stage)
        assertEquals(null, h.reason)
        assertEquals(InksmaltMark.PLAIN, h.lastMark)
    }
}
