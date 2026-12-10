package io.legado.app.core.host.searchsuggest

import io.legado.app.core.host.searchsuggest.SearchSuggestHost
import io.legado.app.core.host.searchsuggest.SearchSuggestStats
import io.legado.app.core.host.searchsuggest.SuggestEvent
import io.legado.app.core.host.searchsuggest.SuggestHostState
import io.legado.app.core.host.searchsuggest.SuggestItem
import io.legado.app.core.host.searchsuggest.SuggestResult
import io.legado.app.core.host.searchsuggest.SuggestStage
import io.legado.app.core.host.searchsuggest.SuggestState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * searchsuggest 建议状态机纯 JVM 单测。
 *
 * 判据回源派单 W-409 包 B：Input 只挂起不造结果、权重 + 字典序确定性排序、
 * 非前缀兜底置后、超时清空保持挂起、同词输入幂等、四态显式。断言按列表 / 计数
 * 全等比对，改坏即红，不做子串放宽。
 */
class SearchSuggestHostTest {

    private fun host(): SearchSuggestHost = SearchSuggestHost()

    private fun stateOf(result: SuggestResult): SuggestState = when (result.state) {
        is SuggestHostState.Ready -> result.state.snapshot
        is SuggestHostState.Degraded -> result.state.snapshot
        is SuggestHostState.Empty -> result.state.snapshot
        is SuggestHostState.Failed -> error("回执不应为 Failed：${result.state}")
    }

    private fun item(text: String, weight: Int, source: String = "test"): SuggestItem =
        SuggestItem(text, source, weight)

    // 判据①：Input 只改关键词并置 pending=true，不自行生成结果。
    @Test
    fun `input sets pending true and produces no result`() {
        val h = host()
        val result = h.accept(SuggestEvent.Input("book"))
        val state = stateOf(result)
        assertEquals("book", state.keyword)
        assertTrue(state.pending)
        assertTrue(state.items.isEmpty())
    }

    // 判据②：结果按 weight 降序，同 weight 按 text 字典序，计 ordered。
    @Test
    fun `result sorts weight desc and text lexical on tie`() {
        val h = host()
        h.accept(SuggestEvent.Input("book"))
        val result = h.accept(
            SuggestEvent.Result(
                listOf(
                    item("beta", 5),
                    item("alpha", 5),
                    item("gamma", 9),
                ),
            ),
        )
        assertEquals(listOf("gamma", "alpha", "beta"), stateOf(result).items.map { it.text })
        assertEquals(1L, h.stats().ordered)
    }

    // 判据③：非前缀条目保留但排最后，逐条计 deprioritized。
    @Test
    fun `non prefix items retained and placed last`() {
        val h = host()
        h.accept(SuggestEvent.Input("book"))
        val result = h.accept(
            SuggestEvent.Result(
                listOf(
                    item("apple", 7),
                    item("books", 6),
                    item("bookmark", 8),
                ),
            ),
        )
        val state = stateOf(result)
        assertEquals(listOf("bookmark", "books", "apple"), state.items.map { it.text })
        assertEquals(1L, h.stats().deprioritized)
        assertTrue(result.state is SuggestHostState.Degraded)
    }

    // 判据④：Timeout 保持 pending=true、条目清空，计 timedOut。
    @Test
    fun `timeout keeps pending true and clears items`() {
        val h = host()
        h.accept(SuggestEvent.Input("book"))
        h.accept(SuggestEvent.Result(listOf(item("books", 6))))
        val result = h.accept(SuggestEvent.Timeout)
        val state = stateOf(result)
        assertTrue(state.pending)
        assertTrue(state.items.isEmpty())
        assertEquals(1L, h.stats().timedOut)
    }

    // 判据⑤：同一 keyword 重复 Input 幂等，状态不发生迁移。
    @Test
    fun `repeated same input is idempotent`() {
        val h = host()
        h.accept(SuggestEvent.Input("book"))
        val first = stateOf(h.accept(SuggestEvent.Input("book")))
        val second = stateOf(h.accept(SuggestEvent.Input("book")))
        assertEquals(first.items, second.items)
        assertEquals(first.pending, second.pending)
        assertTrue(second.pending)
        assertEquals(3L, h.stats().events)
    }

    // 判据⑥：未输入关键词落 Empty；输入前条目为空。
    @Test
    fun `empty state before any keyword`() {
        val h = host()
        assertTrue(h.state() is SuggestHostState.Empty)
        assertTrue(stateOf(h.accept(SuggestEvent.Clear)).items.isEmpty())
    }

    // 判据⑥：含兜底条目落 Degraded；全部前缀命中落 Ready。
    @Test
    fun `degraded with tail and ready without tail`() {
        val degraded = host()
        degraded.accept(SuggestEvent.Input("book"))
        degraded.accept(SuggestEvent.Result(listOf(item("apple", 3))))
        assertTrue(degraded.state() is SuggestHostState.Degraded)
        val ready = host()
        ready.accept(SuggestEvent.Input("book"))
        ready.accept(SuggestEvent.Result(listOf(item("bookmark", 3))))
        assertTrue(ready.state() is SuggestHostState.Ready)
    }

