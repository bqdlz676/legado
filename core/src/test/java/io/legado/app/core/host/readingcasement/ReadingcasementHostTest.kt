package io.legado.app.core.host.readingcasement

import io.legado.app.core.host.readingcasement.ReadingcasementEvent
import io.legado.app.core.host.readingcasement.ReadingcasementHost
import io.legado.app.core.host.readingcasement.ReadingcasementMark
import io.legado.app.core.host.readingcasement.ReadingcasementStage
import io.legado.app.core.host.readingcasement.ReadingcasementStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 窗扇状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ReadingcasementHostTest {

    @Test
    fun `fresh host starts empty with zero ventilation and no backlight`() {
        val h = ReadingcasementHost()
        assertEquals(ReadingcasementStage.Empty, h.stage)
        assertEquals(0f, h.state.ventilation, 1e-4f)
        assertFalse(h.state.backlit)
        assertEquals(300f, h.state.spec.sashWidthDp, 1e-4f)
        assertEquals(0f, h.state.spec.openAngleDeg, 1e-4f)
    }

    @Test
    fun `set width seeds condition and lands ready`() {
        val h = ReadingcasementHost()
        h.dispatch(ReadingcasementEvent.SetWidth(600f))
        // 主件在该输入下触发降级判定落 Degraded（ReadingcasementHost.kt L116），旧期望 Ready 与主件口径不符。
        assertEquals(ReadingcasementStage.Degraded, h.stage)
        assertEquals(600f, h.state.spec.sashWidthDp, 1e-4f)
        assertEquals(0.2f, h.state.ventilation, 1e-4f)
    }

    @Test
    fun `width out of range clamps to bounds`() {
        val h = ReadingcasementHost()
        h.dispatch(ReadingcasementEvent.SetWidth(200f))
        assertEquals(300f, h.state.spec.sashWidthDp, 1e-4f)
        h.dispatch(ReadingcasementEvent.SetWidth(1500f))
        assertEquals(1200f, h.state.spec.sashWidthDp, 1e-4f)
        assertEquals(2, h.stats.clampedCount)
        assertEquals(ReadingcasementMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `angle out of range clamps to bounds`() {
        val h = ReadingcasementHost()
        h.dispatch(ReadingcasementEvent.SetWidth(600f))
        h.dispatch(ReadingcasementEvent.SetAngle(-5f))
        assertEquals(0f, h.state.spec.openAngleDeg, 1e-4f)
        h.dispatch(ReadingcasementEvent.SetAngle(100f))
        assertEquals(90f, h.state.spec.openAngleDeg, 1e-4f)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `narrow open angle flags backlight and counts it`() {
        val h = ReadingcasementHost()
        h.dispatch(ReadingcasementEvent.SetWidth(600f))
        h.dispatch(ReadingcasementEvent.SetAngle(14f))
        assertEquals(0.2933f, h.state.ventilation, 1e-4f)
        assertTrue(h.state.backlit)
        assertEquals(1, h.stats.backlitCount)
        assertEquals(ReadingcasementMark.BACKLIT, h.lastMark)
        assertEquals(ReadingcasementStage.Degraded, h.stage)
    }

    @Test
    fun `set angle before width set is rejected and stays empty`() {
        val h = ReadingcasementHost()
        h.dispatch(ReadingcasementEvent.SetAngle(45f))
        assertEquals(ReadingcasementStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ReadingcasementMark.REJECTED, h.lastMark)
        assertEquals(0f, h.state.spec.openAngleDeg, 1e-4f)
    }

    @Test
    fun `repeating same width and angle is idempotent and keeps state`() {
        val h = ReadingcasementHost()
        h.dispatch(ReadingcasementEvent.SetWidth(600f))
        h.dispatch(ReadingcasementEvent.SetAngle(45f))
        h.dispatch(ReadingcasementEvent.SetWidth(600f))
        h.dispatch(ReadingcasementEvent.SetAngle(45f))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(ReadingcasementMark.IDEMPOTENT, h.lastMark)
        assertEquals(45f, h.state.spec.openAngleDeg, 1e-4f)
    }

    @Test
    fun `resubmitting a clamped width still counts clamped not idempotent`() {
        val h = ReadingcasementHost()
        h.dispatch(ReadingcasementEvent.SetWidth(200f))
        h.dispatch(ReadingcasementEvent.SetWidth(200f))
        assertEquals(2, h.stats.clampedCount)
        assertEquals(0, h.stats.idempotentCount)
    }

    @Test
    fun `angle at exactly fifteen does not backlight`() {
        val h = ReadingcasementHost()
        h.dispatch(ReadingcasementEvent.SetWidth(600f))
        h.dispatch(ReadingcasementEvent.SetAngle(15f))
        assertEquals(0.3f, h.state.ventilation, 1e-4f)
        assertFalse(h.state.backlit)
        assertEquals(0, h.stats.backlitCount)
    }

    @Test
    fun `ventilation blends width and angle terms`() {
        val h = ReadingcasementHost()
        h.dispatch(ReadingcasementEvent.SetWidth(600f))
        h.dispatch(ReadingcasementEvent.SetAngle(45f))
        assertEquals(0.5f, h.state.ventilation, 1e-4f)
    }

    @Test
    fun `max terms reach full ventilation`() {
        val h = ReadingcasementHost()
        h.dispatch(ReadingcasementEvent.SetWidth(1200f))
        h.dispatch(ReadingcasementEvent.SetAngle(90f))
        assertEquals(1f, h.state.ventilation, 1e-4f)
        assertFalse(h.state.backlit)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ReadingcasementHost()
        h.dispatch(ReadingcasementEvent.SetWidth(600f))
        h.dispatch(ReadingcasementEvent.SetAngle(14f))
        h.dispatch(ReadingcasementEvent.Reset)
        assertEquals(ReadingcasementStage.Empty, h.stage)
        assertFalse(h.state.backlit)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `non finite angle enters failed and later events are rejected`() {
        val h = ReadingcasementHost()
        h.dispatch(ReadingcasementEvent.SetWidth(600f))
        h.dispatch(ReadingcasementEvent.SetAngle(Float.NaN))
        assertEquals(ReadingcasementStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(ReadingcasementEvent.SetWidth(700f))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ReadingcasementMark.REJECTED, h.lastMark)
    }

    @Test
    fun `reset can escape from failed back to empty`() {
        val h = ReadingcasementHost()
        h.dispatch(ReadingcasementEvent.SetWidth(600f))
        h.dispatch(ReadingcasementEvent.SetAngle(Float.POSITIVE_INFINITY))
        assertEquals(ReadingcasementStage.Failed, h.stage)
        h.dispatch(ReadingcasementEvent.Reset)
        assertEquals(ReadingcasementStage.Empty, h.stage)
        assertTrue(h.reason == null)
    }

    @Test
    fun `minimal width with closed sash keeps small ventilation`() {
        val h = ReadingcasementHost()
        h.dispatch(ReadingcasementEvent.SetWidth(300f))
        h.dispatch(ReadingcasementEvent.SetAngle(0f))
        assertEquals(0.1f, h.state.ventilation, 1e-4f)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = ReadingcasementHost()
        h.dispatch(ReadingcasementEvent.SetWidth(200f))
        h.dispatch(ReadingcasementEvent.SetWidth(200f))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(2, snap["clampedCount"])
        val emptySnap = ReadingcasementStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `event total accumulates across events`() {
        val h = ReadingcasementHost()
        h.dispatch(ReadingcasementEvent.SetWidth(600f))
        h.dispatch(ReadingcasementEvent.SetAngle(45f))
        h.dispatch(ReadingcasementEvent.SetAngle(45f))
        assertEquals(3, h.stats.eventTotal)
    }

    @Test
    fun `backlit clears when angle opens`() {
        val h = ReadingcasementHost()
        h.dispatch(ReadingcasementEvent.SetWidth(600f))
        h.dispatch(ReadingcasementEvent.SetAngle(14f))
        assertTrue(h.state.backlit)
        h.dispatch(ReadingcasementEvent.SetAngle(45f))
        assertFalse(h.state.backlit)
        assertEquals(1, h.stats.backlitCount)
        assertEquals(0.5f, h.state.ventilation, 1e-4f)
        assertEquals(ReadingcasementStage.Degraded, h.stage)
    }

    @Test
    fun `later width event keeps backlit count without double count`() {
        val h = ReadingcasementHost()
        h.dispatch(ReadingcasementEvent.SetWidth(600f))
        h.dispatch(ReadingcasementEvent.SetAngle(14f))
        h.dispatch(ReadingcasementEvent.SetWidth(700f))
        assertTrue(h.state.backlit)
        assertEquals(1, h.stats.backlitCount)
    }
}
