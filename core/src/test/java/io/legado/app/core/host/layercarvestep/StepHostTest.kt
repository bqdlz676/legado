package io.legado.app.core.host.layercarvestep

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

// 分层刻阶测试：覆盖五阶落阶、四档边界归属（归低阶）、0/负值/NaN/极大边界与幂等。

class StepHostTest {

    private val host = StepHost()

    @Test
    fun `浅刻之前归入留青阶`() {
        val result = host.classify(0.1)
        assertEquals(StepCode.OK, result.code)
        assertEquals(StepGrade.LIU_QING, result.stats.grade)
        assertEquals(0, result.stats.bandIndex)
    }

    @Test
    fun `边界 B1 零点三归低阶留青`() {
        val result = host.classify(StepBound.B1)
        assertEquals(StepGrade.LIU_QING, result.stats.grade)
    }

    @Test
    fun `两档之间归入浅刻阶`() {
        val result = host.classify(0.5)
        assertEquals(StepGrade.QIAN_KE, result.stats.grade)
        assertEquals(1, result.stats.bandIndex)
    }

    @Test
    fun `边界 B2 零点八归低阶浅刻`() {
        val result = host.classify(StepBound.B2)
        assertEquals(StepGrade.QIAN_KE, result.stats.grade)
    }

    @Test
    fun `中深区间归入深刻阶`() {
        val result = host.classify(1.2)
        assertEquals(StepGrade.SHEN_KE, result.stats.grade)
        assertEquals(2, result.stats.bandIndex)
    }

    @Test
    fun `边界 B3 一点五归低阶深刻`() {
        val result = host.classify(StepBound.B3)
        assertEquals(StepGrade.SHEN_KE, result.stats.grade)
    }

    @Test
    fun `近透区间归入透雕阶`() {
        val result = host.classify(2.0)
        assertEquals(StepGrade.TOU_DIAO, result.stats.grade)
        assertEquals(3, result.stats.bandIndex)
    }

    @Test
    fun `边界 B4 二点五归低阶透雕`() {
        val result = host.classify(StepBound.B4)
        assertEquals(StepGrade.TOU_DIAO, result.stats.grade)
    }

    @Test
    fun `超出透雕极限归入打磨阶`() {
        val result = host.classify(3.0)
        assertEquals(StepGrade.DA_MO, result.stats.grade)
        assertEquals(4, result.stats.bandIndex)
    }

    @Test
    fun `零刻深按留青合法通过`() {
        val result = host.classify(0.0)
        assertEquals(StepCode.OK, result.code)
        assertEquals(StepGrade.LIU_QING, result.stats.grade)
    }

    @Test
    fun `负刻深归负值错误码`() {
        val result = host.classify(-0.2)
        assertEquals(StepCode.ERR_DEPTH_NEGATIVE, result.code)
        assertNotNull(result.stats)
    }

    @Test
    fun `刻深 NaN 归非有限错误码`() {
        val result = host.classify(Double.NaN)
        assertEquals(StepCode.ERR_DEPTH_NON_FINITE, result.code)
    }

    @Test
    fun `刻深超测量上限归超限错误码`() {
        val result = host.classify(12.0)
        assertEquals(StepCode.ERR_DEPTH_OVER_MAX, result.code)
    }

    @Test
    fun `留青阶区间宽度为 B1`() {
        assertEquals(StepBound.B1, StepStatsCalculator.bandWidth(0), 1e-9)
    }

    @Test
    fun `打磨阶为开口无上界`() {
        assertEquals(Double.POSITIVE_INFINITY, StepStatsCalculator.upperBound(4), 1e-9)
    }

    @Test
    fun `同一刻深重复判定结果一致幂等`() {
        val first = host.classify(1.2)
        val second = host.classify(1.2)
        assertEquals(first.stats.grade, second.stats.grade)
        assertEquals(first.stats.bandIndex, second.stats.bandIndex)
    }

    @Test
    fun `标签查询返回中文阶名`() {
        assertEquals("透雕", host.labelOf(2.0))
    }

    @Test
    fun `非法刻深索引查询返回负一`() {
        assertEquals(-1, host.indexOf(-1.0))
    }
}
