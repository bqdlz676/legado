package io.legado.app.core.host.highlightmerge

import io.legado.app.core.host.highlightmerge.HighlightMark
import io.legado.app.core.host.highlightmerge.HighlightmergeHost
import io.legado.app.core.host.highlightmerge.MergeEvent
import io.legado.app.core.host.highlightmerge.MergeStage
import io.legado.app.core.host.highlightmerge.MergeVerdict
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 高亮合并单测：正例（重叠归并、外层取界、标注累加）/ 边界（首尾相接、正间隙、跨段）/
 * 非法（起点止点倒置、负段落、负起点、空 id）三类齐，断言均为具体值。
 */
class HighlightmergeHostTest {

    private fun host() = HighlightmergeHost()

    private fun mark(id: String, paragraph: Int, start: Int, end: Int) =
        HighlightMark(id = id, paragraphIndex = paragraph, start = start, end = end, note = null)

    @Test
    fun `ready keeps single highlight bounds`() {
        val h = host()
        h.dispatch(MergeEvent.DataReady(listOf(mark("h1", 0, 10, 30))))
        assertEquals(MergeStage.Ready, h.stage)
        assertEquals(1, h.state.spans.size)
        assertEquals(10, h.state.spans.single().start)
        assertEquals(30, h.state.spans.single().end)
        assertEquals(1, h.state.spans.single().markCount)
    }

    @Test
    fun `overlapping two merge with outer bounds and count two`() {
        val h = host()
        h.dispatch(MergeEvent.DataReady(listOf(mark("h1", 0, 10, 30), mark("h2", 0, 20, 40))))
        assertEquals(MergeStage.Degraded, h.stage)
        assertEquals(1, h.state.spans.size)
        assertEquals(10, h.state.spans.single().start)
        assertEquals(40, h.state.spans.single().end)
        assertEquals(2, h.state.spans.single().markCount)
        assertEquals(1, h.stats.absorbedCount)
    }

    @Test
    fun `fully contained interval keeps outer bounds`() {
        val h = host()
        h.dispatch(MergeEvent.DataReady(listOf(mark("outer", 0, 0, 100), mark("inner", 0, 20, 30))))
        val span = h.state.spans.single()
        assertEquals(0, span.start)
        assertEquals(100, span.end)
        assertEquals(2, span.markCount)
    }

    @Test
    fun `touching adjacent intervals merge`() {
        val h = host()
        h.dispatch(MergeEvent.DataReady(listOf(mark("h1", 0, 0, 10), mark("h2", 0, 10, 20))))
        assertEquals(1, h.state.spans.size)
        assertEquals(0, h.state.spans.single().start)
        assertEquals(20, h.state.spans.single().end)
        assertEquals(2, h.state.spans.single().markCount)
    }

    @Test
    fun `positive gap stays two spans`() {
        val h = host()
        h.dispatch(MergeEvent.DataReady(listOf(mark("h1", 0, 0, 10), mark("h2", 0, 12, 20))))
        assertEquals(2, h.state.spans.size)
        assertEquals(0, h.stats.absorbedCount)
    }

    @Test
    fun `different paragraphs never merge`() {
        val h = host()
        h.dispatch(MergeEvent.DataReady(listOf(mark("h1", 0, 0, 10), mark("h2", 1, 5, 15))))
        assertEquals(2, h.state.spans.size)
        assertEquals(0, h.stats.absorbedCount)
    }

    @Test
    fun `invalid start equal end dropped`() {
        val h = host()
        h.dispatch(MergeEvent.DataReady(listOf(mark("h1", 0, 10, 10))))
        assertEquals(MergeStage.Empty, h.stage)
        assertEquals(1, h.stats.invalidCount)
        assertTrue(h.state.spans.isEmpty())
    }

    @Test
    fun `invalid reversed interval dropped`() {
        val h = host()
        h.dispatch(MergeEvent.DataReady(listOf(mark("h1", 0, 20, 10))))
        assertEquals(1, h.stats.invalidCount)
        assertTrue(h.state.spans.isEmpty())
    }

