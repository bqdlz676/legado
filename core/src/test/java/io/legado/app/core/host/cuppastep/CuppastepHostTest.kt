package io.legado.app.core.host.cuppastep

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 铸座分阶测试。
 * 覆盖：五档落阶、边界等值归属（归高阶）、0/负值/NaN/无穷/极巨非法、幂等、空态汇总。
 */
class CuppastepHostTest {

    private val host = CuppastepHost()
    private val stats = CuppastepStats()

    @Test
    fun `最小档落制范`() {
        val r = host.classify(10.0)
        assertEquals(StepCode.OK, r.code)
        assertEquals(1, r.stageCode)
        assertEquals("制范", r.stageName)
    }

    @Test
    fun `边界二十五归高阶落熔锡`() {
        // 边界归高阶：恰等于 25 不压进制范，进熔锡档。
        val r = host.classify(25.0)
        assertEquals(2, r.stageCode)
        assertEquals("熔锡", r.stageName)
    }

    @Test
    fun `二十五到六十之间落熔锡`() {
        val r = host.classify(40.0)
        assertEquals(2, r.stageCode)
    }

    @Test
    fun `边界六十归高阶落浇座`() {
        val r = host.classify(60.0)
        assertEquals(3, r.stageCode)
        assertEquals("浇座", r.stageName)
    }

    @Test
    fun `六十到一百之间落浇座`() {
        val r = host.classify(80.0)
        assertEquals(3, r.stageCode)
    }

    @Test
    fun `边界一百归高阶落接杆`() {
        val r = host.classify(100.0)
        assertEquals(4, r.stageCode)
        assertEquals("接杆", r.stageName)
    }

    @Test
    fun `一百到一百五之间落接杆`() {
        val r = host.classify(120.0)
        assertEquals(4, r.stageCode)
    }

    @Test
    fun `边界一百五归高阶落装插`() {
        val r = host.classify(150.0)
        assertEquals(5, r.stageCode)
        assertEquals("装插", r.stageName)
    }

    @Test
    fun `超一百五落装插`() {
        val r = host.classify(300.0)
        assertEquals(5, r.stageCode)
    }

    @Test
    fun `直径为零判非法`() {
        val r = host.classify(0.0)
        assertEquals(StepCode.ERR_DIAM, r.code)
        assertTrue(!r.valid)
    }

    @Test
    fun `直径为负判非法`() {
        val r = host.classify(-8.0)
        assertEquals(StepCode.ERR_DIAM, r.code)
    }

    @Test
    fun `直径 NaN 判非有限错误`() {
        val r = host.classify(Double.NaN)
        assertEquals(StepCode.ERR_NAN, r.code)
    }

    @Test
    fun `直径无穷大判非有限错误`() {
        val r = host.classify(Double.POSITIVE_INFINITY)
        assertEquals(StepCode.ERR_NAN, r.code)
    }

    @Test
    fun `直径超上限判极巨错误`() {
        val r = host.classify(600.0)
        assertEquals(StepCode.ERR_OVERSIZE, r.code)
    }

    @Test
    fun `同直径两次落阶结果一致幂等`() {
        val first = host.classify(40.0)
        val second = host.classify(40.0)
        assertEquals(first, second)
    }

    @Test
    fun `工序表固定五档且边界四条`() {
        assertEquals(5, host.stages.size)
        assertEquals(4, host.boundaries.size)
    }

    @Test
    fun `空列表汇总返回全零确定对象`() {
        val s = stats.summarize(emptyList())
        assertEquals(0, s.total)
        assertEquals(0, s.classifiedCount)
        assertEquals(0, s.invalidCount)
        assertEquals(0.0, s.maxDiameter, 1.0e-6)
        assertEquals(0, s.countByStage[1])
    }

    @Test
    fun `分布计数按阶号累加且空档显式为零`() {
        val records = listOf(host.classify(10.0), host.classify(40.0), host.classify(40.0))
        val s = stats.summarize(records)
        assertEquals(3, s.classifiedCount)
        assertEquals(1, s.countByStage[1])
        assertEquals(2, s.countByStage[2])
        assertEquals(0, s.countByStage[5])
    }

    @Test
    fun `各阶平均直径只统计本阶记录`() {
        val records = listOf(host.classify(10.0), host.classify(40.0), host.classify(50.0))
        val s = stats.summarize(records)
        assertEquals(45.0, s.avgDiameterByStage[2]!!, 1.0e-6)
        assertTrue(!s.avgDiameterByStage.containsKey(5))
    }

    @Test
    fun `汇总最大直径取有效记录最大值`() {
        val records = listOf(host.classify(10.0), host.classify(120.0), host.classify(0.0))
        val s = stats.summarize(records)
        assertEquals(120.0, s.maxDiameter, 1.0e-6)
    }
}
