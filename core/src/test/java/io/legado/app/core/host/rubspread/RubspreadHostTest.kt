package io.legado.app.core.host.rubspread

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** rubspread 覆纸测算纯 JVM 单测；断言均为具体值，改坏行为即变红。 */
class RubspreadHostTest {

    @Test
    fun `full cover lands ready with spare margins`() {
        val h = RubspreadHost()
        h.dispatch(RubspreadEvent.Assess(1000, 800, 800, 600, 30, 1000L))
        assertEquals(RubspreadStage.Ready, h.stage)
        assertEquals(SpreadKind.Covered, h.state.kind)
        assertEquals(false, h.state.needsNewPaper)
        assertEquals(20, h.state.coveredLines)
        assertEquals(0, h.state.gapWidth)
        assertEquals(0, h.state.gapHeight)
        assertEquals(200, h.state.spareWidth)
        assertEquals(200, h.state.spareHeight)
    }

    @Test
    fun `width short degrades with width gap`() {
        val h = RubspreadHost()
        h.dispatch(RubspreadEvent.Assess(700, 800, 800, 600, 30, 1000L))
        assertEquals(RubspreadStage.Degraded, h.stage)
        assertEquals(SpreadKind.Partial, h.state.kind)
        assertEquals(true, h.state.needsNewPaper)
        assertEquals(100, h.state.gapWidth)
        assertEquals(0, h.state.gapHeight)
        assertEquals(0, h.state.spareWidth)
        assertEquals(200, h.state.spareHeight)
    }

    @Test
    fun `height short degrades with height gap`() {
        val h = RubspreadHost()
        h.dispatch(RubspreadEvent.Assess(1000, 500, 800, 600, 30, 1000L))
        assertEquals(RubspreadStage.Degraded, h.stage)
        assertEquals(100, h.state.gapHeight)
        assertEquals(200, h.state.spareWidth)
        assertEquals(0, h.state.spareHeight)
    }

    @Test
    fun `both axes short reports both gaps`() {
        val h = RubspreadHost()
        h.dispatch(RubspreadEvent.Assess(700, 500, 800, 600, 30, 1000L))
        assertEquals(RubspreadStage.Degraded, h.stage)
        assertEquals(100, h.state.gapWidth)
        assertEquals(100, h.state.gapHeight)
        assertEquals(0, h.state.spareWidth)
        assertEquals(0, h.state.spareHeight)
    }

    @Test
    fun `stone zero width yields empty`() {
        val h = RubspreadHost()
        h.dispatch(RubspreadEvent.Assess(1000, 800, 0, 600, 30, 1000L))
        assertEquals(RubspreadStage.Empty, h.stage)
        assertEquals(SpreadKind.StoneEmpty, h.state.kind)
        assertEquals("spread.empty.stone_zero", h.state.messageKey)
        assertEquals(0, h.state.coveredLines)
    }

    @Test
    fun `stone zero height yields empty`() {
        val h = RubspreadHost()
        h.dispatch(RubspreadEvent.Assess(1000, 800, 800, 0, 30, 1000L))
        assertEquals(RubspreadStage.Empty, h.stage)
        assertEquals("spread.empty.stone_zero", h.state.messageKey)
        assertEquals(SpreadMark.STONE_EMPTY, h.lastMark)
    }

    @Test
    fun `negative paper width fails`() {
        val h = RubspreadHost()
        h.dispatch(RubspreadEvent.Assess(-1, 800, 800, 600, 30, 1000L))
        assertEquals(RubspreadStage.Failed, h.stage)
        assertTrue(h.reason.isNotEmpty())
        assertEquals(1, h.stats.rejectedCount)
    }

    @Test
    fun `negative stone height fails`() {
        val h = RubspreadHost()
        h.dispatch(RubspreadEvent.Assess(1000, 800, 800, -6, 30, 1000L))
        assertEquals(RubspreadStage.Failed, h.stage)
        assertEquals(SpreadMark.FAILED, h.lastMark)
    }

    @Test
    fun `line height zero fails division guard`() {
        val h = RubspreadHost()
        h.dispatch(RubspreadEvent.Assess(1000, 800, 800, 600, 0, 1000L))
        assertEquals(RubspreadStage.Failed, h.stage)
        assertEquals(SpreadMark.FAILED, h.lastMark)
    }

    @Test
    fun `negative line height fails`() {
        val h = RubspreadHost()
        h.dispatch(RubspreadEvent.Assess(1000, 800, 800, 600, -3, 1000L))
        assertEquals(RubspreadStage.Failed, h.stage)
    }

    @Test
    fun `exact equal dimensions leaves zero margins`() {
        val h = RubspreadHost()
        h.dispatch(RubspreadEvent.Assess(800, 600, 800, 600, 30, 1000L))
        assertEquals(RubspreadStage.Ready, h.stage)
        assertEquals(0, h.state.gapWidth)
        assertEquals(0, h.state.gapHeight)
        assertEquals(0, h.state.spareWidth)
        assertEquals(0, h.state.spareHeight)
    }

    @Test
    fun `covered lines floor integer division`() {
        val h = RubspreadHost()
        h.dispatch(RubspreadEvent.Assess(1000, 800, 800, 601, 30, 1000L))
        assertEquals(20, h.state.coveredLines)
    }

    @Test
    fun `degraded suggestion concrete`() {
        val h = RubspreadHost()
        h.dispatch(RubspreadEvent.Assess(700, 500, 800, 600, 30, 1000L))
        assertTrue(h.state.suggestion.startsWith("纸幅不足"))
    }

    @Test
    fun `reset returns to ready zeros`() {
        val h = RubspreadHost()
        h.dispatch(RubspreadEvent.Assess(700, 500, 800, 600, 30, 1000L))
        h.dispatch(RubspreadEvent.Reset)
        assertEquals(RubspreadStage.Ready, h.stage)
        assertEquals(SpreadKind.Covered, h.state.kind)
        assertEquals(0L, h.state.nowMs)
        assertEquals(0, h.state.coveredLines)
    }

    @Test
    fun `degraded stat increments and snapshot baseline zeros`() {
        val h = RubspreadHost()
        h.dispatch(RubspreadEvent.Assess(700, 500, 800, 600, 30, 1000L))
        assertEquals(1, h.stats.degradedCount)
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertTrue(RubspreadStats.Empty.snapshot().values.all { it == 0 })
    }

    @Test
    fun `failed host rejects following dispatch`() {
        val h = RubspreadHost()
        h.dispatch(RubspreadEvent.Assess(-1, 800, 800, 600, 30, 1000L))
        h.dispatch(RubspreadEvent.Assess(1000, 800, 800, 600, 30, 2000L))
        assertEquals(RubspreadStage.Failed, h.stage)
        assertEquals(SpreadMark.REJECTED, h.lastMark)
        assertEquals(2, h.stats.rejectedCount)
    }

    @Test
    fun `empty suggestion concrete`() {
        val h = RubspreadHost()
        h.dispatch(RubspreadEvent.Assess(1000, 800, 0, 600, 30, 1000L))
        assertTrue(h.state.suggestion.startsWith("碑面尺寸为零"))
    }

    @Test
    fun `ready suggestion concrete`() {
        val h = RubspreadHost()
        h.dispatch(RubspreadEvent.Assess(1000, 800, 800, 600, 30, 1000L))
        assertTrue(h.state.suggestion.startsWith("纸幅全幅盖住"))
    }
}
