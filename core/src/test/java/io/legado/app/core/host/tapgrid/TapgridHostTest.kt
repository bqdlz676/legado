package io.legado.app.core.host.tapgrid

import io.legado.app.core.host.tapgrid.TapgridAction
import io.legado.app.core.host.tapgrid.TapgridCol
import io.legado.app.core.host.tapgrid.TapgridEvent
import io.legado.app.core.host.tapgrid.TapgridHost
import io.legado.app.core.host.tapgrid.TapgridMark
import io.legado.app.core.host.tapgrid.TapgridRow
import io.legado.app.core.host.tapgrid.TapgridStage
import io.legado.app.core.host.tapgrid.TapgridZone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 九宫分区单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 * 夹具可视区 1080 × 1920，默认边缘容差 12 px。
 */
class TapgridHostTest {

    private fun host() = TapgridHost()

    @Test
    fun `initial snapshot is empty and outside`() {
        val h = host()
        assertFalse(h.state.inside)
        assertEquals(TapgridStage.Empty, h.stage)
        assertEquals(0, h.stats.eventTotal)
    }

    @Test
    fun `left middle tap resolves prev page`() {
        val h = host()
        h.hit(100, 960, 1080, 1920, 0L)
        assertEquals(TapgridZone.LEFT_MIDDLE, h.state.zone)
        assertEquals(TapgridCol.LEFT, h.state.col)
        assertEquals(TapgridRow.MIDDLE, h.state.row)
        assertEquals(TapgridAction.PREV_PAGE, h.state.action)
        assertEquals(TapgridStage.Ready, h.stage)
    }

    @Test
    fun `right middle tap resolves next page`() {
        val h = host()
        h.hit(980, 960, 1080, 1920, 0L)
        assertEquals(TapgridZone.RIGHT_MIDDLE, h.state.zone)
        assertEquals(TapgridAction.NEXT_PAGE, h.state.action)
    }

    @Test
    fun `center middle tap opens menu`() {
        val h = host()
        h.hit(540, 960, 1080, 1920, 0L)
        assertEquals(TapgridZone.CENTER_MIDDLE, h.state.zone)
        assertEquals(TapgridAction.OPEN_MENU, h.state.action)
    }

    @Test
    fun `center top tap adds bookmark`() {
        val h = host()
        h.hit(540, 100, 1080, 1920, 0L)
        assertEquals(TapgridZone.CENTER_TOP, h.state.zone)
        assertEquals(TapgridAction.ADD_BOOKMARK, h.state.action)
    }

    @Test
    fun `center bottom tap shows progress`() {
        val h = host()
        h.hit(540, 1800, 1080, 1920, 0L)
        assertEquals(TapgridZone.CENTER_BOTTOM, h.state.zone)
        assertEquals(TapgridAction.SHOW_PROGRESS, h.state.action)
    }

    @Test
    fun `edge inset band on left marks edge`() {
        val h = host()
        h.hit(5, 960, 1080, 1920, 0L)
        assertEquals(TapgridCol.LEFT, h.state.col)
        assertEquals(TapgridMark.EDGE, h.lastMark)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `thirds boundary x equals third lands center`() {
        val h = host()
        h.hit(360, 960, 1080, 1920, 0L)
        assertEquals(TapgridCol.CENTER, h.state.col)
    }

    @Test
    fun `thirds boundary y equals third lands middle`() {
        val h = host()
        h.hit(540, 640, 1080, 1920, 0L)
        assertEquals(TapgridRow.MIDDLE, h.state.row)
    }

    @Test
    fun `out of bounds x rejects and degrades`() {
        val h = host()
        h.hit(1080, 960, 1080, 1920, 0L)
        assertEquals(TapgridMark.MISS, h.lastMark)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(TapgridStage.Degraded, h.stage)
    }

    @Test
    fun `non positive view size fails invalid`() {
        val h = host()
        h.hit(10, 10, 0, 1920, 0L)
        assertEquals(TapgridMark.INVALID, h.lastMark)
        assertEquals(1, h.stats.invalidCount)
        assertEquals(TapgridStage.Failed, h.stage)
    }

    @Test
    fun `negative hit time fails invalid`() {
        val h = host()
        h.hit(10, 10, 1080, 1920, -1L)
        assertEquals(TapgridMark.INVALID, h.lastMark)
        assertEquals(TapgridStage.Failed, h.stage)
    }

    @Test
    fun `negative inset configure fails invalid`() {
        val h = host()
        h.configure(-1)
        assertEquals(TapgridMark.INVALID, h.lastMark)
        assertEquals(TapgridStage.Failed, h.stage)
    }

    @Test
    fun `reset returns to empty snapshot`() {
        val h = host()
        h.hit(100, 100, 1080, 1920, 0L)
        h.dispatch(TapgridEvent.Reset)
        assertFalse(h.state.inside)
        assertEquals(TapgridStage.Empty, h.stage)
        // Reset 只复位快照与状态，累计 finishedCount 不清，留存 1。
        assertEquals(1, h.stats.finishedCount)
    }

    // 主路径：坐标原点 0,0 等号合法入排，贴左上容差带归左上区。
    @Test
    fun `origin zero coordinates accepted lower bound`() {
        val h = host()
        h.hit(0, 0, 1080, 1920, 0L)
        assertTrue(h.state.inside)
        assertEquals(TapgridZone.LEFT_TOP, h.state.zone)
    }

    // 边界：x 压在右三分界 720 等号，归右列，不归中栏。
    @Test
    fun `thirds boundary two thirds lands right`() {
        val h = host()
        h.hit(720, 960, 1080, 1920, 0L)
        assertEquals(TapgridCol.RIGHT, h.state.col)
    }
}
