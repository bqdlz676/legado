package io.legado.app.core.host.speckarea

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 斑纹面积单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 * 单斑面积 = 22·r² 整除 7；总面积 = 单斑 × 斑数；覆盖率 = 总面积·1000 整除 画布。
 */
class SpeckareaHostTest {

    private fun host() = SpeckareaHost()

    @Test
    fun `initial face is empty placeholder`() {
        val h = host()
        assertEquals(0, h.state.singleArea)
        assertEquals(0L, h.state.totalArea)
        assertEquals(0, h.state.coveragePerMille)
        assertEquals(SpeckareaStage.Empty, h.stage)
        assertEquals(SpeckareaMark.PLAIN, h.lastMark)
    }

    @Test
    fun `disk area of zero radius is zero`() {
        val h = host()
        assertEquals(0, h.diskArea(0))
    }

    @Test
    fun `disk area matches integer formula`() {
        val h = host()
        assertEquals(3, h.diskArea(1))
        assertEquals(12, h.diskArea(2))
        assertEquals(28, h.diskArea(3))
    }

    @Test
    fun `single area stays non negative`() {
        val h = host()
        h.measure(radius = 4, count = 2, width = 30, height = 30, nowMs = 0L)
        assertTrue(h.state.singleArea >= 0)
        assertEquals(50, h.state.singleArea)
    }

    @Test
    fun `total area equals single area times count`() {
        val h = host()
        h.measure(radius = 3, count = 5, width = 40, height = 40, nowMs = 0L)
        assertEquals(28, h.state.singleArea)
        assertEquals(140L, h.state.totalArea)
    }

    @Test
    fun `coverage per mille matches recomputed canvas`() {
        val h = host()
        h.measure(radius = 3, count = 1, width = 7, height = 7, nowMs = 0L)
        val expected = (h.state.totalArea * 1000L) / (7L * 7L)
        assertEquals(expected.toInt(), h.state.coveragePerMille)
        assertEquals(571, h.state.coveragePerMille)
    }

    @Test
    fun `sparse layout reports ready`() {
        val h = host()
        h.measure(radius = 2, count = 2, width = 20, height = 20, nowMs = 0L)
        assertEquals(SpeckareaStage.Ready, h.stage)
        assertEquals(SpeckareaMark.READY, h.lastMark)
        assertEquals("speckarea.steady", h.state.copyKey)
    }

    @Test
    fun `overcrowded layout reports degraded`() {
        val h = host()
        h.measure(radius = 64, count = 1, width = 8, height = 8, nowMs = 0L)
        assertEquals(SpeckareaStage.Degraded, h.stage)
        assertEquals(SpeckareaMark.DEGRADED, h.lastMark)
        assertEquals("speckarea.dense", h.state.copyKey)
        assertTrue(h.state.coveragePerMille > 900)
    }

    @Test
    fun `zero radius yields empty zero area face`() {
        val h = host()
        h.measure(radius = 0, count = 4, width = 10, height = 10, nowMs = 0L)
        assertEquals(0, h.state.singleArea)
        assertEquals(0L, h.state.totalArea)
        assertEquals(0, h.state.coveragePerMille)
        assertEquals(SpeckareaStage.Empty, h.stage)
        assertEquals(SpeckareaMark.EMPTY, h.lastMark)
        assertEquals("speckarea.blank", h.state.copyKey)
    }

    @Test
    fun `negative radius fails invalid`() {
        val h = host()
        h.measure(radius = -1, count = 2, width = 10, height = 10, nowMs = 0L)
        assertEquals(1, h.stats.invalidCount)
        assertEquals(SpeckareaMark.INVALID, h.lastMark)
        assertEquals(SpeckareaStage.Failed, h.stage)
        assertEquals("radius-illegal", h.lastHint)
    }

    @Test
    fun `zero count fails invalid`() {
        val h = host()
        h.measure(radius = 2, count = 0, width = 10, height = 10, nowMs = 0L)
        assertEquals(SpeckareaMark.INVALID, h.lastMark)
        assertEquals(SpeckareaStage.Failed, h.stage)
    }

    @Test
    fun `negative count fails invalid`() {
        val h = host()
        h.measure(radius = 2, count = -2, width = 10, height = 10, nowMs = 0L)
        assertEquals(SpeckareaStage.Failed, h.stage)
        assertEquals("count-out-of-range", h.lastHint)
    }

    @Test
    fun `zero width fails invalid`() {
        val h = host()
        h.measure(radius = 2, count = 2, width = 0, height = 10, nowMs = 0L)
        assertEquals(SpeckareaMark.INVALID, h.lastMark)
        assertEquals(SpeckareaStage.Failed, h.stage)
        assertEquals("dim-out-of-range", h.lastHint)
    }

    @Test
    fun `zero height fails invalid`() {
        val h = host()
        h.measure(radius = 2, count = 2, width = 10, height = 0, nowMs = 0L)
        assertEquals(SpeckareaStage.Failed, h.stage)
    }

    @Test
    fun `radius above max fails invalid`() {
        val h = host()
        h.measure(radius = 65, count = 2, width = 10, height = 10, nowMs = 0L)
        assertEquals(SpeckareaStage.Failed, h.stage)
    }

    @Test
    fun `negative time fails invalid`() {
        val h = host()
        h.measure(radius = 2, count = 2, width = 10, height = 10, nowMs = -5L)
        assertEquals(SpeckareaMark.INVALID, h.lastMark)
        assertEquals("negative-time", h.lastHint)
        assertEquals(SpeckareaStage.Failed, h.stage)
    }

    @Test
    fun `reset clears stored face`() {
        val h = host()
        h.measure(radius = 3, count = 2, width = 12, height = 12, nowMs = 0L)
        h.dispatch(SpeckareaEvent.Reset)
        assertEquals(0, h.state.singleArea)
        assertEquals(0L, h.state.totalArea)
        assertEquals(SpeckareaStage.Empty, h.stage)
    }

    @Test
    fun `dispatch measure increments event total`() {
        val h = host()
        h.dispatch(SpeckareaEvent.Measure(radius = 2, count = 3, width = 15, height = 15, nowMs = 0L))
        assertEquals(1, h.stats.eventTotal)
        assertEquals(3, h.state.count)
    }

    @Test
    fun `stats snapshot carries concrete counters`() {
        val h = host()
        h.measure(radius = 64, count = 1, width = 8, height = 8, nowMs = 0L)
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["rejectedCount"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(0, snap["invalidCount"])
    }

    @Test
    fun `zero radius records empty radius counter`() {
        val h = host()
        h.measure(radius = 0, count = 2, width = 9, height = 9, nowMs = 0L)
        assertEquals(1, h.stats.emptyRadiusCount)
        assertEquals(0, h.stats.finishedCount)
    }
}
