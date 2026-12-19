package io.legado.app.ui.map.crossing.shell

import io.legado.app.ui.map.crossing.engine.CrossingBudgetReporter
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
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * P3-19 壳层预算标记位单测（纯 JVM，不启 Compose 运行时）。
 *
 * 把守：未超限（含空 / 退化快照）返回 null；超限只列 over == true 的类，标签沿用 corps / routes /
 * events 键名，实数与阈值原样写出；多类超限时次序与上报 categories 一致；未超限类不进文本；
 * 标记标签与上报视图 overLabels 同源；快照入口与视图入口派生一致。阈值 / 计数口径不在本层重复覆盖。
 */
class BudgetMarkerWireTest {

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

    /** ① 空快照：三类计数为 0、未超限，标记为 null（静默不占位）。 */
    @Test
    fun `空快照未超限返回 null`() {
        val view = CrossingBudgetReporter.report(snapshot(corps = emptyList(), events = emptyList()))

        assertFalse(view.overAny)
        assertNull(BudgetMarkerWire.marker(view))
        assertNull(BudgetMarkerWire.marker(snapshot(corps = emptyList(), events = emptyList())))
    }

    /** ② 退化快照：军在册但已出局、无路线、无事件，未超限，标记为 null。 */
    @Test
    fun `退化快照未超限返回 null`() {
        val snap = snapshot(corps = listOf(corps("x", alive = false)), events = emptyList())

        assertNull(BudgetMarkerWire.marker(CrossingBudgetReporter.report(snap)))
        assertNull(BudgetMarkerWire.marker(snap))
    }

    /** ③ 超棋子上限：标 corps，短句写出实际 counted 15 与阈值 12，不四舍五入。 */
    @Test
    fun `超棋子上限标记 corps 且写出实际计数与阈值`() {
        val snap = snapshot(corps = List(15) { i -> corps(id = "c$i") }, events = emptyList())
        val view = CrossingBudgetReporter.report(snap)
        val marker = BudgetMarkerWire.marker(view)

        assertNotNull(marker)
        assertTrue(marker!!.line.contains("corps 15/12"))
        assertFalse(marker.line.contains("routes"))
        assertFalse(marker.line.contains("events"))
        assertEquals(listOf(CrossingBudgetReporter.LABEL_CORPS), marker.overLabels)
    }

    /** ④ 超路线条目上限：标 routes，短句写出实际 counted 13 与阈值 12。 */
    @Test
    fun `超路线条目上限标记 routes 且写出实际计数与阈值`() {
        val routed = List(13) { i ->
            corps(id = "r$i", route = listOf(Geo(30.0 + i * 0.01, 120.0)))
        }
        val snap = snapshot(corps = routed, events = emptyList())
        val marker = BudgetMarkerWire.marker(CrossingBudgetReporter.report(snap))

        assertNotNull(marker)
        assertTrue(marker!!.line.contains("routes 13/12"))
        assertTrue(marker.overLabels.contains(CrossingBudgetReporter.LABEL_ROUTES))
    }

    /** ⑤ 超事件上限：标 events，短句写出实际 counted 100 与阈值 96。 */
    @Test
    fun `超事件上限标记 events 且写出实际计数与阈值`() {
        val snap = snapshot(
            corps = listOf(corps("a"), corps("b"), corps("c")),
            events = events(100),
        )
        val marker = BudgetMarkerWire.marker(CrossingBudgetReporter.report(snap))

        assertNotNull(marker)
        assertTrue(marker!!.line.contains("events 100/96"))
        assertEquals(listOf(CrossingBudgetReporter.LABEL_EVENTS), marker.overLabels)
    }

    /** ⑥ 多类同时超限：三类全列，短句次序与上报 categories 一致（corps → routes → events）。 */
    @Test
    fun `多类超限全列且顺序与 categories 一致`() {
        val snap = snapshot(
            corps = List(15) { i -> corps(id = "m$i", route = listOf(Geo(30.0 + i * 0.01, 120.0))) },
            events = events(100),
        )
        val view = CrossingBudgetReporter.report(snap)
        val marker = BudgetMarkerWire.marker(view)

        assertNotNull(marker)
        val segments = marker!!.line.removePrefix("预算超限：").split(" · ")
        assertEquals(
            listOf("corps 15/12", "routes 15/12", "events 100/96"),
            segments,
        )
        assertEquals(
            listOf(
                CrossingBudgetReporter.LABEL_CORPS,
                CrossingBudgetReporter.LABEL_ROUTES,
                CrossingBudgetReporter.LABEL_EVENTS,
            ),
            marker.overLabels,
        )
    }

    /** ⑦ 仅 events 超限时：未超限的 corps / routes 不出现在文本里。 */
    @Test
    fun `未超限类不出现在文本里`() {
        val snap = snapshot(
            corps = listOf(corps("a"), corps("b"), corps("c")),
            events = events(100),
        )
        val marker = BudgetMarkerWire.marker(CrossingBudgetReporter.report(snap))

        assertNotNull(marker)
        assertTrue(marker!!.line.contains("events 100/96"))
        assertFalse(marker.line.contains("corps"))
        assertFalse(marker.line.contains("routes"))
    }

    /** ⑧ 标记标签与上报视图 overLabels 同源一致；快照入口与视图入口派生结果相同。 */
    @Test
    fun `标签与 overLabels 同源且两入口派生一致`() {
        val snap = snapshot(
            corps = List(15) { i -> corps(id = "s$i", route = listOf(Geo(30.0 + i * 0.01, 120.0))) },
            events = events(100),
        )
        val view = CrossingBudgetReporter.report(snap)
        val fromView = BudgetMarkerWire.marker(view)
        val fromSnapshot = BudgetMarkerWire.marker(snap)

        assertNotNull(fromView)
        assertEquals(view.overLabels, fromView!!.overLabels)
        assertEquals(fromView, fromSnapshot)
        assertEquals(fromView.line, fromSnapshot!!.line)
    }
}
