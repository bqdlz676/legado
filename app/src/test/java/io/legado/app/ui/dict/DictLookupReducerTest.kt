package io.legado.app.ui.dict

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [DictLookupReducer] 状态机单测：逐 sealed 分支与边界推演归一、命中、拒绝与竞态丢弃。
 * 纯 JVM，不引平台 / 视图类型；断言都打到状态类型、词面、序号、计数与标记位，可失败。
 */
class DictLookupReducerTest {

    @Test
    fun `idle state carries empty query and zero candidate count`() {
        val state = DictLookupReducer.reduce(DictLookupState.Idle, DictLookupEvent.Reset)

        assertTrue(state is DictLookupState.Idle)
        assertEquals("", state.query)
        assertEquals(0, state.candidateCount)
        assertEquals(LookupReasonCode.IDLE, state.reasonCode)
    }

    @Test
    fun `trim and collapse internal whitespace into single space`() {
        val state = DictLookupReducer.reduce(
            DictLookupState.Idle,
            DictLookupEvent.InputChanged("  讀   書  "),
        )

        assertTrue(state is DictLookupState.Typing)
        assertEquals("读 书", state.query)
        assertEquals(0, state.candidateCount)
    }

    @Test
    fun `fullwidth ascii folds into halfwidth`() {
        val state = DictLookupReducer.reduce(
            DictLookupState.Idle,
            DictLookupEvent.InputChanged("ａｂｃ"),
        )

        assertTrue(state is DictLookupState.Typing)
        assertEquals("abc", state.query)
    }

    @Test
    fun `fullwidth space folds into ordinary space`() {
        val normalized = DictLookupReducer.normalizeQuery("書　本")

        assertEquals("书 本", normalized)
    }

    @Test
    fun `traditional highfrequency chars map to simplified`() {
        val state = DictLookupReducer.reduce(
            DictLookupState.Idle,
            DictLookupEvent.InputChanged("學者"),
        )

        assertTrue(state is DictLookupState.Typing)
        assertEquals("学者", state.query)
    }

    @Test
    fun `unmapped cjk char is kept untouched`() {
        val normalized = DictLookupReducer.normalizeQuery("龘")

        assertEquals("龘", normalized)
    }

    @Test
    fun `blank input returns to idle`() {
        val state = DictLookupReducer.reduce(
            DictLookupState.Idle,
            DictLookupEvent.InputChanged("   \t　 "),
        )

        assertTrue(state is DictLookupState.Idle)
        assertEquals("", state.query)
    }

    @Test
    fun `empty submitted query returns to idle`() {
        val state = DictLookupReducer.reduce(
            DictLookupState.Idle,
            DictLookupEvent.SubmitQuery("", requestSeq = 1L),
        )

        assertTrue(state is DictLookupState.Idle)
    }

    @Test
    fun `overlong typed input is rejected as too long`() {
        val overlong = "a".repeat(DictLookupLimits.MAX_QUERY_LENGTH + 1)

        val state = DictLookupReducer.reduce(
            DictLookupState.Idle,
            DictLookupEvent.InputChanged(overlong),
        )

        assertTrue(state is DictLookupState.TooLong)
        val rejected = state as DictLookupState.TooLong
        assertEquals(DictLookupLimits.MAX_QUERY_LENGTH + 1, rejected.rawLength)
        assertEquals(LookupReasonCode.TOO_LONG, state.reasonCode)
        assertTrue(rejected.reason.contains(DictLookupLimits.MAX_QUERY_LENGTH.toString()))
    }

    @Test
    fun `length at boundary is accepted into typing`() {
        val atBoundary = "a".repeat(DictLookupLimits.MAX_QUERY_LENGTH)

        val state = DictLookupReducer.reduce(
            DictLookupState.Idle,
            DictLookupEvent.InputChanged(atBoundary),
        )

        assertTrue(state is DictLookupState.Typing)
        assertEquals(DictLookupLimits.MAX_QUERY_LENGTH, state.query.length)
    }

