package io.legado.app.core.host.windlassblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI

/**
 * 六种兜底宿主测试：覆盖六类输入的确定返回、字段非空、幂等、情形码区分与统计聚合。
 */
class WindlassblankHostTest {

    private val host = WindlassblankHost()
    private val stats = WindlassblankStats()

    @Test
    fun emptyShaft_zerosAndUnrecovered() {
        // 空矿硐：六项体量全零，未回收，理由非空
        val outcome = host.emptyShaft()
        assertEquals(BlankCases.EMPTY_SHAFT, outcome.caseCode)
        assertFalse(outcome.recovered)
        assertEquals(0.0, outcome.area, 1e-9)
        assertEquals(0.0, outcome.oreVolume, 1e-9)
        assertTrue(outcome.reason.isNotBlank())
    }

    @Test
    fun zeroDiameter_areaZero() {
        // 零硐径：断面面积、通风量、体积均为零，已回收
        val outcome = host.zeroDiameter()
        assertEquals(BlankCases.ZERO_DIAMETER, outcome.caseCode)
        assertTrue(outcome.recovered)
        assertEquals(0.0, outcome.area, 1e-9)
        assertEquals(0.0, outcome.ventilation, 1e-9)
        assertEquals(0.0, outcome.oreVolume, 1e-9)
    }

    @Test
    fun negativeDepth_clampedToZeroDepth() {
        // 负硐深：深度截断为零，体积不计，断面按默认直径保留
        val outcome = host.negativeDepth(-8.0)
        assertEquals(BlankCases.NEGATIVE_DEPTH, outcome.caseCode)
        assertEquals(0.0, outcome.depth, 1e-9)
        assertEquals(0.0, outcome.oreVolume, 1e-9)
        assertTrue(outcome.area > 0.0)
    }

    @Test
    fun allNaN_finiteDefaults() {
        // 全 NaN：取中性默认值，所有数值字段均为有限值，不出 NaN
        val outcome = host.allNaN()
        assertEquals(BlankCases.ALL_NAN, outcome.caseCode)
        assertEquals(1.0, outcome.diameter, 1e-9)
        assertEquals(1.0, outcome.depth, 1e-9)
        assertFalse(outcome.area.isNaN())
        assertFalse(outcome.oreVolume.isNaN())
        assertEquals(PI / 4.0, outcome.area, 1e-9)
    }

    @Test
    fun overLimit_clampedToCap() {
        // 极巨：径与深分别截断到上限 100 米、10000 米
        val outcome = host.overLimit(200.0, 20000.0, 1.0)
        assertEquals(BlankCases.OVER_LIMIT, outcome.caseCode)
        assertEquals(100.0, outcome.diameter, 1e-9)
        assertEquals(10000.0, outcome.depth, 1e-9)
        assertTrue(outcome.oreVolume > 0.0)
    }

    @Test
    fun underLimit_clampedToFloor() {
        // 极微：径与深抬到下限 0.01 米，不为零也不保留极小噪声值
        val outcome = host.underLimit(0.001, 0.002, 1.0)
        assertEquals(BlankCases.UNDER_LIMIT, outcome.caseCode)
        assertEquals(0.01, outcome.diameter, 1e-9)
        assertEquals(0.01, outcome.depth, 1e-9)
    }

    @Test
    fun outcome_reasonAlwaysNonBlank() {
        // 六条分支的理由说明都非空，注记页可直接展示
        val outcomes = listOf(
            host.emptyShaft(),
            host.zeroDiameter(),
            host.negativeDepth(-1.0),
            host.allNaN(),
            host.overLimit(200.0, 20000.0, 1.0),
            host.underLimit(0.001, 0.002, 1.0)
        )
        for (outcome in outcomes) {
            assertTrue(outcome.reason.isNotBlank())
            assertTrue(outcome.caseLabel.isNotBlank())
        }
    }

    @Test
    fun recoveredFlag_emptyFalseOthersTrue() {
        // 回收标志：仅空矿硐未回收，其余五类清洗分支均回收
        assertFalse(host.emptyShaft().recovered)
        assertTrue(host.zeroDiameter().recovered)
        assertTrue(host.negativeDepth(-1.0).recovered)
        assertTrue(host.allNaN().recovered)
        assertTrue(host.overLimit(200.0, 20000.0, 1.0).recovered)
        assertTrue(host.underLimit(0.001, 0.002, 1.0).recovered)
    }

