package io.legado.app.core.host.courtyardblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 六种兜底单测：空围墙、零墙厚、负楼数、全 NaN、极巨、极微逐案覆盖，
 * 另查空态安全、区间收敛、幂等与汇总计数。
 */
class CourtyardBlankHostTest {

    private val host = CourtyardBlankHost()
    private val stats = CourtyardBlankStats()

    @Test
    fun `空围墙案例墙长为零被回退`() {
        val out = host.sanitize(BlankInput(0.0, 0.3, 4.0))
        assertEquals(BlankCase.EMPTY_WALL, out.case)
        assertTrue(out.clamped)
    }

    @Test
    fun `零墙厚案例抬到最小墙厚`() {
        val out = host.sanitize(BlankInput(10.0, 0.0, 4.0))
        assertEquals(BlankCase.ZERO_THICKNESS, out.case)
        assertEquals(BlankSpec.THICK_MIN, out.thickness, 1e-9)
    }

    @Test
    fun `负楼数案例钳到零`() {
        val out = host.sanitize(BlankInput(10.0, 0.3, -3.0))
        assertEquals(BlankCase.NEGATIVE_TOWERS, out.case)
        assertEquals(0, out.towers)
    }

    @Test
    fun `参数全 NaN 回退默认值`() {
        val out = host.sanitize(BlankInput(Double.NaN, Double.NaN, Double.NaN))
        assertEquals(BlankCase.ALL_NAN, out.case)
        assertEquals(BlankSpec.DEFAULT_LENGTH, out.length, 1e-9)
        assertEquals(BlankSpec.DEFAULT_THICKNESS, out.thickness, 1e-9)
        assertEquals(BlankSpec.DEFAULT_TOWERS, out.towers)
    }

    @Test
    fun `极巨墙长截断到上限`() {
        val out = host.sanitize(BlankInput(9999.0, 0.3, 4.0))
        assertEquals(BlankCase.EXTREME_HUGE, out.case)
        assertEquals(BlankSpec.LENGTH_MAX, out.length, 1e-9)
    }

    @Test
    fun `极微墙长抬到下限`() {
        val out = host.sanitize(BlankInput(0.1, 0.3, 4.0))
        assertEquals(BlankCase.EXTREME_TINY, out.case)
        assertEquals(BlankSpec.LENGTH_MIN, out.length, 1e-9)
    }

    @Test
    fun `合法输入落正常态不标记钳制`() {
        val out = host.sanitize(BlankInput(10.0, 0.3, 4.0))
        assertEquals(BlankCase.NORMAL, out.case)
        assertTrue(!out.clamped)
    }

    @Test
    fun `六类脏输入都返回确定对象非空`() {
        val inputs = listOf(
            BlankInput(0.0, 0.3, 4.0),
            BlankInput(10.0, 0.0, 4.0),
            BlankInput(10.0, 0.3, -1.0),
            BlankInput(Double.NaN, Double.NaN, Double.NaN),
            BlankInput(9999.0, 0.3, 4.0),
            BlankInput(0.1, 0.3, 4.0),
        )
        val results = host.sanitizeAll(inputs)
        assertEquals(6, results.size)
        assertTrue(results.all { it != null })
    }

    @Test
    fun `极端脏值处理不抛异常`() {
        val out = host.sanitize(BlankInput(Double.POSITIVE_INFINITY, -2.0, Double.NaN))
        assertTrue(out.case != BlankCase.NORMAL)
    }

    @Test
    fun `归一化结果全部落在允许区间`() {
        val inputs = listOf(
            BlankInput(0.0, 0.0, -5.0),
            BlankInput(9999.0, 99.0, 20.0),
            BlankInput(0.01, 0.001, 0.2),
        )
        val results = host.sanitizeAll(inputs)
        assertTrue(stats.allInRange(results))
    }

    @Test
    fun `同输入两次兜底结果一致幂等`() {
        val first = host.sanitize(BlankInput(0.1, 0.0, -3.0))
        val second = host.sanitize(BlankInput(0.1, 0.0, -3.0))
        assertEquals(first.case, second.case)
        assertEquals(first.length, second.length, 1e-9)
        assertEquals(first.towers, second.towers)
    }

    @Test
    fun `部分字段 NaN 也按全量兜底处理`() {
        val out = host.sanitize(BlankInput(10.0, Double.NaN, 4.0))
        assertEquals(BlankCase.ALL_NAN, out.case)
        assertEquals(BlankSpec.DEFAULT_THICKNESS, out.thickness, 1e-9)
    }

    @Test
    fun `极巨楼数截断到楼数上限`() {
        val out = host.sanitize(BlankInput(10.0, 0.3, 20.0))
        assertEquals(BlankCase.EXTREME_HUGE, out.case)
        assertEquals(BlankSpec.TOWER_MAX, out.towers)
    }

    @Test
    fun `每条兜底原因文案非空`() {
        val out = host.sanitize(BlankInput(0.0, 0.3, 4.0))
        assertTrue(out.reason.isNotBlank())
    }

    @Test
    fun `汇总兜底计数等于非正常样本数`() {
        val results = host.sanitizeAll(
            listOf(
                BlankInput(10.0, 0.3, 4.0),
                BlankInput(0.0, 0.3, 4.0),
                BlankInput(10.0, 0.0, 4.0),
            )
        )
        val derived = stats.derive(results)
        assertEquals(2, derived.fallbackCount)
        assertEquals(1, derived.normalCount)
    }

    @Test
    fun `兜底样本全部带钳制标记`() {
        val results = host.sanitizeAll(
            listOf(
                BlankInput(0.0, 0.3, 4.0),
                BlankInput(10.0, 0.0, 4.0),
                BlankInput(10.0, 0.3, -1.0),
            )
        )
        assertTrue(stats.allFallbackClamped(results))
    }
}
