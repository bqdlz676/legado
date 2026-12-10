package io.legado.app.core.host.tocsearch

import io.legado.app.core.host.tocsearch.TocRow
import io.legado.app.core.host.tocsearch.TocSearchEvent
import io.legado.app.core.host.tocsearch.TocSearchHost
import io.legado.app.core.host.tocsearch.TocSearchMark
import io.legado.app.core.host.tocsearch.TocSearchStage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 目录搜索状态机单测：逐条对照派单 §2 判据，断言均为具体值——改坏行为即变红。
 */
class TocSearchHostTest {

    private fun host() = TocSearchHost()

    private fun sampleRows() = listOf(
        TocRow(0, "第一章 落花"),
        TocRow(1, "第二章 流水"),
        TocRow(2, "第三章 落花人"),
    )

    @Test
    fun `data ready rows lands ready`() {
        val h = host()
        h.dispatch(TocSearchEvent.DataReady(sampleRows()))
        assertEquals(TocSearchStage.Ready, h.stage)
        assertEquals(3, h.state.rows.size)
    }

    @Test
    fun `data ready empty lands empty`() {
        val h = host()
        h.dispatch(TocSearchEvent.DataReady(emptyList()))
        assertEquals(TocSearchStage.Empty, h.stage)
    }

    @Test
    fun `search matches case insensitive contains`() {
        val h = host()
        h.dispatch(TocSearchEvent.DataReady(sampleRows()))
        h.dispatch(TocSearchEvent.Search("落花"))
        assertEquals(listOf(0, 2), h.state.matched)
    }

    @Test
    fun `search keyword trimmed before matching`() {
        val h = host()
        h.dispatch(TocSearchEvent.DataReady(sampleRows()))
        h.dispatch(TocSearchEvent.Search("   流水   "))
        assertEquals(listOf(1), h.state.matched)
        assertEquals("流水", h.state.keyword)
    }

    @Test
    fun `empty keyword clears matched`() {
        val h = host()
        h.dispatch(TocSearchEvent.DataReady(sampleRows()))
        h.dispatch(TocSearchEvent.Search("落花"))
        h.dispatch(TocSearchEvent.Search("   "))
        assertTrue(h.state.matched.isEmpty())
        assertEquals(-1, h.state.cursor)
    }

    @Test
    fun `matched indexes reported ascending`() {
        val h = host()
        h.dispatch(
            TocSearchEvent.DataReady(
                listOf(
                    TocRow(5, "晚来风"),
                    TocRow(1, "落花"),
                    TocRow(3, "风满袖"),
                )
            )
        )
        h.dispatch(TocSearchEvent.Search("风"))
        assertEquals(listOf(3, 5), h.state.matched)
    }

    @Test
    fun `cursor starts at first hit`() {
        val h = host()
        h.dispatch(TocSearchEvent.DataReady(sampleRows()))
        h.dispatch(TocSearchEvent.Search("落花"))
        assertEquals(0, h.state.cursor)
    }

    @Test
    fun `next advances cursor`() {
        val h = host()
        h.dispatch(TocSearchEvent.DataReady(sampleRows()))
        h.dispatch(TocSearchEvent.Search("落花"))
        h.dispatch(TocSearchEvent.Next)
        assertEquals(1, h.state.cursor)
    }

    @Test
    fun `next wraps from end back to zero and counts wrapped`() {
        val h = host()
        h.dispatch(TocSearchEvent.DataReady(sampleRows()))
        h.dispatch(TocSearchEvent.Search("落花"))
        h.dispatch(TocSearchEvent.Next)
        h.dispatch(TocSearchEvent.Next)
        assertEquals(0, h.state.cursor)
        assertEquals(1, h.stats.wrappedCount)
        assertEquals(TocSearchMark.WRAPPED, h.lastMark)
    }

    @Test
    fun `prev wraps from zero back to last and counts wrapped`() {
        val h = host()
        h.dispatch(TocSearchEvent.DataReady(sampleRows()))
        h.dispatch(TocSearchEvent.Search("落花"))
        h.dispatch(TocSearchEvent.Prev)
        assertEquals(1, h.state.cursor)
        assertEquals(1, h.stats.wrappedCount)
    }

    @Test
    fun `next rejected when matched empty`() {
        val h = host()
        h.dispatch(TocSearchEvent.DataReady(sampleRows()))
        h.dispatch(TocSearchEvent.Next)
        assertEquals(TocSearchMark.REJECTED, h.lastMark)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(-1, h.state.cursor)
    }

    @Test
    fun `prev rejected when matched empty`() {
        val h = host()
        h.dispatch(TocSearchEvent.DataReady(sampleRows()))
        h.dispatch(TocSearchEvent.Prev)
        assertEquals(TocSearchMark.REJECTED, h.lastMark)
        assertEquals(1, h.stats.rejectedCount)
    }

    @Test
    fun `clear keeps rows but drops matched and cursor`() {
        val h = host()
        h.dispatch(TocSearchEvent.DataReady(sampleRows()))
        h.dispatch(TocSearchEvent.Search("落花"))
        h.dispatch(TocSearchEvent.Clear)
        assertEquals(3, h.state.rows.size)
        assertTrue(h.state.matched.isEmpty())
        assertEquals(-1, h.state.cursor)
    }

    @Test
    fun `reset returns initial snapshot`() {
        val h = host()
        h.dispatch(TocSearchEvent.DataReady(sampleRows()))
        h.dispatch(TocSearchEvent.Search("落花"))
        h.dispatch(TocSearchEvent.Reset)
        assertEquals(TocSearchStage.Empty, h.stage)
        assertTrue(h.state.rows.isEmpty())
        assertTrue(h.state.matched.isEmpty())
    }

    @Test
    fun `degraded stage after wrapped navigation`() {
        val h = host()
        h.dispatch(TocSearchEvent.DataReady(sampleRows()))
        h.dispatch(TocSearchEvent.Search("落花"))
        h.dispatch(TocSearchEvent.Next)
        h.dispatch(TocSearchEvent.Next)
        assertEquals(TocSearchStage.Degraded, h.stage)
    }

    @Test
    fun `stats snapshot exposes stable keys`() {
        val h = host()
        h.dispatch(TocSearchEvent.DataReady(sampleRows()))
        h.dispatch(TocSearchEvent.Search("落花"))
        h.dispatch(TocSearchEvent.Next)
        val snap = h.stats.snapshot()
        assertEquals(3, snap["eventTotal"])
        // 「落花」命中 row0、row2 共 2 条。
        assertEquals(2, snap["hitCount"])
        assertEquals(0, snap["rejectedCount"])
        assertEquals(0, snap["wrappedCount"])
    }

    // 主路径：单条命中时游标落首条（即末条）下标 0。
    @Test
    fun `single hit lands cursor at zero`() {
        val h = host()
        h.dispatch(TocSearchEvent.DataReady(sampleRows()))
        h.dispatch(TocSearchEvent.Search("流水"))
        assertEquals(listOf(1), h.state.matched)
        assertEquals(0, h.state.cursor)
    }

    // 边界：单命中 Next 在末位等号回绕到 0，计 wrapped。
    @Test
    fun `next on single hit wraps at equal last`() {
        val h = host()
        h.dispatch(TocSearchEvent.DataReady(sampleRows()))
        h.dispatch(TocSearchEvent.Search("流水"))
        h.dispatch(TocSearchEvent.Next)
        assertEquals(0, h.state.cursor)
        assertEquals(1, h.stats.wrappedCount)
        assertEquals(TocSearchMark.WRAPPED, h.lastMark)
    }
}
