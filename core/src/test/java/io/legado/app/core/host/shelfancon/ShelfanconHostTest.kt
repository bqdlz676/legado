package io.legado.app.core.host.shelfancon

import io.legado.app.core.host.shelfancon.ShelfanconEvent
import io.legado.app.core.host.shelfancon.ShelfanconHost
import io.legado.app.core.host.shelfancon.ShelfanconMark
import io.legado.app.core.host.shelfancon.ShelfanconStage
import io.legado.app.core.host.shelfancon.ShelfanconStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 卷轴托状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ShelfanconHostTest {

    @Test
    fun `fresh host starts empty with baseline spec and zero cantilever`() {
        val h = ShelfanconHost()
        assertEquals(ShelfanconStage.Empty, h.stage)
        assertEquals(10, h.state.spec.armLengthMm)
        assertEquals(0, h.state.spec.voluteTurns)
        assertEquals(0f, h.state.cantilever, 1e-4f)
        assertFalse(h.state.leaning)
    }

    @Test
    fun `set arm seeds condition and lands ready`() {
        val h = ShelfanconHost()
        h.dispatch(ShelfanconEvent.SetArm(200))
        assertEquals(ShelfanconStage.Ready, h.stage)
        assertEquals(200, h.state.spec.armLengthMm)
        assertFalse(h.state.leaning)
    }

    @Test
    fun `arm below ten clamps to ten and counts clamped`() {
        val h = ShelfanconHost()
        h.dispatch(ShelfanconEvent.SetArm(-5))
        assertEquals(10, h.state.spec.armLengthMm)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ShelfanconStage.Degraded, h.stage)
        assertEquals(ShelfanconMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `arm above four hundred clamps to four hundred`() {
        val h = ShelfanconHost()
        h.dispatch(ShelfanconEvent.SetArm(520))
        assertEquals(400, h.state.spec.armLengthMm)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `turns below zero clamps to zero`() {
        val h = ShelfanconHost()
        h.dispatch(ShelfanconEvent.SetArm(120))
        h.dispatch(ShelfanconEvent.SetTurns(-2))
        assertEquals(0, h.state.spec.voluteTurns)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ShelfanconStage.Degraded, h.stage)
    }

    @Test
    fun `turns above six clamps to six`() {
        val h = ShelfanconHost()
        h.dispatch(ShelfanconEvent.SetArm(120))
        h.dispatch(ShelfanconEvent.SetTurns(9))
        assertEquals(6, h.state.spec.voluteTurns)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `arm above three twenty leans and counts leaning`() {
        val h = ShelfanconHost()
        h.dispatch(ShelfanconEvent.SetArm(321))
        assertTrue(h.state.leaning)
        assertEquals(1, h.stats.leaningCount)
        assertEquals(ShelfanconStage.Degraded, h.stage)
        assertEquals(ShelfanconMark.LEANING, h.lastMark)
    }

    @Test
    fun `turns event keeps leaning mark without double count`() {
        val h = ShelfanconHost()
        h.dispatch(ShelfanconEvent.SetArm(321))
        assertTrue(h.state.leaning)
        h.dispatch(ShelfanconEvent.SetTurns(3))
        assertTrue(h.state.leaning)
        assertEquals(1, h.stats.leaningCount)
    }

    @Test
    fun `arm exactly three twenty does not lean`() {
        val h = ShelfanconHost()
        h.dispatch(ShelfanconEvent.SetArm(320))
        assertFalse(h.state.leaning)
        assertEquals(0, h.stats.leaningCount)
        assertEquals(ShelfanconStage.Ready, h.stage)
    }

    @Test
    fun `set turns before arm is rejected and stays empty`() {
        val h = ShelfanconHost()
        h.dispatch(ShelfanconEvent.SetTurns(3))
        assertEquals(ShelfanconStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ShelfanconMark.REJECTED, h.lastMark)
        assertEquals(0, h.state.spec.voluteTurns)
    }

    @Test
    fun `repeating same arm is idempotent and does not double count`() {
        val h = ShelfanconHost()
        h.dispatch(ShelfanconEvent.SetArm(60))
        h.dispatch(ShelfanconEvent.SetArm(60))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(ShelfanconMark.IDEMPOTENT, h.lastMark)
        assertEquals(1, h.stats.successCount)
        assertEquals(60, h.state.spec.armLengthMm)
    }

    @Test
    fun `full arm and full turns yield full cantilever`() {
        val h = ShelfanconHost()
        h.dispatch(ShelfanconEvent.SetArm(400))
        h.dispatch(ShelfanconEvent.SetTurns(6))
        assertEquals(1f, h.state.cantilever, 1e-4f)
    }

    @Test
    fun `mid arm and mid turns yield half cantilever`() {
        val h = ShelfanconHost()
        h.dispatch(ShelfanconEvent.SetArm(200))
        h.dispatch(ShelfanconEvent.SetTurns(3))
        assertEquals(0.5f, h.state.cantilever, 1e-4f)
        assertEquals(ShelfanconStage.Ready, h.stage)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ShelfanconHost()
        h.dispatch(ShelfanconEvent.SetArm(321))
        h.dispatch(ShelfanconEvent.SetTurns(2))
        h.dispatch(ShelfanconEvent.Reset)
        assertEquals(ShelfanconStage.Empty, h.stage)
        assertFalse(h.state.leaning)
        assertTrue(h.stats.eventTotal > 0)
        assertTrue(h.stats.leaningCount > 0)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = ShelfanconHost()
        h.dispatch(ShelfanconEvent.SetArm(520))
        h.dispatch(ShelfanconEvent.SetArm(520))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = ShelfanconStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `clamped spec feeds the cantilever formula`() {
        val h = ShelfanconHost()
        h.dispatch(ShelfanconEvent.SetArm(10))
        h.dispatch(ShelfanconEvent.SetTurns(0))
        val expected = 10f / 400f * 0.6f
        assertEquals(expected, h.state.cantilever, 1e-4f)
    }

    // 主路径：托臂长等于下限 10 不钳制，标记 PLAIN，不计 clamped。
    @Test
    fun `arm equal lower bound clamps neither`() {
        val h = ShelfanconHost()
        h.dispatch(ShelfanconEvent.SetArm(10))
        assertEquals(10, h.state.spec.armLengthMm)
        assertEquals(ShelfanconMark.PLAIN, h.lastMark)
        assertEquals(0, h.stats.clampedCount)
    }

    // 边界：涡卷圈数等于上限 6 不钳制，不计 clamped。
    @Test
    fun `turns equal upper bound clamps neither`() {
        val h = ShelfanconHost()
        h.dispatch(ShelfanconEvent.SetArm(120))
        h.dispatch(ShelfanconEvent.SetTurns(6))
        assertEquals(6, h.state.spec.voluteTurns)
        assertEquals(0, h.stats.clampedCount)
    }
}
