package io.legado.app.core.host.wheelthrowstep

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * wheelthrowstep 宿主测试：覆盖四档落阶、边界归属、未成形、非法入参、幂等与空态。
 */
class WheelthrowstepHostTest {

    private fun spec(wall: Double, formed: Boolean = true) =
        WheelthrowstepSpec(wallThicknessMm = wall, formed = formed)

    @Test
    fun `厚壁归入拉坯厚坯档`() {
        val host = WheelthrowstepHost()
        val assigned = host.classify(spec(7.0)) as WheelthrowstepState.Assigned
        assertEquals(WheelthrowStage.THROW, assigned.result.stage)
        assertEquals(WheelthrowBand.THICK, assigned.result.band)
    }

    @Test
    fun `中壁归入修坯中坯档`() {
        val host = WheelthrowstepHost()
        val assigned = host.classify(spec(5.0)) as WheelthrowstepState.Assigned
        assertEquals(WheelthrowStage.TRIM, assigned.result.stage)
        assertEquals(WheelthrowBand.MEDIUM, assigned.result.band)
    }

    @Test
    fun `薄壁归入施釉薄坯档`() {
        val host = WheelthrowstepHost()
        val assigned = host.classify(spec(3.0)) as WheelthrowstepState.Assigned
        assertEquals(WheelthrowStage.GLAZE, assigned.result.stage)
        assertEquals(WheelthrowBand.THIN, assigned.result.band)
    }

    @Test
    fun `精壁归入装窑精坯档`() {
        val host = WheelthrowstepHost()
        val assigned = host.classify(spec(1.5)) as WheelthrowstepState.Assigned
        assertEquals(WheelthrowStage.LOAD, assigned.result.stage)
        assertEquals(WheelthrowBand.FINE, assigned.result.band)
    }

    @Test
    fun `边界六点零归拉坯厚侧`() {
        val host = WheelthrowstepHost()
        val assigned = host.classify(spec(6.0)) as WheelthrowstepState.Assigned
        assertEquals(WheelthrowStage.THROW, assigned.result.stage)
    }

    @Test
    fun `边界三点五归修坯厚侧`() {
        val host = WheelthrowstepHost()
        val assigned = host.classify(spec(3.5)) as WheelthrowstepState.Assigned
        assertEquals(WheelthrowStage.TRIM, assigned.result.stage)
    }

    @Test
    fun `边界二点二归施釉厚侧`() {
        val host = WheelthrowstepHost()
        val assigned = host.classify(spec(2.2)) as WheelthrowstepState.Assigned
        assertEquals(WheelthrowStage.GLAZE, assigned.result.stage)
    }

    @Test
    fun `低于二点二毫米归入装窑`() {
        val host = WheelthrowstepHost()
        val assigned = host.classify(spec(2.19)) as WheelthrowstepState.Assigned
        assertEquals(WheelthrowStage.LOAD, assigned.result.stage)
    }

    @Test
    fun `未成形泥团归揉泥且无档级`() {
        val host = WheelthrowstepHost()
        val assigned = host.classify(spec(5.0, formed = false)) as WheelthrowstepState.Assigned
        assertEquals(WheelthrowStage.KNEAD, assigned.result.stage)
        assertNull(assigned.result.band)
    }

    @Test
    fun `NaN 壁厚判非法`() {
        val host = WheelthrowstepHost()
        val state = host.classify(spec(Double.NaN))
        assertEquals(
            WheelthrowstepErrorCode.NAN_THICKNESS,
            (state as WheelthrowstepState.Invalid).code
        )
    }

    @Test
    fun `负壁厚判非正`() {
        val host = WheelthrowstepHost()
        val state = host.classify(spec(-1.0))
        assertEquals(
            WheelthrowstepErrorCode.NON_POSITIVE_THICKNESS,
            (state as WheelthrowstepState.Invalid).code
        )
    }

    @Test
    fun `零壁厚判非正而非精坯`() {
        val host = WheelthrowstepHost()
        val state = host.classify(spec(0.0))
        assertEquals(
            WheelthrowstepErrorCode.NON_POSITIVE_THICKNESS,
            (state as WheelthrowstepState.Invalid).code
        )
    }

    @Test
    fun `壁厚超上限判越界`() {
        val host = WheelthrowstepHost()
        val state = host.classify(spec(35.0))
        assertEquals(
            WheelthrowstepErrorCode.THICKNESS_OUT_OF_RANGE,
            (state as WheelthrowstepState.Invalid).code
        )
    }

    @Test
    fun `接近上限的极大壁厚仍可落阶`() {
        val host = WheelthrowstepHost()
        val assigned = host.classify(spec(29.9)) as WheelthrowstepState.Assigned
        assertEquals(WheelthrowStage.THROW, assigned.result.stage)
    }

    @Test
    fun `同一壁厚连续落阶结果幂等一致`() {
        val host = WheelthrowstepHost()
        val first = host.classify(spec(4.0)) as WheelthrowstepState.Assigned
        val second = host.classify(spec(4.0)) as WheelthrowstepState.Assigned
        assertEquals(first.result.stage, second.result.stage)
        assertEquals(first.result.band, second.result.band)
    }

    @Test
    fun `Reset 后回到空态`() {
        val host = WheelthrowstepHost()
        host.classify(spec(4.0))
        assertTrue(host.reset() is WheelthrowstepState.Empty)
    }

    @Test
    fun `统计件按阶累加计数`() {
        val host = WheelthrowstepHost()
        host.classify(spec(7.0))
        host.classify(spec(3.0))
        host.classify(spec(-1.0))
        val stats = host.stats()
        assertEquals(1, stats.throwCount)
        assertEquals(1, stats.glazeCount)
        assertEquals(1, stats.invalidCount)
    }
}
