package io.legado.app.core.host.heddlestep

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 节奏落阶 Host 自测：覆盖五阶区间、边界等值归属、非法入参与幂等。
 */
class StepHostTest {

    private val host = StepHost()

    @Test
    fun `低速六十次归入缓阶`() {
        val result = host.classify(StepModel(60.0))
        assertEquals(StepModel.StepCode.OK, result.code)
        assertEquals(StepModel.StepLevel.SLOW, result.stats.level)
    }

    @Test
    fun `边界一百二十归属匀阶`() {
        val result = host.classifyRaw(120.0)
        assertEquals(StepModel.StepLevel.EVEN, result.stats.level)
    }

    @Test
    fun `一百九十九点九仍在匀阶`() {
        val result = host.classifyRaw(199.9)
        assertEquals(StepModel.StepLevel.EVEN, result.stats.level)
    }

    @Test
    fun `边界二百归属急阶`() {
        val result = host.classifyRaw(200.0)
        assertEquals(StepModel.StepLevel.BRISK, result.stats.level)
    }

    @Test
    fun `边界三百归属连阶`() {
        val result = host.classifyRaw(300.0)
        assertEquals(StepModel.StepLevel.RAPID, result.stats.level)
    }

    @Test
    fun `边界四百二十归属飞阶`() {
        val result = host.classifyRaw(420.0)
        assertEquals(StepModel.StepLevel.FLIGHT, result.stats.level)
    }

    @Test
    fun `飞阶上不封顶`() {
        val result = host.classifyRaw(900.0)
        assertEquals(StepModel.StepLevel.FLIGHT, result.stats.level)
        assertTrue(result.stats.upperBound.isInfinite())
    }

    @Test
    fun `间隔毫秒按六万除以次数反推`() {
        val result = host.classifyRaw(60.0)
        assertEquals(1000.0, result.stats.intervalMs, 1.0E-9)
    }

    @Test
    fun `NaN 节奏返回 NaN 码`() {
        val result = host.classify(StepModel(Double.NaN))
        assertEquals(StepModel.StepCode.NAN_RPM, result.code)
    }

    @Test
    fun `负节奏返回负值码`() {
        val result = host.classifyRaw(-10.0)
        assertEquals(StepModel.StepCode.NEGATIVE_RPM, result.code)
    }

    @Test
    fun `零节奏返回停车码`() {
        val result = host.classifyRaw(0.0)
        assertEquals(StepModel.StepCode.ZERO_RPM, result.code)
    }

    @Test
    fun `非法入参结果非空且阶别为兜底`() {
        val result = host.classifyRaw(Double.NaN)
        assertNotNull(result.stats)
        assertEquals(-1, result.stats.levelIndex)
    }

    @Test
    fun `落阶自检数值落在所报区间内`() {
        val result = host.classifyRaw(250.0)
        assertTrue(result.stats.withinBounds())
    }

    @Test
    fun `同一入参两次落阶一致幂等`() {
        val first = host.classifyRaw(250.0)
        val second = host.classifyRaw(250.0)
        assertEquals(first.stats.level, second.stats.level)
        assertEquals(first.stats.intervalMs, second.stats.intervalMs, 1.0E-12)
    }

    @Test
    fun `倍率为节奏除以一百二十基准`() {
        val result = host.classifyRaw(240.0)
        assertEquals(2.0, result.stats.speedRatio, 1.0E-9)
    }

    @Test
    fun `批量落阶顺序与入参一致`() {
        val results = host.classifyAll(listOf(StepModel(60.0), StepModel(300.0), StepModel(500.0)))
        assertEquals(3, results.size)
        assertEquals(StepModel.StepLevel.SLOW, results[0].stats.level)
        assertEquals(StepModel.StepLevel.RAPID, results[1].stats.level)
        assertEquals(StepModel.StepLevel.FLIGHT, results[2].stats.level)
    }

    // 对账 · 汇总合法非法、高速与停车计数及快慢极值。
    @Test
    fun `summary distribution high speed and stopped counts`() {
        val models = listOf(StepModel(60.0), StepModel(300.0), StepModel(500.0), StepModel(0.0))
        val s = host.summarize(models)
        assertEquals(3, s.validCount)
        assertEquals(1, s.invalidCount)
        assertEquals(2, s.highSpeedCount)
        assertEquals(1, s.stoppedCount)
        assertEquals(StepModel.StepLevel.FLIGHT, s.fastestLevel)
        assertEquals(StepModel.StepLevel.SLOW, s.slowestLevel)
    }

    // 对账 · 平均间隔按合法条目取均值；阶别顺序差回查。
    @Test
    fun `average interval and order delta`() {
        val results = host.classifyAll(listOf(StepModel(60.0), StepModel(300.0)))
        assertEquals(600.0, host.averageInterval(results), 1e-9)
        assertEquals(3, host.orderDelta(StepModel(300.0), StepModel(60.0)))
    }
}
