package io.legado.app.core.host.readingmeridian

import io.legado.app.core.host.readingmeridian.ReadingmeridianEvent
import io.legado.app.core.host.readingmeridian.ReadingmeridianHost
import io.legado.app.core.host.readingmeridian.ReadingmeridianMark
import io.legado.app.core.host.readingmeridian.ReadingmeridianStage
import io.legado.app.core.host.readingmeridian.ReadingmeridianStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 阅读子午状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ReadingmeridianHostTest {

    @Test
    fun `fresh host starts empty with zero intensity and empty band`() {
        val h = ReadingmeridianHost()
        assertEquals(ReadingmeridianStage.Empty, h.stage)
        assertEquals(0f, h.state.intensity, 1e-6f)
        assertEquals("", h.state.band)
    }

    @Test
    fun `morning hour maps to morning band with strong intensity`() {
        val h = ReadingmeridianHost()
        h.dispatch(ReadingmeridianEvent.SetHour(8))
        assertEquals(ReadingmeridianStage.Ready, h.stage)
        assertEquals("晨", h.state.band)
        assertEquals(0.8f, h.state.intensity, 1e-6f)
    }

    @Test
    fun `noon hour maps to noon band`() {
        val h = ReadingmeridianHost()
        h.dispatch(ReadingmeridianEvent.SetHour(12))
        assertEquals("昼", h.state.band)
        assertEquals(0.6f, h.state.intensity, 1e-6f)
    }

    @Test
    fun `dusk hour maps to dusk band`() {
        val h = ReadingmeridianHost()
        h.dispatch(ReadingmeridianEvent.SetHour(18))
        assertEquals("夕", h.state.band)
        assertEquals(0.7f, h.state.intensity, 1e-6f)
    }

    @Test
    fun `late night hour maps to night band`() {
        val h = ReadingmeridianHost()
        h.dispatch(ReadingmeridianEvent.SetHour(22))
        assertEquals("夜", h.state.band)
        assertEquals(0.35f, h.state.intensity, 1e-6f)
    }

    @Test
    fun `early morning hour maps to night band`() {
        val h = ReadingmeridianHost()
        h.dispatch(ReadingmeridianEvent.SetHour(3))
        assertEquals("夜", h.state.band)
        assertEquals(0.35f, h.state.intensity, 1e-6f)
    }

    @Test
    fun `segment boundaries map to the later band`() {
        val h = ReadingmeridianHost()
        h.dispatch(ReadingmeridianEvent.SetHour(11))
        assertEquals("昼", h.state.band)
        h.dispatch(ReadingmeridianEvent.SetHour(17))
        assertEquals("夕", h.state.band)
        h.dispatch(ReadingmeridianEvent.SetHour(21))
        assertEquals("夜", h.state.band)
        h.dispatch(ReadingmeridianEvent.SetHour(5))
        assertEquals("晨", h.state.band)
    }

    @Test
    fun `hour above twenty three wraps modulo and counts wrapped`() {
        val h = ReadingmeridianHost()
        h.dispatch(ReadingmeridianEvent.SetHour(30))
        assertEquals(6, h.state.spec.hour)
        assertEquals("晨", h.state.band)
        assertEquals(1, h.stats.wrappedCount)
        assertEquals(ReadingmeridianStage.Degraded, h.stage)
        assertEquals(ReadingmeridianMark.WRAPPED, h.lastMark)
    }

    @Test
    fun `negative hour wraps around and counts wrapped`() {
        val h = ReadingmeridianHost()
        h.dispatch(ReadingmeridianEvent.SetHour(-1))
        assertEquals(23, h.state.spec.hour)
        assertEquals("夜", h.state.band)
        assertEquals(1, h.stats.wrappedCount)
    }

    @Test
    fun `repeated identical hour is idempotent`() {
        val h = ReadingmeridianHost()
        h.dispatch(ReadingmeridianEvent.SetHour(8))
        val successBefore = h.stats.successCount
        h.dispatch(ReadingmeridianEvent.SetHour(8))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(successBefore, h.stats.successCount)
        assertEquals(ReadingmeridianMark.IDEMPOTENT, h.lastMark)
    }

    @Test
    fun `reset returns to empty with zero intensity and keeps stats`() {
        val h = ReadingmeridianHost()
        h.dispatch(ReadingmeridianEvent.SetHour(18))
        h.dispatch(ReadingmeridianEvent.Reset)
        assertEquals(ReadingmeridianStage.Empty, h.stage)
        assertEquals(0f, h.state.intensity, 1e-6f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `reset after wrapped allows a fresh ready state`() {
        val h = ReadingmeridianHost()
        h.dispatch(ReadingmeridianEvent.SetHour(30))
        h.dispatch(ReadingmeridianEvent.Reset)
        h.dispatch(ReadingmeridianEvent.SetHour(8))
        assertEquals(ReadingmeridianStage.Ready, h.stage)
    }

    @Test
    fun `snapshot carries counters and empty baseline all zero`() {
        val h = ReadingmeridianHost()
        h.dispatch(ReadingmeridianEvent.SetHour(30))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["wrappedCount"])
        val emptySnap = ReadingmeridianStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    // 主路径：两次不同小时各计一次成功，successCount=2。
    @Test
    fun `success count accumulates on accepted events`() {
        val h = ReadingmeridianHost()
        h.dispatch(ReadingmeridianEvent.SetHour(8))
        h.dispatch(ReadingmeridianEvent.SetHour(12))
        assertEquals(2, h.stats.successCount)
    }

    // 边界：晨段上界 10 仍归晨 0.8，夕段上界 20 仍归夕 0.7。
    @Test
    fun `segment upper boundaries stay in their band`() {
        val h = ReadingmeridianHost()
        h.dispatch(ReadingmeridianEvent.SetHour(10))
        assertEquals("晨", h.state.band)
        assertEquals(0.8f, h.state.intensity, 1e-6f)
        h.dispatch(ReadingmeridianEvent.SetHour(20))
        assertEquals("夕", h.state.band)
        assertEquals(0.7f, h.state.intensity, 1e-6f)
    }
}
