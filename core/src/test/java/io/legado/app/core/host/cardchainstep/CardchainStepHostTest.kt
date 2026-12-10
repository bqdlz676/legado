package io.legado.app.core.host.cardchainstep

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 提花阶段层单测：覆盖五档区间、边界归属、非法分量、幂等与空态。 */
class CardchainStepHostTest {

    private val host = CardchainStepHost()
    private val stats = CardchainStepStats()

    @Test
    fun `低复杂度落入平纹`() {
        val r = host.classify(CardchainStepInput(density = 2.0, colors = 0, repeats = 0))
        assertEquals(CardchainStage.PLAIN.code, r.stageCode)
    }

    @Test
    fun `中低复杂度落入斜纹`() {
        val r = host.classify(CardchainStepInput(density = 7.0, colors = 0, repeats = 0))
        assertEquals(CardchainStage.TWILL.code, r.stageCode)
    }

    @Test
    fun `中段复杂度落入缎纹`() {
        val r = host.classify(CardchainStepInput(density = 12.0, colors = 0, repeats = 0))
        assertEquals(CardchainStage.SATIN.code, r.stageCode)
    }

    @Test
    fun `高复杂度落入提花`() {
        val r = host.classify(CardchainStepInput(density = 20.0, colors = 0, repeats = 0))
        assertEquals(CardchainStage.JACQUARD.code, r.stageCode)
    }

    @Test
    fun `超高复杂度落入多重提花`() {
        val r = host.classify(CardchainStepInput(density = 30.0, colors = 1, repeats = 1))
        assertEquals(CardchainStage.MULTI.code, r.stageCode)
    }

    @Test
    fun `边界2点0归低阶平纹`() {
        val r = host.classify(CardchainStepInput(density = 4.0, colors = 0, repeats = 0))
        assertEquals(CardchainStage.PLAIN.code, r.stageCode)
        assertTrue(r.boundaryHit)
    }

    @Test
    fun `边界5点0归低阶斜纹`() {
        val r = host.classify(CardchainStepInput(density = 10.0, colors = 0, repeats = 0))
        assertEquals(CardchainStage.TWILL.code, r.stageCode)
        assertTrue(r.boundaryHit)
    }

    @Test
    fun `边界8点0归低阶缎纹`() {
        val r = host.classify(CardchainStepInput(density = 16.0, colors = 0, repeats = 0))
        assertEquals(CardchainStage.SATIN.code, r.stageCode)
        assertTrue(r.boundaryHit)
    }

    @Test
    fun `边界12点0归低阶提花`() {
        val r = host.classify(CardchainStepInput(density = 24.0, colors = 0, repeats = 0))
        assertEquals(CardchainStage.JACQUARD.code, r.stageCode)
        assertTrue(r.boundaryHit)
    }

    @Test
    fun `密度 NaN 返回非有限错误码`() {
        val r = host.classify(CardchainStepInput(Double.NaN, 2, 1))
        assertEquals(STEP_ERR_NONFINITE, r.errorCode)
    }

    @Test
    fun `密度无穷大返回非有限错误码`() {
        val r = host.classify(CardchainStepInput(Double.POSITIVE_INFINITY, 2, 1))
        assertEquals(STEP_ERR_NONFINITE, r.errorCode)
    }

    @Test
    fun `色数为负返回输入错误码`() {
        val r = host.classify(CardchainStepInput(5.0, -1, 1))
        assertEquals(STEP_ERR_INPUT, r.errorCode)
    }

    @Test
    fun `同一输入两次落阶结果一致幂等`() {
        val input = CardchainStepInput(9.0, 1, 2)
        assertEquals(host.classify(input), host.classify(input))
    }

    @Test
    fun `空列表阶段汇总不崩溃`() {
        val summary = stats.summarize(emptyList())
        assertEquals(0, summary.totalCount)
        assertEquals(0.0, summary.avgComplexity, 0.0)
    }

    @Test
    fun `边界命中被统计层单独计数`() {
        val boundary = host.classify(CardchainStepInput(4.0, 0, 0))
        val normal = host.classify(CardchainStepInput(7.0, 0, 0))
        val summary = stats.summarize(listOf(boundary, normal))
        assertEquals(1, summary.boundaryHitCount)
    }

    @Test
    fun `阶段代码与中文名一致`() {
        val r = host.classify(CardchainStepInput(20.0, 0, 0))
        assertEquals(CardchainStage.JACQUARD.label, r.stageLabel)
    }

    @Test
    fun `色数越多复杂度越高`() {
        val one = host.classify(CardchainStepInput(0.0, 1, 0))
        val three = host.classify(CardchainStepInput(0.0, 3, 0))
        assertTrue(three.complexity > one.complexity)
    }

    @Test
    fun `汇总把非法落阶单列不计均值`() {
        val good = host.classify(CardchainStepInput(7.0, 0, 0))
        val bad = host.classify(CardchainStepInput(-1.0, 0, 0))
        val summary = stats.summarize(listOf(good, bad))
        assertEquals(2, summary.totalCount)
        assertEquals(1, summary.validCount)
        assertEquals(1, summary.errorCount)
    }

    @Test
    fun `oversize component rejected by code three ways`() {
        assertEquals(STEP_ERR_OVERSIZE, host.classify(CardchainStepInput(101.0, 0, 0)).errorCode)
        assertEquals(STEP_ERR_OVERSIZE, host.classify(CardchainStepInput(0.0, 51, 0)).errorCode)
        assertEquals(STEP_ERR_OVERSIZE, host.classify(CardchainStepInput(0.0, 0, 101)).errorCode)
    }

    @Test
    fun `validate code mirrors classify verdict`() {
        assertEquals(STEP_OK, host.validateCode(CardchainStepInput(5.0, 1, 1)))
        assertEquals(STEP_ERR_INPUT, host.validateCode(CardchainStepInput(5.0, -1, 1)))
    }

    @Test
    fun `classify all preserves order and isolates invalid`() {
        val good = CardchainStepInput(2.0, 0, 0)
        val bad = CardchainStepInput(-1.0, 0, 0)
        val out = host.classifyAll(listOf(good, bad))
        assertEquals(2, out.size)
        assertEquals(STEP_OK, out[0].errorCode)
        assertEquals(STEP_ERR_INPUT, out[1].errorCode)
    }

    @Test
    fun `highest complexity clamps n to valid size`() {
        val high = host.classify(CardchainStepInput(20.0, 0, 0))
        val low = host.classify(CardchainStepInput(2.0, 0, 0))
        assertEquals(1, stats.highestComplexity(listOf(high, low), 1).size)
        assertEquals(2, stats.highestComplexity(listOf(high, low), 99).size)
    }

    @Test
    fun `stage table groups by valid stage code`() {
        val r = host.classify(CardchainStepInput(2.0, 0, 0))
        assertEquals(1, stats.stageTable(listOf(r))[CardchainStage.PLAIN.code])
    }

    @Test
    fun `multi stage next label dash`() {
        val multi = host.classify(CardchainStepInput(30.0, 1, 1))
        assertEquals("—", multi.nextStageLabel)
    }

    @Test
    fun `summary min max track valid complexity`() {
        val low = host.classify(CardchainStepInput(2.0, 0, 0))
        val high = host.classify(CardchainStepInput(20.0, 0, 0))
        val summary = stats.summarize(listOf(low, high))
        assertEquals(low.complexity, summary.minComplexity, 1e-9)
        assertEquals(high.complexity, summary.maxComplexity, 1e-9)
        assertEquals((low.complexity + high.complexity) / 2.0, summary.avgComplexity, 1e-9)
    }
}
