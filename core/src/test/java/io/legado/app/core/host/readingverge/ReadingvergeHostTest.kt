package io.legado.app.core.host.readingverge

import io.legado.app.core.host.readingverge.ReadingvergeEvent
import io.legado.app.core.host.readingverge.ReadingvergeHost
import io.legado.app.core.host.readingverge.ReadingvergeMark
import io.legado.app.core.host.readingverge.ReadingvergeStage
import io.legado.app.core.host.readingverge.ReadingvergeStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 边缘标记状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ReadingvergeHostTest {

    @Test
    fun `fresh host is empty with zero density`() {
        val h = ReadingvergeHost()
        assertEquals(ReadingvergeStage.Empty, h.stage)
        assertEquals(0f, h.state.tickDensity, 1e-6f)
        assertFalse(h.state.overflow)
    }

    @Test
    fun `data ready with positive count lands ready`() {
        val h = ReadingvergeHost()
        h.dispatch(ReadingvergeEvent.DataReady(10))
        assertEquals(ReadingvergeStage.Ready, h.stage)
        assertEquals(10, h.state.spec.noteCount)
    }

    @Test
    fun `density equals count times eight over height`() {
        val h = ReadingvergeHost()
        h.dispatch(ReadingvergeEvent.DataReady(10))
        h.dispatch(ReadingvergeEvent.SetPageHeight(800f))
        assertEquals(0.1f, h.state.tickDensity, 1e-6f)
    }

    @Test
    fun `density caps at one`() {
        val h = ReadingvergeHost()
        h.dispatch(ReadingvergeEvent.DataReady(100))
        h.dispatch(ReadingvergeEvent.SetPageHeight(600f))
        assertEquals(1f, h.state.tickDensity, 1e-6f)
    }

    @Test
    fun `ticks above height flag overflow`() {
        val h = ReadingvergeHost()
        h.dispatch(ReadingvergeEvent.DataReady(100))
        h.dispatch(ReadingvergeEvent.SetPageHeight(600f))
        assertTrue(h.state.overflow)
        // 批注 100×8=800，未设页高时按默认 600 已溢出计一次；页高落定 600 再判再计一次。
        assertEquals(2, h.stats.overflowCount)
        assertEquals(ReadingvergeMark.OVERFLOW, h.lastMark)
        assertEquals(ReadingvergeStage.Degraded, h.stage)
    }

    @Test
    fun `exact fit does not overflow`() {
        val h = ReadingvergeHost()
        h.dispatch(ReadingvergeEvent.DataReady(75))
        h.dispatch(ReadingvergeEvent.SetPageHeight(600f))
        assertFalse(h.state.overflow)
    }

    @Test
    fun `height below lower bound clamps to three twenty`() {
        val h = ReadingvergeHost()
        h.dispatch(ReadingvergeEvent.DataReady(10))
        h.dispatch(ReadingvergeEvent.SetPageHeight(200f))
        assertEquals(320f, h.state.spec.pageHeightDp, 1e-6f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ReadingvergeMark.CLAMPED, h.lastMark)
        assertEquals(ReadingvergeStage.Degraded, h.stage)
    }

    @Test
    fun `height above upper bound clamps to twelve hundred`() {
        val h = ReadingvergeHost()
        h.dispatch(ReadingvergeEvent.DataReady(10))
        h.dispatch(ReadingvergeEvent.SetPageHeight(1500f))
        assertEquals(1200f, h.state.spec.pageHeightDp, 1e-6f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `data ready with non positive count is rejected`() {
        val h = ReadingvergeHost()
        h.dispatch(ReadingvergeEvent.DataReady(0))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ReadingvergeMark.REJECTED, h.lastMark)
        assertEquals(ReadingvergeStage.Empty, h.stage)
    }

    @Test
    fun `repeat same count counts idempotent`() {
        val h = ReadingvergeHost()
        h.dispatch(ReadingvergeEvent.DataReady(10))
        h.dispatch(ReadingvergeEvent.DataReady(10))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(ReadingvergeMark.IDEMPOTENT, h.lastMark)
    }

    @Test
    fun `repeat same height counts idempotent`() {
        val h = ReadingvergeHost()
        h.dispatch(ReadingvergeEvent.DataReady(10))
        h.dispatch(ReadingvergeEvent.SetPageHeight(800f))
        h.dispatch(ReadingvergeEvent.SetPageHeight(800f))
        assertEquals(1, h.stats.idempotentCount)
    }

    @Test
    fun `non finite height is rejected`() {
        val h = ReadingvergeHost()
        h.dispatch(ReadingvergeEvent.SetPageHeight(Float.POSITIVE_INFINITY))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ReadingvergeMark.REJECTED, h.lastMark)
    }

    @Test
    fun `reset clears state but keeps accumulated stats`() {
        val h = ReadingvergeHost()
        h.dispatch(ReadingvergeEvent.DataReady(12))
        h.dispatch(ReadingvergeEvent.Reset)
        assertEquals(ReadingvergeStage.Empty, h.stage)
        assertEquals(0, h.state.spec.noteCount)
        assertTrue(h.stats.eventTotal > 0)
        assertEquals(1, h.stats.successCount)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = ReadingvergeHost()
        h.dispatch(ReadingvergeEvent.DataReady(10))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["successCount"])
        val emptySnap = ReadingvergeStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    // 主路径：批注就绪 + 设页高两条合规事件各计一次成功，successCount=2。
    @Test
    fun `success count accumulates on accepted pair`() {
        val h = ReadingvergeHost()
        h.dispatch(ReadingvergeEvent.DataReady(10))
        h.dispatch(ReadingvergeEvent.SetPageHeight(800f))
        assertEquals(2, h.stats.successCount)
    }

    // 边界：只设批注数 30、页高未设取默认 600，密度 = 30×8/600 = 0.4；占用 240 未超 600，不溢出。
    @Test
    fun `count only blends default height`() {
        val h = ReadingvergeHost()
        h.dispatch(ReadingvergeEvent.DataReady(30))
        assertEquals(0.4f, h.state.tickDensity, 1e-6f)
        assertFalse(h.state.overflow)
    }
}
