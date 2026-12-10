package io.legado.app.core.host.cloudstep

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 涡卷测算单测：正例（线宽未逾半径三分之一）/ 边界（恰抵三分之一、小半径、零圈）/
 * 非法（半径为零、线宽为零、负值）三类齐，断言均为具体值。
 */
class CloudStepHostTest {

    private fun host() = CloudStepHost()

    private fun model(radius: Int, lineWidth: Int) =
        CloudStepModel(radius, lineWidth, 1700000000000L)

    @Test
    fun `ready narrow line keeps five rings`() {
        val state = host().resolve(model(30, 3))
        assertTrue(state is CloudStepState.Ready)
        val stats = (state as CloudStepState.Ready).stats
        assertFalse(stats.blurry)
        assertEquals(5, stats.ringCount)
        assertEquals(3, stats.suggestedLineWidth)
    }

    @Test
    fun `degraded thick line blurs the swirl`() {
        val state = host().resolve(model(30, 11))
        assertTrue(state is CloudStepState.Degraded)
        val stats = (state as CloudStepState.Degraded).stats
        assertTrue(stats.blurry)
        assertEquals(1, stats.ringCount)
        assertEquals(10, stats.suggestedLineWidth)
    }

    @Test
    fun `boundary line equals third of radius`() {
        val state = host().resolve(model(9, 3))
        val stats = (state as CloudStepState.Ready).stats
        assertFalse(stats.blurry)
        assertEquals(1, stats.ringCount)
        assertEquals(3, stats.suggestedLineWidth)
    }

    @Test
    fun `blurry line just above third of radius`() {
        val state = host().resolve(model(9, 4))
        val stats = (state as CloudStepState.Degraded).stats
        assertTrue(stats.blurry)
        assertEquals(1, stats.ringCount)
        assertEquals(3, stats.suggestedLineWidth)
    }

    @Test
    fun `ready single stroke on small radius`() {
        val state = host().resolve(model(3, 1))
        val stats = (state as CloudStepState.Ready).stats
        assertFalse(stats.blurry)
        assertEquals(1, stats.ringCount)
        assertEquals(1, stats.suggestedLineWidth)
    }

    @Test
    fun `tiny radius degrades with zero rings`() {
        val state = host().resolve(model(1, 1))
        val stats = (state as CloudStepState.Degraded).stats
        assertTrue(stats.blurry)
        assertEquals(0, stats.ringCount)
        assertEquals(1, stats.suggestedLineWidth)
    }

    @Test
    fun `empty when radius is zero`() {
        val state = host().resolve(model(0, 2))
        assertTrue(state is CloudStepState.Empty)
    }

    @Test
    fun `empty when line width is zero`() {
        val state = host().resolve(model(5, 0))
        assertTrue(state is CloudStepState.Empty)
    }

    @Test
    fun `failed when radius is negative`() {
        val state = host().resolve(model(-1, 3))
        assertTrue(state is CloudStepState.Failed)
    }

    @Test
    fun `failed when line width is negative`() {
        val state = host().resolve(model(5, -2))
        assertTrue(state is CloudStepState.Failed)
    }

    @Test
    fun `negative radius beats zero line width to failed`() {
        val state = host().resolve(model(-1, 0))
        assertTrue(state is CloudStepState.Failed)
    }

    @Test
    fun `ring count spends two stroke widths per ring`() {
        val state = host().resolve(model(20, 2))
        val stats = (state as CloudStepState.Ready).stats
        assertFalse(stats.blurry)
        assertEquals(5, stats.ringCount)
        assertEquals(2, stats.suggestedLineWidth)
    }

    @Test
    fun `degraded thick line on large radius`() {
        val state = host().resolve(model(60, 25))
        val stats = (state as CloudStepState.Degraded).stats
        assertTrue(stats.blurry)
        assertEquals(1, stats.ringCount)
        assertEquals(20, stats.suggestedLineWidth)
    }

    @Test
    fun `ready wide line still under third`() {
        val state = host().resolve(model(100, 30))
        val stats = (state as CloudStepState.Ready).stats
        assertFalse(stats.blurry)
        assertEquals(1, stats.ringCount)
        assertEquals(30, stats.suggestedLineWidth)
    }

    @Test
    fun `suggestion clamps to one on two pixel radius`() {
        val state = host().resolve(model(2, 1))
        val stats = (state as CloudStepState.Degraded).stats
        assertTrue(stats.blurry)
        assertEquals(1, stats.ringCount)
        assertEquals(1, stats.suggestedLineWidth)
    }

    @Test
    fun `boundary radius six line two ready`() {
        val state = host().resolve(model(6, 2))
        val stats = (state as CloudStepState.Ready).stats
        assertFalse(stats.blurry)
        assertEquals(1, stats.ringCount)
        assertEquals(2, stats.suggestedLineWidth)
    }

    @Test
    fun `ready radius twelve keeps two rings`() {
        val state = host().resolve(model(12, 3))
        val stats = (state as CloudStepState.Ready).stats
        assertFalse(stats.blurry)
        assertEquals(2, stats.ringCount)
        assertEquals(3, stats.suggestedLineWidth)
    }

    @Test
    fun `blurry radius twelve thick line`() {
        val state = host().resolve(model(12, 5))
        val stats = (state as CloudStepState.Degraded).stats
        assertTrue(stats.blurry)
        assertEquals(1, stats.ringCount)
        assertEquals(4, stats.suggestedLineWidth)
    }

    @Test
    fun `tiny radius reports zero rings`() {
        val state = host().resolve(model(1, 3))
        val stats = (state as CloudStepState.Degraded).stats
        assertTrue(stats.blurry)
        assertEquals(0, stats.ringCount)
        assertEquals(1, stats.suggestedLineWidth)
    }

    @Test
    fun `ready thin line radius ten`() {
        val state = host().resolve(model(10, 1))
        val stats = (state as CloudStepState.Ready).stats
        assertFalse(stats.blurry)
        assertEquals(5, stats.ringCount)
        assertEquals(1, stats.suggestedLineWidth)
    }

    @Test
    fun `degraded radius twenty line seven`() {
        val state = host().resolve(model(20, 7))
        val stats = (state as CloudStepState.Degraded).stats
        assertTrue(stats.blurry)
        assertEquals(1, stats.ringCount)
        assertEquals(6, stats.suggestedLineWidth)
    }

    @Test
    fun `large radius narrow line ready`() {
        val state = host().resolve(model(200, 10))
        val stats = (state as CloudStepState.Ready).stats
        assertFalse(stats.blurry)
        assertEquals(10, stats.ringCount)
        assertEquals(10, stats.suggestedLineWidth)
    }

    @Test
    fun `boundary radius three line one ready`() {
        val state = host().resolve(model(3, 1))
        val stats = (state as CloudStepState.Ready).stats
        assertFalse(stats.blurry)
        assertEquals(1, stats.ringCount)
        assertEquals(1, stats.suggestedLineWidth)
    }

    @Test
    fun `degraded radius four line two`() {
        val state = host().resolve(model(4, 2))
        val stats = (state as CloudStepState.Degraded).stats
        assertTrue(stats.blurry)
        assertEquals(1, stats.ringCount)
        assertEquals(1, stats.suggestedLineWidth)
    }
}
