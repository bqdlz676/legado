package io.legado.app.core.host.staveleakblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 六种兜底 Host/Stats 验收：覆盖各类坏输入、修复夹值、确定性与汇总。 */
class StaveLeakBlankHostTest {

    private val host = StaveLeakBlankHost()
    private val stats = StaveLeakBlankStats()

    @Test
    fun `正常输入归类为正常且不标救回`() {
        val result = host.resolve(BlankInput(30.0, 26.0, 40.0, 2.0))
        assertEquals(BlankKind.NONE, result.kind)
        assertFalse(result.recovered)
    }

    @Test
    fun `全零输入识别为空桶身`() {
        val result = host.resolve(BlankInput(0.0, 0.0, 0.0, 2.0))
        assertEquals(BlankKind.EMPTY_BODY, result.kind)
        assertTrue(result.recovered)
    }

    @Test
    fun `板厚为零识别为零板厚`() {
        val result = host.resolve(BlankInput(30.0, 26.0, 40.0, 0.0))
        assertEquals(BlankKind.ZERO_THICKNESS, result.kind)
    }

    @Test
    fun `桶高为负识别为负桶高`() {
        val result = host.resolve(BlankInput(30.0, 26.0, -5.0, 2.0))
        assertEquals(BlankKind.NEGATIVE_HEIGHT, result.kind)
    }

    @Test
    fun `四个数值全 NaN 识别为全 NaN`() {
        val result = host.resolve(
            BlankInput(Double.NaN, Double.NaN, Double.NaN, Double.NaN)
        )
        assertEquals(BlankKind.ALL_NAN, result.kind)
    }

    @Test
    fun `超大口径识别为极巨`() {
        val result = host.resolve(BlankInput(400.0, 26.0, 40.0, 2.0))
        assertEquals(BlankKind.OVER_SIZE, result.kind)
    }

    @Test
    fun `极小口径识别为极微`() {
        val result = host.resolve(BlankInput(0.2, 0.2, 40.0, 2.0))
        assertEquals(BlankKind.UNDER_SIZE, result.kind)
    }

    @Test
    fun `兜底修复值全部有限不出现 NaN`() {
        val result = host.resolve(BlankInput(Double.NaN, Double.NaN, -1.0, 0.0))
        assertTrue(result.recoveredTop.isFinite())
        assertTrue(result.recoveredBottom.isFinite())
        assertTrue(result.recoveredHeight.isFinite())
        assertTrue(result.recoveredThickness.isFinite())
    }

    @Test
    fun `极巨值修复后夹到上限`() {
        val result = host.resolve(BlankInput(400.0, 26.0, 40.0, 2.0))
        assertEquals(BlankLimits.MAX_SIZE, result.recoveredTop, 1e-9)
    }

    @Test
    fun `极微值修复后抬到下限`() {
        val result = host.resolve(BlankInput(0.2, 0.2, 40.0, 2.0))
        assertEquals(BlankLimits.MIN_SIZE, result.recoveredTop, 1e-9)
    }

    @Test
    fun `NaN 尺寸回退默认口径与桶高`() {
        val result = host.resolve(
            BlankInput(Double.NaN, Double.NaN, Double.NaN, Double.NaN)
        )
        assertEquals(BlankLimits.DEFAULT_DIAMETER, result.recoveredTop, 1e-9)
        assertEquals(BlankLimits.DEFAULT_HEIGHT, result.recoveredHeight, 1e-9)
    }

    @Test
    fun `零板厚修复到最小板厚`() {
        val result = host.resolve(BlankInput(30.0, 26.0, 40.0, 0.0))
        assertEquals(BlankLimits.MIN_THICKNESS, result.recoveredThickness, 1e-9)
    }

    @Test
    fun `负高度修复后为正`() {
        val result = host.resolve(BlankInput(30.0, 26.0, -5.0, 2.0))
        assertTrue(result.recoveredHeight > 0.0)
    }

    @Test
    fun `同一坏输入两次修复幂等相等`() {
        val input = BlankInput(400.0, 0.2, -5.0, 0.0)
        assertEquals(host.resolve(input), host.resolve(input))
    }

    @Test
    fun `批量统计区分救回与正常数量`() {
        val results = listOf(
            host.resolve(BlankInput(30.0, 26.0, 40.0, 2.0)),
            host.resolve(BlankInput(400.0, 26.0, 40.0, 2.0)),
            host.resolve(BlankInput(0.2, 0.2, 40.0, 2.0)),
        )
        val summary = stats.summarize(results)
        assertEquals(3, summary.normalCount + summary.recoveredCount)
        assertEquals(2, summary.recoveredCount)
        assertEquals(1, summary.normalCount)
        assertTrue(summary.recoveryRate > 0.0)
    }

    @Test
    fun `批量结果全部具备确定修复值`() {
        val results = listOf(
            host.resolve(BlankInput(0.0, 0.0, 0.0, 0.0)),
            host.resolve(BlankInput(Double.NaN, Double.NaN, Double.NaN, Double.NaN)),
            host.resolve(BlankInput(400.0, 0.2, -1.0, 0.0)),
        )
        assertTrue(stats.allDeterministic(results))
    }

    @Test
    fun `空表统计回退零值不抛异常`() {
        val summary = stats.summarize(emptyList())
        assertEquals(0, summary.recoveredCount)
        assertEquals(0.0, summary.recoveryRate, 1e-9)
        assertTrue(stats.allDeterministic(emptyList()))
    }

    // 主路径：尺寸压在下限 1.0、板厚压在 0.5 等号合法，归类正常不救回。
    @Test
    fun `lower bound equal values classify normal`() {
        val result = host.resolve(BlankInput(1.0, 1.0, 1.0, 0.5))
        assertEquals(BlankKind.NONE, result.kind)
        assertFalse(result.recovered)
        assertEquals(1.0, result.recoveredTop, 1e-9)
        assertEquals(0.5, result.recoveredThickness, 1e-9)
    }

    // 边界：尺寸压在上限 300.0 等号合法，归类正常不救回。
    @Test
    fun `upper bound equal values classify normal`() {
        val result = host.resolve(BlankInput(300.0, 300.0, 300.0, 300.0))
        assertEquals(BlankKind.NONE, result.kind)
        assertFalse(result.recovered)
        assertEquals(300.0, result.recoveredTop, 1e-9)
    }
}
