package io.legado.app.core.host.throwshapestep

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 成形分阶测试（throwshapestep）。
 * 覆盖五阶落点、四档边界归属、非法入参、幂等、空态与分布统计。
 */
class ThrowshapeStepHostTest {

    @Test
    fun `厚胎 10 毫米落揉泥阶`() {
        val out = ThrowshapeStepHost.classify(10.0)
        assertTrue(out.isValid)
        assertEquals(StepStage.KNEAD, out.stage)
        assertEquals(0, out.bandIndex)
    }

    @Test
    fun `中厚胎 6 毫米落拉坯阶`() {
        val out = ThrowshapeStepHost.classify(6.0)
        assertEquals(StepStage.THROW, out.stage)
    }

    @Test
    fun `3 到 5 之间落修足阶`() {
        val out = ThrowshapeStepHost.classify(4.0)
        assertEquals(StepStage.TRIM, out.stage)
    }

    @Test
    fun `1 点 5 到 3 之间落开孔阶`() {
        val out = ThrowshapeStepHost.classify(2.0)
        assertEquals(StepStage.PIERCE, out.stage)
    }

    @Test
    fun `薄胎 1 毫米落素烧阶`() {
        val out = ThrowshapeStepHost.classify(1.0)
        assertEquals(StepStage.BISCUIT, out.stage)
    }

    @Test
    fun `边界 8 点 0 归揉泥左闭`() {
        val out = ThrowshapeStepHost.classify(ThrowshapeStepHost.BOUND_B4)
        assertEquals(StepStage.KNEAD, out.stage)
    }

    @Test
    fun `边界 5 点 0 归拉坯左闭`() {
        val out = ThrowshapeStepHost.classify(ThrowshapeStepHost.BOUND_B3)
        assertEquals(StepStage.THROW, out.stage)
    }

    @Test
    fun `边界 3 点 0 归修足左闭`() {
        val out = ThrowshapeStepHost.classify(ThrowshapeStepHost.BOUND_B2)
        assertEquals(StepStage.TRIM, out.stage)
    }

    @Test
    fun `边界 1 点 5 归开孔左闭`() {
        val out = ThrowshapeStepHost.classify(ThrowshapeStepHost.BOUND_B1)
        assertEquals(StepStage.PIERCE, out.stage)
    }

    @Test
    fun `NaN 壁厚返回非有限错误码且不抛异常`() {
        val out = ThrowshapeStepHost.classify(Double.NaN)
        assertFalse(out.isValid)
        assertEquals(StepErr.INFINITE, out.err)
        assertNull(out.stage)
    }

    @Test
    fun `负壁厚返回负向错误码`() {
        val out = ThrowshapeStepHost.classify(-2.0)
        assertEquals(StepErr.NEGATIVE, out.err)
    }

    @Test
    fun `超上限壁厚返回越上限错误码`() {
        val out = ThrowshapeStepHost.classify(40.0)
        assertEquals(StepErr.OVER_MAX, out.err)
    }

    @Test
    fun `低于下限壁厚返回越下限错误码`() {
        val out = ThrowshapeStepHost.classify(0.1)
        assertEquals(StepErr.UNDER_MIN, out.err)
    }

    @Test
    fun `零壁厚归入越下限而非负向`() {
        val out = ThrowshapeStepHost.classify(0.0)
        assertEquals(StepErr.UNDER_MIN, out.err)
    }

    @Test
    fun `同一壁厚两次落阶一致即幂等`() {
        val a = ThrowshapeStepHost.classify(4.0)
        val b = ThrowshapeStepHost.classify(4.0)
        assertEquals(a.err, b.err)
        assertEquals(a.stage, b.stage)
    }

    @Test
    fun `空批次汇总各项归零`() {
        val stats = ThrowshapeStepStatsKeeper.summarize(emptyList())
        assertEquals(0, stats.total)
        assertEquals(0, stats.invalid)
        assertEquals(0, stats.counts.sum())
    }

    @Test
    fun `混合批次各阶分布计数正确`() {
        val outs = ThrowshapeStepHost.classifyAll(listOf(10.0, 6.0, 4.0, 2.0, 1.0, -1.0))
        val stats = ThrowshapeStepStatsKeeper.summarize(outs)
        assertEquals(6, stats.total)
        assertEquals(1, stats.invalid)
        assertEquals(listOf(1, 1, 1, 1, 1), stats.counts)
    }

    @Test
    fun `有效壁厚均值取有效样`() {
        val outs = ThrowshapeStepHost.classifyAll(listOf(10.0, 2.0, -3.0))
        val stats = ThrowshapeStepStatsKeeper.summarize(outs)
        assertEquals(6.0, stats.avgValidThickness, 1e-9)
        assertEquals(10.0, stats.maxValidThickness, 1e-9)
    }

    @Test
    fun `工序先后顺序固定为五阶`() {
        assertEquals(5, ThrowshapeStepHost.stageOrder().size)
    }
}
