package io.legado.app.core.host.sicklestep

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * 耕作五阶落阶测试：覆盖五阶正常值、边界等值归属、非法指数、幂等与空态汇总。
 * 等值归属口径：边界值归高阶，100 整归破土。
 */
class SickleStepHostTest {

    private val host = SickleStepHost()
    private val stats = SickleStepStats()

    @Test
    fun `指数零归入浅耙`() {
        val result = host.classify(0.0)
        assertEquals(SickleStepLevel.SHALLOW_RAKE, result.level)
    }

    @Test
    fun `指数十归入浅耙`() {
        val result = host.classify(10.0)
        assertEquals(SickleStepLevel.SHALLOW_RAKE, result.level)
    }

    @Test
    fun `指数十九点九九仍归浅耙`() {
        val result = host.classify(19.99)
        assertEquals(SickleStepLevel.SHALLOW_RAKE, result.level)
    }

    @Test
    fun `等值二十归中耕不归浅耙`() {
        val result = host.classify(20.0)
        assertEquals(SickleStepLevel.MID_HOE, result.level)
    }

    @Test
    fun `等值四十归深翻`() {
        val result = host.classify(40.0)
        assertEquals(SickleStepLevel.DEEP_TURN, result.level)
    }

    @Test
    fun `等值六十归重犁`() {
        val result = host.classify(60.0)
        assertEquals(SickleStepLevel.HEAVY_PLOW, result.level)
    }

    @Test
    fun `等值八十归破土`() {
        val result = host.classify(80.0)
        assertEquals(SickleStepLevel.BREAK_SOIL, result.level)
    }

    @Test
    fun `指数一百闭区间归破土`() {
        val result = host.classify(100.0)
        assertEquals(SickleStepLevel.BREAK_SOIL, result.level)
    }

    @Test
    fun `指数 NaN 返回非有限错误码`() {
        val result = host.classify(Double.NaN)
        assertEquals(SickleStepError.ERR_NAN, result.errorCode)
        assertNull(result.level)
    }

    @Test
    fun `指数为负返回低限错误码`() {
        val result = host.classify(-1.0)
        assertEquals(SickleStepError.ERR_LOW, result.errorCode)
    }

    @Test
    fun `指数超一百返回高限错误码`() {
        val result = host.classify(101.0)
        assertEquals(SickleStepError.ERR_HIGH, result.errorCode)
    }

    @Test
    fun `同一指数两次落阶一致（幂等）`() {
        val first = host.classify(55.0)
        val second = host.classify(55.0)
        assertEquals(first.level, second.level)
        assertEquals(first.label, second.label)
    }

    @Test
    fun `五阶标签均非空`() {
        SickleStepLevel.values().forEach { level ->
            assertTrue(level.label.isNotBlank())
        }
    }

    @Test
    fun `边界表含五档`() {
        assertEquals(5, host.boundaries().size)
    }

    @Test
    fun `空清单汇总返回零值确定对象`() {
        val summary = stats.summarize(emptyList())
        assertEquals(0, summary.total)
        assertEquals(0, summary.valid)
        assertEquals(0.0, summary.meanIntensity, 1.0e-9)
        assertNull(summary.strongestLevel)
    }

    @Test
    fun `批量落阶条数与入参一致`() {
        val results = host.classifyAll(listOf(10.0, 30.0, 50.0, 70.0, 90.0))
        assertEquals(5, results.size)
        assertTrue(results.all { it.isOk() })
    }

    @Test
    fun `量程预检区分合法与失实`() {
        assertTrue(host.isValid(50.0))
        assertTrue(!host.isValid(-1.0))
        assertTrue(!host.isValid(150.0))
    }
}
