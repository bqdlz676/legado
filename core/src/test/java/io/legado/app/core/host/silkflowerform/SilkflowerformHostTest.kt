package io.legado.app.core.host.silkflowerform

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 绢花花头形制测算纯 JVM 单测：覆盖正常、边界（0/1/极大/NaN）、非法入参、
 * 幂等、空态与统计归集；断言均为具体值，改坏行为即变红。
 */
class SilkflowerformHostTest {

    private fun host() = SilkflowerformHost()

    @Test
    fun `正常三层花总瓣数为瓣数乘层数`() {
        val r = host().evaluate(20.0, 12, 3)
        assertTrue(r.ok)
        assertEquals(FormCode.OK, r.code)
        assertEquals(36, r.totalPetals)
        assertTrue(r.silkAreaCm2 > 0.0)
        assertTrue(r.silkWeightGram > 0.0)
    }

    @Test
    fun `单瓣单层总瓣数为一`() {
        val r = host().evaluate(10.0, 1, 1)
        assertTrue(r.ok)
        assertEquals(1, r.totalPetals)
        assertTrue(r.petalAreaMm2 > 0.0)
    }

    @Test
    fun `瓣径为零落瓣径区间错`() {
        val r = host().evaluate(0.0, 12, 3)
        assertFalse(r.ok)
        assertEquals(FormCode.ERR_DIAMETER_RANGE, r.code)
    }

    @Test
    fun `瓣径为负落瓣径区间错`() {
        val r = host().evaluate(-5.0, 12, 3)
        assertFalse(r.ok)
        assertEquals(FormCode.ERR_DIAMETER_RANGE, r.code)
    }

    @Test
    fun `瓣数为零落瓣数区间错`() {
        val r = host().evaluate(20.0, 0, 3)
        assertFalse(r.ok)
        assertEquals(FormCode.ERR_COUNT_RANGE, r.code)
    }

    @Test
    fun `瓣数为负落瓣数区间错`() {
        val r = host().evaluate(20.0, -4, 3)
        assertFalse(r.ok)
        assertEquals(FormCode.ERR_COUNT_RANGE, r.code)
    }

    @Test
    fun `层数为零落层数区间错`() {
        val r = host().evaluate(20.0, 12, 0)
        assertFalse(r.ok)
        assertEquals(FormCode.ERR_LAYER_RANGE, r.code)
    }

    @Test
    fun `层数为负落层数区间错`() {
        val r = host().evaluate(20.0, 12, -2)
        assertFalse(r.ok)
        assertEquals(FormCode.ERR_LAYER_RANGE, r.code)
    }

    @Test
    fun `瓣径为 NaN 落非有限错`() {
        val r = host().evaluate(Double.NaN, 12, 3)
        assertFalse(r.ok)
        assertEquals(FormCode.ERR_NON_FINITE, r.code)
    }

    @Test
    fun `瓣径为无穷大落非有限错`() {
        val r = host().evaluate(Double.POSITIVE_INFINITY, 12, 3)
        assertFalse(r.ok)
        assertEquals(FormCode.ERR_NON_FINITE, r.code)
    }

    @Test
    fun `瓣径超上限落瓣径区间错`() {
        val r = host().evaluate(400.0, 12, 3)
        assertFalse(r.ok)
        assertEquals(FormCode.ERR_DIAMETER_RANGE, r.code)
    }

    @Test
    fun `瓣数超上限落瓣数区间错`() {
        val r = host().evaluate(20.0, 300, 3)
        assertFalse(r.ok)
        assertEquals(FormCode.ERR_COUNT_RANGE, r.code)
    }

    @Test
    fun `层数超上限落层数区间错`() {
        val r = host().evaluate(20.0, 12, 20)
        assertFalse(r.ok)
        assertEquals(FormCode.ERR_LAYER_RANGE, r.code)
    }

    @Test
    fun `同一入参两次测算结果一致幂等`() {
        val h = host()
        val a = h.evaluate(18.0, 10, 2)
        val b = h.evaluate(18.0, 10, 2)
        assertEquals(a, b)
    }

    @Test
    fun `失败单字段全零且无 null 逃逸`() {
        val r = host().evaluate(0.0, 0, 0)
        assertEquals(0, r.totalPetals)
        assertEquals(0.0, r.petalAreaMm2, 0.0)
        assertEquals(0.0, r.silkAreaCm2, 0.0)
        assertEquals(0.0, r.silkWeightGram, 0.0)
        assertEquals(0.0, r.headDiameterMm, 0.0)
        assertEquals(0.0, r.areaPerPetalCm2, 0.0)
    }

    @Test
    fun `空批次统计各计数为零`() {
        val stats = SilkflowerformStats().summarize(emptyList())
        assertEquals(0, stats.totalFlowers)
        assertEquals(0, stats.okCount)
        assertEquals(0, stats.errorCount)
        assertEquals(0.0, stats.totalSilkAreaCm2, 0.0)
        assertEquals(0.0, stats.avgHeadDiameterMm, 0.0)
        assertTrue(stats.areaSharePerBand.all { it == 0.0 })
    }

