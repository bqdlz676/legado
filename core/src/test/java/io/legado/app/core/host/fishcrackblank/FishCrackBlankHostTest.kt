package io.legado.app.core.host.fishcrackblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 六种兜底包测试（JUnit4）。
 * 覆盖空鱼身、零膛深、负鱼长、全 NaN、极巨、极微六类，以及归一、幂等与批次汇总。
 */
class FishCrackBlankHostTest {

    private val host = FishCrackBlankHost()
    private val stats = FishCrackBlankStats()

    @Test
    fun `三参皆空判空鱼身`() {
        val model = host.resolve(0.0, 0.0, 0.0)
        assertEquals(BlankCategory.EMPTY_BODY, model.category)
    }

    @Test
    fun `膛深为零判零膛深`() {
        val model = host.resolve(120.0, 60.0, 0.0)
        assertEquals(BlankCategory.ZERO_DEPTH, model.category)
    }

    @Test
    fun `负鱼长判负鱼长`() {
        val model = host.resolve(-12.0, 60.0, 30.0)
        assertEquals(BlankCategory.NEG_LENGTH, model.category)
    }

    @Test
    fun `三项全 NaN 判全 NaN`() {
        val model = host.resolve(Double.NaN, Double.NaN, Double.NaN)
        assertEquals(BlankCategory.ALL_NAN, model.category)
    }

    @Test
    fun `超上限判极巨`() {
        val model = host.resolve(700.0, 60.0, 30.0)
        assertEquals(BlankCategory.HUGE, model.category)
    }

    @Test
    fun `低于下限判极微`() {
        val model = host.resolve(10.0, 60.0, 30.0)
        assertEquals(BlankCategory.TINY, model.category)
    }

    @Test
    fun `正常入参判正常`() {
        val model = host.resolve(120.0, 60.0, 30.0)
        assertEquals(BlankCategory.NORMAL, model.category)
        assertFalse(model.isFallback)
    }

    @Test
    fun `空鱼身回退默认安全尺寸`() {
        val model = host.resolve(0.0, 0.0, 0.0)
        assertTrue(model.safeLength > 0.0)
        assertTrue(model.safeBelly > 0.0)
        assertTrue(model.safeDepth > 0.0)
    }

    @Test
    fun `极巨尺寸压到上限内`() {
        val model = host.resolve(700.0, 250.0, 200.0)
        assertTrue(model.safeLength <= FishCrackBounds.LENGTH_MAX)
        assertTrue(model.safeBelly <= FishCrackBounds.BELLY_MAX)
        assertTrue(model.safeDepth <= FishCrackBounds.DEPTH_MAX)
    }

    @Test
    fun `极微尺寸提到下限以上`() {
        val model = host.resolve(10.0, 5.0, 0.0)
        assertTrue(model.safeLength >= FishCrackBounds.LENGTH_MIN)
        assertTrue(model.safeBelly >= FishCrackBounds.BELLY_MIN)
    }

    @Test
    fun `兜底结果数值均有限非空`() {
        val model = host.resolve(Double.NaN, Double.NaN, Double.NaN)
        assertFalse(model.safeLength.isNaN())
        assertFalse(model.safeBelly.isNaN())
        assertFalse(model.safeDepth.isNaN())
    }

    @Test
    fun `两次解析结果一致幂等`() {
        val first = host.resolve(-5.0, 60.0, 30.0)
        val second = host.resolve(-5.0, 60.0, 30.0)
        assertEquals(first.category, second.category)
        assertEquals(first.safeLength, second.safeLength, 1e-9)
    }

    @Test
    fun `批次汇总计数兜底与正常`() {
        val models = listOf(
            host.resolve(120.0, 60.0, 30.0),
            host.resolve(0.0, 0.0, 0.0)
        )
        val summary = stats.summarize(models)
        assertEquals(2, summary.total)
        assertEquals(1, summary.fallbackCount)
        assertEquals(1, summary.normalCount)
    }

    @Test
    fun `兜底率计算`() {
        val models = listOf(
            host.resolve(0.0, 0.0, 0.0),
            host.resolve(120.0, 60.0, 30.0)
        )
        assertEquals(0.5, stats.fallbackRate(models), 1e-9)
    }

    @Test
    fun `批次最严重兜底标签`() {
        val models = listOf(
            host.resolve(700.0, 60.0, 30.0),
            host.resolve(-1.0, 60.0, 30.0)
        )
        assertEquals("负鱼长", stats.worstLabel(models))
    }

    @Test
    fun `越界参数名可定位`() {
        val params = host.outOfRangeParams(700.0, 5.0, 30.0)
        assertTrue(params.contains("鱼长"))
        assertTrue(params.contains("腹径"))
    }

    @Test
    fun `重兜底严重度文字`() {
        val model = host.resolve(-1.0, 60.0, 30.0)
        assertEquals("重兜底", host.severityLabel(model))
    }

    @Test
    fun `安全腔体积档位非空`() {
        val model = host.resolve(120.0, 60.0, 30.0)
        val volume = stats.safeCavityVolume(model)
        assertTrue(stats.volumeBand(volume).isNotBlank())
    }
}
