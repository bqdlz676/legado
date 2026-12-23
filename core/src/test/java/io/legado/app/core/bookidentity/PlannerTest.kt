package io.legado.app.core.bookidentity

import io.legado.app.core.bookidentity.match.CandidateScore
import io.legado.app.core.bookidentity.merge.MergePlan
import io.legado.app.core.bookidentity.merge.Planner
import io.legado.app.core.bookidentity.merge.ReportBuilder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 归组规划测试：覆盖最高分归组、未过阈值不合并、unmatched 夹紧、空矩阵与边界分。
 * 矩阵按单向指向构造：保留项不反向指向被并入项，避免自环翻转锚点。
 */
class PlannerTest {

    private fun s(score: Float) = CandidateScore(score, false, false, false)

    @Test
    fun `过阈值项归入分数最高的组`() {
        val scores = listOf(
            listOf(s(1f), s(0.5f), s(0.5f)),
            listOf(s(0.9f), s(1f), s(0.3f)),
            listOf(s(0.8f), s(0.3f), s(1f))
        )
        val plans = Planner.plan(scores)
        assertEquals(1, plans.size)
        assertEquals(0, plans[0].keepIndex)
        assertEquals(listOf(1, 2), plans[0].dropIndexes)
    }

    @Test
    fun `未过阈值不产生合并方案`() {
        val scores = listOf(
            listOf(s(1f), s(0.5f), s(0.5f)),
            listOf(s(0.5f), s(1f), s(0.5f)),
            listOf(s(0.5f), s(0.5f), s(1f))
        )
        assertTrue(Planner.plan(scores).isEmpty())
    }

    @Test
    fun `unmatched 负值夹紧到 0`() {
        val plans = listOf(MergePlan(0, listOf(1, 2, 3), "x"))
        val report = ReportBuilder.build(plans, 2)
        assertEquals(0, report.unmatched)
    }

    @Test
    fun `unmatched 为总数减并入数`() {
        val plans = listOf(MergePlan(0, listOf(1, 2), "x"))
        val report = ReportBuilder.build(plans, 5)
        assertEquals(3, report.unmatched)
    }

    @Test
    fun `部分过阈值时只合并命中项`() {
        val scores = listOf(
            listOf(s(1f), s(0.5f), s(0.5f), s(0.5f)),
            listOf(s(0.8f), s(1f), s(0.5f), s(0.5f)),
            listOf(s(0.5f), s(0.5f), s(1f), s(0.5f)),
            listOf(s(0.5f), s(0.5f), s(0.5f), s(1f))
        )
        val plans = Planner.plan(scores)
        assertEquals(1, plans.size)
        assertEquals(listOf(1), plans[0].dropIndexes)
    }

    @Test
    fun `空矩阵返回空方案`() {
        assertTrue(Planner.plan(emptyList()).isEmpty())
    }

    @Test
    fun `并入下标按升序输出`() {
        val scores = listOf(
            listOf(s(1f), s(0.5f), s(0.5f), s(0.5f)),
            listOf(s(0.8f), s(1f), s(0.5f), s(0.5f)),
            listOf(s(0.5f), s(0.5f), s(1f), s(0.5f)),
            listOf(s(0.8f), s(0.5f), s(0.5f), s(1f))
        )
        val plans = Planner.plan(scores)
        assertEquals(listOf(1, 3), plans[0].dropIndexes)
    }

    @Test
    fun `恰好等于阈值边界允许合并`() {
        val scores = listOf(
            listOf(s(1f), s(0.5f)),
            listOf(s(0.75f), s(1f))
        )
        assertEquals(1, Planner.plan(scores).size)
    }

    @Test
    fun `方案原因记录匹配依据`() {
        val scores = listOf(
            listOf(s(1f), s(0.5f)),
            listOf(s(0.9f), s(1f))
        )
        val reason = Planner.plan(scores)[0].reason
        assertTrue(reason.isNotBlank())
    }

    @Test
    fun `两个方案的并入数量累计计算 unmatched`() {
        val plans = listOf(
            MergePlan(0, listOf(1, 2), "x"),
            MergePlan(3, listOf(4), "y")
        )
        val report = ReportBuilder.build(plans, 5)
        assertEquals(2, report.unmatched)
    }

    @Test
    fun `对角线自评分不参与归组`() {
        val scores = listOf(
            listOf(s(1f), s(0.5f)),
            listOf(s(0.5f), s(1f))
        )
        assertTrue(Planner.plan(scores).isEmpty())
    }

    @Test
    fun `总数为 0 时 unmatched 为 0`() {
        val report = ReportBuilder.build(emptyList(), 0)
        assertEquals(0, report.unmatched)
    }
}
