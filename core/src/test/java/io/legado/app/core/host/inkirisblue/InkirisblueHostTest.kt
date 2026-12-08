package io.legado.app.core.host.inkirisblue

import io.legado.app.core.host.inkirisblue.IrisblueEvent
import io.legado.app.core.host.inkirisblue.IrisblueStage
import io.legado.app.core.host.inkirisblue.IrisblueVerdict
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 鸢尾蓝单测：正例（规格齐套落 Ready）/ 边界（钳制界、发铅临界、幂等）/
 * 非法（非有限浮点、复位）三类齐，断言均为具体值。
 */
class InkirisblueHostTest {

    private fun host() = InkirisblueHost()

    @Test
    fun `initial state settles empty`() {
        val h = host()
        assertEquals(IrisblueStage.Empty, h.stage)
        assertEquals(0f, h.state.spec.rootExtract, 1e-6f)
        assertFalse(h.state.leadened)
    }

    @Test
    fun `set root only remains empty until grey set`() {
        val h = host()
        h.dispatch(IrisblueEvent.SetRoot(0.8f))
        assertEquals(IrisblueStage.Empty, h.stage)
    }

    @Test
    fun `set grey only remains empty until root set`() {
        val h = host()
        h.dispatch(IrisblueEvent.SetGrey(0.35f))
        assertEquals(IrisblueStage.Empty, h.stage)
    }

    @Test
    fun `plain full spec settles ready`() {
        val h = host()
        h.dispatch(IrisblueEvent.SetRoot(0.8f))
        h.dispatch(IrisblueEvent.SetGrey(0.35f))
        assertEquals(IrisblueStage.Ready, h.stage)
        assertEquals(IrisblueVerdict.PLAIN, h.lastMark)
        assertEquals(0.7475f, h.state.elegance, 1e-6f)
        assertFalse(h.state.leadened)
    }

    @Test
    fun `full spec at best ratio reaches one elegance`() {
        val h = host()
        h.dispatch(IrisblueEvent.SetRoot(1f))
        h.dispatch(IrisblueEvent.SetGrey(0f))
        assertEquals(IrisblueStage.Ready, h.stage)
        assertEquals(1f, h.state.elegance, 1e-6f)
    }

    @Test
    fun `root below zero clamps to zero`() {
        val h = host()
        h.dispatch(IrisblueEvent.SetRoot(-0.3f))
        h.dispatch(IrisblueEvent.SetGrey(0.35f))
        // 首事件 SetRoot(-0.3) 时 greySet=false 走 Empty 分支，clamped 不计统计；SetGrey(0.35) 合法不钳、不发铅 → Ready/PLAIN/clampedCount=0
        assertEquals(IrisblueStage.Ready, h.stage)
        assertEquals(IrisblueVerdict.PLAIN, h.lastMark)
        assertEquals(0f, h.state.spec.rootExtract, 1e-6f)
        assertEquals(0, h.stats.clampedCount)
    }

    @Test
    fun `root above one clamps to one`() {
        val h = host()
        h.dispatch(IrisblueEvent.SetRoot(1.6f))
        h.dispatch(IrisblueEvent.SetGrey(0.35f))
        assertEquals(1f, h.state.spec.rootExtract, 1e-6f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `grey below zero clamps to zero`() {
        val h = host()
        h.dispatch(IrisblueEvent.SetRoot(0.8f))
        h.dispatch(IrisblueEvent.SetGrey(-0.2f))
        assertEquals(0f, h.state.spec.greyShift, 1e-6f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `grey above one clamps to one`() {
        val h = host()
        h.dispatch(IrisblueEvent.SetRoot(0.8f))
        h.dispatch(IrisblueEvent.SetGrey(1.3f))
        assertEquals(1f, h.state.spec.greyShift, 1e-6f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `heavy grey marks leadened and degrades`() {
        val h = host()
        h.dispatch(IrisblueEvent.SetRoot(0.8f))
        h.dispatch(IrisblueEvent.SetGrey(0.9f))
        assertEquals(IrisblueStage.Degraded, h.stage)
        assertEquals(IrisblueVerdict.LEADEN, h.lastMark)
        assertTrue(h.state.leadened)
        assertEquals(1, h.stats.leadenedCount)
    }

    @Test
    fun `grey at leaden threshold is not leadened`() {
        val h = host()
        h.dispatch(IrisblueEvent.SetRoot(0.8f))
        h.dispatch(IrisblueEvent.SetGrey(0.75f))
        assertFalse(h.state.leadened)
        assertEquals(IrisblueStage.Ready, h.stage)
    }

    @Test
    fun `repeat root event counts idempotent`() {
        val h = host()
        h.dispatch(IrisblueEvent.SetRoot(0.8f))
        h.dispatch(IrisblueEvent.SetGrey(0.35f))
        h.dispatch(IrisblueEvent.SetRoot(0.8f))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(IrisblueVerdict.IDLE, h.lastMark)
    }

    @Test
    fun `repeat grey event counts idempotent`() {
        val h = host()
        h.dispatch(IrisblueEvent.SetRoot(0.8f))
        h.dispatch(IrisblueEvent.SetGrey(0.35f))
        h.dispatch(IrisblueEvent.SetGrey(0.35f))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(1, h.stats.settleCount)
    }

    @Test
    fun `nan root settles failed with reason`() {
        val h = host()
        h.dispatch(IrisblueEvent.SetRoot(Float.NaN))
        assertEquals(IrisblueStage.Failed, h.stage)
        assertEquals(IrisblueVerdict.INVALID, h.lastMark)
        assertEquals("root extract non-finite", h.reason)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `nan grey settles failed`() {
        val h = host()
        h.dispatch(IrisblueEvent.SetGrey(Float.NaN))
        assertEquals(IrisblueStage.Failed, h.stage)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `reset returns to empty`() {
        val h = host()
        h.dispatch(IrisblueEvent.SetRoot(0.8f))
        h.dispatch(IrisblueEvent.SetGrey(0.35f))
        h.dispatch(IrisblueEvent.Reset)
        assertEquals(IrisblueStage.Empty, h.stage)
        assertEquals(0f, h.state.spec.rootExtract, 1e-6f)
        assertEquals(0f, h.state.spec.greyShift, 1e-6f)
    }

    @Test
    fun `stats snapshot carries stable keys`() {
        val h = host()
        h.dispatch(IrisblueEvent.SetRoot(0.8f))
        h.dispatch(IrisblueEvent.SetGrey(0.35f))
        val snap = h.stats.snapshot()
        assertTrue(snap.containsKey("eventTotal"))
        assertTrue(snap.containsKey("clampedCount"))
        assertTrue(snap.containsKey("leadenedCount"))
        assertTrue(snap.containsKey("idempotentCount"))
        assertEquals(2, snap["eventTotal"])
    }

    @Test
    fun `failed reason names grey field`() {
        val h = host()
        h.dispatch(IrisblueEvent.SetGrey(Float.NaN))
        assertEquals("grey shift non-finite", h.reason)
    }

    @Test
    fun `reset after failed clears reason and mark`() {
        val h = host()
        h.dispatch(IrisblueEvent.SetRoot(Float.POSITIVE_INFINITY))
        h.dispatch(IrisblueEvent.Reset)
        assertEquals(IrisblueStage.Empty, h.stage)
        assertEquals(null, h.reason)
        assertEquals(IrisblueVerdict.PLAIN, h.lastMark)
    }
}
