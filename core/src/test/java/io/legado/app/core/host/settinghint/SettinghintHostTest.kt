package io.legado.app.core.host.settinghint

import io.legado.app.core.host.settinghint.HintCandidate
import io.legado.app.core.host.settinghint.HintEvent
import io.legado.app.core.host.settinghint.HintHostState
import io.legado.app.core.host.settinghint.HintMark
import io.legado.app.core.host.settinghint.HintSource
import io.legado.app.core.host.settinghint.HintStage
import io.legado.app.core.host.settinghint.HintState
import io.legado.app.core.host.settinghint.SettinghintHost
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * settinghint 前缀候选与最近访问混排状态机纯 JVM 单测。
 *
 * 覆盖：三档优先级、最近访问新鲜度排序、同词面去重、截断丢弃、未命中剔除、空白关键词、
 * 访问记录回流、非法时刻 / 空文本拦截、失败回填、清空 / 复位、优先级具体值、统计口径。
 * 断言按列表与计数全等比对，改坏即红，不做子串放宽。
 */
class SettinghintHostTest {

    private fun host(): SettinghintHost = SettinghintHost()

    private fun snapState(state: HintHostState): HintState =
        when (state) {
            is HintHostState.Ready -> state.snapshot
            is HintHostState.Degraded -> state.snapshot
            is HintHostState.Empty -> state.snapshot
            is HintHostState.Failed -> state.snapshot
        }

    private fun snap(result: io.legado.app.core.host.settinghint.HintResult): HintState =
        snapState(result.state)

    private fun cand(text: String, initials: String = ""): HintCandidate =
        HintCandidate(text, initials)

    // 正例①：Input 只挂起关键词，不自行生成候选。
    @Test
    fun `input records keyword without candidates`() {
        val h = host()
        val result = h.accept(HintEvent.Input("book"))
        val state = snap(result)
        assertEquals("book", state.keyword)
        assertTrue(state.ranked.isEmpty())
        assertEquals(0, state.dropped)
    }

    // 正例②：前缀 > 最近访问 > 建议，三档顺序固定。
    @Test
    fun `prefix outranks recent outranks suggest`() {
        val h = host()
        h.accept(HintEvent.Visit("anime", 1000L))
        h.accept(HintEvent.Input("a"))
        val result = h.accept(
            HintEvent.Supply(
                listOf(cand("banana"), cand("alpha")),
                8,
                1000L,
            ),
        )
        val ranked = snap(result).ranked
        assertEquals(listOf("alpha", "anime", "banana"), ranked.map { it.text })
        assertEquals(
            listOf(HintSource.PREFIX, HintSource.RECENT, HintSource.SUGGEST),
            ranked.map { it.source },
        )
    }

    // 边界③：同为最近访问，更新的访问新鲜度加分更高，排前面。
    @Test
    fun `newer recent outranks older recent`() {
        val h = host()
        h.accept(HintEvent.Visit("elder", 0L))
        h.accept(HintEvent.Visit("newbie", 900L))
        h.accept(HintEvent.Input("e"))
        val result = h.accept(HintEvent.Supply(emptyList(), 8, 1000L))
        val ranked = snap(result).ranked
        assertEquals(listOf("newbie", "elder"), ranked.map { it.text })
        assertTrue(ranked[0].priority > ranked[1].priority)
    }

    // 边界④：同词面去重，供给候选来源优先，最近访问时刻保留在条目上。
    @Test
    fun `same text dedupes keeping prefix source`() {
        val h = host()
        h.accept(HintEvent.Visit("alpha", 500L))
        h.accept(HintEvent.Input("a"))
        val result = h.accept(HintEvent.Supply(listOf(cand("alpha")), 8, 1000L))
        val item = snap(result).ranked.first()
        assertEquals(HintSource.PREFIX, item.source)
        assertEquals(500L, item.recentAt)
    }

    // 边界⑤：超出上限的命中被截断，逐条计 dropped。
    @Test
    fun `truncation keeps head and counts dropped`() {
        val h = host()
        h.accept(HintEvent.Input("x"))
        val result = h.accept(
            HintEvent.Supply(
                listOf(cand("xa"), cand("xb"), cand("xc"), cand("xd")),
                2,
                1000L,
            ),
        )
        val state = snap(result)
        assertEquals(listOf("xa", "xb"), state.ranked.map { it.text })
        assertEquals(2, state.dropped)
    }

    // 边界⑥：未命中候选不进上屏清单。
    @Test
    fun `non matching candidates are excluded`() {
        val h = host()
        h.accept(HintEvent.Input("zzq"))
        val result = h.accept(
            HintEvent.Supply(listOf(cand("夜间模式"), cand("字体大小")), 8, 1000L),
        )
        assertTrue(snap(result).ranked.isEmpty())
    }

    // 非法⑦：空白关键词直接落 Empty。
    @Test
    fun `blank keyword lands empty`() {
        val h = host()
        h.accept(HintEvent.Input("   "))
        val result = h.accept(HintEvent.Supply(listOf(cand("alpha")), 8, 1000L))
        assertEquals(HintStage.Empty, h.stage())
        assertTrue(snap(result).ranked.isEmpty())
    }

