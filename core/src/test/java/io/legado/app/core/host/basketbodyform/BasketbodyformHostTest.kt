package io.legado.app.core.host.basketbodyform

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 篓身形制测试：覆盖正常计算、边界 0/1/极大/NaN、非法入参、幂等、空态、统计分流。
 * 断言尽量按区间核验，避免把 π 近似误差写成硬相等。
 */
class BasketbodyformHostTest {

    private val host = BasketbodyformHost()

    // 正常样例：三项均在工艺区间内，必须成功且工艺字段为正
    @Test
    fun `正常样例计算成功`() {
        val out = host.evaluate(BasketBodyFormInput(300.0, 400.0, 5.0))
        assertEquals(FormErrorCode.OK, out.errorCode)
        assertTrue(out.totalStripLengthMm > 0.0)
        assertTrue(out.volumeMm3 > 0.0)
        assertTrue(out.consumptionPerVolume > 0.0)
        assertTrue(out.loadLimitN > 0.0)
    }

    // 总长 = 竖篾总长 + 横篾总长；按公式独立复算区间内核验
    @Test
    fun `总长为竖横篾之和`() {
        val out = host.evaluate(BasketBodyFormInput(300.0, 400.0, 5.0))
        val expectedVertical = 189
        val expectedHorizontal = 80
        assertEquals(expectedVertical, out.verticalCount)
        assertEquals(expectedHorizontal, out.horizontalCount)
        val expectPerimeter = Math.PI * 300.0
        val expectTotal = expectedVertical * 400.0 + expectedHorizontal * expectPerimeter
        assertTrue(Math.abs(out.totalStripLengthMm - expectTotal) < 1.0)
    }

    // 单位容积耗篾为总长除以容积，量级与正号双向核验
    @Test
    fun `耗篾等于总长除容积`() {
        val out = host.evaluate(BasketBodyFormInput(240.0, 320.0, 4.0))
        val expect = out.totalStripLengthMm / out.volumeMm3
        assertTrue(Math.abs(out.consumptionPerVolume - expect) < 1.0e-9)
    }

    // 承重上限受工艺裁顶保护，任何成功条目都不得超出 MAX_LOAD_N
    @Test
    fun `承重上限不超裁顶`() {
        val out = host.evaluate(BasketBodyFormInput(1900.0, 100.0, 18.0))
        assertTrue(out.loadLimitN <= BasketBodyFormBound.MAX_LOAD_N)
    }

    // 口径为 0：非正口径，拦在 ERR_DIAMETER
    @Test
    fun `口径为零判非法口径`() {
        val out = host.evaluate(BasketBodyFormInput(0.0, 400.0, 5.0))
        assertEquals(FormErrorCode.ERR_DIAMETER, out.errorCode)
    }

    // 篓高为 0：拦在 ERR_HEIGHT，工艺字段置零
    @Test
    fun `篓高为零判非法高度`() {
        val out = host.evaluate(BasketBodyFormInput(300.0, 0.0, 5.0))
        assertEquals(FormErrorCode.ERR_HEIGHT, out.errorCode)
        assertEquals(0.0, out.totalStripLengthMm, 0.0)
    }

    // 篾宽为 0：拦在 ERR_STRIP，禁止后续除宽运算
    @Test
    fun `篾宽为零判非法篾宽`() {
        val out = host.evaluate(BasketBodyFormInput(300.0, 400.0, 0.0))
        assertEquals(FormErrorCode.ERR_STRIP, out.errorCode)
    }

    // 负口径：与零口径同码，不另开错误分支
    @Test
    fun `负口径判非法口径`() {
        val out = host.evaluate(BasketBodyFormInput(-50.0, 400.0, 5.0))
        assertEquals(FormErrorCode.ERR_DIAMETER, out.errorCode)
    }

    // NaN 口径：数值域先于正负拦截，判 ERR_NAN
    @Test
    fun `口径 NaN 判非有限值`() {
        val out = host.evaluate(BasketBodyFormInput(Double.NaN, 400.0, 5.0))
        assertEquals(FormErrorCode.ERR_NAN, out.errorCode)
    }

    // 无穷大篓高：同样属非有限值
    @Test
    fun `篓高无穷大判非有限值`() {
        val out = host.evaluate(BasketBodyFormInput(300.0, Double.POSITIVE_INFINITY, 5.0))
        assertEquals(FormErrorCode.ERR_NAN, out.errorCode)
    }

    // 极巨口径：超出 MAX_DIAMETER，判越界
    @Test
    fun `极巨口径判越界`() {
        val out = host.evaluate(BasketBodyFormInput(5000.0, 400.0, 5.0))
        assertEquals(FormErrorCode.ERR_OUT_OF_RANGE, out.errorCode)
    }

    // 极微篾宽：低于 MIN_STRIP，判越界
    @Test
    fun `极微篾宽判越界`() {
        val out = host.evaluate(BasketBodyFormInput(300.0, 400.0, 0.001))
        assertEquals(FormErrorCode.ERR_OUT_OF_RANGE, out.errorCode)
    }

    // 下限边界值 1.0mm 口径：闭区间内合法
    @Test
    fun `口径下限闭区间合法`() {
        val out = host.evaluate(BasketBodyFormInput(1.0, 1.0, 0.1))
        assertEquals(FormErrorCode.OK, out.errorCode)
    }

