package io.legado.app.core.host.charcoalkilnform

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 窑体形制推算测试：覆盖正常、边界、非法入参、幂等、空态与统计汇总。
 */
class FormHostTest {

    private val host = FormHost()
    private val stats = FormStats()

    @Test
    fun `正常窑次推算成功`() {
        val result = host.evaluate(FormInput(2.0, 1.5, 800.0))
        assertEquals(FormCode.OK, result.status)
        assertTrue(result.valid)
        assertTrue(result.volumeM3 > 0.0)
    }

    @Test
    fun `出炭量按成炭率折算`() {
        val result = host.evaluate(FormInput(2.0, 1.5, 800.0))
        assertEquals(800.0 * FormConstant.CARBON_RATE, result.charcoalKg, 1e-6)
    }

    @Test
    fun `封土量为正`() {
        val result = host.evaluate(FormInput(2.0, 1.5, 800.0))
        assertTrue(result.sealingEarthKg > 0.0)
    }

    @Test
    fun `装填比落在零到一之间`() {
        val result = host.evaluate(FormInput(2.0, 1.5, 800.0))
        assertTrue(result.fillRatio >= 0.0)
        assertTrue(result.fillRatio <= 1.0)
    }

    @Test
    fun `窑径为零判非法`() {
        val result = host.evaluate(FormInput(0.0, 1.5, 800.0))
        assertEquals(FormCode.ERR_DIAMETER, result.status)
        assertFalse(result.valid)
    }

    @Test
    fun `窑径为负判非法`() {
        val result = host.evaluate(FormInput(-1.0, 1.5, 800.0))
        assertEquals(FormCode.ERR_DIAMETER, result.status)
    }

    @Test
    fun `窑径超上限判非法`() {
        val result = host.evaluate(FormInput(99.0, 1.5, 800.0))
        assertEquals(FormCode.ERR_DIAMETER, result.status)
    }

    @Test
    fun `窑高为零判非法`() {
        val result = host.evaluate(FormInput(2.0, 0.0, 800.0))
        assertEquals(FormCode.ERR_HEIGHT, result.status)
    }

    @Test
    fun `窑高为负判非法`() {
        val result = host.evaluate(FormInput(2.0, -2.0, 800.0))
        assertEquals(FormCode.ERR_HEIGHT, result.status)
    }

    @Test
    fun `装柴量为负判非法`() {
        val result = host.evaluate(FormInput(2.0, 1.5, -50.0))
        assertEquals(FormCode.ERR_WOOD, result.status)
    }

    @Test
    fun `装柴量为 NaN 判非数`() {
        val result = host.evaluate(FormInput(2.0, 1.5, Double.NaN))
        assertEquals(FormCode.ERR_NAN, result.status)
    }

    @Test
    fun `窑径为 NaN 判非数`() {
        val result = host.evaluate(FormInput(Double.NaN, 1.5, 800.0))
        assertEquals(FormCode.ERR_NAN, result.status)
    }

    @Test
    fun `装柴超窑容判超载`() {
        val result = host.evaluate(FormInput(1.0, 0.5, 5000.0))
        assertEquals(FormCode.ERR_OVERLOAD, result.status)
        assertTrue(result.fillRatio > 1.0)
    }

    @Test
    fun `容量预估对正径高为正`() {
        assertTrue(host.capacityOf(2.0, 1.5) > 0.0)
        assertEquals(0.0, host.capacityOf(0.0, 1.5), 1e-9)
    }

    @Test
    fun `复检码与主入口一致`() {
        val input = FormInput(2.0, 1.5, 800.0)
        assertEquals(host.evaluate(input).status, host.inspect(input))
    }

    @Test
    fun `负柴折算出炭为零`() {
        assertEquals(0.0, host.rateOf(-10.0), 1e-9)
    }

    @Test
    fun `推算幂等两次结果一致`() {
        val input = FormInput(2.0, 1.5, 800.0)
        assertEquals(host.evaluate(input), host.evaluate(input))
    }

    @Test
    fun `空批次统计返回全零`() {
        val summary = stats.summarize(emptyList())
        assertEquals(0, summary.batchCount)
        assertEquals(0, summary.validCount)
        assertEquals(0.0, summary.totalCharcoalKg, 1e-9)
    }

    @Test
    fun `有效占比与超载占比可算`() {
        val results = listOf(
            host.evaluate(FormInput(2.0, 1.5, 800.0)),
            host.evaluate(FormInput(1.0, 0.5, 5000.0)),
        )
        assertTrue(stats.validRatio(results) > 0.0)
        assertTrue(stats.overloadRatio(results) > 0.0)
    }

    @Test
    fun `越界结果字段齐全无空值`() {
        val result = host.evaluate(FormInput(0.0, 0.0, -1.0))
        assertNotNull(result.message)
        assertNotNull(result)
    }

    @Test
    fun `单位容积封土用量为正`() {
        val results = listOf(host.evaluate(FormInput(2.0, 1.5, 800.0)))
        assertTrue(stats.earthPerVolume(results) > 0.0)
    }

    @Test
    fun `装填比最差值不大于正常窑次`() {
        val results = listOf(host.evaluate(FormInput(2.0, 1.5, 800.0)))
        assertTrue(stats.worstFill(results) <= 1.0)
    }
}
