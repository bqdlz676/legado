package io.legado.app.core.host.stackwoodstep

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 焖烧分阶测试：覆盖五阶落档、边界等值归属、异常读数、幂等与统计汇总。
 */
class StepHostTest {

    private val host = StepHost()
    private val stats = StepStats()

    @Test
    fun `常温落入备柴阶`() {
        assertEquals(StepStage.PREP, host.classify(20.0).stage)
    }

    @Test
    fun `边界四十归高阶装窑`() {
        assertEquals(StepStage.LOAD, host.classify(StepBoundary.B1).stage)
    }

    @Test
    fun `三十九仍装备柴`() {
        assertEquals(StepStage.PREP, host.classify(39.9).stage)
    }

    @Test
    fun `边界一百五归高阶点火`() {
        assertEquals(StepStage.IGNITE, host.classify(StepBoundary.B2).stage)
    }

    @Test
    fun `一百四十九仍装窑`() {
        assertEquals(StepStage.LOAD, host.classify(149.9).stage)
    }

    @Test
    fun `边界三百五归高阶焖窑`() {
        assertEquals(StepStage.SMOTHER, host.classify(StepBoundary.B3).stage)
    }

    @Test
    fun `边界五百五归高阶出炭`() {
        assertEquals(StepStage.EXTRACT, host.classify(StepBoundary.B4).stage)
    }

    @Test
    fun `高温段落出炭阶`() {
        assertEquals(StepStage.EXTRACT, host.classify(800.0).stage)
    }

    @Test
    fun `NaN 读数判非数并回备柴`() {
        val result = host.classify(Double.NaN)
        assertEquals(StepCode.ERR_NAN, result.status)
        assertEquals(StepStage.PREP, result.stage)
    }

    @Test
    fun `低于绝对零度判物理越界`() {
        val result = host.classify(-300.0)
        assertEquals(StepCode.ERR_ABS_ZERO, result.status)
    }

    @Test
    fun `批量落阶与单条口径一致`() {
        val batch = host.classifyAll(listOf(20.0, 200.0, 500.0))
        assertEquals(host.classify(20.0).stage, batch[0].stage)
        assertEquals(host.classify(200.0).stage, batch[1].stage)
        assertEquals(host.classify(500.0).stage, batch[2].stage)
    }

    @Test
    fun `距下一阶温差为正`() {
        val result = host.classify(100.0)
        assertTrue(host.gapToNext(result) > 0.0)
    }

    @Test
    fun `出炭阶无下一阶温差为零`() {
        val result = host.classify(600.0)
        assertEquals(0.0, host.gapToNext(result), 1e-9)
    }

    @Test
    fun `边界值可被识别`() {
        assertTrue(host.isOnBoundary(StepBoundary.B2))
        assertFalse(host.isOnBoundary(120.0))
    }

    @Test
    fun `推进程度比较按阶序`() {
        val result = host.classify(400.0)
        assertTrue(host.isAtLeast(result, StepStage.SMOTHER))
        assertFalse(host.isAtLeast(result, StepStage.EXTRACT))
    }

    @Test
    fun `备柴的下一阶是装窑`() {
        val result = host.classify(20.0)
        assertEquals(StepStage.LOAD, host.nextStage(result))
    }

    @Test
    fun `落阶幂等两次同阶`() {
        assertTrue(host.classifyTwice(200.0))
    }

    @Test
    fun `注记串含阶名`() {
        val result = host.classify(200.0)
        assertTrue(host.describe(result).contains(StepStage.IGNITE.label))
    }

    @Test
    fun `空批次统计主阶回备柴`() {
        val tally = stats.tally(emptyList())
        assertEquals(0, tally.total)
        assertEquals(StepStage.PREP, tally.dominant)
    }

    @Test
    fun `各阶计数与占比可算`() {
        val results = host.classifyAll(listOf(20.0, 100.0, 200.0, 400.0, 600.0))
        val tally = stats.tally(results)
        assertEquals(5, tally.validCount)
        assertEquals(1, tally.counts[StepStage.SMOTHER])
        assertTrue(tally.distribution[StepStage.EXTRACT]!! in 0.0..1.0)
    }

    @Test
    fun `阶间推移次数统计`() {
        val results = host.classifyAll(listOf(20.0, 200.0, 200.0, 600.0))
        assertEquals(2, stats.tally(results).transitions)
    }

    @Test
    fun `温度区间取最低最高`() {
        val results = host.classifyAll(listOf(20.0, 400.0))
        val (min, max) = stats.temperatureRange(results)
        assertEquals(20.0, min, 1e-9)
        assertEquals(400.0, max, 1e-9)
    }

    @Test
    fun `异常结果字段齐全`() {
        val result = host.classify(Double.NaN)
        assertNotNull(result.message)
        assertNotNull(result.tierLabel)
    }
}
