package io.legado.app.core.host.searchflip

import io.legado.app.core.host.searchflip.FlipEvent
import io.legado.app.core.host.searchflip.FlipHostState
import io.legado.app.core.host.searchflip.FlipMark
import io.legado.app.core.host.searchflip.FlipStage
import io.legado.app.core.host.searchflip.FlipState
import io.legado.app.core.host.searchflip.SearchflipHost
import io.legado.app.core.host.searchflip.SearchflipStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * searchflip 分页切片状态机纯 JVM 单测。
 *
 * 覆盖：首页满额、末页残页、越界落 Empty、Prev 回退、Goto 定位与越界、非法参数拦截、
 * 空结果、清空 / 复位 / 统计对账。游标与页大小全部整数算术，断言按切片全等比对。
 */
class SearchflipHostTest {

    private fun host(): SearchflipHost = SearchflipHost()

    private fun snap(result: io.legado.app.core.host.searchflip.FlipResult): FlipState =
        when (result.state) {
            is FlipHostState.Ready -> result.state.snapshot
            is FlipHostState.Degraded -> result.state.snapshot
            is FlipHostState.Empty -> result.state.snapshot
            is FlipHostState.Failed -> result.state.snapshot
        }

    private fun titles(n: Int): List<String> {
        val out = mutableListOf<String>()
        var i = 0
        while (i < n) {
            out.add("t$i")
            i++
        }
        return out
    }

    // 正例①：Seed 首页满额，hasMore 为 true，未落到底。
    @Test
    fun `seed first page full and has more`() {
        val h = host()
        val result = h.accept(FlipEvent.Seed(titles(5), 3, 1000L))
        val state = snap(result)
        assertEquals(listOf("t0", "t1", "t2"), state.page)
        assertEquals(5, state.total)
        assertTrue(state.hasMore)
        assertFalse(state.isEnd)
        assertTrue(result.state is FlipHostState.Ready)
    }

    // 正例②：Next 到末页残页，落 Degraded，isEnd 置 true。
    @Test
    fun `next to last partial page degraded and end`() {
        val h = host()
        h.accept(FlipEvent.Seed(titles(5), 3, 1000L))
        val result = h.accept(FlipEvent.Next)
        val state = snap(result)
        assertEquals(listOf("t3", "t4"), state.page)
        assertFalse(state.hasMore)
        assertTrue(state.isEnd)
        assertTrue(result.state is FlipHostState.Degraded)
        assertEquals(1L, h.stats().nextCount)
    }

    // 边界③：末页再 Next 越过结果，落 Empty 并计越界。
    @Test
    fun `next beyond end goes empty and counts boundary`() {
        val h = host()
        h.accept(FlipEvent.Seed(titles(5), 3, 1000L))
        h.accept(FlipEvent.Next)
        val result = h.accept(FlipEvent.Next)
        assertTrue(result.state is FlipHostState.Empty)
        assertEquals(1L, h.stats().boundaryCrossed)
        assertTrue(snap(result).page.isEmpty())
    }

    // 正例④：Prev 从末页回到首页，计 prevCount。
    @Test
    fun `prev returns to first page`() {
        val h = host()
        h.accept(FlipEvent.Seed(titles(5), 3, 1000L))
        h.accept(FlipEvent.Next)
        val result = h.accept(FlipEvent.Prev)
        assertEquals(listOf("t0", "t1", "t2"), snap(result).page)
        assertEquals(1L, h.stats().prevCount)
    }

    // 正例⑤：Goto 游标定位到指定切片。
    @Test
    fun `goto cursor slices stable range`() {
        val h = host()
        h.accept(FlipEvent.Seed(titles(6), 3, 1000L))
        val result = h.accept(FlipEvent.Goto(3))
        assertEquals(listOf("t3", "t4", "t5"), snap(result).page)
        assertEquals(3, snap(result).cursor)
    }

    // 边界⑥：Goto 游标越过末页落 Empty 并计越界。
    @Test
    fun `goto beyond end empty and boundary`() {
        val h = host()
        h.accept(FlipEvent.Seed(titles(4), 3, 1000L))
        val result = h.accept(FlipEvent.Goto(9))
        assertTrue(result.state is FlipHostState.Empty)
        assertEquals(1L, h.stats().boundaryCrossed)
    }

    // 非法⑦：Goto 负游标被拦截，状态不动。
    @Test
    fun `negative goto rejected`() {
        val h = host()
        h.accept(FlipEvent.Seed(titles(4), 3, 1000L))
        val result = h.accept(FlipEvent.Goto(-1))
        assertEquals(FlipMark.INVALID, result.mark)
        assertEquals("negativeCursor", result.reasonCode)
        assertEquals(1L, h.stats().rejected)
        assertEquals(listOf("t0", "t1", "t2"), snap(result).page)
    }

