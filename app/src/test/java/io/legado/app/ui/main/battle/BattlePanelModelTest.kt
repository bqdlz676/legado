package io.legado.app.ui.main.battle

import io.legado.app.ui.main.BattleGeoBridge
import io.legado.app.ui.map.crossing.model.VictoryType
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 战役面板折视口径契约单测（纯 JVM，不依赖 Android / Compose 运行时）。
 *
 * 锁定口径：地理裁决四路结论 → 只读文案逐态接战（推进 / 宿营 / 阻断 / 不足；充足 / 临界 /
 * 断粮 / 断线 / 不足；通视 / 遮蔽 / 不足）；目标求值状态与胜利条件类型中文标注；数值格式
 * 一位 / 两位小数与空值占位。数据不足态不得落成「顺利行军」或「粮道通畅」。
 */
class BattlePanelModelTest {

    // ── 行军路线摘要 ──────────────────────────────────────────────────────

    @Test
    fun `Marched 摘要带里程余粮与到达点`() {
        val route = BattleGeoBridge.RouteVerdict.Marched(
            arrivalLabel = "赤岸",
            remainingDays = 4.0,
            traveledKm = 12.5,
            reason = "日行上限内走完全程",
        )
        assertEquals(
            "推进 12.5 km · 余粮 4.0 日（赤岸）",
            routeSummary(route),
        )
    }

    @Test
    fun `Encamped 摘要落宿营据点`() {
        val route = BattleGeoBridge.RouteVerdict.Encamped(
            campLabel = "野地",
            reason = "日行上限耗尽就地宿营",
        )
        assertEquals("宿营 野地：日行上限耗尽就地宿营", routeSummary(route))
    }

    @Test
    fun `Blocked 摘要落受阻理由`() {
        val route = BattleGeoBridge.RouteVerdict.Blocked("粮草见底，需折返补给")
        assertEquals("受阻：粮草见底，需折返补给", routeSummary(route))
    }

    @Test
    fun `Unknown 路线摘要落数据不足`() {
        val route = BattleGeoBridge.RouteVerdict.Unknown("缺行军坐标，路线里程无法测算")
        assertEquals("数据不足：缺行军坐标，路线里程无法测算", routeSummary(route))
    }

    // ── 路况 / 补给 / 地形折视 ────────────────────────────────────────────

    @Test
    fun `Passable 路况带天气路况与系数`() {
        val roadway = BattleGeoBridge.RoadwayVerdict.Passable(
            coefficient = 0.8,
            weatherLabel = "晴",
            roadwayLabel = "官道",
        )
        assertEquals("路况　晴·官道　系数 0.80", roadwayLine(roadway))
    }

    @Test
    fun `Impassable 路况落受阻`() {
        val roadway = BattleGeoBridge.RoadwayVerdict.Impassable("雨雪封山，当日不推进")
        assertEquals("路况　受阻：雨雪封山，当日不推进", roadwayLine(roadway))
    }

    @Test
    fun `Sufficient 补给带余粮与日盈`() {
        val supply = BattleGeoBridge.SupplyVerdict.Sufficient(
            remainingDays = 6.0,
            dailySurplus = 2.0,
            reason = "存量高于日耗",
        )
        assertEquals(
            "补给　充足：余粮 6.0 日 · 日盈 2.00　存量高于日耗",
            supplyLine(supply),
        )
    }

    @Test
    fun `Starving 补给落断粮`() {
        val supply = BattleGeoBridge.SupplyVerdict.Starving("粮草见底")
        assertEquals("补给　断粮：粮草见底", supplyLine(supply))
    }

    @Test
    fun `Occluded 地形带高差`() {
        val terrain = BattleGeoBridge.TerrainVerdict.Occluded(
            typeLabel = "RIDGE",
            heightDiffM = 350.0,
            reason = "山脊遮断视线",
        )
        assertEquals("地形　遮蔽：RIDGE　高差 350.0 米　山脊遮断视线", terrainLine(terrain))
    }

    @Test
    fun `Clear 地形落通视`() {
        assertEquals("地形　通视", terrainLine(BattleGeoBridge.TerrainVerdict.Clear))
    }

    // ── 目标求值与类型标注 ────────────────────────────────────────────────

    @Test
    fun `目标状态成立未成立待定`() {
        assertEquals("成立", objectiveStatus(true))
        assertEquals("未成立", objectiveStatus(false))
        assertEquals("待定", objectiveStatus(null))
    }

    @Test
    fun `胜利条件类型中文标注`() {
        assertEquals("歼灭", victoryLabel(VictoryType.ANNIHILATE))
        assertEquals("夺城", victoryLabel(VictoryType.CAPTURE))
        assertEquals("守备", victoryLabel(VictoryType.DEFEND))
        assertEquals("脱走", victoryLabel(VictoryType.ESCAPE))
        assertEquals("抵达", victoryLabel(VictoryType.REACH_POINT))
        assertEquals("击溃", victoryLabel(VictoryType.ROUT))
        assertEquals("组合", victoryLabel(VictoryType.COMPOUND))
    }

    // ── 数值格式 ──────────────────────────────────────────────────────────

    @Test
    fun `一位小数与空值占位`() {
        assertEquals("3.0", fmt1(3.0))
        assertEquals("—", fmt1(null))
    }

    @Test
    fun `两位小数格式`() {
        assertEquals("0.75", fmt2(0.75))
        assertEquals("—", fmt2(null))
    }
}
