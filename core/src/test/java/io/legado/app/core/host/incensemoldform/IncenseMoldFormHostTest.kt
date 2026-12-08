package io.legado.app.core.host.incensemoldform

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 形制 Host 单测：正常 / 边界 / 非法 / 幂等 / 空态 / 等值归属逐案覆盖。 */
class IncenseMoldFormHostTest {

    private val host = IncenseMoldFormHost()
    private val stats = IncenseMoldFormStats()

    private fun validInput() = MoldFormInput(30.0, 120.0, 2.0)

    @Test
    fun `正常输入换算成功`() {
        val r = host.compute(validInput())
        assertTrue(r.ok)
        assertEquals(MoldFormError.OK, r.errorCode)
    }

    @Test
    fun `正常输入粉量为正`() {
        val r = host.compute(validInput())
        assertTrue(r.powderGrams > 0.0)
    }

    @Test
    fun `燃时等于槽线长除走火速率`() {
        val r = host.compute(validInput())
        assertEquals(120.0 / MoldFormConst.BURN_SPEED, r.burnMinutes, 1e-9)
    }

    @Test
    fun `压次数按每段向上取整`() {
        val r = host.compute(MoldFormInput(30.0, 55.0, 2.0))
        assertEquals(3, r.pressTimes)
    }

    @Test
    fun `篆径低于下限判直径非法`() {
        val r = host.compute(MoldFormInput(5.0, 120.0, 2.0))
        assertEquals(MoldFormError.ERR_DIAMETER, r.errorCode)
    }

    @Test
    fun `篆径超上限判直径非法`() {
        val r = host.compute(MoldFormInput(200.0, 120.0, 2.0))
        assertEquals(MoldFormError.ERR_DIAMETER, r.errorCode)
    }

    @Test
    fun `纹路总长为零判长度非法`() {
        val r = host.compute(MoldFormInput(30.0, 0.0, 2.0))
        assertEquals(MoldFormError.ERR_LENGTH, r.errorCode)
    }

    @Test
    fun `纹路总长超上限判长度非法`() {
        val r = host.compute(MoldFormInput(30.0, 800.0, 2.0))
        assertEquals(MoldFormError.ERR_LENGTH, r.errorCode)
    }

    @Test
    fun `槽宽低于下限判宽度非法`() {
        val r = host.compute(MoldFormInput(30.0, 120.0, 0.2))
        assertEquals(MoldFormError.ERR_WIDTH, r.errorCode)
    }

    @Test
    fun `槽宽超上限判宽度非法`() {
        val r = host.compute(MoldFormInput(30.0, 120.0, 9.0))
        assertEquals(MoldFormError.ERR_WIDTH, r.errorCode)
    }

    @Test
    fun `NaN 篆径判非有限值`() {
        val r = host.compute(MoldFormInput(Double.NaN, 120.0, 2.0))
        assertEquals(MoldFormError.ERR_NONFINITE, r.errorCode)
    }

    @Test
    fun `无穷大纹路长判非有限值`() {
        val r = host.compute(MoldFormInput(30.0, Double.POSITIVE_INFINITY, 2.0))
        assertEquals(MoldFormError.ERR_NONFINITE, r.errorCode)
    }

    @Test
    fun `同一输入两次换算结果一致幂等`() {
        val a = host.compute(validInput())
        val b = host.compute(validInput())
        assertEquals(a.powderGrams, b.powderGrams, 1e-12)
        assertEquals(a.burnMinutes, b.burnMinutes, 1e-12)
        assertEquals(a.pressTimes, b.pressTimes)
    }

    @Test
    fun `篆径恰在下限归属合法`() {
        val r = host.compute(MoldFormInput(MoldFormConst.DIAMETER_MIN, 120.0, 2.0))
        assertTrue(r.ok)
    }

    @Test
    fun `篆径恰在上限归属合法`() {
        val r = host.compute(MoldFormInput(MoldFormConst.DIAMETER_MAX, 120.0, 2.0))
        assertTrue(r.ok)
    }

    @Test
    fun `槽宽恰在下限归属合法`() {
        val r = host.compute(MoldFormInput(30.0, 120.0, MoldFormConst.WIDTH_MIN))
        assertTrue(r.ok)
    }

    @Test
    fun `空列表统计全零`() {
        val s = stats.summarize(emptyList())
        assertEquals(0, s.total)
        assertEquals(0.0, s.avgPowderGrams, 1e-12)
        assertEquals(0.0, s.avgBurnMinutes, 1e-12)
        assertEquals(0.0, stats.successRate(emptyList()), 1e-12)
    }

    @Test
    fun `失败条目按错误码归集`() {
        val rs = host.computeAll(
            listOf(
                MoldFormInput(5.0, 120.0, 2.0),
                MoldFormInput(30.0, 0.0, 2.0),
                validInput()
            )
        )
        val bucket = host.failByCode(rs)
        assertEquals(1, bucket[MoldFormError.ERR_DIAMETER])
        assertEquals(1, bucket[MoldFormError.ERR_LENGTH])
        assertEquals(1, host.successCount(rs))
    }

    @Test
    fun `非法结果数值字段均为确定零值`() {
        val r = host.compute(MoldFormInput(5.0, 0.0, 0.2))
        assertEquals(0.0, r.powderGrams, 1e-12)
        assertEquals(0.0, r.burnMinutes, 1e-12)
        assertEquals(0, r.pressTimes)
    }

    @Test
    fun `批量换算顺序与输入一致`() {
        val inputs = listOf(validInput(), MoldFormInput(5.0, 120.0, 2.0), validInput())
        val rs = host.computeAll(inputs)
        assertEquals(3, rs.size)
        assertTrue(rs[0].ok)
        assertTrue(!rs[1].ok)
        assertTrue(rs[2].ok)
    }

    @Test
    fun `inspect flags thin groove and overlong line`() {
        val insp = host.inspect(MoldFormInput(30.0, 800.0, 0.4))
        assertTrue(insp.thinGroove)
        assertTrue(insp.denseLine)
        assertTrue(insp.warnings.any { it.contains("槽宽") })
    }

    @Test
    fun `compare reports ratios and winners`() {
        val left = host.compute(MoldFormInput(30.0, 120.0, 2.0))
        val right = host.compute(MoldFormInput(30.0, 60.0, 2.0))
        val cmp = host.compare(left, right)
        assertEquals(2.0, cmp.powderRatio, 1e-9)
        assertEquals(2.0, cmp.minutesRatio, 1e-9)
        assertEquals("right", cmp.powderWinner)
        assertEquals("right", cmp.minutesWinner)
    }

    @Test
    fun `powder per milli and groove area concrete`() {
        val r = host.compute(MoldFormInput(30.0, 120.0, 2.0))
        assertEquals(r.powderGrams / 120.0, host.powderPerMilli(r), 1e-9)
        assertEquals(240.0, host.grooveArea(r), 1e-9)
    }
}