    @Test
    fun `overlong submitted query is rejected without fetching`() {
        val overlong = "b".repeat(DictLookupLimits.MAX_QUERY_LENGTH + 1)

        val state = DictLookupReducer.reduce(
            DictLookupState.Idle,
            DictLookupEvent.SubmitQuery(overlong, requestSeq = 7L),
        )

        assertTrue(state is DictLookupState.TooLong)
        assertFalse(state is DictLookupState.Fetching)
    }

    @Test
    fun `valid submit enters fetching with request sequence`() {
        val state = DictLookupReducer.reduce(
            DictLookupState.Idle,
            DictLookupEvent.SubmitQuery("书", requestSeq = 1L),
        )

        assertTrue(state is DictLookupState.Fetching)
        assertEquals("书", state.query)
        assertEquals(1L, (state as DictLookupState.Fetching).requestSeq)
    }

    @Test
    fun `single candidate becomes single hit`() {
        val fetching = DictLookupState.Fetching("书", requestSeq = 1L)
        val ready = DictLookupEvent.CandidatesReady(
            requestSeq = 1L,
            query = "书",
            candidates = listOf(candidate("书", senseCount = 3)),
        )

        val state = DictLookupReducer.reduce(fetching, ready)

        assertTrue(state is DictLookupState.SingleHit)
        assertEquals("书", state.query)
        assertEquals(1, state.candidateCount)
        assertEquals("书", (state as DictLookupState.SingleHit).candidate.headword)
    }

    @Test
    fun `two candidates become ambiguous awaiting selection`() {
        val fetching = DictLookupState.Fetching("行", requestSeq = 2L)
        val ready = DictLookupEvent.CandidatesReady(
            requestSeq = 2L,
            query = "行",
            candidates = listOf(candidate("行人", 1), candidate("行列", 2)),
        )

        val state = DictLookupReducer.reduce(fetching, ready)

        assertTrue(state is DictLookupState.Ambiguous)
        val ambiguous = state as DictLookupState.Ambiguous
        assertEquals(2, ambiguous.totalCount)
        assertEquals(2, ambiguous.candidates.size)
        assertFalse(ambiguous.capped)
        assertEquals(LookupReasonCode.AMBIGUOUS, state.reasonCode)
    }

    @Test
    fun `empty candidate list becomes empty no-result state`() {
        val fetching = DictLookupState.Fetching("罕词", requestSeq = 3L)
        val ready = DictLookupEvent.CandidatesReady(3L, "罕词", emptyList())

        val state = DictLookupReducer.reduce(fetching, ready)

        assertTrue(state is DictLookupState.Empty)
        assertEquals("罕词", state.query)
        assertEquals(LookupReasonCode.NO_RESULT, state.reasonCode)
        assertTrue((state as DictLookupState.Empty).reason.isNotEmpty())
    }

    @Test
    fun `offline detection enters explicit offline state`() {
        val fetching = DictLookupState.Fetching("词", requestSeq = 4L)

        val state = DictLookupReducer.reduce(fetching, DictLookupEvent.Offline("词典源不可用"))

        assertTrue(state is DictLookupState.Offline)
        assertEquals("词", state.query)
        assertEquals(LookupReasonCode.OFFLINE, state.reasonCode)
        assertTrue((state as DictLookupState.Offline).reason.contains("词典源不可用"))
    }

    @Test
    fun `fetch failure enters failed state with failure code`() {
        val fetching = DictLookupState.Fetching("词", requestSeq = 5L)
        val failure = DictLookupEvent.FetchFailed(
            5L,
            LookupFailureCode.SOURCE_ERROR,
            "结果不可解析",
        )

        val state = DictLookupReducer.reduce(fetching, failure)

        assertTrue(state is DictLookupState.Failed)
        assertEquals("词", state.query)
        val failed = state as DictLookupState.Failed
        assertEquals(LookupFailureCode.SOURCE_ERROR, failed.failureCode)
        assertTrue(failed.reason.isNotEmpty())
    }

