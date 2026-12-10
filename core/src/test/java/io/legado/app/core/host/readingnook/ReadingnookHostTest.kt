package io.legado.app.core.host.readingnook

import io.legado.app.core.host.readingnook.ReadingnookEvent
import io.legado.app.core.host.readingnook.ReadingnookHost
import io.legado.app.core.host.readingnook.ReadingnookMark
import io.legado.app.core.host.readingnook.ReadingnookStage
import io.legado.app.core.host.readingnook.ReadingnookStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 读书角落状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ReadingnookHostTest {

    @Test
    fun `fresh host starts empty with zero comfort and not tight`() {
        val h = ReadingnookHost()
        assertEquals(ReadingnookStage.Empty, h.stage)
        assertEquals(0f, h.state.comfort, 1e-4f)
        assertFalse(h.state.tight)
    }

    @Test
    fun `set nook seeds condition and lands ready`() {
        val h = ReadingnookHost()
        h.dispatch(ReadingnookEvent.SetNook(400f))
        assertEquals(ReadingnookStage.Ready, h.stage)
        assertEquals(400f, h.state.spec.nookWidthDp, 1e-4f)
    }

    @Test
    fun `half taken width computes half comfort not tight`() {
        val h = ReadingnookHost()
        h.dispatch(ReadingnookEvent.SetNook(400f))
        h.dispatch(ReadingnookEvent.SetFurniture(200f))
        // (400 − 200)/400 = 0.5，不判偏挤。
        assertEquals(0.5f, h.state.comfort, 1e-4f)
        assertFalse(h.state.tight)
        assertEquals(ReadingnookStage.Ready, h.stage)
    }

    @Test
    fun `nook below one sixty clamps to one sixty and counts clamped`() {
        val h = ReadingnookHost()
        h.dispatch(ReadingnookEvent.SetNook(100f))
        assertEquals(160f, h.state.spec.nookWidthDp, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ReadingnookMark.CLAMPED, h.lastMark)
        assertEquals(ReadingnookStage.Degraded, h.stage)
    }

    @Test
    fun `nook above nine hundred clamps to nine hundred`() {
        val h = ReadingnookHost()
        h.dispatch(ReadingnookEvent.SetNook(1000f))
        assertEquals(900f, h.state.spec.nookWidthDp, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `furniture below one hundred clamps to one hundred`() {
        val h = ReadingnookHost()
        h.dispatch(ReadingnookEvent.SetNook(400f))
        h.dispatch(ReadingnookEvent.SetFurniture(40f))
        assertEquals(100f, h.state.spec.furnitureDp, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `furniture above eight hundred clamps to eight hundred`() {
        val h = ReadingnookHost()
        h.dispatch(ReadingnookEvent.SetNook(400f))
        h.dispatch(ReadingnookEvent.SetFurniture(900f))
        assertEquals(800f, h.state.spec.furnitureDp, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ReadingnookMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `crowded nook yields tight and counts tight`() {
        val h = ReadingnookHost()
        h.dispatch(ReadingnookEvent.SetNook(400f))
        h.dispatch(ReadingnookEvent.SetFurniture(320f))
        assertTrue(h.state.tight)
        assertEquals(0.2f, h.state.comfort, 1e-4f)
        assertEquals(1, h.stats.tightCount)
        assertEquals(ReadingnookMark.TIGHT, h.lastMark)
        assertEquals(ReadingnookStage.Degraded, h.stage)
    }

    @Test
    fun `comfort exactly point two five is not tight but below is`() {
        val h = ReadingnookHost()
        h.dispatch(ReadingnookEvent.SetNook(400f))
        h.dispatch(ReadingnookEvent.SetFurniture(300f))
        assertFalse(h.state.tight)
        assertEquals(0.25f, h.state.comfort, 1e-4f)
        h.dispatch(ReadingnookEvent.SetFurniture(301f))
        assertTrue(h.state.tight)
        assertTrue(h.state.comfort < 0.25f)
    }

    @Test
    fun `furniture wider than nook clamps comfort to zero and tight`() {
        val h = ReadingnookHost()
        h.dispatch(ReadingnookEvent.SetNook(300f))
        h.dispatch(ReadingnookEvent.SetFurniture(400f))
        assertEquals(0f, h.state.comfort, 1e-4f)
        assertTrue(h.state.tight)
    }

    @Test
    fun `repeating same nook and furniture is idempotent`() {
        val h = ReadingnookHost()
        h.dispatch(ReadingnookEvent.SetNook(400f))
        h.dispatch(ReadingnookEvent.SetFurniture(200f))
        h.dispatch(ReadingnookEvent.SetNook(400f))
        h.dispatch(ReadingnookEvent.SetFurniture(200f))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(ReadingnookMark.IDEMPOTENT, h.lastMark)
        assertEquals(0.5f, h.state.comfort, 1e-4f)
    }

    @Test
    fun `furniture before nook is rejected and stays empty`() {
        val h = ReadingnookHost()
        h.dispatch(ReadingnookEvent.SetFurniture(200f))
        assertEquals(ReadingnookStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ReadingnookMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite nook enters failed and later events are rejected`() {
        val h = ReadingnookHost()
        h.dispatch(ReadingnookEvent.SetNook(Float.NaN))
        assertEquals(ReadingnookStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(ReadingnookEvent.SetFurniture(200f))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ReadingnookMark.REJECTED, h.lastMark)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ReadingnookHost()
        h.dispatch(ReadingnookEvent.SetNook(400f))
        h.dispatch(ReadingnookEvent.SetFurniture(200f))
        h.dispatch(ReadingnookEvent.Reset)
        assertEquals(ReadingnookStage.Empty, h.stage)
        assertEquals(0f, h.state.comfort, 1e-4f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = ReadingnookHost()
        h.dispatch(ReadingnookEvent.SetNook(100f))
        h.dispatch(ReadingnookEvent.SetNook(100f))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = ReadingnookStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    // 主路径：设角宽 + 设家具宽两条合规事件各计一次成功，successCount=2。
    @Test
    fun `success count accumulates on accepted events`() {
        val h = ReadingnookHost()
        h.dispatch(ReadingnookEvent.SetNook(400f))
        h.dispatch(ReadingnookEvent.SetFurniture(200f))
        assertEquals(2, h.stats.successCount)
    }

    // 边界：只设满角宽 900、家具宽未设取 0，舒适度 = (900−0)/900 = 1.0，不偏挤。
    @Test
    fun `nook only blends zero furniture part`() {
        val h = ReadingnookHost()
        h.dispatch(ReadingnookEvent.SetNook(900f))
        assertEquals(1f, h.state.comfort, 1e-4f)
        assertFalse(h.state.tight)
    }

    @Test
    fun `tight persists across second legal submit and counts once`() {
        val h = ReadingnookHost()
        h.dispatch(ReadingnookEvent.SetNook(400f))
        h.dispatch(ReadingnookEvent.SetFurniture(320f))
        assertTrue(h.state.tight)
        h.dispatch(ReadingnookEvent.SetFurniture(330f))
        assertTrue(h.state.tight)
        assertEquals(1, h.stats.tightCount)
    }

    @Test
    fun `tight re-entry after clear counts a second transition`() {
        val h = ReadingnookHost()
        h.dispatch(ReadingnookEvent.SetNook(400f))
        h.dispatch(ReadingnookEvent.SetFurniture(320f))
        h.dispatch(ReadingnookEvent.SetFurniture(100f))
        assertFalse(h.state.tight)
        h.dispatch(ReadingnookEvent.SetFurniture(320f))
        assertTrue(h.state.tight)
        assertEquals(2, h.stats.tightCount)
    }
}