    // 正例⑧：访问记录在下一次 Supply 中以最近访问档回流。
    @Test
    fun `visit flows back as recent source`() {
        val h = host()
        h.accept(HintEvent.Visit("阅读偏好", 2000L))
        h.accept(HintEvent.Input("阅"))
        val result = h.accept(HintEvent.Supply(emptyList(), 8, 2000L))
        val ranked = snap(result).ranked
        assertEquals(listOf("阅读偏好"), ranked.map { it.text })
        assertEquals(HintSource.RECENT, ranked.first().source)
    }

    // 非法⑨：Supply 时刻非正被拦截，状态不动。
    @Test
    fun `supply negative now is rejected`() {
        val h = host()
        h.accept(HintEvent.Input("a"))
        val result = h.accept(HintEvent.Supply(listOf(cand("alpha")), 8, -1L))
        assertEquals(HintMark.INVALID, result.mark)
        assertEquals("negativeNow", result.reasonCode)
        assertEquals(1, h.stats().snapshot()["rejected"])
    }

    // 非法⑩：Visit 时刻非正或文本空白被拦截。
    @Test
    fun `visit negative time and blank text are rejected`() {
        val h = host()
        val badTime = h.accept(HintEvent.Visit("alpha", -5L))
        assertEquals(HintMark.INVALID, badTime.mark)
        assertEquals("negativeNow", badTime.reasonCode)
        val blank = h.accept(HintEvent.Visit("   ", 1000L))
        assertEquals(HintMark.INVALID, blank.mark)
        assertEquals("blankText", blank.reasonCode)
        assertEquals(2, h.stats().snapshot()["rejected"])
    }

    // 正例⑪：失败回执进入 Failed，原因码原样携带。
    @Test
    fun `failure carries reason code`() {
        val h = host()
        val result = h.accept(HintEvent.Failure("offline"))
        assertEquals(HintStage.Failed, h.stage())
        val failed = result.state as HintHostState.Failed
        assertEquals("offline", failed.reasonCode)
    }

    // 正例⑫：Clear 清空关键词、候选与最近访问记录。
    @Test
    fun `clear resets keyword candidates and recent`() {
        val h = host()
        h.accept(HintEvent.Visit("alpha", 1000L))
        h.accept(HintEvent.Input("a"))
        h.accept(HintEvent.Clear)
        val after = snapState(h.state())
        assertEquals("", after.keyword)
        assertTrue(after.ranked.isEmpty())
        h.accept(HintEvent.Input("a"))
        val refilled = snap(h.accept(HintEvent.Supply(emptyList(), 8, 1000L)))
        assertTrue(refilled.ranked.isEmpty())
    }

    // 正例⑬：Reset 回到空关键词初始态。
    @Test
    fun `reset returns to empty initial state`() {
        val h = host()
        h.accept(HintEvent.Input("b"))
        h.accept(HintEvent.Failure("offline"))
        h.accept(HintEvent.Reset)
        assertEquals(HintStage.Empty, h.stage())
        assertEquals("", snapState(h.state()).keyword)
    }

    // 边界⑭：前缀档优先级基线为 10000，建议档基线为 3000。
    @Test
    fun `priority baselines are concrete`() {
        val h = host()
        h.accept(HintEvent.Input("a"))
        val result = h.accept(
            HintEvent.Supply(listOf(cand("alpha"), cand("banana")), 8, 1000L),
        )
        val ranked = snap(result).ranked
        assertEquals(10000, ranked.first().priority)
        assertEquals(3000, ranked.last().priority)
    }

    // 边界⑮：统计快照记录三档上屏数与截断丢弃数。
    @Test
    fun `stats snapshot records source picks and dropped`() {
        val h = host()
        h.accept(HintEvent.Visit("anime", 1000L))
        h.accept(HintEvent.Input("a"))
        h.accept(
            HintEvent.Supply(listOf(cand("alpha"), cand("banana")), 1, 1000L),
        )
        val snap = h.stats().snapshot()
        assertEquals(1, snap["prefixPicks"])
        assertEquals(1, snap["droppedTail"])
        assertEquals(1, snap["visits"])
    }

    // 主路径：失败回执后再次正常候选回执，Failed 态可恢复为 Ready。
    @Test
    fun `failed state recovers on next supply`() {
        val h = host()
        h.accept(HintEvent.Failure("offline"))
        h.accept(HintEvent.Input("a"))
        h.accept(HintEvent.Supply(listOf(cand("alpha")), 8, 1000L))
        assertEquals(HintStage.Ready, h.stage())
    }

    // 边界：访问距今满 1000 秒及以上，新鲜度加分归零，最近访问基线为 5000。
    @Test
    fun `stale recent bonus collapses to baseline`() {
        val h = host()
        h.accept(HintEvent.Visit("ancient", 0L))
        h.accept(HintEvent.Input("an"))
        val result = h.accept(HintEvent.Supply(emptyList(), 8, 2_000_000L))
        val item = snap(result).ranked.first()
        assertEquals(HintSource.RECENT, item.source)
        assertEquals(5000, item.priority)
    }
}
