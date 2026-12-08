package io.legado.app.core.host.tallyblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 空态兜底 Host 验收：六种病态输入各成一测，另核非空、确定性与汇总完整性。
 * 为什么每种坏输入都单独断言恢复值：兜底口径必须确定，不能只断言“没崩”。
 */
class TallyblankHostTest {

    private val host = TallyblankHost()

    @Test
    fun `空尺寸回退默认且非空`() {
        val m = host.resolve(BlankKind.EMPTY_SIZE, 0.0, 0.0, 30.0, 8000.0)
        assertNotNull(m)
        assertEquals(BlankStatus.FALLBACK, m.status)
        assertEquals(DEFAULT_LENGTH, m.lengthM, 1e-9)
        assertEquals(DEFAULT_WIDTH, m.widthM, 1e-9)
    }

    @Test
    fun `零锥角压回默认角`() {
        val m = host.resolve(BlankKind.ZERO_ANGLE, 6.0, 4.0, 0.0, 8000.0)
        assertEquals(BlankStatus.CLAMPED, m.status)
        assertEquals(DEFAULT_ANGLE, m.angleDeg, 1e-9)
        assertTrue(m.pileHeightM > 0.0)
    }

    @Test
    fun `负容量回退默认容量`() {
        val m = host.resolve(BlankKind.NEGATIVE_CAPACITY, 6.0, 4.0, 30.0, -500.0)
        assertEquals(BlankStatus.CLAMPED, m.status)
        assertEquals(DEFAULT_CAPACITY, m.capacityKg, 1e-9)
        assertTrue(m.capacityKg >= 0.0)
    }

    @Test
    fun `全 NaN 整套回退默认`() {
        val m = host.resolve(
            BlankKind.ALL_NAN, Double.NaN, Double.NaN,
            Double.NaN, Double.NaN
        )
        assertNotNull(m)
        assertEquals(BlankStatus.FALLBACK, m.status)
        assertEquals(DEFAULT_LENGTH, m.lengthM, 1e-9)
        assertEquals(DEFAULT_CAPACITY, m.capacityKg, 1e-9)
    }

    @Test
    fun `极巨尺寸压回安全上限`() {
        val m = host.resolve(BlankKind.EXTREME_HUGE, 2.0e13, 3.0e13, 30.0, 4.0e13)
        assertEquals(BlankStatus.CLAMPED, m.status)
        assertTrue(m.lengthM <= HUGE_DIM)
        assertTrue(m.widthM <= HUGE_DIM)
        assertTrue(m.capacityKg <= HUGE_CAPACITY)
    }

    @Test
    fun `极微尺寸抬到最小可用尺度`() {
        val m = host.resolve(BlankKind.EXTREME_TINY, 1.0e-12, 2.0e-12, 30.0, 1.0e-12)
        assertEquals(BlankStatus.CLAMPED, m.status)
        assertTrue(m.lengthM >= TINY_DIM)
        assertTrue(m.widthM >= TINY_DIM)
    }

    @Test
    fun `六种分支全部返回非空对象`() {
        val cases = BlankKind.values().map { kind ->
            host.resolve(kind, 6.0, 4.0, 30.0, 8000.0)
        }
        assertTrue(cases.all { it != null })
    }

    @Test
    fun `同一病态两次兜底结果一致即确定`() {
        val first = host.resolve(BlankKind.EMPTY_SIZE, 0.0, 0.0, 30.0, 8000.0)
        val second = host.resolve(BlankKind.EMPTY_SIZE, 0.0, 0.0, 30.0, 8000.0)
        assertEquals(first.lengthM, second.lengthM, 1e-9)
        assertEquals(first.capacityKg, second.capacityKg, 1e-9)
    }

    @Test
    fun `默认底面面积等于默认长乘宽`() {
        val m = host.resolve(BlankKind.ALL_NAN, Double.NaN, Double.NaN, Double.NaN, Double.NaN)
        assertEquals(DEFAULT_LENGTH * DEFAULT_WIDTH, m.floorAreaM2, 1e-9)
    }

    @Test
    fun `零角分支状态为压回`() {
        val m = host.resolve(BlankKind.ZERO_ANGLE, 6.0, 4.0, -10.0, 8000.0)
        assertEquals(BlankStatus.CLAMPED, m.status)
    }

    @Test
    fun `全 NaN 分支状态为回退`() {
        val m = host.resolve(
            BlankKind.ALL_NAN, Double.NaN, Double.NaN,
            Double.NaN, Double.NaN
        )
        assertEquals(BlankStatus.FALLBACK, m.status)
    }

