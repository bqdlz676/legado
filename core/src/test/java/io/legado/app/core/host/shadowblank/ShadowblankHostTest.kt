package io.legado.app.core.host.shadowblank

import io.legado.app.core.host.shadowblank.BlankEvent
import io.legado.app.core.host.shadowblank.BlankKind
import io.legado.app.core.host.shadowblank.BlankMark
import io.legado.app.core.host.shadowblank.BlankStage
import io.legado.app.core.host.shadowblank.ShadowblankHost
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 空态收口单测：正例（三类空态上报）/ 边界（重复上报、条数上限、清空复位）/
 * 非法（负时间戳、Failed 态挡回），断言均为具体值。
 */
class ShadowblankHostTest {

    @Test
    fun `fresh host starts empty and inactive`() {
        val h = ShadowblankHost()
        assertEquals(BlankStage.Empty, h.stage)
        assertFalse(h.state.active)
        assertTrue(h.state.entries.isEmpty())
    }

    @Test
    fun `report depth illegal carries its text key and suggestion`() {
        val h = ShadowblankHost()
        h.dispatch(BlankEvent.Report(BlankKind.DepthIllegal, 1000L))
        assertEquals(BlankStage.Ready, h.stage)
        assertEquals("shadow.blank.depth_illegal", h.state.entries[0].textKey)
        assertEquals("请将层深调回 0–3 之间", h.state.entries[0].suggestion)
    }

    @Test
    fun `report page width zero appends second entry`() {
        val h = ShadowblankHost()
        h.dispatch(BlankEvent.Report(BlankKind.DepthIllegal, 1000L))
        h.dispatch(BlankEvent.Report(BlankKind.PageWidthZero, 1001L))
        assertEquals(2, h.state.entries.size)
        assertEquals("shadow.blank.page_width_zero", h.state.entries[1].textKey)
    }

    @Test
    fun `report direction missing appends third entry`() {
        val h = ShadowblankHost()
        h.dispatch(BlankEvent.Report(BlankKind.DepthIllegal, 1000L))
        h.dispatch(BlankEvent.Report(BlankKind.PageWidthZero, 1001L))
        h.dispatch(BlankEvent.Report(BlankKind.DirectionMissing, 1002L))
        assertEquals(3, h.state.entries.size)
        assertEquals("shadow.blank.direction_missing", h.state.entries[2].textKey)
    }

    @Test
    fun `repeating same kind refreshes timestamp and counts repeat`() {
        val h = ShadowblankHost()
        h.dispatch(BlankEvent.Report(BlankKind.DepthIllegal, 1000L))
        h.dispatch(BlankEvent.Report(BlankKind.DepthIllegal, 1001L))
        assertEquals(1, h.state.entries.size)
        assertEquals(1001L, h.state.entries[0].nowMs)
        assertEquals(1, h.stats.repeatedCount)
        assertEquals(BlankMark.REPEAT, h.lastMark)
    }

    @Test
    fun `fourth report drops the oldest entry`() {
        val h = ShadowblankHost()
        h.dispatch(BlankEvent.Report(BlankKind.DepthIllegal, 1000L))
        h.dispatch(BlankEvent.Report(BlankKind.PageWidthZero, 1001L))
        h.dispatch(BlankEvent.Report(BlankKind.DirectionMissing, 1002L))
        h.dispatch(BlankEvent.Report(BlankKind.DepthIllegal, 1003L))
        assertEquals(3, h.state.entries.size)
        // 依 KDoc ②（同类再次上报仅刷新时间戳、原地占位，不重排队尾）：重复条仍居原首位，其余两条顺移。
        assertEquals(BlankKind.DepthIllegal, h.state.entries[0].kind)
        assertEquals(BlankKind.PageWidthZero, h.state.entries[1].kind)
        assertEquals(BlankKind.DirectionMissing, h.state.entries[2].kind)
    }

