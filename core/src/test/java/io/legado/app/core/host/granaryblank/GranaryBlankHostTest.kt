package io.legado.app.core.host.granaryblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.assertNotNull
import org.junit.Test

/**
 * 仓廪空态兜底测试：六种失实输入各归其类，修复取值落回量程，
 * 结果恒为非空确定对象，并校验幂等与空态汇总。
 */
class GranaryBlankHostTest {

    private val host = GranaryBlankHost()
    private val stats = GranaryBlankStats()

    @Test
    fun `空尺寸归入空尺寸类别`() {
        val result = host.resolve(GranaryBlankInput(0.0, 0.0, 25.0))
        assertEquals(GranaryBlankKind.EMPTY_SIZE, result.kind)
    }

    @Test
    fun `零刃角归入零刃角类别`() {
        val result = host.resolve(GranaryBlankInput(800.0, 60.0, 0.0))
        assertEquals(GranaryBlankKind.ZERO_ANGLE, result.kind)
    }

    @Test
    fun `负尺寸归入负尺寸类别`() {
        val result = host.resolve(GranaryBlankInput(-5.0, 60.0, 25.0))
        assertEquals(GranaryBlankKind.NEGATIVE_SIZE, result.kind)
    }

    @Test
    fun `全 NaN 归入全脱失类别`() {
        val result = host.resolve(
            GranaryBlankInput(Double.NaN, Double.NaN, Double.NaN)
        )
        assertEquals(GranaryBlankKind.ALL_NAN, result.kind)
    }

    @Test
    fun `单侧非有限仍归入全脱失类别并回填默认器形`() {
        val loneNaNLength = host.resolve(GranaryBlankInput(Double.NaN, 60.0, 25.0))
        assertEquals(GranaryBlankKind.ALL_NAN, loneNaNLength.kind)
        assertTrue(loneNaNLength.repaired)
        assertTrue(loneNaNLength.safeDepthMm.isFinite())

        val loneNaNAngle = host.resolve(GranaryBlankInput(800.0, 60.0, Double.NaN))
        assertEquals(GranaryBlankKind.ALL_NAN, loneNaNAngle.kind)
        assertTrue(loneNaNAngle.repaired)

        val loneNegInfWidth = host.resolve(GranaryBlankInput(800.0, Double.NEGATIVE_INFINITY, 25.0))
        assertEquals(GranaryBlankKind.ALL_NAN, loneNegInfWidth.kind)
        assertTrue(loneNegInfWidth.repaired)
    }

    @Test
    fun `极巨输入归入极巨类别`() {
        val result = host.resolve(GranaryBlankInput(1.0e15, 60.0, 25.0))
        assertEquals(GranaryBlankKind.HUGE, result.kind)
    }

    @Test
    fun `极微输入归入极微类别`() {
        val result = host.resolve(GranaryBlankInput(1.0e-12, 60.0, 25.0))
        assertEquals(GranaryBlankKind.TINY, result.kind)
    }

    @Test
    fun `任何输入结果均非空`() {
        val inputs = listOf(
            GranaryBlankInput(0.0, 0.0, 0.0),
            GranaryBlankInput(-1.0, -2.0, -3.0),
            GranaryBlankInput(Double.NaN, Double.NaN, Double.NaN),
            GranaryBlankInput(1.0e15, 1.0e15, 1.0e15),
            GranaryBlankInput(1.0e-12, 1.0e-12, 1.0e-12)
        )
        inputs.forEach { assertNotNull(host.resolve(it)) }
    }

    @Test
    fun `同一输入两次兜底结果一致（幂等）`() {
        val input = GranaryBlankInput(1.0e15, 60.0, 25.0)
        assertEquals(host.resolve(input), host.resolve(input))
    }

    @Test
    fun `全 NaN 回填默认器形`() {
        val result = host.resolve(
            GranaryBlankInput(Double.NaN, Double.NaN, Double.NaN)
        )
        assertEquals(GranaryBlankRange.DEFAULT_LENGTH, result.repairedLengthMm, 1.0e-9)
        assertEquals(GranaryBlankRange.DEFAULT_WIDTH, result.repairedWidthMm, 1.0e-9)
        assertTrue(result.repaired)
    }

    @Test
    fun `极巨值夹回量程上限`() {
        val result = host.resolve(GranaryBlankInput(1.0e15, 1.0e15, 1.0e15))
        assertTrue(result.repairedLengthMm <= GranaryBlankRange.MAX_MM)
        assertTrue(result.repairedWidthMm <= GranaryBlankRange.MAX_MM)
        assertTrue(result.repairedAngleDeg <= GranaryBlankRange.MAX_ANGLE_DEG)
    }

    @Test
    fun `极微值抬到量程下限`() {
        val result = host.resolve(GranaryBlankInput(1.0e-12, 1.0e-12, 1.0e-12))
        assertTrue(result.repairedLengthMm >= GranaryBlankRange.MIN_MM)
        assertTrue(result.repairedWidthMm >= GranaryBlankRange.MIN_MM)
        assertTrue(result.repairedAngleDeg >= GranaryBlankRange.MIN_ANGLE_DEG)
    }

    @Test
    fun `空清单汇总返回零值确定对象`() {
        val summary = stats.summarize(emptyList())
        assertEquals(0, summary.total)
        assertEquals(0, summary.normal)
        assertTrue(summary.byKind.isNotEmpty())
    }

    @Test
    fun `负尺寸落零值占位且标记未修复`() {
        val result = host.resolve(GranaryBlankInput(-5.0, 60.0, 25.0))
        assertEquals(0.0, result.safeDepthMm, 1.0e-9)
        assertEquals(0.0, result.safeResistance, 1.0e-9)
        assertEquals(0.0, result.safeWear, 1.0e-9)
        assertTrue(!result.repaired)
    }

    @Test
    fun `正常输入归正常类别且不标记修复`() {
        val result = host.resolve(GranaryBlankInput(800.0, 60.0, 30.0))
        assertEquals(GranaryBlankKind.NORMAL, result.kind)
        assertTrue(!result.repaired)
    }

    @Test
    fun `批量兜底条数与入参一致`() {
        val inputs = listOf(
            GranaryBlankInput(800.0, 60.0, 30.0),
            GranaryBlankInput(0.0, 0.0, 25.0),
            GranaryBlankInput(-1.0, 60.0, 25.0)
        )
        assertEquals(3, host.resolveAll(inputs).size)
    }

    // 优先级 · 负尺寸先于空尺寸分流。
    @Test
    fun `negative size outranks empty size`() {
        val kind = host.classify(GranaryBlankInput(-1.0, 0.0, 25.0))
        assertEquals(GranaryBlankKind.NEGATIVE_SIZE, kind)
    }

    // 对账 · 正常、可修复、未修复占位三类计数回查。
    @Test
    fun `summary counts normal repaired unrepaired`() {
        val results = host.resolveAll(listOf(
            GranaryBlankInput(800.0, 60.0, 30.0),
            GranaryBlankInput(0.0, 0.0, 25.0),
            GranaryBlankInput(-1.0, 60.0, 25.0)
        ))
        val s = stats.summarize(results)
        assertEquals(3, s.total)
        assertEquals(1, s.normal)
        assertEquals(1, s.repaired)
        assertEquals(1, s.unrepaired)
    }
}
