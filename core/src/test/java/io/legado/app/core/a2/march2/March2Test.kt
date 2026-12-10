package io.legado.app.core.a2.march2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * march2 三件（Route / Pace / MarchStats）纯 JVM 单测。
 *
 * 口径回源生产件 KDoc：点少于 2 判 invalid 返空；相邻重合点去重标 degenerate；
 * 日程 ≤0 判 invalid 取 1；补给耗尽标 starved 就地停驻，后续日程照排不中断；
 * 里程累加有效路线，平均日程按程数摊。每条用例标注「改坏哪条规则会让它红」。
 */
class March2Test {

    /** 正常：两点直角边 3、4，折线里程为斜边 5。 */
    @Test
    fun twoPointRouteMeasuresHypotenuse() {
        val route = RoutePlanner.route(listOf(Waypoint(0.0, 0.0), Waypoint(3.0, 4.0)))
        assertFalse(route.invalid)
        assertFalse(route.degenerate)
        assertEquals(5.0, route.length, 1e-9)
        assertEquals(2, route.points.size)
    }

    /** 正常：三段折线里程逐段累加（5 + 2）。 */
    @Test
    fun multiPointRouteSumsSegments() {
        val route = RoutePlanner.route(
            listOf(Waypoint(0.0, 0.0), Waypoint(3.0, 4.0), Waypoint(3.0, 6.0)),
        )
        assertEquals(7.0, route.length, 1e-9)
        assertEquals(3, route.points.size)
    }

    /** 去重：相邻重合点压成一点，标 degenerate 并记 removedCount，走向不变。 */
    @Test
    fun consecutiveDuplicatesRemoved() {
        val route = RoutePlanner.route(
            listOf(Waypoint(0.0, 0.0), Waypoint(0.0, 0.0), Waypoint(1.0, 0.0)),
        )
        assertTrue(route.degenerate)
        assertFalse(route.invalid)
        assertEquals(1, route.removedCount)
        assertEquals(2, route.points.size)
        assertEquals(1.0, route.length, 1e-9)
    }

    /** 非法输入：只有一个点，构不成折线，判 invalid 返空表。 */
    @Test
    fun singlePointRouteIsInvalid() {
        val route = RoutePlanner.route(listOf(Waypoint(1.0, 2.0)))
        assertTrue(route.invalid)
        assertTrue(route.points.isEmpty())
        assertEquals(0.0, route.length, 1e-9)
    }

    /** 边界：整串点两两重合，去重后不足两点，仍判 invalid；去重事实标 degenerate。 */
    @Test
    fun allDuplicatesReduceToInvalid() {
        val route = RoutePlanner.route(
            listOf(Waypoint(2.0, 2.0), Waypoint(2.0, 2.0)),
        )
        assertTrue(route.invalid)
        assertTrue(route.degenerate)
        assertEquals(1, route.removedCount)
        assertTrue(route.points.isEmpty())
    }

    /** 正常：补给充足两日按里程推进，逐日扣粮，未断粮、未停驻。 */
    @Test
    fun marchAdvancesWhileSuppliesLast() {
        val pace = PaceMarcher.march(
            schedule = 2, distances = listOf(2.0, 3.0),
            supply = 5.0, dailyConsumption = 1.0,
        )
        assertFalse(pace.invalid)
        assertFalse(pace.starved)
        assertEquals(0, pace.haltedDays)
        assertEquals(2, pace.entries.size)
        assertEquals(2.0, pace.entries[0].distance, 1e-9)
        assertEquals(4.0, pace.entries[0].supplyLeft, 1e-9)
        assertEquals(3.0, pace.entries[1].distance, 1e-9)
        assertEquals(3.0, pace.entries[1].supplyLeft, 1e-9)
    }

