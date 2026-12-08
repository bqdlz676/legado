package io.legado.app.core.host.kitestringblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * kitestringblank 六种兜底单测。
 * 覆盖：六类异常入参各返回确定对象、正常路径、幂等、空态、统计口径；全程不抛异常、不回 null。
 */
class BlankHostTest {

    private val host = BlankHost()
    private val stats = BlankStatsHost()

    @Test
    fun `空骨架兜底为确定对象`() {
        val r = host.evaluate(BlankParams(0.0, 0, 0.0, present = false))
        assertTrue(r.handled)
        assertEquals(BlankKind.EMPTY_SKELETON, r.kind)
        assertEquals(BLANK_CODE_EMPTY, r.code)
        assertEquals(0.0, r.fallbackArea, 1e-12)
        assertEquals(0.0, r.fallbackLineM, 1e-12)
    }

    @Test
    fun `零翼展兜底`() {
        val r = host.evaluate(BlankParams(0.0, 3, 45.0, present = true))
        assertEquals(BlankKind.ZERO_WINGSPAN, r.kind)
        assertEquals(BLANK_CODE_ZERO_WING, r.code)
        assertEquals(0.0, r.fallbackArea, 1e-12)
    }

    @Test
    fun `负迎风角兜底面积为零`() {
        val r = host.evaluate(BlankParams(2.0, 3, -6.0, present = true))
        assertEquals(BlankKind.NEG_ANGLE, r.kind)
        assertEquals(BLANK_CODE_NEG_ANGLE, r.code)
        assertEquals(0.0, r.fallbackArea, 1e-12)
        assertTrue(r.fallbackLineM > 0.0)
    }

    @Test
    fun `参数全 NaN 兜底`() {
        val r = host.evaluate(BlankParams(Double.NaN, 3, Double.NaN, present = true))
        assertEquals(BlankKind.ALL_NAN, r.kind)
        assertEquals(BLANK_CODE_ALL_NAN, r.code)
    }

    @Test
    fun `极巨超上限兜底`() {
        val r = host.evaluate(BlankParams(60.0, 6, 45.0, present = true))
        assertEquals(BlankKind.OVERSIZE, r.kind)
        assertEquals(BLANK_CODE_OVERSIZE, r.code)
        assertEquals(BLANK_WINGSPAN_MAX * 0.55, r.fallbackArea, 1e-12)
    }

    @Test
    fun `极微低于下限兜底`() {
        val r = host.evaluate(BlankParams(0.01, 3, 30.0, present = true))
        assertEquals(BlankKind.UNDERSIZE, r.kind)
        assertEquals(BLANK_CODE_UNDERSIZE, r.code)
        assertEquals(BLANK_WINGSPAN_MIN * 0.55, r.fallbackArea, 1e-12)
    }

    @Test
    fun `正常路径不进兜底`() {
        val r = host.evaluate(BlankParams(2.0, 4, 45.0, present = true))
        assertEquals(BlankKind.NONE, r.kind)
        assertEquals(BLANK_CODE_OK, r.code)
        assertTrue(r.fallbackArea > 0.0)
    }

    @Test
    fun `六种兜底样例类别齐全`() {
        val six = host.evaluateSix()
        assertEquals(6, six.size)
        assertTrue(six.containsKey(BlankKind.EMPTY_SKELETON))
        assertTrue(six.containsKey(BlankKind.ZERO_WINGSPAN))
        assertTrue(six.containsKey(BlankKind.NEG_ANGLE))
        assertTrue(six.containsKey(BlankKind.ALL_NAN))
        assertTrue(six.containsKey(BlankKind.OVERSIZE))
        assertTrue(six.containsKey(BlankKind.UNDERSIZE))
    }

    @Test
    fun `兜底结果数值全部确定非 NaN`() {
        for (r in host.evaluateSix().values) {
            assertFalse(r.fallbackArea.isNaN())
            assertFalse(r.fallbackLineM.isNaN())
            assertTrue(host.hasDeterminedValues(r))
        }
    }

