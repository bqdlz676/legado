package io.legado.app.core.host.bronzeblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * bronzeblank 空态测试：覆盖空采样、单值、零腹深、全 NaN、极大、极小六种形态，
 * 外加幂等、路由分流与字段确定性断言。
 */
class BronzeblankHostTest {

    private val host = BronzeblankHost()

    @Test
    fun 空采样返回非空确定对象() {
        val sample = host.emptySample()
        assertTrue(sample.rimDiameter > 0.0)
        assertTrue(sample.bellyDepth > 0.0)
        assertTrue(sample.legHeight > 0.0)
        assertEquals(BlankKind.EMPTY_SAMPLE, sample.kind)
    }

    @Test
    fun 单值重复三维取值相等() {
        val sample = host.singleValue(80.0)
        assertEquals(80.0, sample.rimDiameter, 1e-9)
        assertEquals(80.0, sample.bellyDepth, 1e-9)
        assertEquals(80.0, sample.legHeight, 1e-9)
        assertEquals(BlankKind.SINGLE_VALUE, sample.kind)
    }

    @Test
    fun 零腹深分支腹深记零() {
        val sample = host.zeroBelly(60.0, 20.0)
        assertEquals(0.0, sample.bellyDepth, 1e-9)
        assertEquals(BlankKind.ZERO_BELLY, sample.kind)
    }

    @Test
    fun 全缺测归一到默认口径() {
        val sample = host.allNaN()
        assertEquals(BLANK_DEFAULT_RIM, sample.rimDiameter, 1e-9)
        assertEquals(BLANK_DEFAULT_BELLY, sample.bellyDepth, 1e-9)
        assertEquals(BLANK_DEFAULT_LEG, sample.legHeight, 1e-9)
        assertEquals(BlankKind.ALL_NAN, sample.kind)
    }

    @Test
    fun 极大输入钳制不超上限() {
        val sample = host.hugeClamped(9000.0, 8000.0, 7000.0)
        assertTrue(sample.rimDiameter <= BLANK_MAX_MM)
        assertTrue(sample.bellyDepth <= BLANK_MAX_MM)
        assertTrue(sample.legHeight <= BLANK_MAX_MM)
        assertEquals(BlankKind.HUGE_CLAMPED, sample.kind)
    }

    @Test
    fun 极小输入钳制不低于下限() {
        val sample = host.tinyClamped(0.2, 0.3, 0.1)
        assertTrue(sample.rimDiameter >= BLANK_MIN_MM)
        assertTrue(sample.bellyDepth >= BLANK_MIN_MM)
        assertTrue(sample.legHeight >= BLANK_MIN_MM)
        assertEquals(BlankKind.TINY_CLAMPED, sample.kind)
    }

    @Test
    fun 空采样两次调用幂等相等() {
        val first = host.emptySample()
        val second = host.emptySample()
        assertEquals(first.rimDiameter, second.rimDiameter, 1e-9)
        assertEquals(first.kind, second.kind)
    }

    @Test
    fun `单值传入 NaN 回默认口径`() {
        val sample = host.singleValue(Double.NaN)
        assertEquals(BLANK_DEFAULT_RIM, sample.rimDiameter, 1e-9)
        assertTrue(sample.normalized)
    }

    @Test
    fun 极大钳制两次结果一致() {
        val first = host.hugeClamped(9000.0, 100.0, 50.0)
        val second = host.hugeClamped(9000.0, 100.0, 50.0)
        assertEquals(first.rimDiameter, second.rimDiameter, 1e-9)
    }

    @Test
    fun 极小钳制两次结果一致() {
        val first = host.tinyClamped(0.2, 10.0, 5.0)
        val second = host.tinyClamped(0.2, 10.0, 5.0)
        assertEquals(first.legHeight, second.legHeight, 1e-9)
    }

    @Test
    fun 零腹深负足高回默认不崩() {
        val sample = host.zeroBelly(60.0, -4.0)
        assertTrue(sample.legHeight > 0.0)
        assertTrue(sample.normalized)
    }

    @Test
    fun 完整采样路由为正常态() {
        val sample = host.resolve(60.0, 40.0, 20.0)
        assertEquals(BlankKind.NORMAL, sample.kind)
        assertFalse(sample.normalized)
    }

    @Test
    fun 全零输入路由空采样() {
        val sample = host.resolve(0.0, 0.0, 0.0)
        assertEquals(BlankKind.EMPTY_SAMPLE, sample.kind)
    }

    @Test
    fun `全 NaN 输入路由全缺测分支`() {
        val sample = host.resolve(Double.NaN, Double.NaN, Double.NaN)
        assertEquals(BlankKind.ALL_NAN, sample.kind)
    }

    @Test
    fun 各空态类型标签均非空() {
        val samples = listOf(
            host.emptySample(),
            host.singleValue(70.0),
            host.zeroBelly(60.0, 20.0),
            host.allNaN(),
            host.hugeClamped(9000.0, 100.0, 50.0),
            host.tinyClamped(0.2, 10.0, 5.0)
        )
        assertTrue(samples.all { it.kind.label.isNotEmpty() })
    }

    @Test
    fun `兜底对象字段均无 NaN`() {
        val samples = listOf(
            host.resolve(Double.NaN, 0.0, -3.0),
            host.resolve(9000.0, 0.2, 10.0),
            host.singleValue(Double.NaN)
        )
        assertTrue(samples.all { !it.rimDiameter.isNaN() })
        assertTrue(samples.all { !it.bellyDepth.isNaN() })
        assertTrue(samples.all { !it.legHeight.isNaN() })
    }

    @Test
    fun `汇总两次 tally 结果幂等一致`() {
        val samples = listOf(
            host.resolve(60.0, 40.0, 20.0),
            host.resolve(0.0, 0.0, 0.0),
            host.hugeClamped(9000.0, 100.0, 50.0)
        )
        val first = BronzeblankStats().tally(samples)
        val second = BronzeblankStats().tally(samples)
        assertEquals(first.total, second.total)
        assertEquals(first.fallbackCount, second.fallbackCount)
        assertEquals(first.byKind, second.byKind)
    }

    @Test
    fun 汇总区分兜底条目与正常条目() {
        val samples = listOf(
            host.resolve(60.0, 40.0, 20.0),
            host.emptySample()
        )
        val stats = BronzeblankStats().tally(samples)
        assertEquals(1, stats.normalCount)
        assertEquals(1, stats.fallbackCount)
        assertTrue(stats.deterministic)
    }
}