    // 非法⑧：页大小非正被拦截，计 rejected。
    @Test
    fun `non positive page size rejected`() {
        val h = host()
        val result = h.accept(FlipEvent.Seed(titles(4), 0, 1000L))
        assertEquals(FlipMark.INVALID, result.mark)
        assertEquals("pageSizeNonPositive", result.reasonCode)
        assertEquals(1L, h.stats().rejected)
    }

    // 边界⑨：空结果装载落 Empty。
    @Test
    fun `empty seed lands empty`() {
        val h = host()
        val result = h.accept(FlipEvent.Seed(emptyList(), 3, 1000L))
        assertTrue(result.state is FlipHostState.Empty)
        assertEquals(0, snap(result).total)
    }

    // 非法⑩：未装载结果时 Next 被拦截。
    @Test
    fun `next before seed rejected`() {
        val h = host()
        val result = h.accept(FlipEvent.Next)
        assertEquals(FlipMark.INVALID, result.mark)
        assertEquals("notSeeded", result.reasonCode)
    }

    // 非法⑪：首页 Prev 被拦截。
    @Test
    fun `prev at first page rejected`() {
        val h = host()
        h.accept(FlipEvent.Seed(titles(4), 3, 1000L))
        val result = h.accept(FlipEvent.Prev)
        assertEquals(FlipMark.INVALID, result.mark)
        assertEquals("alreadyFirst", result.reasonCode)
    }

    // 边界⑫：Clear 清空结果与游标。
    @Test
    fun `clear empties titles and cursor`() {
        val h = host()
        h.accept(FlipEvent.Seed(titles(4), 3, 1000L))
        val result = h.accept(FlipEvent.Clear)
        val state = snap(result)
        assertEquals(0, state.total)
        assertEquals(0, state.cursor)
        assertTrue(state.page.isEmpty())
    }

    // 边界⑬：Reset 回到初始空态，累计统计不清零。
    @Test
    fun `reset keeps stats`() {
        val h = host()
        h.accept(FlipEvent.Seed(titles(4), 3, 1000L))
        h.accept(FlipEvent.Next)
        h.accept(FlipEvent.Reset)
        assertTrue(h.state() is FlipHostState.Empty)
        assertTrue(h.stats().events >= 3)
        assertEquals(1L, h.stats().nextCount)
    }

    // 边界⑭：单条结果对整页大小，落残页 Degraded。
    @Test
    fun `single item partial degraded`() {
        val h = host()
        val result = h.accept(FlipEvent.Seed(titles(1), 3, 1000L))
        assertTrue(result.state is FlipHostState.Degraded)
        assertTrue(snap(result).isEnd)
    }

    // 正例⑮：整除末页条目满额，仍落 Ready 且 isEnd 为 true。
    @Test
    fun `exact multiple last page ready and end`() {
        val h = host()
        h.accept(FlipEvent.Seed(titles(6), 3, 1000L))
        val result = h.accept(FlipEvent.Next)
        assertTrue(result.state is FlipHostState.Ready)
        assertTrue(snap(result).isEnd)
        assertFalse(snap(result).hasMore)
    }

    // 对账⑯：统计快照键名固定；Empty 基线与实测快照不同对象。
    @Test
    fun `stats snapshot keys and empty baseline`() {
        val h = host()
        h.accept(FlipEvent.Seed(titles(4), 3, 1000L))
        h.accept(FlipEvent.Next)
        val stats: SearchflipStats = h.stats()
        assertEquals(
            setOf("events", "rejected", "nextCount", "prevCount", "pagesServed", "boundaryCrossed"),
            stats.snapshot().keys,
        )
        assertFalse(SearchflipStats.Empty === stats)
        assertEquals(0, SearchflipStats.Empty.snapshot()["prevCount"])
    }

    // 主路径：空装载 stage 为 Empty，满额首页 stage 转 Ready。
    @Test
    fun `stage starts empty and turns ready on full seed`() {
        val h = host()
        h.accept(FlipEvent.Seed(emptyList(), 3, 1000L))
        assertEquals(FlipStage.Empty, h.stage())
        h.accept(FlipEvent.Seed(titles(5), 3, 1000L))
        assertEquals(FlipStage.Ready, h.stage())
    }

    // 边界：Goto 游标 0 回到首页切片。
    @Test
    fun `goto zero returns to first page`() {
        val h = host()
        h.accept(FlipEvent.Seed(titles(6), 3, 1000L))
        h.accept(FlipEvent.Goto(3))
        val result = h.accept(FlipEvent.Goto(0))
        assertEquals(listOf("t0", "t1", "t2"), snap(result).page)
        assertEquals(0, snap(result).cursor)
    }
}
