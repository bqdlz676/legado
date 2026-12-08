package io.legado.app.core.host.inkpalesienna

import io.legado.app.core.host.inkpalesienna.InkpalesiennaEvent
import io.legado.app.core.host.inkpalesienna.InkPalesiennaHost
import io.legado.app.core.host.inkpalesienna.InkpalesiennaMark
import io.legado.app.core.host.inkpalesienna.InkpalesiennaStage
import io.legado.app.core.host.inkpalesienna.InkPalesiennaStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 淡赭配色状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 * 测试框架：org.junit 4（core 仅声明 junit:junit，未引入 kotlin-test）。
 */
class InkPalesiennaHostTest {

    @Test
    fun `fresh host starts empty with zero buff and not gritty`() {
        val h = InkPalesiennaHost()
        assertEquals(InkpalesiennaStage.Empty, h.stage)
        assertEquals(0f, h.state.buff, 1e-6f)
        assertFalse(h.state.gritty)
    }

    @Test
    fun `set sand lands ready with configured sand`() {
        val h = InkPalesiennaHost()
        h.dispatch(InkpalesiennaEvent.SetSand(9))
        assertEquals(InkpalesiennaStage.Ready, h.stage)
        assertEquals(9, h.state.spec.sand)
    }

    @Test
    fun `full eighteen sand and full iron computes full buff`() {
        val h = InkPalesiennaHost()
        h.dispatch(InkpalesiennaEvent.SetSand(18))
        h.dispatch(InkpalesiennaEvent.SetIron(1f))
        assertEquals(1f, h.state.buff, 1e-6f)
        assertEquals(InkpalesiennaStage.Ready, h.stage)
    }

    @Test
    fun `zero sand and zero iron computes zero buff`() {
        val h = InkPalesiennaHost()
        h.dispatch(InkpalesiennaEvent.SetSand(0))
        h.dispatch(InkpalesiennaEvent.SetIron(0f))
        assertEquals(0f, h.state.buff, 1e-6f)
    }

    @Test
    fun `nine sand and half iron computes half buff`() {
        val h = InkPalesiennaHost()
        h.dispatch(InkpalesiennaEvent.SetSand(9))
        h.dispatch(InkpalesiennaEvent.SetIron(0.5f))
        // 判据③中值：9/18×0.6 + 0.5×0.4 = 0.3 + 0.2 = 0.5
        assertEquals(0.5f, h.state.buff, 1e-6f)
    }

