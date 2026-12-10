package io.legado.app.core.host.narcissusstep

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 水仙花茎分层纯 JVM 单测：正例（层高合度）/ 边界（单花、层高恰等于花径、除不尽余高）/
 * 非法（花数为负、茎高为负、花径为负、三类零值）三类齐，断言均为具体值。
 */
class NarcissusstepHostTest {

    private fun host() = NarcissusstepHost()

    private fun inspect(h: NarcissusstepHost, flowers: Int, stem: Int, diameter: Int, nowMs: Long = 0L) {
        h.dispatch(StepEvent.Inspect(flowerCount = flowers, stemHeight = stem, flowerDiameter = diameter, nowMs = nowMs))
    }

    @Test
    fun `ready five flowers on one twenty stem`() {
        val h = host()
        inspect(h, 5, 120, 15)
        assertEquals(24, h.state.layerHeight)
        assertEquals(0, h.state.tailHeight)
        assertFalse(h.state.needReduce)
        assertEquals(5, h.state.advisedFlowerCount)
        assertEquals(StepStage.Ready, h.stage)
        assertEquals(StepMark.READY, h.lastMark)
        assertEquals("", h.lastHint)
    }

    @Test
    fun `degraded ten flowers cramped height`() {
        val h = host()
        inspect(h, 10, 120, 15)
        assertEquals(12, h.state.layerHeight)
        assertEquals(0, h.state.tailHeight)
        assertTrue(h.state.needReduce)
        assertEquals(8, h.state.advisedFlowerCount)
        assertEquals(StepStage.Degraded, h.stage)
        assertEquals(StepMark.TOO_CROWDED, h.lastMark)
        assertEquals("narcissusstep-too-crowded", h.lastHint)
        assertEquals(1, h.stats.reduceCount)
    }

    @Test
    fun `single flower spans whole stem`() {
        val h = host()
        inspect(h, 1, 60, 10)
        assertEquals(60, h.state.layerHeight)
        assertEquals(0, h.state.tailHeight)
        assertFalse(h.state.needReduce)
        assertEquals(1, h.state.advisedFlowerCount)
        assertEquals(StepStage.Ready, h.stage)
    }

    @Test
    fun `layer exactly diameter stays ready`() {
        val h = host()
        inspect(h, 4, 60, 15)
        assertEquals(15, h.state.layerHeight)
        assertEquals(0, h.state.tailHeight)
        assertFalse(h.state.needReduce)
        assertEquals(StepStage.Ready, h.stage)
    }

    @Test
    fun `uneven division keeps tail height`() {
        val h = host()
        inspect(h, 3, 20, 5)
        assertEquals(6, h.state.layerHeight)
        assertEquals(2, h.state.tailHeight)
        assertEquals(StepStage.Ready, h.stage)
    }

    @Test
    fun `degraded seven flowers uneven tail`() {
        val h = host()
        inspect(h, 7, 100, 16)
        assertEquals(14, h.state.layerHeight)
        assertEquals(2, h.state.tailHeight)
        assertTrue(h.state.needReduce)
        assertEquals(6, h.state.advisedFlowerCount)
        assertEquals(StepStage.Degraded, h.stage)
    }

    @Test
    fun `degraded short stem advises one flower`() {
        val h = host()
        inspect(h, 5, 10, 15)
        assertEquals(2, h.state.layerHeight)
        assertTrue(h.state.needReduce)
        assertEquals(1, h.state.advisedFlowerCount)
        assertEquals(StepStage.Degraded, h.stage)
    }

    @Test
    fun `empty when flower count is zero`() {
        val h = host()
        inspect(h, 0, 120, 15)
        assertEquals(StepMark.FLOWER_ZERO, h.lastMark)
        assertEquals("narcissusstep-flower-zero", h.lastHint)
        assertEquals(StepStage.Empty, h.stage)
        assertFalse(h.state.resolved)
        assertEquals(1, h.stats.emptyCount)
        assertEquals(1, h.stats.flowerZeroCount)
    }

    @Test
    fun `empty when stem height is zero`() {
        val h = host()
        inspect(h, 5, 0, 15)
        assertEquals(StepMark.STEM_ZERO, h.lastMark)
        assertEquals("narcissusstep-stem-zero", h.lastHint)
        assertEquals(StepStage.Empty, h.stage)
        assertEquals(1, h.stats.stemZeroCount)
    }

    @Test
    fun `empty when flower diameter is zero`() {
        val h = host()
        inspect(h, 5, 120, 0)
        assertEquals(StepMark.DIAMETER_ZERO, h.lastMark)
        assertEquals("narcissusstep-diameter-zero", h.lastHint)
        assertEquals(StepStage.Empty, h.stage)
        assertEquals(1, h.stats.diameterZeroCount)
    }

    @Test
    fun `failed when flower count negative`() {
        val h = host()
        inspect(h, -2, 30, 10)
        assertEquals(StepMark.INVALID, h.lastMark)
        assertEquals("narcissusstep-invalid-input", h.lastHint)
        assertEquals(StepStage.Failed, h.stage)
        assertEquals(1, h.reasonCode)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `failed when stem height negative`() {
        val h = host()
        inspect(h, 5, -3, 10)
        assertEquals(StepMark.INVALID, h.lastMark)
        assertEquals(StepStage.Failed, h.stage)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `failed when flower diameter negative`() {
        val h = host()
        inspect(h, 5, 30, -1)
        assertEquals(StepMark.INVALID, h.lastMark)
        assertEquals(StepStage.Failed, h.stage)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `negative all inputs still failed`() {
        val h = host()
        inspect(h, -1, -9, -2)
        assertEquals(StepStage.Failed, h.stage)
        assertEquals(StepMark.INVALID, h.lastMark)
    }

    @Test
    fun `per flower layer offsets`() {
        val h = host()
        inspect(h, 5, 120, 15)
        assertEquals(24, h.state.layerHeight)
        assertEquals(0, h.layerOffsetAt(0))
        assertEquals(48, h.layerOffsetAt(2))
        assertEquals(96, h.layerOffsetAt(4))
    }

    @Test
    fun `reset keeps cumulative stats`() {
        val h = host()
        inspect(h, 5, 120, 15)
        h.dispatch(StepEvent.Reset)
        assertEquals(0, h.state.layerHeight)
        assertEquals(0, h.state.tailHeight)
        assertFalse(h.state.needReduce)
        assertEquals(StepStage.Empty, h.stage)
        assertEquals(2, h.stats.eventTotal)
        assertEquals(1, h.stats.readyCount)
    }
}
