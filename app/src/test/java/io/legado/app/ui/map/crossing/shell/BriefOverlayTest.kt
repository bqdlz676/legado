package io.legado.app.ui.map.crossing.shell

import io.legado.app.ui.map.crossing.engine.CampaignBrief
import io.legado.app.ui.map.crossing.model.ArmyDef
import io.legado.app.ui.map.crossing.model.ArmyType
import io.legado.app.ui.map.crossing.model.CampaignDefinition
import io.legado.app.ui.map.crossing.model.Geo
import io.legado.app.ui.map.crossing.model.Intent
import io.legado.app.ui.map.crossing.model.Morale
import io.legado.app.ui.map.crossing.model.RidgeDef
import io.legado.app.ui.map.crossing.model.RiverDef
import io.legado.app.ui.map.crossing.model.SideDef
import io.legado.app.ui.map.crossing.model.TerrainDef
import io.legado.app.ui.map.crossing.model.TerrainFocus
import io.legado.app.ui.map.crossing.model.VictoryDef
import io.legado.app.ui.map.crossing.model.VictoryType
import io.legado.app.ui.map.crossing.model.WeatherDef
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * GOTY-26 开场简报映射与自动推演门控单测（纯 JVM，不启 Compose 运行时）。
 *
 * 把守：缺项进留白区不出假文案；双方兵力按 SideBrief 合计；胜利条件取 VictoryBrief.text；
 * 地形天候取 TerrainBrief 标签；残缺定义 null → 兜底不抛异常；弹层存续期间自动推进被门控，
 * 关闭后门控解除。
 */
class BriefOverlayTest {

    private fun army(id: String, sideId: String, strength: Double, name: String = id) = ArmyDef(
        id = id,
        name = name,
        sideId = sideId,
        pos = Geo(0.0, 0.0),
        strength = strength,
        type = ArmyType.REGULAR,
        fatigue = 0.0,
        morale = Morale.STEADY,
        intent = Intent.HOLD,
        target = null,
        supply = 5,
    )

    private fun fixture(
        title: String = "试验战役",
        era: String = "1935",
        context: String = "穿插牵制演示",
        duration: Int = 60,
        sides: List<SideDef> = listOf(
            SideDef("red", "红军", null),
            SideDef("white", "围追军", null),
        ),
        armies: List<ArmyDef> = listOf(
            army("red1", "red", 10.0, "红一军团"),
            army("red2", "red", 9.0, "红三军团"),
            army("white1", "white", 8.0, "黔军"),
            army("white2", "white", 8.0, "川军"),
        ),
        victory: VictoryDef = VictoryDef(VictoryType.DEFEND, null, "red", null, 3, "AND", emptyList()),
        weather: WeatherDef? = WeatherDef("clear", 2.0, 12.0),
        ridgeCount: Int = 1,
        riverCount: Int = 1,
    ): CampaignDefinition {
        val ridges = List(ridgeCount) { RidgeDef(0.2, 0.3, 0.5, 0.1) }
        val rivers = List(riverCount) {
            RiverDef(listOf(Geo(28.0, 105.0), Geo(28.1, 105.1)))
        }
        return CampaignDefinition(
            id = "test-brief-overlay",
            title = title,
            era = era,
            context = context,
            focus = TerrainFocus(Geo(28.35, 105.85), 60.0),
            duration = duration,
            weather = weather,
            victory = victory,
            sides = sides,
            diplomacy = emptyList(),
            armies = armies,
            events = emptyList(),
            terrain = TerrainDef(false, ridges, rivers),
            heightMap = null,
            degraded = false,
            warnings = emptyList(),
        )
    }

    private fun briefView(def: CampaignDefinition) = mapBriefToView(CampaignBrief.brief(def))

    @Test
    fun `map view carries side strength and army counts from brief`() {
        val view = briefView(fixture())
        val red = view.sides.first { it.sideId == "red" }
        val white = view.sides.first { it.sideId == "white" }
        assertEquals(19.0, red.strength, 1e-9)
        assertEquals(2, red.armyCount)
        assertEquals(16.0, white.strength, 1e-9)
        assertEquals(2, white.armyCount)
        assertEquals("红军", red.name)
        assertEquals("围追军", white.name)
    }

    @Test
    fun `missing entries stay blank and listed in view`() {
        val sparse = fixture(
            title = "",
            era = "",
            context = "",
            duration = 0,
            sides = emptyList(),
            armies = listOf(army("orphan1", "ghost", 4.0)),
            victory = VictoryDef(VictoryType.ANNIHILATE, null, null, null, 3, "AND", emptyList()),
            weather = null,
        )
        val view = briefView(sparse)
        assertNull(view.title)
        assertNull(view.era)
        assertNull(view.context)
        assertNull(view.maxTurns)
        assertTrue(view.missing.contains("标题"))
        assertTrue(view.missing.contains("年代"))
        assertTrue(view.missing.contains("阵营"))
        assertTrue(view.missing.contains("回合上限"))
        // 未声明阵营的孤儿军保留在侧别内，名称置空，不并入虚构阵营
        assertEquals(1, view.sides.size)
        assertEquals("ghost", view.sides.first().sideId)
        assertNull(view.sides.first().name)
        assertNull(view.weatherLabel)
    }

    @Test
    fun `victory text maps from victory brief`() {
        val view = briefView(fixture())
        assertEquals("为 red 守住据点直至回合耗尽", view.victoryText)
    }

    @Test
    fun `terrain labels and counts map from terrain brief`() {
        val view = briefView(fixture())
        assertEquals(1, view.ridgeCount)
        assertEquals(1, view.riverCount)
        assertTrue(!view.focusLabel.isNullOrBlank())
        assertTrue(!view.weatherLabel.isNullOrBlank())
        assertTrue(view.weatherLabel!!.contains("clear"))
    }

    @Test
    fun `sparse definition maps without throwing and twice equal`() {
        val sparse = fixture(
            title = "  ",
            era = "  ",
            context = "",
            duration = 0,
            sides = emptyList(),
            armies = emptyList(),
            weather = null,
        )
        val first = briefView(sparse)
        val second = briefView(sparse)
        assertEquals(first, second)
        // 空标量经占位函数回落「—」，不出空白槽
        assertEquals(BRIEF_PLACEHOLDER, briefBlank(null))
        assertEquals(BRIEF_PLACEHOLDER, briefBlank("  "))
        assertEquals("试验战役", briefBlank("试验战役"))
    }

    @Test
    fun `auto advance gated while brief open and released after close`() {
        // 弹层存续期间：即使 autoPlay 已置真，也不进入自动推演
        assertFalse(autoAdvanceAllowed(briefOpen = true, autoPlay = true))
        assertFalse(autoAdvanceAllowed(briefOpen = true, autoPlay = false))
        // 关闭弹层后：按 autoPlay 原口径，门控解除
        assertTrue(autoAdvanceAllowed(briefOpen = false, autoPlay = true))
        assertFalse(autoAdvanceAllowed(briefOpen = false, autoPlay = false))
    }
}
