package io.legado.app.core.host.petalloop

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 花边排花纯 JVM 单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class PetalloopHostTest {

    private fun host() = PetalloopHost()

    private fun plan(h: PetalloopHost, total: Int, pitch: Int, nowMs: Long = 0L) {
        h.dispatch(LoopEvent.Plan(totalLength = total, pitch = pitch, nowMs = nowMs))
    }

    @Test
    fun `initial state empty with no flowers`() {
        val h = host()
        assertEquals(0, h.state.flowerCount)
        assertEquals(0, h.state.remainder)
        assertFalse(h.state.needTail)
        assertEquals(0, h.state.flowers.size)
        assertEquals(LoopStage.Empty, h.stage)
        assertEquals(0, h.stats.eventTotal)
    }

    @Test
    fun `exact division plants five flowers with no tail`() {
        val h = host()
        plan(h, 100, 20)
        assertEquals(5, h.state.flowerCount)
        assertEquals(0, h.state.remainder)
        assertFalse(h.state.needTail)
        assertEquals(20, h.state.flowers[0].offset)
        assertEquals(40, h.state.flowers[1].offset)
        assertEquals(60, h.state.flowers[2].offset)
        assertEquals(80, h.state.flowers[3].offset)
        assertEquals(100, h.state.flowers[4].offset)
        assertEquals(LoopMark.READY, h.lastMark)
        assertEquals(LoopStage.Ready, h.stage)
    }

    @Test
    fun `remainder leaves a tail that needs closing`() {
        val h = host()
        plan(h, 100, 30)
        assertEquals(3, h.state.flowerCount)
        assertEquals(10, h.state.remainder)
        assertTrue(h.state.needTail)
        assertEquals(30, h.state.flowers[0].offset)
        assertEquals(60, h.state.flowers[1].offset)
        assertEquals(90, h.state.flowers[2].offset)
        assertEquals(LoopMark.TAIL, h.lastMark)
        assertEquals("loop-tail-needed", h.lastHint)
        assertEquals(LoopStage.Degraded, h.stage)
    }

    @Test
    fun `zero length lands empty with length mark`() {
        val h = host()
        plan(h, 0, 20)
        assertEquals(0, h.state.flowerCount)
        assertEquals(LoopMark.LENGTH_ZERO, h.lastMark)
        assertEquals("loop-length-zero", h.lastHint)
        assertEquals(LoopStage.Empty, h.stage)
        assertEquals(1, h.stats.emptyCount)
    }

    @Test
    fun `zero pitch lands empty with pitch mark`() {
        val h = host()
        plan(h, 100, 0)
        assertEquals(0, h.state.flowerCount)
        assertEquals(LoopMark.PITCH_ZERO, h.lastMark)
        assertEquals("loop-pitch-zero", h.lastHint)
        assertEquals(LoopStage.Empty, h.stage)
        assertEquals(1, h.stats.emptyCount)
    }

    @Test
    fun `negative total length fails`() {
        val h = host()
        plan(h, -1, 20)
        assertEquals(LoopMark.INVALID, h.lastMark)
        assertEquals("loop-invalid-input", h.lastHint)
        assertEquals(LoopStage.Failed, h.stage)
        assertEquals(1, h.reasonCode)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `negative pitch fails`() {
        val h = host()
        plan(h, 100, -2)
        assertEquals(LoopStage.Failed, h.stage)
        assertEquals(LoopMark.INVALID, h.lastMark)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `one unit length plants one flower`() {
        val h = host()
        plan(h, 1, 1)
        assertEquals(1, h.state.flowerCount)
        assertEquals(0, h.state.remainder)
        assertEquals(1, h.state.flowers.first().offset)
        assertEquals(LoopStage.Ready, h.stage)
    }

    @Test
    fun `seven by three leaves one unit remainder`() {
        val h = host()
        plan(h, 7, 3)
        assertEquals(2, h.state.flowerCount)
        assertEquals(1, h.state.remainder)
        assertTrue(h.state.needTail)
        assertEquals(3, h.state.flowers[0].offset)
        assertEquals(6, h.state.flowers[1].offset)
    }

    @Test
    fun `flower list size matches flower count`() {
        val h = host()
        plan(h, 50, 7)
        assertEquals(h.state.flowerCount, h.state.flowers.size)
        assertEquals(7, h.state.flowerCount)
        assertEquals(1, h.state.flowers.first().seq)
        assertEquals(7, h.state.flowers.last().seq)
    }

    @Test
    fun `reset clears flowers and restores empty`() {
        val h = host()
        plan(h, 100, 20)
        h.dispatch(LoopEvent.Reset)
        assertEquals(0, h.state.flowers.size)
        assertEquals(0, h.state.totalLength)
        assertEquals(LoopStage.Empty, h.stage)
        assertEquals(LoopMark.READY, h.lastMark)
    }

    @Test
    fun `stats snapshot carries concrete counters`() {
        val h = host()
        plan(h, 100, 20)
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(5, snap["flowerTotal"])
        assertEquals(100, snap["lengthTotal"])
        assertEquals(0, snap["tailCount"])
        assertEquals(0, snap["invalidCount"])
    }

    @Test
    fun `tail counters accumulate across plans`() {
        val h = host()
        plan(h, 100, 30)
        plan(h, 7, 3)
        assertEquals(2, h.stats.tailCount)
        assertEquals(5, h.stats.flowerTotal)
        assertEquals(107, h.stats.lengthTotal)
    }

    @Test
    fun `failed plan keeps previous valid result`() {
        val h = host()
        plan(h, 100, 20)
        plan(h, -3, 1)
        assertEquals(100, h.state.totalLength)
        assertEquals(5, h.state.flowerCount)
        assertEquals(LoopStage.Failed, h.stage)
    }

    @Test
    fun `event total counts every dispatched event`() {
        val h = host()
        plan(h, 100, 20)
        plan(h, 7, 3)
        h.dispatch(LoopEvent.Reset)
        assertEquals(3, h.stats.eventTotal)
    }

    @Test
    fun `zero length keeps entered pitch in result`() {
        val h = host()
        plan(h, 0, 20)
        assertEquals(20, h.state.pitch)
        assertEquals(0, h.state.flowers.size)
        assertEquals(LoopStage.Empty, h.stage)
    }
}
