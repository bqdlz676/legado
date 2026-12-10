package io.legado.app.core.host.bracingpoststep

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 髹弦分阶测试：五阶界内落阶、四档上界归低阶、非法入参错误码、空态与幂等各有覆盖。
 * 边界归属写死：上界闭区间归低一阶，理由见枚举注释，避免同一工件两档重复计数。
 */
class BracingpostStepHostTest {

    private val host = BracingpostStepHost()

    private fun resultOf(state: BracingpostStepState): BracingpostStepResult? = when (state) {
        is BracingpostStepState.Ready -> state.result
        is BracingpostStepState.Degraded -> state.result
        is BracingpostStepState.Empty -> null
        is BracingpostStepState.Failed -> null
    }

    @Test
    fun `择材阶落界内`() {
        val result = resultOf(host.classify(0.1))!!
        assertEquals(BracingStep.SELECT_MATERIAL, result.step)
        assertTrue(result.isOk)
        assertFalse(result.isBoundary)
    }

    @Test
    fun `掏槽阶落界内`() {
        val result = resultOf(host.classify(0.4))!!
        assertEquals(BracingStep.HOLLOW, result.step)
    }

    @Test
    fun `合琴阶落界内`() {
        val result = resultOf(host.classify(0.9))!!
        assertEquals(BracingStep.JOIN, result.step)
    }

    @Test
    fun `髹漆阶落界内`() {
        val result = resultOf(host.classify(1.5))!!
        assertEquals(BracingStep.LACQUER, result.step)
    }

    @Test
    fun `上弦阶落界内`() {
        val result = resultOf(host.classify(3.0))!!
        assertEquals(BracingStep.STRING, result.step)
    }

    @Test
    fun `上界0点2归低阶择材并抵界`() {
        val state = host.classify(0.2)
        assertTrue(state is BracingpostStepState.Degraded)
        val result = resultOf(state)!!
        assertEquals(BracingStep.SELECT_MATERIAL, result.step)
        assertTrue(result.isBoundary)
    }

    @Test
    fun `上界0点6归低阶掏槽`() {
        val result = resultOf(host.classify(0.6))!!
        assertEquals(BracingStep.HOLLOW, result.step)
        assertTrue(result.isBoundary)
    }

    @Test
    fun `上界1点2归低阶合琴`() {
        val result = resultOf(host.classify(1.2))!!
        assertEquals(BracingStep.JOIN, result.step)
    }

    @Test
    fun `上界2点0归低阶髹漆`() {
        val result = resultOf(host.classify(2.0))!!
        assertEquals(BracingStep.LACQUER, result.step)
    }

    @Test
    fun `非有限值失败码2001`() {
        val state = host.classify(Double.NaN)
        assertTrue(state is BracingpostStepState.Failed)
        assertEquals(BracingpostStepResult.CODE_NONFINITE, (state as BracingpostStepState.Failed).errorCode)
    }

    @Test
    fun `负厚度失败码2002`() {
        val state = host.classify(-0.1)
        assertEquals(BracingpostStepResult.CODE_NEGATIVE, (state as BracingpostStepState.Failed).errorCode)
    }

    @Test
    fun `同厚度两次落阶结果一致幂等`() {
        val first = host.classify(0.9)
        val second = host.classify(0.9)
        assertEquals(resultOf(first), resultOf(second))
    }

    @Test
    fun `空批统计返回全零快照`() {
        val stats = BracingpostStepStats()
        val snapshot = stats.snapshot()
        assertEquals(0, snapshot.totalCount)
        assertEquals(0.0, snapshot.boundaryRatio, 1e-9)
        assertEquals(BracingpostStepStats.Empty, snapshot)
    }

    @Test
    fun `统计按阶累加标准工时`() {
        val stats = BracingpostStepStats()
        stats.add(resultOf(host.classify(0.4))!!)
        stats.add(resultOf(host.classify(1.5))!!)
        val snapshot = stats.snapshot()
        assertEquals(2, snapshot.validCount)
        assertEquals(32.0, snapshot.totalManHours, 1e-9)
        assertEquals(1, snapshot.hollowCount)
        assertEquals(1, snapshot.lacquerCount)
    }

    @Test
    fun `区间相交返回跨档阶别`() {
        val steps = host.stepsInRange(0.3, 0.8)
        assertEquals(listOf(BracingStep.HOLLOW, BracingStep.JOIN), steps)
    }

    @Test
    fun `有效性判定与码值反查`() {
        assertTrue(host.isValid(0.1))
        assertFalse(host.isValid(-0.1))
        assertFalse(host.isValid(Double.NaN))
        assertTrue(host.isValid(3.0))
        assertEquals("掏槽", host.labelOf("hollow"))
        assertEquals(1, host.orderOf("hollow"))
        assertEquals("", host.labelOf("nope"))
        assertEquals(-1, host.orderOf("nope"))
    }

    @Test
    fun `中值厚度与有限界点清单`() {
        assertEquals(0.1, host.midpoint(BracingStep.SELECT_MATERIAL), 1e-9)
        assertEquals(2.0, host.midpoint(BracingStep.STRING), 1e-9)
        assertEquals(listOf(0.2, 0.6, 1.2, 2.0), host.boundaryPoints())
    }

    @Test
    fun `前后阶递进与边界回退自身`() {
        assertEquals(BracingStep.JOIN, host.nextStep(BracingStep.HOLLOW))
        assertEquals(BracingStep.STRING, host.nextStep(BracingStep.STRING))
        assertEquals(BracingStep.HOLLOW, host.previousStep(BracingStep.JOIN))
        assertEquals(BracingStep.SELECT_MATERIAL, host.previousStep(BracingStep.SELECT_MATERIAL))
    }

    @Test
    fun `批量落阶按阶计数与对照先后`() {
        val results = host.classifyAll(listOf(0.1, 0.4, 3.0))
        assertEquals(
            listOf(BracingStep.SELECT_MATERIAL, BracingStep.HOLLOW, BracingStep.STRING),
            results.map { it.step }
        )
        val counts = host.countByStep(results)
        assertEquals(1, counts[BracingStep.SELECT_MATERIAL])
        assertEquals(1, counts[BracingStep.HOLLOW])
        assertEquals(1, counts[BracingStep.STRING])

        val left = resultOf(host.classify(0.4))!!
        val right = resultOf(host.classify(0.9))!!
        val cmp = host.compareByStep(left, right)
        assertEquals("left", cmp.earlierId)
        assertTrue(host.describe(left).startsWith("掏槽阶"))
    }
}
