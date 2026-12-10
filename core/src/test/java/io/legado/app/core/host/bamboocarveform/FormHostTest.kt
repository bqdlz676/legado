package io.legado.app.core.host.bamboocarveform

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI

// 竹段形制测试：覆盖正常测算、边界（0/1/极大/NaN）、非法入参、幂等与空态回落。

class FormHostTest {

    private val host = FormHost()

    @Test
    fun `合法竹段测算通过且指标非空`() {
        val result = host.analyze(FormInput(30.0, 3.0, 300.0))
        assertEquals(FormCode.OK, result.code)
        assertNotNull(result.stats)
        assertTrue(result.stats.perimeter > 0.0)
        assertTrue(result.stats.usableArea > 0.0)
    }

    @Test
    fun `周长按外径乘圆周率`() {
        val result = host.analyze(FormInput(30.0, 3.0, 300.0))
        assertEquals(30.0 * PI, result.stats.perimeter, 1e-9)
    }

    @Test
    fun `面积为周长乘总长乘利用率`() {
        val result = host.analyze(FormInput(30.0, 3.0, 300.0))
        val expected = 30.0 * PI * 300.0 * result.stats.yield
        assertEquals(expected, result.stats.usableArea, 1e-6)
    }

    @Test
    fun `节长六百分米估两节`() {
        val result = host.analyze(FormInput(30.0, 3.0, 600.0))
        assertEquals(2, result.stats.nodeCount)
    }

    @Test
    fun `节长不足一节按一节计`() {
        val result = host.analyze(FormInput(30.0, 3.0, 150.0))
        assertEquals(1, result.stats.nodeCount)
    }

    @Test
    fun `外径 NaN 归非有限错误码`() {
        val result = host.analyze(FormInput(Double.NaN, 3.0, 300.0))
        assertEquals(FormCode.ERR_DIAMETER_NON_FINITE, result.code)
        assertNotNull(result.stats)
    }

    @Test
    fun `外径为零归非正数错误码`() {
        val result = host.analyze(FormInput(0.0, 3.0, 300.0))
        assertEquals(FormCode.ERR_DIAMETER_NON_POSITIVE, result.code)
    }

    @Test
    fun `外径为负归非正数错误码`() {
        val result = host.analyze(FormInput(-5.0, 3.0, 300.0))
        assertEquals(FormCode.ERR_DIAMETER_NON_POSITIVE, result.code)
    }

    @Test
    fun `外径低于下限归区间下限错误码`() {
        val result = host.analyze(FormInput(2.0, 1.0, 300.0))
        assertEquals(FormCode.ERR_DIA_UNDER_MIN, result.code)
    }

    @Test
    fun `外径超上限归区间上限错误码`() {
        val result = host.analyze(FormInput(900.0, 3.0, 300.0))
        assertEquals(FormCode.ERR_DIA_OVER_MAX, result.code)
    }

    @Test
    fun `壁厚 NaN 归非有限错误码`() {
        val result = host.analyze(FormInput(30.0, Double.NaN, 300.0))
        assertEquals(FormCode.ERR_WALL_NON_FINITE, result.code)
    }

    @Test
    fun `壁厚为零归非法壁厚错误码`() {
        val result = host.analyze(FormInput(30.0, 0.0, 300.0))
        assertEquals(FormCode.ERR_WALL_NON_POSITIVE, result.code)
    }

    @Test
    fun `总长 NaN 归非有限错误码`() {
        val result = host.analyze(FormInput(30.0, 3.0, Double.NaN))
        assertEquals(FormCode.ERR_LENGTH_NON_FINITE, result.code)
    }

    @Test
    fun `总长为零归非正数错误码`() {
        val result = host.analyze(FormInput(30.0, 3.0, 0.0))
        assertEquals(FormCode.ERR_LENGTH_NON_POSITIVE, result.code)
    }

    @Test
    fun `总长超上限归区间上限错误码`() {
        val result = host.analyze(FormInput(30.0, 3.0, 9000.0))
        assertEquals(FormCode.ERR_LEN_OVER_MAX, result.code)
    }

    @Test
    fun `壁厚吃掉内孔归过厚错误码`() {
        val result = host.analyze(FormInput(20.0, 15.0, 300.0))
        assertEquals(FormCode.ERR_WALL_TOO_THICK, result.code)
    }

