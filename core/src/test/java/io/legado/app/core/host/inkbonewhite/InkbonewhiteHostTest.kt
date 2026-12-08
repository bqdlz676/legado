package io.legado.app.core.host.inkbonewhite

import io.legado.app.core.host.inkbonewhite.InkbonewhiteEvent
import io.legado.app.core.host.inkbonewhite.InkbonewhiteHost
import io.legado.app.core.host.inkbonewhite.InkbonewhiteMark
import io.legado.app.core.host.inkbonewhite.InkbonewhiteStage
import io.legado.app.core.host.inkbonewhite.InkbonewhiteStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 骨白状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class InkbonewhiteHostTest {

    @Test
    fun `fresh host starts empty with zero ivory and no bluish`() {
        val h = InkbonewhiteHost()
        assertEquals(InkbonewhiteStage.Empty, h.stage)
        assertEquals(0f, h.state.ivory, 1e-4f)
        assertFalse(h.state.bluish)
    }

    @Test
    fun `set white seeds condition and leaves host non empty`() {
        val h = InkbonewhiteHost()
        h.dispatch(InkbonewhiteEvent.SetWhite(0.5f))
        assertTrue(h.stage != InkbonewhiteStage.Empty)
        assertEquals(0.5f, h.state.spec.whiteness, 1e-4f)
        assertFalse(h.state.bluish)
    }

    @Test
    fun `full white with zero thinness stays ready at full ivory`() {
        val h = InkbonewhiteHost()
        h.dispatch(InkbonewhiteEvent.SetWhite(1f))
        h.dispatch(InkbonewhiteEvent.SetThin(0f))
        // 1×0.65 + (1-0)×0.35 = 0.65 + 0.35 = 1.0；1 不低于阈值，不发青。
        assertEquals(1f, h.state.ivory, 1e-4f)
        assertFalse(h.state.bluish)
        assertEquals(InkbonewhiteStage.Ready, h.stage)
    }

    @Test
    fun `half white and half thinness land at half ivory`() {
        val h = InkbonewhiteHost()
        h.dispatch(InkbonewhiteEvent.SetWhite(0.5f))
        h.dispatch(InkbonewhiteEvent.SetThin(0.5f))
        // 0.5×0.65 + (1-0.5)×0.35 = 0.325 + 0.175 = 0.5。
        assertEquals(0.5f, h.state.ivory, 1e-4f)
        assertFalse(h.state.bluish)
    }

    @Test
    fun `white below thirty five hundredths bluish while thirty five does not`() {
        val h = InkbonewhiteHost()
        h.dispatch(InkbonewhiteEvent.SetWhite(0.34f))
        assertTrue(h.state.bluish)
        h.dispatch(InkbonewhiteEvent.SetWhite(0.35f))
        assertFalse(h.state.bluish)
    }

    @Test
    fun `white below zero clamps to zero and counts clamped`() {
        val h = InkbonewhiteHost()
        h.dispatch(InkbonewhiteEvent.SetWhite(-1f))
        assertEquals(0f, h.state.spec.whiteness, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(InkbonewhiteMark.CLAMPED, h.lastMark)
        assertEquals(InkbonewhiteStage.Degraded, h.stage)
    }

    @Test
    fun `white above one clamps to one`() {
        val h = InkbonewhiteHost()
        h.dispatch(InkbonewhiteEvent.SetWhite(1.5f))
        assertEquals(1f, h.state.spec.whiteness, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `thinness below zero clamps to zero`() {
        val h = InkbonewhiteHost()
        h.dispatch(InkbonewhiteEvent.SetWhite(0.5f))
        h.dispatch(InkbonewhiteEvent.SetThin(-0.2f))
        assertEquals(0f, h.state.spec.glueThinness, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(InkbonewhiteMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `thinness above one clamps to one`() {
        val h = InkbonewhiteHost()
        h.dispatch(InkbonewhiteEvent.SetWhite(0.5f))
        h.dispatch(InkbonewhiteEvent.SetThin(1.2f))
        assertEquals(1f, h.state.spec.glueThinness, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `repeating same white and thinness is idempotent`() {
        val h = InkbonewhiteHost()
        h.dispatch(InkbonewhiteEvent.SetWhite(0.5f))
        h.dispatch(InkbonewhiteEvent.SetThin(0.5f))
        h.dispatch(InkbonewhiteEvent.SetWhite(0.5f))
        h.dispatch(InkbonewhiteEvent.SetThin(0.5f))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(InkbonewhiteMark.IDEMPOTENT, h.lastMark)
        assertEquals(0.5f, h.state.ivory, 1e-4f)
    }

    @Test
    fun `thinness before white is rejected and stays empty`() {
        val h = InkbonewhiteHost()
        h.dispatch(InkbonewhiteEvent.SetThin(0.5f))
        assertEquals(InkbonewhiteStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InkbonewhiteMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite white enters failed and later events are rejected`() {
        val h = InkbonewhiteHost()
        h.dispatch(InkbonewhiteEvent.SetWhite(Float.POSITIVE_INFINITY))
        assertEquals(InkbonewhiteStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(InkbonewhiteEvent.SetThin(0.5f))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InkbonewhiteMark.REJECTED, h.lastMark)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = InkbonewhiteHost()
        h.dispatch(InkbonewhiteEvent.SetWhite(1f))
        h.dispatch(InkbonewhiteEvent.SetThin(0f))
        h.dispatch(InkbonewhiteEvent.Reset)
        assertEquals(InkbonewhiteStage.Empty, h.stage)
        assertEquals(0f, h.state.ivory, 1e-4f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `degraded stays sticky until reset after a clamp`() {
        val h = InkbonewhiteHost()
        h.dispatch(InkbonewhiteEvent.SetWhite(1.5f))
        h.dispatch(InkbonewhiteEvent.SetWhite(0.5f))
        assertEquals(InkbonewhiteStage.Degraded, h.stage)
        h.dispatch(InkbonewhiteEvent.Reset)
        assertEquals(InkbonewhiteStage.Empty, h.stage)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = InkbonewhiteHost()
        h.dispatch(InkbonewhiteEvent.SetWhite(0.5f))
        h.dispatch(InkbonewhiteEvent.SetThin(0.5f))
        h.dispatch(InkbonewhiteEvent.SetWhite(0.5f))
        h.dispatch(InkbonewhiteEvent.SetThin(0.5f))
        val snap = h.stats.snapshot()
        assertEquals(4, snap["eventTotal"])
        assertEquals(2, snap["idempotentCount"])
        val emptySnap = InkbonewhiteStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `clamped low white still reads bluish`() {
        val h = InkbonewhiteHost()
        h.dispatch(InkbonewhiteEvent.SetWhite(-1f))
        assertEquals(0f, h.state.spec.whiteness, 1e-4f)
        assertTrue(h.state.bluish)
    }

    @Test
    fun `raising white above gate clears bluish flag`() {
        val h = InkbonewhiteHost()
        h.dispatch(InkbonewhiteEvent.SetWhite(0.3f))
        assertTrue(h.state.bluish)
        h.dispatch(InkbonewhiteEvent.SetWhite(0.6f))
        assertFalse(h.state.bluish)
        // 降级锁存粘性：即便参数回到良好区间，阶段仍为 Degraded。
        assertEquals(InkbonewhiteStage.Degraded, h.stage)
    }

    @Test
    fun `failed reason names white field`() {
        val h = InkbonewhiteHost()
        h.dispatch(InkbonewhiteEvent.SetWhite(Float.NaN))
        assertTrue(h.reason!!.contains("白度"))
    }

    @Test
    fun `reset after failed clears reason and mark`() {
        val h = InkbonewhiteHost()
        h.dispatch(InkbonewhiteEvent.SetWhite(0.5f))
        h.dispatch(InkbonewhiteEvent.SetThin(Float.POSITIVE_INFINITY))
        h.dispatch(InkbonewhiteEvent.Reset)
        assertEquals(InkbonewhiteStage.Empty, h.stage)
        assertEquals(null, h.reason)
        assertEquals(InkbonewhiteMark.PLAIN, h.lastMark)
    }

    @Test
    fun `second thin event while bluish does not recount`() {
        val h = InkbonewhiteHost()
        h.dispatch(InkbonewhiteEvent.SetWhite(0.34f))
        assertTrue(h.state.bluish)
        assertEquals(1, h.stats.bluishCount)
        // 二次下发胶薄度另一值，白度仍在发青闸门之下，发青计数不再增加。
        h.dispatch(InkbonewhiteEvent.SetThin(0.5f))
        assertTrue(h.state.bluish)
        assertEquals(1, h.stats.bluishCount)
    }
}
