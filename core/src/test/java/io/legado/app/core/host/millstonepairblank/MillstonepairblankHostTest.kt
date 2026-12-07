package io.legado.app.core.host.millstonepairblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 兜底宿主测试：六档各有专测，另覆盖优先级、幂等、空态；断言落到类别与安全值。
 */
class MillstonepairblankHostTest {

    private fun host() = MillstonepairblankHost(0L)

    private fun outcome(result: BlankResult): BlankOutcome =
        (result as BlankResult.Handled).outcome

    @Test
    fun `空水轮归 EmptyWheel`() {
        val result = host().resolve(2.0, 3.0, 0.0)
        assertEquals(BlankKind.EmptyWheel, outcome(result).kind)
    }

    @Test
    fun `零轮径归 ZeroDiameter`() {
        val result = host().resolve(0.0, 3.0, 0.5)
        assertEquals(BlankKind.ZeroDiameter, outcome(result).kind)
    }

    @Test
    fun `负水头归 NegativeHead`() {
        val result = host().resolve(2.0, -1.0, 0.5)
        assertEquals(BlankKind.NegativeHead, outcome(result).kind)
    }

    @Test
    fun `全 NaN 归 AllNaN`() {
        val result = host().resolve(Double.NaN, Double.NaN, Double.NaN)
        assertEquals(BlankKind.AllNaN, outcome(result).kind)
    }

    @Test
    fun `极巨归 Overflow`() {
        val result = host().resolve(2.0, 99.0, 0.5)
        assertEquals(BlankKind.Overflow, outcome(result).kind)
    }

    @Test
    fun `极微归 Underflow`() {
        val result = host().resolve(0.01, 3.0, 0.5)
        assertEquals(BlankKind.Underflow, outcome(result).kind)
    }

    @Test
    fun `兜底对象确定不为空`() {
        val result = host().resolve(2.0, 3.0, 0.0)
        assertTrue(outcome(result).note.isNotEmpty())
    }

    @Test
    fun `安全推算值全为零`() {
        val result = host().resolve(0.0, -1.0, Double.NaN)
        val blank = outcome(result)
        assertEquals(0.0, blank.safeRpm, 1e-9)
        assertEquals(0.0, blank.safePowerWatts, 1e-9)
        assertEquals(0.0, blank.safeDailyFlourKg, 1e-9)
    }

    @Test
    fun `专法空水轮类别一致`() {
        assertEquals(BlankKind.EmptyWheel, host().fallbackEmptyWheel(2.0, 3.0).kind)
    }

    @Test
    fun `专法零轮径类别一致`() {
        assertEquals(BlankKind.ZeroDiameter, host().fallbackZeroDiameter(3.0, 0.5).kind)
    }

    @Test
    fun `专法负水头类别一致`() {
        assertEquals(BlankKind.NegativeHead, host().fallbackNegativeHead(2.0, 0.5).kind)
    }

    @Test
    fun `专法全 NaN 类别一致`() {
        assertEquals(BlankKind.AllNaN, host().fallbackAllNaN().kind)
    }

    @Test
    fun `专法极巨类别一致`() {
        assertEquals(BlankKind.Overflow, host().fallbackOverflow(2.0, 99.0, 0.5).kind)
    }

    @Test
    fun `专法极微类别一致`() {
        assertEquals(BlankKind.Underflow, host().fallbackUnderflow(0.01, 3.0, 0.5).kind)
    }

    @Test
    fun `NaN 优先于零值命中`() {
        val result = host().resolve(Double.NaN, 0.0, 0.0)
        assertEquals(BlankKind.AllNaN, outcome(result).kind)
    }

    @Test
    fun `同参两次兜底幂等`() {
        val h = host()
        val first = outcome(h.resolve(2.0, -1.0, 0.5))
        val second = outcome(h.resolve(2.0, -1.0, 0.5))
        assertEquals(first.kind, second.kind)
        assertEquals(first.note, second.note)
    }

    @Test
    fun `重置后状态回空且统计回基线`() {
        val h = host()
        h.resolve(2.0, -1.0, 0.5)
        h.reset()
        assertTrue(h.state() is BlankState.Idle)
        assertEquals(BlankStats.Empty.outcomeCount, h.stats().outcomeCount)
    }

    @Test
    fun `分发后统计记一次命中`() {
        val h = host()
        h.resolve(2.0, 99.0, 0.5)
        assertEquals(1, h.stats().outcomeCount)
        assertEquals(1, h.stats().overflowCount)
    }

    @Test
    fun `空态统计视为全正常`() {
        assertTrue(host().stats().allNominal())
    }

    @Test
    fun `正常入参归 Nominal`() {
        val result = host().resolve(2.0, 3.0, 0.5)
        assertEquals(BlankKind.Nominal, outcome(result).kind)
    }

    @Test
    fun `批量分发逐条出兜底对象`() {
        val h = host()
        val results = h.resolveAll(
            listOf(
                BlankRequest(2.0, 99.0, 0.5),
                BlankRequest(0.01, 3.0, 0.5),
                BlankRequest(2.0, 3.0, 0.5)
            )
        )
        assertEquals(3, results.size)
        assertEquals(2, h.stats().fallbackCount())
    }

    @Test
    fun `兜底命中率按命中数折算`() {
        val h = host()
        h.resolveAll(
            listOf(
                BlankRequest(2.0, 99.0, 0.5),
                BlankRequest(2.0, 3.0, 0.5)
            )
        )
        assertEquals(0.5, h.stats().fallbackRate(), 1e-9)
    }
}