    @Test
    fun `invalid negative paragraph dropped`() {
        val h = host()
        h.dispatch(MergeEvent.DataReady(listOf(mark("h1", -1, 0, 10))))
        assertEquals(1, h.stats.invalidCount)
        assertTrue(h.state.spans.isEmpty())
    }

    @Test
    fun `invalid negative start dropped`() {
        val h = host()
        h.dispatch(MergeEvent.DataReady(listOf(mark("h1", 0, -3, 10))))
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `blank id dropped invalid`() {
        val h = host()
        h.dispatch(MergeEvent.DataReady(listOf(mark("  ", 0, 0, 10), mark("h2", 0, 0, 10))))
        assertEquals(1, h.stats.invalidCount)
        assertEquals(1, h.state.spans.size)
        assertEquals(MergeVerdict.INVALID, h.lastMark)
    }

    @Test
    fun `empty input settles empty`() {
        val h = host()
        h.dispatch(MergeEvent.DataReady(emptyList()))
        assertEquals(MergeStage.Empty, h.stage)
        assertTrue(h.state.spans.isEmpty())
    }

    @Test
    fun `data missing settles failed with reason`() {
        val h = host()
        h.dispatch(MergeEvent.DataMissing("highlights offline"))
        assertEquals(MergeStage.Failed, h.stage)
        assertEquals("highlights offline", h.reason)
        assertEquals(MergeVerdict.INVALID, h.lastMark)
    }

    @Test
    fun `reset clears spans`() {
        val h = host()
        h.dispatch(MergeEvent.DataReady(listOf(mark("h1", 0, 0, 10), mark("h2", 0, 5, 15))))
        h.dispatch(MergeEvent.Reset)
        assertEquals(MergeStage.Empty, h.stage)
        assertTrue(h.state.spans.isEmpty())
    }

    @Test
    fun `source ids sorted in merged span`() {
        val h = host()
        h.dispatch(MergeEvent.DataReady(listOf(mark("b", 0, 0, 10), mark("a", 0, 5, 15))))
        assertEquals(listOf("a", "b"), h.state.spans.single().sourceIds)
    }

    @Test
    fun `three overlapping chain merges into one count three`() {
        val h = host()
        h.dispatch(MergeEvent.DataReady(listOf(mark("c", 0, 40, 60), mark("a", 0, 0, 20), mark("b", 0, 15, 45))))
        assertEquals(1, h.state.spans.size)
        assertEquals(3, h.state.spans.single().markCount)
        assertEquals(0, h.state.spans.single().start)
        assertEquals(60, h.state.spans.single().end)
    }

    @Test
    fun `spans sorted by paragraph then start`() {
        val h = host()
        h.dispatch(MergeEvent.DataReady(listOf(mark("c", 2, 40, 50), mark("a", 0, 30, 40), mark("b", 0, 10, 20))))
        val order = h.state.spans.map { it.paragraphIndex to it.start }
        assertEquals(listOf(0 to 10, 0 to 30, 2 to 40), order)
    }

    // 对账 · 累计计数：一轮重叠归并后吸收数、合并区间数与剩余区间数回查。
    @Test
    fun `tally merged span absorbed and span counts`() {
        val h = host()
        h.dispatch(MergeEvent.DataReady(listOf(mark("h1", 0, 10, 30), mark("h2", 0, 20, 40))))
        assertEquals(1, h.stats.eventTotal)
        assertEquals(1, h.stats.mergedSpanCount)
        assertEquals(1, h.stats.absorbedCount)
        assertEquals(1, h.stats.spanCount)
    }

    // 对账 · 复位不清累计：事件数只增；快照五键齐备。
    @Test
    fun `reset keeps cumulative stats and snapshot keys`() {
        val h = host()
        h.dispatch(MergeEvent.DataReady(listOf(mark("h1", 0, 10, 30), mark("h2", 0, 20, 40))))
        h.dispatch(MergeEvent.Reset)
        assertEquals(2, h.stats.eventTotal)
        assertEquals(1, h.stats.absorbedCount)
        assertEquals(setOf("eventTotal", "invalidCount", "mergedSpanCount", "absorbedCount", "spanCount"), h.stats.snapshot().keys)
    }
}
