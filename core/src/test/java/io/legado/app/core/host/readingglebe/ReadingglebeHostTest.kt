package io.legado.app.core.host.readingglebe

import io.legado.app.core.host.readingglebe.GlebeMark
import io.legado.app.core.host.readingglebe.GlebeStage
import io.legado.app.core.host.readingglebe.ReadingglebeEvent
import io.legado.app.core.host.readingglebe.ReadingglebeHost
import io.legado.app.core.host.readingglebe.ReadingglebeStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 阅读园地状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ReadingglebeHostTest {

    @Test
    fun `fresh host starts empty with zero ambience and no barren`() {
        val h = ReadingglebeHost()
        assertEquals(GlebeStage.Empty, h.stage)
        assertEquals(0f, h.state.ambience, 1e-4f)
        assertFalse(h.state.barren)
        assertEquals(1, h.state.spec.plotCount)
        assertEquals(0f, h.state.spec.sunHours, 1e-4f)
    }

    @Test
    fun `set plots seeds condition and lands ready`() {
        val h = ReadingglebeHost()
        h.dispatch(ReadingglebeEvent.SetPlots(16))
        assertEquals(GlebeStage.Ready, h.stage)
        assertEquals(16, h.state.spec.plotCount)
        assertEquals(0.4f, h.state.ambience, 1e-4f)
    }

    @Test
    fun `plots out of range clamps to bounds`() {
        val h = ReadingglebeHost()
        h.dispatch(ReadingglebeEvent.SetPlots(0))
        assertEquals(1, h.state.spec.plotCount)
        h.dispatch(ReadingglebeEvent.SetPlots(20))
        assertEquals(16, h.state.spec.plotCount)
        assertEquals(2, h.stats.clampedCount)
        assertEquals(GlebeMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `sun hours out of range clamps to bounds`() {
        val h = ReadingglebeHost()
        h.dispatch(ReadingglebeEvent.SetPlots(8))
        h.dispatch(ReadingglebeEvent.SetSun(-1f))
        assertEquals(0f, h.state.spec.sunHours, 1e-4f)
        h.dispatch(ReadingglebeEvent.SetSun(15f))
        assertEquals(12f, h.state.spec.sunHours, 1e-4f)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `sparse plots with no sun flags barren and counts it`() {
        val h = ReadingglebeHost()
        h.dispatch(ReadingglebeEvent.SetPlots(1))
        h.dispatch(ReadingglebeEvent.SetSun(0f))
        assertEquals(0.025f, h.state.ambience, 1e-4f)
        assertTrue(h.state.barren)
        assertEquals(1, h.stats.barrenCount)
        assertEquals(GlebeMark.BARREN, h.lastMark)
        assertEquals(GlebeStage.Degraded, h.stage)
    }

    @Test
    fun `set sun before plots set is rejected and stays empty`() {
        val h = ReadingglebeHost()
        h.dispatch(ReadingglebeEvent.SetSun(6f))
        assertEquals(GlebeStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(GlebeMark.REJECTED, h.lastMark)
        assertEquals(0f, h.state.spec.sunHours, 1e-4f)
    }

    @Test
    fun `repeating same plots and sun is idempotent and keeps state`() {
        val h = ReadingglebeHost()
        h.dispatch(ReadingglebeEvent.SetPlots(8))
        h.dispatch(ReadingglebeEvent.SetSun(6f))
        h.dispatch(ReadingglebeEvent.SetPlots(8))
        h.dispatch(ReadingglebeEvent.SetSun(6f))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(GlebeMark.IDEMPOTENT, h.lastMark)
        assertEquals(6f, h.state.spec.sunHours, 1e-4f)
    }

    @Test
    fun `resubmitting a clamped plot count still counts clamped not idempotent`() {
        val h = ReadingglebeHost()
        h.dispatch(ReadingglebeEvent.SetPlots(0))
        h.dispatch(ReadingglebeEvent.SetPlots(0))
        assertEquals(2, h.stats.clampedCount)
        assertEquals(0, h.stats.idempotentCount)
    }

    @Test
    fun `ambience at exactly twenty five percent does not barren`() {
        val h = ReadingglebeHost()
        h.dispatch(ReadingglebeEvent.SetPlots(1))
        h.dispatch(ReadingglebeEvent.SetSun(4.5f))
        assertEquals(0.25f, h.state.ambience, 1e-4f)
        assertFalse(h.state.barren)
        assertEquals(0, h.stats.barrenCount)
    }

    @Test
    fun `ambience blends plot and sun terms`() {
        val h = ReadingglebeHost()
        h.dispatch(ReadingglebeEvent.SetPlots(8))
        h.dispatch(ReadingglebeEvent.SetSun(6f))
        assertEquals(0.5f, h.state.ambience, 1e-4f)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ReadingglebeHost()
        h.dispatch(ReadingglebeEvent.SetPlots(1))
        h.dispatch(ReadingglebeEvent.SetSun(0f))
        h.dispatch(ReadingglebeEvent.Reset)
        assertEquals(GlebeStage.Empty, h.stage)
        assertFalse(h.state.barren)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `non finite sun enters failed and later events are rejected`() {
        val h = ReadingglebeHost()
        h.dispatch(ReadingglebeEvent.SetPlots(8))
        h.dispatch(ReadingglebeEvent.SetSun(Float.NaN))
        assertEquals(GlebeStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(ReadingglebeEvent.SetPlots(4))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(GlebeMark.REJECTED, h.lastMark)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = ReadingglebeHost()
        h.dispatch(ReadingglebeEvent.SetPlots(0))
        h.dispatch(ReadingglebeEvent.SetPlots(0))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(2, snap["clampedCount"])
        val emptySnap = ReadingglebeStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    // 主路径：设地块 + 设日照两条合规事件各计一次成功，successCount=2。
    @Test
    fun `success count accumulates on accepted events`() {
        val h = ReadingglebeHost()
        h.dispatch(ReadingglebeEvent.SetPlots(8))
        h.dispatch(ReadingglebeEvent.SetSun(6f))
        assertEquals(2, h.stats.successCount)
    }

    // 边界：只设地块 16、日照未设取 0，氛围 = 16/16×0.4 + 0/12×0.6 = 0.4，不贫瘠。
    @Test
    fun `plots only blends zero sun part`() {
        val h = ReadingglebeHost()
        h.dispatch(ReadingglebeEvent.SetPlots(16))
        assertEquals(0.4f, h.state.ambience, 1e-4f)
        assertFalse(h.state.barren)
    }
}
