package io.legado.app.core.host.readingribbon

import io.legado.app.core.host.readingribbon.RibbonEvent
import io.legado.app.core.host.readingribbon.RibbonMark
import io.legado.app.core.host.readingribbon.RibbonStage
import io.legado.app.core.host.readingribbon.ReadingribbonHost
import io.legado.app.core.host.readingribbon.ReadingribbonStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 丝带书签状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ReadingribbonHostTest {

    private val eps: Float = 1e-4f

    private fun hostWith(progress: Float): ReadingribbonHost {
        val h = ReadingribbonHost()
        h.dispatch(RibbonEvent.SetProgress(progress))
        return h
    }

    @Test
    fun `first progress lands ready with derived geometry`() {
        val h = hostWith(0.5f)
        assertEquals(RibbonStage.Ready, h.stage)
        assertEquals(0.5f, h.state.spec.progress, eps)
        assertEquals(120f, h.state.spec.lengthDp, eps)
        assertEquals(0.5f, h.state.spec.knot, eps)
        assertEquals(RibbonMark.PLAIN, h.lastMark)
    }

    @Test
    fun `progress above one clamps to top edge`() {
        val h = hostWith(1.4f)
        assertEquals(RibbonStage.Degraded, h.stage)
        assertEquals(1f, h.state.spec.progress, eps)
        assertEquals(200f, h.state.spec.lengthDp, eps)
        assertEquals(0.95f, h.state.spec.knot, eps)
        assertEquals(RibbonMark.CLAMPED, h.lastMark)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `progress below zero clamps to bottom edge`() {
        val h = hostWith(-0.2f)
        assertEquals(0f, h.state.spec.progress, eps)
        assertEquals(40f, h.state.spec.lengthDp, eps)
        assertEquals(0.05f, h.state.spec.knot, eps)
        assertEquals(RibbonMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `regression progress rejected and unchanged`() {
        val h = hostWith(0.6f)
        val before = h.state
        h.dispatch(RibbonEvent.SetProgress(0.3f))
        assertEquals(RibbonMark.REJECTED, h.lastMark)
        assertEquals(before, h.state)
        assertEquals(1, h.stats.rejectedCount)
    }

    @Test
    fun `invalid color falls back to vermilion`() {
        val h = hostWith(0.4f)
        h.dispatch(RibbonEvent.SetColor("紫"))
        assertEquals("朱", h.state.colorKind)
        assertEquals(RibbonMark.INVALID, h.lastMark)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `valid color retained`() {
        val h = hostWith(0.4f)
        h.dispatch(RibbonEvent.SetColor("靛"))
        assertEquals("靛", h.state.colorKind)
        assertEquals(RibbonMark.PLAIN, h.lastMark)
    }

    @Test
    fun `empty before progress set`() {
        val h = ReadingribbonHost()
        assertEquals(RibbonStage.Empty, h.stage)
        assertEquals(0f, h.state.spec.progress, eps)
        assertEquals("朱", h.state.colorKind)
    }

    @Test
    fun `nan progress fails without producing nan geometry`() {
        val h = ReadingribbonHost()
        h.dispatch(RibbonEvent.SetProgress(Float.NaN))
        assertEquals(RibbonStage.Failed, h.stage)
        assertTrue(h.reason != null)
        assertFalse(h.state.spec.progress.isNaN())
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `valid progress after failure recovers from failed`() {
        val h = ReadingribbonHost()
        h.dispatch(RibbonEvent.SetProgress(Float.NaN))
        assertEquals(RibbonStage.Failed, h.stage)
        h.dispatch(RibbonEvent.SetProgress(0.5f))
        assertEquals(RibbonStage.Ready, h.stage)
        assertEquals(0.5f, h.state.spec.progress, eps)
    }

    @Test
    fun `color event keeps failed state downgrade blocked`() {
        val h = ReadingribbonHost()
        h.dispatch(RibbonEvent.SetProgress(Float.POSITIVE_INFINITY))
        h.dispatch(RibbonEvent.SetColor("靛"))
        assertEquals(RibbonStage.Failed, h.stage)
        assertEquals("靛", h.state.colorKind)
    }

    @Test
    fun `infinite progress fails`() {
        val h = ReadingribbonHost()
        h.dispatch(RibbonEvent.SetProgress(Float.POSITIVE_INFINITY))
        assertEquals(RibbonStage.Failed, h.stage)
        assertTrue(h.reason != null)
    }

    @Test
    fun `reset returns sentinel and keeps stats`() {
        val h = hostWith(0.5f)
        h.dispatch(RibbonEvent.SetColor("墨"))
        h.dispatch(RibbonEvent.Reset)
        assertEquals(RibbonStage.Empty, h.stage)
        assertEquals(0f, h.state.spec.progress, eps)
        assertEquals(40f, h.state.spec.lengthDp, eps)
        assertEquals("朱", h.state.colorKind)
        // 入口统一把 Reset 也计入 eventTotal（进度、配色、复位共 3 条）；Reset 不计成功，
        // successCount 只含进度、配色两条合规事件，故 eventTotal=3、successCount=2。
        assertEquals(3, h.stats.eventTotal)
        assertEquals(2, h.stats.successCount)
    }

    @Test
    fun `color chosen before progress persists after progress set`() {
        val h = ReadingribbonHost()
        h.dispatch(RibbonEvent.SetColor("金"))
        h.dispatch(RibbonEvent.SetProgress(0.25f))
        assertEquals("金", h.state.colorKind)
        assertEquals(RibbonStage.Ready, h.stage)
    }

    @Test
    fun `snapshot carries counters and empty baseline zero`() {
        val h = hostWith(1.4f)
        h.dispatch(RibbonEvent.SetColor("紫"))
        h.dispatch(RibbonEvent.SetProgress(0.3f))
        val snap = h.stats.snapshot()
        assertEquals(3, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["invalidCount"])
        assertEquals(1, snap["rejectedCount"])
        val empty = ReadingribbonStats.Empty.snapshot()
        assertTrue(empty.values.all { it == 0 })
    }

    @Test
    fun `forward progress after first accepted updates spec`() {
        val h = hostWith(0.3f)
        h.dispatch(RibbonEvent.SetProgress(0.8f))
        assertEquals(0.8f, h.state.spec.progress, eps)
        assertEquals(168f, h.state.spec.lengthDp, eps)
        assertEquals(0.8f, h.state.spec.knot, eps)
        assertEquals(RibbonMark.PLAIN, h.lastMark)
    }

    @Test
    fun `knot clamps away from top and bottom edges`() {
        val low = hostWith(0.02f)
        assertEquals(0.05f, low.state.spec.knot, eps)
        val high = hostWith(0.99f)
        assertEquals(0.95f, high.state.spec.knot, eps)
    }

    // 主路径：设进度 + 换配色两条合规事件各计一次成功，successCount=2。
    @Test
    fun `success count accumulates on accepted events`() {
        val h = ReadingribbonHost()
        h.dispatch(RibbonEvent.SetProgress(0.5f))
        h.dispatch(RibbonEvent.SetColor("墨"))
        assertEquals(2, h.stats.successCount)
    }

    // 边界：进度 0.25 在打结区间内，带长 = 40 + 0.25×160 = 80，打结位置随进度取 0.25。
    @Test
    fun `quarter progress derives quarter geometry`() {
        val h = ReadingribbonHost()
        h.dispatch(RibbonEvent.SetProgress(0.25f))
        assertEquals(0.25f, h.state.spec.progress, eps)
        assertEquals(80f, h.state.spec.lengthDp, eps)
        assertEquals(0.25f, h.state.spec.knot, eps)
    }
}
