package io.legado.app.ui.dict

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [DictRankPlanner] 候选去重排序状态机单测：逐 sealed 分支与边界推演完全 / 前缀 /
 * 其余三级命中、同词条去重留最高权重、权重与词面并列确定序、空查询 / 纯空白查询 /
 * 空白词条 / 负权重 / 非正上限拒绝、超上限截断留痕、恰长不截、空集、打乱同序、幂等。
 * 纯 JVM，不引平台 / 视图类型；断言都打到状态类型、原因码、词面、权重、层级与计数，可失败。
 */
class DictRankPlannerTest {

    private fun candidate(headword: String, weight: Int): DictRankCandidate =
        DictRankCandidate(headword = headword, weight = weight)

    private fun planned(state: DictRankState): DictRankState.Planned =
        state as DictRankState.Planned

    private fun rejected(state: DictRankState): DictRankState.Rejected =
        state as DictRankState.Rejected

    @Test
    fun `exact match outranks prefix even with lower weight`() {
        val state = DictRankPlanner.plan(
            query = "山",
            candidates = listOf(
                candidate("山头", 5),
                candidate("山", 1),
            ),
            limit = 5,
        )

        assertTrue(state is DictRankState.Planned)
        val result = planned(state)
        assertEquals("山", result.candidates[0].headword)
        assertEquals(DictRankMatchTier.EXACT, result.candidates[0].tier)
        assertEquals("山头", result.candidates[1].headword)
        assertEquals(DictRankMatchTier.PREFIX, result.candidates[1].tier)
    }

    @Test
    fun `prefix outranks other tier`() {
        val state = DictRankPlanner.plan(
            query = "山",
            candidates = listOf(
                candidate("水", 9),
                candidate("山岗", 3),
            ),
            limit = 5,
        )

        assertTrue(state is DictRankState.Planned)
        val result = planned(state)
        assertEquals("山岗", result.candidates[0].headword)
        assertEquals(DictRankMatchTier.PREFIX, result.candidates[0].tier)
        assertEquals("水", result.candidates[1].headword)
        assertEquals(DictRankMatchTier.OTHER, result.candidates[1].tier)
    }

    @Test
    fun `same headword dedupe keeps max weight`() {
        val state = DictRankPlanner.plan(
            query = "山",
            candidates = listOf(
                candidate("山", 2),
                candidate("山", 7),
            ),
            limit = 5,
        )

        assertTrue(state is DictRankState.Planned)
        val result = planned(state)
        assertEquals(1, result.candidates.size)
        assertEquals(7, result.candidates[0].weight)
    }

    @Test
    fun `higher weight outranks lower within same tier`() {
        val state = DictRankPlanner.plan(
            query = "山",
            candidates = listOf(
                candidate("山脚", 3),
                candidate("山峰", 9),
            ),
            limit = 5,
        )

        assertTrue(state is DictRankState.Planned)
        val result = planned(state)
        assertEquals("山峰", result.candidates[0].headword)
        assertEquals(9, result.candidates[0].weight)
        assertEquals("山脚", result.candidates[1].headword)
        assertEquals(3, result.candidates[1].weight)
    }

    @Test
    fun `equal weight tie broken by headword ascending`() {
        val state = DictRankPlanner.plan(
            query = "云",
            candidates = listOf(
                candidate("乙云外", 4),
                candidate("甲云边", 4),
            ),
            limit = 5,
        )

        assertTrue(state is DictRankState.Planned)
        val result = planned(state)
        // 平权按码位序：乙云外 U+4E59 < 甲云边 U+7532。
        assertEquals("乙云外", result.candidates[0].headword)
        assertEquals("甲云边", result.candidates[1].headword)
    }

