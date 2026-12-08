package io.legado.app.core.host.bahnblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 枋件空态兜底测试。
 * 覆盖：六种变体、无 null、无 NaN 渗出、钳制与托底、幂等、批量。
 */
class BahnBlankHostTest {

    private val host = BahnBlankHost()

    // 无构件：件数落零，落空态对象。
    @Test
    fun `无构件落空态`() {
        val r = host.resolve(BahnBlankInput(BahnVariant.EMPTY, 0, 0.0, 0.0, 0.0))
        assertEquals(BahnVariant.EMPTY.label, r.variant)
        assertEquals(0, r.resolvedCount)
        assertTrue(r.fallback)
        assertNotNull(r)
    }

    // 单斗：件数至少 1，名分回“单斗”。
    @Test
    fun `单斗自立一件`() {
        val r = host.resolve(BahnBlankInput(BahnVariant.SINGLE, 1, 2.0, 3.0, 2.0))
        assertEquals(BahnVariant.SINGLE.label, r.variant)
        assertEquals(1, r.resolvedCount)
    }

    // 跨度为零：解析跨度强制 0.0。
    @Test
    fun `零跨度落零`() {
        val r = host.resolve(BahnBlankInput(BahnVariant.ZERO_SPAN, 2, -1.0, 3.0, 2.0))
        assertEquals(0.0, r.resolvedSpan, 1e-9)
    }

    // 尺寸全缺：三项回保底默认值，记 NaN 兜底码。
    @Test
    fun `全 NaN 回默认值`() {
        val r = host.resolve(
            BahnBlankInput(
                BahnVariant.ALL_NAN, 0,
                Double.NaN, Double.NaN, Double.NaN
            )
        )
        assertEquals(BahnBlankStats.ERR_NAN_FALLBACK, r.errorCode)
        assertTrue(r.fallback)
        assertEquals(BahnBlankInput.FALLBACK_SPAN, r.resolvedSpan, 1e-9)
        assertEquals(BahnBlankInput.FALLBACK_WIDTH, r.resolvedWidth, 1e-9)
        assertEquals(BahnBlankInput.FALLBACK_HEIGHT, r.resolvedHeight, 1e-9)
    }

    // 极繁：超上限尺寸钳到上限，clamped 标打开。
    @Test
    fun `极繁钳制到上限`() {
        val r = host.resolve(
            BahnBlankInput(
                BahnVariant.OVERLOADED, 99999,
                500.0, 200.0, 200.0
            )
        )
        assertTrue(r.clamped)
        assertTrue(r.resolvedSpan <= BahnBlankInput.OVERLOAD_SPAN)
        assertTrue(r.resolvedWidth <= BahnBlankInput.OVERLOAD_WIDTH)
        assertTrue(r.resolvedHeight <= BahnBlankInput.OVERLOAD_HEIGHT)
        assertTrue(r.resolvedCount <= BahnBlankInput.OVERLOAD_COUNT)
    }

    // 极简：贴底尺寸托到极小保底值，不保留零尺寸。
    @Test
    fun `极简托保底`() {
        val r = host.resolve(
            BahnBlankInput(
                BahnVariant.MINIMAL, 0,
                0.0, 0.0, 0.0
            )
        )
        assertTrue(r.resolvedSpan >= BahnBlankInput.MINIMAL_SPAN)
        assertTrue(r.resolvedWidth >= BahnBlankInput.MINIMAL_WIDTH)
        assertTrue(r.resolvedHeight >= BahnBlankInput.MINIMAL_HEIGHT)
        assertTrue(r.fallback)
    }

    // 六变体逐一解析：结果对象字段齐全，不回 null。
    @Test
    fun `六变体均回确定对象`() {
        val inputs = listOf(
            BahnBlankInput(BahnVariant.EMPTY, 0, 0.0, 0.0, 0.0),
            BahnBlankInput(BahnVariant.SINGLE, 1, 1.0, 1.0, 1.0),
            BahnBlankInput(BahnVariant.ZERO_SPAN, 1, 0.0, 1.0, 1.0),
            BahnBlankInput(BahnVariant.ALL_NAN, 1, Double.NaN, Double.NaN, Double.NaN),
            BahnBlankInput(BahnVariant.OVERLOADED, 10, 20.0, 20.0, 20.0),
            BahnBlankInput(BahnVariant.MINIMAL, 1, 0.05, 0.05, 0.05)
        )
        for (input in inputs) {
            val r = host.resolve(input)
            assertNotNull(r)
            assertNotNull(r.variant)
            assertNotNull(r.message)
        }
    }

    // 兜底后解析值无 NaN、无负尺寸。
    @Test
    fun `解析值无 NaN 无负尺寸`() {
        val r = host.resolve(
            BahnBlankInput(
                BahnVariant.ALL_NAN, 0,
                Double.NaN, Double.NaN, Double.NaN
            )
        )
        assertTrue(host.resolvedClean(r))
        assertFalse(r.resolvedSpan.isNaN())
        assertFalse(r.resolvedWidth.isNaN())
        assertFalse(r.resolvedHeight.isNaN())
    }

