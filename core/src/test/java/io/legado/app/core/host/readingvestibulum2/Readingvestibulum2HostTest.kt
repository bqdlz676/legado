package io.legado.app.core.host.readingvestibulum2

import io.legado.app.core.host.readingvestibulum2.Readingvestibulum2Event
import io.legado.app.core.host.readingvestibulum2.Readingvestibulum2Host
import io.legado.app.core.host.readingvestibulum2.Readingvestibulum2Mark
import io.legado.app.core.host.readingvestibulum2.Readingvestibulum2Stage
import io.legado.app.core.host.readingvestibulum2.Readingvestibulum2Stats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 前庭状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class Readingvestibulum2HostTest {

    @Test
    fun `fresh host starts empty with zero threshold and not narrow`() {
        val h = Readingvestibulum2Host()
        assertEquals(Readingvestibulum2Stage.Empty, h.stage)
        assertEquals(0f, h.state.threshold, 1e-6f)
        assertFalse(h.state.narrow)
    }

    @Test
    fun `set depth lands ready with configured depth`() {
        val h = Readingvestibulum2Host()
        h.dispatch(Readingvestibulum2Event.SetDepth(2300))
        assertEquals(Readingvestibulum2Stage.Ready, h.stage)
        assertEquals(2300, h.state.spec.depthMm)
    }

    @Test
    fun `full depth and full opening compute full threshold`() {
        val h = Readingvestibulum2Host()
        h.dispatch(Readingvestibulum2Event.SetDepth(4000))
        h.dispatch(Readingvestibulum2Event.SetOpening(2400))
        assertEquals(1f, h.state.threshold, 1e-6f)
        assertEquals(Readingvestibulum2Stage.Ready, h.stage)
    }

    @Test
    fun `minimum depth and minimum opening compute low threshold`() {
        val h = Readingvestibulum2Host()
        h.dispatch(Readingvestibulum2Event.SetDepth(600))
        h.dispatch(Readingvestibulum2Event.SetOpening(400))
        assertEquals(0.1583f, h.state.threshold, 1e-3f)
    }

    @Test
    fun `mid depth and mid opening compute mid threshold`() {
        val h = Readingvestibulum2Host()
        h.dispatch(Readingvestibulum2Event.SetDepth(2300))
        h.dispatch(Readingvestibulum2Event.SetOpening(1400))
        assertEquals(0.5792f, h.state.threshold, 1e-3f)
    }

    @Test
    fun `depth below six hundred and above four thousand both clamp`() {
        val h = Readingvestibulum2Host()
        h.dispatch(Readingvestibulum2Event.SetDepth(100))
        assertEquals(600, h.state.spec.depthMm)
        h.dispatch(Readingvestibulum2Event.SetDepth(5000))
        assertEquals(4000, h.state.spec.depthMm)
        assertEquals(2, h.stats.clampedCount)
        assertEquals(Readingvestibulum2Stage.Degraded, h.stage)
    }

    @Test
    fun `opening below four hundred and above two thousand four hundred both clamp`() {
        val h = Readingvestibulum2Host()
        h.dispatch(Readingvestibulum2Event.SetDepth(2300))
        h.dispatch(Readingvestibulum2Event.SetOpening(200))
        assertEquals(400, h.state.spec.openingMm)
        h.dispatch(Readingvestibulum2Event.SetOpening(3000))
        assertEquals(2400, h.state.spec.openingMm)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `six fifty opening marks narrow and counts`() {
        val h = Readingvestibulum2Host()
        h.dispatch(Readingvestibulum2Event.SetDepth(2300))
        h.dispatch(Readingvestibulum2Event.SetOpening(650))
        assertTrue(h.state.narrow)
        assertEquals(1, h.stats.narrowCount)
        assertEquals(Readingvestibulum2Stage.Degraded, h.stage)
        assertEquals(Readingvestibulum2Mark.NARROW, h.lastMark)
    }

    @Test
    fun `seven hundred opening stays not narrow`() {
        val h = Readingvestibulum2Host()
        h.dispatch(Readingvestibulum2Event.SetDepth(2300))
        h.dispatch(Readingvestibulum2Event.SetOpening(700))
        assertFalse(h.state.narrow)
        assertEquals(0, h.stats.narrowCount)
    }

    @Test
    fun `repeated same depth is idempotent and state unchanged`() {
        val h = Readingvestibulum2Host()
        h.dispatch(Readingvestibulum2Event.SetDepth(2300))
        val before = h.state.threshold
        h.dispatch(Readingvestibulum2Event.SetDepth(2300))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(Readingvestibulum2Mark.IDEMPOTENT, h.lastMark)
        assertEquals(before, h.state.threshold, 1e-6f)
        assertEquals(2300, h.state.spec.depthMm)
    }

    @Test
    fun `opening before depth is rejected and stays empty`() {
        val h = Readingvestibulum2Host()
        h.dispatch(Readingvestibulum2Event.SetOpening(1000))
        assertEquals(Readingvestibulum2Stage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(Readingvestibulum2Mark.REJECTED, h.lastMark)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats and snapshot baseline zero`() {
        val h = Readingvestibulum2Host()
        h.dispatch(Readingvestibulum2Event.SetDepth(100))
        h.dispatch(Readingvestibulum2Event.SetOpening(3000))
        h.dispatch(Readingvestibulum2Event.Reset)
        assertEquals(Readingvestibulum2Stage.Empty, h.stage)
        assertEquals(0, h.state.spec.depthMm)
        assertTrue(h.stats.eventTotal > 0)
        assertTrue(h.stats.clampedCount > 0)
        val snap = h.stats.snapshot()
        assertEquals(3, snap["eventTotal"])
        assertEquals(2, snap["clampedCount"])
        val emptySnap = Readingvestibulum2Stats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    // 主路径：成对合规输入各计一次成功，successCount=2。
    @Test
    fun `success count accumulates on accepted pair`() {
        val h = Readingvestibulum2Host()
        h.dispatch(Readingvestibulum2Event.SetDepth(2300))
        h.dispatch(Readingvestibulum2Event.SetOpening(1400))
        assertEquals(2, h.stats.successCount)
    }

    // 边界：只设中位进深 2000、门宽未设取 0，过渡感 = 2000/4000×0.5 + 0/2400×0.5 = 0.25；门宽未设前不判狭窄。
    @Test
    fun `depth only blends zero opening part`() {
        val h = Readingvestibulum2Host()
        h.dispatch(Readingvestibulum2Event.SetDepth(2000))
        assertEquals(0.25f, h.state.threshold, 1e-6f)
        assertFalse(h.state.narrow)
    }
}
