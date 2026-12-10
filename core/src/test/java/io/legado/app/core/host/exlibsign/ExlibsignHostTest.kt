package io.legado.app.core.host.exlibsign

import io.legado.app.core.host.exlibsign.ExlibsignEvent
import io.legado.app.core.host.exlibsign.ExlibsignHost
import io.legado.app.core.host.exlibsign.ExlibsignMark
import io.legado.app.core.host.exlibsign.ExlibsignStage
import io.legado.app.core.host.exlibsign.ExlibsignStats
import io.legado.app.core.host.exlibsign.StrokePoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 签名笔迹状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ExlibsignHostTest {

    @Test
    fun `fresh host starts empty with zero length and no expiry`() {
        val h = ExlibsignHost()
        assertEquals(ExlibsignStage.Empty, h.stage)
        assertEquals(0, h.state.strokeLength)
        assertEquals(0L, h.state.sealMs)
        assertFalse(h.state.expired)
    }

    @Test
    fun `two points give manhattan length seven`() {
        val h = ExlibsignHost()
        val points = listOf(StrokePoint(0, 0, 0L), StrokePoint(3, 4, 1000L))
        h.dispatch(ExlibsignEvent.Sign(points, sealMs = 1000L))
        assertEquals(7, h.state.strokeLength)
        assertEquals(1000L, h.state.sealMs)
        assertEquals(ExlibsignStage.Ready, h.stage)
        assertEquals(ExlibsignMark.PLAIN, h.lastMark)
    }

    @Test
    fun `three points accumulate length along segments`() {
        val h = ExlibsignHost()
        val points = listOf(
            StrokePoint(0, 0, 0L),
            StrokePoint(3, 0, 500L),
            StrokePoint(3, 4, 1000L),
        )
        h.dispatch(ExlibsignEvent.Sign(points, sealMs = 1000L))
        assertEquals(7, h.state.strokeLength)
    }

    @Test
    fun `single point is short and empty`() {
        val h = ExlibsignHost()
        h.dispatch(ExlibsignEvent.Sign(listOf(StrokePoint(5, 5, 0L)), sealMs = 1000L))
        assertEquals(ExlibsignStage.Empty, h.stage)
        assertEquals(ExlibsignMark.SHORT, h.lastMark)
        assertEquals(1, h.stats.shortCount)
    }

    @Test
    fun `no points is short and empty`() {
        val h = ExlibsignHost()
        h.dispatch(ExlibsignEvent.Sign(emptyList(), sealMs = 1000L))
        assertEquals(ExlibsignStage.Empty, h.stage)
        assertEquals(0, h.state.strokeLength)
    }

    @Test
    fun `negative seal timestamp rejects and enters failed`() {
        val h = ExlibsignHost()
        h.dispatch(ExlibsignEvent.Sign(emptyList(), sealMs = -1L))
        assertEquals(ExlibsignStage.Failed, h.stage)
        assertEquals(1, h.stats.rejectedCount)
    }

    @Test
    fun `age exactly sixty thousand milliseconds stays valid`() {
        val h = ExlibsignHost()
        val points = listOf(StrokePoint(0, 0, 0L), StrokePoint(3, 4, 1000L))
        h.dispatch(ExlibsignEvent.Sign(points, sealMs = 1000L))
        h.dispatch(ExlibsignEvent.Tick(nowMs = 61_000L))
        assertEquals(60_000L, h.state.ageMs)
        assertFalse(h.state.expired)
        assertEquals(ExlibsignMark.PLAIN, h.lastMark)
    }

    @Test
    fun `age one millisecond over threshold expires and degrades`() {
        val h = ExlibsignHost()
        val points = listOf(StrokePoint(0, 0, 0L), StrokePoint(3, 4, 1000L))
        h.dispatch(ExlibsignEvent.Sign(points, sealMs = 1000L))
        h.dispatch(ExlibsignEvent.Tick(nowMs = 61_001L))
        assertEquals(60_001L, h.state.ageMs)
        assertTrue(h.state.expired)
        assertEquals(ExlibsignMark.EXPIRED, h.lastMark)
        assertEquals(ExlibsignStage.Degraded, h.stage)
        assertEquals(1, h.stats.expiredCount)
    }

    @Test
    fun `seal in future is a clock inversion and fails`() {
        val h = ExlibsignHost()
        val points = listOf(StrokePoint(0, 0, 0L), StrokePoint(3, 4, 1000L))
        h.dispatch(ExlibsignEvent.Sign(points, sealMs = 1000L))
        h.dispatch(ExlibsignEvent.Tick(nowMs = 500L))
        assertEquals(ExlibsignStage.Failed, h.stage)
        assertEquals(ExlibsignMark.FUTURE, h.lastMark)
        assertEquals(1, h.stats.futureCount)
    }

    @Test
    fun `negative now timestamp rejects`() {
        val h = ExlibsignHost()
        val points = listOf(StrokePoint(0, 0, 0L), StrokePoint(3, 4, 1000L))
        h.dispatch(ExlibsignEvent.Sign(points, sealMs = 1000L))
        h.dispatch(ExlibsignEvent.Tick(nowMs = -1L))
        assertEquals(1, h.stats.rejectedCount)
    }

    @Test
    fun `tick before signing rejects and stays empty`() {
        val h = ExlibsignHost()
        h.dispatch(ExlibsignEvent.Tick(nowMs = 1000L))
        assertEquals(ExlibsignStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
    }

    @Test
    fun `expired signature resets to empty`() {
        val h = ExlibsignHost()
        val points = listOf(StrokePoint(0, 0, 0L), StrokePoint(3, 4, 1000L))
        h.dispatch(ExlibsignEvent.Sign(points, sealMs = 1000L))
        h.dispatch(ExlibsignEvent.Tick(nowMs = 62_000L))
        h.dispatch(ExlibsignEvent.Reset)
        assertEquals(ExlibsignStage.Empty, h.stage)
        assertFalse(h.state.expired)
        assertEquals(0, h.state.strokeLength)
    }

    @Test
    fun `backward stroke direction still sums absolute deltas`() {
        val h = ExlibsignHost()
        val points = listOf(StrokePoint(5, 5, 0L), StrokePoint(2, 1, 1000L))
        h.dispatch(ExlibsignEvent.Sign(points, sealMs = 1000L))
        assertEquals(7, h.state.strokeLength)
    }

    @Test
    fun `age between seal and now is the concrete delta`() {
        val h = ExlibsignHost()
        val points = listOf(StrokePoint(0, 0, 0L), StrokePoint(3, 4, 2000L))
        h.dispatch(ExlibsignEvent.Sign(points, sealMs = 2000L))
        h.dispatch(ExlibsignEvent.Tick(nowMs = 5000L))
        assertEquals(3_000L, h.state.ageMs)
        assertFalse(h.state.expired)
    }

    @Test
    fun `age under threshold remains valid`() {
        val h = ExlibsignHost()
        val points = listOf(StrokePoint(0, 0, 0L), StrokePoint(3, 4, 1000L))
        h.dispatch(ExlibsignEvent.Sign(points, sealMs = 1000L))
        h.dispatch(ExlibsignEvent.Tick(nowMs = 60_999L))
        assertEquals(59_999L, h.state.ageMs)
        assertFalse(h.state.expired)
    }

    @Test
    fun `stats snapshot empty baseline is all zero`() {
        val h = ExlibsignHost()
        val snap = h.stats.snapshot()
        assertTrue(snap.values.all { it == 0 })
        val emptySnap = ExlibsignStats.Empty.snapshot()
        assertEquals(0, emptySnap["eventTotal"])
    }

    // 对账 · 复位只回无签面孔，事件总数与成功计数保留。
    @Test
    fun `reset keeps accumulated sign stats`() {
        val h = ExlibsignHost()
        val points = listOf(StrokePoint(0, 0, 0L), StrokePoint(3, 4, 1000L))
        h.dispatch(ExlibsignEvent.Sign(points, sealMs = 1000L))
        h.dispatch(ExlibsignEvent.Tick(nowMs = 61_000L))
        h.dispatch(ExlibsignEvent.Reset)
        assertEquals(3, h.stats.eventTotal)
        assertEquals(2, h.stats.successCount)
    }

    // 对账 · Failed 之后落签同样被挡回，拒数再计一次，状态不被覆盖。
    @Test
    fun `failed stage blocks later sign again`() {
        val h = ExlibsignHost()
        h.dispatch(ExlibsignEvent.Sign(emptyList(), sealMs = -1L))
        val points = listOf(StrokePoint(0, 0, 0L), StrokePoint(3, 4, 1000L))
        h.dispatch(ExlibsignEvent.Sign(points, sealMs = 1000L))
        assertEquals(ExlibsignStage.Failed, h.stage)
        assertEquals(2, h.stats.rejectedCount)
    }
}
