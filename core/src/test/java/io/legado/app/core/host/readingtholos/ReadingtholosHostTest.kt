package io.legado.app.core.host.readingtholos

import io.legado.app.core.host.readingtholos.TholosEvent
import io.legado.app.core.host.readingtholos.TholosStage
import io.legado.app.core.host.readingtholos.TholosVerdict
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 圆堂单测：正例（规格齐套落 Ready）/ 边界（钳制界、幽闭临界、幂等）/
 * 非法（非有限浮点、复位）三类齐，断言均为具体值。
 */
class ReadingtholosHostTest {

    private fun host() = ReadingtholosHost()

    @Test
    fun `initial state settles empty`() {
        val h = host()
        assertEquals(TholosStage.Empty, h.stage)
        assertEquals(0, h.state.spec.ringColumns)
        assertFalse(h.state.confining)
    }

    @Test
    fun `set columns only remains empty until diameter set`() {
        val h = host()
        h.dispatch(TholosEvent.SetColumns(20))
        assertEquals(TholosStage.Empty, h.stage)
    }

    @Test
    fun `set diameter only remains empty until columns set`() {
        val h = host()
        h.dispatch(TholosEvent.SetDiameter(8f))
        assertEquals(TholosStage.Empty, h.stage)
    }

    @Test
    fun `plain full spec settles ready`() {
        val h = host()
        h.dispatch(TholosEvent.SetColumns(20))
        h.dispatch(TholosEvent.SetDiameter(8f))
        assertEquals(TholosStage.Ready, h.stage)
        assertEquals(TholosVerdict.PLAIN, h.lastMark)
        assertEquals(0.5f, h.state.openness, 1e-6f)
        assertFalse(h.state.confining)
    }

    @Test
    fun `full spec at widest reaches one openness`() {
        val h = host()
        h.dispatch(TholosEvent.SetColumns(40))
        h.dispatch(TholosEvent.SetDiameter(16f))
        assertEquals(TholosStage.Ready, h.stage)
        assertEquals(1f, h.state.openness, 1e-6f)
    }

    @Test
    fun `columns below lower bound clamps to six`() {
        val h = host()
        h.dispatch(TholosEvent.SetColumns(2))
        h.dispatch(TholosEvent.SetDiameter(8f))
        assertEquals(TholosStage.Degraded, h.stage)
        assertEquals(TholosVerdict.CLAMPED, h.lastMark)
        assertEquals(6, h.state.spec.ringColumns)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `columns above upper bound clamps to forty`() {
        val h = host()
        h.dispatch(TholosEvent.SetColumns(60))
        h.dispatch(TholosEvent.SetDiameter(8f))
        assertEquals(40, h.state.spec.ringColumns)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `diameter below lower bound clamps to two`() {
        val h = host()
        h.dispatch(TholosEvent.SetColumns(20))
        h.dispatch(TholosEvent.SetDiameter(1.2f))
        assertEquals(2f, h.state.spec.cellaDiameterM, 1e-6f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `diameter above upper bound clamps to sixteen`() {
        val h = host()
        h.dispatch(TholosEvent.SetColumns(20))
        h.dispatch(TholosEvent.SetDiameter(20f))
        assertEquals(16f, h.state.spec.cellaDiameterM, 1e-6f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `narrow cella marks confining and degrades`() {
        val h = host()
        h.dispatch(TholosEvent.SetColumns(20))
        h.dispatch(TholosEvent.SetDiameter(2.5f))
        assertEquals(TholosStage.Degraded, h.stage)
        assertEquals(TholosVerdict.CONFINE, h.lastMark)
        assertTrue(h.state.confining)
        assertEquals(1, h.stats.confiningCount)
    }

    @Test
    fun `diameter at confine threshold is not confining`() {
        val h = host()
        h.dispatch(TholosEvent.SetColumns(20))
        h.dispatch(TholosEvent.SetDiameter(3f))
        assertFalse(h.state.confining)
        assertEquals(TholosStage.Ready, h.stage)
    }

    @Test
    fun `repeat columns event counts idempotent`() {
        val h = host()
        h.dispatch(TholosEvent.SetColumns(20))
        h.dispatch(TholosEvent.SetDiameter(8f))
        h.dispatch(TholosEvent.SetColumns(20))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(TholosVerdict.IDLE, h.lastMark)
    }

    @Test
    fun `repeat diameter event counts idempotent`() {
        val h = host()
        h.dispatch(TholosEvent.SetColumns(20))
        h.dispatch(TholosEvent.SetDiameter(8f))
        h.dispatch(TholosEvent.SetDiameter(8f))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(1, h.stats.settleCount)
    }

    @Test
    fun `nan diameter settles failed with reason`() {
        val h = host()
        h.dispatch(TholosEvent.SetColumns(20))
        h.dispatch(TholosEvent.SetDiameter(Float.NaN))
        assertEquals(TholosStage.Failed, h.stage)
        assertEquals(TholosVerdict.INVALID, h.lastMark)
        assertEquals("cella diameter non-finite", h.reason)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `reset returns to empty`() {
        val h = host()
        h.dispatch(TholosEvent.SetColumns(20))
        h.dispatch(TholosEvent.SetDiameter(8f))
        h.dispatch(TholosEvent.Reset)
        assertEquals(TholosStage.Empty, h.stage)
        assertEquals(0, h.state.spec.ringColumns)
        assertEquals(0f, h.state.spec.cellaDiameterM, 1e-6f)
    }

    @Test
    fun `stats snapshot carries stable keys`() {
        val h = host()
        h.dispatch(TholosEvent.SetColumns(20))
        h.dispatch(TholosEvent.SetDiameter(8f))
        val snap = h.stats.snapshot()
        assertTrue(snap.containsKey("eventTotal"))
        assertTrue(snap.containsKey("clampedCount"))
        assertTrue(snap.containsKey("confiningCount"))
        assertTrue(snap.containsKey("idempotentCount"))
        assertEquals(2, snap["eventTotal"])
    }

    // 幽闭状态延续到柱数事件时，柱数事件只回读标记，不二次累计幽闭计数。
    @Test
    fun `remaining confining on columns event does not increment count again`() {
        val h = host()
        h.dispatch(TholosEvent.SetColumns(20))
        h.dispatch(TholosEvent.SetDiameter(2.5f))
        assertTrue(h.state.confining)
        assertEquals(1, h.stats.confiningCount)
        h.dispatch(TholosEvent.SetColumns(18))
        assertTrue(h.state.confining)
        assertEquals(1, h.stats.confiningCount)
    }
}
