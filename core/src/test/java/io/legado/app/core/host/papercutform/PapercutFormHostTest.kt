package io.legado.app.core.host.papercutform

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * papercutform 测试：覆盖正常推算、边界（0/1/极大/NaN/极微）、非法入参、
 * 幂等、空态汇总与分档归属；全部断言走确定值，不依赖随机或环境状态。
 */
class PapercutFormHostTest {

    private val host = PapercutFormHost()
    private val stats = PapercutFormStats()

    @Test
    fun `正常纸样面积弧长厚度三项推算有效`() {
        // 100×200 毫米、对折 2 次、单层 0.1 毫米的常规样例。
        val r = host.evaluate(PapercutFormInput(100.0, 200.0, 2, 0.1))
        assertTrue(r.ok)
        // 面积 = 100 × 200。
        assertEquals(20_000.0, r.unfoldedAreaMm2, 1e-9)
        // 轮廓周长 = 2 × (100 + 200)，可剪弧长取展开周长。
        assertEquals(600.0, r.cuttableArcMm, 1e-9)
        // 折后 4 层，总厚 = 0.1 × 4。
        assertEquals(0.4, r.foldedThicknessMm, 1e-9)
        assertEquals(4, r.layerCount)
    }

    @Test
    fun `零次对折层数保持一层`() {
        // foldCount=0 是折叠次数下界，层数必须为 1 而不是 0。
        val r = host.evaluate(PapercutFormInput(50.0, 50.0, 0, 0.1))
        assertTrue(r.ok)
        assertEquals(1, r.layerCount)
        assertEquals(0.1, r.foldedThicknessMm, 1e-9)
    }

    @Test
    fun `宽度为零判非法宽度不抛异常`() {
        // 零宽度属于非正入参，应返回错误码对象而不是抛异常。
        val r = host.evaluate(PapercutFormInput(0.0, 100.0, 1, 0.1))
        assertNotNull(r)
        assertTrue(!r.ok)
        assertEquals(FormCode.BAD_WIDTH, r.code)
    }

    @Test
    fun `长度为负判非法长度`() {
        // 负长度视为方向录反，单列长度错误码。
        val r = host.evaluate(PapercutFormInput(100.0, -10.0, 1, 0.1))
        assertEquals(FormCode.BAD_LENGTH, r.code)
    }

    @Test
    fun `折叠次数为负判非法折叠`() {
        // 负折叠次数没有物理意义，归入折叠错误码。
        val r = host.evaluate(PapercutFormInput(100.0, 100.0, -1, 0.1))
        assertEquals(FormCode.BAD_FOLD, r.code)
    }

    @Test
    fun `折叠次数超上限判非法折叠`() {
        // MAX_FOLD=12，13 次对折超出手工与移位口径上限。
        val r = host.evaluate(PapercutFormInput(100.0, 100.0, 13, 0.1))
        assertEquals(FormCode.BAD_FOLD, r.code)
    }

    @Test
    fun `单层厚度为负判非法厚度`() {
        // 负厚度是方向录反，归入厚度错误码。
        val r = host.evaluate(PapercutFormInput(100.0, 100.0, 1, -0.2))
        assertEquals(FormCode.BAD_THICK, r.code)
    }

    @Test
    fun `单层厚度为零判非法厚度`() {
        // 零厚度叠层总厚必为零，按非法厚度处理。
        val r = host.evaluate(PapercutFormInput(100.0, 100.0, 1, 0.0))
        assertEquals(FormCode.BAD_THICK, r.code)
    }

    @Test
    fun `全 NaN 入参返全量非数字码`() {
        // 宽长厚均为 NaN，必须归 ALL_NAN 而不是普通越界。
        val r = host.evaluate(PapercutFormInput(Double.NaN, Double.NaN, 1, Double.NaN))
        assertEquals(FormCode.ALL_NAN, r.code)
        assertNotNull(r)
    }

