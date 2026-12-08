package io.legado.app.core.host.pressmoldblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * PressmoldHostTest —— 兜底包验收。
 * 覆盖：六种兜底情形、正常路径、归一重量确定性、幂等、空态、统计口径、无 null 无 NaN。
 */
class PressmoldHostTest {

    private val host = PressmoldHost()
    private val stats = PressmoldStats()

    @Test
    fun `空豆料归一空批`() {
        val r = host.resolve(null, 2.0, 0.5)
        assertEquals(PressmoldCase.EMPTY_BEAN, r.caseCode)
        assertEquals(0.0, r.normalizedDryKg, 1e-9)
        assertTrue(r.recovered)
    }

    @Test
    fun `零浸泡倍数归零倍数`() {
        val r = host.resolve(5.0, 0.0, 0.5)
        assertEquals(PressmoldCase.ZERO_SOAK, r.caseCode)
        assertEquals(0.0, r.normalizedDryKg, 1e-9)
    }

    @Test
    fun `负含水率归负含水率`() {
        val r = host.resolve(5.0, 2.0, -0.2)
        assertEquals(PressmoldCase.NEG_MOISTURE, r.caseCode)
        assertEquals(5.0, r.normalizedDryKg, 1e-9)
    }

    @Test
    fun `三项全NaN归全NaN`() {
        val r = host.resolve(Double.NaN, Double.NaN, Double.NaN)
        assertEquals(PressmoldCase.ALL_NAN, r.caseCode)
        assertEquals(0.0, r.normalizedDryKg, 1e-9)
    }

    @Test
    fun `极巨干豆按上限截断`() {
        val r = host.resolve(9_999.0, 2.0, 0.5)
        assertEquals(PressmoldCase.HUGE, r.caseCode)
        assertEquals(PressmoldConst.DRY_MAX, r.normalizedDryKg, 1e-9)
    }

    @Test
    fun `极微干豆按下限托底`() {
        val r = host.resolve(0.00001, 2.0, 0.5)
        assertEquals(PressmoldCase.TINY, r.caseCode)
        assertEquals(PressmoldConst.DRY_MIN, r.normalizedDryKg, 1e-9)
    }

    @Test
    fun `正常参数归正常`() {
        val r = host.resolve(10.0, 2.2, 0.55)
        assertEquals(PressmoldCase.OK, r.caseCode)
        assertEquals(10.0, r.normalizedDryKg, 1e-9)
    }

    @Test
    fun `兜底结果对象永不为空`() {
        val r = host.resolve(null, Double.NaN, Double.NaN)
        assertNotNull(r)
        assertNotNull(r.note)
    }

    @Test
    fun `归一重量不留NaN`() {
        val list = listOf(
            host.resolve(null, 2.0, 0.5),
            host.resolve(Double.NaN, Double.NaN, Double.NaN),
            host.resolve(9_999.0, 2.0, 0.5),
        )
        list.forEach { assertFalse(it.normalizedDryKg.isNaN()) }
    }

    @Test
    fun `复核与首解一致幂等`() {
        val input = PressmoldInput(7.0, 2.0, 0.5)
        val first = host.resolve(input)
        val second = host.recheck(input)
        assertEquals(first.caseCode, second.caseCode)
        assertEquals(first.normalizedDryKg, second.normalizedDryKg, 1e-9)
    }

    @Test
    fun `空批不算全部接住`() {
        assertFalse(stats.allRecovered(emptyList()))
    }

    @Test
    fun `情形分桶计数正确`() {
        val list = listOf(
            host.resolve(10.0, 2.0, 0.5),
            host.resolve(null, 2.0, 0.5),
            host.resolve(5.0, 0.0, 0.5),
            host.resolve(5.0, 2.0, -0.1),
        )
        val summary = stats.summarize(list)
        assertEquals(1, summary.buckets[PressmoldCase.OK])
        assertEquals(1, summary.buckets[PressmoldCase.EMPTY_BEAN])
        assertEquals(1, summary.buckets[PressmoldCase.ZERO_SOAK])
        assertEquals(1, summary.buckets[PressmoldCase.NEG_MOISTURE])
    }

    @Test
    fun `兜底记录可单独挑出`() {
        val list = listOf(
            host.resolve(10.0, 2.0, 0.5),
            host.resolve(null, 2.0, 0.5),
        )
        assertEquals(1, stats.fallbackOnly(list).size)
        assertEquals(1, stats.okOnly(list).size)
    }

