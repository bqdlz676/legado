package io.legado.app.core.host.canopytopblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 六种兜底测试：逐类缺陷 / 确定对象非空 / 兜底区间 / 优先级 / 幂等 / 空态 / 不抛异常。
 */
class CanopytopblankHostTest {

    private val host = CanopytopblankHost()

    @Test
    fun `空伞骨归入空骨兜底`() {
        val result = host.resolve(BlankInput(0, 0.30, 0.60))
        assertEquals(BlankDefect.EMPTY_RIBS, result.defect)
        assertEquals(BlankErrorCode.EMPTY_RIBS, result.code)
    }

    @Test
    fun `零半径归入零半径兜底`() {
        val result = host.resolve(BlankInput(8, 0.0, 0.60))
        assertEquals(BlankDefect.ZERO_RADIUS, result.defect)
        assertEquals(BlankErrorCode.ZERO_RADIUS, result.code)
    }

    @Test
    fun `负伞杆长归入负杆兜底`() {
        val result = host.resolve(BlankInput(8, 0.30, -0.20))
        assertEquals(BlankDefect.NEGATIVE_ROD, result.defect)
        assertEquals(BlankErrorCode.NEGATIVE_ROD, result.code)
    }

    @Test
    fun `参数全 NaN 归入全 NaN 兜底`() {
        val result = host.resolve(BlankInput(8, Double.NaN, Double.NaN))
        assertEquals(BlankDefect.ALL_NAN, result.defect)
        assertEquals(BlankErrorCode.ALL_NAN, result.code)
    }

    @Test
    fun `半径超上限归入极巨兜底`() {
        val result = host.resolve(BlankInput(8, 0.90, 0.60))
        assertEquals(BlankDefect.OVERSIZED, result.defect)
        assertEquals(BlankErrorCode.OVERSIZED, result.code)
    }

    @Test
    fun `半径低于下限归入极微兜底`() {
        val result = host.resolve(BlankInput(8, 0.05, 0.60))
        assertEquals(BlankDefect.UNDERSIZED, result.defect)
        assertEquals(BlankErrorCode.UNDERSIZED, result.code)
    }

    @Test
    fun `兜底对象确定非 null`() {
        val result = host.resolve(BlankInput(0, Double.NaN, -1.0))
        assertNotNull(result)
        assertNotNull(result.fallback)
    }

    @Test
    fun `兜底数值落在工艺常规范畴内`() {
        val fallback = host.defaultFallback()
        assertTrue(fallback.ribs in BlankSpec.RIBS_MIN..BlankSpec.RIBS_MAX)
        assertTrue(fallback.radius >= BlankSpec.RADIUS_MIN)
        assertTrue(fallback.radius <= BlankSpec.RADIUS_MAX)
        assertTrue(fallback.rodLength >= BlankSpec.ROD_MIN)
        assertTrue(fallback.rodLength <= BlankSpec.ROD_MAX)
    }

    @Test
    fun `正常输入判定无缺陷`() {
        val result = host.resolve(BlankInput(10, 0.35, 0.70))
        assertEquals(BlankDefect.NONE, result.defect)
        assertTrue(result.ok)
        assertEquals(BlankErrorCode.OK, result.code)
    }

    @Test
    fun `幂等：同一输入两次兜底结果相等`() {
        val input = BlankInput(3, 0.05, 0.20)
        assertEquals(host.resolve(input), host.resolve(input))
    }

    @Test
    fun `六类极端输入均不抛异常`() {
        val cases = listOf(
            BlankInput(0, 0.30, 0.60),
            BlankInput(8, 0.0, 0.60),
            BlankInput(8, 0.30, -0.20),
            BlankInput(8, Double.NaN, Double.NaN),
            BlankInput(40, 0.90, 1.80),
            BlankInput(2, 0.05, 0.20),
        )
        var thrown = false
        for (case in cases) {
            try {
                host.resolve(case)
            } catch (t: Throwable) {
                thrown = true
            }
        }
        assertFalse(thrown)
    }

    @Test
    fun `NaN 优先级最高：空骨叠加 NaN 仍归全 NaN`() {
        val result = host.resolve(BlankInput(0, Double.NaN, 0.60))
        assertEquals(BlankDefect.ALL_NAN, result.defect)
    }

    @Test
    fun `负半径归入极微而非零半径`() {
        val result = host.resolve(BlankInput(8, -0.05, 0.60))
        assertEquals(BlankDefect.UNDERSIZED, result.defect)
    }

    @Test
    fun `兜底用纸数至少一张`() {
        val fallback = host.defaultFallback()
        assertTrue(fallback.paperCount >= 1)
        assertTrue(fallback.area > 0.0)
    }

    @Test
    fun `空态统计七类全零`() {
        val stats = BlankStats.Empty
        assertEquals(0, stats.samples)
        assertEquals(0, stats.fallbackCount)
        assertEquals(7, stats.defectCounts.size)
        assertEquals(0, stats.countOf(BlankDefect.OVERSIZED))
    }

    @Test
    fun `累计统计区分成功与兜底次数`() {
        val bad = host.resolve(BlankInput(0, 0.30, 0.60))
        val good = host.resolve(BlankInput(10, 0.35, 0.70))
        var stats = host.record(BlankStats.Empty, host.toSample(bad))
        stats = host.record(stats, host.toSample(good))
        assertEquals(2, stats.samples)
        assertEquals(1, stats.okCount)
        assertEquals(1, stats.fallbackCount)
        assertEquals(1, stats.countOf(BlankDefect.EMPTY_RIBS))
    }
}
