package io.legado.app.core.host.shelfmensula

import io.legado.app.core.host.shelfmensula.MensulaEvent
import io.legado.app.core.host.shelfmensula.MensulaStage
import io.legado.app.core.host.shelfmensula.MensulaVerdict
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 小几单测：正例（规格齐套落 Ready）/ 边界（钳制界、摇晃临界、幂等）/
 * 非法（非有限浮点、复位）三类齐，断言均为具体值。
 */
class ShelfmensulaHostTest {

    private fun host() = ShelfmensulaHost()

    @Test
    fun `initial state settles empty`() {
        val h = host()
        assertEquals(MensulaStage.Empty, h.stage)
        assertEquals(0f, h.state.spec.topWidthMm, 1e-6f)
        assertEquals(0f, h.state.spec.legSpanMm, 1e-6f)
        assertEquals(0f, h.state.stability, 1e-6f)
        assertFalse(h.state.wobbling)
    }

    @Test
    fun `set width only remains empty until legs set`() {
        val h = host()
        h.dispatch(MensulaEvent.SetWidth(350f))
        assertEquals(MensulaStage.Empty, h.stage)
        assertFalse(h.state.wobbling)
    }

    @Test
    fun `set legs only remains empty until width set`() {
        val h = host()
        h.dispatch(MensulaEvent.SetLegs(300f))
        assertEquals(MensulaStage.Empty, h.stage)
    }

    @Test
    fun `plain full spec settles ready`() {
        val h = host()
        h.dispatch(MensulaEvent.SetWidth(350f))
        h.dispatch(MensulaEvent.SetLegs(300f))
        assertEquals(MensulaStage.Ready, h.stage)
        assertEquals(MensulaVerdict.PLAIN, h.lastMark)
        assertEquals(0.5f, h.state.stability, 1e-6f)
        assertFalse(h.state.wobbling)
    }

    @Test
    fun `full spec at upper bound reaches one stability`() {
        val h = host()
        h.dispatch(MensulaEvent.SetWidth(700f))
        h.dispatch(MensulaEvent.SetLegs(600f))
        assertEquals(MensulaStage.Ready, h.stage)
        assertEquals(1f, h.state.stability, 1e-6f)
    }

    @Test
    fun `width below lower bound clamps to eighty`() {
        val h = host()
        h.dispatch(MensulaEvent.SetWidth(10f))
        h.dispatch(MensulaEvent.SetLegs(300f))
        assertEquals(MensulaStage.Degraded, h.stage)
        assertEquals(MensulaVerdict.CLAMPED, h.lastMark)
        assertEquals(80f, h.state.spec.topWidthMm, 1e-6f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `width above upper bound clamps to seven hundred`() {
        val h = host()
        h.dispatch(MensulaEvent.SetWidth(800f))
        h.dispatch(MensulaEvent.SetLegs(300f))
        assertEquals(700f, h.state.spec.topWidthMm, 1e-6f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `legs below lower bound clamps to fifty`() {
        val h = host()
        h.dispatch(MensulaEvent.SetWidth(350f))
        h.dispatch(MensulaEvent.SetLegs(10f))
        assertEquals(50f, h.state.spec.legSpanMm, 1e-6f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `legs above upper bound clamps to six hundred`() {
        val h = host()
        h.dispatch(MensulaEvent.SetWidth(350f))
        h.dispatch(MensulaEvent.SetLegs(700f))
        assertEquals(600f, h.state.spec.legSpanMm, 1e-6f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `narrow leg span marks wobbling and degrades`() {
        val h = host()
        h.dispatch(MensulaEvent.SetWidth(200f))
        h.dispatch(MensulaEvent.SetLegs(70f))
        assertEquals(MensulaStage.Degraded, h.stage)
        assertEquals(MensulaVerdict.WOBBLE, h.lastMark)
        assertTrue(h.state.wobbling)
        assertEquals(1, h.stats.wobbleCount)
    }

    @Test
    fun `leg span at wobble ratio boundary is not wobbling`() {
        val h = host()
        h.dispatch(MensulaEvent.SetWidth(200f))
        h.dispatch(MensulaEvent.SetLegs(80f))
        assertFalse(h.state.wobbling)
        assertEquals(MensulaStage.Ready, h.stage)
    }

    @Test
    fun `repeat width event counts idempotent`() {
        val h = host()
        h.dispatch(MensulaEvent.SetWidth(350f))
        h.dispatch(MensulaEvent.SetLegs(300f))
        h.dispatch(MensulaEvent.SetWidth(350f))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(MensulaVerdict.IDLE, h.lastMark)
    }

    @Test
    fun `repeat legs event counts idempotent`() {
        val h = host()
        h.dispatch(MensulaEvent.SetWidth(350f))
        h.dispatch(MensulaEvent.SetLegs(300f))
        h.dispatch(MensulaEvent.SetLegs(300f))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(1, h.stats.settleCount)
    }

    @Test
    fun `nan width settles failed with reason`() {
        val h = host()
        h.dispatch(MensulaEvent.SetWidth(Float.NaN))
        assertEquals(MensulaStage.Failed, h.stage)
        assertEquals(MensulaVerdict.INVALID, h.lastMark)
        assertEquals("top width non-finite", h.reason)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `infinite legs settles failed`() {
        val h = host()
        h.dispatch(MensulaEvent.SetLegs(Float.POSITIVE_INFINITY))
        assertEquals(MensulaStage.Failed, h.stage)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `reset returns to empty`() {
        val h = host()
        h.dispatch(MensulaEvent.SetWidth(350f))
        h.dispatch(MensulaEvent.SetLegs(300f))
        h.dispatch(MensulaEvent.Reset)
        assertEquals(MensulaStage.Empty, h.stage)
        assertEquals(0f, h.state.spec.topWidthMm, 1e-6f)
        assertEquals(0f, h.state.spec.legSpanMm, 1e-6f)
    }

    @Test
    fun `stats snapshot carries stable keys`() {
        val h = host()
        h.dispatch(MensulaEvent.SetWidth(350f))
        h.dispatch(MensulaEvent.SetLegs(300f))
        val snap = h.stats.snapshot()
        assertTrue(snap.containsKey("eventTotal"))
        assertTrue(snap.containsKey("clampedCount"))
        assertTrue(snap.containsKey("wobbleCount"))
        assertTrue(snap.containsKey("idempotentCount"))
        assertEquals(2, snap["eventTotal"])
    }
}
