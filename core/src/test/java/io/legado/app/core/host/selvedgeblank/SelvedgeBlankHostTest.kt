package io.legado.app.core.host.selvedgeblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * selvedgeblank 单测：六类兜底归属、安全值有限非负、钳制、幂等与批次统计。
 */
class SelvedgeBlankHostTest {

    private val host = SelvedgeBlankHost()
    private val stats = SelvedgeBlankStats()

    @Test
    fun `空锦幅归入空幅类别`() {
        val result = host.resolve(width = 0.0, density = 10.0, warps = 100L)
        assertEquals(BlankCode.EMPTY_CANVAS, result.code)
        assertTrue(result.recovered)
    }

    @Test
    fun `零纬密归入零纬密类别`() {
        val result = host.resolve(width = 30.0, density = 0.0, warps = 100L)
        assertEquals(BlankCode.ZERO_DENSITY, result.code)
    }

    @Test
    fun `负经线数归入负经线类别并钳零`() {
        val result = host.resolve(width = 30.0, density = 10.0, warps = -5L)
        assertEquals(BlankCode.NEGATIVE_WARPS, result.code)
        assertEquals(0L, result.safeWarps)
    }

    @Test
    fun `全 NaN 归入全脏类别`() {
        val result = host.resolve(width = Double.NaN, density = Double.NaN, warps = 0L)
        assertEquals(BlankCode.ALL_NAN, result.code)
        assertEquals(0.0, result.safeWidth, 1e-9)
        assertEquals(0.0, result.safeDensity, 1e-9)
    }

    @Test
    fun `超上限归入极巨类别`() {
        val result = host.resolve(width = 5000.0, density = 10.0, warps = 100L)
        assertEquals(BlankCode.OVERSIZE, result.code)
        assertEquals(BLANK_MAX_WIDTH, result.safeWidth, 1e-9)
    }

    @Test
    fun `低于下限归入极微类别`() {
        val result = host.resolve(width = 1e-12, density = 10.0, warps = 100L)
        assertEquals(BlankCode.UNDERFLOW, result.code)
        assertEquals(0.0, result.safeWidth, 1e-9)
    }

    @Test
    fun `正常入参通过且不记恢复`() {
        val result = host.resolve(width = 40.0, density = 16.0, warps = 800L)
        assertEquals(BlankCode.OK, result.code)
        assertFalse(result.recovered)
    }

    @Test
    fun `兜底结果对象恒存在不为空`() {
        val result = host.resolve(width = Double.NaN, density = Double.NaN, warps = -1L)
        assertTrue(result.safeValuesFinite())
    }

    @Test
    fun `安全值全部有限非负`() {
        val results = host.resolveBatch(
            listOf(
                BlankInput(0.0, 10.0, 100L),
                BlankInput(30.0, 0.0, 100L),
                BlankInput(30.0, 10.0, -5L),
                BlankInput(5000.0, 10.0, 100L),
                BlankInput(1e-12, 10.0, 100L)
            )
        )
        assertTrue(stats.allSafeValuesClean(results))
    }

    @Test
    fun `同一入参两次兜底结果一致幂等`() {
        val first = host.resolve(30.0, 10.0, -5L)
        val second = host.resolve(30.0, 10.0, -5L)
        assertEquals(first, second)
    }

    @Test
    fun `单字段 NaN 归入单脏字段类别`() {
        val result = host.resolve(width = Double.NaN, density = 10.0, warps = 100L)
        assertEquals(BlankCode.DIRTY_FIELD, result.code)
        assertEquals(0.0, result.safeWidth, 1e-9)
        assertEquals(10.0, result.safeDensity, 1e-9)
    }

    @Test
    fun `批次六类兜底计数正确`() {
        val results = host.resolveBatch(
            listOf(
                BlankInput(0.0, 10.0, 100L),
                BlankInput(30.0, 0.0, 100L),
                BlankInput(30.0, 10.0, -5L),
                BlankInput(Double.NaN, Double.NaN, 0L),
                BlankInput(5000.0, 10.0, 100L),
                BlankInput(1e-12, 10.0, 100L)
            )
        )
        val summary = stats.summarize(results)
        assertEquals(6, summary.count)
        assertEquals(1, stats.countOf(summary, BlankCode.EMPTY_CANVAS))
        assertEquals(1, stats.countOf(summary, BlankCode.ZERO_DENSITY))
        assertEquals(1, stats.countOf(summary, BlankCode.NEGATIVE_WARPS))
        assertEquals(1, stats.countOf(summary, BlankCode.ALL_NAN))
        assertEquals(1, stats.countOf(summary, BlankCode.OVERSIZE))
        assertEquals(1, stats.countOf(summary, BlankCode.UNDERFLOW))
    }

    @Test
    fun `批次恢复率等于兜底条目占比`() {
        val results = host.resolveBatch(
            listOf(
                BlankInput(40.0, 16.0, 800L),
                BlankInput(0.0, 10.0, 100L),
                BlankInput(30.0, 10.0, -5L)
            )
        )
        val summary = stats.summarize(results)
        assertEquals(2, summary.recoveredCount)
        assertEquals(2.0 / 3.0, summary.recoveryRate, 1e-9)
    }

    @Test
    fun `零经线数作为正常入参通过`() {
        val result = host.resolve(width = 30.0, density = 10.0, warps = 0L)
        assertEquals(BlankCode.OK, result.code)
        assertEquals(0L, result.safeWarps)
    }

    @Test
    fun `批次覆盖六类主兜底`() {
        val results = host.resolveBatch(
            listOf(
                BlankInput(0.0, 10.0, 100L),
                BlankInput(30.0, 0.0, 100L),
                BlankInput(30.0, 10.0, -5L),
                BlankInput(Double.NaN, Double.NaN, 0L),
                BlankInput(5000.0, 10.0, 100L),
                BlankInput(1e-12, 10.0, 100L)
            )
        )
        assertTrue(host.coversSixKinds(results))
        assertTrue(stats.allSixKindsHit(stats.summarize(results)))
    }

    @Test
    fun `空批次统计返回零值外壳`() {
        val empty = stats.summarize(emptyList())
        assertEquals(0, empty.count)
        assertEquals(0.0, empty.recoveryRate, 1e-9)
    }

    // 主路径：批次干净条目计数与占比按 OK 条目折算。
    @Test
    fun `clean count and ratio over mixed batch`() {
        val results = host.resolveBatch(
            listOf(
                BlankInput(40.0, 16.0, 800L),
                BlankInput(0.0, 10.0, 100L),
                BlankInput(30.0, 0.0, 100L)
            )
        )
        assertEquals(1, host.cleanCount(results))
        assertEquals(1.0 / 3.0, host.cleanRatio(results), 1e-9)
    }

    // 边界：精度下限 1e-9 等于阈值不算极微，按正常入参通过。
    @Test
    fun `precision floor equal epsilon passes as ok`() {
        val result = host.resolve(width = BLANK_MIN_EPS, density = 10.0, warps = 100L)
        assertEquals(BlankCode.OK, result.code)
        assertEquals(BLANK_MIN_EPS, result.safeWidth, 1e-9)
    }
}
