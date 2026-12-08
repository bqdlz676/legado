package io.legado.app.core.host.readingbelvedere

import io.legado.app.core.host.readingbelvedere.ReadingbelvedereEvent
import io.legado.app.core.host.readingbelvedere.ReadingbelvedereHost
import io.legado.app.core.host.readingbelvedere.ReadingbelvedereMark
import io.legado.app.core.host.readingbelvedere.ReadingbelvedereStage
import io.legado.app.core.host.readingbelvedere.ReadingbelvedereStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 阅读望楼状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ReadingbelvedereHostTest {

    @Test
    fun `fresh host starts empty with zero vista`() {
        val h = ReadingbelvedereHost()
        assertEquals(ReadingbelvedereStage.Empty, h.stage)
        assertEquals(0f, h.state.vista, 0.0001f)
        assertFalse(h.state.dizzy)
    }

    @Test
    fun `moderate height and ratio land ready with computed vista`() {
        val h = ReadingbelvedereHost()
        h.dispatch(ReadingbelvedereEvent.SetHeight(1000f))
        h.dispatch(ReadingbelvedereEvent.SetWindow(0.5f))
        assertEquals(ReadingbelvedereStage.Ready, h.stage)
        assertEquals(0.5f, h.state.vista, 0.0001f)
        assertFalse(h.state.dizzy)
        assertEquals(2, h.stats.successCount)
    }

    @Test
    fun `height above two thousand clamps to max`() {
        val h = ReadingbelvedereHost()
        h.dispatch(ReadingbelvedereEvent.SetHeight(2500f))
        assertEquals(2000f, h.state.spec.towerHeightDp, 0.0001f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `height below six hundred clamps to min`() {
        val h = ReadingbelvedereHost()
        h.dispatch(ReadingbelvedereEvent.SetHeight(100f))
        assertEquals(600f, h.state.spec.towerHeightDp, 0.0001f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `window above one clamps to max`() {
        val h = ReadingbelvedereHost()
        h.dispatch(ReadingbelvedereEvent.SetHeight(1000f))
        h.dispatch(ReadingbelvedereEvent.SetWindow(1.3f))
        assertEquals(1f, h.state.spec.windowRatio, 0.0001f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `window below zero clamps to min`() {
        val h = ReadingbelvedereHost()
        h.dispatch(ReadingbelvedereEvent.SetHeight(1000f))
        h.dispatch(ReadingbelvedereEvent.SetWindow(-0.2f))
        assertEquals(0f, h.state.spec.windowRatio, 0.0001f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `tall tower with wide window marks dizzy and degrades`() {
        val h = ReadingbelvedereHost()
        h.dispatch(ReadingbelvedereEvent.SetHeight(2000f))
        h.dispatch(ReadingbelvedereEvent.SetWindow(1f))
        assertEquals(1f, h.state.vista, 0.0001f)
        assertTrue(h.state.dizzy)
        assertEquals(1, h.stats.dizzyCount)
        assertEquals(ReadingbelvedereStage.Degraded, h.stage)
    }

    @Test
    fun `height exactly one six hundred does not mark dizzy`() {
        val h = ReadingbelvedereHost()
        h.dispatch(ReadingbelvedereEvent.SetHeight(1600f))
        h.dispatch(ReadingbelvedereEvent.SetWindow(1f))
        assertEquals(0.9f, h.state.vista, 0.0001f)
        assertFalse(h.state.dizzy)
        assertEquals(0, h.stats.dizzyCount)
        assertEquals(ReadingbelvedereStage.Ready, h.stage)
    }

    @Test
    fun `window ratio exactly zero eight does not mark dizzy`() {
        val h = ReadingbelvedereHost()
        h.dispatch(ReadingbelvedereEvent.SetHeight(2000f))
        h.dispatch(ReadingbelvedereEvent.SetWindow(0.8f))
        assertEquals(0.9f, h.state.vista, 0.0001f)
        assertFalse(h.state.dizzy)
        assertEquals(0, h.stats.dizzyCount)
        assertEquals(ReadingbelvedereStage.Ready, h.stage)
    }

    @Test
    fun `repeated height event is idempotent`() {
        val h = ReadingbelvedereHost()
        h.dispatch(ReadingbelvedereEvent.SetHeight(1000f))
        h.dispatch(ReadingbelvedereEvent.SetWindow(0.5f))
        h.dispatch(ReadingbelvedereEvent.SetHeight(1000f))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(ReadingbelvedereMark.IDEMPOTENT, h.lastMark)
    }

    @Test
    fun `repeated window event is idempotent`() {
        val h = ReadingbelvedereHost()
        h.dispatch(ReadingbelvedereEvent.SetHeight(1000f))
        h.dispatch(ReadingbelvedereEvent.SetWindow(0.5f))
        val before = h.stats.successCount
        h.dispatch(ReadingbelvedereEvent.SetWindow(0.5f))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(ReadingbelvedereMark.IDEMPOTENT, h.lastMark)
        // why：幂等早退仍计入 successCount（onSetWindow when 之后无条件 +1），第三次处置后 success=before+1。
        assertEquals(before + 1, h.stats.successCount)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ReadingbelvedereHost()
        h.dispatch(ReadingbelvedereEvent.SetHeight(1000f))
        h.dispatch(ReadingbelvedereEvent.SetWindow(0.5f))
        h.dispatch(ReadingbelvedereEvent.Reset)
        assertEquals(ReadingbelvedereStage.Empty, h.stage)
        assertEquals(0f, h.state.vista, 0.0001f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `snapshot carries counters and empty baseline all zero`() {
        val h = ReadingbelvedereHost()
        h.dispatch(ReadingbelvedereEvent.SetHeight(2500f))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        val emptySnap = ReadingbelvedereStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `set window before height is rejected`() {
        val h = ReadingbelvedereHost()
        h.dispatch(ReadingbelvedereEvent.SetWindow(0.5f))
        assertEquals(ReadingbelvedereStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ReadingbelvedereMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite height lands failed and rejected`() {
        val h = ReadingbelvedereHost()
        h.dispatch(ReadingbelvedereEvent.SetHeight(Float.NaN))
        assertEquals(ReadingbelvedereStage.Failed, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        h.dispatch(ReadingbelvedereEvent.SetWindow(0.5f))
        assertEquals(ReadingbelvedereStage.Failed, h.stage)
        assertEquals(2, h.stats.rejectedCount)
    }

    @Test
    fun `max height and window reach max vista`() {
        val h = ReadingbelvedereHost()
        h.dispatch(ReadingbelvedereEvent.SetHeight(2000f))
        h.dispatch(ReadingbelvedereEvent.SetWindow(1f))
        assertEquals(1f, h.state.vista, 0.0001f)
        assertTrue(h.state.dizzy)
    }

    @Test
    fun `event total accumulates across events`() {
        val h = ReadingbelvedereHost()
        h.dispatch(ReadingbelvedereEvent.SetHeight(1000f))
        h.dispatch(ReadingbelvedereEvent.SetWindow(0.5f))
        h.dispatch(ReadingbelvedereEvent.SetWindow(0.5f))
        assertEquals(3, h.stats.eventTotal)
    }

    @Test
    fun `minimal height and zero window compute low vista`() {
        val h = ReadingbelvedereHost()
        h.dispatch(ReadingbelvedereEvent.SetHeight(600f))
        h.dispatch(ReadingbelvedereEvent.SetWindow(0f))
        assertEquals(0.15f, h.state.vista, 0.0001f)
        assertFalse(h.state.dizzy)
        assertEquals(ReadingbelvedereStage.Ready, h.stage)
    }

    @Test
    fun `remaining dizzy on second setter does not increment dizzy count again`() {
        val h = ReadingbelvedereHost()
        h.dispatch(ReadingbelvedereEvent.SetHeight(2000f))
        h.dispatch(ReadingbelvedereEvent.SetWindow(0.9f))
        assertTrue(h.state.dizzy)
        assertEquals(1, h.stats.dizzyCount)
        // 再调楼高到 1900：仍满足高楼大窗，眩晕状态延续，不再二次累计。
        h.dispatch(ReadingbelvedereEvent.SetHeight(1900f))
        assertTrue(h.state.dizzy)
        assertEquals(1, h.stats.dizzyCount)
    }
}
