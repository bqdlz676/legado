package io.legado.app.core.campaign.supply2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * supply2 三件（Route / Load / SupplyStats）纯 JVM 单测。
 *
 * 每条用例标注「正常 / 边界 / 非法」：正常走主路径，边界兜退化输入，
 * 非法校验脏参数不抛异常且退回默认口径。断言回源生产件 KDoc。
 */
class Supply2Test {

    /** 正常：两点间欧氏距离 3-4-5。 */
    @Test
    fun routeTwoPointsDistance() {
        val r = Route.measure(listOf(0.0 to 0.0, 3.0 to 4.0))
        assertFalse(r.invalid)
        assertEquals(5.0, r.length, 1.0e-12)
    }

    /** 正常：三段折线逐段求和（3 + 4）。 */
    @Test
    fun routePolylineSumsSegments() {
        val r = Route.measure(listOf(0.0 to 0.0, 3.0 to 0.0, 3.0 to 4.0))
        assertEquals(7.0, r.length, 1.0e-12)
    }

    /** 正常：按需求比重分，需求 1:1:2 各得 1、1、2。 */
    @Test
    fun loadProportionalShare() {
        val l = Load.allocate(listOf(1.0, 1.0, 2.0), 4.0)
        assertFalse(l.equalSplit)
        assertEquals(3, l.allocations.size)
        assertEquals(1.0, l.allocations[0], 1.0e-12)
        assertEquals(1.0, l.allocations[1], 1.0e-12)
        assertEquals(2.0, l.allocations[2], 1.0e-12)
        assertTrue(l.capped.all { !it })
    }

    /** 正常：路线与分配一并上报，平均单节点载重可对账。 */
    @Test
    fun statsRecordRouteAndLoad() {
        val rec = SupplyStatsRecorder()
        rec.recordRoute(Route.measure(listOf(0.0 to 0.0, 3.0 to 4.0)))
        rec.recordLoad(Load.allocate(listOf(1.0, 1.0, 2.0), 4.0))
        val s = rec.snapshot()
        assertEquals(1, s.routeCount)
        assertEquals(0, s.invalidCount)
        assertEquals(4.0 / 3.0, s.avgLoad, 1.0e-12)
    }

    /** 非法：空点列判 invalid，里程返 0。 */
    @Test
    fun routeEmptyPointsInvalid() {
        val r = Route.measure(emptyList())
        assertTrue(r.invalid)
        assertEquals(0.0, r.length, 1.0e-12)
    }

    /** 边界：只有一个站点无段可走，判 invalid。 */
    @Test
    fun routeSinglePointInvalid() {
        val r = Route.measure(listOf(1.0 to 2.0))
        assertTrue(r.invalid)
        assertEquals(0.0, r.length, 1.0e-12)
    }

    /** 边界：总需为 0 退均分，10 载重两节点各 5。 */
    @Test
    fun loadZeroDemandEqualSplit() {
        val l = Load.allocate(listOf(0.0, 0.0), 10.0)
        assertTrue(l.equalSplit)
        assertEquals(5.0, l.allocations[0], 1.0e-12)
        assertEquals(5.0, l.allocations[1], 1.0e-12)
    }

    /** 边界：需求表为空返全空结果，不除零。 */
    @Test
    fun loadEmptyDemandList() {
        val l = Load.allocate(emptyList(), 6.0)
        assertTrue(l.allocations.isEmpty())
        assertTrue(l.capped.isEmpty())
    }

    /** 边界：统计空基线四项归零。 */
    @Test
    fun statsEmptyBaseline() {
        val s = SupplyStats.Empty
        assertEquals(0, s.routeCount)
        assertEquals(0, s.invalidCount)
        assertEquals(0, s.cappedCount)
        assertEquals(0.0, s.avgLoad, 1.0e-12)
    }

    /** 非法：负需求按 0 计，不参与加权。 */
    @Test
    fun loadNegativeDemandTreatedZero() {
        val l = Load.allocate(listOf(-2.0, 2.0), 4.0)
        assertEquals(0.0, l.allocations[0], 1.0e-12)
        assertEquals(4.0, l.allocations[1], 1.0e-12)
    }

    /** 非法：负载重按 0 计，各节点分得 0。 */
    @Test
    fun loadNegativeCapacityZero() {
        val l = Load.allocate(listOf(1.0, 1.0), -4.0)
        assertTrue(l.allocations.all { it == 0.0 })
    }

    /** 边界：份额超过自身需求时压到需求值并标 capped。 */
    @Test
    fun loadCappedWhenShareExceedsNeed() {
        val l = Load.allocate(listOf(1.0, 3.0), 8.0)
        assertTrue(l.capped[0])
        assertTrue(l.capped[1])
        assertEquals(1.0, l.allocations[0], 1.0e-12)
        assertEquals(3.0, l.allocations[1], 1.0e-12)
    }

    /** 非法：非法路线计入 invalid 计数。 */
    @Test
    fun statsInvalidRouteCounted() {
        val rec = SupplyStatsRecorder()
        rec.recordRoute(Route.measure(emptyList()))
        val s = rec.snapshot()
        assertEquals(1, s.routeCount)
        assertEquals(1, s.invalidCount)
    }
}
