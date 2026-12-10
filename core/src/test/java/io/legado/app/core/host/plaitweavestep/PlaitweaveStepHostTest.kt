package io.legado.app.core.host.plaitweavestep

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 编辫分阶验收：五阶落位、边界归属、非法入参、幂等与统计汇总。 */
class PlaitweaveStepHostTest {

    private val host = PlaitweaveStepHost()
    private val statsHost = PlaitweaveStepStatsHost()

    @Test
    fun `细茎落入选草阶`() {
        val r = host.classify(PlaitweaveStepInput(0.5))
        assertEquals(PlaitStep.SORT, r.step)
        assertTrue(r.valid)
    }

    @Test
    fun `边界一归高阶落入浸泡阶`() {
        val r = host.classify(PlaitweaveStepInput(1.0))
        assertEquals(PlaitStep.SOAK, r.step)
    }

    @Test
    fun `浸泡阶中段落位`() {
        val r = host.classify(PlaitweaveStepInput(1.4))
        assertEquals(PlaitStep.SOAK, r.step)
    }

    @Test
    fun `边界二归高阶落入起头阶`() {
        val r = host.classify(PlaitweaveStepInput(1.8))
        assertEquals(PlaitStep.START, r.step)
    }

    @Test
    fun `起头阶中段落位`() {
        val r = host.classify(PlaitweaveStepInput(2.2))
        assertEquals(PlaitStep.START, r.step)
    }

    @Test
    fun `边界三归高阶落入编辫阶`() {
        val r = host.classify(PlaitweaveStepInput(2.6))
        assertEquals(PlaitStep.BRAID, r.step)
    }

    @Test
    fun `编辫阶中段落位`() {
        val r = host.classify(PlaitweaveStepInput(3.1))
        assertEquals(PlaitStep.BRAID, r.step)
    }

    @Test
    fun `边界四归高阶落入收边阶`() {
        val r = host.classify(PlaitweaveStepInput(3.6))
        assertEquals(PlaitStep.EDGE, r.step)
    }

    @Test
    fun `粗茎落入收边阶`() {
        val r = host.classify(PlaitweaveStepInput(5.0))
        assertEquals(PlaitStep.EDGE, r.step)
    }

    @Test
    fun `NaN 茎径返回 NaN 错误码`() {
        val r = host.classify(PlaitweaveStepInput(Double.NaN))
        assertEquals(PlaitweaveStepConst.CODE_NAN, r.code)
        assertFalse(r.valid)
    }

    @Test
    fun `负茎径返回非正错误码`() {
        val r = host.classify(PlaitweaveStepInput(-0.5))
        assertEquals(PlaitweaveStepConst.CODE_NON_POSITIVE, r.code)
    }

    @Test
    fun `零茎径返回非正错误码`() {
        val r = host.classify(PlaitweaveStepInput(0.0))
        assertEquals(PlaitweaveStepConst.CODE_NON_POSITIVE, r.code)
    }

    @Test
    fun `超上限茎径返回超界错误码`() {
        val r = host.classify(PlaitweaveStepInput(7.0))
        assertEquals(PlaitweaveStepConst.CODE_OVER, r.code)
    }

    @Test
    fun `同入参两次落阶一致幂等`() {
        val a = host.classify(PlaitweaveStepInput(2.2))
        val b = host.classify(PlaitweaveStepInput(2.2))
        assertEquals(a.step, b.step)
        assertEquals(a.hitBoundary, b.hitBoundary)
    }

    @Test
    fun `恰在边界上命中标记为真`() {
        val r = host.classify(PlaitweaveStepInput(1.0))
        assertTrue(r.hitBoundary)
    }

    @Test
    fun `剩余工序路线从当前阶起排`() {
        val r = host.classify(PlaitweaveStepInput(2.2))
        assertEquals(listOf("起头", "编辫", "收边"), r.route)
    }

    @Test
    fun `容差以下仍留在低阶`() {
        val r = host.classify(PlaitweaveStepInput(0.999999999))
        assertEquals(PlaitStep.SORT, r.step)
    }

    @Test
    fun `容差以上进入高阶`() {
        val r = host.classify(PlaitweaveStepInput(1.000000001))
        assertEquals(PlaitStep.SOAK, r.step)
    }

    @Test
    fun `批量统计各阶条数之和等于有效条数`() {
        val batch = host.classifyBatch(
            listOf(
                PlaitweaveStepInput(0.5),
                PlaitweaveStepInput(1.4),
                PlaitweaveStepInput(2.2),
                PlaitweaveStepInput(3.1),
                PlaitweaveStepInput(3.6)
            )
        )
        val s = statsHost.tally(batch)
        val bandSum = s.bands.sumOf { it.count }
        assertEquals(s.validCount, bandSum)
        assertEquals(5, s.validCount)
    }

    @Test
    fun `边界命中条数被统计`() {
        val batch = host.classifyBatch(
            listOf(
                PlaitweaveStepInput(1.0),
                PlaitweaveStepInput(2.6),
                PlaitweaveStepInput(2.2)
            )
        )
        val s = statsHost.tally(batch)
        assertEquals(2, s.boundaryHits)
    }
}
