package io.legado.app.ui.dict

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [DictLookupReducer] 翻页会话归约单测：到底守卫、追加去重、失败可重试、终态收口与
 * 首屏清脏分页态。纯 JVM，不引平台 / 视图类型；收口判据覆盖远端无更多 / 空页 / 失败三任一。
 */
class DictLookupPagingSessionTest {

    @Test
    fun `load more start on content enters in flight and blocks second trigger`() {
        val session = ambiguousSession("行人", "行列")

        val started = DictLookupReducer.reducePaging(session, DictLookupEvent.LoadMoreStart)

        assertTrue(started.paging is DictLookupPagingState.LoadingMore)
        assertFalse(started.canLoadMore)

        val repeated = DictLookupReducer.reducePaging(started, DictLookupEvent.LoadMoreStart)
        assertEquals(DictLookupPagingState.LoadingMore, repeated.paging)
    }

    @Test
    fun `load more blocked when already ended`() {
        val session = ambiguousSession("行人").copy(hasMore = false, paging = DictLookupPagingState.Ended)

        val started = DictLookupReducer.reducePaging(session, DictLookupEvent.LoadMoreStart)

        assertTrue(started.paging is DictLookupPagingState.Ended)
        assertFalse(started.canLoadMore)
    }

    @Test
    fun `append merges new page deduping by headword and keeps prior`() {
        val session = ambiguousSession("行人", "行列")

        val appended = DictLookupReducer.reducePaging(
            session,
            DictLookupEvent.LoadMoreAppend(
                candidates = listOf(
                    LookupCandidate("行列", senseCount = 2),
                    LookupCandidate("行人道", senseCount = 1),
                ),
                hasMore = true,
            ),
        )

        val lookup = appended.lookup as DictLookupState.Ambiguous
        assertEquals(listOf("行人", "行列", "行人道"), lookup.candidates.map { it.headword })
        assertTrue(appended.paging is DictLookupPagingState.Idle)
        assertTrue(appended.hasMore)
    }

    @Test
    fun `append with no more ends paging and stops further requests`() {
        val session = ambiguousSession("行人")

        val appended = DictLookupReducer.reducePaging(
            session,
            DictLookupEvent.LoadMoreAppend(emptyList(), hasMore = false),
        )

        assertTrue(appended.paging is DictLookupPagingState.Ended)
        assertFalse(appended.hasMore)
        assertFalse(appended.canLoadMore)
    }

    @Test
    fun `load more failure keeps list and enters retryable error state`() {
        val session = ambiguousSession("行人", "行列")
        val inFlight = DictLookupReducer.reducePaging(session, DictLookupEvent.LoadMoreStart)

        val failed = DictLookupReducer.reducePaging(
            inFlight,
            DictLookupEvent.LoadMoreFailure("结果不可解析"),
        )

        assertTrue(failed.paging is DictLookupPagingState.LoadMoreError)
        assertTrue(failed.canRetryLoadMore)
        val lookup = failed.lookup as DictLookupState.Ambiguous
        assertEquals(listOf("行人", "行列"), lookup.candidates.map { it.headword })
    }

    @Test
    fun `blank failure message falls back to default`() {
        val session = ambiguousSession("行人")
        val inFlight = DictLookupReducer.reducePaging(session, DictLookupEvent.LoadMoreStart)

        val failed = DictLookupReducer.reducePaging(
            inFlight,
            DictLookupEvent.LoadMoreFailure(""),
        )

        val error = failed.paging as DictLookupPagingState.LoadMoreError
        assertEquals(DictLookupDefaults.LOAD_MORE_ERROR_MESSAGE, error.message)
    }

    @Test
    fun `finish with no more closes paging`() {
        val session = ambiguousSession("行人")
        val inFlight = DictLookupReducer.reducePaging(session, DictLookupEvent.LoadMoreStart)

        val finished = DictLookupReducer.reducePaging(
            inFlight,
            DictLookupEvent.LoadMoreFinish(hasMore = false),
        )

        assertTrue(finished.paging is DictLookupPagingState.Ended)
        assertFalse(finished.hasMore)
    }

    @Test
    fun `finish with more keeps idle and reloadable`() {
        val session = ambiguousSession("行人")
        val inFlight = DictLookupReducer.reducePaging(session, DictLookupEvent.LoadMoreStart)

        val finished = DictLookupReducer.reducePaging(
            inFlight,
            DictLookupEvent.LoadMoreFinish(hasMore = true),
        )

        assertTrue(finished.paging is DictLookupPagingState.Idle)
        assertTrue(finished.hasMore)
        assertTrue(finished.canLoadMore)
    }

    @Test
    fun `new submit resets dirty paging flags`() {
        val dirty = ambiguousSession("行人").copy(
            hasMore = false,
            paging = DictLookupPagingState.Ended,
        )

        val reset = DictLookupReducer.reducePaging(
            dirty,
            DictLookupEvent.SubmitQuery("新词", requestSeq = 1L),
        )

        assertTrue(reset.paging is DictLookupPagingState.Idle)
        assertTrue(reset.hasMore)
    }

    @Test
    fun `append is ignored when not in content state`() {
        val session = DictLookupSession()

        val appended = DictLookupReducer.reducePaging(
            session,
            DictLookupEvent.LoadMoreAppend(
                listOf(LookupCandidate("行人", 1)),
                hasMore = true,
            ),
        )

        assertTrue(appended.lookup is DictLookupState.Idle)
        assertTrue(appended.paging is DictLookupPagingState.Idle)
    }

    @Test
    fun `failure outside in flight state is ignored`() {
        val session = ambiguousSession("行人")

        val failed = DictLookupReducer.reducePaging(
            session,
            DictLookupEvent.LoadMoreFailure("迟到失败"),
        )

        assertTrue(failed.paging is DictLookupPagingState.Idle)
    }

    private fun ambiguousSession(vararg words: String): DictLookupSession {
        val candidates = words.map { LookupCandidate(it, senseCount = 1) }
        val lookup = DictLookupState.Ambiguous(
            query = "词",
            candidates = candidates,
            totalCount = candidates.size,
            capped = false,
        )
        return DictLookupSession(lookup = lookup)
    }
}
