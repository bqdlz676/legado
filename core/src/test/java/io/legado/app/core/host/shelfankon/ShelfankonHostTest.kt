package io.legado.app.core.host.shelfankon

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 托角单测：正例（臂长承重齐备落 Ready、支撑效率折算）/ 边界（过载闸门等号、上下限钳制、
 * 幂等、复位）/ 非法（未设臂长先报承重、空态拒入）三类齐，断言均为具体值。
 */
class ShelfankonHostTest {

    private fun host() = ShelfankonHost()

    @Test
    fun `fresh host starts empty with zero support`() {
        val h = host()
        assertEquals(AnkonStage.Empty, h.stage)
        assertEquals(0f, h.state.support, 1e-5f)
        assertFalse(h.state.overloaded)
        assertNull(h.reason)
    }

    @Test
    fun `set arm alone settles ready with configured arm`() {
        val h = host()
        h.dispatch(AnkonEvent.SetArm(160))
        assertEquals(AnkonStage.Ready, h.stage)
        assertEquals(160, h.state.spec.armMm)
    }

    @Test
    fun `full arm and zero load computes full support`() {
        val h = host()
        h.dispatch(AnkonEvent.SetArm(320))
        h.dispatch(AnkonEvent.SetLoad(0))
        assertEquals(1f, h.state.support, 1e-5f)
        assertEquals(AnkonStage.Ready, h.stage)
    }

    @Test
    fun `short arm and max load computes low support`() {
        val h = host()
        h.dispatch(AnkonEvent.SetArm(40))
        h.dispatch(AnkonEvent.SetLoad(3000))
        assertEquals(0.0625f, h.state.support, 1e-4f)
    }

    @Test
    fun `mid values compute half support`() {
        val h = host()
        h.dispatch(AnkonEvent.SetArm(160))
        h.dispatch(AnkonEvent.SetLoad(1500))
        assertEquals(0.5f, h.state.support, 1e-4f)
    }

    @Test
    fun `load before arm is rejected and stays empty`() {
        val h = host()
        h.dispatch(AnkonEvent.SetLoad(1000))
        assertEquals(AnkonStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(AnkonMark.REJECTED, h.lastMark)
    }

    @Test
    fun `arm below lower bound clamps to minimum`() {
        val h = host()
        h.dispatch(AnkonEvent.SetArm(10))
        assertEquals(AnkonStage.Degraded, h.stage)
        assertEquals(40, h.state.spec.armMm)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `arm above upper bound clamps to maximum`() {
        val h = host()
        h.dispatch(AnkonEvent.SetArm(400))
        assertEquals(320, h.state.spec.armMm)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `load below zero clamps to minimum`() {
        val h = host()
        h.dispatch(AnkonEvent.SetArm(160))
        h.dispatch(AnkonEvent.SetLoad(-50))
        assertEquals(0, h.state.spec.loadG)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `load above max clamps to maximum`() {
        val h = host()
        h.dispatch(AnkonEvent.SetArm(160))
        h.dispatch(AnkonEvent.SetLoad(4000))
        assertEquals(3000, h.state.spec.loadG)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `heavy load marks overloaded degraded`() {
        val h = host()
        h.dispatch(AnkonEvent.SetArm(160))
        h.dispatch(AnkonEvent.SetLoad(2500))
        assertTrue(h.state.overloaded)
        assertEquals(1, h.stats.overloadedCount)
        assertEquals(AnkonStage.Degraded, h.stage)
        assertEquals(AnkonMark.OVERLOADED, h.lastMark)
    }

    @Test
    fun `load at two thousand four hundred stays not overloaded`() {
        val h = host()
        h.dispatch(AnkonEvent.SetArm(160))
        h.dispatch(AnkonEvent.SetLoad(2400))
        assertFalse(h.state.overloaded)
        assertEquals(0, h.stats.overloadedCount)
    }

    @Test
    fun `repeated same arm is idempotent`() {
        val h = host()
        h.dispatch(AnkonEvent.SetArm(160))
        h.dispatch(AnkonEvent.SetLoad(1500))
        h.dispatch(AnkonEvent.SetArm(160))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(2, h.stats.successCount)
        assertEquals(0.5f, h.state.support, 1e-4f)
    }

    @Test
    fun `repeated same load is idempotent`() {
        val h = host()
        h.dispatch(AnkonEvent.SetArm(160))
        h.dispatch(AnkonEvent.SetLoad(1500))
        h.dispatch(AnkonEvent.SetLoad(1500))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(1500, h.state.spec.loadG)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = host()
        h.dispatch(AnkonEvent.SetArm(10))
        h.dispatch(AnkonEvent.SetLoad(4000))
        h.dispatch(AnkonEvent.Reset)
        assertEquals(AnkonStage.Empty, h.stage)
        assertEquals(40, h.state.spec.armMm)
        assertTrue(h.stats.eventTotal > 0)
        assertTrue(h.stats.clampedCount > 0)
    }

    @Test
    fun `snapshot carries counters and empty baseline all zero`() {
        val h = host()
        h.dispatch(AnkonEvent.SetArm(10))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        val emptySnap = ShelfankonStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    // 主路径：臂长等于下限 40 不钳制，标记 PLAIN，不计 clamped。
    @Test
    fun `arm equal lower bound clamps neither`() {
        val h = host()
        h.dispatch(AnkonEvent.SetArm(40))
        assertEquals(40, h.state.spec.armMm)
        assertEquals(AnkonMark.PLAIN, h.lastMark)
        assertEquals(0, h.stats.clampedCount)
    }

    // 边界：承重等于上限 3000 不钳制，不计 clamped。
    @Test
    fun `load equal upper bound clamps neither`() {
        val h = host()
        h.dispatch(AnkonEvent.SetArm(160))
        h.dispatch(AnkonEvent.SetLoad(3000))
        assertEquals(3000, h.state.spec.loadG)
        assertEquals(0, h.stats.clampedCount)
    }

    @Test
    fun `remaining overloaded on arm event does not increment count again`() {
        val h = host()
        h.dispatch(AnkonEvent.SetArm(160))
        h.dispatch(AnkonEvent.SetLoad(2500))
        assertEquals(1, h.stats.overloadedCount)
        h.dispatch(AnkonEvent.SetArm(180))
        assertEquals(1, h.stats.overloadedCount)
        assertTrue(h.state.overloaded)
    }
}
