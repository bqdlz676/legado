package io.legado.app.ui.association

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 关联条目检索与分面状态机单测：分面叠加 / 移除 / 清空主路径，同维多选并集、跨维交集分组，
 * 无结果与分面非法区分，超分面数拒绝，关键字空白无条件，序号不符丢弃旧结果，重复幂等，
 * 空结果集与失败边界。
 *
 * 纯 JVM，不引平台 / 视图类型；断言既断状态类型也断条数、原因码与分面取值。
 */
class FacetSearchReducerTest {

    private fun facet(dim: FacetDimension, value: String) = Facet(dim, value)

    private fun accepted(result: FacetSearchResult): FacetSearchResult.Accepted =
        result as FacetSearchResult.Accepted

    private fun rejected(result: FacetSearchResult): FacetSearchResult.Rejected =
        result as FacetSearchResult.Rejected

    private fun addEvent(dim: FacetDimension, value: String) =
        FacetSearchEvent.AddFacet(facet(dim, value))

    private fun removeEvent(dim: FacetDimension, value: String) =
        FacetSearchEvent.RemoveFacet(dim, value)

    private fun resultsEvent(generation: Long, count: Int, entries: List<FacetEntry> = emptyList()) =
        FacetSearchEvent.ReportResults(generation, count, entries)

    /** 填满上限：四维各两条，共 [FacetSearchState.MAX_ACTIVE_FACETS] 条。 */
    private fun fillToLimit(): FacetSearchState {
        val events = listOf(
            addEvent(FacetDimension.CATEGORY, "人物"),
            addEvent(FacetDimension.CATEGORY, "地名"),
            addEvent(FacetDimension.DYNASTY, "唐"),
            addEvent(FacetDimension.DYNASTY, "宋"),
            addEvent(FacetDimension.SOURCE, "史记"),
            addEvent(FacetDimension.SOURCE, "汉书"),
            addEvent(FacetDimension.CLOSENESS, "至亲"),
            addEvent(FacetDimension.CLOSENESS, "疏远"),
        )
        return FacetSearchReducer.reduceAll(FacetSearchState.Initial, events)
    }

    // ── 初始态与单分面 ──

    @Test
    fun `initial state is idle with empty facets blank keyword and zero generation`() {
        val state = FacetSearchState.Initial
        assertTrue(state is FacetSearchState.Idle)
        assertEquals(0, state.facetCount)
        assertTrue(state.keywordUnconditional)
        assertEquals(0L, state.generation)
    }

    @Test
    fun `add single facet keeps it in idle awaiting state`() {
        val result = FacetSearchReducer.reduce(
            FacetSearchState.Initial,
            addEvent(FacetDimension.CATEGORY, "人物"),
        )
        val state = accepted(result).state
        assertTrue(state is FacetSearchState.Idle)
        assertEquals(1, state.facetCount)
        assertEquals(listOf("人物"), state.facetsOf(FacetDimension.CATEGORY))
    }

    @Test
    fun `add two facets same dimension forms union group`() {
        val state = FacetSearchReducer.reduceAll(
            FacetSearchState.Initial,
            listOf(
                addEvent(FacetDimension.DYNASTY, "唐"),
                addEvent(FacetDimension.DYNASTY, "宋"),
            ),
        )
        val group = state.groupedFacets()[FacetDimension.DYNASTY]
        assertEquals(listOf("唐", "宋"), group)
        assertEquals(2, state.facetCount)
    }

    @Test
    fun `add facets cross dimensions keeps separate intersection groups`() {
        val state = FacetSearchReducer.reduceAll(
            FacetSearchState.Initial,
            listOf(
                addEvent(FacetDimension.CATEGORY, "人物"),
                addEvent(FacetDimension.DYNASTY, "唐"),
            ),
        )
        val groups = state.groupedFacets()
        assertEquals(2, groups.size)
        assertEquals(listOf("人物"), groups[FacetDimension.CATEGORY])
        assertEquals(listOf("唐"), groups[FacetDimension.DYNASTY])
    }

    // ── 移除与清空 ──

