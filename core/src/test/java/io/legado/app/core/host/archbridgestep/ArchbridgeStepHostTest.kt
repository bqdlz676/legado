package io.legado.app.core.host.archbridgestep

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 跨度分阶宿主测试：覆盖五阶落位、四道边界等值归属、非法入参、幂等与量级边界。
 * 等值归属口径：边界值归高阶，比较符号在宿主处写死。
 */
class ArchbridgeStepHostTest {

    private val host = ArchbridgeStepHost

    @Test
    fun `十跨落入小跨阶`() {
        val result = host.classify(10.0)
        assertEquals(ArchbridgeStepResult.OK, result.code)
        assertEquals(0, result.stepIndex)
        assertEquals("小跨", result.label)
    }

    @Test
    fun `三十跨落入中跨阶`() {
        val result = host.classify(30.0)
        assertEquals(1, result.stepIndex)
        assertEquals("中跨", result.label)
    }

    @Test
    fun `八十跨落入大跨阶`() {
        val result = host.classify(80.0)
        assertEquals(2, result.stepIndex)
        assertEquals("大跨", result.label)
    }

    @Test
    fun `两百跨落入巨跨阶`() {
        val result = host.classify(200.0)
        assertEquals(3, result.stepIndex)
        assertEquals("巨跨", result.label)
    }

    @Test
    fun `四百跨落入特跨阶`() {
        val result = host.classify(400.0)
        assertEquals(4, result.stepIndex)
        assertEquals("特跨", result.label)
    }

    @Test
    fun `边界二十米归属中跨`() {
        val result = host.classify(20.0)
        assertEquals(1, result.stepIndex)
    }

    @Test
    fun `边界五十米归属大跨`() {
        val result = host.classify(50.0)
        assertEquals(2, result.stepIndex)
    }

    @Test
    fun `边界一百二十米归属巨跨`() {
        val result = host.classify(120.0)
        assertEquals(3, result.stepIndex)
    }

    @Test
    fun `边界三百米归属特跨`() {
        val result = host.classify(300.0)
        assertEquals(4, result.stepIndex)
    }

    @Test
    fun `十九点九九九米仍属小跨`() {
        val result = host.classify(19.999)
        assertEquals(0, result.stepIndex)
    }

    @Test
    fun `跨径为 NaN 返回非有限错误码`() {
        val result = host.classify(Double.NaN)
        assertEquals(ArchbridgeStepResult.ERR_NONFINITE, result.code)
        assertEquals(-1, result.stepIndex)
    }

    @Test
    fun `跨径为负返回负值错误码`() {
        val result = host.classify(-8.0)
        assertEquals(ArchbridgeStepResult.ERR_NEGATIVE, result.code)
    }

    @Test
    fun `零跨径落入小跨阶`() {
        val result = host.classify(0.0)
        assertEquals(0, result.stepIndex)
    }

    @Test
    fun `同批重复落阶结果一致满足幂等`() {
        val first = host.classify(88.0)
        val second = host.classify(88.0)
        assertEquals(first.stepIndex, second.stepIndex)
        assertEquals(first.label, second.label)
    }

    @Test
    fun `极大有限跨径落入特跨阶`() {
        val result = host.classify(5000.0)
        assertEquals(4, result.stepIndex)
        assertTrue(result.upperBound.isInfinite())
    }

    @Test
    fun `极微小跨径落入小跨阶`() {
        val result = host.classify(1e-6)
        assertEquals(0, result.stepIndex)
    }
}
