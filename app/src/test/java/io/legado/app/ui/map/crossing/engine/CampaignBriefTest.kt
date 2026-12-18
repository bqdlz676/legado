package io.legado.app.ui.map.crossing.engine

import io.legado.app.ui.map.crossing.model.ArmyDef
import io.legado.app.ui.map.crossing.model.ArmyType
import io.legado.app.ui.map.crossing.model.CampaignDefinition
import io.legado.app.ui.map.crossing.model.Geo
import io.legado.app.ui.map.crossing.model.Intent
import io.legado.app.ui.map.crossing.model.Morale
import io.legado.app.ui.map.crossing.model.SideDef
import io.legado.app.ui.map.crossing.model.TerrainDef
import io.legado.app.ui.map.crossing.model.TerrainFocus
import io.legado.app.ui.map.crossing.model.VictoryDef
import io.legado.app.ui.map.crossing.model.VictoryType
import io.legado.app.ui.map.crossing.model.WeatherDef
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * CampaignBrief 纯投影单测（纯 JVM）。
 * 把守：确定性（两次投影逐字相等）、兵力合计与夹具一致、缺失字段不崩且有标记不编造、
 * 输入定义与军队表不被回写、胜利条件结构化条目与基线类型一致。
 */
class CampaignBriefTest {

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
        focus: TerrainFocus = TerrainFocus(Geo(28.35, 105.85), 60.0),
        weather: WeatherDef? = WeatherDef("clear", 2.0, 12.0),
        terrain: TerrainDef = TerrainDef(false, emptyList(), emptyList()),
    ) = CampaignDefinition(
        id = "test-brief",
        title = title,
        era = era,
        context = context,
        focus = focus,
        duration = duration,
        weather = weather,
        victory = victory,
        sides = sides,
        diplomacy = emptyList(),
        armies = armies,
        events = emptyList(),
        terrain = terrain,
        heightMap = null,
        degraded = false,
        warnings = emptyList(),
    )

    @Test
    fun `同一份定义两次投影逐字相等`() {
        val def = fixture()
        val first = CampaignBrief.brief(def)
        val second = CampaignBrief.brief(def)
        assertEquals(first, second)
        assertEquals(first.victory?.text, second.victory?.text)
    }

    @Test
    fun `双方初始兵力合计与夹具数值一致`() {
        val brief = CampaignBrief.brief(fixture())
        val red = brief.sides.first { it.sideId == "red" }
        val white = brief.sides.first { it.sideId == "white" }
        assertEquals(19.0, red.initialStrength, 1e-9)
        assertEquals(2, red.armyCount)
        assertEquals(16.0, white.initialStrength, 1e-9)
        assertEquals(2, white.armyCount)
        assertEquals("红军", red.name)
        assertEquals("围追军", white.name)
    }

    @Test
    fun `缺失字段不崩溃且缺失项有标记不编造`() {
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
        val brief = CampaignBrief.brief(sparse)
        assertNull(brief.title)
        assertNull(brief.era)
        assertNull(brief.context)
        assertNull(brief.maxTurns)
        assertTrue(brief.missing.contains("标题"))
        assertTrue(brief.missing.contains("年代"))
        assertTrue(brief.missing.contains("阵营"))
        assertTrue(brief.missing.contains("回合上限"))
        // 未声明阵营的军队保留在孤儿伙内，name 置空，不并入虚构阵营
        assertEquals(1, brief.sides.size)
        assertEquals("ghost", brief.sides.first().sideId)
        assertNull(brief.sides.first().name)
        assertTrue(brief.victory?.text?.contains("目标未指定") == true)
        assertNull(brief.terrain.weatherLabel)
    }

    @Test
    fun `投影不回写输入定义与军队表`() {
        val def = fixture()
        val beforeArmies = def.armies.map { it.id to it.strength }
        val beforeSides = def.sides.map { it.id to it.name }
        CampaignBrief.brief(def)
        assertEquals(beforeArmies, def.armies.map { it.id to it.strength })
        assertEquals(beforeSides, def.sides.map { it.id to it.name })
        assertEquals(4, def.armies.size)
        assertEquals(2, def.sides.size)
    }

    @Test
    fun `胜利条件结构化条目与基线类型一致`() {
        val brief = CampaignBrief.brief(fixture())
        val victory = brief.victory
        assertEquals(VictoryType.DEFEND, victory?.type)
        assertEquals("red", victory?.side)
        assertEquals(false, victory?.hasPoint)
        assertEquals(3, victory?.holdTurns)
        assertEquals("为 red 守住据点直至回合耗尽", victory?.text)
    }
}