    @Test
    fun `整批全部接住为真`() {
        val list = listOf(
            host.resolve(10.0, 2.0, 0.5),
            host.resolve(null, 2.0, 0.5),
        )
        assertTrue(stats.allRecovered(list))
    }

    @Test
    fun `六条路径全覆盖判定`() {
        val list = listOf(
            host.resolve(null, 2.0, 0.5),
            host.resolve(5.0, 0.0, 0.5),
            host.resolve(5.0, 2.0, -0.1),
            host.resolve(Double.NaN, Double.NaN, Double.NaN),
            host.resolve(9_999.0, 2.0, 0.5),
            host.resolve(0.00001, 2.0, 0.5),
        )
        assertTrue(stats.coversAllKnownCases(list))
    }

    @Test
    fun `倍数为NaN按零倍数接住`() {
        val r = host.resolve(5.0, Double.NaN, 0.5)
        assertEquals(PressmoldCase.ZERO_SOAK, r.caseCode)
    }

    @Test
    fun `含水率为NaN按负含水率接住`() {
        val r = host.resolve(5.0, 2.0, Double.NaN)
        assertEquals(PressmoldCase.NEG_MOISTURE, r.caseCode)
    }

    @Test
    fun `负干豆在负含水率路径归零`() {
        val r = host.resolve(-4.0, 2.0, -0.1)
        assertEquals(0.0, r.normalizedDryKg, 1e-9)
    }

    @Test
    fun `归一干豆均值可算`() {
        val list = listOf(
            host.resolve(10.0, 2.0, 0.5),
            host.resolve(0.00001, 2.0, 0.5),
        )
        assertTrue(stats.avgNormalizedDry(list) > 0.0)
    }

    @Test
    fun `边界上限干豆算正常`() {
        val r = host.resolve(PressmoldConst.DRY_MAX, 2.0, 0.5)
        assertEquals(PressmoldCase.OK, r.caseCode)
    }

    @Test
    fun `边界下限干豆算正常`() {
        val r = host.resolve(PressmoldConst.DRY_MIN, 2.0, 0.5)
        assertEquals(PressmoldCase.OK, r.caseCode)
    }

    @Test
    fun `极巨极微归截断严重度`() {
        val huge = host.resolve(9_999.0, 2.0, 0.5)
        val tiny = host.resolve(0.00001, 2.0, 0.5)
        assertEquals(PressmoldSeverity.CLAMP, host.severityOf(huge.caseCode))
        assertEquals(PressmoldSeverity.CLAMP, host.severityOf(tiny.caseCode))
    }

    @Test
    fun `缺料路径归阻断严重度`() {
        val empty = host.resolve(null, 2.0, 0.5)
        assertTrue(host.isBlocked(empty.caseCode))
    }

    @Test
    fun `处置动作全覆盖`() {
        val list = listOf(
            host.resolve(null, 2.0, 0.5),
            host.resolve(5.0, 0.0, 0.5),
            host.resolve(5.0, 2.0, -0.1),
            host.resolve(Double.NaN, Double.NaN, Double.NaN),
            host.resolve(9_999.0, 2.0, 0.5),
            host.resolve(0.00001, 2.0, 0.5),
        )
        assertTrue(stats.policyCovered(list, host))
    }

    @Test
    fun `阻断率可算`() {
        val list = listOf(
            host.resolve(10.0, 2.0, 0.5),
            host.resolve(null, 2.0, 0.5),
        )
        assertEquals(0.5, stats.blockedRate(list, host), 1e-9)
    }

    @Test
    fun `单行摘要非空`() {
        val r = host.resolve(9_999.0, 2.0, 0.5)
        assertTrue(host.describe(r).isNotBlank())
    }

    @Test
    fun `截断托底函数边界正确`() {
        assertEquals(PressmoldConst.DRY_MAX, host.clampDry(9_999.0), 1e-9)
        assertEquals(PressmoldConst.DRY_MIN, host.clampDry(0.00001), 1e-9)
        assertEquals(0.0, host.clampDry(null), 1e-9)
    }

    @Test
    fun `clampDry keeps bound endpoints at equality`() {
        assertEquals(PressmoldConst.DRY_MAX, host.clampDry(PressmoldConst.DRY_MAX), 1e-9)
        assertEquals(PressmoldConst.DRY_MIN, host.clampDry(PressmoldConst.DRY_MIN), 1e-9)
    }
}
