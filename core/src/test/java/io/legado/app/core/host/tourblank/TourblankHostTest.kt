package io.legado.app.core.host.tourblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * tourblank 引导空态裁决纯 JVM 单测。
 *
 * 判据回源 W752：无引导 / 已完成 / 目标未挂载三类各出固定文案键与建议，
 * 未挂载缺标识非法，其余类别忽略目标标识，复位清空，统计快照键名固定。
 */
class TourblankHostTest {

    private fun hostWith(kind: TourblankKind = TourblankKind.None, targetId: String? = null): TourblankHost {
        val host = TourblankHost()
        host.accept(TourblankEvent.Evaluate(kind, targetId))
        return host
    }

    // 正例 · 无引导：文案键与建议短语固定，不落目标标识。
    @Test
    fun `none maps to none copy key and suggestion`() {
        val host = hostWith()
        val state = host.state()
        assertEquals("tour.blank.none", state.copyKey)
        assertEquals("去书架选一本开始阅读", state.suggestion)
        assertNull(state.targetId)
        assertTrue(state.evaluated)
        assertEquals(TourblankStage.Ready, host.stage())
        assertEquals(1, host.stats().none)
    }

    // 正例 · 已完成：对应完成文案键与建议。
    @Test
    fun `completed maps to completed copy key and suggestion`() {
        val host = hostWith(TourblankKind.Completed)
        assertEquals("tour.blank.completed", host.state().copyKey)
        assertEquals("可在设置中重新查看引导", host.state().suggestion)
        assertEquals(1, host.stats().completed)
    }

    // 正例 · 目标未挂载：带目标标识，呈降级态。
    @Test
    fun `unmounted retains target id and degrades`() {
        val host = hostWith(TourblankKind.Unmounted, "shelf_row_3")
        val state = host.state()
        assertEquals("tour.blank.unmounted", state.copyKey)
        assertEquals("目标控件尚未挂载，稍后重试", state.suggestion)
        assertEquals("shelf_row_3", state.targetId)
        assertEquals(TourblankStage.Degraded, host.stage())
        assertEquals(1, host.stats().unmounted)
    }

    // 非法 · 未挂载缺目标标识：整次驳回，快照保持初始。
    @Test
    fun `unmounted missing target id rejected invalid`() {
        val host = TourblankHost()
        val result = host.accept(TourblankEvent.Evaluate(TourblankKind.Unmounted, null))
        assertEquals(TourblankMark.INVALID, result.mark)
        assertFalse(host.state().evaluated)
        assertEquals(1, host.stats().invalid)
    }

    // 非法 · 未挂载标识为空白串：同样驳回。
    @Test
    fun `unmounted blank target id rejected invalid`() {
        val host = TourblankHost()
        val result = host.accept(TourblankEvent.Evaluate(TourblankKind.Unmounted, "   "))
        assertEquals(TourblankMark.INVALID, result.mark)
        assertNull(host.state().kind)
    }

    // 正例 · 无引导类别即使传入标识也不落快照。
    @Test
    fun `none ignores supplied target id`() {
        val host = hostWith(TourblankKind.None, "ignore_me")
        assertNull(host.state().targetId)
    }

    // 失败 · 非法输入后进入 Failed。
    @Test
    fun `invalid evaluation enters failed stage`() {
        val host = TourblankHost()
        host.accept(TourblankEvent.Evaluate(TourblankKind.Unmounted, null))
        assertEquals(TourblankStage.Failed, host.stage())
    }

    // 正例 · Reset 回到未评估初始态；累计统计不清零。
    @Test
    fun `reset clears evaluation while stats retained`() {
        val host = hostWith()
        host.accept(TourblankEvent.Reset)
        assertFalse(host.state().evaluated)
        assertNull(host.state().kind)
        assertEquals(TourblankStage.Empty, host.stage())
        assertTrue(host.stats().events >= 2)
    }

    // 正例 · 复评切换类别：文案键与标识随之更新。
    @Test
    fun `reevaluate switches kind and copy key`() {
        val host = hostWith(TourblankKind.None)
        host.accept(TourblankEvent.Evaluate(TourblankKind.Unmounted, "nav_tab"))
        assertEquals(TourblankKind.Unmounted, host.state().kind)
        assertEquals("tour.blank.unmounted", host.state().copyKey)
        assertEquals("nav_tab", host.state().targetId)
    }

    // 边界 · 未挂载标识前后空白被裁掉后落快照。
    @Test
    fun `unmounted target id trimmed before stored`() {
        val host = hostWith(TourblankKind.Unmounted, "  shelf_cover  ")
        assertEquals("shelf_cover", host.state().targetId)
    }

    // 正例 · 已完成类别忽略传入标识。
    @Test
    fun `completed ignores supplied target id`() {
        val host = hostWith(TourblankKind.Completed, "drop_me")
        assertNull(host.state().targetId)
    }

    // 对账 · 统计快照键名固定；Empty 基线与实测快照不同对象。
    @Test
    fun `stats snapshot keys and empty baseline distinct`() {
        val host = hostWith()
        val stats = host.stats()
        assertFalse(TourblankStats.Empty === stats)
        assertFalse(stats.snapshot().containsKey("copyKey"))
        assertTrue(stats.snapshot().containsKey("unmounted"))
        assertEquals(0, TourblankStats.Empty.snapshot()["completed"])
    }

    // 边界 · 初始态未评估：文案键为空，类别为 null。
    @Test
    fun `initial state unevaluated with empty copy`() {
        val host = TourblankHost()
        assertFalse(host.state().evaluated)
        assertEquals("", host.state().copyKey)
        assertNull(host.state().kind)
        assertEquals(TourblankStage.Empty, host.stage())
    }
}
