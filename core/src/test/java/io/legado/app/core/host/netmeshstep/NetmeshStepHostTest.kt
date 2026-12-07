package io.legado.app.core.host.netmeshstep

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 分阶模块测试：五阶正例、四道边界归属、紧邻边界、非法入参与幂等空态。 */
class NetmeshStepHostTest {

    private val host = NetmeshStepHost()

    @Test
    fun `极细目落入络线阶`() {
        val state = host.assign(StepSpec(1.0))
        assertEquals(StepStage.SPOOL, (state as StepState.Assigned).profile.stage)
    }

    @Test
    fun `细目落入起头阶`() {
        val state = host.assign(StepSpec(5.0))
        assertEquals(StepStage.START, (state as StepState.Assigned).profile.stage)
    }

    @Test
    fun `中目落入结目阶`() {
        val state = host.assign(StepSpec(12.0))
        assertEquals(StepStage.KNOT, (state as StepState.Assigned).profile.stage)
    }

    @Test
    fun `粗目落入上纲阶`() {
        val state = host.assign(StepSpec(30.0))
        assertEquals(StepStage.HEADROPE, (state as StepState.Assigned).profile.stage)
    }

    @Test
    fun `极粗目落入装坠阶`() {
        val state = host.assign(StepSpec(60.0))
        assertEquals(StepStage.SINKER, (state as StepState.Assigned).profile.stage)
    }

    @Test
    fun `边界二点零归入起头高阶`() {
        val state = host.assign(StepSpec(StepLimits.BOUNDARY_1))
        val profile = (state as StepState.Assigned).profile
        assertEquals(StepStage.START, profile.stage)
        assertTrue(profile.onLowerBoundary)
    }

    @Test
    fun `边界八点零归入结目高阶`() {
        val state = host.assign(StepSpec(StepLimits.BOUNDARY_2))
        val profile = (state as StepState.Assigned).profile
        assertEquals(StepStage.KNOT, profile.stage)
        assertTrue(profile.onLowerBoundary)
    }

    @Test
    fun `边界二十点零归入上纲高阶`() {
        val state = host.assign(StepSpec(StepLimits.BOUNDARY_3))
        val profile = (state as StepState.Assigned).profile
        assertEquals(StepStage.HEADROPE, profile.stage)
        assertTrue(profile.onLowerBoundary)
    }

    @Test
    fun `边界四十点零归入装坠高阶`() {
        val state = host.assign(StepSpec(StepLimits.BOUNDARY_4))
        val profile = (state as StepState.Assigned).profile
        assertEquals(StepStage.SINKER, profile.stage)
        assertTrue(profile.onLowerBoundary)
    }

    @Test
    fun `紧邻边界以下仍归低阶`() {
        assertEquals(StepStage.SPOOL, host.stageOrNull(StepSpec(1.999)))
        assertEquals(StepStage.START, host.stageOrNull(StepSpec(7.999)))
    }

    @Test
    fun `目径 NaN 判非有限`() {
        val state = host.assign(StepSpec(Double.NaN))
        assertEquals(StepErrorCode.MeshNotFinite, (state as StepState.Failed).code)
    }

    @Test
    fun `零目径判非正`() {
        val state = host.assign(StepSpec(0.0))
        assertEquals(StepErrorCode.MeshNonPositive, (state as StepState.Failed).code)
    }

    @Test
    fun `负目径判非正`() {
        val state = host.assign(StepSpec(-2.5))
        assertEquals(StepErrorCode.MeshNonPositive, (state as StepState.Failed).code)
    }

    @Test
    fun `超粗目径判越限`() {
        val state = host.assign(StepSpec(600.0))
        assertEquals(StepErrorCode.MeshOverLimit, (state as StepState.Failed).code)
    }

    @Test
    fun `过细目径判下限越界`() {
        val state = host.assign(StepSpec(0.05))
        assertEquals(StepErrorCode.MeshBelowLimit, (state as StepState.Failed).code)
    }

    @Test
    fun `同目径两次落阶幂等一致`() {
        val spec = StepSpec(15.0)
        assertEquals(host.assign(spec), host.assign(spec))
    }

    @Test
    fun `非边界目径不标边界命中`() {
        val profile = (host.assign(StepSpec(5.0)) as StepState.Assigned).profile
        assertFalse(profile.onLowerBoundary)
    }

    @Test
    fun `预筛接口与状态机结论一致`() {
        assertNotNull(host.stageOrNull(StepSpec(9.0)))
        assertNull(host.stageOrNull(StepSpec(-1.0)))
    }

    @Test
    fun `统计聚合器记录两阶且空态基线非空`() {
        val accumulator = StepStatsAccumulator()
        assertTrue(accumulator.isEmpty())
        val first = (host.assign(StepSpec(3.0)) as StepState.Assigned).profile
        val second = (host.assign(StepSpec(20.0)) as StepState.Assigned).profile
        accumulator.record(first)
        accumulator.record(second)
        val stats = accumulator.snapshot()
        assertEquals(2, stats.assignedCount)
        assertEquals(1, stats.boundaryHitCount)
        assertNotNull(StepStats.Empty)
        assertTrue(accumulator.boundaryHitRatio() in 0.0..1.0)
    }
}
