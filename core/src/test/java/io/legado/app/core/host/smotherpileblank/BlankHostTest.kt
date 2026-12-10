package io.legado.app.core.host.smotherpileblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 六种兜底测试：空窑体、零窑径、负装柴、全 NaN、极巨、极微，外加正常态与统计。
 */
class BlankHostTest {

    private val host = BlankHost()
    private val stats = BlankStats()

    @Test
    fun `空窑体命中兜底`() {
        val result = host.fallbackEmpty()
        assertEquals(BlankScenario.EMPTY_BODY, result.scenario)
        assertEquals(BlankCode.FALLBACK, result.status)
    }

    @Test
    fun `零窑径命中兜底`() {
        val result = host.fallbackZeroDiameter()
        assertEquals(BlankScenario.ZERO_DIAMETER, result.scenario)
        assertTrue(result.clamped)
    }

    @Test
    fun `负装柴命中兜底并钳零`() {
        val result = host.fallbackNegativeWood()
        assertEquals(BlankScenario.NEGATIVE_WOOD, result.scenario)
        assertEquals(0.0, result.woodLoadKg, 1e-9)
    }

    @Test
    fun `全 NaN 命中兜底并补默认`() {
        val result = host.fallbackAllNaN()
        assertEquals(BlankScenario.ALL_NAN, result.scenario)
        assertTrue(result.diameterM > 0.0)
        assertTrue(result.heightM > 0.0)
        assertTrue(result.woodLoadKg > 0.0)
    }

    @Test
    fun `极巨参数钳到上限`() {
        val result = host.fallbackHuge()
        assertEquals(BlankScenario.HUGE, result.scenario)
        assertEquals(BlankConstant.DIAMETER_MAX, result.diameterM, 1e-9)
        assertEquals(BlankConstant.WOOD_MAX, result.woodLoadKg, 1e-9)
    }

    @Test
    fun `极微参数钳到下限`() {
        val result = host.fallbackTiny()
        assertEquals(BlankScenario.TINY, result.scenario)
        assertEquals(BlankConstant.DIAMETER_MIN, result.diameterM, 1e-9)
    }

    @Test
    fun `正常入参不触发兜底`() {
        val result = host.resolve(BlankInput(2.0, 1.5, 800.0))
        assertEquals(BlankScenario.NORMAL, result.scenario)
        assertEquals(BlankCode.OK, result.status)
        assertFalse(result.clamped)
    }

    @Test
    fun `兜底结果字段齐全无空值`() {
        val result = host.fallbackAllNaN()
        assertNotNull(result.message)
        assertNotNull(result.scenario)
        assertNotNull(result)
    }

    @Test
    fun `单项窑径 NaN 补默认`() {
        assertEquals(BlankConstant.DEFAULT_DIAMETER, host.sanitizeDiameter(Double.NaN), 1e-9)
    }

    @Test
    fun `单项窑高超限钳上限`() {
        assertEquals(BlankConstant.HEIGHT_MAX, host.sanitizeHeight(99.0), 1e-9)
    }

    @Test
    fun `单项柴量负值钳零`() {
        assertEquals(0.0, host.sanitizeWood(-30.0), 1e-9)
    }

    @Test
    fun `空批次统计全零`() {
        val summary = stats.summarize(emptyList())
        assertEquals(0, summary.total)
        assertFalse(summary.coveredAllSix)
    }

    @Test
    fun `六场景工厂全部覆盖`() {
        val results = listOf(
            host.fallbackEmpty(),
            host.fallbackZeroDiameter(),
            host.fallbackNegativeWood(),
            host.fallbackAllNaN(),
            host.fallbackHuge(),
            host.fallbackTiny(),
        )
        assertTrue(stats.summarize(results).coveredAllSix)
    }

    @Test
    fun `未覆盖场景可列出`() {
        val results = listOf(host.fallbackEmpty())
        assertTrue(stats.missingScenarios(results).contains(BlankScenario.HUGE))
    }

    @Test
    fun `兜底占比可算`() {
        val results = listOf(
            host.fallbackEmpty(),
            host.resolve(BlankInput(2.0, 1.5, 800.0)),
        )
        assertTrue(stats.fallbackRate(results) > 0.0)
    }

    @Test
    fun `兜底判定幂等两次一致`() {
        val input = BlankInput(0.0, 1.5, -10.0)
        assertEquals(host.resolve(input), host.resolve(input))
    }

    @Test
    fun `兜底结果均经过钳制`() {
        val results = listOf(
            host.fallbackZeroDiameter(),
            host.fallbackHuge(),
            host.fallbackTiny(),
        )
        assertTrue(stats.allClamped(results))
    }

    @Test
    fun `正常占比可算`() {
        val results = listOf(
            host.resolve(BlankInput(2.0, 1.5, 800.0)),
            host.fallbackEmpty(),
        )
        assertTrue(stats.normalRate(results) > 0.0)
    }

    @Test
    fun `场景命中可查`() {
        val results = listOf(host.fallbackNegativeWood())
        assertTrue(stats.hasScenario(results, BlankScenario.NEGATIVE_WOOD))
        assertFalse(stats.hasScenario(results, BlankScenario.HUGE))
    }

    @Test
    fun `正常入参识别为非兜底`() {
        assertTrue(host.isNormal(BlankInput(2.0, 1.5, 800.0)))
        assertFalse(host.isNormal(BlankInput(0.0, 1.5, 800.0)))
    }

    @Test
    fun `六类兜底场景清单齐全`() {
        assertEquals(6, host.allFallbackScenarios().size)
    }

    @Test
    fun `场景计数快照可读`() {
        val results = listOf(host.fallbackEmpty(), host.fallbackEmpty())
        assertEquals(2, stats.scenarioSnapshot(results)[BlankScenario.EMPTY_BODY])
    }

    // 主路径：窑径/窑高/柴量压在下限等号（0.1、0.1、0.0）合法，判正常不兜底。
    @Test
    fun `lower bound equal values stay normal`() {
        val result = host.resolve(BlankInput(0.1, 0.1, 0.0))
        assertEquals(BlankScenario.NORMAL, result.scenario)
        assertEquals(BlankCode.OK, result.status)
        assertFalse(result.clamped)
        assertEquals(0.1, result.diameterM, 1e-9)
        assertEquals(0.1, result.heightM, 1e-9)
        assertEquals(0.0, result.woodLoadKg, 1e-9)
    }

    // 边界：窑径/窑高/柴量压在上限等号（6.0、5.0、50000.0）合法，判正常不兜底。
    @Test
    fun `upper bound equal values stay normal`() {
        val result = host.resolve(BlankInput(6.0, 5.0, 50000.0))
        assertEquals(BlankScenario.NORMAL, result.scenario)
        assertEquals(BlankCode.OK, result.status)
        assertFalse(result.clamped)
        assertEquals(6.0, result.diameterM, 1e-9)
        assertEquals(5.0, result.heightM, 1e-9)
        assertEquals(50000.0, result.woodLoadKg, 1e-9)
    }
}
