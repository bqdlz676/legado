package io.legado.app.core.host.brushtip

import io.legado.app.core.host.brushtip.BrushtipEvent
import io.legado.app.core.host.brushtip.BrushtipMark
import io.legado.app.core.host.brushtip.BrushtipStage
import io.legado.app.core.host.brushtip.BrushtipHost
import io.legado.app.core.host.brushtip.BrushtipStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 笔锋状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class BrushtipHostTest {

    private fun host() = BrushtipHost()

    @Test
    fun `initial state is empty with baseline width`() {
        val h = host()
        assertEquals(0, h.state.samples.size)
        assertEquals(4.0f, h.state.width, 0.0001f)
        assertEquals(0f, h.state.taper, 0.0001f)
        assertEquals(BrushtipStage.Empty, h.stage)
    }

    @Test
    fun `begin leaves ready and clears buffer`() {
        val h = host()
        h.dispatch(BrushtipEvent.Begin)
        assertEquals(BrushtipStage.Ready, h.stage)
        assertEquals(0, h.state.samples.size)
        assertEquals(BrushtipMark.PLAIN, h.lastMark)
    }

    @Test
    fun `feed valid sample appends and computes width`() {
        val h = host()
        h.dispatch(BrushtipEvent.Begin)
        h.dispatch(BrushtipEvent.Feed(speed = 1.5f, pressure = 0.5f))
        assertEquals(1, h.state.samples.size)
        // 4.0 × (1 − 0.5×0.6) × (0.4 + 0.5×0.6) = 4.0 × 0.7 × 0.7 = 1.96
        assertEquals(1.96f, h.state.width, 0.001f)
        assertEquals(BrushtipMark.PLAIN, h.lastMark)
        assertEquals(BrushtipStage.Ready, h.stage)
    }

    @Test
    fun `nan sample rejected and not appended`() {
        val h = host()
        h.dispatch(BrushtipEvent.Begin)
        h.dispatch(BrushtipEvent.Feed(speed = Float.NaN, pressure = 0.5f))
        assertEquals(0, h.state.samples.size)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(BrushtipMark.REJECTED, h.lastMark)
        assertEquals(BrushtipStage.Degraded, h.stage)
    }

    @Test
    fun `infinite pressure rejected`() {
        val h = host()
        h.dispatch(BrushtipEvent.Begin)
        h.dispatch(BrushtipEvent.Feed(speed = 1f, pressure = Float.POSITIVE_INFINITY))
        assertEquals(0, h.state.samples.size)
        assertEquals(1, h.stats.rejectedCount)
    }

    @Test
    fun `speed and pressure out of range clamped`() {
        val h = host()
        h.dispatch(BrushtipEvent.Begin)
        h.dispatch(BrushtipEvent.Feed(speed = 6f, pressure = 2f))
        val sample = h.state.samples.first()
        assertEquals(3f, sample.speed, 0.0001f)
        assertEquals(1f, sample.pressure, 0.0001f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(BrushtipMark.CLAMPED, h.lastMark)
        assertEquals(BrushtipStage.Degraded, h.stage)
    }

    @Test
    fun `negative speed and pressure clamped to zero`() {
        val h = host()
        h.dispatch(BrushtipEvent.Begin)
        h.dispatch(BrushtipEvent.Feed(speed = -2f, pressure = -0.4f))
        val sample = h.state.samples.first()
        assertEquals(0f, sample.speed, 0.0001f)
        assertEquals(0f, sample.pressure, 0.0001f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `width clamps to lower bound at fast and light`() {
        val h = host()
        h.dispatch(BrushtipEvent.Begin)
        h.dispatch(BrushtipEvent.Feed(speed = 3f, pressure = 0f))
        assertEquals(1.0f, h.state.width, 0.0001f)
    }

    @Test
    fun `width at rest and full pressure equals baseline`() {
        val h = host()
        h.dispatch(BrushtipEvent.Begin)
        h.dispatch(BrushtipEvent.Feed(speed = 0f, pressure = 1f))
        assertEquals(4.0f, h.state.width, 0.0001f)
    }

    @Test
    fun `over capacity trims oldest`() {
        val h = host()
        h.dispatch(BrushtipEvent.Begin)
        repeat(BrushtipHost.MAX_SAMPLES) {
            h.dispatch(BrushtipEvent.Feed(speed = 1f, pressure = 0.5f))
        }
        h.dispatch(BrushtipEvent.Feed(speed = 1f, pressure = 0.5f))
        assertEquals(BrushtipHost.MAX_SAMPLES, h.state.samples.size)
        assertEquals(1, h.stats.trimmedCount)
        assertEquals(BrushtipMark.TRIMMED, h.lastMark)
        assertEquals(BrushtipStage.Degraded, h.stage)
    }

    @Test
    fun `end sets taper reciprocal of last pressure`() {
        val h = host()
        h.dispatch(BrushtipEvent.Begin)
        h.dispatch(BrushtipEvent.Feed(speed = 1f, pressure = 0.5f))
        h.dispatch(BrushtipEvent.End)
        assertEquals(2.0f, h.state.taper, 0.0001f)
        assertEquals(1, h.stats.taperedCount)
        assertEquals(BrushtipMark.TAPERED, h.lastMark)
    }

    @Test
    fun `end with zero pressure taper falls back to one`() {
        val h = host()
        h.dispatch(BrushtipEvent.Begin)
        h.dispatch(BrushtipEvent.Feed(speed = 1f, pressure = 0f))
        h.dispatch(BrushtipEvent.End)
        assertEquals(1.0f, h.state.taper, 0.0001f)
    }

    @Test
    fun `end without sample taper falls back to one`() {
        val h = host()
        h.dispatch(BrushtipEvent.Begin)
        h.dispatch(BrushtipEvent.End)
        assertEquals(1.0f, h.state.taper, 0.0001f)
        assertEquals(1, h.stats.taperedCount)
    }

    @Test
    fun `reset restores empty snapshot`() {
        val h = host()
        h.dispatch(BrushtipEvent.Begin)
        h.dispatch(BrushtipEvent.Feed(speed = 1f, pressure = 0.5f))
        h.dispatch(BrushtipEvent.End)
        h.dispatch(BrushtipEvent.Reset)
        assertEquals(0, h.state.samples.size)
        assertEquals(0f, h.state.taper, 0.0001f)
        assertEquals(BrushtipStage.Empty, h.stage)
    }

    @Test
    fun `rejected feed leaves width untouched`() {
        val h = host()
        h.dispatch(BrushtipEvent.Begin)
        h.dispatch(BrushtipEvent.Feed(speed = 1f, pressure = 1f))
        val before = h.state.width
        h.dispatch(BrushtipEvent.Feed(speed = Float.NaN, pressure = 0.2f))
        assertEquals(before, h.state.width, 0.0001f)
    }

    @Test
    fun `stats snapshot keys and empty stats`() {
        val h = host()
        h.dispatch(BrushtipEvent.Begin)
        h.dispatch(BrushtipEvent.Feed(speed = 1f, pressure = 0.5f))
        val snap = h.stats.snapshot()
        assertEquals(5, snap.size)
        assertEquals(2, snap["eventTotal"])
        val empty = BrushtipStats.Empty
        assertEquals(0, empty.eventTotal)
        assertFalse(empty.snapshot().values.any { it != 0 })
    }

    @Test
    fun `reset retains accumulated counters`() {
        val h = host()
        h.dispatch(BrushtipEvent.Begin)
        h.dispatch(BrushtipEvent.Feed(speed = 1f, pressure = 0.5f))
        h.dispatch(BrushtipEvent.End)
        h.dispatch(BrushtipEvent.Reset)
        assertEquals(4, h.stats.eventTotal)
        assertEquals(1, h.stats.taperedCount)
        assertEquals(0, h.state.samples.size)
        assertEquals(0f, h.state.taper, 0.0001f)
        assertEquals(BrushtipStage.Empty, h.stage)
    }

    @Test
    fun `degraded mark stays after later valid feed`() {
        val h = host()
        h.dispatch(BrushtipEvent.Begin)
        h.dispatch(BrushtipEvent.Feed(speed = Float.NaN, pressure = 0.5f))
        h.dispatch(BrushtipEvent.Feed(speed = 1f, pressure = 0.5f))
        assertEquals(BrushtipStage.Degraded, h.stage)
        assertEquals(1, h.stats.rejectedCount)
    }

    @Test
    fun `mixed batch snapshot splits counters`() {
        val h = host()
        h.dispatch(BrushtipEvent.Begin)
        h.dispatch(BrushtipEvent.Feed(speed = 1f, pressure = 0.5f))
        h.dispatch(BrushtipEvent.Feed(speed = 6f, pressure = 2f))
        h.dispatch(BrushtipEvent.End)
        val snap = h.stats.snapshot()
        assertEquals(4, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["taperedCount"])
        assertEquals(0, snap["rejectedCount"])
    }
}
