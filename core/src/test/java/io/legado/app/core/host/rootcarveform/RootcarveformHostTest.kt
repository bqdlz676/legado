package io.legado.app.core.host.rootcarveform

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 根材形制测试：覆盖正常折算、四类越界错误码、幂等、批次汇总与排序。
 * 断言走错误码与数值双保险，避免只验 code 不验算出来的量。
 */
class RootcarveformHostTest {

    private val host = RootcarveformHost()
    private val statsHost = RootcarveformStatsHost()

    @Test
    fun `正常根材返回有效结果`() {
        val r = host.analyze(RootcarveformInput(30.0, 120.0, 2))
        assertEquals(RootcarveformCode.OK, r.code)
        assertTrue(r.carvableAreaMm2 > 0.0)
        assertTrue(r.removableVolumeMm3 > 0.0)
        assertTrue(r.curvatureRetention in 0.0..1.0)
    }

    @Test
    fun `雕面面积按侧面积减节瘤折损`() {
        val d = 20.0
        val l = 100.0
        val knots = 1
        val r = host.analyze(RootcarveformInput(d, l, knots))
        val expected = Math.PI * d * l * (1.0 - RootcarveformConst.KNOT_LOSS_RATIO * knots)
        assertEquals(expected, r.carvableAreaMm2, 1e-9)
    }

    @Test
    fun `可去料量按实体体积乘去皮比例`() {
        val r = host.analyze(RootcarveformInput(20.0, 100.0, 0))
        val bulk = Math.PI * 10.0 * 10.0 * 100.0
        val expected = bulk * RootcarveformConst.PEEL_VOLUME_RATIO
        assertEquals(expected, r.removableVolumeMm3, 1e-9)
    }

    @Test
    fun `保留曲面率夹在零到一之间`() {
        val r = host.analyze(RootcarveformInput(60.0, 30.0, 8))
        assertTrue(r.curvatureRetention in 0.0..1.0)
    }

    @Test
    fun `零根径返回直径错误码`() {
        val r = host.analyze(RootcarveformInput(0.0, 100.0, 1))
        assertEquals(RootcarveformCode.ERR_DIAMETER, r.code)
    }

    @Test
    fun `负根径返回直径错误码`() {
        val r = host.analyze(RootcarveformInput(-12.0, 100.0, 1))
        assertEquals(RootcarveformCode.ERR_DIAMETER, r.code)
    }

    @Test
    fun `NaN 根径返回直径错误码不抛异常`() {
        val r = host.analyze(RootcarveformInput(Double.NaN, 100.0, 1))
        assertEquals(RootcarveformCode.ERR_DIAMETER, r.code)
    }

    @Test
    fun `无穷根径返回直径错误码`() {
        val r = host.analyze(RootcarveformInput(Double.POSITIVE_INFINITY, 100.0, 1))
        assertEquals(RootcarveformCode.ERR_DIAMETER, r.code)
    }

    @Test
    fun `负根长返回长度错误码`() {
        val r = host.analyze(RootcarveformInput(20.0, -30.0, 1))
        assertEquals(RootcarveformCode.ERR_LENGTH, r.code)
    }

    @Test
    fun `NaN 根长返回长度错误码`() {
        val r = host.analyze(RootcarveformInput(20.0, Double.NaN, 1))
        assertEquals(RootcarveformCode.ERR_LENGTH, r.code)
    }

    @Test
    fun `负节瘤数返回节瘤错误码`() {
        val r = host.analyze(RootcarveformInput(20.0, 100.0, -2))
        assertEquals(RootcarveformCode.ERR_KNOT, r.code)
    }

    @Test
    fun `超上限节瘤数返回节瘤错误码`() {
        val r = host.analyze(RootcarveformInput(20.0, 100.0, RootcarveformConst.KNOT_MAX + 1))
        assertEquals(RootcarveformCode.ERR_KNOT, r.code)
    }

    @Test
    fun `同一输入两次折算结果一致幂等`() {
        val input = RootcarveformInput(24.0, 90.0, 3)
        val first = host.analyze(input)
        val second = host.recheck(input)
        assertEquals(first.carvableAreaMm2, second.carvableAreaMm2, 1e-12)
        assertEquals(first.removableVolumeMm3, second.removableVolumeMm3, 1e-12)
        assertEquals(first.curvatureRetention, second.curvatureRetention, 1e-12)
    }

    @Test
    fun `批量分析单根失败不中断其余根材`() {
        val results = host.analyzeAll(
            listOf(
                RootcarveformInput(20.0, 100.0, 1),
                RootcarveformInput(-1.0, 100.0, 1),
                RootcarveformInput(30.0, 80.0, 0)
            )
        )
        assertEquals(3, results.size)
        assertEquals(RootcarveformCode.OK, results[0].code)
        assertEquals(RootcarveformCode.ERR_DIAMETER, results[1].code)
        assertEquals(RootcarveformCode.OK, results[2].code)
    }

    @Test
    fun `空批次汇总返回全零不返回空`() {
        val s = statsHost.summarize(emptyList())
        assertEquals(0, s.total)
        assertEquals(0, s.validCount)
        assertEquals(0.0, s.avgAreaMm2, 1e-12)
    }

    @Test
    fun `汇总均值只算有效件失败件单独计数`() {
        val results = host.analyzeAll(
            listOf(
                RootcarveformInput(20.0, 100.0, 0),
                RootcarveformInput(40.0, 100.0, 0),
                RootcarveformInput(0.0, 100.0, 0)
            )
        )
        val s = statsHost.summarize(results)
        assertEquals(3, s.total)
        assertEquals(2, s.validCount)
        assertEquals(1, s.failCount)
        assertTrue(s.avgAreaMm2 > 0.0)
    }

    @Test
    fun `按雕面面积排序取前 N 超长截断为全量`() {
        val results = host.analyzeAll(
            listOf(
                RootcarveformInput(15.0, 60.0, 0),
                RootcarveformInput(50.0, 120.0, 0),
                RootcarveformInput(30.0, 90.0, 0)
            )
        )
        val top = statsHost.topByArea(results, 2)
        assertEquals(2, top.size)
        assertTrue(top[0].carvableAreaMm2 >= top[1].carvableAreaMm2)
        val all = statsHost.topByArea(results, 99)
        assertEquals(3, all.size)
    }

    @Test
    fun `节瘤极多时雕面面积不为负`() {
        val r = host.analyze(RootcarveformInput(20.0, 100.0, RootcarveformConst.KNOT_MAX))
        assertTrue(r.carvableAreaMm2 >= 0.0)
    }

    @Test
    fun `knot count zero sits on lower bound and stays valid`() {
        val r = host.analyze(RootcarveformInput(20.0, 100.0, 0))
        assertEquals(RootcarveformCode.OK, r.code)
        assertEquals(0, r.knotCount)
    }

    @Test
    fun `knot count max sits on upper bound and stays valid`() {
        val r = host.analyze(RootcarveformInput(20.0, 100.0, RootcarveformConst.KNOT_MAX))
        assertEquals(RootcarveformCode.OK, r.code)
        assertEquals(RootcarveformConst.KNOT_MAX, r.knotCount)
    }
}
