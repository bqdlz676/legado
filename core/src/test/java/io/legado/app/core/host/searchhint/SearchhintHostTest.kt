package io.legado.app.core.host.searchhint

import io.legado.app.core.host.searchhint.HintCandidate
import io.legado.app.core.host.searchhint.HintEvent
import io.legado.app.core.host.searchhint.HintHostState
import io.legado.app.core.host.searchhint.HintMark
import io.legado.app.core.host.searchhint.HintState
import io.legado.app.core.host.searchhint.HintStage
import io.legado.app.core.host.searchhint.HintTier
import io.legado.app.core.host.searchhint.SearchhintHost
import io.legado.app.core.host.searchhint.SearchhintStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * searchhint 提示打分状态机纯 JVM 单测。
 *
 * 覆盖：三档优先级、同分确定性排序、截断丢弃、未命中剔除、空白关键词、非法截断上限、
 * 失败回填、清空 / 复位 / 幂等。断言按列表与计数全等比对，改坏即红，不做子串放宽。
 */
class SearchhintHostTest {

    private fun host(): SearchhintHost = SearchhintHost()

    private fun snap(result: io.legado.app.core.host.searchhint.HintResult): HintState =
        when (result.state) {
            is HintHostState.Ready -> result.state.snapshot
            is HintHostState.Degraded -> result.state.snapshot
            is HintHostState.Empty -> result.state.snapshot
            is HintHostState.Failed -> result.state.snapshot
        }

    private fun cand(text: String, initials: String = "", source: String = "test"): HintCandidate =
        HintCandidate(text, initials, source)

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

    // 正例②：前缀 > 包含 > 首字母，三档顺序固定。
    @Test
    fun `prefix outranks contain outranks initial`() {
        val h = host()
        h.accept(HintEvent.Input("a"))
        val result = h.accept(
            HintEvent.Result(
                listOf(
                    cand("banana", "bnn"),
                    cand("alpha", "a"),
                    cand("aa", "aa"),
                ),
                8,
            ),
        )
        val ranked = snap(result).ranked
        assertEquals(listOf("aa", "alpha", "banana"), ranked.map { it.text })
        assertEquals(
            listOf(HintTier.PREFIX, HintTier.PREFIX, HintTier.CONTAIN),
            ranked.map { it.tier },
        )
    }

    // 正例③：首字母档只比对 initials 前缀，不回退词面。
    @Test
    fun `initial tier matches initials prefix only`() {
        val h = host()
        h.accept(HintEvent.Input("xyz"))
        val result = h.accept(
            HintEvent.Result(
                listOf(
                    cand("普通书名", "ptsm"),
                    cand("寻隐者", "xyz"),
                ),
                8,
            ),
        )
        val ranked = snap(result).ranked
        assertEquals(listOf("寻隐者"), ranked.map { it.text })
        assertEquals(HintTier.INITIAL, ranked.first().tier)
    }

    // 边界④：同档同分先比词长修正，再按词面字典序。
    @Test
    fun `same tier sorts by length then lexical`() {
        val h = host()
        h.accept(HintEvent.Input("x"))
        val result = h.accept(
            HintEvent.Result(
                listOf(
                    cand("xzz"),
                    cand("xb"),
                    cand("xa"),
                ),
                8,
            ),
        )
        assertEquals(listOf("xa", "xb", "xzz"), snap(result).ranked.map { it.text })
    }

    // 边界⑤：超出上限的命中被截断，逐条计 droppedTail。
    @Test
    fun `truncation keeps head and counts dropped`() {
        val h = host()
        h.accept(HintEvent.Input("x"))
        val result = h.accept(
            HintEvent.Result(
                listOf(
                    cand("xa"),
                    cand("xb"),
                    cand("xc"),
                    cand("xd"),
                ),
                2,
            ),
        )
        val state = snap(result)
        assertEquals(listOf("xa", "xb"), state.ranked.map { it.text })
        assertEquals(2, state.dropped)
        assertEquals(2L, h.stats().droppedTail)
    }

    // 边界⑥：未命中候选不进上屏清单，清单为空落 Empty。
    @Test
    fun `non matching candidates excluded to empty`() {
        val h = host()
        h.accept(HintEvent.Input("zzz"))
        val result = h.accept(
            HintEvent.Result(
                listOf(cand("aaa"), cand("bbb", "ccc")),
                8,
            ),
        )
        assertTrue(result.state is HintHostState.Empty)
        assertTrue(snap(result).ranked.isEmpty())
    }

    // 边界⑦：纯空白关键词归一为空词，落 Empty。
    @Test
    fun `blank keyword normalizes to empty`() {
        val h = host()
        val result = h.accept(HintEvent.Input("   "))
        assertTrue(result.state is HintHostState.Empty)
        assertEquals("", snap(result).keyword)
    }

