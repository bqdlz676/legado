package io.legado.app.core.host.readingorangery

import io.legado.app.core.host.readingorangery.ReadingorangeryEvent
import io.legado.app.core.host.readingorangery.ReadingorangeryHost
import io.legado.app.core.host.readingorangery.ReadingorangeryMark
import io.legado.app.core.host.readingorangery.ReadingorangeryStage
import io.legado.app.core.host.readingorangery.ReadingorangeryStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 橙园温室状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ReadingorangeryHostTest {

    @Test
    fun `fresh host starts empty with zero light and no damp`() {
        val h = ReadingorangeryHost()
        assertEquals(ReadingorangeryStage.Empty, h.stage)
        assertEquals(0f, h.state.winterLight, 1e-4f)
        assertFalse(h.state.damp)
    }

    @Test
    fun `set panes condition leaves host non empty`() {
        val h = ReadingorangeryHost()
        h.dispatch(ReadingorangeryEvent.SetPanes(20))
        assertTrue(h.stage != ReadingorangeryStage.Empty)
        assertEquals(20, h.state.spec.glassPaneCount)
    }

    @Test
    fun `full panes and dry air reach full light`() {
        val h = ReadingorangeryHost()
        h.dispatch(ReadingorangeryEvent.SetPanes(40))
        h.dispatch(ReadingorangeryEvent.SetHumidity(0f))
        assertEquals(1f, h.state.winterLight, 1e-4f)
        assertFalse(h.state.damp)
        assertEquals(ReadingorangeryStage.Ready, h.stage)
    }

    @Test
    fun `light blends pane and humidity parts`() {
        val h = ReadingorangeryHost()
        h.dispatch(ReadingorangeryEvent.SetPanes(20))
        h.dispatch(ReadingorangeryEvent.SetHumidity(0.5f))
        // 20/40×0.6 + (1−0.5)×0.4 = 0.3 + 0.2 = 0.5。
        assertEquals(0.5f, h.state.winterLight, 1e-4f)
    }

    @Test
    fun `panes below four clamp to four`() {
        val h = ReadingorangeryHost()
        h.dispatch(ReadingorangeryEvent.SetPanes(0))
        assertEquals(4, h.state.spec.glassPaneCount)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ReadingorangeryMark.CLAMPED, h.lastMark)
        assertEquals(ReadingorangeryStage.Degraded, h.stage)
    }

    @Test
    fun `panes above forty clamp to forty`() {
        val h = ReadingorangeryHost()
        h.dispatch(ReadingorangeryEvent.SetPanes(60))
        assertEquals(40, h.state.spec.glassPaneCount)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `humidity below zero clamps to zero`() {
        val h = ReadingorangeryHost()
        h.dispatch(ReadingorangeryEvent.SetPanes(20))
        h.dispatch(ReadingorangeryEvent.SetHumidity(-0.2f))
        assertEquals(0f, h.state.spec.humidityRatio, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ReadingorangeryMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `humidity above one clamps to one`() {
        val h = ReadingorangeryHost()
        h.dispatch(ReadingorangeryEvent.SetPanes(20))
        h.dispatch(ReadingorangeryEvent.SetHumidity(1.3f))
        assertEquals(1f, h.state.spec.humidityRatio, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `humidity above eighty percent is flagged damp`() {
        val h = ReadingorangeryHost()
        h.dispatch(ReadingorangeryEvent.SetPanes(20))
        h.dispatch(ReadingorangeryEvent.SetHumidity(0.85f))
        assertTrue(h.state.damp)
        assertEquals(1, h.stats.dampCount)
        assertEquals(ReadingorangeryMark.DAMP, h.lastMark)
        assertEquals(ReadingorangeryStage.Degraded, h.stage)
    }

    @Test
    fun `humidity exactly eighty percent does not damp`() {
        val h = ReadingorangeryHost()
        h.dispatch(ReadingorangeryEvent.SetPanes(20))
        h.dispatch(ReadingorangeryEvent.SetHumidity(0.8f))
        assertFalse(h.state.damp)
        assertEquals(0, h.stats.dampCount)
    }

    @Test
    fun `repeating same panes and humidity is idempotent`() {
        val h = ReadingorangeryHost()
        h.dispatch(ReadingorangeryEvent.SetPanes(20))
        h.dispatch(ReadingorangeryEvent.SetHumidity(0.5f))
        h.dispatch(ReadingorangeryEvent.SetPanes(20))
        h.dispatch(ReadingorangeryEvent.SetHumidity(0.5f))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(ReadingorangeryMark.IDEMPOTENT, h.lastMark)
    }

    @Test
    fun `humidity before panes is rejected and stays empty`() {
        val h = ReadingorangeryHost()
        h.dispatch(ReadingorangeryEvent.SetHumidity(0.5f))
        assertEquals(ReadingorangeryStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ReadingorangeryMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite humidity enters failed and later events are rejected`() {
        val h = ReadingorangeryHost()
        h.dispatch(ReadingorangeryEvent.SetPanes(20))
        h.dispatch(ReadingorangeryEvent.SetHumidity(Float.NaN))
        assertEquals(ReadingorangeryStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(ReadingorangeryEvent.SetPanes(20))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ReadingorangeryMark.REJECTED, h.lastMark)
    }

    @Test
    fun `infinite humidity enters failed`() {
        val h = ReadingorangeryHost()
        h.dispatch(ReadingorangeryEvent.SetPanes(20))
        h.dispatch(ReadingorangeryEvent.SetHumidity(Float.POSITIVE_INFINITY))
        assertEquals(ReadingorangeryStage.Failed, h.stage)
        assertTrue(h.reason != null)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ReadingorangeryHost()
        h.dispatch(ReadingorangeryEvent.SetPanes(20))
        h.dispatch(ReadingorangeryEvent.SetHumidity(0.5f))
        h.dispatch(ReadingorangeryEvent.Reset)
        assertEquals(ReadingorangeryStage.Empty, h.stage)
        assertEquals(0f, h.state.winterLight, 1e-4f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `degraded persists after later compliant input`() {
        val h = ReadingorangeryHost()
        h.dispatch(ReadingorangeryEvent.SetPanes(60))
        h.dispatch(ReadingorangeryEvent.SetPanes(20))
        assertEquals(ReadingorangeryStage.Degraded, h.stage)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = ReadingorangeryHost()
        h.dispatch(ReadingorangeryEvent.SetPanes(20))
        h.dispatch(ReadingorangeryEvent.SetHumidity(0.85f))
        h.dispatch(ReadingorangeryEvent.SetHumidity(0.85f))
        val snap = h.stats.snapshot()
        assertEquals(3, snap["eventTotal"])
        assertEquals(1, snap["dampCount"])
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = ReadingorangeryStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    // 主路径：设格数 + 设湿度两条合规事件各计一次成功，successCount=2。
    @Test
    fun `success count accumulates on accepted events`() {
        val h = ReadingorangeryHost()
        h.dispatch(ReadingorangeryEvent.SetPanes(20))
        h.dispatch(ReadingorangeryEvent.SetHumidity(0.5f))
        assertEquals(2, h.stats.successCount)
    }

    // 边界：只设格数下限 4、湿度未设取 0，阅读光 = 4/40×0.6 + (1−0)×0.4 = 0.46，不返潮。
    @Test
    fun `panes only blends zero humidity part`() {
        val h = ReadingorangeryHost()
        h.dispatch(ReadingorangeryEvent.SetPanes(4))
        assertEquals(0.46f, h.state.winterLight, 1e-4f)
        assertFalse(h.state.damp)
    }
}