    @Test
    fun `理想壁厚比利用率取满值`() {
        val stats = FormStatsCalculator.assemble(30.0, 4.5, 300.0)
        assertEquals(1.0, stats.yield, 1e-9)
    }

    @Test
    fun `同一入参重复测算结果一致幂等`() {
        val input = FormInput(30.0, 3.0, 300.0)
        val first = host.analyze(input)
        val second = host.analyze(input)
        assertEquals(first.code, second.code)
        assertEquals(first.stats.perimeter, second.stats.perimeter, 1e-12)
        assertEquals(first.stats.usableArea, second.stats.usableArea, 1e-12)
        assertEquals(first.stats.nodeCount, second.stats.nodeCount)
    }

    @Test
    fun `非法入参回落零指标不抛异常`() {
        val result = host.analyze(FormInput(Double.NaN, -1.0, Double.POSITIVE_INFINITY))
        assertNotNull(result.stats)
        assertEquals(0.0, result.stats.perimeter, 1e-12)
        assertEquals(0.0, result.stats.usableArea, 1e-12)
        assertEquals(0, result.stats.nodeCount)
    }

    @Test
    fun `isAcceptable 区分通过与退回`() {
        assertTrue(host.isAcceptable(FormInput(30.0, 3.0, 300.0)))
        assertFalse(host.isAcceptable(FormInput(0.0, 3.0, 300.0)))
    }

    @Test
    fun `summarize 汇总通过退回与直径区间`() {
        val inputs = listOf(
            FormInput(30.0, 3.0, 300.0),
            FormInput(50.0, 5.0, 300.0),
            FormInput(0.0, 3.0, 300.0)
        )
        val summary = host.summarize(inputs)
        assertEquals(3, summary.total)
        assertEquals(2, summary.accepted)
        assertEquals(1, summary.rejected)
        assertEquals(30.0, summary.minDiameter, 1e-9)
        assertEquals(50.0, summary.maxDiameter, 1e-9)
        assertTrue(summary.averageArea > 0.0)
    }

    @Test
    fun `bandOf 三档归类非有限回落中段`() {
        assertEquals(FormBand.SLIM, host.bandOf(FormInput(15.0, 2.0, 300.0)))
        assertEquals(FormBand.MIDDLE, host.bandOf(FormInput(30.0, 3.0, 300.0)))
        assertEquals(FormBand.FAT, host.bandOf(FormInput(100.0, 10.0, 300.0)))
        assertEquals(FormBand.MIDDLE, host.bandOf(FormInput(Double.NaN, 3.0, 300.0)))
    }

    @Test
    fun `soundWall 按壁厚比合理区间打标`() {
        assertTrue(host.soundWall(FormInput(30.0, 3.0, 300.0)))
        assertFalse(host.soundWall(FormInput(30.0, 12.0, 300.0)))
    }

    @Test
    fun `describe 通过出指标串退回出原因`() {
        val ok = host.describe(FormInput(30.0, 3.0, 300.0))
        assertTrue(ok.contains("节数"))
        val bad = host.describe(FormInput(0.0, 3.0, 300.0))
        assertEquals("外径必须为正数", bad)
    }

    @Test
    fun `countByBand 退回件不计档 countSoundWall 数稳妥件`() {
        val inputs = listOf(
            FormInput(15.0, 1.5, 300.0),
            FormInput(30.0, 3.0, 300.0),
            FormInput(100.0, 10.0, 300.0),
            FormInput(0.0, 3.0, 300.0)
        )
        val counts = host.countByBand(inputs)
        assertEquals(1, counts[FormBand.SLIM])
        assertEquals(1, counts[FormBand.MIDDLE])
        assertEquals(1, counts[FormBand.FAT])
        assertEquals(3, host.countSoundWall(inputs))
    }

    @Test
    fun `计算器纯函数分级余量内孔面积`() {
        assertEquals("优", FormStatsCalculator.yieldGrade(1.0))
        assertEquals(0.0, FormStatsCalculator.leftoverPitch(300.0), 1e-9)
        assertEquals(150.0, FormStatsCalculator.leftoverPitch(150.0), 1e-9)
        assertEquals(PI * 12.0 * 12.0, FormStatsCalculator.innerArea(30.0, 3.0), 1e-9)
        assertTrue(FormStatsCalculator.wallSound(0.15))
        assertFalse(FormStatsCalculator.wallSound(0.4))
    }
}