    @Test
    fun `exact and prefix equal weight exact first`() {
        val state = DictRankPlanner.plan(
            query = "山",
            candidates = listOf(
                candidate("山峰", 3),
                candidate("山", 3),
            ),
            limit = 5,
        )

        assertTrue(state is DictRankState.Planned)
        val result = planned(state)
        assertEquals(DictRankMatchTier.EXACT, result.candidates[0].tier)
        assertEquals("山", result.candidates[0].headword)
        assertEquals(DictRankMatchTier.PREFIX, result.candidates[1].tier)
    }

    @Test
    fun `empty query rejected`() {
        val state = DictRankPlanner.plan(
            query = "",
            candidates = listOf(candidate("山", 1)),
            limit = 5,
        )

        assertTrue(state is DictRankState.Rejected)
        val result = rejected(state)
        assertEquals(DictRankReasonCode.EMPTY_QUERY, result.reasonCode)
        assertEquals("", result.offending)
    }

    @Test
    fun `blank only query rejected with distinct code`() {
        val state = DictRankPlanner.plan(
            query = "   ",
            candidates = listOf(candidate("山", 1)),
            limit = 5,
        )

        assertTrue(state is DictRankState.Rejected)
        val result = rejected(state)
        assertEquals(DictRankReasonCode.BLANK_QUERY, result.reasonCode)
        assertTrue(result.reasonCode != DictRankReasonCode.EMPTY_QUERY)
    }

    @Test
    fun `blank headword candidate rejected`() {
        val state = DictRankPlanner.plan(
            query = "山",
            candidates = listOf(candidate("  ", 1)),
            limit = 5,
        )

        assertTrue(state is DictRankState.Rejected)
        val result = rejected(state)
        assertEquals(DictRankReasonCode.BLANK_HEADWORD, result.reasonCode)
        assertEquals("  ", result.offending)
    }

    @Test
    fun `negative weight rejected carries offending headword`() {
        val state = DictRankPlanner.plan(
            query = "山",
            candidates = listOf(candidate("山", -1)),
            limit = 5,
        )

        assertTrue(state is DictRankState.Rejected)
        val result = rejected(state)
        assertEquals(DictRankReasonCode.NEGATIVE_WEIGHT, result.reasonCode)
        assertEquals("山", result.offending)
        assertTrue(result.reason.contains("-1"))
    }

    @Test
    fun `over cap truncates and traces dropped count`() {
        val state = DictRankPlanner.plan(
            query = "山",
            candidates = listOf(
                candidate("山", 5),
                candidate("山头", 4),
                candidate("山脚", 3),
                candidate("山峰", 2),
                candidate("山间", 1),
            ),
            limit = 3,
        )

        assertTrue(state is DictRankState.Planned)
        val result = planned(state)
        assertEquals(3, result.candidates.size)
        assertEquals(5, result.totalCount)
        assertTrue(result.capped)
        assertEquals(2, result.droppedCount)
    }

    @Test
    fun `exactly at limit not capped`() {
        val state = DictRankPlanner.plan(
            query = "山",
            candidates = listOf(
                candidate("山", 5),
                candidate("山头", 4),
                candidate("山脚", 3),
            ),
            limit = 3,
        )

        assertTrue(state is DictRankState.Planned)
        val result = planned(state)
        assertEquals(3, result.candidates.size)
        assertEquals(3, result.totalCount)
        assertTrue(!result.capped)
        assertEquals(0, result.droppedCount)
    }

    @Test
    fun `empty candidate list planned empty`() {
        val state = DictRankPlanner.plan(
            query = "山",
            candidates = emptyList<DictRankCandidate>(),
            limit = 5,
        )

        assertTrue(state is DictRankState.Planned)
        val result = planned(state)
        assertTrue(result.candidates.isEmpty())
        assertEquals(0, result.totalCount)
        assertTrue(!result.capped)
        assertEquals(0, result.droppedCount)
    }

