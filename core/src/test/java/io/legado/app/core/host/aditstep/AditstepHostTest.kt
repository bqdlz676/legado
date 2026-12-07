package io.legado.app.core.host.aditstep

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 开采分阶宿主测试：覆盖五阶正常落阶、边界归属、非法入参、幂等、空态与统计分布。
 */
class AditstepHostTest {

    private val host = AditstepHost()
    private val stats = AditstepStats()

    @Test
    fun openPit_normalDepth() {
        // 5 米属露天阶，非抵界
        val result = host.classify(5.0)
        assertTrue(result.isOk)
        assertEquals(MineStep.OPEN_PIT, result.step)
        assertFalse(result.isBoundary)
    }

    @Test
    fun openPit_boundaryTen_inclusive() {
        // 10 米是露天阶上界，按约定归低一阶（露天），并标记抵界
        val result = host.classify(10.0)
        assertEquals(MineStep.OPEN_PIT, result.step)
        assertTrue(result.isBoundary)
    }

    @Test
    fun shallow_eleven() {
        // 11 米越过露天上界，落浅井阶
        val result = host.classify(11.0)
        assertEquals(MineStep.SHALLOW_SHAFT, result.step)
    }

    @Test
    fun shallow_boundaryForty_inclusive() {
        // 40 米归浅井阶上界，不进斜巷
        val result = host.classify(40.0)
        assertEquals(MineStep.SHALLOW_SHAFT, result.step)
        assertTrue(result.isBoundary)
    }

    @Test
    fun inclined_fortyOne() {
        // 41 米落斜巷阶
        val result = host.classify(41.0)
        assertEquals(MineStep.INCLINED_ADIT, result.step)
    }

    @Test
    fun inclined_boundaryHundred() {
        // 100 米归斜巷阶上界，不进竖井
        val result = host.classify(100.0)
        assertEquals(MineStep.INCLINED_ADIT, result.step)
        assertTrue(result.isBoundary)
    }

    @Test
    fun vertical_hundredOne() {
        // 101 米落竖井阶
        val result = host.classify(101.0)
        assertEquals(MineStep.VERTICAL_SHAFT, result.step)
    }

    @Test
    fun vertical_boundaryThreeHundred() {
        // 300 米归竖井阶上界，不进深井
        val result = host.classify(300.0)
        assertEquals(MineStep.VERTICAL_SHAFT, result.step)
        assertTrue(result.isBoundary)
    }

    @Test
    fun deep_threeHundredOne() {
        // 301 米落深井阶
        val result = host.classify(301.0)
        assertEquals(MineStep.DEEP_SHAFT, result.step)
    }

    @Test
    fun deep_hugeDepth() {
        // 极深深度仍落深井阶，不抛异常
        val result = host.classify(99999.0)
        assertEquals(MineStep.DEEP_SHAFT, result.step)
        assertFalse(result.isBoundary)
    }

    @Test
    fun negativeDepth_error2002() {
        // 负深度记 2002，兜底为露天阶但标记无效
        val result = host.classify(-3.0)
        assertFalse(result.isOk)
        assertEquals(2002, result.errorCode)
        assertEquals(MineStep.OPEN_PIT, result.step)
    }

    @Test
    fun nanDepth_error2001() {
        // NaN 深度记 2001，不允许 NaN 流进分阶比较
        val result = host.classify(Double.NaN)
        assertEquals(2001, result.errorCode)
    }

    @Test
    fun boundaryFlag_atTen_true() {
        // 抵界标志只在上界处为真
        assertTrue(host.classify(10.0).isBoundary)
    }

    @Test
    fun nonBoundary_depthTwenty_false() {
        // 阶内中段深度不抵界
        assertFalse(host.classify(20.0).isBoundary)
    }

    @Test
    fun classifyTwice_isIdempotent() {
        // 幂等：同一深度两次落阶，阶别与抵界标志一致
        val first = host.classify(42.0)
        val second = host.classify(42.0)
        assertEquals(first.step, second.step)
        assertEquals(first.isBoundary, second.isBoundary)
        assertEquals(first.errorCode, second.errorCode)
    }

    @Test
    fun stats_distributionCounts() {
        // 六段覆盖五阶与四处抵界：露天 2、浅井 1、斜巷 1、竖井 1、深井 1
        val results = host.classifyAll(listOf(5.0, 10.0, 40.0, 100.0, 300.0, 301.0))
        val summary = stats.summarize(results)
        assertEquals(6, summary.total)
        assertEquals(2, summary.openPitCount)
        assertEquals(1, summary.shallowCount)
        assertEquals(1, summary.inclinedCount)
        assertEquals(1, summary.verticalCount)
        assertEquals(1, summary.deepCount)
        assertEquals(4, summary.boundaryCount)
    }

    @Test
    fun stats_emptySafe() {
        // 空清单：全零统计，极值与均值为 0.0，不抛异常
        val summary = stats.empty()
        assertEquals(0, summary.total)
        assertEquals(0.0, summary.averageDepth, 1e-9)
    }

    @Test
    fun labelOf_roundTrip() {
        // 阶码反查：已知码取回阶名，未知码返回空串而不抛异常
        assertEquals("斜巷", host.labelOf("inclined_adit"))
        assertEquals("", host.labelOf("no_such_step"))
    }
}
