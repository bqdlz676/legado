package io.legado.app.core.host.penrackform

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 笔架山·形制推算测试：覆盖正常、边界（0/1/极大/NaN）、非法入参、幂等、空态、等值归属。
 */
class PenrackformHostTest {

    private val host = PenrackformHost()

    /** 正常入参：五峰三百长六十高，应推算成功。 */
    @Test
    fun `正常入参返回成功码`() {
        val result = host.evaluate(300.0, 60.0, 5)
        assertEquals(PenrackformCode.OK, result.code)
    }

    /** 凹槽数：N 峰对应 N-1 槽，五峰应得四槽。 */
    @Test
    fun `凹槽总数等于峰数减一`() {
        val result = host.evaluate(300.0, 60.0, 5)
        assertEquals(4, result.grooves)
    }

    /** 槽宽达标：三百长四槽，槽宽七十五，远超最小槽宽，四槽均可架笔。 */
    @Test
    fun `槽宽达标时可架笔数等于凹槽数`() {
        val result = host.evaluate(300.0, 60.0, 5)
        assertEquals(4, result.capacity)
    }

    /** 底面积：正值且按峰数×足宽×足深推得，不为零。 */
    @Test
    fun `底面接触面积为正`() {
        val result = host.evaluate(300.0, 60.0, 5)
        assertTrue(result.baseArea > 0.0)
    }

    /** 架长 NaN：返 NaN 错误码，不抛异常。 */
    @Test
    fun `架长为 NaN 返回非法码`() {
        val result = host.evaluate(Double.NaN, 60.0, 5)
        assertEquals(PenrackformCode.ERR_NAN, result.code)
    }

    /** 峰高 NaN：同样返 NaN 错误码。 */
    @Test
    fun `峰高为 NaN 返回非法码`() {
        val result = host.evaluate(300.0, Double.NaN, 5)
        assertEquals(PenrackformCode.ERR_NAN, result.code)
    }

    /** 架长为负：返负值错误码。 */
    @Test
    fun `架长为负返回负值码`() {
        val result = host.evaluate(-10.0, 60.0, 5)
        assertEquals(PenrackformCode.ERR_NEGATIVE, result.code)
    }

    /** 峰高为负：返负值错误码。 */
    @Test
    fun `峰高为负返回负值码`() {
        val result = host.evaluate(300.0, -6.0, 5)
        assertEquals(PenrackformCode.ERR_NEGATIVE, result.code)
    }

    /** 峰数为零：返零峰错误码。 */
    @Test
    fun `峰数为零返回零峰码`() {
        val result = host.evaluate(300.0, 60.0, 0)
        assertEquals(PenrackformCode.ERR_ZERO_COUNT, result.code)
    }

    /** 架长超上限：返超尺寸错误码。 */
    @Test
    fun `架长超上限返回超尺寸码`() {
        val result = host.evaluate(3000.0, 60.0, 5)
        assertEquals(PenrackformCode.ERR_OVERSIZE, result.code)
    }

    /** 峰数超上限：返超尺寸错误码。 */
    @Test
    fun `峰数超上限返回超尺寸码`() {
        val result = host.evaluate(300.0, 60.0, 40)
        assertEquals(PenrackformCode.ERR_OVERSIZE, result.code)
    }

    /** 架长低于下限：返极微错误码。 */
    @Test
    fun `架长低于下限返回极微码`() {
        val result = host.evaluate(5.0, 60.0, 5)
        assertEquals(PenrackformCode.ERR_TINY, result.code)
    }

    /** 峰高低于下限：返极微错误码。 */
    @Test
    fun `峰高低于下限返回极微码`() {
        val result = host.evaluate(300.0, 3.0, 5)
        assertEquals(PenrackformCode.ERR_TINY, result.code)
    }

    /** 单峰边界：一峰无槽，凹槽与可架笔数均为零，不除零。 */
    @Test
    fun `单峰架无凹槽且可架笔数为零`() {
        val result = host.evaluate(300.0, 60.0, 1)
        assertEquals(0, result.grooves)
        assertEquals(0, result.capacity)
    }

    /** 幂等：同一入参连算两次，字段一致。 */
    @Test
    fun `同一入参复算结果一致`() {
        assertTrue(host.isIdempotent(PenrackformInput(300.0, 60.0, 5)))
    }

    /** 失败结果字段回退零值：不残留上一次推算数值。 */
    @Test
    fun `失败结果数值字段回退零`() {
        val result = host.evaluate(-1.0, 60.0, 5)
        assertEquals(0, result.grooves)
        assertEquals(0, result.capacity)
        assertEquals(0.0, result.baseArea, 1e-9)
    }

    /** 批量推算：条数与顺序保持不变。 */
    @Test
    fun `批量推算保持入参顺序`() {
        val inputs = listOf(
            PenrackformInput(300.0, 60.0, 5),
            PenrackformInput(-1.0, 60.0, 5),
        )
        val results = host.evaluateAll(inputs)
        assertEquals(2, results.size)
        assertEquals(PenrackformCode.OK, results[0].code)
        assertEquals(PenrackformCode.ERR_NEGATIVE, results[1].code)
    }

    /** 汇总：成功与失败条数分别计数。 */
    @Test
    fun `汇总统计成败条数`() {
        val stats = PenrackformStats()
        stats.record(host.evaluate(300.0, 60.0, 5))
        stats.record(host.evaluate(-1.0, 60.0, 5))
        val report = stats.summarize()
        assertEquals(2, report.total)
        assertEquals(1, report.success)
        assertEquals(1, report.fail)
    }

    @Test
    fun `calc helpers direct`() {
        assertEquals(30.0, PenrackformCalc.footWidth(300.0, 5), 1e-9)
        assertEquals(33.0, PenrackformCalc.footDepth(60.0), 1e-9)
        assertEquals(990.0, PenrackformCalc.singleFootArea(300.0, 60.0, 5), 1e-9)
        assertTrue(PenrackformCalc.isLengthWithin(300.0))
        assertTrue(PenrackformCalc.isHeightWithin(60.0))
        assertTrue(PenrackformCalc.isCountWithin(5))
        assertTrue(PenrackformCalc.holdsOnePen(75.0))
        assertFalse(PenrackformCalc.holdsOnePen(3.0))
        assertEquals("宽槽", PenrackformCalc.grooveWidthLabel(75.0))
        assertEquals("窄槽难架笔", PenrackformCalc.grooveWidthLabel(3.0))
        assertEquals("无槽", PenrackformCalc.grooveWidthLabel(0.0))
    }

    @Test
    fun `host filters widest describe`() {
        val ok = host.evaluate(300.0, 60.0, 5)
        val bad = host.evaluate(-1.0, 60.0, 5)
        val results = listOf(ok, bad)
        assertEquals(1, host.filterCapable(results).size)
        assertEquals(75.0, host.widestGroove(results), 1e-9)
        assertTrue(host.describe(PenrackformInput(300.0, 60.0, 5)).contains("槽4 道"))
        assertTrue(host.describe(PenrackformInput(-1.0, 60.0, 5)).startsWith("形制未成立："))
    }
}
