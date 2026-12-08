package io.legado.app.core.host.stringblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

// 兜底包测试：覆盖六种情形识别、保守回落、确定性、幂等、批量归类与空态统计。
class StringblankHostTest {

    private val host = StringblankHost()

    @Test
    fun `空弩臂识别为缺载兜底`() {
        val model = host.safeBuild(Double.NaN, 80.0, 60.0)
        assertEquals(BLANK_EMPTY_LIMB, model.code)
        assertTrue(model.isFallback())
    }

    @Test
    fun `零弓弦长识别为空弦兜底`() {
        val model = host.safeBuild(60.0, 0.0, 60.0)
        assertEquals(BLANK_ZERO_STRING, model.code)
        assertEquals(0.0, model.fallbackSpan, 1e-9)
    }

    @Test
    fun `负张弦力识别为反向兜底`() {
        val model = host.safeBuild(60.0, 80.0, -5.0)
        assertEquals(BLANK_NEGATIVE_FORCE, model.code)
    }

    @Test
    fun `参数全 NaN 识别为全脏兜底`() {
        val model = host.safeBuild(Double.NaN, Double.NaN, Double.NaN)
        assertEquals(BLANK_ALL_NAN, model.code)
    }

    @Test
    fun `极巨数值识别为超上限兜底`() {
        val model = host.safeBuild(200.0, 250.0, 400.0)
        assertEquals(BLANK_OVERSIZE, model.code)
    }

    @Test
    fun `极微数值识别为低于下限兜底`() {
        val model = host.safeBuild(5.0, 10.0, 1.0)
        assertEquals(BLANK_UNDERSIZE, model.code)
    }

    @Test
    fun `正常入参不触发兜底`() {
        val model = host.safeBuild(60.0, 80.0, 60.0)
        assertEquals(BLANK_OK, model.code)
        assertFalse(model.isFallback())
    }

    @Test
    fun `兜底对象字段齐全且确定`() {
        val model = host.safeBuild(Double.NaN, 0.0, -5.0)
        assertTrue(model.isDeterministic())
        assertTrue(model.fallbackMargin >= 0.0 || model.fallbackMargin.isFinite())
    }

    @Test
    fun `全脏回落字段不含 NaN`() {
        val model = host.safeBuild(Double.NaN, Double.NaN, Double.NaN)
        assertFalse(model.fallbackSpan.isNaN())
        assertFalse(model.fallbackMargin.isNaN())
        assertFalse(model.fallbackRange.isNaN())
    }

    @Test
    fun `极巨条目压回上限内`() {
        val model = host.safeBuild(200.0, 250.0, 400.0)
        assertTrue(model.fallbackSpan <= STRING_MAX)
        assertTrue(model.fallbackRange <= FORCE_MAX * FALLBACK_RANGE_FACTOR)
    }

    @Test
    fun `极微条目托底下限上`() {
        val model = host.safeBuild(5.0, 10.0, 1.0)
        assertTrue(model.fallbackMargin.isFinite())
        assertTrue(model.fallbackRange >= 0.0)
    }

    @Test
    fun `负力按零力兜底射程非负`() {
        val model = host.safeBuild(60.0, 80.0, -5.0)
        assertTrue(model.fallbackRange >= 0.0)
    }

    @Test
    fun `重复兜底幂等一致`() {
        val first = host.safeBuild(Double.NaN, 80.0, 60.0)
        val second = host.safeBuild(Double.NaN, 80.0, 60.0)
        assertEquals(first.fingerprint(), second.fingerprint())
        assertEquals(first.code, second.code)
    }

    @Test
    fun `六种样例各归其码`() {
        val items = host.safeBatch(host.canonicalSamples())
        assertEquals(6, items.size)
        assertEquals(BLANK_EMPTY_LIMB, items[0].code)
        assertEquals(BLANK_ZERO_STRING, items[1].code)
        assertEquals(BLANK_NEGATIVE_FORCE, items[2].code)
        assertEquals(BLANK_ALL_NAN, items[3].code)
        assertEquals(BLANK_OVERSIZE, items[4].code)
        assertEquals(BLANK_UNDERSIZE, items[5].code)
    }

    @Test
    fun `空批量统计回落零`() {
        val stats = StringblankStatsCollector().tally(emptyList())
        assertEquals(0, stats.total)
        assertEquals(0, stats.fallback)
        assertEquals(0.0, StringblankStatsCollector().fallbackRate(emptyList()), 1e-9)
    }

    @Test
    fun `批量确定性核验全部通过`() {
        val items = host.safeBatch(host.canonicalSamples())
        assertTrue(StringblankStatsCollector().allDeterministic(items))
    }

    @Test
    fun `兜底率按条目占比统计`() {
        val items = host.safeBatch(
            listOf(
                Triple(60.0, 80.0, 60.0),
                Triple(Double.NaN, 80.0, 60.0)
            )
        )
        assertEquals(0.5, StringblankStatsCollector().fallbackRate(items), 1e-9)
    }

    @Test
    fun `正常条目可单独挑出`() {
        val items = host.safeBatch(
            listOf(
                Triple(60.0, 80.0, 60.0),
                Triple(60.0, 0.0, 60.0)
            )
        )
        val valid = host.validOnly(items)
        assertEquals(1, valid.size)
        assertEquals(BLANK_OK, valid[0].code)
    }

    // 主路径：臂 20.0、弦 30.0、力 5.0 压在下限等号，正常不兜底。
    @Test
    fun lowerBoundEqualInputsNormal() {
        val model = host.safeBuild(20.0, 30.0, 5.0)
        assertEquals(BLANK_OK, model.code)
        assertFalse(model.isFallback())
    }

    // 边界：臂 120.0、弦 200.0、力 300.0 压在上限等号，正常不兜底。
    @Test
    fun upperBoundEqualInputsNormal() {
        val model = host.safeBuild(120.0, 200.0, 300.0)
        assertEquals(BLANK_OK, model.code)
        assertFalse(model.isFallback())
    }
}