    // 非法⑧：截断上限为 0 被拦截，状态不动，计 rejected。
    @Test
    fun `zero max results rejected`() {
        val h = host()
        h.accept(HintEvent.Input("book"))
        val result = h.accept(HintEvent.Result(listOf(cand("book")), 0))
        assertEquals(HintMark.INVALID, result.mark)
        assertEquals("maxResultsNonPositive", result.reasonCode)
        assertEquals(1L, h.stats().rejected)
        assertTrue(snap(result).ranked.isEmpty())
    }

    // 非法⑨：截断上限为负同样被拦截。
    @Test
    fun `negative max results rejected`() {
        val h = host()
        h.accept(HintEvent.Input("book"))
        val result = h.accept(HintEvent.Result(listOf(cand("book")), -4))
        assertEquals(HintMark.INVALID, result.mark)
        assertEquals(1L, h.stats().rejected)
    }

    // 异常⑩：Failure 回填进入 Failed，原因码原样保留。
    @Test
    fun `failure enters failed with reason code`() {
        val h = host()
        h.accept(HintEvent.Input("book"))
        h.accept(HintEvent.Result(listOf(cand("book")), 8))
        val result = h.accept(HintEvent.Failure("sourceOffline"))
        assertTrue(result.state is HintHostState.Failed)
        assertEquals("sourceOffline", (result.state as HintHostState.Failed).reasonCode)
    }

    // 正例⑪：全部前缀命中落 Ready；混入非前缀落 Degraded。
    @Test
    fun `all prefix ready mixed degraded`() {
        val ready = host()
        ready.accept(HintEvent.Input("se"))
        ready.accept(HintEvent.Result(listOf(cand("sea"), cand("seat")), 8))
        assertTrue(ready.state() is HintHostState.Ready)
        val degraded = host()
        degraded.accept(HintEvent.Input("se"))
        degraded.accept(HintEvent.Result(listOf(cand("sea"), cand("base")), 8))
        assertTrue(degraded.state() is HintHostState.Degraded)
    }

    // 边界⑫：Clear 清空关键词与候选。
    @Test
    fun `clear empties keyword and candidates`() {
        val h = host()
        h.accept(HintEvent.Input("book"))
        h.accept(HintEvent.Result(listOf(cand("book")), 8))
        val result = h.accept(HintEvent.Clear)
        val state = snap(result)
        assertEquals("", state.keyword)
        assertTrue(state.ranked.isEmpty())
    }

    // 边界⑬：Reset 回到初始态，累计统计不清零。
    @Test
    fun `reset restores state but keeps stats`() {
        val h = host()
        h.accept(HintEvent.Input("book"))
        h.accept(HintEvent.Result(listOf(cand("book")), 8))
        h.accept(HintEvent.Reset)
        assertTrue(h.state() is HintHostState.Empty)
        assertTrue(h.stats().events >= 3)
        assertEquals(1L, h.stats().prefixHits)
    }

    // 边界⑭：同一关键词重复 Input 幂等，不产生迁移。
    @Test
    fun `repeated same input idempotent`() {
        val h = host()
        h.accept(HintEvent.Input("book"))
        val first = snap(h.accept(HintEvent.Input("book")))
        val second = snap(h.accept(HintEvent.Input("book")))
        assertEquals(first.keyword, second.keyword)
        assertEquals(first.ranked, second.ranked)
        assertEquals(3L, h.stats().events)
    }

    // 对账⑮：统计快照键名固定；Empty 基线与实测快照不同对象。
    @Test
    fun `stats snapshot keys and empty baseline`() {
        val h = host()
        h.accept(HintEvent.Input("book"))
        h.accept(HintEvent.Result(listOf(cand("book")), 8))
        val stats: SearchhintStats = h.stats()
        assertEquals(
            setOf("events", "rejected", "prefixHits", "containHits", "initialHits", "droppedTail"),
            stats.snapshot().keys,
        )
        assertFalse(SearchhintStats.Empty === stats)
        assertEquals(0, SearchhintStats.Empty.snapshot()["initialHits"])
    }

    // 边界⑯：空词面候选恒为未命中，不进清单。
    @Test
    fun `blank text candidate excluded`() {
        val h = host()
        h.accept(HintEvent.Input("x"))
        val result = h.accept(HintEvent.Result(listOf(cand("", "")), 8))
        assertTrue(snap(result).ranked.isEmpty())
    }

    // 主路径：只输入关键词 stage 为 Empty，全前缀候选上屏后 stage 转 Ready。
    @Test
    fun `stage starts empty and turns ready on prefix result`() {
        val h = host()
        h.accept(HintEvent.Input("se"))
        assertEquals(HintStage.Empty, h.stage())
        h.accept(HintEvent.Result(listOf(cand("sea"), cand("seat")), 8))
        assertEquals(HintStage.Ready, h.stage())
    }

    // 边界：两字前缀候选档位分 3000 减词长 2，分数 2998。
    @Test
    fun `prefix score subtracts text length`() {
        val h = host()
        h.accept(HintEvent.Input("aa"))
        val result = h.accept(HintEvent.Result(listOf(cand("aa")), 8))
        assertEquals(2998, snap(result).ranked.first().score)
    }
}
