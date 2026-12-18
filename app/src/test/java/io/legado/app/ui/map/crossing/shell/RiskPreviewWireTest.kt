package io.legado.app.ui.map.crossing.shell

import io.legado.app.ui.map.crossing.engine.RiskPreview
import io.legado.app.ui.map.crossing.model.ArmyType
import io.legado.app.ui.map.crossing.model.Cell
import io.legado.app.ui.map.crossing.model.CorpsView
import io.legado.app.ui.map.crossing.model.FactionRole
import io.legado.app.ui.map.crossing.model.Geo
import io.legado.app.ui.map.crossing.model.Intent
import io.legado.app.ui.map.crossing.model.Morale
import io.legado.app.ui.map.crossing.model.TerrainFocus
import io.legado.app.ui.map.crossing.terrain.GeoProjection
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * GOTY-37 接线层纯函数单测（纯 JVM，不依赖 Compose 运行时）。
 *
 * 把守三条口径：
 * 1. 三档输出随输入变化：新鲜无敌军＝安全，相邻已观测敌军＝可能接战，士气溃散＝高危冒进；
 *    档位短标签三档互不相同。
 * 2. 空 / 异常输入（null 选中军、溃散、投降、无兵力）回落安全档且不抛异常。
 * 3. 不改输入：预演后敌军表规模与选中军字段原样保留；盲区敌军只计数，文案不回带其 id 与坐标。
 */
class RiskPreviewWireTest {

    private companion object {
        const val GRID_N: Int = 32
    }

    private val focus = TerrainFocus(Geo(0.0, 0.0), 50.0)
    private val projection = GeoProjection(focus, GRID_N)

    private fun view(
        id: String,
        sideId: String,
        role: FactionRole,
        type: ArmyType = ArmyType.REGULAR,
        strength: Double = 100.0,
        fatigue: Double = 0.0,
        morale: Morale = Morale.HIGH,
        intent: Intent? = Intent.HOLD,
        lat: Double = 0.0,
        lng: Double = 0.0,
        targetLat: Double? = null,
        targetLng: Double? = null,
        alive: Boolean = true,
        surrendered: Boolean = false,
        observed: Boolean = true,
        reportLat: Double? = null,
        reportLng: Double? = null,
        routeDegraded: Boolean = false,
        exposed: Boolean = false,
    ): CorpsView = CorpsView(
        id = id,
        name = id,
        sideId = sideId,
        role = role,
        type = type,
        strength = strength,
        fatigue = fatigue,
        morale = morale,
        intent = intent,
        lat = lat,
        lng = lng,
        targetLat = targetLat,
        targetLng = targetLng,
        alive = alive,
        surrendered = surrendered,
        route = emptyList(),
        observed = observed,
        reportLat = reportLat,
        reportLng = reportLng,
        routeDegraded = routeDegraded,
        exposed = exposed,
    )

    @Test
    fun `三档风险随输入变化且档位标签互不相同`() {
        val ownGeo = projection.toGeo(Cell(16, 16))
        val enemyGeo = projection.toGeo(Cell(17, 16))
        val enemy = view(
            "enemy", "B", FactionRole.ENEMY,
            intent = Intent.FIGHT,
            lat = enemyGeo.lat, lng = enemyGeo.lng,
            reportLat = enemyGeo.lat, reportLng = enemyGeo.lng,
        )

        val safe = RiskPreviewWire.assessSelection(
            view("own", "A", FactionRole.OWN, lat = ownGeo.lat, lng = ownGeo.lng),
            emptyList(), "clear", projection,
        )
        val contact = RiskPreviewWire.assessSelection(
            view("own", "A", FactionRole.OWN, lat = ownGeo.lat, lng = ownGeo.lng),
            listOf(enemy), "clear", projection,
        )
        val hazardous = RiskPreviewWire.assessSelection(
            view("own", "A", FactionRole.OWN, morale = Morale.BROKEN,
                lat = ownGeo.lat, lng = ownGeo.lng),
            listOf(enemy), "clear", projection,
        )

        assertEquals("新鲜无敌军应为安全档", RiskPreview.RiskTier.SAFE, safe.tier)
        assertEquals("相邻已观测敌军应判可能接战", RiskPreview.RiskTier.CONTACT, contact.tier)
        assertEquals("士气溃散应判高危冒进", RiskPreview.RiskTier.HAZARDOUS, hazardous.tier)

        val labels = setOf(
            RiskPreviewWire.tierLabel(RiskPreview.RiskTier.SAFE),
            RiskPreviewWire.tierLabel(RiskPreview.RiskTier.CONTACT),
            RiskPreviewWire.tierLabel(RiskPreview.RiskTier.HAZARDOUS),
        )
        assertEquals("三档档位标签应互不相同", 3, labels.size)

        assertTrue("安全档文案应含安全标签", RiskPreviewWire.summarize(safe).contains("安全"))
        assertTrue("接触档文案应含可能接战标签", RiskPreviewWire.summarize(contact).contains("可能接战"))
        assertTrue("高危档文案应含高危冒进标签", RiskPreviewWire.summarize(hazardous).contains("高危冒进"))
    }

