package io.legado.app.core.host.tagblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 空态诊断单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class TagblankHostTest {

    @Test
    fun `fresh host starts empty with none kind`() {
        val h = TagblankHost()
        assertEquals(BlankStage.Empty, h.stage)
        assertEquals(BlankKind.None, h.state.kind)
        assertEquals(0, h.state.reportCount)
    }

    @Test
    fun `complete input reports ready ok`() {
        val h = TagblankHost()
        h.dispatch(BlankEvent.Diagnose(100, 20, 500, 1000L))
        assertEquals(BlankStage.Ready, h.stage)
        assertEquals(BlankKind.None, h.state.kind)
        assertEquals(TagblankHost.KEY_OK, h.state.copyKey)
        assertEquals(TagblankHost.SUG_NONE, h.state.suggestion)
        assertEquals(1, h.stats.successCount)
    }

    @Test
    fun `strip zero reports strip zero key and suggestion`() {
        val h = TagblankHost()
        h.dispatch(BlankEvent.Diagnose(0, 20, 500, 1000L))
        assertEquals(BlankStage.Empty, h.stage)
        assertEquals(BlankKind.StripZero, h.state.kind)
        assertEquals(TagblankHost.KEY_STRIP_ZERO, h.state.copyKey)
        assertEquals(TagblankHost.SUG_STRIP_ZERO, h.state.suggestion)
        assertEquals(1, h.stats.emptyCount)
    }

    @Test
    fun `height zero reports height invalid`() {
        val h = TagblankHost()
        h.dispatch(BlankEvent.Diagnose(100, 0, 500, 1000L))
        assertEquals(BlankKind.HeightInvalid, h.state.kind)
        assertEquals(TagblankHost.KEY_HEIGHT_INVALID, h.state.copyKey)
        assertEquals(TagblankHost.SUG_HEIGHT, h.state.suggestion)
    }

    @Test
    fun `negative height enters failed invalid`() {
        // 负整数拦截在字高判定之前（Host:98 先于 Host:152），负值先被拦成 Failed，走不到 HeightInvalid 分支。
        val h = TagblankHost()
        h.dispatch(BlankEvent.Diagnose(100, -2, 500, 1000L))
        assertEquals(BlankStage.Failed, h.stage)
        assertEquals(BlankMark.INVALID, h.lastMark)
        assertEquals(1, h.stats.failedCount)
    }

    @Test
    fun `adhesion zero reports adhesion zero`() {
        val h = TagblankHost()
        h.dispatch(BlankEvent.Diagnose(100, 20, 0, 1000L))
        assertEquals(BlankKind.AdhesionZero, h.state.kind)
        assertEquals(TagblankHost.KEY_ADHESION_ZERO, h.state.copyKey)
        assertEquals(TagblankHost.SUG_ADHESION, h.state.suggestion)
    }

    @Test
    fun `negative strip length enters failed`() {
        val h = TagblankHost()
        h.dispatch(BlankEvent.Diagnose(-1, 20, 500, 1000L))
        assertEquals(BlankStage.Failed, h.stage)
        assertEquals(1, h.stats.failedCount)
        assertEquals(BlankMark.INVALID, h.lastMark)
    }

    @Test
    fun `negative adhesion enters failed`() {
        val h = TagblankHost()
        h.dispatch(BlankEvent.Diagnose(100, 20, -1, 1000L))
        assertEquals(BlankStage.Failed, h.stage)
        assertTrue(h.reason.isNotEmpty())
    }

    @Test
    fun `recurring same kind degrades on third report`() {
        // 幂等只比对原始三元组（Host:104），三条粘力取 500/501/502 打破幂等，条长 0 均归 StripZero。
        val h = TagblankHost()
        h.dispatch(BlankEvent.Diagnose(0, 20, 500, 1000L))
        h.dispatch(BlankEvent.Diagnose(0, 20, 501, 1001L))
        assertEquals(BlankStage.Empty, h.stage)
        h.dispatch(BlankEvent.Diagnose(0, 20, 502, 1002L))
        assertEquals(BlankStage.Degraded, h.stage)
        assertEquals(BlankMark.RECURRING, h.lastMark)
        assertEquals(1, h.stats.degradedCount)
    }

    @Test
    fun `switching kind resets repeat count`() {
        val h = TagblankHost()
        h.dispatch(BlankEvent.Diagnose(0, 20, 500, 1000L))
        h.dispatch(BlankEvent.Diagnose(0, 20, 500, 1001L))
        h.dispatch(BlankEvent.Diagnose(100, 20, 500, 1002L))
        assertEquals(BlankKind.None, h.state.kind)
        assertEquals(1, h.state.reportCount)
        assertEquals(BlankStage.Ready, h.stage)
        assertEquals(1, h.stats.successCount)
    }

    @Test
    fun `reset keeps accumulated stats`() {
        val h = TagblankHost()
        h.dispatch(BlankEvent.Diagnose(0, 20, 500, 1000L))
        h.dispatch(BlankEvent.Reset)
        assertEquals(BlankStage.Empty, h.stage)
        assertEquals(BlankMark.RESET, h.lastMark)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `failed later events are rejected`() {
        val h = TagblankHost()
        h.dispatch(BlankEvent.Diagnose(-1, 20, 500, 1000L))
        h.dispatch(BlankEvent.Diagnose(100, 20, 500, 1001L))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(BlankMark.REJECTED, h.lastMark)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = TagblankHost()
        h.dispatch(BlankEvent.Diagnose(0, 20, 500, 1000L))
        h.dispatch(BlankEvent.Diagnose(0, 20, 501, 1001L))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(2, snap["emptyCount"])
        val emptySnap = TagblankStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `three copy keys are pairwise distinct`() {
        val keys = listOf(
            TagblankHost.KEY_STRIP_ZERO,
            TagblankHost.KEY_HEIGHT_INVALID,
            TagblankHost.KEY_ADHESION_ZERO,
        )
        assertEquals(3, keys.distinct().size)
    }

    @Test
    fun `precedence strip zero wins over height zero`() {
        val h = TagblankHost()
        h.dispatch(BlankEvent.Diagnose(0, 0, 500, 1000L))
        assertEquals(BlankKind.StripZero, h.state.kind)
    }

    @Test
    fun `report count increments per consecutive kind`() {
        // 两条粘力取 500/501 打破幂等，条长 0 均归 StripZero，复现计数 1→2。
        val h = TagblankHost()
        h.dispatch(BlankEvent.Diagnose(0, 20, 500, 1000L))
        assertEquals(1, h.state.reportCount)
        h.dispatch(BlankEvent.Diagnose(0, 20, 501, 1001L))
        assertEquals(2, h.state.reportCount)
    }

    // 合法区间下沿：条长/字高/粘力均为最小正整数 1，判定式 `length == 0`/`height <= 0`/`adhesion == 0`（Host:152-154）均不命中；
    // 手算：三项非零非负 → None，落 Ready。
    @Test
    fun `最小正整数规格 1 1 1 落 Ready`() {
        val h = TagblankHost()
        h.dispatch(BlankEvent.Diagnose(1, 1, 1, 1000L))
        assertEquals(BlankStage.Ready, h.stage)
        assertEquals(BlankKind.None, h.state.kind)
    }

    // 复现阈值边界：判定式 `repeatCount >= RECURRING_AT(3)`（Host:124），含端点；
    // 幂等判定只比对原始三元组（Host:104），故每条粘力取不同值以打破幂等；
    // 手算：条长 0 三条均归 StripZero，三元组逐项不同 → 复现计数 1/2/3，第三次转 Degraded，reportCount 恰为 3。
    @Test
    fun `第三次复现 reportCount 恰为阈值三`() {
        val h = TagblankHost()
        repeat(3) { i -> h.dispatch(BlankEvent.Diagnose(0, 20, 500 + i, 1000L + i)) }
        assertEquals(3, h.state.reportCount)
        assertEquals(BlankStage.Degraded, h.stage)
        assertEquals(BlankMark.RECURRING, h.lastMark)
    }
}
