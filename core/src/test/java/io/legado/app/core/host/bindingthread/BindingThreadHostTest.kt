package io.legado.app.core.host.bindingthread

import io.legado.app.core.host.bindingthread.BindingThreadEvent
import io.legado.app.core.host.bindingthread.BindingThreadHost
import io.legado.app.core.host.bindingthread.BindingThreadMark
import io.legado.app.core.host.bindingthread.BindingThreadStage
import io.legado.app.core.host.bindingthread.BindingThreadStats
import io.legado.app.core.host.bindingthread.Hole
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 线装书脊状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class BindingThreadHostTest {

    private fun hostWithHoles(vararg y: Float): BindingThreadHost {
        val h = BindingThreadHost()
        val holes = y.mapIndexed { index, value -> Hole(index = index, y = value) }
        h.dispatch(BindingThreadEvent.DataReady(holes))
        return h
    }

    @Test
    fun `fresh host starts empty with zero tension and stitched`() {
        val h = BindingThreadHost()
        assertEquals(BindingThreadStage.Empty, h.stage)
        assertTrue(h.state.holes.isEmpty())
        assertEquals(0f, h.state.tension, 1e-4f)
        assertEquals(0, h.state.stitched)
    }

    @Test
    fun `valid holes sort ascending by y stably`() {
        val h = hostWithHoles(0.8f, 0.2f, 0.5f, 0.2f)
        val ys = h.state.holes.map { it.y }
        assertEquals(listOf(0.2f, 0.2f, 0.5f, 0.8f), ys)
        // 同 y 保持输入原序：两个 0.2 的序号依次为 1 与 3
        assertEquals(listOf(1, 3), h.state.holes.filter { it.y == 0.2f }.map { it.index })
    }

    @Test
    fun `holes outside zero one are dropped and counted`() {
        val h = hostWithHoles(-0.1f, 0.2f, 1.4f, 0.6f, 0.9f)
        assertEquals(3, h.state.holes.size)
        assertEquals(2, h.stats.droppedCount)
        assertEquals(BindingThreadMark.DROPPED, h.lastMark)
    }

    @Test
    fun `dropped batch lands degraded`() {
        val h = hostWithHoles(2f, 0.2f, 0.6f)
        assertEquals(BindingThreadStage.Degraded, h.stage)
    }

    @Test
    fun `fewer than three holes is too few and stitched stays zero`() {
        val h = hostWithHoles(0.2f, 0.6f)
        assertEquals(BindingThreadStage.Degraded, h.stage)
        assertEquals(1, h.stats.tooFewCount)
        assertEquals(0, h.state.stitched)
        assertEquals(BindingThreadMark.TOO_FEW, h.lastMark)
    }

    @Test
    fun `pull rejected when host empty`() {
        val h = BindingThreadHost()
        h.dispatch(BindingThreadEvent.Pull(0.2f))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(BindingThreadMark.REJECTED, h.lastMark)
        assertEquals(0f, h.state.tension, 1e-4f)
    }

    @Test
    fun `pull rejected when too few holes`() {
        val h = hostWithHoles(0.2f, 0.6f)
        h.dispatch(BindingThreadEvent.Pull(0.3f))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(0f, h.state.tension, 1e-4f)
    }

    @Test
    fun `tension clamps to zero one both sides and counts clamped`() {
        val h = hostWithHoles(0.2f, 0.4f, 0.6f)
        h.dispatch(BindingThreadEvent.Pull(1.5f))
        assertEquals(1f, h.state.tension, 1e-4f)
        h.dispatch(BindingThreadEvent.Pull(-2f))
        assertEquals(0f, h.state.tension, 1e-4f)
        assertEquals(2, h.stats.clampedCount)
        assertEquals(BindingThreadMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `pull within range raises tension plain`() {
        val h = hostWithHoles(0.2f, 0.4f, 0.6f)
        h.dispatch(BindingThreadEvent.Pull(0.3f))
        assertEquals(0.3f, h.state.tension, 1e-4f)
        assertEquals(BindingThreadMark.PLAIN, h.lastMark)
        assertEquals(0, h.stats.clampedCount)
    }

    @Test
    fun `stitch increments stitched once per call`() {
        val h = hostWithHoles(0.2f, 0.4f, 0.6f)
        h.dispatch(BindingThreadEvent.Stitch)
        assertEquals(1, h.state.stitched)
        h.dispatch(BindingThreadEvent.Stitch)
        assertEquals(2, h.state.stitched)
    }

    @Test
    fun `stitch over hole cap is noop`() {
        val h = hostWithHoles(0.2f, 0.4f, 0.6f)
        repeat(3) { h.dispatch(BindingThreadEvent.Stitch) }
        h.dispatch(BindingThreadEvent.Stitch)
        assertEquals(3, h.state.stitched)
        assertEquals(1, h.stats.noopCount)
        assertEquals(BindingThreadMark.NOOP, h.lastMark)
    }

    @Test
    fun `stitch in too few batch is noop`() {
        val h = hostWithHoles(0.2f, 0.6f)
        h.dispatch(BindingThreadEvent.Stitch)
        assertEquals(0, h.state.stitched)
        assertEquals(1, h.stats.noopCount)
    }

    @Test
    fun `reset returns to empty sentinel`() {
        val h = hostWithHoles(0.2f, 0.4f, 0.6f)
        h.dispatch(BindingThreadEvent.Pull(0.5f))
        h.dispatch(BindingThreadEvent.Stitch)
        h.dispatch(BindingThreadEvent.Reset)
        assertEquals(BindingThreadStage.Empty, h.stage)
        assertTrue(h.state.holes.isEmpty())
        assertEquals(0f, h.state.tension, 1e-4f)
        assertEquals(0, h.state.stitched)
    }

    @Test
    fun `non finite hole enters failed with reason`() {
        val h = BindingThreadHost()
        h.dispatch(BindingThreadEvent.DataReady(listOf(Hole(0, Float.NaN), Hole(1, 0.4f), Hole(2, 0.6f))))
        assertEquals(BindingThreadStage.Failed, h.stage)
        assertTrue(h.reason != null)
    }

    @Test
    fun `clean batch lands ready`() {
        val h = hostWithHoles(0.2f, 0.4f, 0.6f)
        assertEquals(BindingThreadStage.Ready, h.stage)
        assertEquals(0, h.stats.droppedCount)
        assertEquals(0, h.stats.tooFewCount)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = hostWithHoles(2f, 0.2f, 0.4f, 0.6f)
        h.dispatch(BindingThreadEvent.Pull(3f))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["droppedCount"])
        assertEquals(1, snap["clampedCount"])
        val emptySnap = BindingThreadStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `clean three-event run accepted counters`() {
        val h = hostWithHoles(0.2f, 0.4f, 0.6f)
        h.dispatch(BindingThreadEvent.Pull(0.3f))
        h.dispatch(BindingThreadEvent.Stitch)
        assertEquals(3, h.stats.eventTotal)
        assertEquals(3, h.stats.successCount)
        assertEquals(0, h.stats.rejectedCount)
        assertEquals(0, h.stats.noopCount)
        val snap = h.stats.snapshot()
        assertEquals(3, snap["successCount"])
        assertEquals(0, snap["noopCount"])
    }

    @Test
    fun `failed stage locks out later plain events`() {
        val h = BindingThreadHost()
        h.dispatch(BindingThreadEvent.DataReady(listOf(Hole(0, Float.NaN))))
        assertTrue(h.reason != null)
        h.dispatch(BindingThreadEvent.Pull(0.3f))
        h.dispatch(BindingThreadEvent.DataReady(listOf(Hole(0, 0.2f), Hole(1, 0.4f), Hole(2, 0.6f))))
        assertEquals(BindingThreadStage.Failed, h.stage)
        assertTrue(h.reason != null)
        assertEquals(2, h.stats.rejectedCount)
        assertEquals(0, h.state.stitched)
    }

    @Test
    fun `empty host stitch is noop and pull rejected`() {
        val h = BindingThreadHost()
        h.dispatch(BindingThreadEvent.Stitch)
        assertEquals(1, h.stats.noopCount)
        assertEquals(0, h.state.stitched)
        h.dispatch(BindingThreadEvent.Pull(0.2f))
        assertEquals(1, h.stats.rejectedCount)
    }
}
