package io.legado.app.core.host.readingledge

import io.legado.app.core.host.readingledge.ReadingledgeEvent
import io.legado.app.core.host.readingledge.ReadingledgeHost
import io.legado.app.core.host.readingledge.ReadingledgeMark
import io.legado.app.core.host.readingledge.ReadingledgeStage
import io.legado.app.core.host.readingledge.ReadingledgeStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 阅读窗台状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ReadingledgeHostTest {

    @Test
    fun `fresh host starts empty with zero risk and no rail`() {
        val h = ReadingledgeHost()
        assertEquals(ReadingledgeStage.Empty, h.stage)
        assertEquals(0f, h.state.slipRisk, 1e-4f)
        assertFalse(h.state.needsRail)
        assertEquals(80f, h.state.spec.depthMm, 1e-4f)
        assertEquals(100f, h.state.spec.bookHeightMm, 1e-4f)
    }

    @Test
    fun `set depth seeds condition and lands ready`() {
        val h = ReadingledgeHost()
        h.dispatch(ReadingledgeEvent.SetDepth(200f))
        assertEquals(ReadingledgeStage.Ready, h.stage)
        assertEquals(200f, h.state.spec.depthMm, 1e-4f)
        // 主件 `computeRisk`（ReadingledgeHost.kt ③）：高度取下限 100、深度 200，(100/200)/4=0.125。
        assertEquals(0.125f, h.state.slipRisk, 1e-4f)
    }

    @Test
    fun `depth out of range clamps to bounds`() {
        val h = ReadingledgeHost()
        h.dispatch(ReadingledgeEvent.SetDepth(40f))
        assertEquals(80f, h.state.spec.depthMm, 1e-4f)
        h.dispatch(ReadingledgeEvent.SetDepth(500f))
        assertEquals(400f, h.state.spec.depthMm, 1e-4f)
        assertEquals(2, h.stats.clampedCount)
        assertEquals(ReadingledgeMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `height out of range clamps to bounds`() {
        val h = ReadingledgeHost()
        h.dispatch(ReadingledgeEvent.SetDepth(200f))
        h.dispatch(ReadingledgeEvent.SetHeight(50f))
        assertEquals(100f, h.state.spec.bookHeightMm, 1e-4f)
        h.dispatch(ReadingledgeEvent.SetHeight(400f))
        assertEquals(350f, h.state.spec.bookHeightMm, 1e-4f)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `tall book on shallow ledge flags rail and counts it`() {
        val h = ReadingledgeHost()
        h.dispatch(ReadingledgeEvent.SetDepth(100f))
        h.dispatch(ReadingledgeEvent.SetHeight(320f))
        assertEquals(0.8f, h.state.slipRisk, 1e-4f)
        assertTrue(h.state.needsRail)
        assertEquals(1, h.stats.needsRailCount)
        assertEquals(ReadingledgeMark.NEEDS_RAIL, h.lastMark)
        assertEquals(ReadingledgeStage.Degraded, h.stage)
    }

    @Test
    fun `set height before depth set is rejected and stays empty`() {
        val h = ReadingledgeHost()
        h.dispatch(ReadingledgeEvent.SetHeight(220f))
        assertEquals(ReadingledgeStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ReadingledgeMark.REJECTED, h.lastMark)
        assertEquals(100f, h.state.spec.bookHeightMm, 1e-4f)
    }

    @Test
    fun `repeating same depth and height is idempotent and keeps state`() {
        val h = ReadingledgeHost()
        h.dispatch(ReadingledgeEvent.SetDepth(200f))
        h.dispatch(ReadingledgeEvent.SetHeight(200f))
        h.dispatch(ReadingledgeEvent.SetDepth(200f))
        h.dispatch(ReadingledgeEvent.SetHeight(200f))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(ReadingledgeMark.IDEMPOTENT, h.lastMark)
        assertEquals(200f, h.state.spec.bookHeightMm, 1e-4f)
    }

    @Test
    fun `resubmitting a clamped value still counts clamped not idempotent`() {
        val h = ReadingledgeHost()
        h.dispatch(ReadingledgeEvent.SetDepth(40f))
        h.dispatch(ReadingledgeEvent.SetDepth(40f))
        assertEquals(2, h.stats.clampedCount)
        assertEquals(0, h.stats.idempotentCount)
    }

    @Test
    fun `risk at exactly seventy five percent does not add rail`() {
        val h = ReadingledgeHost()
        h.dispatch(ReadingledgeEvent.SetDepth(100f))
        h.dispatch(ReadingledgeEvent.SetHeight(300f))
        assertEquals(0.75f, h.state.slipRisk, 1e-4f)
        assertFalse(h.state.needsRail)
        assertEquals(0, h.stats.needsRailCount)
    }

    @Test
    fun `risk ratio blends height over depth`() {
        val h = ReadingledgeHost()
        h.dispatch(ReadingledgeEvent.SetDepth(200f))
        h.dispatch(ReadingledgeEvent.SetHeight(200f))
        assertEquals(0.25f, h.state.slipRisk, 1e-4f)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ReadingledgeHost()
        h.dispatch(ReadingledgeEvent.SetDepth(100f))
        h.dispatch(ReadingledgeEvent.SetHeight(320f))
        h.dispatch(ReadingledgeEvent.Reset)
        assertEquals(ReadingledgeStage.Empty, h.stage)
        assertFalse(h.state.needsRail)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `non finite depth enters failed and later events are rejected`() {
        val h = ReadingledgeHost()
        h.dispatch(ReadingledgeEvent.SetDepth(Float.POSITIVE_INFINITY))
        assertEquals(ReadingledgeStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(ReadingledgeEvent.SetHeight(200f))
        // 主件 fail()（非有限值落 Failed）与 reject()（Failed 后再入）各计一次 rejectedCount（ReadingledgeHost.kt L205-215），故为 2。
        assertEquals(2, h.stats.rejectedCount)
        assertEquals(ReadingledgeMark.REJECTED, h.lastMark)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = ReadingledgeHost()
        h.dispatch(ReadingledgeEvent.SetDepth(40f))
        h.dispatch(ReadingledgeEvent.SetDepth(40f))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(2, snap["clampedCount"])
        val emptySnap = ReadingledgeStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    // 主路径：设台深 + 设书高两条合规事件各计一次成功，successCount=2。
    @Test
    fun `success count accumulates on accepted events`() {
        val h = ReadingledgeHost()
        h.dispatch(ReadingledgeEvent.SetDepth(200f))
        h.dispatch(ReadingledgeEvent.SetHeight(200f))
        assertEquals(2, h.stats.successCount)
    }

    // 边界：只设台深 400、书高未设取下限 100，风险 = (100/400)/4 = 0.0625，不需挡条。
    @Test
    fun `depth only blends minimum height part`() {
        val h = ReadingledgeHost()
        h.dispatch(ReadingledgeEvent.SetDepth(400f))
        assertEquals(0.0625f, h.state.slipRisk, 1e-4f)
        assertFalse(h.state.needsRail)
    }

    @Test
    fun `rail persists across second legal submit and counts once`() {
        val h = ReadingledgeHost()
        h.dispatch(ReadingledgeEvent.SetDepth(100f))
        h.dispatch(ReadingledgeEvent.SetHeight(320f))
        assertTrue(h.state.needsRail)
        h.dispatch(ReadingledgeEvent.SetHeight(330f))
        assertTrue(h.state.needsRail)
        assertEquals(1, h.stats.needsRailCount)
    }

    @Test
    fun `rail re-entry after clear counts a second transition`() {
        val h = ReadingledgeHost()
        h.dispatch(ReadingledgeEvent.SetDepth(100f))
        h.dispatch(ReadingledgeEvent.SetHeight(320f))
        h.dispatch(ReadingledgeEvent.SetHeight(120f))
        assertFalse(h.state.needsRail)
        h.dispatch(ReadingledgeEvent.SetHeight(320f))
        assertTrue(h.state.needsRail)
        assertEquals(2, h.stats.needsRailCount)
    }

    @Test
    fun `nan depth enters failed`() {
        val h = ReadingledgeHost()
        h.dispatch(ReadingledgeEvent.SetDepth(Float.NaN))
        assertEquals(ReadingledgeStage.Failed, h.stage)
        assertTrue(h.reason != null)
    }
}
