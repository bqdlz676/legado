package io.legado.app.core.host.whetstoneform

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 磨石形制包测试（whetstoneform）。
 * 覆盖：正常评定、面积/寿命/水量算式、边界 0/1/极大、非法入参、
 * NaN 与无穷脏值、幂等复评、空态汇总、合格率与排序对照。
 */
class WhetstoneformHostTest {

    // 正常件：四项合法，错误码为 OK，三项指标均为正。
    @Test
    fun `合法输入评定通过且指标为正`() {
        val r = WhetstoneformHost.assess(100.0, 50.0, 10.0, 1000.0)
        assertEquals(FORM_ERR_OK, r.errorCode)
        assertTrue(r.areaMm2 > 0.0)
        assertTrue(r.lifespanGrinds > 0L)
        assertTrue(r.waterNeedMl > 0.0)
    }

    // 面积算式：长乘宽，100×50 得 5000 平方毫米。
    @Test
    fun `面积按长宽乘积计算`() {
        val r = WhetstoneformHost.assess(100.0, 50.0, 10.0, 1000.0)
        assertEquals(5000.0, r.areaMm2, 1e-9)
    }

    // 寿命算式：可磨耗 7 毫米，磨损率 1.6/1000，得 4375 次。
    @Test
    fun `寿命按余量与磨损率折算`() {
        val r = WhetstoneformHost.assess(100.0, 50.0, 10.0, 1000.0)
        assertEquals(4375L, r.lifespanGrinds)
    }

    // 需水量：面积乘单位水量，厚度与目数修正后为 11 毫升。
    @Test
    fun `需水量随面积厚度目数修正`() {
        val r = WhetstoneformHost.assess(100.0, 50.0, 10.0, 1000.0)
        assertEquals(11.0, r.waterNeedMl, 1e-6)
    }

    // 长度为 0：越界错误，不抛异常，指标回落零值。
    @Test
    fun `零长度返回长度错误码`() {
        val r = WhetstoneformHost.assess(0.0, 50.0, 10.0, 1000.0)
        assertEquals(FORM_ERR_LENGTH, r.errorCode)
        assertEquals(0.0, r.areaMm2, 1e-9)
        assertEquals(0L, r.lifespanGrinds)
    }

    // 负宽度：越界错误码为宽度错误。
    @Test
    fun `负宽度返回宽度错误码`() {
        val r = WhetstoneformHost.assess(100.0, -5.0, 10.0, 1000.0)
        assertEquals(FORM_ERR_WIDTH, r.errorCode)
    }

    // 厚度低于保底余量：寿命记 0，但厚度本身在合法区间内，错误码仍为 OK。
    @Test
    fun `余量不足时寿命为零`() {
        val r = WhetstoneformHost.assess(100.0, 50.0, 2.0, 1000.0)
        assertEquals(FORM_ERR_OK, r.errorCode)
        assertEquals(0L, r.lifespanGrinds)
    }

    // 目数超上限：粒度错误码。
    @Test
    fun `目数超上限返回粒度错误码`() {
        val r = WhetstoneformHost.assess(100.0, 50.0, 10.0, 20000.0)
        assertEquals(FORM_ERR_GRIT, r.errorCode)
    }

    // 目数低于下限：同样归粒度错误。
    @Test
    fun `目数低于下限返回粒度错误码`() {
        val r = WhetstoneformHost.assess(100.0, 50.0, 10.0, 10.0)
        assertEquals(FORM_ERR_GRIT, r.errorCode)
    }

    // NaN 长度：脏值错误码，不把 NaN 带进算式。
    @Test
    fun `NaN 输入返回脏值错误码`() {
        val r = WhetstoneformHost.assess(Double.NaN, 50.0, 10.0, 1000.0)
        assertEquals(FORM_ERR_DIRTY, r.errorCode)
    }

    // 无穷大宽度：按脏值拦截。
    @Test
    fun `无穷大输入返回脏值错误码`() {
        val r = WhetstoneformHost.assess(100.0, Double.POSITIVE_INFINITY, 10.0, 1000.0)
        assertEquals(FORM_ERR_DIRTY, r.errorCode)
    }

    // 边界值：长度与宽度取下限 1、上限 500 均判合法。
    @Test
    fun `长宽上下边界值合法`() {
        val lower = WhetstoneformHost.assess(1.0, 1.0, 10.0, 1000.0)
        val upper = WhetstoneformHost.assess(500.0, 500.0, 100.0, 10000.0)
        assertEquals(FORM_ERR_OK, lower.errorCode)
        assertEquals(FORM_ERR_OK, upper.errorCode)
    }

    // 厚度闭端：1.0 为下限、100.0 为上限，均在 [1,100] 闭区间内合法。
    @Test
    fun `厚度上下边界值合法`() {
        val lower = WhetstoneformHost.assess(100.0, 50.0, 1.0, 1000.0)
        val upper = WhetstoneformHost.assess(100.0, 50.0, 100.0, 10000.0)
        assertEquals(FORM_ERR_OK, lower.errorCode)
        assertEquals(FORM_ERR_OK, upper.errorCode)
    }