    @Test
    fun `无穷大入参返无穷码`() {
        // 正无穷宽度不能进入面积乘法，归 INFINITE。
        val r = host.evaluate(PapercutFormInput(Double.POSITIVE_INFINITY, 100.0, 1, 0.1))
        assertEquals(FormCode.INFINITE, r.code)
    }

    @Test
    fun `纸幅极巨超上限判非法宽度`() {
        // 100000 毫米远超 MAX_DIM_MM=10000，单位错位典型场景。
        val r = host.evaluate(PapercutFormInput(100_000.0, 100.0, 1, 0.1))
        assertEquals(FormCode.BAD_WIDTH, r.code)
    }

    @Test
    fun `纸幅极微低于下限判非法宽度`() {
        // 0.1 毫米低于 MIN_DIM_MM=0.5，按极微兜底。
        val r = host.evaluate(PapercutFormInput(0.1, 100.0, 1, 0.1))
        assertEquals(FormCode.BAD_WIDTH, r.code)
    }

    @Test
    fun `边界下限宽度合法通过`() {
        // MIN_DIM_MM 本身是闭区间下界，应判合法。
        val r = host.evaluate(PapercutFormInput(FormSpec.MIN_DIM_MM, 100.0, 0, FormSpec.MIN_THICK_MM))
        assertTrue(r.ok)
    }

    @Test
    fun `同入参连算两次结果幂等一致`() {
        // 幂等：Host 无缓存无随机，两次结果逐字段相等。
        val input = PapercutFormInput(120.0, 80.0, 3, 0.12)
        val (first, second) = host.evaluateTwice(input)
        assertEquals(first.unfoldedAreaMm2, second.unfoldedAreaMm2, 1e-9)
        assertEquals(first.cuttableArcMm, second.cuttableArcMm, 1e-9)
        assertEquals(first.foldedThicknessMm, second.foldedThicknessMm, 1e-9)
        assertEquals(first.layerCount, second.layerCount)
    }

    @Test
    fun `空样本汇总全零且不除零`() {
        // 空态：汇总列表为空，各计数与均值都应为零，合格率兜底为 0。
        val s = stats.summarize(emptyList())
        assertEquals(0, s.total)
        assertEquals(0, s.okCount)
        assertEquals(0, s.failCount)
        assertEquals(0.0, s.avgAreaMm2, 1e-9)
        assertEquals(0.0, stats.passRatio(emptyList()), 1e-9)
    }

    @Test
    fun `失败样本不计入成功均值`() {
        // 混入一条失败样本：面积均值只取成功项，哨兵零值不拉低均值。
        val ok = host.evaluate(PapercutFormInput(100.0, 100.0, 0, 0.1))
        val bad = host.evaluate(PapercutFormInput(-1.0, 100.0, 0, 0.1))
        val s = stats.summarize(listOf(ok, bad))
        assertEquals(2, s.total)
        assertEquals(1, s.okCount)
        assertEquals(1, s.failCount)
        assertEquals(10_000.0, s.avgAreaMm2, 1e-9)
    }

    @Test
    fun `错误码分组计数可单独核对`() {
        // 两条宽度非法、一条厚度非法，按码分组应分别命中。
        val a = host.evaluate(PapercutFormInput(-1.0, 100.0, 0, 0.1))
        val b = host.evaluate(PapercutFormInput(-2.0, 100.0, 0, 0.1))
        val c = host.evaluate(PapercutFormInput(100.0, 100.0, 0, -0.1))
        assertEquals(2, stats.countByCode(listOf(a, b, c), FormCode.BAD_WIDTH))
        assertEquals(1, stats.countByCode(listOf(a, b, c), FormCode.BAD_THICK))
    }

    @Test
    fun `面积分档小件中件大件待定归属正确`() {
        // 分档边界逐项核对：1000 以下小件，1000–10000 中件，以上大件，非正待定。
        assertEquals("小件", stats.areaBand(500.0))
        assertEquals("中件", stats.areaBand(5_000.0))
        assertEquals("大件", stats.areaBand(20_000.0))
        assertEquals("待定", stats.areaBand(0.0))
    }

