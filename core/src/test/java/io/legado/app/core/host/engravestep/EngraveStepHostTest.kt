package io.legado.app.core.host.engravestep

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 残泐阶判定测试：五阶区间、四条边界等值归属、非法入参、边界表、
 * 幂等性、空态统计与相邻阶判断。
 */
class EngraveStepHostTest {

    private val host = EngraveStepHost()
    private val aggregator = EngraveStepStatsAggregator()

    @Test
    fun `高可读率落完阶`() {
        assertEquals(EngraveStep.INTACT, host.classify(0.98).step)
    }

    @Test
    fun `可读率零点八五落微泐阶`() {
        assertEquals(EngraveStep.SLIGHT, host.classify(0.85).step)
    }

    @Test
    fun `可读率零点七落半泐阶`() {
        assertEquals(EngraveStep.HALF, host.classify(0.70).step)
    }

    @Test
    fun `可读率零点四五落重泐阶`() {
        assertEquals(EngraveStep.SEVERE, host.classify(0.45).step)
    }

    @Test
    fun `可读率零点一落漫漶阶`() {
        assertEquals(EngraveStep.FADED, host.classify(0.10).step)
    }

    @Test
    fun `边界零点九五归属完阶`() {
        val result = host.classify(0.95)
        assertEquals(EngraveStep.INTACT, result.step)
        assertTrue(result.tieNote.startsWith("边界值"))
    }

    @Test
    fun `边界零点八零归属微泐阶`() {
        assertEquals(EngraveStep.SLIGHT, host.classify(0.80).step)
    }

    @Test
    fun `边界零点六零归属半泐阶`() {
        assertEquals(EngraveStep.HALF, host.classify(0.60).step)
    }

    @Test
    fun `边界零点三零归属重泐阶`() {
        assertEquals(EngraveStep.SEVERE, host.classify(0.30).step)
    }

    @Test
    fun `可读率大于一返回未定阶`() {
        val result = host.classify(1.2)
        assertEquals(EngraveStep.UNKNOWN, result.step)
        assertFalse(result.readable)
    }

    @Test
    fun `可读率为负返回未定阶`() {
        assertEquals(EngraveStep.UNKNOWN, host.classify(-0.1).step)
    }

    @Test
    fun `可读率为 NaN 返回未定阶`() {
        val result = host.classify(Double.NaN)
        assertEquals(EngraveStep.UNKNOWN, result.step)
        assertFalse(result.readable)
    }

    @Test
    fun `边界表固定五阶`() {
        val table = host.boundaryTable()
        assertEquals(5, table.size)
        assertEquals(EngraveStep.INTACT, table.first())
        assertEquals(EngraveStep.FADED, table.last())
    }

    @Test
    fun `同一可读率两次落阶一致幂等`() {
        assertEquals(host.classify(0.72), host.classify(0.72))
    }

    @Test
    fun `空批次统计返回零值不崩`() {
        val stats = aggregator.summarize(emptyList())
        assertEquals(0, stats.total)
        assertEquals(EngraveStep.UNKNOWN, stats.dominant)
        assertEquals(0.0, stats.meanRate, 1e-9)
    }

    @Test
    fun `批量分布统计主导阶正确`() {
        val results = host.classifyAll(
            listOf(
                EngraveStepSample(0.9),
                EngraveStepSample(0.85),
                EngraveStepSample(0.82)
            )
        )
        val stats = aggregator.summarize(results)
        assertEquals(3, stats.knownCount)
        assertEquals(EngraveStep.SLIGHT, stats.dominant)
    }

    @Test
    fun `相邻阶相隔不超过一阶`() {
        assertTrue(host.isAdjacent(EngraveStep.INTACT, EngraveStep.SLIGHT))
        assertFalse(host.isAdjacent(EngraveStep.INTACT, EngraveStep.SEVERE))
        assertEquals(2, host.stepDistance(EngraveStep.INTACT, EngraveStep.HALF))
    }
}