    @Test
    fun `统计归集有效单与失败单并按码计数`() {
        val h = host()
        val results = listOf(
            h.evaluate(20.0, 12, 3),
            h.evaluate(10.0, 8, 1),
            h.evaluate(0.0, 12, 3),
            h.evaluate(20.0, 0, 3)
        )
        val stats = SilkflowerformStats().summarize(results)
        assertEquals(4, stats.totalFlowers)
        assertEquals(2, stats.okCount)
        assertEquals(2, stats.errorCount)
        assertEquals(1, stats.errorByCode[FormCode.ERR_DIAMETER_RANGE])
        assertEquals(1, stats.errorByCode[FormCode.ERR_COUNT_RANGE])
    }

    @Test
    fun `层数增加花头直径向外扩`() {
        val one = host().evaluate(20.0, 10, 1)
        val three = host().evaluate(20.0, 10, 3)
        assertTrue(three.headDiameterMm > one.headDiameterMm)
        assertEquals(20.0, one.headDiameterMm, 1e-9)
    }

    @Test
    fun `瓣数为一不触发除零`() {
        val r = host().evaluate(15.0, 1, 1)
        assertTrue(r.ok)
        assertTrue(r.areaPerPetalCm2 > 0.0)
    }

    @Test
    fun `建议瓣数夹在允许区间内`() {
        val h = host()
        val small = h.suggestCount(5.0, 1)
        val big = h.suggestCount(300.0, 12)
        assertTrue(small >= FormSpec.MIN_PETAL_COUNT)
        assertTrue(big <= FormSpec.MAX_PETAL_COUNT)
    }

    @Test
    fun `预设形制单必然有效且包边长度为正`() {
        val r = host().evaluatePreset(FormPreset.PEONY_POMPON)
        assertTrue(r.ok)
        assertTrue(r.edgeTrimMm > 0.0)
        assertTrue(r.trimPerPetalMm > 0.0)
    }

    @Test
    fun `给定绸料面积反推可做花数取整`() {
        val h = host()
        val r = h.evaluate(20.0, 12, 3)
        val flowers = h.flowersPerArea(r.silkAreaCm2, r.silkAreaCm2 * 10.0)
        assertEquals(10, flowers)
        assertEquals(0, h.flowersPerArea(r.silkAreaCm2, 0.0))
    }

    @Test
    fun `非有限料面反推花数按无计返零`() {
        val h = host()
        assertEquals(0, h.flowersPerArea(Double.POSITIVE_INFINITY, 100.0))
        assertEquals(0, h.flowersPerArea(10.0, Double.NEGATIVE_INFINITY))
        assertEquals(0, h.flowersPerArea(Double.NaN, 100.0))
    }

    @Test
    fun `只校验入口全过返 OK 越界返对应码`() {
        val h = host()
        assertEquals(FormCode.OK, h.inspectCode(20.0, 12, 3))
        assertEquals(FormCode.ERR_COUNT_RANGE, h.inspectCode(20.0, 0, 3))
        assertEquals(FormCode.ERR_NON_FINITE, h.inspectCode(Double.NaN, 12, 3))
    }

    @Test
    fun `瓣数收口负值抬到下限`() {
        val h = host()
        assertEquals(FormSpec.MIN_PETAL_COUNT, h.clampCount(-7))
        assertEquals(FormSpec.MAX_PETAL_COUNT, h.clampCount(999))
    }

    @Test
    fun `统计最大面积档与瓣数密度不返空`() {
        val results = listOf(host().evaluate(20.0, 12, 3), host().evaluate(10.0, 8, 1))
        val stats = SilkflowerformStats().summarize(results)
        val band = SilkflowerformStats().largestAreaBand(stats)
        assertTrue(band.count >= 0)
        assertTrue(SilkflowerformStats().avgPetalCount(stats, results) > 0.0)
    }

    // 主路径：瓣径 1.0 为下限等号合法，单瓣单层出单，花头直径回读 1.0。
    @Test
    fun `瓣径一下限等号合法出单`() {
        val r = host().evaluate(1.0, 1, 1)
        assertTrue(r.ok)
        assertEquals(FormCode.OK, r.code)
        assertEquals(1, r.totalPetals)
        assertEquals(1.0, r.headDiameterMm, 1e-9)
    }

    // 边界：瓣径 300.0 为上限等号合法，单瓣单层出单，花头直径回读 300.0。
    @Test
    fun `瓣径三百上限等号合法出单`() {
        val r = host().evaluate(300.0, 1, 1)
        assertTrue(r.ok)
        assertEquals(FormCode.OK, r.code)
        assertEquals(1, r.totalPetals)
        assertEquals(300.0, r.headDiameterMm, 1e-9)
    }
}
