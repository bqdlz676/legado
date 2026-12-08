package io.legado.app.core.host.petalfoldstep

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 攒瓣分阶纯 JVM 单测：覆盖正常五档、四道边界等值归属、边界（0/1/极大/NaN）、
 * 非法入参、幂等与空态统计；断言均为具体值，改坏归属即变红。
 */
class PetalfoldstepHostTest {

    private fun host() = PetalfoldstepHost()

    @Test
    fun `小瓣径落上浆档`() {
        val r = host().assign(5.0)
        assertTrue(r.isAssigned)
        assertEquals(FoldStage.SIZING, r.stage)
        assertFalse(r.atBoundary)
    }

    @Test
    fun `边界八毫米归裁瓣高阶`() {
        val r = host().assign(StepSpec.BOUNDARY_CUTTING)
        assertTrue(r.isAssigned)
        assertEquals(FoldStage.CUTTING, r.stage)
        assertTrue(r.atBoundary)
    }

    @Test
    fun `七点九九落上浆档`() {
        val r = host().assign(7.99)
        assertEquals(FoldStage.SIZING, r.stage)
        assertFalse(r.atBoundary)
    }

    @Test
    fun `边界十六毫米归捏褶高阶`() {
        val r = host().assign(StepSpec.BOUNDARY_PLEATING)
        assertEquals(FoldStage.PLEATING, r.stage)
        assertTrue(r.atBoundary)
    }

    @Test
    fun `十五点九九落裁瓣档`() {
        val r = host().assign(15.99)
        assertEquals(FoldStage.CUTTING, r.stage)
    }

    @Test
    fun `边界二十八毫米归攒心高阶`() {
        val r = host().assign(StepSpec.BOUNDARY_CENTERING)
        assertEquals(FoldStage.CENTERING, r.stage)
        assertTrue(r.atBoundary)
    }

    @Test
    fun `二十七点九九落捏褶档`() {
        val r = host().assign(27.99)
        assertEquals(FoldStage.PLEATING, r.stage)
    }

    @Test
    fun `边界四十五毫米归装枝高阶`() {
        val r = host().assign(StepSpec.BOUNDARY_STEMMING)
        assertEquals(FoldStage.STEMMING, r.stage)
        assertTrue(r.atBoundary)
    }

    @Test
    fun `四十四点九九落攒心档`() {
        val r = host().assign(44.99)
        assertEquals(FoldStage.CENTERING, r.stage)
    }

    @Test
    fun `大瓣径落装枝档`() {
        val r = host().assign(120.0)
        assertEquals(FoldStage.STEMMING, r.stage)
    }

    @Test
    fun `瓣径为零落下限错`() {
        val r = host().assign(0.0)
        assertFalse(r.isAssigned)
        assertEquals(StepCode.ERR_DIAMETER_LOW, r.code)
    }

    @Test
    fun `瓣径为负落下限错`() {
        val r = host().assign(-3.0)
        assertEquals(StepCode.ERR_DIAMETER_LOW, r.code)
    }

    @Test
    fun `瓣径为 NaN 落非有限错`() {
        val r = host().assign(Double.NaN)
        assertEquals(StepCode.ERR_NON_FINITE, r.code)
    }

    @Test
    fun `瓣径为无穷大落非有限错`() {
        val r = host().assign(Double.POSITIVE_INFINITY)
        assertEquals(StepCode.ERR_NON_FINITE, r.code)
    }

    @Test
    fun `瓣径超上限落上限错`() {
        val r = host().assign(400.0)
        assertEquals(StepCode.ERR_DIAMETER_HIGH, r.code)
    }

    @Test
    fun `同一瓣径两次落阶一致幂等`() {
        val h = host()
        assertEquals(h.assign(20.0), h.assign(20.0))
    }

    @Test
    fun `失败单阶段占位非空且字段零值`() {
        val r = host().assign(-1.0)
        assertEquals(FoldStage.SIZING, r.stage)
        assertEquals(0.0, r.diameterMm, 0.0)
        assertFalse(r.atBoundary)
    }

    @Test
    fun `空批次统计各计数为零`() {
        val stats = PetalfoldstepStats().summarize(emptyList())
        assertEquals(0, stats.total)
        assertEquals(0, stats.assignedCount)
        assertEquals(0, stats.errorCount)
        assertEquals(0, stats.boundaryHitCount)
        assertEquals(0, stats.topStage.count)
    }

    @Test
    fun `统计归集五档并计边界命中`() {
        val h = host()
        val results = h.assignAll(listOf(5.0, 8.0, 16.0, 28.0, 45.0, 60.0, -1.0))
        val stats = PetalfoldstepStats().summarize(results)
        assertEquals(7, stats.total)
        assertEquals(6, stats.assignedCount)
        assertEquals(1, stats.errorCount)
        assertEquals(4, stats.boundaryHitCount)
        assertEquals(1, stats.errorByCode[StepCode.ERR_DIAMETER_LOW])
    }

    @Test
    fun `前后工序阶单向流转不回绕`() {
        val h = host()
        assertEquals(FoldStage.SIZING, h.previousStage(FoldStage.SIZING))
        assertEquals(FoldStage.CUTTING, h.nextStage(FoldStage.SIZING))
        assertEquals(FoldStage.STEMMING, h.nextStage(FoldStage.STEMMING))
    }

    @Test
    fun `档中值落在档区间内`() {
        val h = host()
        val mid = h.midPoint(FoldStage.PLEATING)
        assertTrue(mid >= StepSpec.BOUNDARY_PLEATING)
        assertTrue(mid < StepSpec.BOUNDARY_CENTERING)
    }

    @Test
    fun `inspect boundaries flow ordinal`() {
        val h = host()
        assertEquals(StepCode.OK, h.inspectCode(5.0))
        assertEquals(StepCode.ERR_DIAMETER_LOW, h.inspectCode(-1.0))
        assertEquals(StepCode.ERR_DIAMETER_HIGH, h.inspectCode(400.0))
        assertEquals(StepCode.ERR_NON_FINITE, h.inspectCode(Double.NaN))
        assertEquals(listOf(8.0, 16.0, 28.0, 45.0), h.boundaries())

        assertTrue(h.canFlow(FoldStage.SIZING, FoldStage.CUTTING))
        assertFalse(h.canFlow(FoldStage.CUTTING, FoldStage.SIZING))
        assertFalse(h.canFlow(FoldStage.SIZING, FoldStage.SIZING))
        assertEquals(0, h.ordinal(FoldStage.SIZING))
        assertEquals(4, h.ordinal(FoldStage.STEMMING))
        assertEquals(8.0, h.gapToNext(FoldStage.CUTTING), 1e-9)
        assertEquals(0.0, h.gapToNext(FoldStage.STEMMING), 1e-9)
    }

    @Test
    fun `hint workload checklist describe range`() {
        val h = host()
        assertEquals(18, h.countHint(FoldStage.SIZING))
        assertEquals(12, h.workload(FoldStage.PLEATING, 0))
        assertEquals(28, h.workload(FoldStage.CUTTING, 2))
        assertEquals(4, h.checklist(FoldStage.CUTTING).size)
        assertTrue(h.describe(FoldStage.CUTTING).contains("裁瓣"))
        assertEquals(16 to 20, h.countHintRange(FoldStage.SIZING))
        assertEquals(6 to 10, h.countHintRange(FoldStage.STEMMING))
        assertEquals(4, h.boundaryRecords().size)
    }
}
