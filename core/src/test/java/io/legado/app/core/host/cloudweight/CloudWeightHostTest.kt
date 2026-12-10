package io.legado.app.core.host.cloudweight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 压深测算单测：正例（压深未逾纸厚三分之二）/ 边界（恰抵三分之二、薄纸、零压深）/
 * 非法（纸厚为零、负值）三类齐，断言均为具体值。
 */
class CloudWeightHostTest {

    private fun host() = CloudWeightHost()

    private fun model(depth: Int, paperThickness: Int) =
        CloudWeightModel(depth, paperThickness, 1700000000000L)

    @Test
    fun `ready shallow emboss keeps depth`() {
        val state = host().resolve(model(10, 30))
        assertTrue(state is CloudWeightState.Ready)
        val stats = (state as CloudWeightState.Ready).stats
        assertFalse(stats.pressedThrough)
        assertEquals(5, stats.raisedHeight)
        assertEquals(10, stats.suggestedDepth)
    }

    @Test
    fun `degraded deep emboss presses through`() {
        val state = host().resolve(model(25, 30))
        assertTrue(state is CloudWeightState.Degraded)
        val stats = (state as CloudWeightState.Degraded).stats
        assertTrue(stats.pressedThrough)
        assertEquals(12, stats.raisedHeight)
        assertEquals(20, stats.suggestedDepth)
    }

    @Test
    fun `boundary depth equals two thirds of paper`() {
        val state = host().resolve(model(20, 30))
        val stats = (state as CloudWeightState.Ready).stats
        assertFalse(stats.pressedThrough)
        assertEquals(10, stats.raisedHeight)
        assertEquals(20, stats.suggestedDepth)
    }

    @Test
    fun `thin paper pressed through at unit depth`() {
        val state = host().resolve(model(1, 1))
        val stats = (state as CloudWeightState.Degraded).stats
        assertTrue(stats.pressedThrough)
        assertEquals(0, stats.raisedHeight)
        assertEquals(0, stats.suggestedDepth)
    }

    @Test
    fun `zero depth stays ready on thick paper`() {
        val state = host().resolve(model(0, 10))
        val stats = (state as CloudWeightState.Ready).stats
        assertFalse(stats.pressedThrough)
        assertEquals(0, stats.raisedHeight)
        assertEquals(0, stats.suggestedDepth)
    }

    @Test
    fun `empty when paper thickness is zero`() {
        val state = host().resolve(model(5, 0))
        assertTrue(state is CloudWeightState.Empty)
    }

    @Test
    fun `failed when depth is negative`() {
        val state = host().resolve(model(-1, 10))
        assertTrue(state is CloudWeightState.Failed)
    }

    @Test
    fun `failed when paper thickness is negative`() {
        val state = host().resolve(model(5, -2))
        assertTrue(state is CloudWeightState.Failed)
    }

    @Test
    fun `negative depth beats zero paper to failed`() {
        val state = host().resolve(model(-1, 0))
        assertTrue(state is CloudWeightState.Failed)
    }

    @Test
    fun `pressed suggestion lands on safe depth`() {
        val state = host().resolve(model(30, 30))
        val stats = (state as CloudWeightState.Degraded).stats
        assertTrue(stats.pressedThrough)
        assertEquals(15, stats.raisedHeight)
        assertEquals(20, stats.suggestedDepth)
    }

    @Test
    fun `ready depth under safe threshold`() {
        val state = host().resolve(model(12, 18))
        val stats = (state as CloudWeightState.Ready).stats
        assertFalse(stats.pressedThrough)
        assertEquals(6, stats.raisedHeight)
        assertEquals(12, stats.suggestedDepth)
    }

    @Test
    fun `just over threshold degrades`() {
        val state = host().resolve(model(13, 18))
        val stats = (state as CloudWeightState.Degraded).stats
        assertTrue(stats.pressedThrough)
        assertEquals(6, stats.raisedHeight)
        assertEquals(12, stats.suggestedDepth)
    }

    @Test
    fun `large values stay ready`() {
        val state = host().resolve(model(100, 300))
        val stats = (state as CloudWeightState.Ready).stats
        assertFalse(stats.pressedThrough)
        assertEquals(50, stats.raisedHeight)
        assertEquals(100, stats.suggestedDepth)
    }

    @Test
    fun `large deep emboss degrades`() {
        val state = host().resolve(model(250, 300))
        val stats = (state as CloudWeightState.Degraded).stats
        assertTrue(stats.pressedThrough)
        assertEquals(125, stats.raisedHeight)
        assertEquals(200, stats.suggestedDepth)
    }

    @Test
    fun `raised height rounds down half depth`() {
        val state = host().resolve(model(7, 20))
        val stats = (state as CloudWeightState.Ready).stats
        assertFalse(stats.pressedThrough)
        assertEquals(3, stats.raisedHeight)
        assertEquals(7, stats.suggestedDepth)
    }

    @Test
    fun `zero depth on negative paper fails`() {
        val state = host().resolve(model(0, -1))
        assertTrue(state is CloudWeightState.Failed)
    }

    @Test
    fun `ready medium emboss on paper twenty`() {
        val state = host().resolve(model(8, 20))
        val stats = (state as CloudWeightState.Ready).stats
        assertFalse(stats.pressedThrough)
        assertEquals(4, stats.raisedHeight)
        assertEquals(8, stats.suggestedDepth)
    }

    @Test
    fun `degraded medium deep on paper twenty`() {
        val state = host().resolve(model(16, 20))
        val stats = (state as CloudWeightState.Degraded).stats
        assertTrue(stats.pressedThrough)
        assertEquals(8, stats.raisedHeight)
        assertEquals(13, stats.suggestedDepth)
    }

    @Test
    fun `zero depth on thick paper ready`() {
        val state = host().resolve(model(0, 30))
        val stats = (state as CloudWeightState.Ready).stats
        assertFalse(stats.pressedThrough)
        assertEquals(0, stats.raisedHeight)
        assertEquals(0, stats.suggestedDepth)
    }

    @Test
    fun `pressed thin paper at depth three`() {
        val state = host().resolve(model(3, 3))
        val stats = (state as CloudWeightState.Degraded).stats
        assertTrue(stats.pressedThrough)
        assertEquals(1, stats.raisedHeight)
        assertEquals(2, stats.suggestedDepth)
    }

    @Test
    fun `large pressed deep emboss`() {
        val state = host().resolve(model(180, 240))
        val stats = (state as CloudWeightState.Degraded).stats
        assertTrue(stats.pressedThrough)
        assertEquals(90, stats.raisedHeight)
        assertEquals(160, stats.suggestedDepth)
    }

    @Test
    fun `large shallow emboss ready`() {
        val state = host().resolve(model(80, 240))
        val stats = (state as CloudWeightState.Ready).stats
        assertFalse(stats.pressedThrough)
        assertEquals(40, stats.raisedHeight)
        assertEquals(80, stats.suggestedDepth)
    }

    @Test
    fun `raised half rounds down odd depth nine`() {
        val state = host().resolve(model(9, 16))
        val stats = (state as CloudWeightState.Ready).stats
        assertFalse(stats.pressedThrough)
        assertEquals(4, stats.raisedHeight)
        assertEquals(9, stats.suggestedDepth)
    }

    @Test
    fun `depth equal safe threshold stays ready`() {
        val state = host().resolve(model(10, 16))
        val stats = (state as CloudWeightState.Ready).stats
        assertFalse(stats.pressedThrough)
        assertEquals(5, stats.raisedHeight)
        assertEquals(10, stats.suggestedDepth)
    }
}
