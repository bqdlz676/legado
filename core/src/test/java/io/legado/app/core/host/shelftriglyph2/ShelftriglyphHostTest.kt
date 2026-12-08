package io.legado.app.core.host.shelftriglyph2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 三联槽状态机单测：逐条对照派单判据，浮点断言用 1e-6f 容差，期望在左；改坏行为即变红。
 */
class ShelftriglyphHostTest {

    private fun host() = ShelftriglyphHost(TriglyphSpec(0.5f, 3))

    @Test
    fun `判据1 槽深小于0抛IllegalArgumentException`() {
        var thrown = false
        try {
            TriglyphSpec(-0.1f, 3)
        } catch (e: IllegalArgumentException) {
            thrown = true
        }
        assertTrue(thrown)
    }

    @Test
    fun `判据1 槽深大于1抛IllegalArgumentException`() {
        var thrown = false
        try {
            TriglyphSpec(1.1f, 3)
        } catch (e: IllegalArgumentException) {
            thrown = true
        }
        assertTrue(thrown)
    }

    @Test
    fun `判据1 边界0f与1f合法`() {
        assertEquals(0f, TriglyphSpec(0f, 3).grooveDepth, 1e-6f)
        assertEquals(1f, TriglyphSpec(1f, 3).grooveDepth, 1e-6f)
    }

    @Test
    fun `判据2 刻符数0抛IllegalArgumentException`() {
        var thrown = false
        try {
            TriglyphSpec(0.5f, 0)
        } catch (e: IllegalArgumentException) {
            thrown = true
        }
        assertTrue(thrown)
    }

    @Test
    fun `判据2 刻符数10抛IllegalArgumentException`() {
        var thrown = false
        try {
            TriglyphSpec(0.5f, 10)
        } catch (e: IllegalArgumentException) {
            thrown = true
        }
        assertTrue(thrown)
    }

    @Test
    fun `判据2 边界1与9合法`() {
        assertEquals(1, TriglyphSpec(0.5f, 1).glyphCount)
        assertEquals(9, TriglyphSpec(0.5f, 9).glyphCount)
    }

    @Test
    fun `判据3 派生量按公式槽深0点8刻符6得0点71`() {
        val h = ShelftriglyphHost(TriglyphSpec(0.8f, 6))
        assertEquals(0.71f, h.state.carved, 1e-6f)
    }

    @Test
    fun `判据3 满槽深满刻符不超过1`() {
        val h = ShelftriglyphHost(TriglyphSpec(1f, 9))
        assertEquals(0.925f, h.state.carved, 1e-6f)
        assertTrue(h.state.carved <= 1f)
    }

    @Test
    fun `判据4 高完成度雕刻后转入Carved`() {
        val h = ShelftriglyphHost(TriglyphSpec(0.8f, 6))
        h.dispatch(ShelftriglyphEvent.Carve)
        assertEquals(ShelftriglyphStage.Carved, h.state.stage)
        assertTrue(h.state.carved > 0.65f)
    }

    @Test
    fun `判据4 低完成度雕刻后留在Grooved`() {
        val h = ShelftriglyphHost(TriglyphSpec(0.2f, 1))
        h.dispatch(ShelftriglyphEvent.Carve)
        assertEquals(ShelftriglyphStage.Grooved, h.state.stage)
        assertFalse(h.state.carved > 0.65f)
    }

    @Test
    fun `判据5 同参重复下发幂等不改状态`() {
        val h = host()
        val before = h.state
        h.dispatch(ShelftriglyphEvent.SetGroove(0.5f))
        assertEquals(before, h.state)
        assertEquals(1, h.stats.idempotentCount)
    }

    @Test
    fun `判据5 不同参落改并计成功`() {
        val h = host()
        h.dispatch(ShelftriglyphEvent.SetGlyphs(7))
        assertEquals(7, h.state.glyphs)
        assertEquals(1, h.stats.successCount)
        assertEquals(0, h.stats.idempotentCount)
    }

    @Test
    fun `判据6 四态穷尽BlankGroovedCarvedReset`() {
        val h = host()
        assertEquals(ShelftriglyphStage.Grooved, h.state.stage)
        h.dispatch(ShelftriglyphEvent.SetGroove(0f))
        assertEquals(ShelftriglyphStage.Blank, h.state.stage)
        h.dispatch(ShelftriglyphEvent.SetGroove(0.8f))
        h.dispatch(ShelftriglyphEvent.SetGlyphs(6))
        h.dispatch(ShelftriglyphEvent.Carve)
        assertEquals(ShelftriglyphStage.Carved, h.state.stage)
        h.dispatch(ShelftriglyphEvent.Reset)
        assertEquals(ShelftriglyphStage.Reset, h.state.stage)
    }

    @Test
    fun `复位后规格回默认完成度归零`() {
        val h = host()
        h.dispatch(ShelftriglyphEvent.Reset)
        assertEquals(0f, h.state.carved, 1e-6f)
        assertEquals(1, h.state.glyphs)
        assertEquals(0f, h.state.spec.grooveDepth, 1e-6f)
    }

    @Test
    fun `快照与当前状态一致`() {
        val h = host()
        h.dispatch(ShelftriglyphEvent.SetGlyphs(4))
        assertEquals(h.state, h.snapshot())
    }

    @Test
    fun `reset retains accumulated event success idempotent counters`() {
        val h = host()
        h.dispatch(ShelftriglyphEvent.SetGlyphs(7))
        h.dispatch(ShelftriglyphEvent.SetGroove(0.5f))
        h.dispatch(ShelftriglyphEvent.Reset)
        assertEquals(3, h.stats.eventTotal)
        assertEquals(2, h.stats.successCount)
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(0f, h.state.carved, 1e-6f)
        assertEquals(1, h.state.glyphs)
    }

    @Test
    fun `stats merge fieldwise and empty baseline zero`() {
        val a = ShelftriglyphStats().bumpEvent().bumpSuccess().bumpEvent().bumpSuccess()
        val b = ShelftriglyphStats().bumpEvent().bumpIdempotent()
        val m = a.merge(b)
        assertEquals(3, m.eventTotal)
        assertEquals(2, m.successCount)
        assertEquals(1, m.idempotentCount)
        assertEquals(0, ShelftriglyphStats().eventTotal)
    }

    @Test
    fun `repeated carve each counts as success`() {
        val h = ShelftriglyphHost(TriglyphSpec(0.8f, 6))
        h.dispatch(ShelftriglyphEvent.Carve)
        h.dispatch(ShelftriglyphEvent.Carve)
        assertEquals(2, h.stats.successCount)
        assertEquals(0, h.stats.idempotentCount)
    }

    @Test
    fun `mixed batch tally matches dispatched events`() {
        val h = host()
        h.dispatch(ShelftriglyphEvent.SetGlyphs(4))
        h.dispatch(ShelftriglyphEvent.SetGroove(0.3f))
        h.dispatch(ShelftriglyphEvent.SetGlyphs(4))
        assertEquals(3, h.stats.eventTotal)
        assertEquals(2, h.stats.successCount)
        assertEquals(1, h.stats.idempotentCount)
    }
}