    @Test
    fun `remove one facet keeps the others`() {
        val seeded = FacetSearchReducer.reduceAll(
            FacetSearchState.Initial,
            listOf(
                addEvent(FacetDimension.CATEGORY, "人物"),
                addEvent(FacetDimension.CATEGORY, "地名"),
            ),
        )
        val result = FacetSearchReducer.reduce(
            seeded,
            removeEvent(FacetDimension.CATEGORY, "人物"),
        )
        val state = accepted(result).state
        assertEquals(1, state.facetCount)
        assertEquals(listOf("地名"), state.facetsOf(FacetDimension.CATEGORY))
    }

    @Test
    fun `remove missing facet is idempotent state unchanged`() {
        val seeded = FacetSearchReducer.reduce(
            FacetSearchState.Initial,
            addEvent(FacetDimension.SOURCE, "史记"),
        ).state
        val result = FacetSearchReducer.reduce(
            seeded,
            removeEvent(FacetDimension.SOURCE, "汉书"),
        )
        assertTrue(result is FacetSearchResult.Accepted)
        assertEquals(seeded, accepted(result).state)
    }

    @Test
    fun `clear facets back to idle while keyword retained`() {
        val seeded = FacetSearchReducer.reduceAll(
            FacetSearchState.Initial,
            listOf(
                FacetSearchEvent.SubmitQuery("名将"),
                addEvent(FacetDimension.DYNASTY, "唐"),
            ),
        )
        val result = FacetSearchReducer.reduce(seeded, FacetSearchEvent.ClearFacets)
        val state = accepted(result).state
        assertTrue(state is FacetSearchState.Idle)
        assertEquals(0, state.facetCount)
        assertEquals("名将", state.keyword)
    }

    @Test
    fun `remove last facet returns to idle empty`() {
        val seeded = FacetSearchReducer.reduce(
            FacetSearchState.Initial,
            addEvent(FacetDimension.CLOSENESS, "至亲"),
        ).state
        val result = FacetSearchReducer.reduce(
            seeded,
            removeEvent(FacetDimension.CLOSENESS, "至亲"),
        )
        val state = accepted(result).state
        assertTrue(state is FacetSearchState.Idle)
        assertEquals(0, state.facetCount)
    }

    // ── 检索序号与结果分流 ──

    @Test
    fun `submit query advances generation and enters searching`() {
        val first = accepted(
            FacetSearchReducer.reduce(FacetSearchState.Initial, FacetSearchEvent.SubmitQuery("诗")),
        ).state
        assertTrue(first is FacetSearchState.Searching)
        assertEquals(1L, first.generation)
        val second = accepted(
            FacetSearchReducer.reduce(first, FacetSearchEvent.SubmitQuery("诗余")),
        ).state
        assertEquals(2L, second.generation)
    }

    @Test
    fun `matched results transition to results with count and facets`() {
        val searching = accepted(
            FacetSearchReducer.reduceAll(
                FacetSearchState.Initial,
                listOf(
                    addEvent(FacetDimension.CATEGORY, "人物"),
                    FacetSearchEvent.SubmitQuery(""),
                ),
            ),
        ).state
        val result = FacetSearchReducer.reduce(
            searching,
            resultsEvent(generation = 1L, count = 3, entries = listOf(FacetEntry("a"), FacetEntry("b"))),
        )
        val state = accepted(result).state
        assertTrue(state is FacetSearchState.Results)
        assertEquals(3, (state as FacetSearchState.Results).resultCount)
        assertEquals(1, state.facetCount)
    }

    @Test
    fun `stale result with mismatched generation is discarded`() {
        val searching = accepted(
            FacetSearchReducer.reduce(
                FacetSearchState.Initial,
                FacetSearchEvent.SubmitQuery("旧题"),
            ),
        ).state
        val result = FacetSearchReducer.reduce(
            searching,
            resultsEvent(generation = 99L, count = 5),
        )
        val state = accepted(result).state
        assertTrue(state is FacetSearchState.Searching)
        assertFalse(state is FacetSearchState.Results)
    }

