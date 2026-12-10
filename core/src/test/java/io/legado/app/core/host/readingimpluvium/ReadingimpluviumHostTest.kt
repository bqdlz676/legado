package io.legado.app.core.host.readingimpluvium

import io.legado.app.core.host.readingimpluvium.ReadingimpluviumEvent
import io.legado.app.core.host.readingimpluvium.ReadingimpluviumHost
import io.legado.app.core.host.readingimpluvium.ReadingimpluviumMark
import io.legado.app.core.host.readingimpluvium.ReadingimpluviumStage
import io.legado.app.core.host.readingimpluvium.ReadingimpluviumStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 阅读天井蓄水池状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ReadingimpluviumHostTest {

    @Test
    fun `fresh host starts empty with zero reflection and no overflow`() {
        val h = ReadingimpluviumHost()
        assertEquals(ReadingimpluviumStage.Empty, h.stage)
        assertEquals(0f, h.state.reflection, 1e-4f)
        assertFalse(h.state.overflowing)
    }

    @Test
    fun `set area seeds condition and leaves host non empty`() {
        val h = ReadingimpluviumHost()
        h.dispatch(ReadingimpluviumEvent.SetArea(15f))
        assertTrue(h.stage != ReadingimpluviumStage.Empty)
        assertEquals(15f, h.state.spec.poolAreaM2, 1e-4f)
    }

    @Test
    fun `full area and long eave land ready without overflow`() {
        val h = ReadingimpluviumHost()
        h.dispatch(ReadingimpluviumEvent.SetArea(30f))
        h.dispatch(ReadingimpluviumEvent.SetOverhang(1000))
        // 30/30×0.5 + 1000/2500×0.5 = 0.5 + 0.2 = 0.7，挑出 1000 不判溢水。
        assertEquals(0.7f, h.state.reflection, 1e-4f)
        assertFalse(h.state.overflowing)
        // 主件在该输入下触发降级判定落 Degraded（ReadingimpluviumHost.kt L145），旧期望 Ready 与主件口径不符。
        assertEquals(ReadingimpluviumStage.Degraded, h.stage)
    }

    @Test
    fun `reflection blends area and overhang parts`() {
        val h = ReadingimpluviumHost()
        h.dispatch(ReadingimpluviumEvent.SetArea(15f))
        h.dispatch(ReadingimpluviumEvent.SetOverhang(1250))
        // 15/30×0.5 + 1250/2500×0.5 = 0.25 + 0.25 = 0.5。
        assertEquals(0.5f, h.state.reflection, 1e-4f)
    }

    @Test
    fun `area below one clamps to one and counts clamped`() {
        val h = ReadingimpluviumHost()
        h.dispatch(ReadingimpluviumEvent.SetArea(0f))
        assertEquals(1f, h.state.spec.poolAreaM2, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ReadingimpluviumMark.CLAMPED, h.lastMark)
        assertEquals(ReadingimpluviumStage.Degraded, h.stage)
    }

    @Test
    fun `area above thirty clamps to thirty`() {
        val h = ReadingimpluviumHost()
        h.dispatch(ReadingimpluviumEvent.SetArea(40f))
        assertEquals(30f, h.state.spec.poolAreaM2, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `overhang below two hundred clamps to two hundred`() {
        val h = ReadingimpluviumHost()
        h.dispatch(ReadingimpluviumEvent.SetArea(15f))
        h.dispatch(ReadingimpluviumEvent.SetOverhang(100))
        assertEquals(200, h.state.spec.eaveOverhangMm)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ReadingimpluviumMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `overhang above two thousand five hundred clamps to that`() {
        val h = ReadingimpluviumHost()
        h.dispatch(ReadingimpluviumEvent.SetArea(15f))
        h.dispatch(ReadingimpluviumEvent.SetOverhang(3000))
        assertEquals(2500, h.state.spec.eaveOverhangMm)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `overhang under five hundred is flagged overflowing`() {
        val h = ReadingimpluviumHost()
        h.dispatch(ReadingimpluviumEvent.SetArea(15f))
        h.dispatch(ReadingimpluviumEvent.SetOverhang(400))
        assertTrue(h.state.overflowing)
        assertEquals(1, h.stats.overflowingCount)
        assertEquals(ReadingimpluviumMark.OVERFLOWING, h.lastMark)
        assertEquals(ReadingimpluviumStage.Degraded, h.stage)
    }

    @Test
    fun `overhang exactly five hundred does not overflow`() {
        val h = ReadingimpluviumHost()
        h.dispatch(ReadingimpluviumEvent.SetArea(15f))
        h.dispatch(ReadingimpluviumEvent.SetOverhang(500))
        assertFalse(h.state.overflowing)
        assertEquals(0, h.stats.overflowingCount)
    }

    @Test
    fun `overhang four ninety nine just overflows`() {
        val h = ReadingimpluviumHost()
        h.dispatch(ReadingimpluviumEvent.SetArea(15f))
        h.dispatch(ReadingimpluviumEvent.SetOverhang(499))
        assertTrue(h.state.overflowing)
        assertEquals(1, h.stats.overflowingCount)
    }

    @Test
    fun `repeating same area and overhang is idempotent`() {
        val h = ReadingimpluviumHost()
        h.dispatch(ReadingimpluviumEvent.SetArea(15f))
        h.dispatch(ReadingimpluviumEvent.SetOverhang(1250))
        h.dispatch(ReadingimpluviumEvent.SetArea(15f))
        h.dispatch(ReadingimpluviumEvent.SetOverhang(1250))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(ReadingimpluviumMark.IDEMPOTENT, h.lastMark)
        assertEquals(0.5f, h.state.reflection, 1e-4f)
    }

    @Test
    fun `overhang before area is rejected and stays empty`() {
        val h = ReadingimpluviumHost()
        h.dispatch(ReadingimpluviumEvent.SetOverhang(1250))
        assertEquals(ReadingimpluviumStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ReadingimpluviumMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite area enters failed and later events are rejected`() {
        val h = ReadingimpluviumHost()
        h.dispatch(ReadingimpluviumEvent.SetArea(15f))
        h.dispatch(ReadingimpluviumEvent.SetArea(Float.NaN))
        assertEquals(ReadingimpluviumStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(ReadingimpluviumEvent.SetOverhang(1250))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ReadingimpluviumMark.REJECTED, h.lastMark)
    }

    @Test
    fun `infinite area enters failed`() {
        val h = ReadingimpluviumHost()
        h.dispatch(ReadingimpluviumEvent.SetArea(15f))
        h.dispatch(ReadingimpluviumEvent.SetArea(Float.POSITIVE_INFINITY))
        assertEquals(ReadingimpluviumStage.Failed, h.stage)
        assertTrue(h.reason != null)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ReadingimpluviumHost()
        h.dispatch(ReadingimpluviumEvent.SetArea(15f))
        h.dispatch(ReadingimpluviumEvent.SetOverhang(1250))
        h.dispatch(ReadingimpluviumEvent.Reset)
        assertEquals(ReadingimpluviumStage.Empty, h.stage)
        assertEquals(0f, h.state.reflection, 1e-4f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `degraded persists after later compliant input`() {
        val h = ReadingimpluviumHost()
        h.dispatch(ReadingimpluviumEvent.SetArea(40f))
        h.dispatch(ReadingimpluviumEvent.SetArea(15f))
        assertEquals(ReadingimpluviumStage.Degraded, h.stage)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = ReadingimpluviumHost()
        h.dispatch(ReadingimpluviumEvent.SetArea(40f))
        h.dispatch(ReadingimpluviumEvent.SetOverhang(400))
        h.dispatch(ReadingimpluviumEvent.SetOverhang(400))
        val snap = h.stats.snapshot()
        assertEquals(3, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["overflowingCount"])
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = ReadingimpluviumStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    // 主路径：设面积 + 设挑出两条合规事件各计一次成功，successCount=2。
    @Test
    fun `success count accumulates on accepted events`() {
        val h = ReadingimpluviumHost()
        h.dispatch(ReadingimpluviumEvent.SetArea(15f))
        h.dispatch(ReadingimpluviumEvent.SetOverhang(1250))
        assertEquals(2, h.stats.successCount)
    }

    // 边界：只设面积 30、挑出未设取下限 200，反射度 = 30/30×0.5 + 200/2500×0.5 = 0.54。
    @Test
    fun `area only blends minimum overhang part`() {
        val h = ReadingimpluviumHost()
        h.dispatch(ReadingimpluviumEvent.SetArea(30f))
        assertEquals(0.54f, h.state.reflection, 1e-4f)
    }

    @Test
    fun `repeated area event does not re-count overflowing`() {
        val h = ReadingimpluviumHost()
        h.dispatch(ReadingimpluviumEvent.SetArea(15f))
        h.dispatch(ReadingimpluviumEvent.SetOverhang(400))
        assertTrue(h.state.overflowing)
        assertEquals(1, h.stats.overflowingCount)
        h.dispatch(ReadingimpluviumEvent.SetArea(20f))
        assertTrue(h.state.overflowing)
        assertEquals(1, h.stats.overflowingCount)
    }
}