    @Test
    fun factoryTwice_isIdempotent() {
        // 幂等：同一兜底分支连调两次，情形码与数值一致
        val first = host.overLimit(200.0, 20000.0, 1.0)
        val second = host.overLimit(200.0, 20000.0, 1.0)
        assertEquals(first.caseCode, second.caseCode)
        assertEquals(first.diameter, second.diameter, 1e-9)
        assertEquals(first.oreVolume, second.oreVolume, 1e-9)
    }

    @Test
    fun sixCaseCodesDistinct() {
        // 六种情形码互不相同，统计计数才能分开落账
        val codes = listOf(
            BlankCases.EMPTY_SHAFT,
            BlankCases.ZERO_DIAMETER,
            BlankCases.NEGATIVE_DEPTH,
            BlankCases.ALL_NAN,
            BlankCases.OVER_LIMIT,
            BlankCases.UNDER_LIMIT
        )
        assertEquals(6, codes.distinct().size)
    }

    @Test
    fun stats_tallyCounts() {
        // 六类各一条：总数 6，回收 5、未回收 1，各情形计数均为 1
        val outcomes = listOf(
            host.emptyShaft(),
            host.zeroDiameter(),
            host.negativeDepth(-1.0),
            host.allNaN(),
            host.overLimit(200.0, 20000.0, 1.0),
            host.underLimit(0.001, 0.002, 1.0)
        )
        val summary = stats.summarize(outcomes)
        assertEquals(6, summary.total)
        assertEquals(5, summary.recoveredCount)
        assertEquals(1, summary.unrecoveredCount)
        assertEquals(1, summary.emptyCount)
        assertEquals(1, summary.zeroDiameterCount)
        assertEquals(1, summary.negativeDepthCount)
        assertEquals(1, summary.allNanCount)
        assertEquals(1, summary.overLimitCount)
        assertEquals(1, summary.underLimitCount)
    }

    @Test
    fun stats_emptySafe() {
        // 空清单：全零统计，不抛异常
        val summary = stats.empty()
        assertEquals(0, summary.total)
        assertEquals(0, summary.recoveredCount)
    }

    @Test
    fun classify_routesZeroDiameter() {
        // 路由：零径入参归零硐径情形
        val outcome = host.classify(0.0, 5.0, 1.0)
        assertEquals(BlankCases.ZERO_DIAMETER, outcome.caseCode)
    }

    @Test
    fun classify_routesAllNaN() {
        // 路由：三条全 NaN 归全 NaN 情形，数值有限
        val outcome = host.classify(Double.NaN, Double.NaN, Double.NaN)
        assertEquals(BlankCases.ALL_NAN, outcome.caseCode)
        assertFalse(outcome.diameter.isNaN())
    }

    @Test
    fun classify_routesOverLimit() {
        // 路由：径超上限归极巨情形
        val outcome = host.classify(150.0, 50.0, 1.0)
        assertEquals(BlankCases.OVER_LIMIT, outcome.caseCode)
    }

    @Test
    fun classify_routesUnderLimit() {
        // 路由：径低于下限归极微情形
        val outcome = host.classify(0.002, 50.0, 1.0)
        assertEquals(BlankCases.UNDER_LIMIT, outcome.caseCode)
    }

    @Test
    fun labelOf_unknownReturnsUnknown() {
        // 情形码反查：未知码返回"未知情形"而不抛异常
        assertEquals("极微", BlankCases.labelOf(BlankCases.UNDER_LIMIT))
        assertEquals("未知情形", BlankCases.labelOf(9999))
    }

    // 主路径：径与深恰为下限 0.01 等号，按左闭口径归入极微兜底。
    @Test
    fun lowerBoundEqualFallsUnderLimit() {
        val outcome = host.classify(0.01, 0.01, 1.0)
        assertEquals(BlankCases.UNDER_LIMIT, outcome.caseCode)
    }

    // 边界：径 100、深 10000 恰为上限等号，不判极巨，留在正常区间。
    @Test
    fun upperBoundEqualStaysNormal() {
        val outcome = host.classify(100.0, 10000.0, 1.0)
        assertEquals(0, outcome.caseCode)
        assertTrue(outcome.recovered)
    }
}