    // 紧邻厚度下界外第一值：0.99 < 1.0，越出 [1,100]，判厚度错误。
    @Test
    fun `紧邻厚度下界外判厚度错误`() {
        val r = WhetstoneformHost.assess(100.0, 50.0, 0.99, 1000.0)
        assertEquals(FORM_ERR_THICKNESS, r.errorCode)
    }

    // 目数闭端：40.0 为下限、10000.0 为上限，均在 [40,10000] 闭区间内合法。
    @Test
    fun `目数上下边界值合法`() {
        val lower = WhetstoneformHost.assess(100.0, 50.0, 10.0, 40.0)
        val upper = WhetstoneformHost.assess(100.0, 50.0, 10.0, 10000.0)
        assertEquals(FORM_ERR_OK, lower.errorCode)
        assertEquals(FORM_ERR_OK, upper.errorCode)
    }

    // 紧邻目数上界外第一值：10000.01 > 10000.0，越出闭区间，判粒度错误。
    @Test
    fun `紧邻目数上界外判粒度错误`() {
        val r = WhetstoneformHost.assess(100.0, 50.0, 10.0, 10000.01)
        assertEquals(FORM_ERR_GRIT, r.errorCode)
    }

    // 面积分档阶界：2000.0 归小件、10000.0 归中件（边界归较大一档），10000.01 归大件。
    @Test
    fun `面积分档阶界归属较大一档`() {
        assertEquals(FormSizeGrade.SMALL, WhetstoneformHost.gradeOf(2000.0))
        assertEquals(FormSizeGrade.MEDIUM, WhetstoneformHost.gradeOf(10000.0))
        assertEquals(FormSizeGrade.LARGE, WhetstoneformHost.gradeOf(10000.01))
    }

    // 幂等：同一输入复评两次，结果逐项相等。
    @Test
    fun `重复评定结果一致`() {
        val input = FormInput(120.0, 60.0, 12.0, 800.0)
        val first = WhetstoneformHost.assess(input)
        val second = WhetstoneformHost.recheck(input)
        assertEquals(first.areaMm2, second.areaMm2, 1e-9)
        assertEquals(first.lifespanGrinds, second.lifespanGrinds)
        assertEquals(first.waterNeedMl, second.waterNeedMl, 1e-9)
        assertEquals(first.errorCode, second.errorCode)
    }

    // 空态汇总：空列表各均值与合计为零，不抛异常。
    @Test
    fun `空列表汇总为零快照`() {
        val summary = WhetstoneformStats.summarize(emptyList())
        assertEquals(0, summary.total)
        assertEquals(0, summary.validCount)
        assertEquals(0.0, summary.averageAreaMm2, 1e-9)
        assertEquals(0L, summary.totalLifespanGrinds)
    }

    // 汇总只统计合法件：错误件计入 errorCount 但不进均值。
    @Test
    fun `汇总剔除错误件后算均值`() {
        val ok = WhetstoneformHost.assess(100.0, 50.0, 10.0, 1000.0)
        val bad = WhetstoneformHost.assess(0.0, 50.0, 10.0, 1000.0)
        val summary = WhetstoneformStats.summarize(listOf(ok, bad))
        assertEquals(2, summary.total)
        assertEquals(1, summary.validCount)
        assertEquals(1, summary.errorCount)
        assertEquals(5000.0, summary.averageAreaMm2, 1e-9)
    }

    // 合格率：两件中一件合法，合格率 0.5；空表回 0。
    @Test
    fun `合格率按合法件比例计算`() {
        val ok = WhetstoneformHost.assess(100.0, 50.0, 10.0, 1000.0)
        val bad = WhetstoneformHost.assess(-1.0, 50.0, 10.0, 1000.0)
        assertEquals(0.5, WhetstoneformStats.passRate(listOf(ok, bad)), 1e-9)
        assertEquals(0.0, WhetstoneformStats.passRate(emptyList()), 1e-9)
    }

    // 寿命榜单：按寿命降序取前 k；k 非正返回空表。
    @Test
    fun `按寿命降序取前 k`() {
        val thin = WhetstoneformHost.assess(100.0, 50.0, 4.0, 1000.0)
        val thick = WhetstoneformHost.assess(100.0, 50.0, 20.0, 1000.0)
        val top = WhetstoneformStats.topByLifespan(listOf(thin, thick), 1)
        assertEquals(1, top.size)
        assertEquals(thick.lifespanGrinds, top[0].lifespanGrinds)
        assertTrue(WhetstoneformStats.topByLifespan(listOf(thick), 0).isEmpty())
    }

    // 对照器：寿命长的排前；寿命并列时面积大的优先。
    @Test
    fun `对照器先比寿命再比面积`() {
        val a = WhetstoneformHost.assess(100.0, 50.0, 10.0, 1000.0)
        val b = WhetstoneformHost.assess(120.0, 50.0, 10.0, 1000.0)
        assertTrue(WhetstoneformStats.compareByCapacity(a, b) > 0)
        assertEquals(0, WhetstoneformStats.compareByCapacity(a, a))
    }
}
