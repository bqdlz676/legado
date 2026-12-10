package io.legado.app.core.host.readinggallery

import io.legado.app.core.host.readinggallery.ReadinggalleryEvent
import io.legado.app.core.host.readinggallery.ReadinggalleryHost
import io.legado.app.core.host.readinggallery.ReadinggalleryMark
import io.legado.app.core.host.readinggallery.ReadinggalleryStage
import io.legado.app.core.host.readinggallery.ReadinggalleryStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 阅读画廊状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ReadinggalleryHostTest {

    private fun hostWithGallery(gap: Float, distance: Float): ReadinggalleryHost {
        val h = ReadinggalleryHost()
        h.dispatch(ReadinggalleryEvent.SetGap(gap))
        h.dispatch(ReadinggalleryEvent.SetDistance(distance))
        return h
    }

    @Test
    fun `fresh host starts empty with zero comfort and not cramped`() {
        val h = ReadinggalleryHost()
        assertEquals(ReadinggalleryStage.Empty, h.stage)
        assertEquals(0f, h.state.comfort, 1e-4f)
        assertFalse(h.state.cramped)
    }

    @Test
    fun `set gap seeds condition and leaves host non empty`() {
        val h = ReadinggalleryHost()
        h.dispatch(ReadinggalleryEvent.SetGap(400f))
        assertTrue(h.stage != ReadinggalleryStage.Empty)
        assertEquals(400f, h.state.spec.paintingGapDp, 1e-4f)
    }

    @Test
    fun `matched gap and distance compute comfortable point eight five without cramp`() {
        val h = hostWithGallery(400f, 800f)
        // (1−0)×0.7 + 400/800×0.3 = 0.7 + 0.15 = 0.85，不判局促。
        assertEquals(0.85f, h.state.comfort, 1e-4f)
        assertFalse(h.state.cramped)
        assertEquals(ReadinggalleryStage.Ready, h.stage)
        assertEquals(2, h.stats.successCount)
    }

    @Test
    fun `far narrow gallery is cramped and degrades`() {
        val h = hostWithGallery(100f, 1600f)
        // |1600−200|/1600=0.875；0.125×0.7 + 100/800×0.3 = 0.0875 + 0.0375 = 0.125，低于 0.25。
        assertTrue(h.state.cramped)
        assertEquals(1, h.stats.crampedCount)
        assertEquals(ReadinggalleryMark.CRAMPED, h.lastMark)
        assertEquals(ReadinggalleryStage.Degraded, h.stage)
    }

    @Test
    fun `comfort exactly point twenty five does not cramp`() {
        val h = hostWithGallery(200f, 1600f)
        // |1600−400|/1600=0.75；0.25×0.7 + 200/800×0.3 = 0.175 + 0.075 = 0.25，严格小于才局促。
        assertEquals(0.25f, h.state.comfort, 1e-4f)
        assertFalse(h.state.cramped)
        assertEquals(ReadinggalleryStage.Ready, h.stage)
    }

    @Test
    fun `gap below one hundred clamps to one hundred and counts clamped`() {
        val h = ReadinggalleryHost()
        h.dispatch(ReadinggalleryEvent.SetGap(50f))
        assertEquals(100f, h.state.spec.paintingGapDp, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ReadinggalleryMark.CLAMPED, h.lastMark)
        assertEquals(ReadinggalleryStage.Degraded, h.stage)
    }

    @Test
    fun `gap above eight hundred clamps to eight hundred`() {
        val h = ReadinggalleryHost()
        h.dispatch(ReadinggalleryEvent.SetGap(900f))
        assertEquals(800f, h.state.spec.paintingGapDp, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `distance below three hundred clamps to three hundred`() {
        val h = hostWithGallery(400f, 200f)
        assertEquals(300f, h.state.spec.viewDistanceDp, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ReadinggalleryMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `distance above sixteen hundred clamps to sixteen hundred`() {
        val h = hostWithGallery(400f, 1800f)
        assertEquals(1600f, h.state.spec.viewDistanceDp, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `repeating same gap and distance is idempotent`() {
        val h = hostWithGallery(400f, 800f)
        h.dispatch(ReadinggalleryEvent.SetGap(400f))
        h.dispatch(ReadinggalleryEvent.SetDistance(800f))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(ReadinggalleryMark.IDEMPOTENT, h.lastMark)
        assertEquals(0.85f, h.state.comfort, 1e-4f)
    }

    @Test
    fun `distance before gap is rejected and stays empty`() {
        val h = ReadinggalleryHost()
        h.dispatch(ReadinggalleryEvent.SetDistance(800f))
        assertEquals(ReadinggalleryStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ReadinggalleryMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite gap enters failed and later events are rejected`() {
        val h = ReadinggalleryHost()
        h.dispatch(ReadinggalleryEvent.SetGap(Float.NaN))
        assertEquals(ReadinggalleryStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(ReadinggalleryEvent.SetDistance(800f))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ReadinggalleryMark.REJECTED, h.lastMark)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = hostWithGallery(400f, 800f)
        h.dispatch(ReadinggalleryEvent.Reset)
        assertEquals(ReadinggalleryStage.Empty, h.stage)
        assertEquals(0f, h.state.comfort, 1e-4f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = ReadinggalleryHost()
        h.dispatch(ReadinggalleryEvent.SetGap(50f))
        h.dispatch(ReadinggalleryEvent.SetGap(50f))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = ReadinggalleryStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    // 主路径：设间距 + 设视距两条合规事件各计一次成功，successCount=2。
    @Test
    fun `success count accumulates on accepted events`() {
        val h = ReadinggalleryHost()
        h.dispatch(ReadinggalleryEvent.SetGap(400f))
        h.dispatch(ReadinggalleryEvent.SetDistance(800f))
        assertEquals(2, h.stats.successCount)
    }

    // 边界：只设间距 800、视距未设取 0，匹配项归 0，舒适度 = 0 + 800/800×0.3 = 0.3，不局促。
    @Test
    fun `gap only blends zero distance part`() {
        val h = ReadinggalleryHost()
        h.dispatch(ReadinggalleryEvent.SetGap(800f))
        assertEquals(0.3f, h.state.comfort, 1e-4f)
        assertFalse(h.state.cramped)
    }

    // 局促状态延续到间距事件时，间距事件只回读标记，不二次累计局促计数。
    @Test
    fun `remaining cramped on gap event does not increment count again`() {
        val h = hostWithGallery(100f, 1600f)
        assertTrue(h.state.cramped)
        assertEquals(1, h.stats.crampedCount)
        h.dispatch(ReadinggalleryEvent.SetGap(120f))
        assertTrue(h.state.cramped)
        assertEquals(1, h.stats.crampedCount)
    }
}
