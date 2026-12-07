package io.legado.app.core.host.narcissusform

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 水仙纹瓣形排布纯 JVM 单测：正例（瓣角合度）/ 边界（单瓣、瓣角恰为 24 度、除不尽余角）/
 * 非法（瓣数为负、花径为负、瓣数为零、花径为零）三类齐，断言均为具体值。
 */
class NarcissusformHostTest {

    private fun host() = NarcissusformHost()

    private fun inspect(h: NarcissusformHost, petals: Int, diameter: Int, nowMs: Long = 0L) {
        h.dispatch(FormEvent.Inspect(petalCount = petals, flowerDiameter = diameter, nowMs = nowMs))
    }

    @Test
    fun `ready six petals on ninety diameter`() {
        val h = host()
        inspect(h, 6, 90)
        assertEquals(60, h.state.perPetalAngle)
        assertEquals(0, h.state.angleRemainder)
        assertEquals(30, h.state.coronaDiameter)
        assertFalse(h.state.needReduce)
        assertEquals(6, h.state.advisedPetalCount)
        assertEquals(FormStage.Ready, h.stage)
        assertEquals(FormMark.READY, h.lastMark)
        assertEquals("", h.lastHint)
    }

    @Test
    fun `degraded twenty petals narrow angle`() {
        val h = host()
        inspect(h, 20, 60)
        assertEquals(18, h.state.perPetalAngle)
        assertEquals(0, h.state.angleRemainder)
        assertEquals(20, h.state.coronaDiameter)
        assertTrue(h.state.needReduce)
        assertEquals(15, h.state.advisedPetalCount)
        assertEquals(FormStage.Degraded, h.stage)
        assertEquals(FormMark.TOO_CROWDED, h.lastMark)
        assertEquals("narcissusform-too-crowded", h.lastHint)
        assertEquals(1, h.stats.reduceCount)
    }

    @Test
    fun `single petal spans full circle`() {
        val h = host()
        inspect(h, 1, 30)
        assertEquals(360, h.state.perPetalAngle)
        assertEquals(0, h.state.angleRemainder)
        assertEquals(10, h.state.coronaDiameter)
        assertFalse(h.state.needReduce)
        assertEquals(1, h.state.advisedPetalCount)
        assertEquals(FormStage.Ready, h.stage)
    }

    @Test
    fun `angle exactly twenty four stays ready`() {
        val h = host()
        inspect(h, 15, 48)
        assertEquals(24, h.state.perPetalAngle)
        assertEquals(0, h.state.angleRemainder)
        assertFalse(h.state.needReduce)
        assertEquals(FormStage.Ready, h.stage)
    }

    @Test
    fun `uneven division keeps remainder angle`() {
        val h = host()
        inspect(h, 7, 60)
        assertEquals(51, h.state.perPetalAngle)
        assertEquals(3, h.state.angleRemainder)
        assertEquals(20, h.state.coronaDiameter)
        assertEquals(FormStage.Ready, h.stage)
    }

    @Test
    fun `corona diameter integer division`() {
        val h = host()
        inspect(h, 6, 10)
        assertEquals(3, h.state.coronaDiameter)
        assertEquals(FormStage.Ready, h.stage)
    }

    @Test
    fun `corona diameter ninety nine divides thirty three`() {
        val h = host()
        inspect(h, 6, 99)
        assertEquals(33, h.state.coronaDiameter)
        assertEquals(FormStage.Ready, h.stage)
    }

    @Test
    fun `empty when petal count is zero`() {
        val h = host()
        inspect(h, 0, 90)
        assertEquals(FormMark.PETAL_ZERO, h.lastMark)
        assertEquals("narcissusform-petal-zero", h.lastHint)
        assertEquals(FormStage.Empty, h.stage)
        assertFalse(h.state.resolved)
        assertEquals(1, h.stats.emptyCount)
        assertEquals(1, h.stats.petalZeroCount)
    }

    @Test
    fun `empty when flower diameter is zero`() {
        val h = host()
        inspect(h, 6, 0)
        assertEquals(FormMark.DIAMETER_ZERO, h.lastMark)
        assertEquals("narcissusform-diameter-zero", h.lastHint)
        assertEquals(FormStage.Empty, h.stage)
        assertEquals(1, h.stats.diameterZeroCount)
    }

    @Test
    fun `failed when petal count negative`() {
        val h = host()
        inspect(h, -2, 30)
        assertEquals(FormMark.INVALID, h.lastMark)
        assertEquals("narcissusform-invalid-input", h.lastHint)
        assertEquals(FormStage.Failed, h.stage)
        assertEquals(1, h.reasonCode)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `failed when flower diameter negative`() {
        val h = host()
        inspect(h, 6, -3)
        assertEquals(FormMark.INVALID, h.lastMark)
        assertEquals(FormStage.Failed, h.stage)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `negative both inputs still failed`() {
        val h = host()
        inspect(h, -1, -99)
        assertEquals(FormStage.Failed, h.stage)
        assertEquals(FormMark.INVALID, h.lastMark)
    }

    @Test
    fun `degraded wide flower still advises fifteen`() {
        val h = host()
        inspect(h, 100, 30)
        assertEquals(3, h.state.perPetalAngle)
        assertTrue(h.state.needReduce)
        assertEquals(15, h.state.advisedPetalCount)
        assertEquals(FormStage.Degraded, h.stage)
    }

    @Test
    fun `per petal angular offsets`() {
        val h = host()
        inspect(h, 6, 60)
        assertEquals(60, h.state.perPetalAngle)
        assertEquals(0, h.angleAt(0))
        assertEquals(60, h.angleAt(1))
        assertEquals(180, h.angleAt(3))
    }

    @Test
    fun `reset keeps cumulative stats`() {
        val h = host()
        inspect(h, 6, 90)
        h.dispatch(FormEvent.Reset)
        assertEquals(0, h.state.perPetalAngle)
        assertEquals(0, h.state.angleRemainder)
        assertFalse(h.state.needReduce)
        assertEquals(FormStage.Empty, h.stage)
        assertEquals(2, h.stats.eventTotal)
        assertEquals(1, h.stats.readyCount)
    }

    @Test
    fun `thin diameter corona floor three`() {
        val h = host()
        inspect(h, 6, 9)
        assertEquals(3, h.state.coronaDiameter)
        assertEquals(FormStage.Ready, h.stage)
    }
}
