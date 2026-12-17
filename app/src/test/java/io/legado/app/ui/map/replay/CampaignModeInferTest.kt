package io.legado.app.ui.map.replay

import io.legado.app.core.campaign.CampaignMode
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 回放 Campaign 模式推断入口单测（纯 JVM）。
 * 覆盖：小范围战役自动落 PLANAR；跨洲棋子自动落 SPHERE；资产显式标记优先于范围推断。
 */
class CampaignModeInferTest {

    private fun piece(id: String, sideId: String, lat: Double, lng: Double) = ArmyPiece(
        id = id, name = id, sideId = sideId, lat = lat, lng = lng,
        strength = 10, type = "regular", morale = Morale.STEADY, intent = Intent.ADVANCE,
    )

    private fun campaign(armies: List<ArmyPiece>, forcedMode: String? = null) = Campaign(
        id = "mode-test", title = "模式测试", era = "", context = "", rounds = 10,
        sides = listOf(
            BattleSide("a", "甲", SideRole.OWN),
            BattleSide("b", "乙", SideRole.ENEMY),
        ),
        armies = armies,
        phases = emptyList(),
        events = emptyList(),
        dailyLi = 50,
        forcedMode = forcedMode,
    )

    @Test
    fun `small campaign infers planar`() {
        val armies = listOf(
            piece("a1", "a", 35.70, 112.70),
            piece("b1", "b", 36.00, 113.00),
        )
        assertEquals(CampaignMode.PLANAR, campaign(armies).inferredMode())
    }

    @Test
    fun `transcontinental campaign infers sphere`() {
        val armies = listOf(
            piece("a1", "a", 30.0, -10.0),
            piece("b1", "b", 35.0, 120.0),
        )
        assertEquals(CampaignMode.SPHERE, campaign(armies).inferredMode())
    }

    @Test
    fun `forced mode marker overrides range inference`() {
        val armies = listOf(
            piece("a1", "a", 35.70, 112.70),
            piece("b1", "b", 36.00, 113.00),
        )
        assertEquals(CampaignMode.SPHERE, campaign(armies, forcedMode = "sphere").inferredMode())
        assertEquals(CampaignMode.PLANAR, campaign(armies, forcedMode = "planar").inferredMode())
    }
}
