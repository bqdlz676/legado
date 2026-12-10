package io.legado.app.core.host.cagedoorblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 六种兜底宿主测试：覆盖六类输入、安全值非空非 NaN、幂等、空态、分类计数。 */
class CagedoorblankHostTest {

    private val host = CagedoorblankHost()

    @Test
    fun `空笼体三件套全零归入空笼体`() {
        val g = host.guard(0.0, 0.0, 0.0)
        assertEquals(CASE_EMPTY_CAGE, g.caseCode)
        assertTrue(g.recovered)
        assertTrue(g.safeDiameter > 0.0)
    }

    @Test
    fun `零条距归入零条距且条距回退默认`() {
        val g = host.guard(40.0, 100.0, 0.0)
        assertEquals(CASE_ZERO_SPACING, g.caseCode)
        assertEquals(SAFE_SPACING, g.safeSpacing, 1e-9)
    }

    @Test
    fun `负笼径归入负笼径且安全口径为正`() {
        val g = host.guard(-30.0, 100.0, 10.0)
        assertEquals(CASE_NEG_DIAMETER, g.caseCode)
        assertTrue(g.safeDiameter > 0.0)
    }

    @Test
    fun `参数全 NaN 归入全 NaN`() {
        val g = host.guard(Double.NaN, Double.NaN, Double.NaN)
        assertEquals(CASE_ALL_NAN, g.caseCode)
        assertTrue(g.recovered)
    }

    @Test
    fun `极巨笼径归入极巨并夹到上限`() {
        val g = host.guard(600.0, 100.0, 10.0)
        assertEquals(CASE_HUGE, g.caseCode)
        assertEquals(BLANK_DIAMETER_MAX, g.safeDiameter, 1e-9)
    }

    @Test
    fun `极巨笼高归入极巨并夹到上限`() {
        val g = host.guard(40.0, 900.0, 10.0)
        assertEquals(CASE_HUGE, g.caseCode)
        assertEquals(BLANK_HEIGHT_MAX, g.safeHeight, 1e-9)
    }

    @Test
    fun `极微笼径归入极微并夹到下限`() {
        val g = host.guard(5.0, 100.0, 10.0)
        assertEquals(CASE_TINY, g.caseCode)
        assertEquals(BLANK_DIAMETER_MIN, g.safeDiameter, 1e-9)
    }

    @Test
    fun `可行区间内输入判成立且不兜底`() {
        val g = host.guard(40.0, 100.0, 10.0)
        assertEquals(CASE_OK, g.caseCode)
        assertFalse(g.recovered)
    }

    @Test
    fun `六类兜底安全值均非 NaN`() {
        val cases = listOf(
            host.guard(0.0, 0.0, 0.0),
            host.guard(40.0, 100.0, 0.0),
            host.guard(-30.0, 100.0, 10.0),
            host.guard(Double.NaN, Double.NaN, Double.NaN),
            host.guard(600.0, 100.0, 10.0),
            host.guard(5.0, 100.0, 10.0)
        )
        cases.forEach {
            assertFalse(it.safeDiameter.isNaN())
            assertFalse(it.safeHeight.isNaN())
            assertFalse(it.safeSpacing.isNaN())
        }
    }

    @Test
    fun `局部 NaN 条距补安全值后判成立并标记兜底`() {
        val g = host.guard(40.0, 100.0, Double.NaN)
        assertEquals(CASE_OK, g.caseCode)
        assertTrue(g.recovered)
        assertEquals(SAFE_SPACING, g.safeSpacing, 1e-9)
    }

    @Test
    fun `负笼径绝对值超上限时夹到上限`() {
        val g = host.guard(-600.0, 100.0, 10.0)
        assertEquals(BLANK_DIAMETER_MAX, g.safeDiameter, 1e-9)
    }

    @Test
    fun `同一入参两次兜底结果一致幂等`() {
        assertEquals(host.guard(600.0, 100.0, 10.0), host.guard(600.0, 100.0, 10.0))
    }

    @Test
    fun `空批次汇总全零不抛异常`() {
        val s = CagedoorblankStats.summarize(emptyList())
        assertEquals(0, s.total)
        assertEquals(0.0, CagedoorblankStats.recoveryRate(s), 1e-9)
    }

    @Test
    fun `汇总按类别计数并统计兜底件`() {
        val list = listOf(
            host.guard(40.0, 100.0, 10.0),
            host.guard(0.0, 0.0, 0.0),
            host.guard(600.0, 100.0, 10.0),
            host.guard(5.0, 100.0, 10.0)
        )
        val s = CagedoorblankStats.summarize(list)
        assertEquals(4, s.total)
        assertEquals(1, s.okCount)
        assertEquals(3, s.recoveredCount)
        assertEquals(1, CagedoorblankStats.countOfCase(s, CASE_HUGE))
    }

    @Test
    fun `按类别筛选兜底结果`() {
        val list = listOf(host.guard(600.0, 100.0, 10.0), host.guard(5.0, 100.0, 10.0))
        assertEquals(1, CagedoorblankStats.listByCase(list, CASE_TINY).size)
    }

    @Test
    fun `回收率为兜底件占比`() {
        val list = listOf(host.guard(40.0, 100.0, 10.0), host.guard(0.0, 0.0, 0.0))
        val s = CagedoorblankStats.summarize(list)
        assertEquals(0.5, CagedoorblankStats.recoveryRate(s), 1e-9)
    }

    @Test
    fun `描述文案含类别名与兜底口径`() {
        val g = host.guard(600.0, 100.0, 10.0)
        assertTrue(host.describe(g).contains("极巨"))
    }
}
