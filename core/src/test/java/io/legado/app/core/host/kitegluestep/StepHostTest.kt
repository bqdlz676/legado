package io.legado.app.core.host.kitegluestep

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * kitegluestep 扎糊分阶单测。
 * 覆盖：五段落阶、四条边界等值归属、非法入参、幂等、空态、分布统计。
 */
class StepHostTest {

    private val host = StepHost()
    private val stats = StepStatsHost()

    @Test
    fun `粗竹归削竹阶`() {
        val r = host.classify(10.0)
        assertTrue(r.ok)
        assertEquals(STEP_INDEX_CUT, r.stageIndex)
        assertEquals("削竹", r.stageName)
    }

    @Test
    fun `中上直径归绑扎阶`() {
        val r = host.classify(6.0)
        assertEquals(STEP_INDEX_BIND, r.stageIndex)
    }

    @Test
    fun `中等直径归糊面阶`() {
        val r = host.classify(4.0)
        assertEquals(STEP_INDEX_PASTE, r.stageIndex)
    }

    @Test
    fun `较细直径归绘彩阶`() {
        val r = host.classify(2.0)
        assertEquals(STEP_INDEX_PAINT, r.stageIndex)
    }

    @Test
    fun `最细直径归调重阶`() {
        val r = host.classify(1.0)
        assertEquals(STEP_INDEX_BALANCE, r.stageIndex)
    }

    @Test
    fun `边界八毫米归高阶削竹`() {
        val r = host.classify(STEP_BOUND_TOP)
        assertEquals(STEP_INDEX_CUT, r.stageIndex)
        assertTrue(r.hitBoundary)
    }

    @Test
    fun `边界五毫米归高阶绑扎`() {
        val r = host.classify(STEP_BOUND_UPPER_MID)
        assertEquals(STEP_INDEX_BIND, r.stageIndex)
        assertTrue(r.hitBoundary)
    }

    @Test
    fun `边界三毫米归高阶糊面`() {
        val r = host.classify(STEP_BOUND_LOWER_MID)
        assertEquals(STEP_INDEX_PASTE, r.stageIndex)
        assertTrue(r.hitBoundary)
    }

    @Test
    fun `边界一点五毫米归高阶绘彩`() {
        val r = host.classify(STEP_BOUND_FINE)
        assertEquals(STEP_INDEX_PAINT, r.stageIndex)
        assertTrue(r.hitBoundary)
    }

    @Test
    fun `零直径判非法不抛异常`() {
        val r = host.classify(0.0)
        assertFalse(r.ok)
        assertEquals(STEP_CODE_NON_POS, r.code)
        assertEquals(0, r.stageIndex)
    }

    @Test
    fun `负直径判非法`() {
        val r = host.classify(-2.0)
        assertEquals(STEP_CODE_NON_POS, r.code)
    }

    @Test
    fun `NaN 直径单独成码`() {
        val r = host.classify(Double.NaN)
        assertEquals(STEP_CODE_NAN, r.code)
    }

    @Test
    fun `正负无穷直径落非法码不误落削竹阶`() {
        val pos = host.classify(Double.POSITIVE_INFINITY)
        assertFalse(pos.ok)
        assertEquals(STEP_CODE_NAN, pos.code)
        val neg = host.classify(Double.NEGATIVE_INFINITY)
        assertFalse(neg.ok)
        assertEquals(STEP_CODE_NAN, neg.code)
        assertFalse(host.isValidDiameter(Double.POSITIVE_INFINITY))
        assertFalse(host.isValidDiameter(Double.NEGATIVE_INFINITY))
        assertFalse(host.isValidDiameter(Double.NaN))
    }

    @Test
    fun `非边界值不打边界标记`() {
        assertFalse(host.classify(6.4).hitBoundary)
    }

    @Test
    fun `极大直径仍落削竹阶不崩溃`() {
        val r = host.classify(100000.0)
        assertEquals(STEP_INDEX_CUT, r.stageIndex)
    }

    @Test
    fun `同一直径重复落阶结果一致即幂等`() {
        assertEquals(host.classify(4.6), host.classify(4.6))
    }

    @Test
    fun `批量分阶单条非法不影响其他条`() {
        val out = host.classifyBatch(
            listOf(
                StepParams(10.0),
                StepParams(Double.NaN),
                StepParams(2.0)
            )
        )
        assertEquals(3, out.size)
        assertEquals(2, out.count { it.ok })
    }

    @Test
    fun `空批统计回零值`() {
        val s = stats.summarize(emptyList())
        assertEquals(0, s.total)
        assertEquals(0, s.dominantStage)
    }

    @Test
    fun `统计按阶分组并定主导阶`() {
        val out = host.classifyBatch(
            listOf(
                StepParams(10.0),
                StepParams(6.0),
                StepParams(6.5),
                StepParams(2.0)
            )
        )
        val s = stats.summarize(out)
        assertEquals(4, s.okCount)
        assertEquals(STEP_INDEX_BIND, s.dominantStage)
        assertEquals("绑扎", s.dominantName)
    }

    @Test
    fun `各阶占比合计为一`() {
        val out = host.classifyBatch(
            listOf(StepParams(10.0), StepParams(4.0), StepParams(1.0))
        )
        val ratio = stats.ratioByStage(out)
        assertEquals(1.0, ratio.values.sum(), 1e-12)
    }

    @Test
    fun `相邻阶位递进判断`() {
        assertTrue(host.isForwardOrder(STEP_INDEX_CUT, STEP_INDEX_BIND))
        assertFalse(host.isForwardOrder(STEP_INDEX_CUT, STEP_INDEX_PASTE))
    }

    @Test
    fun `非法条数单列统计`() {
        val out = host.classifyBatch(
            listOf(StepParams(10.0), StepParams(Double.NaN), StepParams(0.0))
        )
        assertEquals(2, stats.invalidCount(out))
    }

    @Test
    fun `边界命中条数按边界标记累计`() {
        val out = host.classifyBatch(
            listOf(StepParams(STEP_BOUND_TOP), StepParams(6.4))
        )
        assertEquals(1, stats.boundaryHits(out))
    }

    @Test
    fun `粗料占比为削竹绑扎两档比有效条`() {
        val out = host.classifyBatch(
            listOf(StepParams(10.0), StepParams(6.0), StepParams(2.0))
        )
        assertEquals(2.0 / 3.0, stats.roughStageRate(out), 1e-12)
    }

    @Test
    fun `五阶条数列表缺阶补零`() {
        val out = host.classifyBatch(
            listOf(StepParams(10.0), StepParams(6.0), StepParams(2.0))
        )
        assertEquals(listOf(1, 1, 0, 1, 0), stats.stageCountList(out))
    }

    @Test
    fun `空序列递进判定为真`() {
        assertTrue(host.isForwardSequence(emptyList()))
    }

    @Test
    fun `越界阶位名称回未定阶`() {
        assertEquals("未定阶", host.stageNameOf(9))
    }
}
