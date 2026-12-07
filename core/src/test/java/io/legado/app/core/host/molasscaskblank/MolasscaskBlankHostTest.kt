package io.legado.app.core.host.molasscaskblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 六种兜底测试：覆盖空料、零糖、负秤、全 NaN、极巨、极微六类，
 * 以及钳位边界、救回标记、幂等与汇总口径。
 */
class MolasscaskBlankHostTest {

    private companion object {
        const val DELTA = 1e-9
    }

    @Test
    fun `空蔗料归第一类`() {
        val model = MolasscaskBlankHost.safeguard(0.0, 0.1)
        assertEquals(MolasscaskBlankModel.CASE_EMPTY, model.caseCode)
        assertFalse(model.recovered)
    }

    @Test
    fun `零含糖率归第二类`() {
        val model = MolasscaskBlankHost.safeguard(500.0, 0.0)
        assertEquals(MolasscaskBlankModel.CASE_ZERO_SUGAR, model.caseCode)
        assertFalse(model.recovered)
    }

    @Test
    fun `负重量归第三类并钳零救回`() {
        val model = MolasscaskBlankHost.safeguard(-20.0, 0.1)
        assertEquals(MolasscaskBlankModel.CASE_NEGATIVE, model.caseCode)
        assertTrue(model.recovered)
        assertEquals(0.0, model.weight, DELTA)
    }

    @Test
    fun `全 NaN 归第四类取中性默认`() {
        val model = MolasscaskBlankHost.safeguard(Double.NaN, 0.1)
        assertEquals(MolasscaskBlankModel.CASE_ALL_NAN, model.caseCode)
        assertEquals(MolasscaskBlankModel.DEFAULT_WEIGHT, model.weight, DELTA)
        assertFalse(model.recovered)
    }

    @Test
    fun `极巨料归第五类钳到上限`() {
        val model = MolasscaskBlankHost.safeguard(200000.0, 0.12)
        assertEquals(MolasscaskBlankModel.CASE_OVERSIZE, model.caseCode)
        assertTrue(model.recovered)
        assertEquals(MolasscaskBlankModel.UPPER_WEIGHT, model.weight, DELTA)
    }

    @Test
    fun `极微料归第六类钳到下限`() {
        val model = MolasscaskBlankHost.safeguard(0.0005, 0.12)
        assertEquals(MolasscaskBlankModel.CASE_TINY, model.caseCode)
        assertTrue(model.recovered)
        assertEquals(MolasscaskBlankModel.LOWER_WEIGHT, model.weight, DELTA)
    }

    @Test
    fun `合法料归正常类`() {
        val model = MolasscaskBlankHost.safeguard(800.0, 0.12)
        assertEquals(MolasscaskBlankModel.CASE_NORMAL, model.caseCode)
        assertTrue(model.isUsable)
    }

    @Test
    fun `任意坏输入都返回确定对象不为空`() {
        assertNotNull(MolasscaskBlankHost.safeguard(Double.NaN, Double.NaN))
        assertNotNull(MolasscaskBlankHost.safeguard(Double.NEGATIVE_INFINITY, -1.0))
        assertNotNull(MolasscaskBlankHost.safeguard(0.0, 0.0))
    }

    @Test
    fun `含糖率 NaN 优先归全 NaN 类`() {
        val model = MolasscaskBlankHost.safeguard(300.0, Double.NaN)
        assertEquals(MolasscaskBlankModel.CASE_ALL_NAN, model.caseCode)
    }

    @Test
    fun `无穷大重量归极巨类钳位`() {
        val model = MolasscaskBlankHost.safeguard(Double.POSITIVE_INFINITY, 0.1)
        assertEquals(MolasscaskBlankModel.CASE_OVERSIZE, model.caseCode)
        assertEquals(MolasscaskBlankModel.UPPER_WEIGHT, model.weight, DELTA)
    }

    @Test
    fun `同一入参两次兜底结果一致幂等`() {
        val first = MolasscaskBlankHost.safeguard(-3.0, 0.2)
        val second = MolasscaskBlankHost.safeguard(-3.0, 0.2)
        assertEquals(first, second)
    }

    @Test
    fun `汇总按案类计数`() {
        val models = listOf(
            MolasscaskBlankHost.safeguard(0.0, 0.1),
            MolasscaskBlankHost.safeguard(500.0, 0.0),
            MolasscaskBlankHost.safeguard(-2.0, 0.1)
        )
        val stats = MolasscaskBlankStats.summarize(models)
        assertEquals(3, stats.total)
        assertEquals(1, MolasscaskBlankStats.countOf(stats, MolasscaskBlankModel.CASE_EMPTY))
        assertEquals(1, MolasscaskBlankStats.countOf(stats, MolasscaskBlankModel.CASE_ZERO_SUGAR))
        assertEquals(1, MolasscaskBlankStats.countOf(stats, MolasscaskBlankModel.CASE_NEGATIVE))
    }

    @Test
    fun `救回率只统计救回料`() {
        val models = listOf(
            MolasscaskBlankHost.safeguard(-2.0, 0.1),
            MolasscaskBlankHost.safeguard(0.0, 0.1),
            MolasscaskBlankHost.safeguard(200000.0, 0.1)
        )
        val stats = MolasscaskBlankStats.summarize(models)
        assertEquals(2, stats.recoveredCount)
        assertEquals(1, stats.unrecoveredCount)
        assertEquals(2.0 / 3.0, stats.recoveryRate, DELTA)
    }

    @Test
    fun `空列表汇总归零`() {
        val stats = MolasscaskBlankStats.summarize(emptyList())
        assertEquals(0, stats.total)
        assertEquals(0.0, stats.recoveryRate, DELTA)
        assertEquals(0.0, MolasscaskBlankStats.brokenRatio(emptyList()), DELTA)
    }

    @Test
    fun `极巨钳位后不超上限`() {
        val model = MolasscaskBlankHost.safeguard(99999999.0, 0.1)
        assertTrue(model.weight <= MolasscaskBlankModel.UPPER_WEIGHT)
    }

    @Test
    fun `极微钳位后不低于下限`() {
        val model = MolasscaskBlankHost.safeguard(1e-9, 0.1)
        assertTrue(model.weight >= MolasscaskBlankModel.LOWER_WEIGHT)
    }

    @Test
    fun `全 NaN 料判为崩坏料`() {
        val model = MolasscaskBlankHost.safeguard(Double.NaN, Double.NaN)
        assertTrue(MolasscaskBlankHost.isBroken(model))
        assertFalse(MolasscaskBlankHost.isRecoverable(model.caseCode))
    }
}
