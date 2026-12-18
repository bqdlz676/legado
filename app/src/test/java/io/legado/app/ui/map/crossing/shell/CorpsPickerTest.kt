package io.legado.app.ui.map.crossing.shell

import io.legado.app.ui.map.crossing.model.ArmyType
import io.legado.app.ui.map.crossing.model.CorpsView
import io.legado.app.ui.map.crossing.model.FactionRole
import io.legado.app.ui.map.crossing.model.Geo
import io.legado.app.ui.map.crossing.model.Intent
import io.legado.app.ui.map.crossing.model.Morale
import io.legado.app.ui.map.crossing.model.TerrainFocus
import io.legado.app.ui.map.crossing.terrain.GeoProjection
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * P1-6 棋子拾取纯函数单测（纯 JVM，不启 Compose 运行时）。
 *
 * 锁定卡片验收锚点：半径内命中最近活军；盲区棋子只按 reportLat/Lng 定位；越界 / 空链返回 null；
 * 同格多支按规则选定一支；已观测与未观测分支不串字段；补给 null 不出现在可渲染文案里。
 */
class CorpsPickerTest {

    private val focus = TerrainFocus(Geo(0.0, 0.0), 50.0)
    private val projection = GeoProjection(focus, 32)
    private val radiusMeters = PICK_RADIUS_CELLS * projection.cellSizeMeters

    private fun view(
        id: String,
        name: String = id,
        sideId: String = "A",
        role: FactionRole = FactionRole.OWN,
        lat: Double = 0.0,
        lng: Double = 0.0,
        observed: Boolean = true,
        reportLat: Double? = null,
        reportLng: Double? = null,
        reportRadiusCells: Int? = null,
        blindZoneLabel: String? = null,
        alive: Boolean = true,
        surrendered: Boolean = false,
        strength: Double = 5.0,
        fatigue: Double = 1.0,
        morale: Morale = Morale.STEADY,
        intent: Intent? = Intent.HOLD,
        supply: Int? = null,
        supplyCutTurns: Int? = null,
        highGround: Boolean = false,
        exposed: Boolean = false,
    ) = CorpsView(
        id = id,
        name = name,
        sideId = sideId,
        role = role,
        type = ArmyType.REGULAR,
        strength = strength,
        fatigue = fatigue,
        morale = morale,
        intent = intent,
        lat = lat,
        lng = lng,
        targetLat = null,
        targetLng = null,
        alive = alive,
        surrendered = surrendered,
        route = emptyList(),
        observed = observed,
        reportLat = reportLat,
        reportLng = reportLng,
        reportRadiusCells = reportRadiusCells,
        blindZoneLabel = blindZoneLabel,
        routeDegraded = false,
        exposed = exposed,
        supply = supply,
        supplyCutTurns = supplyCutTurns,
        highGround = highGround,
    )

    @Test
    fun `pick nearest alive corps within hit radius`() {
        val near = view("own-near", lat = 0.0, lng = 0.0)
        val far = view("own-far", lat = 0.08, lng = 0.0)
        val pick = pickCorps(Geo(0.001, 0.001), listOf(near, far), projection, radiusMeters)
        assertEquals("own-near", pick?.corps?.id)
    }

    @Test
    fun `blind corps located only by report coordinates`() {
        val blind = view(
            "enemy-blind",
            role = FactionRole.ENEMY,
            lat = Double.NaN,
            lng = Double.NaN,
            observed = false,
            reportLat = 0.01,
            reportLng = 0.0,
            blindZoneLabel = "情报空白区：方位不明",
        )
        val pick = pickCorps(Geo(0.01, 0.0), listOf(blind), projection, radiusMeters)
        assertEquals("enemy-blind", pick?.corps?.id)
        assertEquals(0.01, pick?.location?.lat ?: Double.NaN, 1e-9)
    }

    @Test
    fun `null when chain empty or tap geo out of bounds`() {
        assertNull(pickCorps(Geo(0.0, 0.0), emptyList(), projection, radiusMeters))
        assertNull(
            pickCorps(Geo(Double.NaN, 0.0), listOf(view("x")), projection, radiusMeters),
        )
    }

    @Test
    fun `same cell tie keeps first listed corps`() {
        val first = view("first", lat = 0.0, lng = 0.0)
        val second = view("second", lat = 0.0, lng = 0.0)
        val pick = pickCorps(Geo(0.0, 0.0), listOf(first, second), projection, radiusMeters)
        assertEquals("first", pick?.corps?.id)
    }

    @Test
    fun `observed and unobserved branches do not cross fields`() {
        val blind = view(
            "enemy-blind",
            role = FactionRole.ENEMY,
            lat = Double.NaN,
            lng = Double.NaN,
            observed = false,
            reportLat = 0.01,
            reportLng = 0.0,
            supply = null,
            supplyCutTurns = null,
            highGround = false,
            intent = null,
        )
        val seen = view("own-seen", supply = 3, supplyCutTurns = 0, highGround = true)
        val blindPick = pickCorps(Geo(0.01, 0.0), listOf(blind, seen), projection, radiusMeters)
        assertEquals("enemy-blind", blindPick?.corps?.id)
        // 未观测分支：补给 / 断粮 / 据高 / 意图保持掩码 null 或 false，不串入已观测值。
        assertNull(blindPick?.corps?.supply)
        assertNull(blindPick?.corps?.supplyCutTurns)
        assertFalse(blindPick?.corps?.highGround ?: true)
        assertNull(blindPick?.corps?.intent)
        assertFalse(blindPick?.corps?.observed ?: true)

        val seenPick = pickCorps(Geo(0.0, 0.0), listOf(blind, seen), projection, radiusMeters)
        assertEquals("own-seen", seenPick?.corps?.id)
        assertEquals(3, seenPick?.corps?.supply)
        assertTrue(seenPick?.corps?.highGround ?: false)
    }

    @Test
    fun `null supply omitted from renderable detail lines`() {
        val blind = view(
            "enemy-blind",
            role = FactionRole.ENEMY,
            observed = false,
            reportLat = 0.01,
            reportLng = 0.0,
            blindZoneLabel = "情报空白区：方位不明",
            supply = null,
            supplyCutTurns = null,
            highGround = false,
        )
        val blindDetail = buildCorpsDetail(blind)
        val labels = blindDetail.lines.map { it.label }
        assertFalse(labels.contains("补给"))
        assertFalse(labels.contains("断粮"))
        assertFalse(labels.contains("据高"))
        assertTrue(blindDetail.semantics.contains("情报空白区：方位不明"))

        val seen = view("own-seen", supply = 3, supplyCutTurns = 2, highGround = true, exposed = true)
        val seenDetail = buildCorpsDetail(seen)
        val seenLabels = seenDetail.lines.map { it.label }
        assertTrue(seenLabels.contains("补给"))
        assertTrue(seenLabels.contains("断粮"))
        assertTrue(seenLabels.contains("据高"))
        assertTrue(seenDetail.lines.any { it.label == "补给" && it.value == "等级 3" })
    }

    @Test
    fun `dead or surrendered corps is not pickable`() {
        val dead = view("dead", alive = false)
        val surrendered = view("surrendered", surrendered = true)
        assertNull(pickCorps(Geo(0.0, 0.0), listOf(dead), projection, radiusMeters))
        assertNull(pickCorps(Geo(0.0, 0.0), listOf(surrendered), projection, radiusMeters))
    }
}