    @Test
    fun `厚度分档薄叠常叠厚叠待定归属正确`() {
        // 厚度档距与手感区间对应；非正归待定。
        assertEquals("薄叠", stats.thicknessBand(0.5))
        assertEquals("常叠", stats.thicknessBand(2.0))
        assertEquals("厚叠", stats.thicknessBand(4.0))
        assertEquals("待定", stats.thicknessBand(-0.1))
    }

    @Test
    fun `安全比值分母为零返零`() {
        // 除零兜底：whole=0 时返 0，不抛算术异常。
        assertEquals(0.0, stats.safeRatio(3, 0), 1e-9)
        // 正常比值 3/5 = 0.6。
        assertEquals(0.6, stats.safeRatio(3, 5), 1e-9)
    }

    @Test
    fun `折后轮廓按交替轴向逐次减半`() {
        // 100×200 折 2 次：先折长轴得 100×100，再折宽轴得 50×100。
        val outline = host.foldedOutline(PapercutFormInput(100.0, 200.0, 2, 0.1))
        assertEquals(50.0, outline.foldedWidthMm, 1e-9)
        assertEquals(100.0, outline.foldedLengthMm, 1e-9)
        assertEquals(2, outline.axes.size)
    }

    @Test
    fun `长宽比合法入参可算非法入参返哨兵`() {
        // 合法：200/100 = 2.0；非法宽度返 0。
        assertEquals(2.0, host.aspectRatio(PapercutFormInput(100.0, 200.0, 0, 0.1)), 1e-9)
        assertEquals(0.0, host.aspectRatio(PapercutFormInput(-1.0, 200.0, 0, 0.1)), 1e-9)
    }

    @Test
    fun `批量推算顺序一致单条失败不拖垮批次`() {
        // 两条合法夹一条非法：批次三条都返回对象，顺序与入参一致。
        val inputs = listOf(
            PapercutFormInput(60.0, 60.0, 1, 0.1),
            PapercutFormInput(-1.0, 60.0, 1, 0.1),
            PapercutFormInput(80.0, 40.0, 2, 0.1)
        )
        val batch = host.evaluateBatch(inputs)
        assertEquals(3, batch.size)
        assertTrue(batch[0].ok)
        assertTrue(!batch[1].ok)
        assertTrue(batch[2].ok)
    }

    @Test
    fun `层数分档单层少层多层待定归属正确`() {
        // 层数档距与揭离粘连风险对应；非正归待定。
        assertEquals("单层", stats.layerBand(1))
        assertEquals("少层", stats.layerBand(4))
        assertEquals("多层", stats.layerBand(8))
        assertEquals("待定", stats.layerBand(0))
    }

    @Test
    fun `分档分布与平均层数汇总一致`() {
        // 两条成功一条失败：面积分布含待定，平均层数只算成功。
        val okA = host.evaluate(PapercutFormInput(100.0, 100.0, 0, 0.1))
        val okB = host.evaluate(PapercutFormInput(100.0, 100.0, 2, 0.1))
        val bad = host.evaluate(PapercutFormInput(-1.0, 100.0, 0, 0.1))
        val results = listOf(okA, okB, bad)
        assertEquals(1, stats.areaBandDistribution(results)["中件"])
        assertEquals(1, stats.areaBandDistribution(results)["待定"])
        assertEquals(2.5, stats.avgLayerCount(results), 1e-9)
    }

    @Test
    fun `全部非法入参均返回确定对象不抛异常`() {
        // 逐类非法入参各取一条，断言结果对象非 null 且 ok 为 false。
        val cases = listOf(
            PapercutFormInput(Double.NaN, 1.0, 1, 0.1),
            PapercutFormInput(1.0, Double.NaN, 1, 0.1),
            PapercutFormInput(Double.NEGATIVE_INFINITY, 1.0, 1, 0.1),
            PapercutFormInput(1.0, 1.0, -3, 0.1),
            PapercutFormInput(1.0, 1.0, 1, 9.0)
        )
        cases.forEach { input ->
            val r = host.evaluate(input)
            assertNotNull(r)
            assertTrue(!r.ok)
        }
    }
}
