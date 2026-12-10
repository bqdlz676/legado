package io.legado.app.core.host.posthorseform

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 形制推算宿主测试（JUnit4）。
 * 覆盖：正常推算、边界值、非法入参、NaN 与除零保护、幂等、空态、批量混合。
 * 断言全部落到具体数值或错误码，不写占位断言。
 */
class PosthorseformHostTest {

    private val host = PosthorseformHost()

    private fun spec(cantle: Double, load: Double, shoulder: Double) =
        FormSpec(cantleHeightCm = cantle, loadKg = load, shoulderHeightCm = shoulder)

    @Test
    fun `正常输入推算返回 OK`() {
        val state = host.evaluate(spec(10.0, 100.0, 120.0), 0L)
        assertEquals(FormCode.OK, state.code)
        assertTrue(state.bearingAreaCm2 > 0.0)
        assertTrue(state.loadRatio > 0.0)
        assertTrue(state.rangeKm > 0.0)
    }

    @Test
    fun `承压面积为正值且随肩高增大`() {
        val small = host.evaluate(spec(10.0, 50.0, 100.0), 0L)
        val tall = host.evaluate(spec(10.0, 50.0, 150.0), 0L)
        assertTrue(small.bearingAreaCm2 > 0.0)
        assertTrue(tall.bearingAreaCm2 > small.bearingAreaCm2)
    }

    @Test
    fun `零驮载合法且负荷比为零`() {
        val state = host.evaluate(spec(10.0, 0.0, 120.0), 0L)
        assertEquals(FormCode.OK, state.code)
        assertEquals(0.0, state.loadRatio, 1e-9)
    }

    @Test
    fun `鞍桥高低于下限判非法`() {
        val state = host.evaluate(spec(0.2, 100.0, 120.0), 0L)
        assertEquals(FormCode.INVALID_CANTLE, state.code)
    }

    @Test
    fun `鞍桥高高于上限判非法`() {
        val state = host.evaluate(spec(80.0, 100.0, 120.0), 0L)
        assertEquals(FormCode.INVALID_CANTLE, state.code)
    }

    @Test
    fun `负驮载判非法`() {
        val state = host.evaluate(spec(10.0, -10.0, 120.0), 0L)
        assertEquals(FormCode.INVALID_LOAD, state.code)
    }

    @Test
    fun `超载驮载判非法`() {
        val state = host.evaluate(spec(10.0, 900.0, 120.0), 0L)
        assertEquals(FormCode.INVALID_LOAD, state.code)
    }

    @Test
    fun `负肩高判非法`() {
        val state = host.evaluate(spec(10.0, 100.0, -120.0), 0L)
        assertEquals(FormCode.INVALID_SHOULDER, state.code)
    }

    @Test
    fun `零肩高触发除零保护错误码`() {
        val state = host.evaluate(spec(10.0, 100.0, 0.0), 0L)
        assertEquals(FormCode.ZERO_SHOULDER, state.code)
        assertEquals(0.0, state.rangeKm, 1e-9)
    }

    @Test
    fun `鞍桥高 NaN 判非法`() {
        val state = host.evaluate(spec(Double.NaN, 100.0, 120.0), 0L)
        assertEquals(FormCode.INVALID_CANTLE, state.code)
    }

    @Test
    fun `肩高 NaN 判非法`() {
        val state = host.evaluate(spec(10.0, 100.0, Double.NaN), 0L)
        assertEquals(FormCode.INVALID_SHOULDER, state.code)
    }

    @Test
    fun `肩高恰在下限仍合法`() {
        val state = host.evaluate(spec(10.0, 100.0, 80.0), 0L)
        assertEquals(FormCode.OK, state.code)
    }

    @Test
    fun `肩高恰在上限仍合法`() {
        val state = host.evaluate(spec(10.0, 100.0, 200.0), 0L)
        assertEquals(FormCode.OK, state.code)
    }

    @Test
    fun `同一输入两次推算结果一致幂等`() {
        val first = host.evaluate(spec(10.0, 100.0, 120.0), 7L)
        val second = host.evaluate(spec(10.0, 100.0, 120.0), 9L)
        assertEquals(first.bearingAreaCm2, second.bearingAreaCm2, 1e-9)
        assertEquals(first.loadRatio, second.loadRatio, 1e-9)
        assertEquals(first.rangeKm, second.rangeKm, 1e-9)
    }

    @Test
    fun `空状态输出量全部归零`() {
        val empty = host.emptyState()
        assertEquals(0.0, empty.bearingAreaCm2, 1e-9)
        assertEquals(0.0, empty.loadRatio, 1e-9)
        assertEquals(0.0, empty.rangeKm, 1e-9)
    }

    @Test
    fun `空统计件计数与累计全零`() {
        assertEquals(0, FormStats.Empty.samples)
        assertEquals(0, FormStats.Empty.validSamples)
        assertEquals(0.0, FormStats.Empty.totalRangeKm, 1e-9)
    }

    @Test
    fun `批量混合非法条目不影响合法条目汇总`() {
        val states = host.evaluateAll(
            listOf(
                spec(10.0, 100.0, 120.0),
                spec(10.0, 900.0, 120.0),
                spec(10.0, 100.0, 0.0)
            ),
            0L
        )
        val stats = FormStats.fromStates(states)
        assertEquals(3, stats.samples)
        assertEquals(1, stats.validSamples)
        assertTrue(stats.totalRangeKm > 0.0)
    }

    @Test
    fun `report breakdown assess helpers`() {
        val report = host.evaluateReport(spec(10.0, 100.0, 120.0), 0L)
        assertTrue(report.breakdown != null)
        assertEquals(192.0, report.breakdown!!.loadLimitKg, 1e-9)
        assertEquals(31.2, report.breakdown!!.padWidthCm, 1e-9)
        assertEquals(FormAssess.SUITABLE, report.assess)

        assertEquals(192.0, host.loadLimitOf(120.0), 1e-9)
        assertEquals(0.0, host.loadLimitOf(0.0), 1e-9)
        val state = report.state
        assertTrue(host.describe(state).contains("面积"))
        assertTrue(host.isValid(spec(10.0, 100.0, 120.0)))
        assertFalse(host.isValid(spec(10.0, 900.0, 120.0)))
        assertEquals(FormAssess.SUITABLE, host.assessOfState(state))
        assertTrue(host.remainingMargin(state) > 0.0)
        assertFalse(host.isOverloaded(state))
    }

    @Test
    fun `compare fit decision`() {
        val light = spec(10.0, 100.0, 120.0)
        val heavy = spec(10.0, 180.0, 120.0)
        assertEquals(1, host.compareRange(light, heavy, 0L))

        val lightState = host.evaluate(light, 0L)
        val heavyState = host.evaluate(heavy, 0L)
        assertTrue(host.decideFit(lightState, FormRole.LONG_HAUL).suitable)
        assertTrue(host.decideFit(lightState, FormRole.SHORT_HAUL).suitable)
        assertTrue(host.decideFit(lightState, FormRole.PACK_BEAST).suitable)
        assertFalse(host.decideFit(heavyState, FormRole.PACK_BEAST).suitable)
        assertTrue(host.isOverloaded(heavyState))
        assertTrue(host.boundsDescription().contains("80.0"))
    }
}