    // 判据：Clear 清空关键词、条目与等待态。
    @Test
    fun `clear resets keyword items and pending`() {
        val h = host()
        h.accept(SuggestEvent.Input("book"))
        h.accept(SuggestEvent.Result(listOf(item("books", 6))))
        val result = h.accept(SuggestEvent.Clear)
        val state = stateOf(result)
        assertEquals("", state.keyword)
        assertTrue(state.items.isEmpty())
        assertFalse(state.pending)
    }

    // 判据：Reset 回到空关键词初始态；累计统计不清零。
    @Test
    fun `reset restores initial state and keeps stats`() {
        val h = host()
        h.accept(SuggestEvent.Input("book"))
        h.accept(SuggestEvent.Timeout)
        h.accept(SuggestEvent.Reset)
        assertTrue(h.state() is SuggestHostState.Empty)
        assertTrue(stateOf(h.accept(SuggestEvent.Clear)).items.isEmpty())
        assertTrue(h.stats().events >= 3)
        assertEquals(1L, h.stats().timedOut)
    }

    // 判据②：结果到达后 pending 置回 false。
    @Test
    fun `result arrival clears pending`() {
        val h = host()
        h.accept(SuggestEvent.Input("book"))
        val result = h.accept(SuggestEvent.Result(listOf(item("books", 6))))
        assertFalse(stateOf(result).pending)
    }

    // 判据③：前缀匹配为纯 startsWith，大小写敏感。
    @Test
    fun `prefix match is plain startsWith case sensitive`() {
        val h = host()
        h.accept(SuggestEvent.Input("Book"))
        val result = h.accept(
            SuggestEvent.Result(
                listOf(item("book", 5), item("Bookstore", 5)),
            ),
        )
        val state = stateOf(result)
        assertEquals(listOf("Bookstore", "book"), state.items.map { it.text })
        assertEquals(1L, h.stats().deprioritized)
    }

    // 判据③：前缀组与兜底组各自保持权重 / 字典序确定性。
    @Test
    fun `head and tail each keep deterministic order`() {
        val h = host()
        h.accept(SuggestEvent.Input("se"))
        val result = h.accept(
            SuggestEvent.Result(
                listOf(
                    item("zebra", 2),
                    item("sea", 9),
                    item("apple", 1),
                    item("seat", 7),
                ),
            ),
        )
        // 2026-12-09 收口：本用例原期望把兜底组写成词面序 [apple, zebra]，与契约冲突。
        // 依据（三处一致，且同文件 T1 `result sorts weight desc and text lexical on tie` 已锁同口径）：
        //   1) W409 判据②：兜底组以 weight 降序为主键、同权再按词面字典序；
        //   2) SuggestItem / SuggestState / SearchSuggestHost 三处 KDoc 均明文 "weight 降序排序主键"。
        // 兜底组两条 zebra(weight=2)、apple(weight=1) 权重不同，按契约必须 zebra 在前。
        // 断言强度不变（仍是整表逐元素相等），只是期望回到契约口径。
        assertEquals(listOf("sea", "seat", "zebra", "apple"), stateOf(result).items.map { it.text })
    }

    // 判据④边界：超时后重新 Input，旧兜底条目不残留。
    @Test
    fun `timeout then input drops prior tail`() {
        val h = host()
        h.accept(SuggestEvent.Input("a"))
        h.accept(SuggestEvent.Result(listOf(item("zzz", 1))))
        h.accept(SuggestEvent.Timeout)
        val result = h.accept(SuggestEvent.Input("b"))
        val state = stateOf(result)
        assertEquals("b", state.keyword)
        assertTrue(state.items.isEmpty())
        assertTrue(state.pending)
    }

    // 对账：统计快照键名固定；Empty 基线与实测快照不同对象。
    @Test
    fun `stats snapshot keys and empty baseline`() {
        val h = host()
        h.accept(SuggestEvent.Input("book"))
        h.accept(SuggestEvent.Timeout)
        val stats: SearchSuggestStats = h.stats()
        assertEquals(
            setOf("events", "rejected", "ordered", "deprioritized", "timedOut"),
            stats.snapshot().keys,
        )
        assertFalse(SearchSuggestStats.Empty === stats)
        assertEquals(0, SearchSuggestStats.Empty.snapshot()["ordered"])
    }

    // 主路径：未输入 stage 为 Empty，全前缀结果上屏后 stage 转 Ready。
    @Test
    fun `stage starts empty and turns ready on prefix result`() {
        val h = host()
        assertEquals(SuggestStage.Empty, h.stage())
        h.accept(SuggestEvent.Input("book"))
        h.accept(SuggestEvent.Result(listOf(item("bookmark", 3))))
        assertEquals(SuggestStage.Ready, h.stage())
    }

    // 边界：全部条目前缀命中时兜底置后条数为零。
    @Test
    fun `all prefix result has zero deprioritized`() {
        val h = host()
        h.accept(SuggestEvent.Input("se"))
        h.accept(SuggestEvent.Result(listOf(item("sea", 9), item("seat", 7))))
        assertEquals(0L, h.stats().deprioritized)
    }
}
