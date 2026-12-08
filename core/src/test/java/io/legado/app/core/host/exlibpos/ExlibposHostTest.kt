package io.legado.app.core.host.exlibpos

import io.legado.app.core.host.exlibpos.ExlibposEvent
import io.legado.app.core.host.exlibpos.ExlibposHost
import io.legado.app.core.host.exlibpos.ExlibposMark
import io.legado.app.core.host.exlibpos.ExlibposStage
import io.legado.app.core.host.exlibpos.ExlibposStats
import io.legado.app.core.host.exlibpos.PosSlot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 书脊票位状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ExlibposHostTest {

    @Test
    fun `fresh host starts empty with zero offset`() {
        val h = ExlibposHost()
        assertEquals(ExlibposStage.Empty, h.stage)
        assertEquals(0, h.state.offsetTop)
        assertFalse(h.state.conflict)
    }

    @Test
    fun `low ratio places plate near top edge outside text band`() {
        val h = ExlibposHost()
        h.dispatch(ExlibposEvent.Place(spineThickness = 300, ratioPerMille = 100, plateH = 60, textTop = 100, textBottom = 200))
        // 第 3/4 轮 was 为旧主件行为（offsetTop=0），当前实现已修正：offset=厚度×比例/1000（ExlibposHost:123）
        assertEquals(30, h.state.offsetTop)
        assertFalse(h.state.conflict)
        assertEquals(PosSlot.TOP, h.state.suggestion)
        assertEquals(ExlibposStage.Ready, h.stage)
        assertEquals(ExlibposMark.PLAIN, h.lastMark)
    }

    @Test
    fun `middle ratio places plate in middle band`() {
        val h = ExlibposHost()
        h.dispatch(ExlibposEvent.Place(spineThickness = 300, ratioPerMille = 500, plateH = 60, textTop = 250, textBottom = 300))
        // 第 3/4 轮 was 为旧主件行为（offsetTop=0），当前实现已修正：150（ExlibposHost:123）
        assertEquals(150, h.state.offsetTop)
        assertFalse(h.state.conflict)
        assertEquals(PosSlot.MIDDLE, h.state.suggestion)
    }

    @Test
    fun `high ratio places plate near bottom edge`() {
        val h = ExlibposHost()
        h.dispatch(ExlibposEvent.Place(spineThickness = 300, ratioPerMille = 900, plateH = 60, textTop = 0, textBottom = 100))
        // 第 3/4 轮 was 为旧主件行为（offsetTop=0），当前实现已修正：270（ExlibposHost:123）
        assertEquals(270, h.state.offsetTop)
        assertFalse(h.state.conflict)
        assertEquals(PosSlot.BOTTOM, h.state.suggestion)
    }

    @Test
    fun `ratio above one thousand is clamped to max`() {
        val h = ExlibposHost()
        h.dispatch(ExlibposEvent.Place(spineThickness = 300, ratioPerMille = 1200, plateH = 60, textTop = 100, textBottom = 200))
        // 第 3/4 轮 was 为旧主件行为（钳制未落值），当前实现已修正：比例钳到 1000（ExlibposHost:121-122）
        assertEquals(1000, h.state.ratioPerMille)
        assertEquals(300, h.state.offsetTop)
        assertEquals(ExlibposMark.CLAMPED, h.lastMark)
        assertEquals(ExlibposStage.Degraded, h.stage)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `ratio below zero is clamped to min`() {
        val h = ExlibposHost()
        h.dispatch(ExlibposEvent.Place(spineThickness = 300, ratioPerMille = -40, plateH = 60, textTop = 100, textBottom = 200))
        assertEquals(0, h.state.ratioPerMille)
        assertEquals(0, h.state.offsetTop)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `zero spine thickness is empty`() {
        val h = ExlibposHost()
        h.dispatch(ExlibposEvent.Place(spineThickness = 0, ratioPerMille = 500, plateH = 60, textTop = 100, textBottom = 200))
        assertEquals(ExlibposStage.Empty, h.stage)
        assertEquals(ExlibposMark.EMPTY, h.lastMark)
        assertEquals(1, h.stats.emptyCount)
    }

    @Test
    fun `zero plate height is empty`() {
        val h = ExlibposHost()
        h.dispatch(ExlibposEvent.Place(spineThickness = 300, ratioPerMille = 500, plateH = 0, textTop = 100, textBottom = 200))
        assertEquals(ExlibposStage.Empty, h.stage)
        assertEquals(0, h.state.offsetTop)
    }

    @Test
    fun `negative spine thickness rejects and fails`() {
        val h = ExlibposHost()
        h.dispatch(ExlibposEvent.Place(spineThickness = -2, ratioPerMille = 500, plateH = 60, textTop = 100, textBottom = 200))
        assertEquals(ExlibposStage.Failed, h.stage)
        assertEquals(ExlibposMark.REJECTED, h.lastMark)
        assertEquals(1, h.stats.rejectedCount)
    }

    @Test
    fun `touching the text top edge from below does not conflict`() {
        val h = ExlibposHost()
        h.dispatch(ExlibposEvent.Place(spineThickness = 200, ratioPerMille = 200, plateH = 60, textTop = 100, textBottom = 140))
        // 第 3/4 轮 was 为旧主件行为（offsetTop=0），当前实现已修正：40（ExlibposHost:123）
        assertEquals(40, h.state.offsetTop)
        assertFalse(h.state.conflict)
    }

    @Test
    fun `plate overlapping text band conflicts and suggests sideband`() {
        val h = ExlibposHost()
        h.dispatch(ExlibposEvent.Place(spineThickness = 200, ratioPerMille = 500, plateH = 20, textTop = 100, textBottom = 140))
        // 第 3/4 轮 was 为旧主件行为（offsetTop=0），当前实现已修正：100（ExlibposHost:123）
        assertEquals(100, h.state.offsetTop)
        assertTrue(h.state.conflict)
        assertEquals(PosSlot.SIDEBAND, h.state.suggestion)
        assertEquals(ExlibposMark.CONFLICT, h.lastMark)
    }

    @Test
    fun `offset is thickness times ratio over one thousand`() {
        val h = ExlibposHost()
        h.dispatch(ExlibposEvent.Place(spineThickness = 250, ratioPerMille = 400, plateH = 40, textTop = 200, textBottom = 300))
        // 第 3/4 轮 was 为旧主件行为（offsetTop=0），当前实现已修正：100（ExlibposHost:123）
        assertEquals(100, h.state.offsetTop)
    }

    @Test
    fun `conflict middle ratio still falls back to sideband`() {
        val h = ExlibposHost()
        h.dispatch(ExlibposEvent.Place(spineThickness = 300, ratioPerMille = 500, plateH = 80, textTop = 100, textBottom = 200))
        // 第 3/4 轮 was 为旧主件行为（未判撞区），当前实现已修正：相交判 conflict 并回落侧带（ExlibposHost:125-127,134）
        assertTrue(h.state.conflict)
        assertEquals(PosSlot.SIDEBAND, h.state.suggestion)
        assertEquals(1, h.stats.conflictCount)
    }

    @Test
    fun `reset returns to empty`() {
        val h = ExlibposHost()
        h.dispatch(ExlibposEvent.Place(spineThickness = 300, ratioPerMille = 500, plateH = 60, textTop = 100, textBottom = 200))
        h.dispatch(ExlibposEvent.Reset)
        assertEquals(ExlibposStage.Empty, h.stage)
        assertEquals(0, h.state.offsetTop)
        assertFalse(h.state.conflict)
    }

    @Test
    fun `negative text band rejects and fails`() {
        val h = ExlibposHost()
        h.dispatch(ExlibposEvent.Place(spineThickness = 300, ratioPerMille = 500, plateH = 60, textTop = -1, textBottom = 200))
        assertEquals(ExlibposStage.Failed, h.stage)
        assertEquals(1, h.stats.rejectedCount)
    }

    @Test
    fun `stats snapshot empty baseline is all zero`() {
        val h = ExlibposHost()
        val snap = h.stats.snapshot()
        assertTrue(snap.values.all { it == 0 })
        val emptySnap = ExlibposStats.Empty.snapshot()
        assertEquals(0, emptySnap["eventTotal"])
    }

    // 对账 · 复位只回无位面孔，事件总数与成功计数保留。
    @Test
    fun `reset keeps accumulated placement stats`() {
        val h = ExlibposHost()
        h.dispatch(ExlibposEvent.Place(spineThickness = 300, ratioPerMille = 100, plateH = 60, textTop = 100, textBottom = 200))
        h.dispatch(ExlibposEvent.Reset)
        assertEquals(2, h.stats.eventTotal)
        assertEquals(1, h.stats.successCount)
    }

    // 对账 · Failed 之后的落位被挡回，拒数再计一次，状态不被覆盖。
    @Test
    fun `failed stage rejects later place again`() {
        val h = ExlibposHost()
        h.dispatch(ExlibposEvent.Place(spineThickness = -2, ratioPerMille = 500, plateH = 60, textTop = 100, textBottom = 200))
        h.dispatch(ExlibposEvent.Place(spineThickness = 300, ratioPerMille = 500, plateH = 60, textTop = 100, textBottom = 200))
        assertEquals(ExlibposStage.Failed, h.stage)
        assertEquals(2, h.stats.rejectedCount)
    }
}
