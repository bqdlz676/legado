package io.legado.app.core.host.ropeliftstep

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 提水分阶宿主测试：覆盖五阶正常落阶、边界归属、非法入参、幂等、空态与统计分布。
 */
class RopeliftstepHostTest {

    private val host = RopeliftstepHost()
    private val stats = RopeliftstepStats()

    @Test
    fun lowerBucket_normalLoad() {
        // 2 千克属下桶阶，非抵界
        val result = host.classify(2.0)
        assertTrue(result.isOk)
        assertEquals(LiftStep.LOWER_BUCKET, result.step)
        assertFalse(result.isBoundary)
    }

    @Test
    fun lowerBucket_boundaryFive_inclusive() {
        // 5 千克是下桶阶上界，按约定归低一阶（下桶），并标记抵界
        val result = host.classify(5.0)
        assertEquals(LiftStep.LOWER_BUCKET, result.step)
        assertTrue(result.isBoundary)
    }

    @Test
    fun immerse_six() {
        // 6 千克越出下桶上界，落入水阶
        val result = host.classify(6.0)
        assertEquals(LiftStep.IMMERSE, result.step)
    }

    @Test
    fun immerse_boundaryFifteen_inclusive() {
        // 15 千克归入水阶上界，不进起吊
        val result = host.classify(15.0)
        assertEquals(LiftStep.IMMERSE, result.step)
        assertTrue(result.isBoundary)
    }

    @Test
    fun hoistStart_sixteen() {
        // 16 千克落起吊阶
        val result = host.classify(16.0)
        assertEquals(LiftStep.HOIST_START, result.step)
    }

    @Test
    fun hoistStart_boundaryThirty_inclusive() {
        // 30 千克归起吊阶上界，不进摇升
        val result = host.classify(30.0)
        assertEquals(LiftStep.HOIST_START, result.step)
        assertTrue(result.isBoundary)
    }

    @Test
    fun crankUp_thirtyOne() {
        // 31 千克落摇升阶
        val result = host.classify(31.0)
        assertEquals(LiftStep.CRANK_UP, result.step)
    }

    @Test
    fun crankUp_boundaryFifty_inclusive() {
        // 50 千克归摇升阶上界，不进卸水
        val result = host.classify(50.0)
        assertEquals(LiftStep.CRANK_UP, result.step)
        assertTrue(result.isBoundary)
    }

    @Test
    fun discharge_fiftyOne() {
        // 51 千克落卸水阶
        val result = host.classify(51.0)
        assertEquals(LiftStep.DISCHARGE, result.step)
    }

    @Test
    fun discharge_hugeLoad() {
        // 极重吊重仍落卸水阶，不抛异常
        val result = host.classify(99999.0)
        assertEquals(LiftStep.DISCHARGE, result.step)
        assertFalse(result.isBoundary)
    }

    @Test
    fun negativeLoad_error2002() {
        // 负吊重记 2002，兜底为下桶阶但标记无效
        val result = host.classify(-3.0)
        assertFalse(result.isOk)
        assertEquals(2002, result.errorCode)
        assertEquals(LiftStep.LOWER_BUCKET, result.step)
    }

    @Test
    fun nanLoad_error2001() {
        // NaN 吊重记 2001，不允许 NaN 流进分阶比较
        val result = host.classify(Double.NaN)
        assertEquals(2001, result.errorCode)
    }

    @Test
    fun nonBoundary_loadTwenty_false() {
        // 阶内中段吊重不抵界
        assertFalse(host.classify(20.0).isBoundary)
    }

    @Test
    fun classifyTwice_isIdempotent() {
        // 幂等：同一吊重两次落阶，阶别与抵界标志一致
        val first = host.classify(16.0)
        val second = host.classify(16.0)
        assertEquals(first.step, second.step)
        assertEquals(first.isBoundary, second.isBoundary)
        assertEquals(first.errorCode, second.errorCode)
    }

    @Test
    fun stats_distributionCounts() {
        // 六条覆盖五阶与四处抵界：下桶 2、入水 1、起吊 1、摇升 1、卸水 1
        val results = host.classifyAll(listOf(2.0, 5.0, 15.0, 30.0, 50.0, 51.0))
        val summary = stats.summarize(results)
        assertEquals(6, summary.total)
        assertEquals(2, summary.lowerBucketCount)
        assertEquals(1, summary.immerseCount)
        assertEquals(1, summary.hoistStartCount)
        assertEquals(1, summary.crankUpCount)
        assertEquals(1, summary.dischargeCount)
        assertEquals(4, summary.boundaryCount)
    }

    @Test
    fun stats_emptySafe() {
        // 空清单：全零统计，均值为 0.0，不抛异常
        val summary = stats.empty()
        assertEquals(0, summary.total)
        assertEquals(0.0, summary.averageLoadKg, 1e-9)
    }

    @Test
    fun labelOf_roundTrip() {
        // 阶码反查：已知码取回阶名，未知码返回空串而不抛异常
        assertEquals("起吊", host.labelOf("hoist_start"))
        assertEquals("", host.labelOf("no_such_step"))
    }

    @Test
    fun compareByLoad_laterStep() {
        // 摇升阶晚于入水阶，对照后标识为 right
        val left = host.classify(8.0)
        val right = host.classify(35.0)
        val comparison = host.compareByLoad(left, right)
        assertEquals("right", comparison.laterId)
    }

    @Test
    fun zeroLoadSitsOnLowerBucketBound() {
        // 0 千克是下桶阶下界等号，合法落下桶、非抵界
        val result = host.classify(0.0)
        assertTrue(result.isOk)
        assertEquals(LiftStep.LOWER_BUCKET, result.step)
        assertFalse(result.isBoundary)
    }

    @Test
    fun isValidLoadAcceptsZeroAndRejectsNegative() {
        assertTrue(host.isValidLoad(0.0))
        assertFalse(host.isValidLoad(-0.1))
    }
}
