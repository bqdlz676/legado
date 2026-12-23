package io.legado.app.ui.map.crossing.engine

import io.legado.app.ui.map.crossing.model.ArmyType
import io.legado.app.ui.map.crossing.model.BattleStatus
import io.legado.app.ui.map.crossing.model.CorpsView
import io.legado.app.ui.map.crossing.model.EventAttribution
import io.legado.app.ui.map.crossing.model.EventEntry
import io.legado.app.ui.map.crossing.model.FactionRole
import io.legado.app.ui.map.crossing.model.Geo
import io.legado.app.ui.map.crossing.model.Morale
import io.legado.app.ui.map.crossing.model.TurnSnapshot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * CrossingBudget 预算核算单测（GOTY 单 14）：正常快照在预算内、空 / 退化不崩、超限如实上报且
 * 不改动原数据、同输入复算确定相等。纯 JVM，不引 Android / Compose。
 */
class CrossingBudgetTest {

    private fun corps(
        id: String,
        route: List<Geo> = emptyList(),
        alive: Boolean = true,
    ): CorpsView = CorpsView(
        id = id,
        name = "军-$id",
        sideId = "side-a",
        role = FactionRole.OWN,
        type = ArmyType.REGULAR,
        strength = 100.0,
        fatigue = 0.0,
        morale = Morale.STEADY,
        lat = 30.0,
        lng = 120.0,
        targetLat = null,
        targetLng = null,
        alive = alive,
        surrendered = false,
        route = route,
    )

    private fun events(n: Int): List<EventEntry> =
        List(n) { EventEntry(attribution = EventAttribution.NEUTRAL, text = "事件-$it") }

    private fun snapshot(corps: List<CorpsView>, events: List<EventEntry>): TurnSnapshot =
        TurnSnapshot(
            turn = 1,
            elapsedDays = 0,
            status = BattleStatus.ONGOING,
            winnerSide = null,
            corps = corps,
            events = events,
        )

    @Test
    fun `正常快照 corps 事件路线条目均在预算内`() {
        val routeA = listOf(Geo(30.0, 120.0), Geo(30.1, 120.1))
        val routeB = listOf(Geo(30.2, 120.2))
        val snap = snapshot(
            corps = listOf(corps("a", routeA), corps("b", routeB), corps("c")),
            events = events(10),
        )
        val report = CrossingBudget.analyze(snap)
        assertEquals(3, report.corpsCount)
        assertEquals(2, report.routeEntryCount)
        assertEquals(3, report.routePointCount)
        assertEquals(10, report.eventCount)
        assertFalse(report.overAny)
        assertFalse(report.overCorps)
        assertFalse(report.overRoutes)
        assertFalse(report.overEvents)
        assertEquals(emptyList<String>(), report.overLabels)
    }

    @Test
    fun `空与退化快照不崩且不计超预算`() {
        val empty = snapshot(corps = emptyList(), events = emptyList())
        val emptyReport = CrossingBudget.analyze(empty)
        assertEquals(0, emptyReport.corpsCount)
        assertEquals(0, emptyReport.routeEntryCount)
        assertEquals(0, emptyReport.eventCount)
        assertFalse(emptyReport.overAny)

        // 退化：军在册但全无路线、无事件条目。
        val degraded = snapshot(corps = listOf(corps("x", alive = false)), events = emptyList())
        val degradedReport = CrossingBudget.analyze(degraded)
        assertEquals(1, degradedReport.corpsCount)
        assertEquals(0, degradedReport.routeEntryCount)
        assertFalse(degradedReport.overAny)
    }

    @Test
    fun `超限输入如实上报标记且原快照数据未被修改`() {
        // 15 支军 > 12 上限；每条都带路线 → 路线条目 15 > 12；事件 100 > 96。
        val manyCorps = List(15) { i ->
            corps(id = "c$i", route = listOf(Geo(30.0 + i * 0.01, 120.0)))
        }
        val manyEvents = events(100)
        val snap = snapshot(corps = manyCorps, events = manyEvents)

        val report = CrossingBudget.analyze(snap)
        assertTrue(report.overCorps)
        assertTrue(report.overRoutes)
        assertTrue(report.overEvents)
        assertTrue(report.overAny)
        assertEquals(15, report.corpsCount)
        assertEquals(15, report.routeEntryCount)
        assertEquals(100, report.eventCount)

        // 不可变断言：核算后快照列表与字段原样保留，未被截断 / 改写。
        assertEquals(15, snap.corps.size)
        assertEquals(100, snap.events.size)
        assertEquals("c0", snap.corps.first().id)
        assertEquals("c14", snap.corps.last().id)
        assertEquals(1, snap.corps.first().route.size)
        assertEquals("事件-99", snap.events.last().text)
    }

    @Test
    fun `同一输入两次复算结果确定相等`() {
        val route = listOf(Geo(30.0, 120.0), Geo(30.1, 120.1), Geo(30.2, 120.2))
        val snap = snapshot(corps = listOf(corps("a", route), corps("b")), events = events(7))
        val first = CrossingBudget.analyze(snap)
        val second = CrossingBudget.analyze(snap)
        assertEquals(first, second)
        assertEquals(first.categories, second.categories)
    }

    @Test
    fun `类别按标签取值 重排顺序不改变语义归属`() {
        // categories 顺序打乱：取值仍按标签归属，不依赖下标位置。
        val reordered = listOf(
            CrossingBudget.BudgetCategory(
                label = CrossingBudget.LABEL_EVENTS,
                counted = 0,
                limit = CrossingBudget.MAX_EVENT_ENTRIES,
            ),
            CrossingBudget.BudgetCategory(
                label = CrossingBudget.LABEL_CORPS,
                counted = 15,
                limit = CrossingBudget.MAX_CORPS,
            ),
            CrossingBudget.BudgetCategory(
                label = CrossingBudget.LABEL_ROUTES,
                counted = 13,
                limit = CrossingBudget.MAX_ROUTE_ENTRIES,
            ),
        )
        val report = CrossingBudget.CrossingBudgetReport(
            turn = 1,
            corpsCount = 15,
            eventCount = 0,
            routeEntryCount = 13,
            routePointCount = 0,
            categories = reordered,
        )
        assertTrue(report.overCorps)
        assertTrue(report.overRoutes)
        assertFalse(report.overEvents)
    }
}
