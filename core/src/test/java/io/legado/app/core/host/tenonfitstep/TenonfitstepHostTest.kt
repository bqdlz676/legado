package io.legado.app.core.host.tenonfitstep

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 榫合分阶纯 JVM 单测：重点钉死边界归属（闭界右端归低档）与各阶合格线。
 * 覆盖正常、边界值、拒收、阶号非法、负值、NaN、瑕疵超标、幂等与复位。
 */
class TenonfitstepHostTest {

    private fun host() = TenonfitstepHost()

    private fun assess(h: TenonfitstepHost, stage: Int, clearance: Double, defects: Int = 0, nowMs: Long = 0L) {
        h.dispatch(StepEvent.Assess(stageIndex = stage, clearanceUm = clearance, defectCount = defects, nowMs = nowMs))
    }

    @Test
    fun `initial state empty and unresolved`() {
        val h = host()
        assertFalse(h.state.resolved)
        assertEquals(StepReason.READY, h.state.reason)
        assertEquals(StepStage.Empty, h.stage)
        assertEquals(0, h.stats.eventTotal)
    }

    @Test
    fun `boundary 30 belongs to grade one tight`() {
        val h = host()
        assess(h, 4, 30.0)
        assertEquals(FitGrade.G1_TIGHT, h.state.grade)
        assertEquals(1, h.state.gradeIndex)
    }

    @Test
    fun `boundary 60 belongs to grade two fine`() {
        val h = host()
        assess(h, 4, 60.0)
        assertEquals(FitGrade.G2_FINE, h.state.grade)
    }

    @Test
    fun `boundary 100 belongs to grade three common`() {
        val h = host()
        assess(h, 3, 100.0)
        assertEquals(FitGrade.G3_COMMON, h.state.grade)
    }

    @Test
    fun `boundary 150 belongs to grade four coarse not reject`() {
        val h = host()
        assess(h, 2, 150.0)
        assertEquals(FitGrade.G4_COARSE, h.state.grade)
        assertFalse(h.state.grade == FitGrade.GX_REJECT)
    }

    @Test
    fun `clearance over 150 rejected`() {
        val h = host()
        assess(h, 2, 150.01)
        assertEquals(FitGrade.GX_REJECT, h.state.grade)
        assertEquals(StepReason.REJECT_GRADE, h.state.reason)
        assertEquals(StepStage.Failed, h.stage)
    }

    @Test
    fun `just above 30 falls to grade two`() {
        val h = host()
        assess(h, 4, 30.01)
        assertEquals(FitGrade.G2_FINE, h.state.grade)
    }

    @Test
    fun `tenon stage passes within hundred`() {
        val h = host()
        assess(h, 3, 80.0)
        assertTrue(h.state.stagePass)
        assertTrue(h.state.resolved)
        assertEquals(StepStage.Ready, h.stage)
    }

    @Test
    fun `tenon stage fails beyond hundred`() {
        val h = host()
        assess(h, 3, 120.0)
        assertFalse(h.state.stagePass)
        assertEquals(StepReason.STAGE_NOT_MET, h.state.reason)
        assertEquals(StepStage.Degraded, h.stage)
    }

    @Test
    fun `assemble stage passes within sixty`() {
        val h = host()
        assess(h, 4, 50.0)
        assertTrue(h.state.stagePass)
        assertEquals(FitGrade.G2_FINE, h.state.grade)
    }

    @Test
    fun `assemble stage fails beyond sixty`() {
        val h = host()
        assess(h, 4, 80.0)
        assertFalse(h.state.stagePass)
        assertEquals(StepReason.STAGE_NOT_MET, h.state.reason)
    }

    @Test
    fun `wax stage passes within thirty`() {
        val h = host()
        assess(h, 5, 20.0)
        assertTrue(h.state.stagePass)
        assertEquals(FitGrade.G1_TIGHT, h.state.grade)
    }

    @Test
    fun `wax stage fails beyond thirty`() {
        val h = host()
        assess(h, 5, 50.0)
        assertFalse(h.state.stagePass)
        assertEquals(StepReason.STAGE_NOT_MET, h.state.reason)
    }

    @Test
    fun `stage index zero rejected invalid`() {
        val h = host()
        assess(h, 0, 50.0)
        assertEquals(StepReason.INVALID_STAGE, h.state.reason)
        assertEquals(StepStage.Failed, h.stage)
        assertEquals(TenonfitstepHost.CODE_INVALID_STAGE, h.reasonCode)
    }

    @Test
    fun `stage index six rejected invalid`() {
        val h = host()
        assess(h, 6, 50.0)
        assertEquals(StepReason.INVALID_STAGE, h.state.reason)
    }

    @Test
    fun `negative clearance falls failed`() {
        val h = host()
        assess(h, 3, -1.0)
        assertEquals(StepReason.NEGATIVE_CLEARANCE, h.state.reason)
        assertEquals(StepStage.Failed, h.stage)
    }

    @Test
    fun `nan clearance intercepted`() {
        val h = host()
        assess(h, 3, Double.NaN)
        assertEquals(StepReason.NAN_CLEARANCE, h.state.reason)
        assertEquals(StepStage.Failed, h.stage)
    }

    @Test
    fun `select stage rejects excess defects`() {
        val h = host()
        assess(h, 1, 20.0, defects = 5)
        assertEquals(StepReason.DEFECT_EXCESS, h.state.reason)
        assertFalse(h.state.stagePass)
        assertEquals(StepStage.Degraded, h.stage)
    }

    @Test
    fun `idempotent repeated assess keeps grade stable`() {
        val h = host()
        assess(h, 3, 80.0)
        val first = h.state.grade
        assess(h, 3, 80.0)
        assertEquals(2, h.stats.eventTotal)
        assertEquals(first, h.state.grade)
        assertEquals(2, h.stats.g3Count)
    }

    @Test
    fun `reset clears state but retains stats`() {
        val h = host()
        assess(h, 3, 80.0)
        h.dispatch(StepEvent.Reset)
        assertEquals(StepStage.Empty, h.stage)
        assertFalse(h.state.resolved)
        assertEquals(2, h.stats.eventTotal)
        assertEquals(1, h.stats.readyCount)
    }

    // 主路径：间隙 0.0、瑕疵 0 均为非负下限等号，刨光阶合法收口。
    @Test
    fun `zero clearance and defects accepted lower bound`() {
        val h = host()
        assess(h, 2, 0.0, defects = 0)
        assertTrue(h.state.stagePass)
        assertEquals(StepStage.Ready, h.stage)
    }

    // 边界：选料瑕疵恰为上限 3 等号，不超标，本阶合格。
    @Test
    fun `select defects equal max pass`() {
        val h = host()
        assess(h, 1, 20.0, defects = 3)
        assertTrue(h.state.stagePass)
        assertEquals(StepReason.READY, h.state.reason)
    }
}
