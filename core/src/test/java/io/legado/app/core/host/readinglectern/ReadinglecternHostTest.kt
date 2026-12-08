package io.legado.app.core.host.readinglectern

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 阅读诵经架状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ReadinglecternHostTest {

    @Test
    fun `fresh host starts empty with zero ease and no pinch`() {
        val h = ReadinglecternHost()
        assertEquals(ReadinglecternStage.Empty, h.stage)
        assertEquals(0f, h.state.pageEase, 1e-4f)
        assertFalse(h.state.pinching)
    }

    @Test
    fun `set slope seeds condition and lands ready`() {
        val h = ReadinglecternHost()
        h.dispatch(ReadinglecternEvent.SetSlope(35f))
        assertEquals(ReadinglecternStage.Ready, h.stage)
        assertEquals(35f, h.state.spec.slopeDeg, 1e-4f)
    }

    @Test
    fun `ideal slope and light clip yield high ease`() {
        val h = ReadinglecternHost()
        h.dispatch(ReadinglecternEvent.SetSlope(35f))
        h.dispatch(ReadinglecternEvent.SetClip(4f))
        // (1 − 0/60)×0.5 + (1 − 4/8)×0.5 = 0.5 + 0.25 = 0.75，不判夹伤。
        assertEquals(0.75f, h.state.pageEase, 1e-4f)
        assertFalse(h.state.pinching)
        assertEquals(ReadinglecternStage.Ready, h.stage)
    }

    @Test
    fun `slope below ten clamps to ten and counts clamped`() {
        val h = ReadinglecternHost()
        h.dispatch(ReadinglecternEvent.SetSlope(5f))
        assertEquals(10f, h.state.spec.slopeDeg, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ReadinglecternMark.CLAMPED, h.lastMark)
        assertEquals(ReadinglecternStage.Degraded, h.stage)
    }

    @Test
    fun `slope above sixty clamps to sixty`() {
        val h = ReadinglecternHost()
        h.dispatch(ReadinglecternEvent.SetSlope(80f))
        assertEquals(60f, h.state.spec.slopeDeg, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `negative clip clamps to zero and high clip clamps to eight`() {
        val h = ReadinglecternHost()
        h.dispatch(ReadinglecternEvent.SetSlope(35f))
        h.dispatch(ReadinglecternEvent.SetClip(-2f))
        assertEquals(0f, h.state.spec.clipForceN, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        h.dispatch(ReadinglecternEvent.SetClip(10f))
        assertEquals(8f, h.state.spec.clipForceN, 1e-4f)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `clip above six marks pinching and degrades`() {
        val h = ReadinglecternHost()
        h.dispatch(ReadinglecternEvent.SetSlope(35f))
        h.dispatch(ReadinglecternEvent.SetClip(7f))
        assertTrue(h.state.pinching)
        assertEquals(1, h.stats.pinchingCount)
        assertEquals(ReadinglecternMark.PINCHING, h.lastMark)
        assertEquals(ReadinglecternStage.Degraded, h.stage)
    }

    @Test
    fun `clip exactly six does not pinch`() {
        val h = ReadinglecternHost()
        h.dispatch(ReadinglecternEvent.SetSlope(35f))
        h.dispatch(ReadinglecternEvent.SetClip(6f))
        assertFalse(h.state.pinching)
        assertEquals(ReadinglecternMark.PLAIN, h.lastMark)
    }

    @Test
    fun `ideal slope and zero clip yield full ease`() {
        val h = ReadinglecternHost()
        h.dispatch(ReadinglecternEvent.SetSlope(35f))
        h.dispatch(ReadinglecternEvent.SetClip(0f))
        assertEquals(1f, h.state.pageEase, 1e-4f)
        assertFalse(h.state.pinching)
    }

    @Test
    fun `repeating same slope and clip is idempotent`() {
        val h = ReadinglecternHost()
        h.dispatch(ReadinglecternEvent.SetSlope(35f))
        h.dispatch(ReadinglecternEvent.SetClip(4f))
        h.dispatch(ReadinglecternEvent.SetSlope(35f))
        h.dispatch(ReadinglecternEvent.SetClip(4f))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(ReadinglecternMark.IDEMPOTENT, h.lastMark)
        assertEquals(0.75f, h.state.pageEase, 1e-4f)
    }

    @Test
    fun `set clip before slope is rejected and stays empty`() {
        val h = ReadinglecternHost()
        h.dispatch(ReadinglecternEvent.SetClip(4f))
        assertEquals(ReadinglecternStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ReadinglecternMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite slope enters failed and later events are rejected`() {
        val h = ReadinglecternHost()
        h.dispatch(ReadinglecternEvent.SetSlope(Float.NEGATIVE_INFINITY))
        assertEquals(ReadinglecternStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(ReadinglecternEvent.SetClip(4f))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ReadinglecternMark.REJECTED, h.lastMark)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ReadinglecternHost()
        h.dispatch(ReadinglecternEvent.SetSlope(35f))
        h.dispatch(ReadinglecternEvent.SetClip(4f))
        h.dispatch(ReadinglecternEvent.Reset)
        assertEquals(ReadinglecternStage.Empty, h.stage)
        assertEquals(0f, h.state.pageEase, 1e-4f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `degradation stays sticky after later compliant input`() {
        val h = ReadinglecternHost()
        h.dispatch(ReadinglecternEvent.SetSlope(5f))
        h.dispatch(ReadinglecternEvent.SetSlope(35f))
        assertEquals(ReadinglecternStage.Degraded, h.stage)
        assertTrue(h.state.spec.slopeDeg == 35f)
    }

    @Test
    fun `slope event does not double count pinch already flagged`() {
        val h = ReadinglecternHost()
        h.dispatch(ReadinglecternEvent.SetSlope(35f))
        h.dispatch(ReadinglecternEvent.SetClip(7f))
        h.dispatch(ReadinglecternEvent.SetSlope(30f))
        assertEquals(1, h.stats.pinchingCount)
        assertTrue(h.state.pinching)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = ReadinglecternHost()
        h.dispatch(ReadinglecternEvent.SetSlope(5f))
        h.dispatch(ReadinglecternEvent.SetSlope(5f))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = ReadinglecternStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `nan slope enters failed`() {
        val h = ReadinglecternHost()
        h.dispatch(ReadinglecternEvent.SetSlope(Float.NaN))
        assertEquals(ReadinglecternStage.Failed, h.stage)
        assertTrue(h.reason != null)
    }
}
