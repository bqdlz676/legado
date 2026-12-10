package io.legado.app.core.host.tumbledrumblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 六种兜底 Host 测试（JUnit4）。
 * 覆盖六类情形工厂方法、dispatcher 优先级、夹紧边界、空态汇总与幂等。
 */
class TumbledrumblankHostTest {

    private val host = TumbledrumblankHost()
    private val stats = TumbledrumblankStats()
    private val delta = 1e-9

    @Test
    fun `空坯料回填默认值并标记无效`() {
        val r = host.emptyBlank()
        assertEquals(TumbledrumBlankKind.EMPTY.code, r.kind)
        assertFalse(r.valid)
        assertEquals(TumbledrumblankLimits.DEFAULT_LENGTH, r.lengthMm, delta)
        assertEquals(TumbledrumblankLimits.DEFAULT_HARDNESS, r.hardnessMohs, delta)
    }

    @Test
    fun `零硬度夹紧到莫氏下限`() {
        val r = host.zeroHardness(30.0, 20.0, 8.0, 0.0)
        assertEquals(TumbledrumBlankKind.ZERO_HARDNESS.code, r.kind)
        assertEquals(TumbledrumblankLimits.MIN_HARDNESS, r.hardnessMohs, delta)
    }

    @Test
    fun `负尺寸夹紧到尺寸下限`() {
        val r = host.negativeDim(-5.0, 20.0, 8.0, 6.0)
        assertEquals(TumbledrumBlankKind.NEGATIVE_DIM.code, r.kind)
        assertEquals(TumbledrumblankLimits.MIN_DIM, r.lengthMm, delta)
    }

    @Test
    fun `全 NaN 回填默认值且不再含 NaN`() {
        val r = host.allNaN()
        assertEquals(TumbledrumBlankKind.ALL_NAN.code, r.kind)
        assertFalse(r.lengthMm.isNaN())
        assertFalse(r.hardnessMohs.isNaN())
    }

    @Test
    fun `极巨料夹紧到尺寸上限`() {
        val r = host.huge(5000.0, 20.0, 8.0, 6.0)
        assertEquals(TumbledrumBlankKind.HUGE.code, r.kind)
        assertEquals(TumbledrumblankLimits.MAX_DIM, r.lengthMm, delta)
    }

    @Test
    fun `极微料夹紧到尺寸下限`() {
        val r = host.tiny(0.05, 20.0, 8.0, 6.0)
        assertEquals(TumbledrumBlankKind.TINY.code, r.kind)
        assertEquals(TumbledrumblankLimits.MIN_DIM, r.lengthMm, delta)
    }

    @Test
    fun `dispatcher 全零判为空坯料`() {
        val r = host.guard(0.0, 0.0, 0.0, 6.0)
        assertEquals(TumbledrumBlankKind.EMPTY.code, r.kind)
    }

    @Test
    fun `dispatcher 零硬度判为零硬度兜底`() {
        val r = host.guard(30.0, 20.0, 8.0, 0.0)
        assertEquals(TumbledrumBlankKind.ZERO_HARDNESS.code, r.kind)
    }

    @Test
    fun `dispatcher 负尺寸判为负尺寸兜底`() {
        val r = host.guard(-3.0, 20.0, 8.0, 6.0)
        assertEquals(TumbledrumBlankKind.NEGATIVE_DIM.code, r.kind)
    }

    @Test
    fun `dispatcher 全 NaN 优先判为 NaN 兜底`() {
        val r = host.guard(Double.NaN, Double.NaN, Double.NaN, Double.NaN)
        assertEquals(TumbledrumBlankKind.ALL_NAN.code, r.kind)
    }

    @Test
    fun `dispatcher 超上限判为极巨兜底`() {
        val r = host.guard(2000.0, 20.0, 8.0, 6.0)
        assertEquals(TumbledrumBlankKind.HUGE.code, r.kind)
    }

    @Test
    fun `dispatcher 低于下限判为极微兜底`() {
        val r = host.guard(0.02, 20.0, 8.0, 6.0)
        assertEquals(TumbledrumBlankKind.TINY.code, r.kind)
    }

    @Test
    fun `dispatcher 正常输入标记有效`() {
        val r = host.guard(30.0, 20.0, 8.0, 6.0)
        assertTrue(r.valid)
        assertEquals(TumbledrumBlankKind.VALID.code, r.kind)
    }

    @Test
    fun `兜底结果数值字段均非 NaN`() {
        val r = host.guard(Double.NaN, -1.0, 0.0, 0.0)
        assertFalse(r.lengthMm.isNaN())
        assertFalse(r.widthMm.isNaN())
        assertFalse(r.thicknessMm.isNaN())
        assertFalse(r.hardnessMohs.isNaN())
    }

    @Test
    fun `同一入参两次兜底结果幂等`() {
        val a = host.guard(1500.0, 12.0, 5.0, 9.0)
        val b = host.guard(1500.0, 12.0, 5.0, 9.0)
        assertEquals(a.kind, b.kind)
        assertEquals(a.lengthMm, b.lengthMm, delta)
        assertEquals(a.hardnessMohs, b.hardnessMohs, delta)
    }

    @Test
    fun `空列表汇总返回全零结构`() {
        val s = stats.summarize(emptyList())
        assertEquals(0, s.total)
        assertEquals(0, s.validCount)
        assertEquals(0.0, s.fallbackRatio, delta)
    }

    @Test
    fun `汇总兜底占比按兜底数除以总数`() {
        val results = listOf(
            host.guard(30.0, 20.0, 8.0, 6.0),
            host.guard(-1.0, 20.0, 8.0, 6.0)
        )
        val s = stats.summarize(results)
        assertEquals(2, s.total)
        assertEquals(1, s.validCount)
        assertEquals(0.5, s.fallbackRatio, delta)
    }

    @Test
    fun `汇总按兜底情形分组计数`() {
        val results = listOf(
            host.guard(-1.0, 20.0, 8.0, 6.0),
            host.guard(-2.0, 20.0, 8.0, 6.0)
        )
        val s = stats.summarize(results)
        assertEquals(2, stats.countOf(s, TumbledrumBlankKind.NEGATIVE_DIM.code))
    }

    // 主路径：尺寸 0.1、硬度 1.0 压下限等号，不属极微/零硬度，正常有效。
    @Test
    fun `lower bound equal dimensions valid`() {
        val r = host.guard(0.1, 0.1, 0.1, 1.0)
        assertTrue(r.valid)
        assertEquals(TumbledrumBlankKind.VALID.code, r.kind)
    }

    // 边界：尺寸 1000、硬度 10.0 压上限等号，不属极巨，正常有效。
    @Test
    fun `upper bound equal dimensions valid`() {
        val r = host.guard(1000.0, 1000.0, 1000.0, 10.0)
        assertTrue(r.valid)
        assertEquals(TumbledrumBlankKind.VALID.code, r.kind)
    }
}