    // 幂等：同一输入连解两次，结论相等。
    @Test
    fun `重复兜底结果一致`() {
        val input = BahnBlankInput(BahnVariant.OVERLOADED, 800, 30.0, 20.0, 20.0)
        assertEquals(host.resolve(input), host.resolve(input))
    }

    // 合法正常输入：尺寸原样保留，不打保底标。
    @Test
    fun `正常输入原样保留`() {
        val r = host.resolve(BahnBlankInput(BahnVariant.SINGLE, 1, 2.5, 4.0, 3.0))
        assertEquals(2.5, r.resolvedSpan, 1e-9)
        assertEquals(4.0, r.resolvedWidth, 1e-9)
        assertEquals(3.0, r.resolvedHeight, 1e-9)
        assertFalse(r.fallback)
    }

    // 部分 NaN：宽缺省回保底，其余保留，fallback 标打开。
    @Test
    fun `单项 NaN 回保底`() {
        val r = host.resolve(
            BahnBlankInput(
                BahnVariant.SINGLE, 1, 2.0,
                Double.NaN, 3.0
            )
        )
        assertEquals(BahnBlankInput.FALLBACK_WIDTH, r.resolvedWidth, 1e-9)
        assertEquals(3.0, r.resolvedHeight, 1e-9)
        assertTrue(r.fallback)
    }

    // 负尺寸：清洗后回落，不保留负值。
    @Test
    fun `负尺寸回落非负`() {
        val r = host.resolve(
            BahnBlankInput(
                BahnVariant.SINGLE, 1, -2.0, -3.0, 2.0
            )
        )
        assertTrue(r.resolvedSpan >= 0.0)
        assertTrue(r.resolvedWidth >= 0.0)
    }

    // 变体编号回查：各变体编号与枚举一致。
    @Test
    fun `变体编号回查一致`() {
        val r = host.resolve(BahnBlankInput(BahnVariant.ZERO_SPAN, 1, 0.0, 1.0, 1.0))
        assertEquals(BahnVariant.ZERO_SPAN.code, r.variantCode)
    }

    // 批量兜底：条数一一对应，空表回空表。
    @Test
    fun `批量兜底逐条对应`() {
        val list = listOf(
            BahnBlankInput(BahnVariant.EMPTY, 0, 0.0, 0.0, 0.0),
            BahnBlankInput(BahnVariant.SINGLE, 1, 1.0, 1.0, 1.0)
        )
        val result = host.resolveList(list)
        assertEquals(2, result.size)
        assertTrue(host.resolveList(emptyList()).isEmpty())
        assertEquals(1, host.totalCount(result))
    }

    // 名分与文本回显：恒非空。
    @Test
    fun `回显文本恒非空`() {
        val r = host.resolve(BahnBlankInput(BahnVariant.MINIMAL, 1, 0.02, 0.02, 0.02))
        assertNotNull(r.dimensionsText())
        assertNotNull(host.labelOf(BahnVariant.OVERLOADED.code))
        assertEquals(6, host.allLabels().size)
    }

    // clean 标记：正常输入干净，兜底输入不干净。
    @Test
    fun `clean 标记区分干净与兜底`() {
        val clean = host.resolve(BahnBlankInput(BahnVariant.SINGLE, 1, 2.5, 4.0, 3.0))
        assertTrue(clean.clean)
        val fallback = host.resolve(
            BahnBlankInput(BahnVariant.ALL_NAN, 0, Double.NaN, Double.NaN, Double.NaN)
        )
        assertFalse(fallback.clean)
    }

    // 按名分查变体：命中回对应枚举，查无回 EMPTY。
    @Test
    fun `ofLabel 命中与查无回退`() {
        assertEquals(BahnVariant.SINGLE, BahnVariant.ofLabel("单斗"))
        assertEquals(BahnVariant.EMPTY, BahnVariant.ofLabel("瞎写名分"))
    }

    // 尺寸回显文本按宽高跨拼接出具体串。
    @Test
    fun `dimensionsText 拼出宽高跨一行`() {
        val r = host.resolve(BahnBlankInput(BahnVariant.SINGLE, 1, 2.5, 4.0, 3.0))
        assertEquals("宽 4.0 · 高 3.0 · 跨 2.5", r.dimensionsText())
    }

    // NaN 与无穷探测：任一项命中即置位。
    @Test
    fun `hasNaN 与 hasInfinite 逐项命中`() {
        assertTrue(BahnBlankInput(BahnVariant.SINGLE, 1, 2.0, Double.NaN, 3.0).hasNaN)
        assertFalse(BahnBlankInput(BahnVariant.SINGLE, 1, 2.0, 3.0, 3.0).hasNaN)
        assertTrue(BahnBlankInput(BahnVariant.SINGLE, 1, Double.POSITIVE_INFINITY, 3.0, 3.0).hasInfinite)
        assertFalse(BahnBlankInput(BahnVariant.SINGLE, 1, 2.0, 3.0, 3.0).hasInfinite)
    }
}