    @Test
    fun `non positive limit rejected`() {
        val zeroLimit = DictRankPlanner.plan(
            query = "山",
            candidates = listOf(candidate("山", 1)),
            limit = 0,
        )

        assertTrue(zeroLimit is DictRankState.Rejected)
        assertEquals(DictRankReasonCode.LIMIT_NON_POSITIVE, rejected(zeroLimit).reasonCode)

        val negativeLimit = DictRankPlanner.plan(
            query = "山",
            candidates = listOf(candidate("山", 1)),
            limit = -2,
        )

        assertTrue(negativeLimit is DictRankState.Rejected)
        assertEquals(DictRankReasonCode.LIMIT_NON_POSITIVE, rejected(negativeLimit).reasonCode)
    }

    @Test
    fun `shuffled input produces same plan`() {
        val first = DictRankPlanner.plan(
            query = "山",
            candidates = listOf(
                candidate("山", 5),
                candidate("山头", 4),
                candidate("山脚", 3),
                candidate("水", 9),
            ),
            limit = 5,
        )
        val second = DictRankPlanner.plan(
            query = "山",
            candidates = listOf(
                candidate("水", 9),
                candidate("山脚", 3),
                candidate("山", 5),
                candidate("山头", 4),
            ),
            limit = 5,
        )

        val left = planned(first)
        val right = planned(second)
        assertEquals(left.candidates.map { it.headword }, right.candidates.map { it.headword })
        assertEquals(left.candidates.map { it.weight }, right.candidates.map { it.weight })
        assertEquals(left.totalCount, right.totalCount)
        assertEquals(left.capped, right.capped)
    }

    @Test
    fun `distinct headwords same weight both retained`() {
        val state = DictRankPlanner.plan(
            query = "云",
            candidates = listOf(
                candidate("云边", 4),
                candidate("云外", 4),
            ),
            limit = 5,
        )

        assertTrue(state is DictRankState.Planned)
        val result = planned(state)
        assertEquals(2, result.candidates.size)
        assertEquals(setOf("云边", "云外"), result.candidates.map { it.headword }.toSet())
    }

    @Test
    fun `other tier candidate kept when no exact or prefix`() {
        val state = DictRankPlanner.plan(
            query = "云",
            candidates = listOf(candidate("雨", 2)),
            limit = 5,
        )

        assertTrue(state is DictRankState.Planned)
        val result = planned(state)
        assertEquals(1, result.candidates.size)
        assertEquals(DictRankMatchTier.OTHER, result.candidates[0].tier)
    }

    @Test
    fun `planned result is idempotent`() {
        val candidates = listOf(
            candidate("山", 5),
            candidate("山头", 4),
            candidate("水", 9),
        )
        val first = DictRankPlanner.plan("山", candidates, 5)
        val second = DictRankPlanner.plan("山", candidates, 5)

        assertEquals(planned(first).candidates.map { it.headword }, planned(second).candidates.map { it.headword })
        assertEquals(planned(first).totalCount, planned(second).totalCount)
        assertEquals(planned(first).capped, planned(second).capped)
    }

    @Test
    fun `dedupe tie keeps single entry deterministic`() {
        val state = DictRankPlanner.plan(
            query = "山",
            candidates = listOf(
                candidate("山", 4),
                candidate("山", 4),
            ),
            limit = 5,
        )

        assertTrue(state is DictRankState.Planned)
        val result = planned(state)
        assertEquals(1, result.candidates.size)
        assertEquals(4, result.candidates[0].weight)
        assertEquals(DictRankMatchTier.EXACT, result.candidates[0].tier)
    }

    @Test
    fun `rejected state keeps query trace`() {
        val state = DictRankPlanner.plan(
            query = "山",
            candidates = listOf(candidate("山", -3)),
            limit = 5,
        )

        assertTrue(state is DictRankState.Rejected)
        val result = rejected(state)
        assertEquals("山", result.query)
        assertTrue(result.reasonCode == DictRankReasonCode.NEGATIVE_WEIGHT)
    }
}
