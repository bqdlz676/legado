package io.legado.app.core.host.peonystep

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 牡丹纹压印·层径递降纯 JVM 单测：正例（层序成立）/ 边界（单层、内层保底径、层数临界）/
 * 非法（层数为负、花径为负、层数为零、花径为零）三类齐，断言均为具体值。
 */
class PeonystepHostTest {

    private fun host() = PeonystepHost()

    private fun inspect(h: PeonystepHost, layers: Int, diameter: Int, nowMs: Long = 0L) {
        h.dispatch(StepEvent.Inspect(layerCount = layers, baseDiameter = diameter, nowMs = nowMs))
    }

    @Test
    fun `ready with three layers descending from one twenty diameter`() {
        val h = host()
        inspect(h, 3, 120)
        assertEquals(listOf(10, 8, 6), h.state.layerPetals)
        assertEquals(24, h.state.totalPetals)
        assertFalse(h.state.needLimitLayer)
        assertEquals(3, h.state.advisedLayerCount)
        assertEquals(FormStage.Ready, h.stage)
        assertEquals(StepMark.READY, h.lastMark)
        assertEquals("", h.lastHint)
    }

    @Test
    fun `degraded when four layers exceed the limit`() {
        val h = host()
        inspect(h, 4, 120)
        assertEquals(listOf(10, 8, 6, 5), h.state.layerPetals)
        assertEquals(29, h.state.totalPetals)
        assertTrue(h.state.needLimitLayer)
        assertEquals(3, h.state.advisedLayerCount)
        assertEquals(FormStage.Degraded, h.stage)
        assertEquals(StepMark.LIMIT, h.lastMark)
        assertEquals("peonystep-need-limit", h.lastHint)
        assertEquals(1, h.stats.limitCount)
    }

    @Test
    fun `single layer keeps its own petal count`() {
        val h = host()
        inspect(h, 1, 48)
        assertEquals(listOf(4), h.state.layerPetals)
        assertEquals(4, h.state.totalPetals)
        assertFalse(h.state.needLimitLayer)
        assertEquals(FormStage.Ready, h.stage)
    }

    @Test
    fun `thin inner layers floor at the minimum diameter`() {
        val h = host()
        inspect(h, 4, 30)
        assertEquals(listOf(2, 1, 1, 1), h.state.layerPetals)
        assertEquals(5, h.state.totalPetals)
        assertTrue(h.state.needLimitLayer)
        assertEquals(FormStage.Degraded, h.stage)
    }

    @Test
    fun `two layers on a sixty diameter`() {
        val h = host()
        inspect(h, 2, 60)
        assertEquals(listOf(5, 3), h.state.layerPetals)
        assertEquals(8, h.state.totalPetals)
        assertEquals(FormStage.Ready, h.stage)
    }

    @Test
    fun `five layers on two hundred diameter still degrade`() {
        val h = host()
        inspect(h, 5, 200)
        assertEquals(listOf(16, 15, 13, 11, 10), h.state.layerPetals)
        assertEquals(65, h.state.totalPetals)
        assertTrue(h.state.needLimitLayer)
        assertEquals(FormStage.Degraded, h.stage)
    }

    @Test
    fun `empty when layer count is zero`() {
        val h = host()
        inspect(h, 0, 50)
        assertEquals(emptyList<Int>(), h.state.layerPetals)
        assertEquals(0, h.state.totalPetals)
        assertEquals(StepMark.LAYER_ZERO, h.lastMark)
        assertEquals("peonystep-layer-zero", h.lastHint)
        assertEquals(FormStage.Empty, h.stage)
        assertEquals(1, h.stats.emptyCount)
    }

    @Test
    fun `empty when base diameter is zero`() {
        val h = host()
        inspect(h, 3, 0)
        assertEquals(StepMark.DIAMETER_ZERO, h.lastMark)
        assertEquals("peonystep-diameter-zero", h.lastHint)
        assertEquals(FormStage.Empty, h.stage)
    }

    @Test
    fun `failed when layer count is negative`() {
        val h = host()
        inspect(h, -2, 100)
        assertEquals(StepMark.INVALID, h.lastMark)
        assertEquals("peonystep-invalid-input", h.lastHint)
        assertEquals(FormStage.Failed, h.stage)
        assertEquals(1, h.reasonCode)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `failed when base diameter is negative`() {
        val h = host()
        inspect(h, 3, -5)
        assertEquals(StepMark.INVALID, h.lastMark)
        assertEquals(FormStage.Failed, h.stage)
    }

    @Test
    fun `three layers on sixty diameter yield nine petals`() {
        val h = host()
        inspect(h, 3, 60)
        assertEquals(listOf(5, 3, 1), h.state.layerPetals)
        assertEquals(9, h.state.totalPetals)
        assertEquals(FormStage.Ready, h.stage)
    }

    @Test
    fun `two layers on one twenty diameter`() {
        val h = host()
        inspect(h, 2, 120)
        assertEquals(listOf(10, 8), h.state.layerPetals)
        assertEquals(18, h.state.totalPetals)
        assertEquals(FormStage.Ready, h.stage)
    }

    @Test
    fun `three layers on thirty six diameter floor inward`() {
        val h = host()
        inspect(h, 3, 36)
        assertEquals(listOf(3, 1, 1), h.state.layerPetals)
        assertEquals(5, h.state.totalPetals)
        assertEquals(FormStage.Ready, h.stage)
    }

    @Test
    fun `petals at layer guard negative and out of range indices`() {
        val h = host()
        inspect(h, 3, 120)
        assertEquals(10, h.petalsAtLayer(0))
        assertEquals(8, h.petalsAtLayer(1))
        assertEquals(0, h.petalsAtLayer(-1))
        assertEquals(0, h.petalsAtLayer(9))
    }

    @Test
    fun `reset clears result but keeps cumulative stats`() {
        val h = host()
        inspect(h, 3, 120)
        h.dispatch(StepEvent.Reset)
        assertEquals(emptyList<Int>(), h.state.layerPetals)
        assertEquals(0, h.state.totalPetals)
        assertEquals(FormStage.Empty, h.stage)
        assertEquals(2, h.stats.eventTotal)
        assertEquals(3, h.stats.layerTotal)
        assertEquals(24, h.stats.petalTotal)
        assertEquals(120, h.stats.diameterTotal)
    }

    @Test
    fun `negative layer beats zero diameter into failed`() {
        val h = host()
        inspect(h, -1, 0)
        assertEquals(FormStage.Failed, h.stage)
        assertEquals(StepMark.INVALID, h.lastMark)
    }
}
