package io.legado.app.core.host.inkparticle

import io.legado.app.core.host.inkparticle.InkMark
import io.legado.app.core.host.inkparticle.InkParticleEvent
import io.legado.app.core.host.inkparticle.InkParticleHost
import io.legado.app.core.host.inkparticle.InkParticleStats
import io.legado.app.core.host.inkparticle.InkStage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 墨爆粒子状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class InkParticleHostTest {

    private fun hostAfter(vararg fps: Float): InkParticleHost {
        val h = InkParticleHost()
        fps.forEach { h.dispatch(InkParticleEvent.Frame(it)) }
        return h
    }

    @Test
    fun `fresh host starts empty with six hundred target`() {
        val h = InkParticleHost()
        assertEquals(InkStage.Empty, h.stage)
        assertEquals(0f, h.state.fps, 1e-4f)
        assertEquals(600, h.state.budget.target)
        assertEquals(0, h.state.emitted)
        assertEquals(0, h.state.dropped)
    }

    @Test
    fun `high fps frame lands ready on full target budget`() {
        val h = hostAfter(60f)
        assertEquals(InkStage.Ready, h.stage)
        assertEquals(60f, h.state.fps, 1e-4f)
        assertEquals(600, h.budgetCapacity)
    }

    @Test
    fun `mid fps tier keeps seventy percent budget and counts tier switch`() {
        val h = hostAfter(60f, 40f)
        assertEquals(420, h.budgetCapacity)
        assertEquals(1, h.stats.tierSwitchCount)
    }

    @Test
    fun `low fps tier keeps forty percent budget`() {
        val h = hostAfter(20f)
        assertEquals(240, h.budgetCapacity)
    }

    @Test
    fun `burst within budget emits and accumulates`() {
        val h = hostAfter(60f)
        h.dispatch(InkParticleEvent.Burst(120))
        assertEquals(120, h.state.emitted)
        assertEquals(120, h.state.budget.current)
        assertEquals(0, h.state.dropped)
    }

    @Test
    fun `burst over budget drops overflow without overshooting`() {
        val h = hostAfter(60f)
        h.dispatch(InkParticleEvent.Burst(900))
        assertEquals(600, h.state.emitted)
        assertEquals(600, h.state.budget.current)
        assertEquals(300, h.state.dropped)
        // 丢弃占比 300/(600+300)≈0.333>0.3 触发自动降档，lastMark=AUTO_DOWN（Host.kt:229）覆盖 DROPPED
        assertEquals(InkMark.AUTO_DOWN, h.lastMark)
        assertEquals(InkStage.Degraded, h.stage)
    }

    @Test
    fun `invalid quality name falls back to mid and counts invalid`() {
        val h = hostAfter(60f)
        h.dispatch(InkParticleEvent.SetQuality("NEON"))
        assertEquals("MID", h.state.budget.quality)
        assertEquals(InkMark.INVALID, h.lastMark)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `quality coefficients apply high mid low on full fps tier`() {
        val high = hostAfter(60f)
        high.dispatch(InkParticleEvent.SetQuality("HIGH"))
        assertEquals(600, high.budgetCapacity)

        val mid = hostAfter(60f)
        mid.dispatch(InkParticleEvent.SetQuality("MID"))
        assertEquals(450, mid.budgetCapacity)

        val low = hostAfter(60f)
        low.dispatch(InkParticleEvent.SetQuality("LOW"))
        assertEquals(300, low.budgetCapacity)
    }

    @Test
    fun `frame boundary resets current but keeps emitted across frames`() {
        val h = hostAfter(60f)
        h.dispatch(InkParticleEvent.Burst(100))
        assertEquals(100, h.state.budget.current)
        h.dispatch(InkParticleEvent.Frame(58f))
        assertEquals(0, h.state.budget.current)
        assertEquals(100, h.state.emitted)
    }

    @Test
    fun `drop ratio above threshold auto downs quality one notch`() {
        val h = hostAfter(20f)
        h.dispatch(InkParticleEvent.SetQuality("HIGH"))
        h.dispatch(InkParticleEvent.Burst(240))
        h.dispatch(InkParticleEvent.Burst(200))
        assertEquals(200, h.state.dropped)
        assertEquals(1, h.stats.autoDownCount)
        assertEquals("MID", h.state.budget.quality)
        assertEquals(InkMark.AUTO_DOWN, h.lastMark)
    }

    @Test
    fun `burst in empty stage is rejected without state change`() {
        val h = InkParticleHost()
        h.dispatch(InkParticleEvent.Burst(50))
        assertEquals(0, h.state.emitted)
        assertEquals(0, h.state.dropped)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InkMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite fps enters failed with reason`() {
        val h = InkParticleHost()
        h.dispatch(InkParticleEvent.Frame(Float.NaN))
        assertEquals(InkStage.Failed, h.stage)
        assertTrue(h.reason != null)
    }

    @Test
    fun `reset returns to empty sentinel`() {
        val h = hostAfter(60f, 40f)
        h.dispatch(InkParticleEvent.Burst(300))
        h.dispatch(InkParticleEvent.Reset)
        assertEquals(InkStage.Empty, h.stage)
        assertEquals(0, h.state.emitted)
        assertEquals(0, h.state.dropped)
        assertEquals(0, h.state.budget.current)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = hostAfter(60f)
        h.dispatch(InkParticleEvent.Burst(700))
        h.dispatch(InkParticleEvent.SetQuality("BAD"))
        val snap = h.stats.snapshot()
        assertEquals(3, snap["eventTotal"])
        assertEquals(100, snap["droppedCount"])
        assertEquals(1, snap["invalidCount"])
        val emptySnap = InkParticleStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `negative burst count is rejected`() {
        val h = hostAfter(60f)
        h.dispatch(InkParticleEvent.Burst(-30))
        assertEquals(0, h.state.emitted)
        assertEquals(1, h.stats.rejectedCount)
    }

    @Test
    fun `failed reason names fps field`() {
        val h = InkParticleHost()
        h.dispatch(InkParticleEvent.Frame(Float.NaN))
        assertTrue(h.reason!!.contains("帧率"))
    }

    @Test
    fun `reset after failed clears reason and mark`() {
        val h = InkParticleHost()
        h.dispatch(InkParticleEvent.Frame(Float.POSITIVE_INFINITY))
        h.dispatch(InkParticleEvent.Reset)
        assertEquals(InkStage.Empty, h.stage)
        assertEquals(null, h.reason)
        assertEquals(InkMark.PLAIN, h.lastMark)
    }

    @Test
    fun `tier boundary frames pick correct factor`() {
        val high = hostAfter(55f)
        assertEquals(600, high.budgetCapacity)
        val mid = hostAfter(30f)
        assertEquals(420, mid.budgetCapacity)
        val low = hostAfter(29f)
        assertEquals(240, low.budgetCapacity)
    }
}
