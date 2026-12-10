package io.legado.app.core.host.meteorstep

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * meteorstep 宿主测试。
 * 覆盖：五阶正例、四条边界等值归属、夹取边界、NaN/无穷非法入参、批量与统计幂等。
 */
class MeteorStepHostTest {

    private val host = MeteorStepHost()
    private val stats = MeteorStepStatsCalculator()

    @Test
    fun `亮度零归入暗阶`() {
        val state = host.classify(0.0)
        val level = (state as MeteorStepState.Classified).level
        assertEquals(0, level.id)
        assertEquals("暗", level.label)
    }

    @Test
    fun `边界零点一五等值归入微阶`() {
        val state = host.classify(0.15)
        assertEquals(1, (state as MeteorStepState.Classified).level.id)
    }

    @Test
    fun `边界零点三五等值归入明阶`() {
        val state = host.classify(0.35)
        assertEquals(2, (state as MeteorStepState.Classified).level.id)
    }

    @Test
    fun `边界零点六零等值归入亮阶`() {
        val state = host.classify(0.60)
        assertEquals(3, (state as MeteorStepState.Classified).level.id)
    }

    @Test
    fun `边界零点八五等值归入耀阶`() {
        val state = host.classify(0.85)
        assertEquals(4, (state as MeteorStepState.Classified).level.id)
    }

    @Test
    fun `亮度一归入耀阶`() {
        val state = host.classify(1.0)
        assertEquals(4, (state as MeteorStepState.Classified).level.id)
    }

    @Test
    fun `负亮度夹取后归入暗阶`() {
        val state = host.classify(-0.2)
        assertEquals(0, (state as MeteorStepState.Classified).level.id)
    }

    @Test
    fun `超一亮度夹取后归入耀阶`() {
        val state = host.classify(1.7)
        assertEquals(4, (state as MeteorStepState.Classified).level.id)
    }

    @Test
    fun `NaN 返回 Unknown`() {
        assertTrue(host.classify(Double.NaN) is MeteorStepState.Unknown)
    }

    @Test
    fun `无穷值返回 Unknown`() {
        assertTrue(host.classify(Double.POSITIVE_INFINITY) is MeteorStepState.Unknown)
    }

    @Test
    fun `阶位区间上下界与边界一致`() {
        val level = host.levelBounds(2)
        assertEquals(0.35, level.lowerBound, 1.0e-9)
        assertEquals(0.60, level.upperBound, 1.0e-9)
    }

    @Test
    fun `批量落阶保持入参顺序`() {
        val states = host.classifyBatch(listOf(0.0, 0.5, 1.0))
        assertEquals(0, (states[0] as MeteorStepState.Classified).level.id)
        assertEquals(2, (states[1] as MeteorStepState.Classified).level.id)
        assertEquals(4, (states[2] as MeteorStepState.Classified).level.id)
    }

    @Test
    fun `紧邻边界下方仍归低一阶`() {
        val below = host.classify(0.3499)
        assertEquals(1, (below as MeteorStepState.Classified).level.id)
        val equal = host.classify(0.35)
        assertEquals(2, (equal as MeteorStepState.Classified).level.id)
    }

    @Test
    fun `统计直方图计数与主导阶一致`() {
        val states = host.classifyBatch(listOf(0.1, 0.2, 0.5, 0.9, 0.95))
        val snapshot = stats.summarize(states)
        assertEquals(5, snapshot.classifiedCount)
        assertEquals(4, snapshot.dominantLevelId)
        assertEquals(2, snapshot.levelCounts[4])
    }

    @Test
    fun `均值阶位按阶序平均`() {
        val states = host.classifyBatch(listOf(0.0, 1.0))
        val snapshot = stats.summarize(states)
        assertEquals(2.0, snapshot.meanLevel, 1.0e-9)
    }

    @Test
    fun `重复落阶结果幂等`() {
        val first = host.classify(0.66) as MeteorStepState.Classified
        val second = host.classify(0.66) as MeteorStepState.Classified
        assertEquals(first.level.id, second.level.id)
        assertEquals(first.level.label, second.level.label)
    }

    @Test
    fun `未知值计入 Unknown 且覆盖率先降`() {
        val states = host.classifyBatch(listOf(0.2, Double.NaN, 0.8))
        val snapshot = stats.summarize(states)
        assertEquals(1, snapshot.unknownCount)
        assertEquals(2.0 / 3.0, snapshot.coverage, 1.0e-9)
    }

    @Test
    fun `空态统计常量归零`() {
        assertEquals(0, MeteorStepStats.Empty.classifiedCount)
        assertEquals(-1, MeteorStepStats.Empty.dominantLevelId)
    }

    @Test
    fun `默认剖面自检通过且无问题项`() {
        val report = host.profileHealth()
        assertTrue(report.valid)
        assertEquals(0, report.issueCount)
        assertEquals(5, report.levelCount)
    }

    @Test
    fun `逐阶带宽与边界差一致`() {
        val bands = host.describeBands()
        assertEquals(5, bands.size)
        assertEquals(0.25, bands[2].width, 1.0e-9)
    }

    @Test
    fun `落阶细节返回命中边界序号`() {
        val (state, hit) = host.classifyDetail(0.35)
        assertEquals(2, (state as MeteorStepState.Classified).level.id)
        assertEquals(1, hit)
    }

    @Test
    fun `阶位中点为上下界均值`() {
        assertEquals(0.475, host.bandMidpoint(2), 1.0e-9)
    }

    @Test
    fun `统计区间记录最暗最亮阶位`() {
        val states = host.classifyBatch(listOf(0.1, 0.9))
        val snapshot = stats.summarize(states)
        assertEquals(0, snapshot.darkestLevelId)
        assertEquals(4, snapshot.brightestLevelId)
        assertEquals(4, snapshot.levelSpread)
    }

    @Test
    fun `out of range level id clamps to first or last band`() {
        assertEquals(0, host.levelBounds(-1).id)
        assertEquals(4, host.levelBounds(9).id)
    }

    @Test
    fun `band width clamps out of range id to first band`() {
        assertEquals(0.15, host.bandWidth(-1), 1.0e-9)
    }

    @Test
    fun `empty batch summarize returns empty stats`() {
        val snapshot = stats.summarize(emptyList())
        assertTrue(snapshot.levelCounts.all { it == 0 })
        assertEquals(-1, snapshot.dominantLevelId)
    }

    @Test
    fun `unknown rate counts illegal over mixed batch`() {
        val states = host.classifyBatch(listOf(0.2, Double.NaN, 0.8))
        val snapshot = stats.summarize(states)
        assertEquals(1.0 / 3.0, snapshot.unknownRate, 1.0e-9)
    }
}
