package io.legado.app.core.host.joinerystep

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 榫接阶—分阶 Host 单测（JUnit4）。
 * 覆盖：五阶落阶、四档边界值归属、NaN/负值/零/超上限、幂等、汇总口径与边界归属文案。
 */
class JoineryStepHostTest {

    private fun place(margin: Double) = JoineryStepHost.classify(JoineryStepInput(margin))

    @Test
    fun `余量大于三点五落入开料阶`() {
        val r = place(5.0)
        assertTrue(r.ok)
        assertEquals(JoineryStepCatalog.STAGE_RAW, r.stageIndex)
        assertEquals("开料", r.stageName)
    }

    @Test
    fun `边界三点五归前一阶开料`() {
        val r = place(JoineryStepHost.BOUND_RAW_PLANE)
        assertTrue(r.ok)
        assertEquals(JoineryStepCatalog.STAGE_RAW, r.stageIndex)
    }

    @Test
    fun `余量三到三点五之间落入刨光阶`() {
        val r = place(3.0)
        assertTrue(r.ok)
        assertEquals(JoineryStepCatalog.STAGE_PLANE, r.stageIndex)
        assertEquals("刨光", r.stageName)
    }

    @Test
    fun `边界二点零归前一阶刨光`() {
        val r = place(JoineryStepHost.BOUND_PLANE_TENON)
        assertTrue(r.ok)
        assertEquals(JoineryStepCatalog.STAGE_PLANE, r.stageIndex)
    }

    @Test
    fun `余量一到二之间落入开榫阶`() {
        val r = place(1.5)
        assertTrue(r.ok)
        assertEquals(JoineryStepCatalog.STAGE_TENON, r.stageIndex)
        assertEquals("开榫", r.stageName)
    }

    @Test
    fun `边界一点零归前一阶开榫`() {
        val r = place(JoineryStepHost.BOUND_TENON_ASSEMBLE)
        assertTrue(r.ok)
        assertEquals(JoineryStepCatalog.STAGE_TENON, r.stageIndex)
    }

    @Test
    fun `余量零点三到一之间落入拼装阶`() {
        val r = place(0.7)
        assertTrue(r.ok)
        assertEquals(JoineryStepCatalog.STAGE_ASSEMBLE, r.stageIndex)
        assertEquals("拼装", r.stageName)
    }

    @Test
    fun `边界零点三归前一阶拼装`() {
        val r = place(JoineryStepHost.BOUND_ASSEMBLE_LACQUER)
        assertTrue(r.ok)
        assertEquals(JoineryStepCatalog.STAGE_ASSEMBLE, r.stageIndex)
    }

    @Test
    fun `余量小于零点三落入上漆阶`() {
        val r = place(0.1)
        assertTrue(r.ok)
        assertEquals(JoineryStepCatalog.STAGE_LACQUER, r.stageIndex)
        assertEquals("上漆", r.stageName)
    }

    @Test
    fun `NaN 余量退回非有限错误码一`() {
        val r = place(Double.NaN)
        assertFalse(r.ok)
        assertEquals(JoineryStepResult.ERR_NON_FINITE, r.errorCode)
        assertEquals(-1, r.stageIndex)
    }

    @Test
    fun `负余量退回非正错误码二`() {
        val r = place(-1.0)
        assertFalse(r.ok)
        assertEquals(JoineryStepResult.ERR_NON_POSITIVE, r.errorCode)
    }

    @Test
    fun `零余量退回非正错误码二`() {
        val r = place(0.0)
        assertFalse(r.ok)
        assertEquals(JoineryStepResult.ERR_NON_POSITIVE, r.errorCode)
    }

    @Test
    fun `超上限余量退回错误码三`() {
        val r = place(JoineryStepHost.MAX_MARGIN + 1.0)
        assertFalse(r.ok)
        assertEquals(JoineryStepResult.ERR_OVER_LIMIT, r.errorCode)
    }

    @Test
    fun `同一次输入两次落阶结果一致幂等`() {
        val input = JoineryStepInput(1.8)
        assertEquals(JoineryStepHost.classify(input), JoineryStepHost.classify(input))
    }

    @Test
    fun `边界归属文案固定为归前一阶`() {
        val r = place(2.5)
        assertEquals(JoineryStepHost.ATTRIBUTION, r.boundaryAttribution)
    }

    @Test
    fun `汇总各阶计数与平均余量正确`() {
        val results = listOf(place(5.0), place(3.0), place(1.5), place(0.7), place(0.1))
        val s = JoineryStepStats.summarize(results)
        assertEquals(5, s.sampleCount)
        assertEquals(5, s.validCount)
        assertEquals(1, JoineryStepStats.countOfStage(results, JoineryStepCatalog.STAGE_RAW))
        assertEquals(1, JoineryStepStats.countOfStage(results, JoineryStepCatalog.STAGE_LACQUER))
        assertEquals((5.0 + 3.0 + 1.5 + 0.7 + 0.1) / 5.0, s.avgMargin, 1e-9)
    }

    @Test
    fun `空列表汇总返回零值不抛异常`() {
        val s = JoineryStepStats.summarize(emptyList())
        assertEquals(0, s.sampleCount)
        assertEquals(0.0, s.avgMargin, 1e-9)
        assertTrue(s.stageCounts.isEmpty())
    }

    @Test
    fun `末阶下一阶返自身且判为完工`() {
        val last = place(0.1)
        assertEquals(JoineryStepCatalog.STAGE_LACQUER, JoineryStepHost.nextStage(last))
        assertTrue(JoineryStepHost.isLastStage(last))
    }

    @Test
    fun `开料阶距下一阶阈值余量减阈值`() {
        assertEquals(1.5, JoineryStepHost.marginToNextBound(place(5.0)), 1e-9)
    }

    @Test
    fun `完工率为上漆条数占比`() {
        val results = listOf(place(0.1), place(5.0))
        assertEquals(0.5, JoineryStepStats.finishedRatio(results), 1e-9)
    }

    @Test
    fun `同批同阶判定同步跨阶判定跨度`() {
        assertTrue(JoineryStepStats.allSameStage(listOf(place(5.0), place(4.0))))
        assertEquals(1, JoineryStepStats.stageSpan(listOf(place(5.0), place(3.0))))
    }

    @Test
    fun `非法率为越界样本占比`() {
        val results = listOf(place(Double.NaN), place(3.0))
        assertEquals(0.5, JoineryStepStats.invalidRatio(results), 1e-9)
    }
}