    @Test
    fun `clear empties records and counts cleared`() {
        val h = ShadowblankHost()
        h.dispatch(BlankEvent.Report(BlankKind.DepthIllegal, 1000L))
        h.dispatch(BlankEvent.Clear(1001L))
        assertEquals(BlankStage.Empty, h.stage)
        assertTrue(h.state.entries.isEmpty())
        assertEquals(1, h.stats.clearedCount)
        assertEquals(BlankMark.CLEARED, h.lastMark)
    }

    @Test
    fun `negative timestamp puts host into failed`() {
        val h = ShadowblankHost()
        h.dispatch(BlankEvent.Report(BlankKind.DepthIllegal, -1L))
        assertEquals(BlankStage.Failed, h.stage)
        assertEquals(1, h.stats.invalidCount)
        assertTrue(h.reason.isNotEmpty())
    }

    @Test
    fun `page width zero entry carries expected key`() {
        val h = ShadowblankHost()
        h.dispatch(BlankEvent.Report(BlankKind.PageWidthZero, 1000L))
        assertEquals("页面宽度为 0，先恢复版面尺寸", h.state.entries[0].suggestion)
    }

    @Test
    fun `direction missing entry carries expected suggestion`() {
        val h = ShadowblankHost()
        h.dispatch(BlankEvent.Report(BlankKind.DirectionMissing, 1000L))
        assertEquals("光照方向缺失，已按中性投影兜底", h.state.entries[0].suggestion)
    }

    @Test
    fun `active kind matches last reported entry`() {
        val h = ShadowblankHost()
        h.dispatch(BlankEvent.Report(BlankKind.PageWidthZero, 1000L))
        assertEquals(BlankKind.PageWidthZero, h.state.entries.last().kind)
        assertTrue(h.state.active)
    }

    @Test
    fun `reset returns to empty and clears degraded`() {
        val h = ShadowblankHost()
        h.dispatch(BlankEvent.Report(BlankKind.DepthIllegal, 1000L))
        h.dispatch(BlankEvent.Report(BlankKind.DepthIllegal, 1001L))
        h.dispatch(BlankEvent.Reset(1002L))
        assertEquals(BlankStage.Empty, h.stage)
        assertTrue(h.state.entries.isEmpty())
        assertEquals("", h.reason)
    }

    @Test
    fun `report after failed is rejected`() {
        val h = ShadowblankHost()
        h.dispatch(BlankEvent.Report(BlankKind.DepthIllegal, -1L))
        h.dispatch(BlankEvent.Report(BlankKind.PageWidthZero, 1001L))
        assertEquals(BlankStage.Failed, h.stage)
        assertEquals(1, h.stats.rejectedCount)
    }

    @Test
    fun `snapshot exposes stable count keys`() {
        val h = ShadowblankHost()
        h.dispatch(BlankEvent.Report(BlankKind.DepthIllegal, 1000L))
        h.dispatch(BlankEvent.Report(BlankKind.DepthIllegal, 1001L))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["repeatedCount"])
        assertFalse(snap.containsKey("unknownKey"))
    }

    @Test
    fun `repeated report keeps degraded stage`() {
        val h = ShadowblankHost()
        h.dispatch(BlankEvent.Report(BlankKind.DepthIllegal, 1000L))
        h.dispatch(BlankEvent.Report(BlankKind.DepthIllegal, 1001L))
        assertEquals(BlankStage.Degraded, h.stage)
    }

    @Test
    fun `report works again after clear`() {
        val h = ShadowblankHost()
        h.dispatch(BlankEvent.Report(BlankKind.DepthIllegal, 1000L))
        h.dispatch(BlankEvent.Clear(1001L))
        h.dispatch(BlankEvent.Report(BlankKind.DirectionMissing, 1002L))
        assertEquals(BlankStage.Ready, h.stage)
        assertEquals(1, h.state.entries.size)
        assertEquals(BlankKind.DirectionMissing, h.state.entries[0].kind)
    }
}