    @Test
    fun `zero result set reports no result not results`() {
        val searching = accepted(
            FacetSearchReducer.reduce(
                FacetSearchState.Initial,
                FacetSearchEvent.SubmitQuery("冷门"),
            ),
        ).state
        val result = FacetSearchReducer.reduce(
            searching,
            resultsEvent(generation = 1L, count = 0),
        )
        val state = accepted(result).state
        assertTrue(state is FacetSearchState.NoResult)
        assertFalse(state is FacetSearchState.Results)
    }

    @Test
    fun `negative result count falls into no result`() {
        val searching = accepted(
            FacetSearchReducer.reduce(
                FacetSearchState.Initial,
                FacetSearchEvent.SubmitQuery("负例"),
            ),
        ).state
        val result = FacetSearchReducer.reduce(
            searching,
            resultsEvent(generation = 1L, count = -1),
        )
        assertTrue(accepted(result).state is FacetSearchState.NoResult)
    }

    @Test
    fun `no result state is distinct from facet invalid`() {
        val searching = accepted(
            FacetSearchReducer.reduce(
                FacetSearchState.Initial,
                FacetSearchEvent.SubmitQuery("待查"),
            ),
        ).state
        val result = FacetSearchReducer.reduce(
            searching,
            FacetSearchEvent.ReportNoResult(generation = 1L),
        )
        val state = accepted(result).state
        assertTrue(state is FacetSearchState.NoResult)
        assertFalse(state is FacetSearchState.FacetInvalid)
    }

    @Test
    fun `stale no result with mismatched generation is discarded`() {
        val searching = accepted(
            FacetSearchReducer.reduce(
                FacetSearchState.Initial,
                FacetSearchEvent.SubmitQuery("待查"),
            ),
        ).state
        val result = FacetSearchReducer.reduce(
            searching,
            FacetSearchEvent.ReportNoResult(generation = 7L),
        )
        assertTrue(accepted(result).state is FacetSearchState.Searching)
    }

    // ── 分面非法与上限 ──

    @Test
    fun `blank facet value lands facet invalid with reason and keeps prior facets`() {
        val seeded = FacetSearchReducer.reduce(
            FacetSearchState.Initial,
            addEvent(FacetDimension.SOURCE, "史记"),
        ).state
        val result = FacetSearchReducer.reduce(
            seeded,
            addEvent(FacetDimension.CATEGORY, "   "),
        )
        val reject = rejected(result)
        assertEquals(FacetRejectReason.BLANK_FACET_VALUE, reject.reason)
        val invalid = reject.state as FacetSearchState.FacetInvalid
        assertEquals(FacetInvalidReason.BLANK_VALUE, invalid.reason)
        assertEquals("   ", invalid.rejected?.value)
        assertEquals(1, invalid.facetCount)
    }

    @Test
    fun `over facet limit rejects and keeps state`() {
        val seeded = fillToLimit()
        assertEquals(FacetSearchState.MAX_ACTIVE_FACETS, seeded.facetCount)
        val result = FacetSearchReducer.reduce(
            seeded,
            addEvent(FacetDimension.CATEGORY, "典故"),
        )
        val reject = rejected(result)
        assertEquals(FacetRejectReason.TOO_MANY_FACETS, reject.reason)
        assertEquals(FacetSearchState.MAX_ACTIVE_FACETS, reject.state.facetCount)
    }

    @Test
    fun `duplicate facet repeated add is idempotent`() {
        val first = accepted(
            FacetSearchReducer.reduce(
                FacetSearchState.Initial,
                addEvent(FacetDimension.DYNASTY, "唐"),
            ),
        ).state
        val second = FacetSearchReducer.reduce(
            first,
            addEvent(FacetDimension.DYNASTY, "唐"),
        )
        assertTrue(second is FacetSearchResult.Accepted)
        assertEquals(first, accepted(second).state)
        assertEquals(1, first.facetCount)
    }

    // ── 关键字与失败 ──

