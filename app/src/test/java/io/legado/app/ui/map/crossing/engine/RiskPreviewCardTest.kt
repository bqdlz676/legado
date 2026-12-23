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
 * P2-9 风险预演只读卡映射单测（纯 JVM，不依赖 Android runtime）。
 *
 * 把守验收锚点：
 * 1. 三档 tier 各落对应卡面文案（预估口径）。
 * 2. degraded=true 回落安全档并挂 DEGRADED 旗标文案。
 * 3. 盲区计数单独成项，不串入已观测列表，不泄露盲区姓名。
 * 4. hazardFlags 按标签去重稳定展示。
 * 5. reachBudgetCells 原值透传，不四舍五入改写。
 * 6. 天气 null / projection null 两分支不抛异常（CONTACT_UNVERIFIABLE 路径）。
 */
class RiskPreviewCardTest {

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
    fun `三档档位文案各落对应卡面`() {
        val safe = buildRiskPreviewCard(
            RiskPreview.RiskPreviewResult(
                tier = RiskPreview.RiskTier.SAFE, contact = false,
                hazardFlags = emptySet(), fatigueTrend = RiskPreview.FatigueTrend.STABLE,
                moraleAtRisk = false, reachBudgetCells = 4,
                observedEnemyCount = 0, blindEnemyCount = 0, degraded = false,
            ),
        )
        val contact = buildRiskPreviewCard(
            RiskPreview.RiskPreviewResult(
                tier = RiskPreview.RiskTier.CONTACT, contact = true,
                hazardFlags = setOf(RiskPreview.FLAG_CONTACT),
                fatigueTrend = RiskPreview.FatigueTrend.RISING,
                moraleAtRisk = true, reachBudgetCells = 3,
                observedEnemyCount = 1, blindEnemyCount = 0, degraded = false,
            ),
        )
        val hazardous = buildRiskPreviewCard(
            RiskPreview.RiskPreviewResult(
                tier = RiskPreview.RiskTier.HAZARDOUS, contact = true,
                hazardFlags = setOf(RiskPreview.FLAG_MORALE_BROKEN),
                fatigueTrend = RiskPreview.FatigueTrend.CRITICAL,
                moraleAtRisk = true, reachBudgetCells = 1,
                observedEnemyCount = 2, blindEnemyCount = 1, degraded = false,
            ),
        )

        assertEquals("安全档卡面文案", "预估·安全", safe.tierLabel)
        assertEquals("接战档卡面文案", "预估·可能接战", contact.tierLabel)
        assertEquals("高危档卡面文案", "预估·高危冒进", hazardous.tierLabel)
    }

    @Test
    fun `退化输入回落安全档并挂降级旗标`() {
        val result = RiskPreview.preview(null, emptyList(), null, null)
        assertTrue("退化输入应标记 degraded", result.degraded)
        assertTrue("退化输入回落安全档", result.tier == RiskPreview.RiskTier.SAFE)
        assertTrue("退化输入挂 DEGRADED 旗标", result.hazardFlags.contains(RiskPreview.FLAG_DEGRADED))

        val card = buildRiskPreviewCard(result)
        assertEquals("退化卡面仍为安全档口径", "预估·安全", card.tierLabel)
        assertTrue(
            "卡面旗标挂降级文案",
            card.flagLabels.contains("选中军不可作战"),
        )
    }

    @Test
    fun `盲区计数单独成项不串入已观测列表`() {
        val ownGeo = projection.toGeo(Cell(16, 16))
        val observedEnemy = view(
            "seen-enemy", "B", FactionRole.ENEMY,
            intent = Intent.HOLD,
            lat = ownGeo.lat + 0.2, lng = ownGeo.lng,
            reportLat = ownGeo.lat + 0.2, reportLng = ownGeo.lng,
        )
        val blindEnemy = view(
            "blind-enemy", "B", FactionRole.ENEMY,
            intent = null,
            lat = 9.0, lng = 9.0,
            targetLat = null, targetLng = null,
            observed = false,
            reportLat = null, reportLng = null,
        )

        val result = RiskPreview.preview(
            view("own", "A", FactionRole.OWN, lat = ownGeo.lat, lng = ownGeo.lng),
            listOf(observedEnemy, blindEnemy), "clear", projection,
        )
        val card = buildRiskPreviewCard(result)

        assertEquals("已观测敌军计数为 1", 1, card.observedEnemyCount)
        assertEquals("盲区敌军计数为 1", 1, card.blindEnemyCount)
        val seenLine = card.lines.first { it.label == "已观测敌军" }
        val blindLine = card.lines.first { it.label == "盲区敌军" }
        assertEquals("已观测行只列已观测计数", "1 支", seenLine.value)
        assertTrue("盲区行标注方位不明", blindLine.value.startsWith("1 支（方位不明）"))
        assertFalse("卡面文案不泄露盲区敌军姓名", card.semantics.contains("blind-enemy"))
    }

