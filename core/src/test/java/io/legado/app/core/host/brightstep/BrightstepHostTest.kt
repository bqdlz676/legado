package io.legado.app.core.host.brightstep

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 亮度微调状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 * 全程整数口径，步长自适应规则直接钉死在断言里。
 */
class BrightstepHostTest {

    private fun host() = BrightstepHost()

    @Test
    fun `initial state is empty sentinel with step one`() {
        val h = host()
        assertEquals(BrightstepStage.Empty, h.stage)
        assertEquals(0, h.state.current)
        assertEquals(1, h.state.step)
        assertEquals(0, h.state.appliedDelta)
        assertFalse(h.state.floorHit)
        assertFalse(h.state.ceilingHit)
    }

    @Test
    fun `positive three steps at dark end keep step one`() {
        val h = host()
        h.dispatch(BrightstepEvent.Adjust(3))
        assertEquals(3, h.state.current)
        assertEquals(1, h.state.step)
        assertEquals(3, h.state.appliedDelta)
        assertEquals(BrightstepMark.PLAIN, h.lastMark)
        assertEquals(BrightstepStage.Ready, h.stage)
    }

    @Test
    fun `step grows to two after reaching quarter level`() {
        val h = host()
        h.dispatch(BrightstepEvent.Adjust(10))
        h.dispatch(BrightstepEvent.Adjust(10))
        h.dispatch(BrightstepEvent.Adjust(5))
        assertEquals(25, h.state.current)
        h.dispatch(BrightstepEvent.Adjust(5))
        // 25 处 step=1+25/25=2（BrightstepHost:129-130），raw=25+5×2=35
        assertEquals(35, h.state.current)
        assertEquals(2, h.state.step)
    }

    @Test
    fun `near bright end step reaches four and hits ceiling`() {
        val h = host()
        h.dispatch(BrightstepEvent.Adjust(10))
        h.dispatch(BrightstepEvent.Adjust(10))
        h.dispatch(BrightstepEvent.Adjust(5))
        h.dispatch(BrightstepEvent.Adjust(5))
        h.dispatch(BrightstepEvent.Adjust(10))
        h.dispatch(BrightstepEvent.Adjust(10))
        // 55 处 step=1+55/25=3，raw=55+10×3=85（BrightstepHost:129-130）
        assertEquals(85, h.state.current)
        h.dispatch(BrightstepEvent.Adjust(5))
        assertEquals(100, h.state.current)
        assertEquals(4, h.state.step)
        assertTrue(h.state.ceilingHit)
        assertEquals(BrightstepMark.CEILINGHIT, h.lastMark)
    }

    @Test
    fun `negative ten steps clamp to floor and mark floor hit`() {
        val h = host()
        h.dispatch(BrightstepEvent.Adjust(-10))
        assertEquals(0, h.state.current)
        assertTrue(h.state.floorHit)
        assertFalse(h.state.ceilingHit)
        assertEquals(BrightstepMark.FLOORHIT, h.lastMark)
        assertEquals(1, h.stats.floorHitCount)
        assertEquals(BrightstepStage.Degraded, h.stage)
    }

    @Test
    fun `invalid positive delta fails with reason`() {
        val h = host()
        h.dispatch(BrightstepEvent.Adjust(11))
        assertEquals(BrightstepStage.Failed, h.stage)
        assertTrue(h.reason.isNotEmpty())
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `invalid negative delta fails`() {
        val h = host()
        h.dispatch(BrightstepEvent.Adjust(-11))
        assertEquals(BrightstepStage.Failed, h.stage)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `failed stage rejects later adjust events`() {
        val h = host()
        h.dispatch(BrightstepEvent.Adjust(11))
        h.dispatch(BrightstepEvent.Adjust(1))
        assertEquals(BrightstepStage.Failed, h.stage)
        assertEquals(1, h.stats.rejectedCount)
    }

    @Test
    fun `negative applied delta is recorded`() {
        val h = host()
        h.dispatch(BrightstepEvent.Adjust(-3))
        assertEquals(-3, h.state.appliedDelta)
        assertEquals(0, h.state.current)
    }

    @Test
    fun `reset returns to empty sentinel`() {
        val h = host()
        h.dispatch(BrightstepEvent.Adjust(10))
        h.dispatch(BrightstepEvent.Adjust(-4))
        h.dispatch(BrightstepEvent.Reset)
        assertEquals(BrightstepStage.Empty, h.stage)
        assertEquals(0, h.state.current)
        assertEquals(1, h.state.step)
    }

    @Test
    fun `clamped count increments on out of range result`() {
        val h = host()
        h.dispatch(BrightstepEvent.Adjust(-10))
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = host()
        h.dispatch(BrightstepEvent.Adjust(10))
        h.dispatch(BrightstepEvent.Adjust(-10))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["floorHitCount"])
        val emptySnap = BrightstepStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }
}