    @Test
    fun `空与异常输入回落安全档且不抛`() {
        val nullSelected = RiskPreviewWire.assessSelection(null, emptyList(), null, null)
        assertEquals("null 选中军回落安全档", RiskPreview.RiskTier.SAFE, nullSelected.tier)
        assertTrue("null 选中军标记退化", nullSelected.degraded)
        assertFalse("退化输入不判接触", nullSelected.contact)
        // 文案对退化输入同样可生成，不抛异常。
        assertTrue(RiskPreviewWire.summarize(nullSelected).contains("安全"))

        val dead = RiskPreviewWire.assessSelection(
            view("dead", "A", FactionRole.OWN, alive = false, strength = 0.0),
            emptyList(), null, null,
        )
        assertTrue("溃散军回落安全档", dead.tier == RiskPreview.RiskTier.SAFE && dead.degraded)

        val surrendered = RiskPreviewWire.assessSelection(
            view("capped", "A", FactionRole.OWN, surrendered = true),
            emptyList(), null, null,
        )
        assertTrue("投降军回落安全档", surrendered.tier == RiskPreview.RiskTier.SAFE && surrendered.degraded)

        val noStrength = RiskPreviewWire.assessSelection(
            view("weak", "A", FactionRole.OWN, strength = 0.0),
            emptyList(), null, null,
        )
        assertTrue("无兵力军回落安全档", noStrength.tier == RiskPreview.RiskTier.SAFE && noStrength.degraded)
    }

    @Test
    fun `预演不改输入且盲区不泄露敌军身份坐标`() {
        val ownGeo = projection.toGeo(Cell(16, 16))
        val own = view("own", "A", FactionRole.OWN, lat = ownGeo.lat, lng = ownGeo.lng)
        // 盲区敌军：意图 / 上报坐标随情报雾掩码为 null，仅带盲区占位文案。
        val blind = view(
            "blind-enemy", "B", FactionRole.ENEMY,
            intent = null,
            lat = 9.0, lng = 9.0,
            targetLat = null, targetLng = null,
            observed = false,
            reportLat = null, reportLng = null,
        )
        val enemies = listOf(blind)

        val enemyCountBefore = enemies.size
        val strengthBefore = own.strength
        val fatigueBefore = own.fatigue
        val moraleBefore = own.morale

        val result = RiskPreviewWire.assessSelection(own, enemies, "clear", projection)

        assertEquals("预演后敌军表规模不变", enemyCountBefore, enemies.size)
        assertEquals("预演不改选中军兵力", strengthBefore, own.strength, 0.0)
        assertEquals("预演不改选中军疲劳", fatigueBefore, own.fatigue, 0.0)
        assertEquals("预演不改选中军士气", moraleBefore, own.morale)

        assertEquals("盲区敌军计数为 1", 1, result.blindEnemyCount)
        assertEquals("已观测敌军计数为 0", 0, result.observedEnemyCount)

        val rendered = RiskPreviewWire.summarize(result)
        assertFalse("文案不得携带盲区敌军 id", rendered.contains("blind-enemy"))
        assertFalse("文案不得携带盲区敌军掩码坐标", rendered.contains("9.0"))
        assertNotEquals("结论不得退化为空文案", "", rendered)
    }
}
