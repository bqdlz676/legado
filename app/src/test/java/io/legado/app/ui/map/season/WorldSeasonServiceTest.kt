package io.legado.app.ui.map.season

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * MAP-SEASON-01 单测：缺件回落默认、月份季节全要素联动、假季节（只换贴图）被识别、物候非空。纯 JVM。
 */
class WorldSeasonServiceTest {

    @Test
    fun `无来源时回落内置默认季节`() {
        val svc = WorldSeasonService(initialMonth = 3)
        assertEquals(WorldSeasons.SPRING, svc.current.season)
        assertTrue(svc.current.hou.isNotBlank())
    }

    @Test
    fun `月份切换季节全要素联动`() {
        val svc = WorldSeasonService(initialMonth = 3)
        svc.selectMonth(12)
        assertEquals(WorldSeasons.WINTER, svc.current.season)
        assertTrue(svc.current.snow)
        assertTrue(svc.current.temperatureC < 0)
        svc.selectMonth(7)
        assertEquals(WorldSeasons.SUMMER, svc.current.season)
        assertFalse(svc.current.snow)
    }

    @Test
    fun `来源缺件重载保持默认不空白`() {
        val svc = WorldSeasonService(source = ClimatePresetSource { null }, initialMonth = 3)
        svc.reload()
        assertEquals(WorldSeasons.SPRING, svc.current.season)
    }

    @Test
    fun `只换贴图的假季节被识别`() {
        val svc = WorldSeasonService()
        val base = svc.defaultFor(WorldSeasons.SPRING)
        // 仅材质色键不同、其余要素一致：判假季节
        val swapped = base.copy(surfaceMaterial = "foliage_tinted")
        assertTrue(svc.isPureColorSwap(base, swapped))
    }

    @Test
    fun `要素实质变化不算假季节`() {
        val svc = WorldSeasonService()
        val spring = svc.defaultFor(WorldSeasons.SPRING)
        val winter = svc.defaultFor(WorldSeasons.WINTER)
        assertFalse(svc.isPureColorSwap(spring, winter))
    }

    @Test
    fun `非法季节键回落春`() {
        val svc = WorldSeasonService()
        svc.selectSeason("bogus")
        assertEquals(WorldSeasons.SPRING, svc.current.season)
    }

    @Test
    fun `四季物候齐备`() {
        val svc = WorldSeasonService()
        listOf(WorldSeasons.SPRING, WorldSeasons.SUMMER, WorldSeasons.AUTUMN, WorldSeasons.WINTER).forEach {
            assertTrue(svc.defaultFor(it).hou.isNotBlank())
        }
    }
}
