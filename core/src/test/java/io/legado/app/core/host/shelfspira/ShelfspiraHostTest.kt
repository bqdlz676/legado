package io.legado.app.core.host.shelfspira

import io.legado.app.core.host.shelfspira.SpiraEvent
import io.legado.app.core.host.shelfspira.ShelfspiraHost
import io.legado.app.core.host.shelfspira.SpiraMark
import io.legado.app.core.host.shelfspira.SpiraStage
import io.legado.app.core.host.shelfspira.ShelfspiraStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 螺旋状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ShelfspiraHostTest {

    @Test
    fun `fresh host starts empty with zero tension and not slack`() {
        val h = ShelfspiraHost()
        assertEquals(SpiraStage.Empty, h.stage)
        assertEquals(0f, h.state.tension, 1e-6f)
        assertFalse(h.state.slack)
    }

    @Test
    fun `set turns lands ready with configured turns`() {
        val h = ShelfspiraHost()
        h.dispatch(SpiraEvent.SetTurns(12))
        assertEquals(SpiraStage.Ready, h.stage)
        assertEquals(12, h.state.spec.turns)
    }

    @Test
    fun `full turns and min pitch computes full tension`() {
        val h = ShelfspiraHost()
        h.dispatch(SpiraEvent.SetTurns(24))
        h.dispatch(SpiraEvent.SetPitch(4))
        assertEquals(1f, h.state.tension, 1e-6f)
        assertEquals(SpiraStage.Ready, h.stage)
    }

    @Test
    fun `one turn and max pitch computes low tension`() {
        val h = ShelfspiraHost()
        h.dispatch(SpiraEvent.SetTurns(1))
        h.dispatch(SpiraEvent.SetPitch(40))
        assertEquals(0.0229f, h.state.tension, 1e-3f)
    }

    @Test
    fun `mid values compute half tension`() {
        val h = ShelfspiraHost()
        h.dispatch(SpiraEvent.SetTurns(12))
        h.dispatch(SpiraEvent.SetPitch(22))
        assertEquals(0.5f, h.state.tension, 1e-6f)
    }

    @Test
    fun `turns below one and above twenty-four both clamp`() {
        val h = ShelfspiraHost()
        h.dispatch(SpiraEvent.SetTurns(0))
        assertEquals(1, h.state.spec.turns)
        h.dispatch(SpiraEvent.SetTurns(30))
        assertEquals(24, h.state.spec.turns)
        assertEquals(2, h.stats.clampedCount)
        assertEquals(SpiraStage.Degraded, h.stage)
    }

    @Test
    fun `pitch below four and above forty both clamp`() {
        val h = ShelfspiraHost()
        h.dispatch(SpiraEvent.SetTurns(12))
        h.dispatch(SpiraEvent.SetPitch(2))
        assertEquals(4, h.state.spec.pitchMm)
        h.dispatch(SpiraEvent.SetPitch(48))
        assertEquals(40, h.state.spec.pitchMm)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `wide pitch marks slack and counts`() {
        val h = ShelfspiraHost()
        h.dispatch(SpiraEvent.SetTurns(12))
        h.dispatch(SpiraEvent.SetPitch(36))
        assertTrue(h.state.slack)
        assertEquals(1, h.stats.slackCount)
        assertEquals(SpiraStage.Degraded, h.stage)
        assertEquals(SpiraMark.SLACK, h.lastMark)
    }

    @Test
    fun `pitch at thirty-two stays not slack`() {
        val h = ShelfspiraHost()
        h.dispatch(SpiraEvent.SetTurns(12))
        h.dispatch(SpiraEvent.SetPitch(32))
        assertFalse(h.state.slack)
        assertEquals(0, h.stats.slackCount)
    }

    @Test
    fun `repeated same turns is idempotent and state unchanged`() {
        val h = ShelfspiraHost()
        h.dispatch(SpiraEvent.SetTurns(10))
        val before = h.state.tension
        h.dispatch(SpiraEvent.SetTurns(10))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(SpiraMark.IDEMPOTENT, h.lastMark)
        assertEquals(before, h.state.tension, 1e-6f)
        assertEquals(10, h.state.spec.turns)
    }

    @Test
    fun `repeated same pitch is idempotent`() {
        val h = ShelfspiraHost()
        h.dispatch(SpiraEvent.SetTurns(10))
        h.dispatch(SpiraEvent.SetPitch(20))
        h.dispatch(SpiraEvent.SetPitch(20))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(20, h.state.spec.pitchMm)
    }

    @Test
    fun `set pitch before turns is rejected`() {
        val h = ShelfspiraHost()
        h.dispatch(SpiraEvent.SetPitch(20))
        assertEquals(SpiraStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(SpiraMark.REJECTED, h.lastMark)
        assertEquals(0, h.state.spec.pitchMm)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ShelfspiraHost()
        h.dispatch(SpiraEvent.SetTurns(0))
        h.dispatch(SpiraEvent.SetPitch(48))
        h.dispatch(SpiraEvent.Reset)
        assertEquals(SpiraStage.Empty, h.stage)
        assertEquals(0, h.state.spec.turns)
        assertTrue(h.stats.eventTotal > 0)
        assertTrue(h.stats.clampedCount > 0)
    }

    @Test
    fun `snapshot carries counters and empty baseline all zero`() {
        val h = ShelfspiraHost()
        h.dispatch(SpiraEvent.SetTurns(0))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        val emptySnap = ShelfspiraStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    // 主路径：圈数等于下限 1 不钳制，回读圈数，不计 clamped。
    @Test
    fun `turns equal lower bound clamps neither`() {
        val h = ShelfspiraHost()
        h.dispatch(SpiraEvent.SetTurns(1))
        assertEquals(1, h.state.spec.turns)
        assertEquals(0, h.stats.clampedCount)
    }

    // 边界：螺距等于上限 40mm 不钳制，回读螺距，不计 clamped（松弛标记按在册闸门方向，不与 PLAIN 绑定）。
    @Test
    fun `pitch equal upper bound clamps neither`() {
        val h = ShelfspiraHost()
        h.dispatch(SpiraEvent.SetTurns(12))
        h.dispatch(SpiraEvent.SetPitch(40))
        assertEquals(40, h.state.spec.pitchMm)
        assertEquals(0, h.stats.clampedCount)
    }
}
