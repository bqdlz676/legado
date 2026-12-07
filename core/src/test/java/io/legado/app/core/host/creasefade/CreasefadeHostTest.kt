package io.legado.app.core.host.creasefade

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 折痕消退纯 JVM 单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class CreasefadeHostTest {

    private fun host() = CreasefadeHost()

    private fun sample(h: CreasefadeHost, progress: Int, ageMs: Long, nowMs: Long) {
        h.dispatch(FadeEvent.Sample(progress = progress, ageMs = ageMs, nowMs = nowMs))
    }

    @Test
    fun `initial state empty as fully gone`() {
        val h = host()
        assertEquals(0, h.state.visibility)
        assertTrue(h.state.gone)
        assertEquals(0L, h.state.nextCheckMs)
        assertEquals(FadeStage.Empty, h.stage)
    }

    @Test
    fun `fresh sample at zero age keeps full visibility`() {
        val h = host()
        sample(h, 0, 0L, 12345L)
        assertEquals(1000, h.state.visibility)
        assertFalse(h.state.gone)
        assertEquals(4_320_000L, h.state.nextCheckMs)
        assertEquals(12345L, h.state.sampledAtMs)
        assertEquals(FadeMark.FRESH, h.lastMark)
        assertEquals(FadeStage.Ready, h.stage)
    }

    @Test
    fun `half progress halves visibility at zero age`() {
        val h = host()
        sample(h, 500, 0L, 1L)
        assertEquals(500, h.state.visibility)
        assertFalse(h.state.gone)
    }

    @Test
    fun `half age halves visibility at zero progress`() {
        val h = host()
        sample(h, 0, 43_200_000L, 2L)
        assertEquals(500, h.state.visibility)
        assertFalse(h.state.gone)
    }

    @Test
    fun `full progress fades to zero`() {
        val h = host()
        sample(h, 1000, 0L, 3L)
        assertEquals(0, h.state.visibility)
        assertTrue(h.state.gone)
        assertEquals(0L, h.state.nextCheckMs)
        assertEquals(1, h.stats.goneCount)
    }

    @Test
    fun `age at total period expires and degrades`() {
        val h = host()
        sample(h, 0, 86_400_000L, 4L)
        assertEquals(0, h.state.visibility)
        assertTrue(h.state.gone)
        assertEquals(0L, h.state.nextCheckMs)
        assertEquals(1, h.stats.expiredCount)
        assertEquals(FadeMark.EXPIRED, h.lastMark)
        assertEquals(FadeStage.Degraded, h.stage)
    }

    @Test
    fun `age beyond total period clamps to expired`() {
        val h = host()
        sample(h, 200, 86_400_500L, 5L)
        assertEquals(0, h.state.visibility)
        assertTrue(h.state.gone)
        assertEquals(FadeMark.EXPIRED, h.lastMark)
    }

    @Test
    fun `tiny age loss drops visibility by one`() {
        val h = host()
        sample(h, 0, 1000L, 6L)
        assertEquals(999, h.state.visibility)
        assertFalse(h.state.gone)
    }

    @Test
    fun `negative progress fails`() {
        val h = host()
        sample(h, -1, 0L, 7L)
        assertEquals(1, h.stats.invalidCount)
        assertEquals(FadeMark.INVALID, h.lastMark)
        assertEquals(FadeStage.Failed, h.stage)
        assertEquals(1, h.reasonCode)
    }

    @Test
    fun `progress above thousand fails`() {
        val h = host()
        sample(h, 1001, 0L, 8L)
        assertEquals(FadeStage.Failed, h.stage)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `negative age fails`() {
        val h = host()
        sample(h, 100, -1L, 9L)
        assertEquals(FadeStage.Failed, h.stage)
        assertEquals(FadeMark.INVALID, h.lastMark)
    }

    @Test
    fun `fresh next check never below minimum`() {
        val h = host()
        sample(h, 0, 0L, 10L)
        assertFalse(h.state.gone)
        assertTrue(h.state.nextCheckMs >= 1_000L)
    }

    @Test
    fun `reset clears result and restores empty`() {
        val h = host()
        sample(h, 300, 1000L, 11L)
        h.dispatch(FadeEvent.Reset)
        assertEquals(0, h.state.visibility)
        assertTrue(h.state.gone)
        assertEquals(FadeStage.Empty, h.stage)
    }

    @Test
    fun `stats snapshot carries concrete counters`() {
        val h = host()
        sample(h, 0, 0L, 12L)
        sample(h, 1000, 0L, 13L)
        val snap = h.stats.snapshot()
        assertEquals(2, snap["sampleTotal"])
        assertEquals(1, snap["goneCount"])
        assertEquals(0, snap["invalidCount"])
    }

    @Test
    fun `all visibility values stay in bounds`() {
        val h = host()
        sample(h, 400, 20_000_000L, 14L)
        assertTrue(h.state.visibility in 0..1000)
    }
}
