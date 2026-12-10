package io.legado.app.core.host.stockpilestep

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 水位五阶 Host 验收：覆盖五阶正常落阶、边界等值归属、非法入参、幂等与汇总。
 * 为什么等值边界逐条成测：归阶口径写死在业务里，浮点越界最容易把边界判错阶。
 */
class StockpilestepHostTest {

    private val host = StockpilestepHost()

    @Test
    fun `低水位落入空阶`() {
        val r = host.classify(20.0, 1000.0)
        assertEquals(StepLevel.EMPTY, r.level)
        assertTrue(r.isValid)
    }

    @Test
    fun `偏低水位落入薄阶`() {
        val r = host.classify(200.0, 1000.0)
        assertEquals(StepLevel.THIN, r.level)
    }

    @Test
    fun `中段水位落入常阶`() {
        val r = host.classify(500.0, 1000.0)
        assertEquals(StepLevel.NORMAL, r.level)
    }

    @Test
    fun `高位水位落入满阶`() {
        val r = host.classify(900.0, 1000.0)
        assertEquals(StepLevel.FULL, r.level)
    }

    @Test
    fun `超仓容落入溢阶`() {
        val r = host.classify(1200.0, 1000.0)
        assertEquals(StepLevel.OVERFLOW, r.level)
    }

    @Test
    fun `等值零点零五归薄阶`() {
        val r = host.classify(50.0, 1000.0)
        assertEquals(StepLevel.THIN, r.level)
        assertEquals(0.05, r.ratio, 1e-9)
    }

    @Test
    fun `等值零点三五归常阶`() {
        val r = host.classify(350.0, 1000.0)
        assertEquals(StepLevel.NORMAL, r.level)
    }

    @Test
    fun `等值零点七零归满阶`() {
        val r = host.classify(700.0, 1000.0)
        assertEquals(StepLevel.FULL, r.level)
    }

    @Test
    fun `等值一倍归满阶不归溢`() {
        val r = host.classify(1000.0, 1000.0)
        assertEquals(StepLevel.FULL, r.level)
        assertEquals(1.0, r.ratio, 1e-9)
    }

    @Test
    fun `零库存落入空阶`() {
        val r = host.classify(0.0, 1000.0)
        assertEquals(StepLevel.EMPTY, r.level)
        assertEquals(0.0, r.ratio, 1e-9)
    }

    @Test
    fun `零容量判为仓容非法`() {
        val r = host.classify(100.0, 0.0)
        assertFalse(r.isValid)
        assertEquals(StepErrorCode.BAD_CAPACITY, r.errorCode)
    }

    @Test
    fun `库存为 NaN 判为非有限`() {
        val r = host.classify(Double.NaN, 1000.0)
        assertFalse(r.isValid)
        assertEquals(StepErrorCode.NOT_FINITE, r.errorCode)
    }

    @Test
    fun `负库存判为库存非法`() {
        val r = host.classify(-10.0, 1000.0)
        assertFalse(r.isValid)
        assertEquals(StepErrorCode.NEGATIVE_STOCK, r.errorCode)
    }

    @Test
    fun `略超一倍仍落溢阶`() {
        val r = host.classify(1010.0, 1000.0)
        assertEquals(StepLevel.OVERFLOW, r.level)
    }

    @Test
    fun `同一入参两次落阶一致即幂等`() {
        val first = host.classify(400.0, 1000.0)
        val second = host.classify(400.0, 1000.0)
        assertEquals(first.level, second.level)
        assertEquals(first.ratio, second.ratio, 1e-9)
    }

    @Test
    fun `汇总按阶计数并选出主导阶`() {
        val results = listOf(
            host.classify(20.0, 1000.0),
            host.classify(200.0, 1000.0),
            host.classify(300.0, 1000.0),
            host.classify(900.0, 1000.0)
        )
        val stats = StockpilestepStats().summarize(results)
        assertEquals(4, stats.validCount)
        assertEquals(2, stats.countsByLevel[StepLevel.THIN])
        assertEquals(StepLevel.THIN, stats.dominantLevel)
    }

    @Test
    fun `空样本汇总无主导阶`() {
        val stats = StockpilestepStats().summarize(emptyList())
        assertEquals(0, stats.totalCount)
        assertNull(stats.dominantLevel)
    }

    @Test
    fun `批量落阶保持输入顺序`() {
        val inputs = listOf(
            StepInput(20.0, 1000.0),
            StepInput(500.0, 1000.0),
            StepInput(1200.0, 1000.0)
        )
        val results = host.classifyBatch(inputs)
        assertEquals(3, results.size)
        assertEquals(StepLevel.EMPTY, results[0].level)
        assertEquals(StepLevel.NORMAL, results[1].level)
        assertEquals(StepLevel.OVERFLOW, results[2].level)
    }

    @Test
    fun `缺粮与超仓计数分别归集`() {
        val results = listOf(
            host.classify(20.0, 1000.0),
            host.classify(200.0, 1000.0),
            host.classify(500.0, 1000.0),
            host.classify(1200.0, 1000.0)
        )
        val stats = StockpilestepStats().summarize(results)
        assertEquals(2, stats.understockedCount)
        assertEquals(1, stats.overflowedCount)
    }

    @Test
    fun `阶别元数据带处置建议`() {
        val meta = host.metaOf(StepLevel.OVERFLOW)
        assertEquals("溢", meta.label)
        assertTrue(meta.action.isNotEmpty())
    }

    @Test
    fun `水位上升走势判为上涨`() {
        val trend = host.trend(0.20, 0.50)
        assertTrue(trend.isValid)
        assertTrue(trend.rising)
        assertFalse(trend.falling)
    }

    @Test
    fun `水位不变走势判为持平`() {
        val trend = host.trend(0.40, 0.40)
        assertTrue(trend.steady)
        assertEquals(0.0, trend.delta, 1e-9)
    }

    @Test
    fun `非有限水位走势判为非法`() {
        val trend = host.trend(Double.NaN, 0.5)
        assertFalse(trend.isValid)
    }

    @Test
    fun `结果描述带阶别名与建议`() {
        val r = host.classify(900.0, 1000.0)
        val text = host.describe(r)
        assertTrue(text.contains("满"))
        assertTrue(text.isNotEmpty())
    }

    @Test
    fun `高水位计数归集满与溢`() {
        val results = listOf(
            host.classify(500.0, 1000.0),
            host.classify(900.0, 1000.0),
            host.classify(1200.0, 1000.0)
        )
        val stats = StockpilestepStats().summarize(results)
        assertEquals(2, stats.highWaterCount)
    }

    // 主路径：容量 1.0 压在下限等号为正，库存 0.5 水位比 0.5 落常阶。
    @Test
    fun `capacity one lower bound valid normal`() {
        val r = host.classify(0.5, 1.0)
        assertTrue(r.isValid)
        assertEquals(StepLevel.NORMAL, r.level)
        assertEquals(0.5, r.ratio, 1e-9)
    }

    // 边界：走势差额恰为持平阈值 1e-9 等号，不判上涨，归持平。
    @Test
    fun `steady epsilon equal treated steady`() {
        val trend = host.trend(0.20, 0.20 + STEADY_EPSILON)
        assertTrue(trend.steady)
        assertFalse(trend.rising)
        assertFalse(trend.falling)
        assertEquals(STEADY_EPSILON, trend.delta, 1e-12)
    }
}