    @Test
    fun `旗标按标签去重稳定展示`() {
        val result = RiskPreview.RiskPreviewResult(
            tier = RiskPreview.RiskTier.CONTACT, contact = true,
            hazardFlags = setOf(RiskPreview.FLAG_CONTACT, RiskPreview.FLAG_EXPOSED, RiskPreview.FLAG_CONTACT),
            fatigueTrend = RiskPreview.FatigueTrend.RISING,
            moraleAtRisk = true, reachBudgetCells = 3,
            observedEnemyCount = 1, blindEnemyCount = 0, degraded = false,
        )
        val card = buildRiskPreviewCard(result)

        assertEquals("重复旗标只展示一次", 2, card.flagLabels.size)
        assertEquals("首条为接触旗标文案", "预判进入接触圈", card.flagLabels[0])
        assertEquals("次条为暴露旗标文案", "姿态暴露", card.flagLabels[1])
    }

    @Test
    fun `日行预算原值透传不改写`() {
        val result = RiskPreview.RiskPreviewResult(
            tier = RiskPreview.RiskTier.SAFE, contact = false,
            hazardFlags = emptySet(), fatigueTrend = RiskPreview.FatigueTrend.STABLE,
            moraleAtRisk = false, reachBudgetCells = 13,
            observedEnemyCount = 0, blindEnemyCount = 0, degraded = false,
        )
        val card = buildRiskPreviewCard(result)
        val budgetLine = card.lines.first { it.label == "日行预算" }

        assertEquals("预算格数原值透传", "约 13 格", budgetLine.value)
        assertTrue("无障碍描述同样透传原值", card.semantics.contains("13 格"))
    }

    @Test
    fun `天气与投影为 null 两分支不抛`() {
        val ownGeo = projection.toGeo(Cell(16, 16))
        val enemyGeo = projection.toGeo(Cell(17, 16))
        val enemy = view(
            "enemy", "B", FactionRole.ENEMY,
            intent = Intent.FIGHT,
            lat = enemyGeo.lat, lng = enemyGeo.lng,
            reportLat = enemyGeo.lat, reportLng = enemyGeo.lng,
        )

        var weatherNull: RiskPreview.RiskPreviewResult? = null
        var projectionNull: RiskPreview.RiskPreviewResult? = null
        var weatherNullThrown: Throwable? = null
        var projectionNullThrown: Throwable? = null

        try {
            // 分支一：天候标签 null，投影在位。
            weatherNull = RiskPreview.preview(
                view("own", "A", FactionRole.OWN, lat = ownGeo.lat, lng = ownGeo.lng),
                listOf(enemy), null, projection,
            )
            buildRiskPreviewCard(weatherNull)
        } catch (t: Throwable) {
            weatherNullThrown = t
        }

        try {
            // 分支二：投影 null，距离接触判定跳过，挂 CONTACT_UNVERIFIABLE。
            projectionNull = RiskPreview.preview(
                view("own", "A", FactionRole.OWN, lat = ownGeo.lat, lng = ownGeo.lng),
                listOf(enemy), "clear", null,
            )
            buildRiskPreviewCard(projectionNull)
        } catch (t: Throwable) {
            projectionNullThrown = t
        }

        assertEquals("天气 null 分支不得抛", null, weatherNullThrown)
        assertEquals("投影 null 分支不得抛", null, projectionNullThrown)
        assertTrue(
            "投影 null 路径挂接触不可核验旗标",
            projectionNull?.hazardFlags?.contains(RiskPreview.FLAG_CONTACT_UNVERIFIABLE) == true,
        )
    }
}
