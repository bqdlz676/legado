package io.legado.app.core.host.umbribarchordstep

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 分阶测试：五档落阶 / 边界等值归属 / 非法入参 / 幂等 / 空态 / 单调性。
 */
class UmbribarchordstepHostTest {

    private val host = UmbribarchordstepHost()

    @Test
    fun `密骨小间距落入削骨第一阶`() {
        val result = host.compute(StepInput(0.10, 24))
        assertTrue(result.ok)
        assertEquals(1, result.stageIndex)
        assertEquals("削骨", result.stageName)
    }

    @Test
    fun `较密间距落入钻孔第二阶`() {
        val result = host.compute(StepInput(0.10, 12))
        assertTrue(result.ok)
        assertEquals(2, result.stageIndex)
        assertEquals("钻孔", result.stageName)
    }

    @Test
    fun `中等间距落入穿线第三阶`() {
        val result = host.compute(StepInput(0.10, 8))
        assertTrue(result.ok)
        assertEquals(3, result.stageIndex)
        assertEquals("穿线", result.stageName)
    }

    @Test
    fun `较疏间距落入糊纸第四阶`() {
        val result = host.compute(StepInput(0.10, 6))
        assertTrue(result.ok)
        assertEquals(4, result.stageIndex)
        assertEquals("糊纸", result.stageName)
    }

    @Test
    fun `最疏间距落入刷油第五阶`() {
        val result = host.compute(StepInput(0.10, 4))
        assertTrue(result.ok)
        assertEquals(5, result.stageIndex)
        assertEquals("刷油", result.stageName)
    }

    @Test
    fun `边界 0_030 等值归低阶削骨`() {
        assertEquals(1, host.classify(StepSpec.BOUNDARY_1))
    }

    @Test
    fun `边界 0_060 等值归低阶钻孔`() {
        assertEquals(2, host.classify(StepSpec.BOUNDARY_2))
    }

    @Test
    fun `边界 0_100 等值归低阶穿线`() {
        assertEquals(3, host.classify(StepSpec.BOUNDARY_3))
    }

    @Test
    fun `边界 0_150 等值归低阶糊纸`() {
        assertEquals(4, host.classify(StepSpec.BOUNDARY_4))
    }

    @Test
    fun `超过边界 4 的间距落刷油`() {
        assertEquals(5, host.classify(StepSpec.BOUNDARY_4 + 1e-9))
    }

    @Test
    fun `零半径拒绝且不抛异常`() {
        val result = host.compute(StepInput(0.0, 8))
        assertFalse(result.ok)
        assertEquals(StepErrorCode.RADIUS_INVALID, result.code)
    }

    @Test
    fun `半径 NaN 拒绝且不抛异常`() {
        val result = host.compute(StepInput(Double.NaN, 8))
        assertFalse(result.ok)
        assertEquals(StepErrorCode.NAN_INPUT, result.code)
    }

    @Test
    fun `骨数越界拒绝`() {
        val result = host.compute(StepInput(0.10, 3))
        assertFalse(result.ok)
        assertEquals(StepErrorCode.RIBS_INVALID, result.code)
    }

    @Test
    fun `幂等：同一输入两次分阶结果相等`() {
        val input = StepInput(0.10, 10)
        assertEquals(host.compute(input), host.compute(input))
    }

    @Test
    fun `骨数越多间距越小（单调性）`() {
        val sparse = host.spacing(0.10, 6)
        val dense = host.spacing(0.10, 18)
        assertTrue(dense < sparse)
    }

    @Test
    fun `空态统计五阶全零`() {
        val stats = StepStats.Empty
        assertEquals(0, stats.samples)
        assertEquals(0, stats.okCount)
        assertEquals(0, stats.countOf(3))
        assertEquals(5, stats.perStage.size)
    }

    @Test
    fun `累计统计把成功样本计入对应阶`() {
        val result = host.compute(StepInput(0.10, 12))
        val sample = host.toSample(result)
        val stats = host.record(StepStats.Empty, sample)
        assertEquals(1, stats.samples)
        assertEquals(1, stats.okCount)
        assertEquals(1, stats.countOf(2))
    }

    @Test
    fun `失败样本只计失败不计入落阶`() {
        val result = host.compute(StepInput(-0.10, 12))
        val sample = host.toSample(result)
        val stats = host.record(StepStats.Empty, sample)
        assertEquals(1, stats.samples)
        assertEquals(1, stats.failCount)
        assertEquals(0, stats.okCount)
    }
}
