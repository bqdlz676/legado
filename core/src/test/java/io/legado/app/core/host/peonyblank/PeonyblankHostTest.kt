package io.legado.app.core.host.peonyblank

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 牡丹纹压印·空态巡检纯 JVM 单测：正例（参数齐备）/ 边界（单瓣降级、花径上下界）/
 * 非法（任一入参为负、瓣数为零、花径非法、层数为零）三类齐，断言均为具体值。
 */
class PeonyblankHostTest {

    private fun host() = PeonyblankHost()

    private fun inspect(h: PeonyblankHost, petals: Int, diameter: Int, layers: Int, nowMs: Long = 0L) {
        h.dispatch(BlankEvent.Inspect(petalCount = petals, flowerDiameter = diameter, layerCount = layers, nowMs = nowMs))
    }

    @Test
    fun `ready when all parameters are present`() {
        val h = host()
        inspect(h, 8, 60, 2)
        assertEquals(0, h.state.emptyKind)
        assertEquals("", h.state.copyKey)
        assertEquals("", h.state.suggestion)
        assertEquals(BlankStage.Ready, h.stage)
        assertEquals(BlankMark.READY, h.lastMark)
    }

    @Test
    fun `degraded when a single petal cannot form a pattern`() {
        val h = host()
        inspect(h, 1, 60, 2)
        assertEquals(0, h.state.emptyKind)
        assertEquals("peonyblank-single", h.state.copyKey)
        assertEquals("单瓣不成纹，建议至少两瓣", h.state.suggestion)
        assertEquals(BlankStage.Degraded, h.stage)
        assertEquals(BlankMark.SINGLE, h.lastMark)
        assertEquals(1, h.stats.singleCount)
    }

    @Test
    fun `empty when petal count is zero`() {
        val h = host()
        inspect(h, 0, 60, 2)
        assertEquals(1, h.state.emptyKind)
        assertEquals("peonyblank-petal-zero", h.state.copyKey)
        assertEquals("添瓣后再压牡丹纹", h.state.suggestion)
        assertEquals(BlankStage.Empty, h.stage)
        assertEquals(BlankMark.PETAL_ZERO, h.lastMark)
        assertEquals(1, h.stats.emptyCount)
    }

    @Test
    fun `empty when flower diameter is zero`() {
        val h = host()
        inspect(h, 5, 0, 2)
        assertEquals(2, h.state.emptyKind)
        assertEquals("peonyblank-diameter-invalid", h.state.copyKey)
        assertEquals("花径须在一至一千之间", h.state.suggestion)
        assertEquals(BlankStage.Empty, h.stage)
        assertEquals(BlankMark.DIAMETER_INVALID, h.lastMark)
    }

    @Test
    fun `empty when flower diameter exceeds the upper bound`() {
        val h = host()
        inspect(h, 5, 1001, 2)
        assertEquals(2, h.state.emptyKind)
        assertEquals("peonyblank-diameter-invalid", h.state.copyKey)
        assertEquals(BlankStage.Empty, h.stage)
    }

    @Test
    fun `empty when layer count is zero`() {
        val h = host()
        inspect(h, 5, 60, 0)
        assertEquals(3, h.state.emptyKind)
        assertEquals("peonyblank-layer-zero", h.state.copyKey)
        assertEquals("补一层花瓣再排纹", h.state.suggestion)
        assertEquals(BlankStage.Empty, h.stage)
        assertEquals(BlankMark.LAYER_ZERO, h.lastMark)
    }

    @Test
    fun `failed when petal count is negative`() {
        val h = host()
        inspect(h, -1, 60, 2)
        assertEquals(BlankMark.INVALID, h.lastMark)
        assertEquals(BlankStage.Failed, h.stage)
        assertEquals(1, h.reasonCode)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `failed when flower diameter is negative`() {
        val h = host()
        inspect(h, 5, -1, 2)
        assertEquals(BlankMark.INVALID, h.lastMark)
        assertEquals(BlankStage.Failed, h.stage)
    }

    @Test
    fun `failed when layer count is negative`() {
        val h = host()
        inspect(h, 5, 60, -1)
        assertEquals(BlankMark.INVALID, h.lastMark)
        assertEquals(BlankStage.Failed, h.stage)
    }

    @Test
    fun `diameter at the upper bound stays ready`() {
        val h = host()
        inspect(h, 6, 1000, 2)
        assertEquals(BlankStage.Ready, h.stage)
        assertEquals(0, h.state.emptyKind)
    }

    @Test
    fun `diameter at the floor stays ready`() {
        val h = host()
        inspect(h, 6, 1, 1)
        assertEquals(BlankStage.Ready, h.stage)
    }

    @Test
    fun `two petals one layer stay ready`() {
        val h = host()
        inspect(h, 2, 50, 1)
        assertEquals(BlankStage.Ready, h.stage)
        assertEquals(2, h.state.petalCount)
    }

    @Test
    fun `negative input beats every empty branch into failed`() {
        val h = host()
        inspect(h, -1, 0, 0)
        assertEquals(BlankStage.Failed, h.stage)
        assertEquals(BlankMark.INVALID, h.lastMark)
    }

    @Test
    fun `reset clears result but keeps cumulative stats`() {
        val h = host()
        inspect(h, 8, 60, 2)
        h.dispatch(BlankEvent.Reset)
        assertEquals(0, h.state.emptyKind)
        assertEquals("", h.state.copyKey)
        assertEquals(BlankStage.Empty, h.stage)
        assertEquals(2, h.stats.eventTotal)
        assertEquals(8, h.stats.petalTotal)
        assertEquals(60, h.stats.diameterTotal)
        assertEquals(2, h.stats.layerTotal)
    }

    @Test
    fun `two ready inspections accumulate totals`() {
        val h = host()
        inspect(h, 8, 60, 2)
        inspect(h, 8, 60, 2)
        assertEquals(BlankStage.Ready, h.stage)
        assertEquals(2, h.stats.eventTotal)
        assertEquals(16, h.stats.petalTotal)
        assertEquals(120, h.stats.diameterTotal)
        assertEquals(4, h.stats.layerTotal)
    }

    @Test
    fun `empty result echoes the original input values`() {
        val h = host()
        inspect(h, 0, 60, 2)
        assertEquals(60, h.state.flowerDiameter)
        assertEquals(2, h.state.layerCount)
        inspect(h, 5, 0, 2)
        assertEquals(5, h.state.petalCount)
        assertEquals(2, h.state.layerCount)
    }
}
