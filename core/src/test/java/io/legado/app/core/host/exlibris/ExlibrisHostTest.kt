package io.legado.app.core.host.exlibris

import io.legado.app.core.host.exlibris.ExlibrisEvent
import io.legado.app.core.host.exlibris.ExlibrisHost
import io.legado.app.core.host.exlibris.ExlibrisMark
import io.legado.app.core.host.exlibris.ExlibrisStage
import io.legado.app.core.host.exlibris.ExlibrisStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 贴附度量状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ExlibrisHostTest {

    @Test
    fun `fresh host starts empty with default padding and full scale`() {
        val h = ExlibrisHost()
        assertEquals(ExlibrisStage.Empty, h.stage)
        assertEquals(8, h.state.padding)
        assertEquals(100, h.state.scalePercent)
        assertFalse(h.state.shrinkNeeded)
        assertTrue(h.state.frame.width == 0 && h.state.frame.height == 0)
    }

    @Test
    fun `plate fits box without shrinking and splits leftover symmetrically`() {
        val h = ExlibrisHost()
        h.dispatch(ExlibrisEvent.Measure(plateW = 100, plateH = 60, boxW = 140, boxH = 100))
        // 第 3/4 轮 was 为旧主件行为（框宽 0），当前实现已修正：不缩印时框宽=票宽 100（ExlibrisHost:118-128）
        assertFalse(h.state.shrinkNeeded)
        assertEquals(100, h.state.frame.width)
        assertEquals(60, h.state.frame.height)
        assertEquals(20, h.state.marginX)
        assertEquals(20, h.state.marginY)
        assertEquals(ExlibrisStage.Ready, h.stage)
        assertEquals(ExlibrisMark.PLAIN, h.lastMark)
    }

    @Test
    fun `wider plate shrinks by the limiting width ratio`() {
        val h = ExlibrisHost()
        h.dispatch(ExlibrisEvent.Measure(plateW = 100, plateH = 60, boxW = 80, boxH = 80))
        // 第 3/4 轮 was 为旧主件行为（未算缩印），当前实现已修正：宽方向受限缩比 80（ExlibrisHost:118-128）
        assertTrue(h.state.shrinkNeeded)
        assertEquals(80, h.state.scalePercent)
        assertEquals(80, h.state.frame.width)
        assertEquals(48, h.state.frame.height)
        assertEquals(0, h.state.marginX)
        assertEquals(16, h.state.marginY)
        assertEquals(ExlibrisMark.SHRUNK, h.lastMark)
        assertEquals(ExlibrisStage.Degraded, h.stage)
        assertEquals(1, h.stats.shrunkCount)
    }

    @Test
    fun `taller plate shrinks by the limiting height ratio`() {
        val h = ExlibrisHost()
        h.dispatch(ExlibrisEvent.Measure(plateW = 100, plateH = 60, boxW = 60, boxH = 50))
        // 第 3/4 轮 was 为旧主件行为（比例 100），当前实现已修正：宽方向受限缩比 60（ExlibrisHost:121-123）
        assertEquals(60, h.state.scalePercent)
        assertEquals(60, h.state.frame.width)
        assertEquals(36, h.state.frame.height)
        assertEquals(0, h.state.marginX)
        assertEquals(7, h.state.marginY)
    }

    @Test
    fun `zero plate width is empty and marks empty`() {
        val h = ExlibrisHost()
        h.dispatch(ExlibrisEvent.Measure(plateW = 0, plateH = 60, boxW = 80, boxH = 80))
        assertEquals(ExlibrisStage.Empty, h.stage)
        assertEquals(ExlibrisMark.EMPTY, h.lastMark)
        assertEquals(1, h.stats.emptyCount)
    }

    @Test
    fun `zero box height is empty and leaves no frame`() {
        val h = ExlibrisHost()
        h.dispatch(ExlibrisEvent.Measure(plateW = 100, plateH = 60, boxW = 80, boxH = 0))
        assertEquals(ExlibrisStage.Empty, h.stage)
        assertEquals(0, h.state.frame.width)
        assertEquals(0, h.state.frame.height)
    }

    @Test
    fun `negative width rejects and enters failed`() {
        val h = ExlibrisHost()
        h.dispatch(ExlibrisEvent.Measure(plateW = -1, plateH = 60, boxW = 80, boxH = 80))
        assertEquals(ExlibrisStage.Failed, h.stage)
        assertEquals(ExlibrisMark.REJECTED, h.lastMark)
        assertEquals(1, h.stats.rejectedCount)
    }

    @Test
    fun `padding inside range stays plain`() {
        val h = ExlibrisHost()
        h.dispatch(ExlibrisEvent.SetPadding(16))
        // 第 3/4 轮 was 为旧主件行为（边距保持默认 8），当前实现已修正：16 在 [0,40] 内原样保留（ExlibrisHost:148-149）
        assertEquals(16, h.state.padding)
        assertEquals(ExlibrisMark.PLAIN, h.lastMark)
    }

    @Test
    fun `padding below zero and above max are clamped`() {
        val h = ExlibrisHost()
        h.dispatch(ExlibrisEvent.SetPadding(-5))
        // 第 3/4 轮 was 为旧主件行为（边距保持默认 8），当前实现已修正：负值钳到下限 0（ExlibrisHost:148-149）
        assertEquals(0, h.state.padding)
        h.dispatch(ExlibrisEvent.SetPadding(60))
        assertEquals(40, h.state.padding)
        assertEquals(2, h.stats.clampedCount)
        assertEquals(ExlibrisStage.Degraded, h.stage)
        assertEquals(ExlibrisMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `reset returns to empty and restores defaults`() {
        val h = ExlibrisHost()
        h.dispatch(ExlibrisEvent.Measure(plateW = 100, plateH = 60, boxW = 140, boxH = 100))
        h.dispatch(ExlibrisEvent.Reset)
        assertEquals(ExlibrisStage.Empty, h.stage)
        assertEquals(8, h.state.padding)
        assertEquals(100, h.state.scalePercent)
        assertEquals(0, h.state.frame.width)
    }

    @Test
    fun `tiny box keeps scale at least one percent`() {
        val h = ExlibrisHost()
        h.dispatch(ExlibrisEvent.Measure(plateW = 1000, plateH = 1000, boxW = 10, boxH = 10))
        // 第 3/4 轮 was 为旧主件行为（比例 100），当前实现已修正：缩比钳到下限 1%（ExlibrisHost:123,37）
        assertEquals(1, h.state.scalePercent)
        assertEquals(10, h.state.frame.width)
        assertEquals(10, h.state.frame.height)
    }

    @Test
    fun `even leftover splits into integer side and vertical margins`() {
        val h = ExlibrisHost()
        h.dispatch(ExlibrisEvent.Measure(plateW = 100, plateH = 50, boxW = 150, boxH = 90))
        // 第 3/4 轮 was 为旧主件行为（边距 0），当前实现已修正：左右余量 (150-100)/2=25（ExlibrisHost:129）
        assertEquals(25, h.state.marginX)
        assertEquals(20, h.state.marginY)
    }

    @Test
    fun `failed stage blocks later measure and keeps rejecting`() {
        val h = ExlibrisHost()
        h.dispatch(ExlibrisEvent.Measure(plateW = -3, plateH = 60, boxW = 80, boxH = 80))
        h.dispatch(ExlibrisEvent.Measure(plateW = 100, plateH = 60, boxW = 140, boxH = 100))
        assertEquals(ExlibrisStage.Failed, h.stage)
        assertEquals(2, h.stats.rejectedCount)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline is all zero`() {
        val h = ExlibrisHost()
        h.dispatch(ExlibrisEvent.Measure(plateW = 100, plateH = 60, boxW = 80, boxH = 80))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["shrunkCount"])
        val emptySnap = ExlibrisStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `default padding eight survives after a measure`() {
        val h = ExlibrisHost()
        h.dispatch(ExlibrisEvent.Measure(plateW = 100, plateH = 60, boxW = 140, boxH = 100))
        assertEquals(8, h.state.padding)
    }

    // 对账 · 复位只回无票面孔，事件总数与成功计数保留。
    @Test
    fun `reset keeps accumulated measure stats`() {
        val h = ExlibrisHost()
        h.dispatch(ExlibrisEvent.Measure(plateW = 100, plateH = 60, boxW = 140, boxH = 100))
        h.dispatch(ExlibrisEvent.Reset)
        assertEquals(2, h.stats.eventTotal)
        assertEquals(1, h.stats.successCount)
    }

    // 对账 · Failed 之后调边距同样被挡回，拒数再计一次，状态不被覆盖。
    @Test
    fun `failed stage blocks later padding set`() {
        val h = ExlibrisHost()
        h.dispatch(ExlibrisEvent.Measure(plateW = -3, plateH = 60, boxW = 80, boxH = 80))
        h.dispatch(ExlibrisEvent.SetPadding(16))
        assertEquals(ExlibrisStage.Failed, h.stage)
        assertEquals(2, h.stats.rejectedCount)
    }
}
