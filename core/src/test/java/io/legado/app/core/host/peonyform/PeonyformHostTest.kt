package io.legado.app.core.host.peonyform

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 牡丹纹压印·瓣面排布纯 JVM 单测：正例（瓣面成立）/ 边界（十八瓣开角临界、单瓣、满径）/
 * 非法（瓣数为负、花径为负、瓣数为零、花径非法）三类齐，断言均为具体值。
 */
class PeonyformHostTest {

    private fun host() = PeonyformHost()

    private fun form(h: PeonyformHost, count: Int, diameter: Int, nowMs: Long = 0L) {
        h.dispatch(FormEvent.Form(petalCount = count, flowerDiameter = diameter, nowMs = nowMs))
    }

    @Test
    fun `ready when eighteen petals close the angle to the bound`() {
        val h = host()
        form(h, 18, 100)
        assertEquals(20, h.state.petalAngleDeg)
        assertEquals(30, h.state.outerPetalLength)
        assertFalse(h.state.needInnerLayer)
        assertEquals(18, h.state.advisedPetalCount)
        assertEquals(FormStage.Ready, h.stage)
        assertEquals(FormMark.READY, h.lastMark)
        assertEquals("", h.lastHint)
    }

    @Test
    fun `degraded when angle opens beyond twenty degrees`() {
        val h = host()
        form(h, 12, 60)
        assertEquals(30, h.state.petalAngleDeg)
        assertEquals(18, h.state.outerPetalLength)
        assertTrue(h.state.needInnerLayer)
        assertEquals(18, h.state.advisedPetalCount)
        assertEquals(FormStage.Degraded, h.stage)
        assertEquals(FormMark.INNER, h.lastMark)
        assertEquals("peonyform-need-inner", h.lastHint)
        assertEquals(1, h.stats.innerCount)
    }

    @Test
    fun `single petal fans the full circle`() {
        val h = host()
        form(h, 1, 30)
        assertEquals(360, h.state.petalAngleDeg)
        assertEquals(9, h.state.outerPetalLength)
        assertTrue(h.state.needInnerLayer)
        assertEquals(18, h.state.advisedPetalCount)
        assertEquals(FormStage.Degraded, h.stage)
    }

    @Test
    fun `twenty four petals keep a narrow ready angle`() {
        val h = host()
        form(h, 24, 80)
        assertEquals(15, h.state.petalAngleDeg)
        assertEquals(24, h.state.outerPetalLength)
        assertFalse(h.state.needInnerLayer)
        assertEquals(FormStage.Ready, h.stage)
    }

    @Test
    fun `seventeen petals just over the inner bound`() {
        val h = host()
        form(h, 17, 40)
        assertEquals(21, h.state.petalAngleDeg)
        assertEquals(12, h.state.outerPetalLength)
        assertTrue(h.state.needInnerLayer)
        assertEquals(FormStage.Degraded, h.stage)
    }

    @Test
    fun `six petals spread wide and call for inner layer`() {
        val h = host()
        form(h, 6, 120)
        assertEquals(60, h.state.petalAngleDeg)
        assertEquals(36, h.state.outerPetalLength)
        assertTrue(h.state.needInnerLayer)
        assertEquals(FormStage.Degraded, h.stage)
    }

    @Test
    fun `thirty petals stay ready with a small angle`() {
        val h = host()
        form(h, 30, 60)
        assertEquals(12, h.state.petalAngleDeg)
        assertEquals(18, h.state.outerPetalLength)
        assertFalse(h.state.needInnerLayer)
        assertEquals(FormStage.Ready, h.stage)
    }

    @Test
    fun `two petals open a straight wide fan`() {
        val h = host()
        form(h, 2, 200)
        assertEquals(180, h.state.petalAngleDeg)
        assertEquals(60, h.state.outerPetalLength)
        assertTrue(h.state.needInnerLayer)
        assertEquals(FormStage.Degraded, h.stage)
    }

    @Test
    fun `empty when petal count is zero`() {
        val h = host()
        form(h, 0, 50)
        assertEquals(0, h.state.petalAngleDeg)
        assertEquals(FormMark.PETAL_ZERO, h.lastMark)
        assertEquals("peonyform-petal-zero", h.lastHint)
        assertEquals(FormStage.Empty, h.stage)
        assertEquals(1, h.stats.emptyCount)
    }

    @Test
    fun `empty when flower diameter is zero`() {
        val h = host()
        form(h, 5, 0)
        assertEquals(FormMark.DIAMETER_INVALID, h.lastMark)
        assertEquals("peonyform-diameter-invalid", h.lastHint)
        assertEquals(FormStage.Empty, h.stage)
    }

    @Test
    fun `empty when flower diameter exceeds the upper bound`() {
        val h = host()
        form(h, 5, 1001)
        assertEquals(FormMark.DIAMETER_INVALID, h.lastMark)
        assertEquals(FormStage.Empty, h.stage)
    }

    @Test
    fun `failed when petal count is negative`() {
        val h = host()
        form(h, -3, 90)
        assertEquals(FormMark.INVALID, h.lastMark)
        assertEquals("peonyform-invalid-input", h.lastHint)
        assertEquals(FormStage.Failed, h.stage)
        assertEquals(1, h.reasonCode)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `failed when flower diameter is negative`() {
        val h = host()
        form(h, 5, -1)
        assertEquals(FormMark.INVALID, h.lastMark)
        assertEquals(FormStage.Failed, h.stage)
    }

    @Test
    fun `negative count beats invalid diameter into failed`() {
        val h = host()
        form(h, -1, 999)
        assertEquals(FormStage.Failed, h.stage)
        assertEquals(FormMark.INVALID, h.lastMark)
    }

    @Test
    fun `reset clears result but keeps cumulative stats`() {
        val h = host()
        form(h, 12, 60)
        h.dispatch(FormEvent.Reset)
        assertEquals(0, h.state.petalAngleDeg)
        assertEquals(0, h.state.outerPetalLength)
        assertFalse(h.state.needInnerLayer)
        assertEquals(FormStage.Empty, h.stage)
        assertEquals(2, h.stats.eventTotal)
        assertEquals(12, h.stats.countTotal)
        assertEquals(30, h.stats.angleTotal)
        assertEquals(60, h.stats.diameterTotal)
    }

    @Test
    fun `petal tip offsets scale with outer petal length`() {
        val h = host()
        form(h, 12, 60)
        assertEquals(18, h.state.outerPetalLength)
        assertEquals(0, h.petalTipAt(0))
        assertEquals(36, h.petalTipAt(2))
        assertEquals(0, h.petalTipAt(-1))
    }
}
