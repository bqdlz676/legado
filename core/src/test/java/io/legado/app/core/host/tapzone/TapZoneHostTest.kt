package io.legado.app.core.host.tapzone

import io.legado.app.core.host.tapzone.TapConfig
import io.legado.app.core.host.tapzone.TapMark
import io.legado.app.core.host.tapzone.TapStage
import io.legado.app.core.host.tapzone.TapZoneEvent
import io.legado.app.core.host.tapzone.TapZoneHost
import io.legado.app.core.host.tapzone.Zone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 触控分区状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class TapZoneHostTest {

    private fun host() = TapZoneHost()

    private fun tap(h: TapZoneHost, x: Float, y: Float, atMs: Long) {
        h.dispatch(TapZoneEvent.Tap(x, y, 400f, 800f, atMs))
    }

    @Test
    fun `initial state is empty with no pending and no zone`() {
        val h = host()
        assertEquals(TapStage.Empty, h.stage)
        assertNull(h.state.lastZone)
        assertNull(h.state.pendingMs)
        assertFalse(h.pending)
        assertEquals(TapConfig.Default, h.state.config)
    }

    @Test
    fun `valid config keeps config after size known`() {
        val h = host()
        h.dispatch(TapZoneEvent.SetConfig(TapConfig(0.25f, 0.25f, 0.2f, 0.2f)))
        tap(h, 200f, 400f, 0L)
        assertEquals(TapStage.Ready, h.stage)
        assertEquals(0.25f, h.state.config.leftRatio, 0f)
        assertEquals(TapMark.CENTER_TAP, h.lastMark)
    }

    @Test
    fun `invalid config falls back to default and counts invalid`() {
        val h = host()
        h.dispatch(TapZoneEvent.SetConfig(TapConfig(0.6f, 0.5f, 0.2f, 0.2f)))
        assertEquals(TapConfig.Default, h.state.config)
        assertEquals(1, h.stats.invalidCount)
        assertEquals(TapMark.INVALID, h.lastMark)
        assertEquals(TapStage.Degraded, h.stage)
    }

    @Test
    fun `ratio out of open range is invalid`() {
        val h = host()
        h.dispatch(TapZoneEvent.SetConfig(TapConfig(0f, 0.3f, 0.25f, 0.25f)))
        assertEquals(1, h.stats.invalidCount)
        h.dispatch(TapZoneEvent.SetConfig(TapConfig(0.3f, 1f, 0.25f, 0.25f)))
        assertEquals(2, h.stats.invalidCount)
        assertEquals(TapConfig.Default, h.state.config)
    }

    @Test
    fun `left top tap resolves left top zone`() {
        val h = host()
        tap(h, 40f, 80f, 0L)
        assertEquals(Zone.LEFT_TOP, h.state.lastZone)
        assertTrue(h.pending)
        assertEquals(TapMark.PENDING, h.lastMark)
    }

    @Test
    fun `right bottom tap resolves right bottom zone`() {
        val h = host()
        tap(h, 360f, 700f, 0L)
        assertEquals(Zone.RIGHT_BOTTOM, h.state.lastZone)
    }

    @Test
    fun `vertical boundary line goes center and counts border`() {
        val h = host()
        tap(h, 120f, 400f, 0L)
        assertEquals(Zone.CENTER, h.state.lastZone)
        assertEquals(1, h.stats.borderCount)
        assertEquals(TapMark.BORDER, h.lastMark)
    }

    @Test
    fun `horizontal boundary line goes center and counts border`() {
        val h = host()
        tap(h, 200f, 200f, 0L)
        assertEquals(Zone.CENTER, h.state.lastZone)
        assertEquals(1, h.stats.borderCount)
    }

    @Test
    fun `center tap clears pending and does not double`() {
        val h = host()
        tap(h, 40f, 80f, 0L)
        assertTrue(h.pending)
        tap(h, 200f, 400f, 50L)
        assertFalse(h.pending)
        assertEquals(Zone.CENTER, h.state.lastZone)
        assertEquals(1, h.stats.centerTapCount)
        assertEquals(0, h.stats.doubledCount)
    }

    @Test
    fun `same zone within window doubles and consumes pending`() {
        val h = host()
        tap(h, 40f, 80f, 0L)
        tap(h, 50f, 90f, 200L)
        assertEquals(Zone.LEFT_TOP, h.state.lastZone)
        assertEquals(1, h.stats.doubledCount)
        assertEquals(TapMark.DOUBLED, h.lastMark)
        assertFalse(h.pending)
    }

    @Test
    fun `same zone beyond window does not double`() {
        val h = host()
        tap(h, 40f, 80f, 0L)
        tap(h, 50f, 90f, 400L)
        assertEquals(0, h.stats.doubledCount)
        assertTrue(h.pending)
        assertEquals(TapMark.PENDING, h.lastMark)
    }

    @Test
    fun `different zone within window does not double`() {
        val h = host()
        tap(h, 40f, 80f, 0L)
        tap(h, 40f, 400f, 100L)
        assertEquals(0, h.stats.doubledCount)
        assertEquals(Zone.LEFT_MID, h.state.lastZone)
        assertTrue(h.pending)
    }

    @Test
    fun `tap without size lands empty and rejected`() {
        val h = host()
        h.dispatch(TapZoneEvent.Tap(10f, 10f, 0f, 800f, 0L))
        assertEquals(TapStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(TapMark.REJECTED, h.lastMark)
    }

    @Test
    fun `explicit double tap consumes pending`() {
        val h = host()
        tap(h, 40f, 80f, 0L)
        h.dispatch(TapZoneEvent.DoubleTap)
        assertEquals(1, h.stats.doubledCount)
        assertFalse(h.pending)
        assertEquals(TapMark.DOUBLED, h.lastMark)
    }

    @Test
    fun `explicit double tap without pending is rejected`() {
        val h = host()
        h.dispatch(TapZoneEvent.DoubleTap)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(0, h.stats.doubledCount)
        assertEquals(TapMark.REJECTED, h.lastMark)
    }

    @Test
    fun `expire pending after window clears it`() {
        val h = host()
        tap(h, 40f, 80f, 0L)
        h.expirePending(200L)
        assertTrue(h.pending)
        h.expirePending(400L)
        assertFalse(h.pending)
        assertEquals("pending-expired", h.lastHint)
    }

    @Test
    fun `reset restores initial but keeps accumulated stats`() {
        val h = host()
        tap(h, 40f, 80f, 0L)
        h.dispatch(TapZoneEvent.Reset)
        assertEquals(TapStage.Empty, h.stage)
        assertNull(h.state.lastZone)
        assertFalse(h.pending)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `nan coordinate fails stage`() {
        val h = host()
        h.dispatch(TapZoneEvent.Tap(Float.NaN, 80f, 400f, 800f, 0L))
        assertEquals(TapStage.Failed, h.stage)
        assertEquals("coordinate is NaN", h.reason)
    }

    // 主路径：坐标原点 0,0 等号合法入排，落左上区并挂起。
    @Test
    fun `origin zero coordinates accepted lower bound`() {
        val h = host()
        tap(h, 0f, 0f, 0L)
        assertEquals(Zone.LEFT_TOP, h.state.lastZone)
        assertTrue(h.pending)
    }

    // 边界：二次点击恰在 300ms 窗口等号内，判双击并消费挂起。
    @Test
    fun `double tap at window equal boundary doubles`() {
        val h = host()
        tap(h, 40f, 80f, 0L)
        tap(h, 50f, 90f, 300L)
        assertEquals(1, h.stats.doubledCount)
        assertEquals(TapMark.DOUBLED, h.lastMark)
        assertFalse(h.pending)
    }
}