    @Test
    fun `stale candidates ready from older request are discarded`() {
        val fetching = DictLookupState.Fetching("旧词", requestSeq = 1L)
        val staleReady = DictLookupEvent.CandidatesReady(
            requestSeq = 99L,
            query = "旧词",
            candidates = listOf(candidate("旧词", 1)),
        )

        val state = DictLookupReducer.reduce(fetching, staleReady)

        assertTrue(state is DictLookupState.Fetching)
        assertEquals(1L, (state as DictLookupState.Fetching).requestSeq)
        assertEquals("旧词", state.query)
    }

    @Test
    fun `stale fetch failure from older request is discarded`() {
        val fetching = DictLookupState.Fetching("旧词", requestSeq = 1L)
        val staleFailure = DictLookupEvent.FetchFailed(99L, LookupFailureCode.TIMEOUT, "迟到超时")

        val state = DictLookupReducer.reduce(fetching, staleFailure)

        assertTrue(state is DictLookupState.Fetching)
        assertEquals(1L, (state as DictLookupState.Fetching).requestSeq)
    }

    @Test
    fun `newer request supersedes older late candidate ready`() {
        val first = DictLookupReducer.reduce(
            DictLookupState.Idle,
            DictLookupEvent.SubmitQuery("旧词", requestSeq = 1L),
        )
        val second = DictLookupReducer.reduce(
            first,
            DictLookupEvent.SubmitQuery("新词", requestSeq = 2L),
        )
        val lateReady = DictLookupEvent.CandidatesReady(
            requestSeq = 1L,
            query = "旧词",
            candidates = listOf(candidate("旧词", 1)),
        )

        val state = DictLookupReducer.reduce(second, lateReady)

        assertTrue(state is DictLookupState.Fetching)
        val fetching = state as DictLookupState.Fetching
        assertEquals(2L, fetching.requestSeq)
        assertEquals("新词", fetching.query)
    }

    @Test
    fun `candidates above cap keep total count and mark capped`() {
        val fetching = DictLookupState.Fetching("多", requestSeq = 6L)
        val many = (1..DictLookupLimits.MAX_CANDIDATES + 2).map {
            candidate("多义$it", senseCount = it)
        }
        val ready = DictLookupEvent.CandidatesReady(6L, "多", many)

        val state = DictLookupReducer.reduce(fetching, ready)

        assertTrue(state is DictLookupState.Ambiguous)
        val ambiguous = state as DictLookupState.Ambiguous
        assertEquals(DictLookupLimits.MAX_CANDIDATES + 2, ambiguous.totalCount)
        assertEquals(DictLookupLimits.MAX_CANDIDATES, ambiguous.candidates.size)
        assertTrue(ambiguous.capped)
        assertEquals(ambiguous.totalCount, state.candidateCount)
    }

    @Test
    fun `reset clears hit back to idle`() {
        val hit = DictLookupState.SingleHit("词", candidate("词", 2))

        val state = DictLookupReducer.reduce(hit, DictLookupEvent.Reset)

        assertTrue(state is DictLookupState.Idle)
        assertEquals("", state.query)
    }

    @Test
    fun `new input after failure re-enters typing`() {
        val failed = DictLookupState.Failed("旧词", LookupFailureCode.OTHER, "上次失败")

        val state = DictLookupReducer.reduce(failed, DictLookupEvent.InputChanged("新词"))

        assertTrue(state is DictLookupState.Typing)
        assertEquals("新词", state.query)
    }

    @Test
    fun `ready event word mismatch keeps fetching state query`() {
        val fetching = DictLookupState.Fetching("词面", requestSeq = 8L)
        val ready = DictLookupEvent.CandidatesReady(
            requestSeq = 8L,
            query = "另一词面",
            candidates = listOf(candidate("词面", 1)),
        )

        val state = DictLookupReducer.reduce(fetching, ready)

        assertTrue(state is DictLookupState.SingleHit)
        assertEquals("词面", state.query)
    }

    private fun candidate(headword: String, senseCount: Int): LookupCandidate =
        LookupCandidate(headword = headword, senseCount = senseCount)
}