    @Test
    fun `六类样本汇总完整性通过`() {
        val measures = BlankKind.values().map { kind ->
            host.resolve(kind, 6.0, 4.0, 30.0, 8000.0)
        }
        val stats = TallyblankStats().summarize(measures)
        assertTrue(stats.integrityOk)
        assertEquals(6, stats.totalCount)
    }

    @Test
    fun `汇总按类别逐类计数`() {
        val measures = BlankKind.values().map { kind ->
            host.resolve(kind, 6.0, 4.0, 30.0, 8000.0)
        }
        val stats = TallyblankStats().summarize(measures)
        assertEquals(6, stats.countsByKind.size)
        assertTrue(stats.countsByKind.values.all { it == 1 })
    }

    @Test
    fun `极巨容量压回阈值以内`() {
        val m = host.resolve(BlankKind.EXTREME_HUGE, 6.0, 4.0, 30.0, 9.0e13)
        assertTrue(m.capacityKg < HUGE_THRESHOLD)
    }

    @Test
    fun `负容量结果不带负值`() {
        val m = host.resolve(BlankKind.NEGATIVE_CAPACITY, 6.0, 4.0, 30.0, -800.0)
        assertTrue(m.capacityKg > 0.0)
    }

    @Test
    fun `空样本汇总完整性记为通过`() {
        val stats = TallyblankStats().summarize(emptyList())
        assertEquals(0, stats.totalCount)
        assertTrue(stats.integrityOk)
    }

    @Test
    fun `批量兜底保持顺序且全部非空`() {
        val inputs = listOf(
            BlankInput(BlankKind.EMPTY_SIZE, 0.0, 0.0, 30.0, 8000.0),
            BlankInput(BlankKind.ZERO_ANGLE, 6.0, 4.0, 0.0, 8000.0),
            BlankInput(BlankKind.ALL_NAN, Double.NaN, Double.NaN, Double.NaN, Double.NaN)
        )
        val measures = host.repairBatch(inputs)
        assertEquals(3, measures.size)
        assertTrue(measures.all { it.capacityKg > 0.0 })
    }

    @Test
    fun `默认基准样例取整套常量`() {
        val d = host.defaults()
        assertEquals(DEFAULT_LENGTH, d.lengthM, 1e-9)
        assertEquals(DEFAULT_CAPACITY, d.capacityKg, 1e-9)
    }

    @Test
    fun `修复占比等于压回加回退除以总数`() {
        val measures = BlankKind.values().map { kind ->
            host.resolve(kind, 6.0, 4.0, 30.0, 8000.0)
        }
        val stats = TallyblankStats().summarize(measures)
        assertEquals(1.0, stats.repairRatio, 1e-9)
    }

    @Test
    fun `兜底结果单条复核通过`() {
        val m = host.defaults()
        assertTrue(host.validate(m))
    }

    // 手算：极巨判定 `value > HUGE_THRESHOLD(1e12)`，等值不命中压回；1e12 为正有限，原样保留。
    @Test
    fun `极巨阈值等值不压回`() {
        val m = host.resolve(BlankKind.EXTREME_HUGE, HUGE_THRESHOLD, 6.0, 30.0, HUGE_THRESHOLD)
        assertEquals(HUGE_THRESHOLD, m.lengthM, 1e-9)
        assertEquals(HUGE_THRESHOLD, m.capacityKg, 1e-9)
    }

    // 手算：极微判定 `value > 0 && value < TINY_THRESHOLD(1e-9)`，等值不命中抬升；1e-9 原样保留。
    @Test
    fun `极微阈值等值不抬升`() {
        val m = host.resolve(BlankKind.EXTREME_TINY, TINY_THRESHOLD, 4.0, 30.0, TINY_THRESHOLD)
        assertEquals(TINY_THRESHOLD, m.lengthM, 1e-9)
        assertEquals(TINY_THRESHOLD, m.capacityKg, 1e-9)
    }

    // 手算：角度合法区间为开区间 (0,90)，90.0 不小于 90，判无效压回默认角 30.0。
    @Test
    fun `角度九十度回退默认角`() {
        val m = host.resolve(BlankKind.ZERO_ANGLE, 6.0, 4.0, 90.0, 8000.0)
        assertEquals(DEFAULT_ANGLE, m.angleDeg, 1e-9)
    }
}