    /** 耗尽：当日补给不够一日之耗，标 starved 就地停驻，里程记 0、余量清零。 */
    @Test
    fun insufficientSupplyHaltsDay() {
        val pace = PaceMarcher.march(
            schedule = 1, distances = listOf(2.0),
            supply = 1.0, dailyConsumption = 2.0,
        )
        assertTrue(pace.starved)
        assertTrue(pace.entries[0].starved)
        assertTrue(pace.entries[0].halted)
        assertEquals(0.0, pace.entries[0].distance, 1e-9)
        assertEquals(0.0, pace.entries[0].supplyLeft, 1e-9)
    }

    /** 不中断：断粮后后续日程照排，每日停驻，entries 仍排满整程。 */
    @Test
    fun haltedMarchKeepsRemainingSchedule() {
        val pace = PaceMarcher.march(
            schedule = 3, distances = listOf(1.0, 1.0, 1.0),
            supply = 1.0, dailyConsumption = 2.0,
        )
        assertTrue(pace.starved)
        assertEquals(3, pace.entries.size)
        assertEquals(3, pace.haltedDays)
        assertTrue(pace.entries.all { it.halted && it.distance == 0.0 })
    }

    /** 非法输入：日程 ≤0 判 invalid，兜底取 1 日。 */
    @Test
    fun nonPositiveScheduleFallsBackToOne() {
        val pace = PaceMarcher.march(
            schedule = 0, distances = emptyList(),
            supply = 3.0, dailyConsumption = 1.0,
        )
        assertTrue(pace.invalid)
        assertEquals(1, pace.days)
        assertEquals(1, pace.entries.size)
    }

    /** 边界：里程表短于日程，缺日里程补 0，不越界取值。 */
    @Test
    fun missingDistanceDefaultsToZero() {
        val pace = PaceMarcher.march(
            schedule = 2, distances = listOf(1.0),
            supply = 5.0, dailyConsumption = 1.0,
        )
        assertEquals(0.0, pace.entries[1].distance, 1e-9)
    }

    /** 非法输入：日耗 ≤0 兜底取默认值，补给不会永不扣减。 */
    @Test
    fun nonPositiveConsumptionFallsBackToDefault() {
        val pace = PaceMarcher.march(
            schedule = 1, distances = listOf(1.0),
            supply = 2.0, dailyConsumption = 0.0,
        )
        assertEquals(1.0, pace.entries[0].supplyLeft, 1e-9)
        assertFalse(pace.entries[0].starved)
    }

    /** 正常：统计累计路线数、总里程、degenerate / starved / invalid 计数与平均日程。 */
    @Test
    fun recorderAggregatesMarchFacts() {
        val recorder = MarchStatsRecorder()
        val goodRoute = RoutePlanner.route(listOf(Waypoint(0.0, 0.0), Waypoint(3.0, 4.0)))
        val goodPace = PaceMarcher.march(2, listOf(2.0, 3.0), 5.0, 1.0)
        recorder.record(goodRoute, goodPace)

        val badRoute = RoutePlanner.route(
            listOf(Waypoint(0.0, 0.0), Waypoint(0.0, 0.0), Waypoint(1.0, 0.0)),
        )
        val badPace = PaceMarcher.march(1, listOf(1.0), 1.0, 2.0)
        recorder.record(badRoute, badPace)

        val stats = recorder.snapshot()
        assertEquals(2, stats.routeCount)
        assertEquals(6.0, stats.totalDistance, 1e-9)
        assertEquals(1, stats.degenerateCount)
        assertEquals(1, stats.starvedCount)
        assertEquals(0, stats.invalidCount)
        assertEquals(1.5, stats.avgSchedule, 1e-9)
    }

    /** 边界：无记录快照归零，里程与平均日程为 0，不除零。 */
    @Test
    fun emptyRecorderIsZeroBaseline() {
        val stats = MarchStatsRecorder().snapshot()
        assertEquals(0, stats.routeCount)
        assertEquals(0.0, stats.totalDistance, 1e-9)
        assertEquals(0.0, stats.avgSchedule, 1e-9)
    }
}