    // 批量评估：一条失败不拖累同批成功条目
    @Test
    fun `批量失败不拖累其余条目`() {
        val inputs = listOf(
            BasketBodyFormInput(300.0, 400.0, 5.0),
            BasketBodyFormInput(0.0, 400.0, 5.0),
            BasketBodyFormInput(260.0, 300.0, 4.0)
        )
        val outs = host.evaluateAll(inputs)
        assertEquals(3, outs.size)
        assertEquals(FormErrorCode.OK, outs[0].errorCode)
        assertEquals(FormErrorCode.ERR_DIAMETER, outs[1].errorCode)
        assertEquals(FormErrorCode.OK, outs[2].errorCode)
    }

    // 幂等：同入参连算两次，结构与数值完全等值
    @Test
    fun `同入参两次求值等值`() {
        val input = BasketBodyFormInput(280.0, 360.0, 4.5)
        val (first, second) = host.evaluateTwice(input)
        assertEquals(first, second)
    }

    // 空批次统计：全零对象，不抛不 null
    @Test
    fun `空批次统计为零值`() {
        val stats = host.summarize(emptyList())
        assertEquals(0, stats.totalCount)
        assertEquals(0, stats.successCount)
        assertEquals(0, stats.failCount)
        assertTrue(stats.errorBreakdown.isEmpty())
    }

    // 错误码分布：失败条目按码归类计数
    @Test
    fun `统计错误码分布`() {
        val outs = host.evaluateAll(
            listOf(
                BasketBodyFormInput(0.0, 400.0, 5.0),
                BasketBodyFormInput(300.0, 0.0, 5.0),
                BasketBodyFormInput(300.0, 400.0, 5.0)
            )
        )
        val stats = host.summarize(outs)
        assertEquals(3, stats.totalCount)
        assertEquals(1, stats.successCount)
        assertEquals(2, stats.failCount)
        assertEquals(1, stats.errorBreakdown[FormErrorCode.ERR_DIAMETER])
        assertEquals(1, stats.errorBreakdown[FormErrorCode.ERR_HEIGHT])
    }

    // 全失败批次：工艺均值置零，规模与失败数保留
    @Test
    fun `全失败批次工艺均值置零`() {
        val outs = host.evaluateAll(
            listOf(
                BasketBodyFormInput(-1.0, 400.0, 5.0),
                BasketBodyFormInput(300.0, Double.NaN, 5.0)
            )
        )
        val stats = host.summarize(outs)
        assertEquals(2, stats.failCount)
        assertEquals(0.0, stats.avgStripLengthMm, 0.0)
        assertEquals(0.0, stats.maxLoadLimitN, 0.0)
    }

    // 最高承重条目回查：统计口径与成功集一致
    @Test
    fun `最高承重条目可取回`() {
        val outs = host.evaluateAll(
            listOf(
                BasketBodyFormInput(300.0, 400.0, 5.0),
                BasketBodyFormInput(400.0, 300.0, 6.0)
            )
        )
        val stats = host.summarize(outs)
        assertTrue(stats.maxLoadLimitN > 0.0)
        assertTrue(stats.maxLoadDiameter > 0.0)
    }

    // 搭接余量、压边余量、档位标签与废篾率落值
    @Test
    fun `搭接压边档位与废篾率落值`() {
        val out = host.evaluate(BasketBodyFormInput(300.0, 400.0, 5.0))
        assertEquals(1890.0, out.lapAllowanceMm, 1e-9)
        assertEquals(400.0, out.sideSeamMm, 1e-9)
        assertTrue(listOf("低耗", "均衡", "密料").contains(out.gradeLabel))
        assertEquals(out.lapAllowanceMm / out.totalStripLengthMm, out.wasteRatio, 1e-9)
    }

    // 成功集均值：竖篾根数、搭接余量、总长与耗篾均值及档位分布
    @Test
    fun `成功集均值搭接总长耗篾档位分布`() {
        val outs = host.evaluateAll(
            listOf(
                BasketBodyFormInput(300.0, 400.0, 5.0),
                BasketBodyFormInput(400.0, 300.0, 6.0)
            )
        )
        val stats = host.summarize(outs)
        assertEquals(2, stats.successCount)
        assertEquals(199.5, stats.avgVerticalCount, 1e-9)
        assertEquals(2205.0, stats.avgLapAllowanceMm, 1e-9)
        assertEquals(outs[0].totalStripLengthMm + outs[1].totalStripLengthMm, stats.avgStripLengthMm * 2, 1e-9)
        assertEquals(outs[0].consumptionPerVolume + outs[1].consumptionPerVolume, stats.avgConsumption * 2, 1e-9)
        assertEquals(2, stats.gradeBreakdown.size)
    }

    // 上限边界值：口径 2000、高度 1500、篾宽 20 均在闭区间内合法
    @Test
    fun `upper boundary endpoints stay valid`() {
        val out = host.evaluate(
            BasketBodyFormInput(
                BasketBodyFormBound.MAX_DIAMETER,
                BasketBodyFormBound.MAX_HEIGHT,
                BasketBodyFormBound.MAX_STRIP
            )
        )
        assertEquals(FormErrorCode.OK, out.errorCode)
        assertTrue(out.totalStripLengthMm > 0.0)
    }
}