    @Test
    fun `空骨架面积提线均为零`() {
        val r = host.evaluate(BlankParams(0.0, 0, 0.0, present = false))
        assertEquals(0.0, r.fallbackLineM, 1e-12)
    }

    @Test
    fun `同入参重复评估结果一致即幂等`() {
        val p = BlankParams(1.8, 4, 35.0, present = true)
        assertEquals(host.evaluate(p), host.evaluate(p))
    }

    @Test
    fun `空批统计回零值`() {
        val s = stats.summarize(emptyList())
        assertEquals(0, s.total)
        assertTrue(s.allHandled)
    }

    @Test
    fun `统计按类别分组`() {
        val results = host.evaluateSix().values.toList()
        val s = stats.summarize(results)
        assertEquals(6, s.fallbackCount)
        assertEquals(0, s.normalCount)
        assertEquals(1, s.byKind[BlankKind.OVERSIZE])
    }

    @Test
    fun `六种兜底覆盖面判定`() {
        val results = host.evaluateSix().values.toList()
        assertTrue(stats.coversAllFallbacks(results))
    }

    @Test
    fun `批量混合入参全部被接住不抛异常`() {
        val list = listOf(
            BlankParams(2.0, 4, 45.0, present = true),
            BlankParams(0.0, 0, 0.0, present = false),
            BlankParams(Double.NaN, 2, Double.NaN, present = true),
            BlankParams(0.02, 2, 10.0, present = true)
        )
        val results = list.map { host.evaluate(it) }
        assertTrue(stats.allHandled(results))
        assertEquals(3, stats.fallbackCount(results))
        assertEquals(1, stats.normalCount(results))
    }

    @Test
    fun `极巨兜底提线按上限基准`() {
        val r = host.evaluate(BlankParams(80.0, 5, 60.0, present = true))
        assertEquals(BLANK_WINGSPAN_MAX * 1.35, r.fallbackLineM, 1e-12)
    }

    @Test
    fun `类别分流判断与结果一致`() {
        val p = BlankParams(0.0, 3, 45.0, present = true)
        assertEquals(host.classifyKind(p), host.evaluate(p).kind)
    }

    @Test
    fun `兜底面积提线合计可累加`() {
        val results = host.evaluateSix().values.toList()
        assertTrue(stats.totalFallbackArea(results) >= 0.0)
        assertTrue(stats.totalFallbackLine(results) >= 0.0)
    }

    @Test
    fun `兜底与正常占比按混合批折算`() {
        val list = listOf(
            BlankParams(2.0, 4, 45.0, present = true),
            BlankParams(0.0, 0, 0.0, present = false),
            BlankParams(Double.NaN, 2, Double.NaN, present = true)
        )
        val results = list.map { host.evaluate(it) }
        assertEquals(2.0 / 3.0, stats.fallbackRate(results), 1e-12)
        assertEquals(1.0 / 3.0, stats.normalRate(results), 1e-12)
    }

    @Test
    fun `按类别计数取某类条数`() {
        val results = host.evaluateSix().values.toList()
        assertEquals(1, stats.countOfKind(results, BlankKind.EMPTY_SKELETON))
    }

    @Test
    fun `安全面积估算非正回零`() {
        assertEquals(0.0, host.safeAreaOf(0.0), 1e-12)
        assertEquals(0.0, host.safeAreaOf(-1.0), 1e-12)
    }

    @Test
    fun `安全提线长度非正回零`() {
        assertEquals(0.0, host.safeLineOf(0.0), 1e-12)
        assertEquals(0.0, host.safeLineOf(Double.NaN), 1e-12)
    }

    @Test
    fun `兜底平均面积由兜底条目折算`() {
        val results = host.evaluateSix().values.toList()
        assertEquals(stats.totalFallbackArea(results) / stats.fallbackCount(results), stats.avgFallbackArea(results), 1e-12)
    }
}
