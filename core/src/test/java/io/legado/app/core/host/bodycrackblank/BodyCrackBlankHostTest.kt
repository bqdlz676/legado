package io.legado.app.core.host.bodycrackblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 六种兜底单测。
 * 覆盖：空坯、零口沿、负器高、全 NaN、极巨、极微六条分支，正常件，
 * 清洗后量纲夹紧，幂等，空态汇总与分支计数。
 */
class BodyCrackBlankHostTest {

    private val host = BodyCrackBlankHost()
    private val aggregator = BodyCrackBlankStatsAggregator()

    @Test
    fun `空瓮坯归为空坯兜底`() {
        val r = host.emptyBlank()
        assertEquals(BlankReason.EMPTY_BLANK, r.reasonCode)
        assertTrue(r.isFallback)
    }

    @Test
    fun `零口沿径归为零口沿兜底`() {
        val r = host.zeroMouth()
        assertEquals(BlankReason.ZERO_MOUTH, r.reasonCode)
    }

    @Test
    fun `负器高归为负器高兜底`() {
        val r = host.negHeight()
        assertEquals(BlankReason.NEG_HEIGHT, r.reasonCode)
    }

    @Test
    fun `全 NaN 归为全 NaN 兜底`() {
        val r = host.allNan()
        assertEquals(BlankReason.ALL_NAN, r.reasonCode)
    }

    @Test
    fun `极巨超上限归为超上限兜底`() {
        val r = host.overMax()
        assertEquals(BlankReason.OVER_MAX, r.reasonCode)
    }

    @Test
    fun `极微低于下限归为低于下限兜底`() {
        val r = host.underMin()
        assertEquals(BlankReason.UNDER_MIN, r.reasonCode)
    }

    @Test
    fun `合法量纲判正常不触发兜底`() {
        val r = host.evaluate(300.0, 120.0, 400.0)
        assertEquals(BlankReason.NORMAL, r.reasonCode)
        assertFalse(r.isFallback)
    }

    @Test
    fun `全 NaN 结果安全值归零且对象非空`() {
        val r = host.allNan()
        assertEquals(0.0, r.safeBelly, 1e-9)
        assertEquals(0.0, r.safeMouth, 1e-9)
        assertEquals(0.0, r.safeHeight, 1e-9)
    }

    @Test
    fun `极巨件腹径夹紧到上限`() {
        val r = host.overMax()
        assertEquals(BlankBounds.BELLY_MAX, r.safeBelly, 1e-9)
    }

    @Test
    fun `极微件量纲夹紧到下限`() {
        val r = host.underMin()
        assertEquals(BlankBounds.BELLY_MIN, r.safeBelly, 1e-9)
        assertEquals(BlankBounds.MOUTH_MIN, r.safeMouth, 1e-9)
        assertEquals(BlankBounds.HEIGHT_MIN, r.safeHeight, 1e-9)
    }

    @Test
    fun `负器高安全高度归零`() {
        val r = host.negHeight()
        assertEquals(0.0, r.safeHeight, 1e-9)
    }

    @Test
    fun `逐项传零与空坯工厂等价`() {
        assertEquals(host.emptyBlank(), host.evaluate(0.0, 0.0, 0.0))
    }

    @Test
    fun `单项 NaN 同样归全 NaN 兜底`() {
        val r = host.evaluate(Double.NaN, 120.0, 400.0)
        assertEquals(BlankReason.ALL_NAN, r.reasonCode)
    }

    @Test
    fun `同一入参重复判定结果一致（幂等）`() {
        assertEquals(host.evaluate(300.0, 0.0, 400.0), host.evaluate(300.0, 0.0, 400.0))
    }

    @Test
    fun `空批汇总返回空态对象`() {
        assertEquals(BodyCrackBlankStats.EMPTY, aggregator.summarize(emptyList()))
    }

    @Test
    fun `汇总六类分支计数与兜底总数一致`() {
        val items = listOf(
            host.emptyBlank(),
            host.zeroMouth(),
            host.negHeight(),
            host.allNan(),
            host.overMax(),
            host.underMin(),
            host.evaluate(300.0, 120.0, 400.0)
        )
        val stats = aggregator.summarize(items)
        assertEquals(7, stats.total)
        assertEquals(1, stats.normalCount)
        assertEquals(6, stats.fallbackCount)
        assertEquals(1, stats.emptyBlankCount)
        assertEquals(1, stats.zeroMouthCount)
        assertEquals(1, stats.negHeightCount)
        assertEquals(1, stats.allNanCount)
        assertEquals(1, stats.overMaxCount)
        assertEquals(1, stats.underMinCount)
    }

    @Test
    fun `按原因码计数与分支一致`() {
        val items = listOf(host.allNan(), host.allNan(), host.overMax())
        assertEquals(2, aggregator.countByReason(items, BlankReason.ALL_NAN))
        assertEquals(1, aggregator.countByReason(items, BlankReason.OVER_MAX))
    }

    @Test
    fun `原因中文名不为空`() {
        val r = host.underMin()
        assertTrue(r.reasonLabel.isNotBlank())
    }
}
