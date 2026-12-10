package io.legado.app.core.host.readinghourglass

import io.legado.app.core.host.readinghourglass.ReadinghourglassEvent
import io.legado.app.core.host.readinghourglass.ReadinghourglassHost
import io.legado.app.core.host.readinghourglass.ReadinghourglassMark
import io.legado.app.core.host.readinghourglass.ReadinghourglassStage
import io.legado.app.core.host.readinghourglass.ReadinghourglassStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 阅读沙漏状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ReadinghourglassHostTest {

    @Test
    fun `fresh host is empty with zero ratios`() {
        val h = ReadinghourglassHost()
        assertEquals(ReadinghourglassStage.Empty, h.stage)
        assertEquals(0, h.state.spec.totalMin)
        assertEquals(0f, h.state.topRatio, 1e-6f)
        assertEquals(0f, h.state.bottomRatio, 1e-6f)
    }

    @Test
    fun `set positive total lands ready with full top sand`() {
        val h = ReadinghourglassHost()
        h.dispatch(ReadinghourglassEvent.SetTotal(60))
        assertEquals(ReadinghourglassStage.Ready, h.stage)
        assertEquals(60, h.state.spec.totalMin)
        assertEquals(1f, h.state.topRatio, 1e-6f)
        assertEquals(0f, h.state.bottomRatio, 1e-6f)
    }

    @Test
    fun `drain moves sand from top to bottom`() {
        val h = ReadinghourglassHost()
        h.dispatch(ReadinghourglassEvent.SetTotal(100))
        h.dispatch(ReadinghourglassEvent.Drain(25))
        assertEquals(75, h.state.spec.totalMin - h.state.spec.elapsedMin)
        assertEquals(0.75f, h.state.topRatio, 1e-6f)
        assertEquals(0.25f, h.state.bottomRatio, 1e-6f)
    }

    @Test
    fun `drain before total is set is rejected`() {
        val h = ReadinghourglassHost()
        h.dispatch(ReadinghourglassEvent.Drain(10))
        assertEquals(ReadinghourglassStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ReadinghourglassMark.REJECTED, h.lastMark)
    }

    @Test
    fun `drain with non positive minute is rejected`() {
        val h = ReadinghourglassHost()
        h.dispatch(ReadinghourglassEvent.SetTotal(30))
        h.dispatch(ReadinghourglassEvent.Drain(0))
        h.dispatch(ReadinghourglassEvent.Drain(-5))
        assertEquals(2, h.stats.rejectedCount)
        assertEquals(0, h.state.spec.elapsedMin)
    }

    @Test
    fun `drain overflow clamps elapsed to total and counts clamped`() {
        val h = ReadinghourglassHost()
        h.dispatch(ReadinghourglassEvent.SetTotal(40))
        h.dispatch(ReadinghourglassEvent.Drain(90))
        assertEquals(40, h.state.spec.elapsedMin)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ReadinghourglassMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `top below fifteen percent flags nearly out and degrades`() {
        val h = ReadinghourglassHost()
        h.dispatch(ReadinghourglassEvent.SetTotal(100))
        h.dispatch(ReadinghourglassEvent.Drain(90))
        assertTrue(h.state.topRatio < 0.15f)
        assertEquals(1, h.stats.nearlyOutCount)
        assertEquals(ReadinghourglassStage.Degraded, h.stage)
    }

    @Test
    fun `two ratios always sum to one`() {
        val h = ReadinghourglassHost()
        h.dispatch(ReadinghourglassEvent.SetTotal(120))
        h.dispatch(ReadinghourglassEvent.Drain(37))
        assertEquals(1f, h.state.topRatio + h.state.bottomRatio, 1e-6f)
    }

    @Test
    fun `shrinking total clamps elapsed down and counts clamped`() {
        val h = ReadinghourglassHost()
        h.dispatch(ReadinghourglassEvent.SetTotal(100))
        h.dispatch(ReadinghourglassEvent.Drain(80))
        h.dispatch(ReadinghourglassEvent.SetTotal(50))
        assertEquals(50, h.state.spec.elapsedMin)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `set non positive total is rejected and keeps prior state`() {
        val h = ReadinghourglassHost()
        h.dispatch(ReadinghourglassEvent.SetTotal(60))
        h.dispatch(ReadinghourglassEvent.SetTotal(0))
        h.dispatch(ReadinghourglassEvent.SetTotal(-3))
        assertEquals(2, h.stats.rejectedCount)
        assertEquals(60, h.state.spec.totalMin)
    }

    @Test
    fun `reset clears totals but keeps accumulated stats`() {
        val h = ReadinghourglassHost()
        h.dispatch(ReadinghourglassEvent.SetTotal(60))
        h.dispatch(ReadinghourglassEvent.Drain(10))
        h.dispatch(ReadinghourglassEvent.Reset)
        assertEquals(ReadinghourglassStage.Empty, h.stage)
        assertEquals(0, h.state.spec.totalMin)
        assertTrue(h.stats.eventTotal > 0)
        assertEquals(2, h.stats.successCount)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = ReadinghourglassHost()
        h.dispatch(ReadinghourglassEvent.SetTotal(50))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["successCount"])
        val emptySnap = ReadinghourglassStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    // 主路径：设总时长 + 漏下分钟两条合规事件各计一次成功，successCount=2。
    @Test
    fun `success count accumulates on accepted events`() {
        val h = ReadinghourglassHost()
        h.dispatch(ReadinghourglassEvent.SetTotal(60))
        h.dispatch(ReadinghourglassEvent.Drain(10))
        assertEquals(2, h.stats.successCount)
    }

    // 事件总数随每条事件累加。
    @Test
    fun `event total accumulates across events`() {
        val h = ReadinghourglassHost()
        h.dispatch(ReadinghourglassEvent.SetTotal(60))
        h.dispatch(ReadinghourglassEvent.Drain(10))
        h.dispatch(ReadinghourglassEvent.Reset)
        assertEquals(3, h.stats.eventTotal)
    }
}
