package io.legado.app.ui.map.crossing.engine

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
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * M6 下令前风险预演单测（纯 JVM，不依赖 Android runtime）。
 *
 * 把守四条口径（对应交付断言）：
 * 1. 同输入复算结果确定相等（纯函数，无时钟 / 随机 / 态残留）。
 * 2. 单调性：疲劳更高、士气更低时，风险档位不得降低。
 * 3. 退化 / 缺失输入（null、溃散、投降、无兵力）回落安全档不抛。
 * 4. 未观测敌军（意图 / 坐标掩码为 null）只报盲区计数，结论不携带其姓名与坐标。
 */
class RiskPreviewTest {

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
    fun `同输入复算结果确定相等`() {
        val own = view("own", "A", FactionRole.OWN, lat = 0.0, lng = 0.0)
        val enemyGeo = projection.toGeo(Cell(17, 16))
        val enemy = view(
            "enemy", "B", FactionRole.ENEMY,
            intent = Intent.FIGHT,
            lat = enemyGeo.lat, lng = enemyGeo.lng,
            reportLat = enemyGeo.lat, reportLng = enemyGeo.lng,
        )

        val first = RiskPreview.preview(own, listOf(enemy), "clear", projection)
        val second = RiskPreview.preview(own, listOf(enemy), "clear", projection)

        assertEquals("同输入两次预演结论应逐字段相等", first, second)
        assertEquals("旗标集合也应确定相等", first.hazardFlags, second.hazardFlags)
    }

    @Test
    fun `单调性：疲劳升高 / 士气走低，风险档位不降低`() {
        val ownGeo = projection.toGeo(Cell(16, 16))
        val enemyGeo = projection.toGeo(Cell(17, 16))
        val enemy = view(
            "enemy", "B", FactionRole.ENEMY,
            intent = Intent.ADVANCE,
            lat = enemyGeo.lat, lng = enemyGeo.lng,
            reportLat = enemyGeo.lat, reportLng = enemyGeo.lng,
        )

        val fresh = RiskPreview.preview(
            view("own", "A", FactionRole.OWN, fatigue = 0.0, morale = Morale.HIGH,
                lat = ownGeo.lat, lng = ownGeo.lng),
            listOf(enemy), "clear", projection,
        )
        val worn = RiskPreview.preview(
            view("own", "A", FactionRole.OWN, fatigue = 4.5, morale = Morale.WAVERING,
                lat = ownGeo.lat, lng = ownGeo.lng),
            listOf(enemy), "clear", projection,
        )

        assertTrue("新鲜军接触预判应成立", fresh.contact)
        assertTrue("疲劳偏高且动摇的军接触后应判高危", worn.tier == RiskPreview.RiskTier.HAZARDOUS)
        assertTrue(
            "档位序数不得回落：fresh=${fresh.tier} worn=${worn.tier}",
            worn.tier.ordinal >= fresh.tier.ordinal,
        )

        // 无敌军参照：虚弱本身抬到可能接战，也不得低于安全档。
        val freshNoEnemy = RiskPreview.preview(
            view("own", "A", FactionRole.OWN, fatigue = 0.0, morale = Morale.HIGH),
            emptyList(), "clear", projection,
        )
        val wornNoEnemy = RiskPreview.preview(
            view("own", "A", FactionRole.OWN, fatigue = 4.5, morale = Morale.WAVERING),
            emptyList(), "clear", projection,
        )
        assertTrue("无敌军时新鲜军应为安全档", freshNoEnemy.tier == RiskPreview.RiskTier.SAFE)
        assertTrue(
            "无敌军时虚弱军档位不低于安全档",
            wornNoEnemy.tier.ordinal >= freshNoEnemy.tier.ordinal,
        )
    }

    @Test
    fun `退化与缺失输入回落安全档不抛`() {
        val nullSelected = RiskPreview.preview(null, emptyList(), "clear", projection)
        assertTrue("null 选中军回落安全档", nullSelected.tier == RiskPreview.RiskTier.SAFE)
        assertTrue("null 选中军标记退化", nullSelected.degraded)
        assertFalse("退化输入不判接触", nullSelected.contact)
        assertEquals("退化输入日行预算为 0", 0, nullSelected.reachBudgetCells)

        val dead = RiskPreview.preview(
            view("dead", "A", FactionRole.OWN, alive = false, strength = 0.0),
            emptyList(), null, null,
        )
        assertTrue("溃散军回落安全档", dead.tier == RiskPreview.RiskTier.SAFE && dead.degraded)

        val surrendered = RiskPreview.preview(
            view("capped", "A", FactionRole.OWN, surrendered = true),
            emptyList(), null, null,
        )
        assertTrue("投降军回落安全档", surrendered.tier == RiskPreview.RiskTier.SAFE && surrendered.degraded)

        val noStrength = RiskPreview.preview(
            view("weak", "A", FactionRole.OWN, strength = 0.0),
            emptyList(), null, null,
        )
        assertTrue("无兵力军回落安全档", noStrength.tier == RiskPreview.RiskTier.SAFE && noStrength.degraded)
    }

    @Test
    fun `未观测敌军只报盲区计数，结论不泄露其姓名与坐标`() {
        val ownGeo = projection.toGeo(Cell(16, 16))
        // 盲区敌军：意图 / 上报坐标随情报雾掩码为 null，仅带盲区占位文案。
        val blind = view(
            "blind-enemy", "B", FactionRole.ENEMY,
            intent = null,
            lat = 9.0, lng = 9.0,
            targetLat = null, targetLng = null,
            observed = false,
            reportLat = null, reportLng = null,
        )

        val result = RiskPreview.preview(
            view("own", "A", FactionRole.OWN, lat = ownGeo.lat, lng = ownGeo.lng),
            listOf(blind), "clear", projection,
        )

        assertEquals("盲区敌军计数为 1", 1, result.blindEnemyCount)
        assertEquals("已观测敌军计数为 0", 0, result.observedEnemyCount)
        assertFalse("盲区敌军不参与接触预判", result.contact)
        assertTrue("结论应带情报盲区旗标", result.hazardFlags.contains(RiskPreview.FLAG_INTEL_BLIND))

        // 结论为纯数值 / 标签结构：不回带盲区敌军的 id、姓名与掩码坐标。
        val rendered = result.toString()
        assertFalse("结论不得携带盲区敌军 id", rendered.contains("blind-enemy"))
        assertFalse("结论不得携带盲区敌军掩码坐标", rendered.contains("9.0"))
    }

    @Test
    fun `已观测敌军进入视野圈给出接触标记`() {
        val ownGeo = projection.toGeo(Cell(16, 16))
        val enemyGeo = projection.toGeo(Cell(17, 16))
        val enemy = view(
            "enemy", "B", FactionRole.ENEMY,
            intent = Intent.FIGHT,
            lat = enemyGeo.lat, lng = enemyGeo.lng,
            reportLat = enemyGeo.lat, reportLng = enemyGeo.lng,
        )

        val result = RiskPreview.preview(
            view("own", "A", FactionRole.OWN, lat = ownGeo.lat, lng = ownGeo.lng),
            listOf(enemy), "clear", projection,
        )

        assertTrue("相邻已观测敌军应判接触", result.contact)
        assertTrue("接触旗标应入结论", result.hazardFlags.contains(RiskPreview.FLAG_CONTACT))
        assertTrue("新鲜军接触判可能接战档", result.tier == RiskPreview.RiskTier.CONTACT)
    }
}
