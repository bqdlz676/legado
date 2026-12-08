package io.legado.app.core.host.inkbonebrown

import io.legado.app.core.host.inkbonebrown.BonebrownEvent
import io.legado.app.core.host.inkbonebrown.BonebrownStage
import io.legado.app.core.host.inkbonebrown.BonebrownVerdict
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 骨褐单测：正例（规格齐套落 Ready）/ 边界（钳制界、发灰临界、幂等）/
 * 非法（非有限浮点、复位）三类齐，断言均为具体值。
 */
class InkbonebrownHostTest {

    private fun host() = InkbonebrownHost()

    @Test
    fun `initial state settles empty`() {
        val h = host()
        assertEquals(BonebrownStage.Empty, h.stage)
        assertEquals(0f, h.state.spec.charRatio, 1e-6f)
        assertEquals(0f, h.state.spec.glueDensity, 1e-6f)
        assertEquals(0f, h.state.depth, 1e-6f)
        assertFalse(h.state.ashy)
    }

    @Test
    fun `set char only remains empty until glue set`() {
        val h = host()
        h.dispatch(BonebrownEvent.SetChar(0.5f))
        assertEquals(BonebrownStage.Empty, h.stage)
        assertFalse(h.state.ashy)
    }

    @Test
    fun `set glue only remains empty until char set`() {
        val h = host()
        h.dispatch(BonebrownEvent.SetGlue(0.5f))
        assertEquals(BonebrownStage.Empty, h.stage)
    }

    @Test
    fun `plain full spec settles ready`() {
        val h = host()
        h.dispatch(BonebrownEvent.SetChar(0.5f))
        h.dispatch(BonebrownEvent.SetGlue(0.5f))
        assertEquals(BonebrownStage.Ready, h.stage)
        assertEquals(BonebrownVerdict.PLAIN, h.lastMark)
        assertEquals(0.5f, h.state.depth, 1e-6f)
        assertFalse(h.state.ashy)
    }

    @Test
    fun `full spec at upper bound reaches one depth`() {
        val h = host()
        h.dispatch(BonebrownEvent.SetChar(1f))
        h.dispatch(BonebrownEvent.SetGlue(1f))
        assertEquals(BonebrownStage.Ready, h.stage)
        assertEquals(1f, h.state.depth, 1e-6f)
    }

    @Test
    fun `char below zero clamps to zero`() {
        val h = host()
        h.dispatch(BonebrownEvent.SetChar(-0.2f))
        h.dispatch(BonebrownEvent.SetGlue(0.5f))
        assertEquals(BonebrownStage.Degraded, h.stage)
        assertEquals(BonebrownVerdict.CLAMPED, h.lastMark)
        assertEquals(0f, h.state.spec.charRatio, 1e-6f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `char above one clamps to one`() {
        val h = host()
        h.dispatch(BonebrownEvent.SetChar(1.4f))
        h.dispatch(BonebrownEvent.SetGlue(0.5f))
        assertEquals(1f, h.state.spec.charRatio, 1e-6f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `glue below zero clamps to zero`() {
        val h = host()
        h.dispatch(BonebrownEvent.SetChar(0.5f))
        h.dispatch(BonebrownEvent.SetGlue(-0.2f))
        assertEquals(0f, h.state.spec.glueDensity, 1e-6f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `glue above one clamps to one`() {
        val h = host()
        h.dispatch(BonebrownEvent.SetChar(0.5f))
        h.dispatch(BonebrownEvent.SetGlue(1.4f))
        assertEquals(1f, h.state.spec.glueDensity, 1e-6f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `thin glue marks ashy and degrades`() {
        val h = host()
        h.dispatch(BonebrownEvent.SetChar(0.8f))
        h.dispatch(BonebrownEvent.SetGlue(0.1f))
        assertEquals(BonebrownStage.Degraded, h.stage)
        assertEquals(BonebrownVerdict.ASHY, h.lastMark)
        assertTrue(h.state.ashy)
        assertEquals(1, h.stats.ashyCount)
    }

    @Test
    fun `glue at ashy threshold is not ashy`() {
        val h = host()
        h.dispatch(BonebrownEvent.SetChar(0.8f))
        h.dispatch(BonebrownEvent.SetGlue(0.2f))
        assertFalse(h.state.ashy)
        assertEquals(BonebrownStage.Ready, h.stage)
    }

    @Test
    fun `repeat char event counts idempotent`() {
        val h = host()
        h.dispatch(BonebrownEvent.SetChar(0.5f))
        h.dispatch(BonebrownEvent.SetGlue(0.5f))
        h.dispatch(BonebrownEvent.SetChar(0.5f))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(BonebrownVerdict.IDLE, h.lastMark)
    }

    @Test
    fun `repeat glue event counts idempotent`() {
        val h = host()
        h.dispatch(BonebrownEvent.SetChar(0.5f))
        h.dispatch(BonebrownEvent.SetGlue(0.5f))
        h.dispatch(BonebrownEvent.SetGlue(0.5f))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(1, h.stats.settleCount)
    }

    @Test
    fun `nan char settles failed with reason`() {
        val h = host()
        h.dispatch(BonebrownEvent.SetChar(Float.NaN))
        assertEquals(BonebrownStage.Failed, h.stage)
        assertEquals(BonebrownVerdict.INVALID, h.lastMark)
        assertEquals("char ratio non-finite", h.reason)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `infinite glue settles failed`() {
        val h = host()
        h.dispatch(BonebrownEvent.SetGlue(Float.POSITIVE_INFINITY))
        assertEquals(BonebrownStage.Failed, h.stage)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `reset returns to empty`() {
        val h = host()
        h.dispatch(BonebrownEvent.SetChar(0.5f))
        h.dispatch(BonebrownEvent.SetGlue(0.5f))
        h.dispatch(BonebrownEvent.Reset)
        assertEquals(BonebrownStage.Empty, h.stage)
        assertEquals(0f, h.state.spec.charRatio, 1e-6f)
        assertEquals(0f, h.state.spec.glueDensity, 1e-6f)
    }

    @Test
    fun `stats snapshot carries stable keys`() {
        val h = host()
        h.dispatch(BonebrownEvent.SetChar(0.5f))
        h.dispatch(BonebrownEvent.SetGlue(0.5f))
        val snap = h.stats.snapshot()
        assertTrue(snap.containsKey("eventTotal"))
        assertTrue(snap.containsKey("clampedCount"))
        assertTrue(snap.containsKey("ashyCount"))
        assertTrue(snap.containsKey("idempotentCount"))
        assertEquals(2, snap["eventTotal"])
    }

    @Test
    fun `infinite glue reason names glue field`() {
        val h = host()
        h.dispatch(BonebrownEvent.SetGlue(Float.POSITIVE_INFINITY))
        assertEquals("glue density non-finite", h.reason)
    }

    @Test
    fun `reset after failed clears reason and mark`() {
        val h = host()
        h.dispatch(BonebrownEvent.SetChar(Float.NaN))
        h.dispatch(BonebrownEvent.Reset)
        assertEquals(BonebrownStage.Empty, h.stage)
        assertEquals(null, h.reason)
        assertEquals(BonebrownVerdict.PLAIN, h.lastMark)
    }
}
