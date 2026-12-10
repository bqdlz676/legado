package io.legado.app.core.host.glazeinjectstep

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 施釉分阶模块测试：覆盖五阶落档、四个边界归属、边界命中标记、非法入参与批量统计。 */
class GlazeinjectstepHostTest {

    private val host = GlazeinjectstepHost()

    @Test
    fun `厚度近零归入制坯`() {
        val r = host.classify(0.0)
        assertEquals(0, r.stageIndex)
        assertEquals("制坯", r.stageName)
    }

    @Test
    fun `厚度低于边界一归入制坯`() {
        val r = host.classify(0.05)
        assertEquals(0, r.stageIndex)
    }

    @Test
    fun `边界一归高阶即素烧`() {
        val r = host.classify(BOUNDARY_BISQUE)
        assertEquals(1, r.stageIndex)
        assertTrue(r.boundaryHit)
    }

    @Test
    fun `素烧区间中间值归入素烧`() {
        val r = host.classify(0.20)
        assertEquals(1, r.stageIndex)
    }

    @Test
    fun `边界二归高阶即施釉`() {
        val r = host.classify(BOUNDARY_GLAZE)
        assertEquals(2, r.stageIndex)
        assertTrue(r.boundaryHit)
    }

    @Test
    fun `施釉区间中间值归入施釉`() {
        val r = host.classify(0.50)
        assertEquals(2, r.stageIndex)
    }

    @Test
    fun `边界三归高阶即釉烧`() {
        val r = host.classify(BOUNDARY_GLOST)
        assertEquals(3, r.stageIndex)
        assertTrue(r.boundaryHit)
    }

    @Test
    fun `釉烧区间中间值归入釉烧`() {
        val r = host.classify(1.00)
        assertEquals(3, r.stageIndex)
    }

    @Test
    fun `边界四归高阶即出窑`() {
        val r = host.classify(BOUNDARY_FINISHED)
        assertEquals(4, r.stageIndex)
        assertTrue(r.boundaryHit)
    }

    @Test
    fun `厚釉区间归入出窑`() {
        val r = host.classify(2.00)
        assertEquals(4, r.stageIndex)
    }

    @Test
    fun `厚度 NaN 判非有限值`() {
        val r = host.classify(Double.NaN)
        assertTrue(!r.valid)
        assertEquals(STEP_NONFINITE, r.errorCode)
    }

    @Test
    fun `厚度为负判负值`() {
        val r = host.classify(-0.3)
        assertTrue(!r.valid)
        assertEquals(STEP_NEGATIVE, r.errorCode)
    }

    @Test
    fun `厚度无穷判非有限值`() {
        val r = host.classify(Double.POSITIVE_INFINITY)
        assertEquals(STEP_NONFINITE, r.errorCode)
    }

    @Test
    fun `非边界值不命中边界`() {
        val r = host.classify(0.05)
        assertTrue(!r.boundaryHit)
    }

    @Test
    fun `同一厚度两次判定一致幂等`() {
        val first = host.classify(0.50)
        val second = host.classify(0.50)
        assertEquals(first.stageIndex, second.stageIndex)
        assertEquals(first.boundaryHit, second.boundaryHit)
    }

    @Test
    fun `批量统计按阶计数并记边界命中`() {
        val thicknesses = listOf(0.05, 0.30, 1.00, 1.50)
        val results = host.classifyAll(thicknesses)
        val transitions = host.transitions(thicknesses)
        val stats = StepStats.compute(results, transitions)
        assertEquals(4, stats.validCount)
        assertEquals(2, stats.boundaryHitCount)
        assertEquals(1, stats.stageCounts[2])
    }

    @Test
    fun `空批次统计全部归零`() {
        val stats = StepStats.empty()
        assertEquals(0, stats.validCount)
        assertEquals(0.0, stats.avgThickness, 1e-9)
    }

    @Test
    fun `相邻跃迁识别为升阶`() {
        val transitions = host.transitions(listOf(0.05, 0.30))
        assertEquals(1, transitions.size)
        assertEquals("升阶", transitions.first().direction)
    }

    @Test
    fun `工序注记表覆盖五阶`() {
        val notes = host.stageNotes()
        assertEquals(STAGE_COUNT, notes.size)
        assertTrue(notes.containsKey(0))
        assertTrue(notes.containsKey(4))
    }

    @Test
    fun `非法条目不进入阶计数`() {
        val thicknesses = listOf(0.20, Double.NaN, -1.0)
        val results = host.classifyAll(thicknesses)
        val transitions = host.transitions(thicknesses)
        val stats = StepStats.compute(results, transitions)
        assertEquals(1, stats.validCount)
        assertEquals(2, stats.invalidCount)
    }

    @Test
    fun `派生进度余量中值与下一阶名回查`() {
        val r = host.classify(0.20)
        assertEquals(0.25, r.progress, 1e-9)
        assertEquals(0.10, r.distanceToNext, 1e-9)
        assertEquals(0.20, r.bandMidpoint, 1e-9)
        assertEquals("施釉", r.nextStageName)
        assertEquals("出窑", host.finalStageName())
        assertTrue(host.stageAt(5) == null)
        assertEquals(5, host.stageCount())
    }

    @Test
    fun `跃迁升降方向分别归集统计`() {
        val thicknesses = listOf(0.05, 0.30, 1.50, 0.05)
        val results = host.classifyAll(thicknesses)
        val transitions = host.transitions(thicknesses)
        val stats = StepStats.compute(results, transitions)
        assertEquals(3, stats.transitionCount)
        assertEquals(2, stats.riseCount)
        assertEquals(1, stats.fallCount)
        assertTrue(stats.fallCount > 0)
    }
}
