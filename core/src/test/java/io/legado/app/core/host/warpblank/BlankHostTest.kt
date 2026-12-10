package io.legado.app.core.host.warpblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 空态兜底 Host 自测：覆盖空尺寸、零角、负尺寸、全 NaN、极巨、极微六类输入。
 */
class BlankHostTest {

    private val host = BlankHost()

    @Test
    fun `正常参数记为正常状态`() {
        val stats = host.normalize(BlankModel(100.0, 40.0, 30.0))
        assertEquals(BlankModel.BlankStatus.NORMAL, stats.status)
        assertFalse(stats.wasClamped)
    }

    @Test
    fun `null 字段记为空尺寸并补默认值`() {
        val stats = host.normalize(BlankModel(null, null, null))
        assertEquals(BlankModel.BlankStatus.EMPTY_DIMENSION, stats.status)
        assertEquals(BlankModel.DEFAULT_LENGTH, stats.lengthMm, 1.0E-9)
        assertEquals(BlankModel.DEFAULT_WIDTH, stats.widthMm, 1.0E-9)
        assertEquals(BlankModel.DEFAULT_ANGLE, stats.angleDeg, 1.0E-9)
    }

    @Test
    fun `零安装角记为零角状态`() {
        val stats = host.normalize(BlankModel(100.0, 40.0, 0.0))
        assertEquals(BlankModel.BlankStatus.ZERO_ANGLE, stats.status)
    }

    @Test
    fun `负尺寸钳制到零并标记负尺寸`() {
        val stats = host.normalize(BlankModel(-5.0, 40.0, 30.0))
        assertEquals(BlankModel.BlankStatus.NEGATIVE_SIZE, stats.status)
        assertEquals(0.0, stats.lengthMm, 1.0E-9)
        assertTrue(stats.wasClamped)
    }

    @Test
    fun `全 NaN 整体回默认值`() {
        val stats = host.normalize(BlankModel(Double.NaN, Double.NaN, Double.NaN))
        assertEquals(BlankModel.BlankStatus.ALL_NAN, stats.status)
        assertEquals(BlankModel.DEFAULT_LENGTH, stats.lengthMm, 1.0E-9)
        assertTrue(stats.isDeterminate())
    }

    @Test
    fun `极巨尺寸截断到安全上限`() {
        val stats = host.normalize(BlankModel(2.0E12, 40.0, 30.0))
        assertEquals(BlankModel.BlankStatus.HUGE, stats.status)
        assertEquals(BlankModel.CAP_DIM, stats.lengthMm, 1.0E-9)
        assertTrue(stats.wasClamped)
    }

    @Test
    fun `极微尺寸抬升到安全下限`() {
        val stats = host.normalize(BlankModel(1.0E-12, 40.0, 30.0))
        assertEquals(BlankModel.BlankStatus.TINY, stats.status)
        assertEquals(BlankModel.FLOOR_DIM, stats.lengthMm, 1.0E-9)
        assertTrue(stats.wasClamped)
    }

    @Test
    fun `兜底结果全部为有限非 NaN 确定值`() {
        val stats = host.normalize(BlankModel(Double.NaN, null, Double.POSITIVE_INFINITY))
        assertTrue(stats.isDeterminate())
        assertTrue(stats.dimensionsNonNegative())
    }

    @Test
    fun `同一入参两次归一化一致幂等`() {
        val first = host.normalize(BlankModel(100.0, 40.0, 30.0))
        val second = host.normalize(BlankModel(100.0, 40.0, 30.0))
        assertEquals(first.lengthMm, second.lengthMm, 1.0E-12)
        assertEquals(first.status, second.status)
    }

    @Test
    fun `部分 NaN 单点补默认且结果确定`() {
        val stats = host.normalize(BlankModel(Double.NaN, 40.0, 15.0))
        assertTrue(stats.isDeterminate())
        assertEquals(BlankModel.DEFAULT_LENGTH, stats.lengthMm, 1.0E-9)
    }

    @Test
    fun `非兜底情形不打钳制标记`() {
        val stats = host.normalize(BlankModel(100.0, 40.0, 30.0))
        assertFalse(stats.wasClamped)
    }

    @Test
    fun `空尺寸兜底值落在常规区间`() {
        val stats = host.normalize(BlankModel(null, 20.0, 10.0))
        assertTrue(stats.lengthMm > 0.0)
        assertTrue(stats.widthMm > 0.0)
    }

    @Test
    fun `混合空值保留已提供数值`() {
        val stats = host.normalize(BlankModel(null, 40.0, 15.0))
        assertEquals(40.0, stats.widthMm, 1.0E-9)
        assertEquals(15.0, stats.angleDeg, 1.0E-9)
    }

    @Test
    fun `恰好等于极巨上限不算极巨`() {
        val stats = host.normalize(BlankModel(BlankModel.HUGE_LIMIT, 40.0, 30.0))
        assertFalse(stats.status == BlankModel.BlankStatus.HUGE)
    }

    @Test
    fun `恰好等于极微下限不算极微`() {
        val stats = host.normalize(BlankModel(BlankModel.TINY_LIMIT, 40.0, 30.0))
        assertFalse(stats.status == BlankModel.BlankStatus.TINY)
    }

    @Test
    fun `归一化后尺寸不得为负`() {
        val stats = host.normalize(BlankModel(-100.0, -20.0, -30.0))
        assertTrue(stats.dimensionsNonNegative())
    }
}
