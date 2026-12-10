package io.legado.app.core.host.incensestep

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 燃时阶测试：五阶落阶、四个边界的等值归属、0/负/NaN/无穷/极大边界、幂等与统计空态。
 */
class IncenseStepHostTest {

    @Test
    fun `短时落入半刻`() {
        val host = IncenseStepHost()
        val out = host.classify(100.0)
        assertEquals(IncenseStepError.OK, out.errorCode)
        assertEquals(IncenseStep.BANKE, out.step)
        assertEquals(1, out.order)
    }

    @Test
    fun `边界 450 秒整归一刻左闭`() {
        val host = IncenseStepHost()
        val out = host.classify(450.0)
        assertEquals(IncenseStep.YIKE, out.step)
        assertEquals(2, out.order)
    }

    @Test
    fun `边界 900 秒整归一炷`() {
        val host = IncenseStepHost()
        val out = host.classify(900.0)
        assertEquals(IncenseStep.YIZHU, out.step)
        assertEquals(3, out.order)
    }

    @Test
    fun `边界 1800 秒整归半时`() {
        val host = IncenseStepHost()
        val out = host.classify(1800.0)
        assertEquals(IncenseStep.BANSHI, out.step)
        assertEquals(4, out.order)
    }

    @Test
    fun `边界 3600 秒整归一辰`() {
        val host = IncenseStepHost()
        val out = host.classify(3600.0)
        assertEquals(IncenseStep.YICHEN, out.step)
        assertEquals(5, out.order)
    }

    @Test
    fun `一刻区间内落一刻并给出余量`() {
        val host = IncenseStepHost()
        val out = host.classify(600.0)
        assertEquals(IncenseStep.YIKE, out.step)
        assertEquals(300.0, out.marginToNext, 1.0e-9)
    }

    @Test
    fun `一炷区间内归一炷`() {
        val host = IncenseStepHost()
        val out = host.classify(1200.0)
        assertEquals(IncenseStep.YIZHU, out.step)
    }

    @Test
    fun `半时区间内归半时`() {
        val host = IncenseStepHost()
        val out = host.classify(2400.0)
        assertEquals(IncenseStep.BANSHI, out.step)
    }

    @Test
    fun `极大有限时长归一辰不崩`() {
        val host = IncenseStepHost()
        val out = host.classify(1.0e6)
        assertEquals(IncenseStep.YICHEN, out.step)
        assertEquals(0.0, out.marginToNext, 1.0e-9)
    }

    @Test
    fun `零时长返回非法错误码`() {
        val host = IncenseStepHost()
        val out = host.classify(0.0)
        assertEquals(IncenseStepError.ERR_DURATION_ILLEGAL, out.errorCode)
        assertNull(out.step)
        assertEquals(0, out.order)
    }

    @Test
    fun `负时长返回非法错误码`() {
        val host = IncenseStepHost()
        val out = host.classify(-30.0)
        assertEquals(IncenseStepError.ERR_DURATION_ILLEGAL, out.errorCode)
    }

    @Test
    fun `NaN 时长返回 NaN 错误码`() {
        val host = IncenseStepHost()
        val out = host.classify(Double.NaN)
        assertEquals(IncenseStepError.ERR_DURATION_NAN, out.errorCode)
    }

    @Test
    fun `正无穷时长返回非法错误码`() {
        val host = IncenseStepHost()
        val out = host.classify(Double.POSITIVE_INFINITY)
        assertEquals(IncenseStepError.ERR_DURATION_ILLEGAL, out.errorCode)
    }

    @Test
    fun `相同时长两次判定一致幂等`() {
        val host = IncenseStepHost()
        val first = host.classify(720.0)
        val second = host.classify(720.0)
        assertEquals(first.step, second.step)
        assertEquals(first.order, second.order)
        assertEquals(first.marginToNext, second.marginToNext, 1.0e-12)
    }

    @Test
    fun `统计分阶累计且空态全零`() {
        val fresh = IncenseStepHost().snapshot()
        assertEquals(0L, fresh.totalCalls)
        assertEquals(0.0, fresh.averageOrder(), 1.0e-12)

        val host = IncenseStepHost()
        host.classify(100.0)
        host.classify(600.0)
        host.classify(Double.NaN)
        val stats = host.snapshot()
        assertEquals(3L, stats.totalCalls)
        assertEquals(2L, stats.matchedCalls)
        assertEquals(1L, stats.errorCalls)
        assertEquals(1L, stats.countOf(1))
        assertEquals(1L, stats.countOf(2))
        assertEquals(1L, stats.countOf(IncenseStepError.ERR_DURATION_NAN))
        assertTrue(stats.averageOrder() > 0.0)
    }

    @Test
    fun `batch classify keeps order and codes`() {
        val host = IncenseStepHost()
        val outs = host.classifyBatch(listOf(100.0, 600.0, 0.0))
        assertEquals(3, outs.size)
        assertEquals(IncenseStep.BANKE, outs[0].step)
        assertEquals(IncenseStep.YIKE, outs[1].step)
        assertEquals(IncenseStepError.ERR_DURATION_ILLEGAL, outs[2].errorCode)
    }

    @Test
    fun `boundary table lists five steps in order`() {
        val host = IncenseStepHost()
        val table = host.boundaryTable()
        assertEquals(5, table.size)
        assertEquals("半刻", table.first().label)
        assertEquals("一辰", table.last().label)
    }

    @Test
    fun `inspect lists fault codes for bad durations`() {
        val host = IncenseStepHost()
        assertTrue(host.inspect(Double.NaN).contains(IncenseStepError.ERR_DURATION_NAN))
        assertTrue(host.inspect(-1.0).contains(IncenseStepError.ERR_DURATION_ILLEGAL))
        assertTrue(host.inspect(100.0).isEmpty())
    }

    @Test
    fun `format margin and range description concrete`() {
        val host = IncenseStepHost()
        val out = host.classify(600.0)
        assertEquals("5:00", host.formatMargin(out))
        assertEquals("一刻：[450, 900) 秒", host.rangeDescription(2))
        assertEquals("", host.rangeDescription(99))
    }
}
