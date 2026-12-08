package io.legado.app.core.host.bamboodigitweight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 双权重包测试：覆盖正常、边界（0/1/极大/NaN）、非法入参、幂等、空态、等值归属。 */
class BamboodigitweightHostTest {

    private val host = BamboodigitweightHost()

    private fun candidates() = listOf(
        PlanCandidate("A", rodUse = 2.0, span = 8.0),
        PlanCandidate("B", rodUse = 8.0, span = 2.0),
        PlanCandidate("C", rodUse = 5.0, span = 5.0)
    )

    @Test
    fun `均衡方案返回成功结果`() {
        val r = host.rank(candidates(), WeightSchemes.KEY_BALANCED, topK = 3)
        assertTrue(r.ok)
        assertEquals(WeightCode.OK, r.code)
    }

    @Test
    fun `省筹优先把低用筹方案排到首位`() {
        val r = host.rank(candidates(), WeightSchemes.KEY_ROD_FIRST, topK = 3)
        assertEquals("A", r.topK.first().id)
    }

    @Test
    fun `TopK 条数不超过候选规模`() {
        val r = host.rank(candidates(), WeightSchemes.KEY_BALANCED, topK = 2)
        assertEquals(2, r.topK.size)
    }

    @Test
    fun `逐条贡献占比之和为一`() {
        val r = host.rank(candidates(), WeightSchemes.KEY_BALANCED, topK = 3)
        r.plans.forEach {
            assertEquals(1.0, it.rodShare + it.spanShare, 1e-9)
        }
    }

    @Test
    fun `用筹段占比落在零到一之间`() {
        val r = host.rank(candidates(), WeightSchemes.KEY_ROD_FIRST, topK = 3)
        r.plans.forEach {
            assertTrue(it.rodShare in 0.0..1.0)
            assertTrue(it.spanShare in 0.0..1.0)
        }
    }

    @Test
    fun `单候选归一化取中性零点五`() {
        val norm = host.normalized(listOf(4.0))
        assertEquals(0.5, norm.first(), 1e-12)
    }

    @Test
    fun `全员同指标归一化中性不偏袒`() {
        val r = host.rank(
            listOf(PlanCandidate("X", 5.0, 5.0), PlanCandidate("Y", 5.0, 5.0)),
            WeightSchemes.KEY_BALANCED,
            topK = 2
        )
        r.plans.forEach {
            assertEquals(0.5, it.rodShare, 1e-9)
            assertEquals(0.5, it.spanShare, 1e-9)
        }
    }

    @Test
    fun `空候选批返回空表兜底不抛异常`() {
        val r = host.rank(emptyList(), WeightSchemes.KEY_BALANCED, topK = 3)
        assertTrue(r.ok)
        assertTrue(r.plans.isEmpty())
        assertTrue(r.topK.isEmpty())
    }

    @Test
    fun `NaN 指标候选返回候选错误码`() {
        val bad = listOf(PlanCandidate("Z", Double.NaN, 3.0))
        val r = host.rank(bad, WeightSchemes.KEY_BALANCED, topK = 1)
        assertFalse(r.ok)
        assertEquals(WeightCode.BAD_CANDIDATE, r.code)
    }

    @Test
    fun `负用筹候选返回候选错误码`() {
        val bad = listOf(PlanCandidate("Z", -2.0, 3.0))
        val r = host.rank(bad, WeightSchemes.KEY_BALANCED, topK = 1)
        assertFalse(r.ok)
        assertEquals(WeightCode.BAD_CANDIDATE, r.code)
    }

    @Test
    fun `非法权重方案被判无效`() {
        val bad = WeightScheme("bad", rodWeight = 0.9, spanWeight = 0.9, label = "非法")
        assertFalse(host.isSchemeValid(bad))
    }

    @Test
    fun `TopK 大于候选规模时返回全量`() {
        val r = host.rank(candidates(), WeightSchemes.KEY_BALANCED, topK = 99)
        assertEquals(3, r.topK.size)
    }

    @Test
    fun `TopK 非正返回切片错误码`() {
        val r = host.rank(candidates(), WeightSchemes.KEY_BALANCED, topK = 0)
        assertFalse(r.ok)
        assertEquals(WeightCode.BAD_TOPK, r.code)
    }

    @Test
    fun `同一入参两次排序结果一致幂等`() {
        val first = host.rank(candidates(), WeightSchemes.KEY_ROD_FIRST, topK = 3)
        val second = host.rank(candidates(), WeightSchemes.KEY_ROD_FIRST, topK = 3)
        assertEquals(first, second)
    }

    @Test
    fun `名次从一起编号`() {
        val r = host.rank(candidates(), WeightSchemes.KEY_BALANCED, topK = 3)
        assertEquals(1, r.plans.first().rank)
        assertEquals(3, r.plans.last().rank)
    }

    @Test
    fun `两套权重方案可切换且排序有别`() {
        val balanced = host.rank(candidates(), WeightSchemes.KEY_BALANCED, topK = 3)
        val rodFirst = host.rank(candidates(), WeightSchemes.KEY_ROD_FIRST, topK = 3)
        assertEquals("均衡", balanced.schemeLabel)
        assertEquals("省筹优先", rodFirst.schemeLabel)
        assertEquals("A", rodFirst.topK.first().id)
    }

    @Test
    fun `均衡并列方案按编号升序兜底`() {
        val r = host.rank(candidates(), WeightSchemes.KEY_BALANCED, topK = 3)
        assertEquals(listOf("A", "B", "C"), r.plans.map { it.id })
    }

    @Test
    fun `打分记录两段贡献额可分解`() {
        val r = host.rank(candidates(), WeightSchemes.KEY_ROD_FIRST, topK = 1)
        val top = r.topK.first()
        assertTrue(top.rodContrib >= 0.0)
        assertTrue(top.spanContrib >= 0.0)
        assertEquals(top.score, top.rodContrib + top.spanContrib, 1e-9)
    }

    // 手算：候选非法判定为有限性失败或 `<0.0`；等于 0.0 不越界。
    // 单条 rodUse=0.0、span=0.0 极差为零，归一化取中性 0.5，方案合法应返回 OK。
    @Test
    fun `用筹摆幅恰好等于零下界仍判成功`() {
        val r = host.rank(
            listOf(PlanCandidate("zero", 0.0, 0.0)),
            WeightSchemes.KEY_BALANCED,
            topK = 1
        )
        assertTrue(r.ok)
        assertEquals(WeightCode.OK, r.code)
        assertEquals(0.5, r.plans.first().score, 1e-9)
    }

    // 手算：紧邻下界外第一值 -0.1 < 0.0 落 BAD_CANDIDATE；+∞ 非有限，先被
    // isFinite 拦下，不被静默夹紧，同落 BAD_CANDIDATE。
    @Test
    fun `紧邻零下界外第一值与正无穷均判候选非法`() {
        val neg = host.rank(
            listOf(PlanCandidate("neg", -0.1, 3.0)),
            WeightSchemes.KEY_BALANCED,
            topK = 1
        )
        assertFalse(neg.ok)
        assertEquals(WeightCode.BAD_CANDIDATE, neg.code)

        val inf = host.rank(
            listOf(PlanCandidate("inf", Double.POSITIVE_INFINITY, 3.0)),
            WeightSchemes.KEY_BALANCED,
            topK = 1
        )
        assertFalse(inf.ok)
        assertEquals(WeightCode.BAD_CANDIDATE, inf.code)
    }
}