    @Test
    fun `sand below zero and above eighteen both clamp`() {
        val h = InkPalesiennaHost()
        h.dispatch(InkpalesiennaEvent.SetSand(-3))
        assertEquals(0, h.state.spec.sand)
        h.dispatch(InkpalesiennaEvent.SetSand(20))
        assertEquals(18, h.state.spec.sand)
        assertEquals(2, h.stats.clampedCount)
        assertEquals(InkpalesiennaMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `iron below zero and above one both clamp`() {
        val h = InkPalesiennaHost()
        h.dispatch(InkpalesiennaEvent.SetSand(9))
        h.dispatch(InkpalesiennaEvent.SetIron(-0.2f))
        assertEquals(0f, h.state.spec.ironRatio, 1e-6f)
        h.dispatch(InkpalesiennaEvent.SetIron(1.3f))
        assertEquals(1f, h.state.spec.ironRatio, 1e-6f)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `iron below twenty marks gritty and counts`() {
        val h = InkPalesiennaHost()
        h.dispatch(InkpalesiennaEvent.SetSand(9))
        h.dispatch(InkpalesiennaEvent.SetIron(0.15f))
        assertTrue(h.state.gritty)
        assertEquals(1, h.stats.grittyCount)
        assertEquals(InkpalesiennaStage.Degraded, h.stage)
        assertEquals(InkpalesiennaMark.GRITTY, h.lastMark)
    }

    @Test
    fun `iron at twenty stays not gritty`() {
        val h = InkPalesiennaHost()
        h.dispatch(InkpalesiennaEvent.SetSand(9))
        h.dispatch(InkpalesiennaEvent.SetIron(0.2f))
        assertFalse(h.state.gritty)
        assertEquals(0, h.stats.grittyCount)
    }

    @Test
    fun `iron before sand is rejected and stays empty`() {
        val h = InkPalesiennaHost()
        h.dispatch(InkpalesiennaEvent.SetIron(0.5f))
        assertEquals(InkpalesiennaStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InkpalesiennaMark.REJECTED, h.lastMark)
        assertEquals(0f, h.state.spec.ironRatio, 1e-6f)
    }

    @Test
    fun `sand alone does not mark gritty`() {
        // 二阶守卫：首字段刚设、铁比仍为默认值时，不得误判粗糙。
        val h = InkPalesiennaHost()
        h.dispatch(InkpalesiennaEvent.SetSand(9))
        assertFalse(h.state.gritty)
        assertEquals(0, h.stats.grittyCount)
    }

    @Test
    fun `repeated same sand is idempotent and state unchanged`() {
        val h = InkPalesiennaHost()
        h.dispatch(InkpalesiennaEvent.SetSand(9))
        h.dispatch(InkpalesiennaEvent.SetIron(0.5f))
        val before = h.state.buff
        h.dispatch(InkpalesiennaEvent.SetSand(9))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(InkpalesiennaMark.IDEMPOTENT, h.lastMark)
        assertEquals(before, h.state.buff, 1e-6f)
        assertEquals(9, h.state.spec.sand)
    }

    @Test
    fun `repeated same iron is idempotent`() {
        val h = InkPalesiennaHost()
        h.dispatch(InkpalesiennaEvent.SetSand(9))
        h.dispatch(InkpalesiennaEvent.SetIron(0.5f))
        h.dispatch(InkpalesiennaEvent.SetIron(0.5f))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(0.5f, h.state.spec.ironRatio, 1e-6f)
    }

    @Test
    fun `nan iron fails the host`() {
        val h = InkPalesiennaHost()
        h.dispatch(InkpalesiennaEvent.SetIron(Float.NaN))
        assertEquals(InkpalesiennaStage.Failed, h.stage)
        assertEquals(InkpalesiennaMark.INVALID, h.lastMark)
        assertTrue(h.reason != null)
    }

    @Test
    fun `infinite iron fails the host`() {
        val h = InkPalesiennaHost()
        h.dispatch(InkpalesiennaEvent.SetIron(Float.POSITIVE_INFINITY))
        assertEquals(InkpalesiennaStage.Failed, h.stage)
        assertEquals(InkpalesiennaMark.INVALID, h.lastMark)
        assertTrue(h.reason != null)
    }

    @Test
    fun `event after failure is rejected and stays failed`() {
        val h = InkPalesiennaHost()
        h.dispatch(InkpalesiennaEvent.SetIron(Float.NaN))
        h.dispatch(InkpalesiennaEvent.SetSand(9))
        assertEquals(InkpalesiennaStage.Failed, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InkpalesiennaMark.REJECTED, h.lastMark)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = InkPalesiennaHost()
        h.dispatch(InkpalesiennaEvent.SetSand(-3))
        h.dispatch(InkpalesiennaEvent.SetIron(1.3f))
        h.dispatch(InkpalesiennaEvent.Reset)
        assertEquals(InkpalesiennaStage.Empty, h.stage)
        assertEquals(0, h.state.spec.sand)
        assertTrue(h.stats.eventTotal > 0)
        assertTrue(h.stats.clampedCount > 0)
    }

    @Test
    fun `snapshot carries counters and empty baseline all zero`() {
        val h = InkPalesiennaHost()
        h.dispatch(InkpalesiennaEvent.SetSand(-3))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        val emptySnap = InkPalesiennaStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `in range pair lands ready and counts success`() {
        val h = InkPalesiennaHost()
        h.dispatch(InkpalesiennaEvent.SetSand(9))
        h.dispatch(InkpalesiennaEvent.SetIron(0.5f))
        assertEquals(InkpalesiennaStage.Ready, h.stage)
        assertEquals(2, h.stats.successCount)
        assertEquals(InkpalesiennaMark.PLAIN, h.lastMark)
    }

    @Test
    fun `failed reason names iron field`() {
        val h = InkPalesiennaHost()
        h.dispatch(InkpalesiennaEvent.SetIron(Float.NaN))
        assertTrue(h.reason!!.contains("铁比"))
    }

    @Test
    fun `reset after failed clears reason and mark`() {
        val h = InkPalesiennaHost()
        h.dispatch(InkpalesiennaEvent.SetIron(Float.POSITIVE_INFINITY))
        h.dispatch(InkpalesiennaEvent.Reset)
        assertEquals(InkpalesiennaStage.Empty, h.stage)
        assertEquals(null, h.reason)
        assertEquals(InkpalesiennaMark.PLAIN, h.lastMark)
    }
}
