package io.legado.app.core.host.shelfarchivolt

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 拱缘线状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ShelfarchivoltHostTest {

    @Test
    fun `fresh host starts empty with zero layering and no sunken`() {
        val h = ShelfarchivoltHost()
        assertEquals(ShelfarchivoltStage.Empty, h.stage)
        assertEquals(0f, h.state.layering, 1e-4f)
        assertFalse(h.state.sunken)
        assertEquals(1, h.state.spec.bandCount)
        assertEquals(0, h.state.spec.springAngleDeg)
    }

    @Test
    fun `set bands seeds condition and lands ready`() {
        val h = ShelfarchivoltHost()
        h.dispatch(ShelfarchivoltEvent.SetBands(4))
        assertEquals(ShelfarchivoltStage.Ready, h.stage)
        assertEquals(4, h.state.spec.bandCount)
    }

    @Test
    fun `standard bands and angle compute layering without sunken`() {
        val h = ShelfarchivoltHost()
        h.dispatch(ShelfarchivoltEvent.SetBands(4))
        h.dispatch(ShelfarchivoltEvent.SetAngle(90))
        // 4/8×0.5 + 90/180×0.5 = 0.25 + 0.25 = 0.5，90 度不判塌陷。
        assertEquals(0.5f, h.state.layering, 1e-3f)
        assertFalse(h.state.sunken)
        assertEquals(ShelfarchivoltStage.Ready, h.stage)
    }

    @Test
    fun `bands below one clamps to one and above eight clamps to eight`() {
        val h = ShelfarchivoltHost()
        h.dispatch(ShelfarchivoltEvent.SetBands(0))
        assertEquals(1, h.state.spec.bandCount)
        assertEquals(1, h.stats.clampedCount)
        h.dispatch(ShelfarchivoltEvent.SetBands(9))
        assertEquals(8, h.state.spec.bandCount)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `angle below zero clamps to zero and above one eighty clamps to one eighty`() {
        val h = ShelfarchivoltHost()
        h.dispatch(ShelfarchivoltEvent.SetBands(4))
        h.dispatch(ShelfarchivoltEvent.SetAngle(-10))
        assertEquals(0, h.state.spec.springAngleDeg)
        assertEquals(1, h.stats.clampedCount)
        h.dispatch(ShelfarchivoltEvent.SetAngle(200))
        assertEquals(180, h.state.spec.springAngleDeg)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `low angle marks sunken and degrades`() {
        val h = ShelfarchivoltHost()
        h.dispatch(ShelfarchivoltEvent.SetBands(4))
        h.dispatch(ShelfarchivoltEvent.SetAngle(15))
        assertTrue(h.state.sunken)
        assertEquals(1, h.stats.sunkenCount)
        assertEquals(ShelfarchivoltMark.SUNKEN, h.lastMark)
        assertEquals(ShelfarchivoltStage.Degraded, h.stage)
    }

    @Test
    fun `angle exactly twenty does not sunken`() {
        val h = ShelfarchivoltHost()
        h.dispatch(ShelfarchivoltEvent.SetBands(4))
        h.dispatch(ShelfarchivoltEvent.SetAngle(20))
        // 严格小于 20 才判塌陷，临界值 20 不判。
        assertFalse(h.state.sunken)
    }

    @Test
    fun `angle nineteen sunken`() {
        val h = ShelfarchivoltHost()
        h.dispatch(ShelfarchivoltEvent.SetBands(4))
        h.dispatch(ShelfarchivoltEvent.SetAngle(19))
        assertTrue(h.state.sunken)
    }

    @Test
    fun `bands event reads back sunken without double counting`() {
        val h = ShelfarchivoltHost()
        h.dispatch(ShelfarchivoltEvent.SetBands(4))
        h.dispatch(ShelfarchivoltEvent.SetAngle(15))
        h.dispatch(ShelfarchivoltEvent.SetBands(5))
        assertTrue(h.state.sunken)
        assertEquals(1, h.stats.sunkenCount)
        assertEquals(ShelfarchivoltMark.PLAIN, h.lastMark)
    }

    @Test
    fun `layering reaches one at full bands and full angle`() {
        val h = ShelfarchivoltHost()
        h.dispatch(ShelfarchivoltEvent.SetBands(8))
        h.dispatch(ShelfarchivoltEvent.SetAngle(180))
        assertEquals(1f, h.state.layering, 1e-4f)
        assertTrue(h.state.layering <= 1f)
    }

    @Test
    fun `layering stays at floor at bare bands and zero angle`() {
        val h = ShelfarchivoltHost()
        h.dispatch(ShelfarchivoltEvent.SetBands(1))
        h.dispatch(ShelfarchivoltEvent.SetAngle(0))
        // 1/8×0.5 + 0 = 0.0625，不低于 0、不高于 1。
        assertEquals(0.0625f, h.state.layering, 1e-4f)
        assertTrue(h.state.layering >= 0f)
    }

    @Test
    fun `repeating same bands and angle is idempotent`() {
        val h = ShelfarchivoltHost()
        h.dispatch(ShelfarchivoltEvent.SetBands(4))
        h.dispatch(ShelfarchivoltEvent.SetAngle(90))
        h.dispatch(ShelfarchivoltEvent.SetBands(4))
        h.dispatch(ShelfarchivoltEvent.SetAngle(90))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(ShelfarchivoltMark.IDEMPOTENT, h.lastMark)
        assertEquals(0.5f, h.state.layering, 1e-3f)
    }

    @Test
    fun `set angle before bands is rejected and stays empty`() {
        val h = ShelfarchivoltHost()
        h.dispatch(ShelfarchivoltEvent.SetAngle(90))
        assertEquals(ShelfarchivoltStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ShelfarchivoltMark.REJECTED, h.lastMark)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ShelfarchivoltHost()
        h.dispatch(ShelfarchivoltEvent.SetBands(4))
        h.dispatch(ShelfarchivoltEvent.SetAngle(90))
        h.dispatch(ShelfarchivoltEvent.Reset)
        assertEquals(ShelfarchivoltStage.Empty, h.stage)
        assertEquals(0f, h.state.layering, 1e-4f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `degradation stays sticky after later compliant input`() {
        val h = ShelfarchivoltHost()
        h.dispatch(ShelfarchivoltEvent.SetBands(-2))
        h.dispatch(ShelfarchivoltEvent.SetBands(4))
        assertEquals(ShelfarchivoltStage.Degraded, h.stage)
        assertEquals(4, h.state.spec.bandCount)
    }

    @Test
    fun `clamped low angle still reads sunken`() {
        val h = ShelfarchivoltHost()
        h.dispatch(ShelfarchivoltEvent.SetBands(4))
        // 原始 -10 夹回下限 0，0 < 20 仍判塌陷；钳制与塌陷两条判定独立。
        h.dispatch(ShelfarchivoltEvent.SetAngle(-10))
        assertEquals(0, h.state.spec.springAngleDeg)
        assertTrue(h.state.sunken)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `raising angle above gate clears sunken flag`() {
        val h = ShelfarchivoltHost()
        h.dispatch(ShelfarchivoltEvent.SetBands(4))
        h.dispatch(ShelfarchivoltEvent.SetAngle(15))
        h.dispatch(ShelfarchivoltEvent.SetAngle(60))
        assertFalse(h.state.sunken)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = ShelfarchivoltHost()
        h.dispatch(ShelfarchivoltEvent.SetBands(-2))
        h.dispatch(ShelfarchivoltEvent.SetBands(-2))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = ShelfarchivoltStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    // 主路径：线脚道数等于下限 1 不钳制，标记 PLAIN，不计 clamped。
    @Test
    fun `bands equal lower bound clamps neither`() {
        val h = ShelfarchivoltHost()
        h.dispatch(ShelfarchivoltEvent.SetBands(1))
        assertEquals(1, h.state.spec.bandCount)
        assertEquals(ShelfarchivoltMark.PLAIN, h.lastMark)
        assertEquals(0, h.stats.clampedCount)
    }

    // 边界：拱心角等于上限 180 度不钳制，不计 clamped。
    @Test
    fun `angle equal upper bound clamps neither`() {
        val h = ShelfarchivoltHost()
        h.dispatch(ShelfarchivoltEvent.SetBands(4))
        h.dispatch(ShelfarchivoltEvent.SetAngle(180))
        assertEquals(180, h.state.spec.springAngleDeg)
        assertEquals(0, h.stats.clampedCount)
    }
}
