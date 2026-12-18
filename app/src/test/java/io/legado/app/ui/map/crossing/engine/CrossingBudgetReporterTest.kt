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
 * CrossingBudgetReporter 上报映射单测（P3-19 任务卡 19 验收断言）。
 *
 * 逐例核对：空 / 退化快照三类计数为 0、`overAny=false`；超 MAX_CORPS 标 corps；
 * 超 MAX_ROUTE_ENTRIES 标 routes；超 MAX_EVENT_ENTRIES 标 events；`overLabels` 只含超限类；
 * 视图不复制快照列表、不修改入参。纯 JVM，不引 Android / Compose。
 */
class CrossingBudgetReporterTest {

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
    fun `空快照三类计数为零且不超预算`() {
        val snap = snapshot(corps = emptyList(), events = emptyList())
        val view = CrossingBudgetReporter.report(snap)

        assertEquals(0, view.categories.first { it.label == CrossingBudgetReporter.LABEL_CORPS }.counted)
        assertEquals(0, view.categories.first { it.label == CrossingBudgetReporter.LABEL_ROUTES }.counted)
        assertEquals(0, view.categories.first { it.label == CrossingBudgetReporter.LABEL_EVENTS }.counted)
        assertFalse(view.overAny)
        assertEquals(emptyList<String>(), view.overLabels)
    }

    @Test
    fun `退化快照无路线无事件不超预算`() {
        // 退化：军在册但已出局、无路线；事件日志为空表。
        val snap = snapshot(corps = listOf(corps("x", alive = false)), events = emptyList())
        val view = CrossingBudgetReporter.report(snap)

        assertEquals(1, view.categories.first { it.label == CrossingBudgetReporter.LABEL_CORPS }.counted)
        assertEquals(0, view.categories.first { it.label == CrossingBudgetReporter.LABEL_ROUTES }.counted)
        assertEquals(0, view.categories.first { it.label == CrossingBudgetReporter.LABEL_EVENTS }.counted)
        assertFalse(view.overAny)
        assertEquals(emptyList<String>(), view.overLabels)
    }

    @Test
    fun `超棋子上限标记 corps 超限`() {
        // 15 支军 > MAX_CORPS(12)；均无路线、无事件，只让 corps 一类超限。
        val manyCorps = List(15) { i -> corps(id = "c$i") }
        val snap = snapshot(corps = manyCorps, events = emptyList())
        val view = CrossingBudgetReporter.report(snap)

        val corpsCategory = view.categories.first { it.label == CrossingBudgetReporter.LABEL_CORPS }
        assertTrue(corpsCategory.over)
        assertEquals(15, corpsCategory.counted)
        assertTrue(view.overAny)
        assertTrue(view.overLabels.contains(CrossingBudgetReporter.LABEL_CORPS))
    }

    @Test
    fun `超路线条目上限标记 routes 超限`() {
        // 13 支军各带一条路线 > MAX_ROUTE_ENTRIES(12)；路线条目是在册军的子集，
        // 故 routes 超限时 corps 一并超限，本用例只核对 routes 标签如实出现。
        val routed = List(13) { i ->
            corps(id = "r$i", route = listOf(Geo(30.0 + i * 0.01, 120.0)))
        }
        val snap = snapshot(corps = routed, events = emptyList())
        val view = CrossingBudgetReporter.report(snap)

        val routesCategory = view.categories.first { it.label == CrossingBudgetReporter.LABEL_ROUTES }
        assertTrue(routesCategory.over)
        assertEquals(13, routesCategory.counted)
        assertTrue(view.overAny)
        assertTrue(view.overLabels.contains(CrossingBudgetReporter.LABEL_ROUTES))
    }

    @Test
    fun `超事件上限标记 events 超限`() {
        // 3 支军、100 条事件 > MAX_EVENT_ENTRIES(96)；只让 events 一类超限。
        val snap = snapshot(corps = listOf(corps("a"), corps("b"), corps("c")), events = events(100))
        val view = CrossingBudgetReporter.report(snap)

        val eventsCategory = view.categories.first { it.label == CrossingBudgetReporter.LABEL_EVENTS }
        assertTrue(eventsCategory.over)
        assertEquals(100, eventsCategory.counted)
        assertTrue(view.overAny)
        assertTrue(view.overLabels.contains(CrossingBudgetReporter.LABEL_EVENTS))
    }

    @Test
    fun `overLabels 只包含超限类`() {
        // 仅 events 超限：标签表必须恰好等于 events，不得夹带 corps / routes。
        val eventsOnly = snapshot(
            corps = listOf(corps("a"), corps("b"), corps("c")),
            events = events(100),
        )
        val eventsOnlyView = CrossingBudgetReporter.report(eventsOnly)
        assertEquals(listOf(CrossingBudgetReporter.LABEL_EVENTS), eventsOnlyView.overLabels)

        // 三类同时超限：标签表必须恰好三类齐全，顺序与核算器 categories 一致。
        val mixed = snapshot(
            corps = List(15) { i -> corps(id = "m$i", route = listOf(Geo(30.0 + i * 0.01, 120.0))) },
            events = events(100),
        )
        val mixedView = CrossingBudgetReporter.report(mixed)
        assertEquals(
            listOf(
                CrossingBudgetReporter.LABEL_CORPS,
                CrossingBudgetReporter.LABEL_ROUTES,
                CrossingBudgetReporter.LABEL_EVENTS,
            ),
            mixedView.overLabels,
        )
    }

    @Test
    fun `上报视图不复制快照列表且不修改入参`() {
        val manyCorps = List(15) { i ->
            corps(id = "c$i", route = listOf(Geo(30.0 + i * 0.01, 120.0)))
        }
        val manyEvents = events(100)
        val snap = snapshot(corps = manyCorps, events = manyEvents)

        // 两次派生：快照入参在映射前后原样保留，未被截断 / 改写。
        val first = CrossingBudgetReporter.report(snap)
        assertEquals(15, snap.corps.size)
        assertEquals(100, snap.events.size)
        assertEquals("c0", snap.corps.first().id)
        assertEquals("c14", snap.corps.last().id)
        assertEquals(1, snap.corps.first().route.size)
        assertEquals("事件-99", snap.events.last().text)

        val second = CrossingBudgetReporter.report(CrossingBudget.analyze(snap))
        assertEquals(first, second)
        assertEquals(first.categories, second.categories)
    }

    @Test
    fun `快照入口与核算结论入口派生结果一致`() {
        val snap = snapshot(
            corps = listOf(corps("a", listOf(Geo(30.0, 120.0), Geo(30.1, 120.1))), corps("b")),
            events = events(7),
        )
        val fromSnapshot = CrossingBudgetReporter.report(snap)
        val fromAnalysis = CrossingBudgetReporter.report(CrossingBudget.analyze(snap))
        assertEquals(fromSnapshot, fromAnalysis)
        assertFalse(fromSnapshot.overAny)
        assertEquals(emptyList<String>(), fromSnapshot.overLabels)
    }
}