    @Test
    fun `blank keyword treated as unconditional not invalid`() {
        val result = FacetSearchReducer.reduce(
            FacetSearchState.Initial,
            FacetSearchEvent.SubmitQuery("   "),
        )
        val state = accepted(result).state
        assertTrue(state is FacetSearchState.Searching)
        assertTrue(state.keywordUnconditional)
        assertEquals("", state.keyword)
    }

    @Test
    fun `failed report with blank reason is rejected`() {
        val searching = accepted(
            FacetSearchReducer.reduce(
                FacetSearchState.Initial,
                FacetSearchEvent.SubmitQuery("出错"),
            ),
        ).state
        val result = FacetSearchReducer.reduce(
            searching,
            FacetSearchEvent.ReportFailed("  "),
        )
        val reject = rejected(result)
        assertEquals(FacetRejectReason.FAILED_REASON_BLANK, reject.reason)
        assertEquals(searching, reject.state)
    }

    @Test
    fun `non blank failed report lands failed with retained facets`() {
        val searching = accepted(
            FacetSearchReducer.reduceAll(
                FacetSearchState.Initial,
                listOf(
                    addEvent(FacetDimension.SOURCE, "汉书"),
                    FacetSearchEvent.SubmitQuery("失"),
                ),
            ),
        ).state
        val result = FacetSearchReducer.reduce(
            searching,
            FacetSearchEvent.ReportFailed("读取中断"),
        )
        val state = accepted(result).state
        assertTrue(state is FacetSearchState.Failed)
        assertEquals("读取中断", (state as FacetSearchState.Failed).reason)
        assertEquals(1, state.facetCount)
        assertEquals("失", state.keyword)
    }

    // ── 跨态派生与复位 ──

    @Test
    fun `add facet after no result derives idle awaiting state`() {
        val searching = accepted(
            FacetSearchReducer.reduce(
                FacetSearchState.Initial,
                FacetSearchEvent.SubmitQuery("查"),
            ),
        ).state
        val noResult = accepted(
            FacetSearchReducer.reduce(searching, FacetSearchEvent.ReportNoResult(1L)),
        ).state
        val result = FacetSearchReducer.reduce(
            noResult,
            addEvent(FacetDimension.CLOSENESS, "疏远"),
        )
        val state = accepted(result).state
        assertTrue(state is FacetSearchState.Idle)
        assertEquals(1, state.facetCount)
        assertEquals(0L, state.generation)
    }

    @Test
    fun `clear facets from results back to idle`() {
        val searching = accepted(
            FacetSearchReducer.reduceAll(
                FacetSearchState.Initial,
                listOf(
                    addEvent(FacetDimension.DYNASTY, "宋"),
                    FacetSearchEvent.SubmitQuery("题"),
                ),
            ),
        ).state
        val results = accepted(
            FacetSearchReducer.reduce(searching, resultsEvent(1L, 4)),
        ).state
        val result = FacetSearchReducer.reduce(results, FacetSearchEvent.ClearFacets)
        val state = accepted(result).state
        assertTrue(state is FacetSearchState.Idle)
        assertEquals(0, state.facetCount)
        assertEquals("题", state.keyword)
    }

    @Test
    fun `reset clears facets keyword and generation`() {
        val results = accepted(
            FacetSearchReducer.reduceAll(
                FacetSearchState.Initial,
                listOf(
                    addEvent(FacetDimension.CATEGORY, "人物"),
                    FacetSearchEvent.SubmitQuery("老将"),
                    resultsEvent(1L, 2),
                ),
            ),
        ).state
        val result = FacetSearchReducer.reduce(results, FacetSearchEvent.Reset)
        val state = accepted(result).state
        assertTrue(state is FacetSearchState.Idle)
        assertEquals(0, state.facetCount)
        assertTrue(state.keywordUnconditional)
        assertEquals(0L, state.generation)
    }

    @Test
    fun `reduce all empty sequence returns initial unchanged`() {
        val state = FacetSearchReducer.reduceAll(FacetSearchState.Initial, emptyList())
        assertEquals(FacetSearchState.Initial, state)
    }
}
