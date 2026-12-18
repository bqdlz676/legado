package io.legado.app.ui.map.season

import io.legado.app.core.world.Season
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [SeasonWorldHook] 单测：改季节全要素联动；冰面渲染与通行同源一致；缺季节回落春季。
 */
class SeasonWorldHookTest {

    @Test
    fun `apply season changes frame fog bloom together`() {
        val hook = SeasonWorldHook()
        val spring = hook.applySeason(Season.SPRING)
        val winter = hook.applySeason(Season.WINTER)

        assertEquals(Season.SPRING, spring.season)
        assertEquals(Season.WINTER, winter.season)
        assertNotEquals(spring.frame.skyboxKey, winter.frame.skyboxKey)
        assertNotEquals(spring.frame.waterMaterialKey, winter.frame.waterMaterialKey)
        assertNotEquals(spring.fogTransition, winter.fogTransition)
        assertEquals(BloomStage.PEACH, spring.bloomStage)
        assertEquals(BloomStage.SNOW, winter.bloomStage)
        // 渲染绑定随快照带出，五项特效开关齐全可查。
        assertEquals(5, winter.renderBinding.effects.size)
    }

    @Test
    fun `ice render and passable read the same source`() {
        val cold = SeasonWorldHook(waterTempCelsius = -5.0)
        val warm = SeasonWorldHook(waterTempCelsius = 5.0)

        Season.entries.forEach { season ->
            val coldSnap = cold.applySeason(season)
            val warmSnap = warm.applySeason(season)
            // 渲染查询与通行查询必须同值，不允许分叉。
            assertEquals(coldSnap.renderFrozen, coldSnap.passableFrozen)
            assertEquals(warmSnap.renderFrozen, warmSnap.passableFrozen)
        }

        val winterCold = cold.applySeason(Season.WINTER)
        assertTrue(winterCold.renderFrozen)
        assertTrue(winterCold.passableFrozen)

        val summerWarm = warm.applySeason(Season.SUMMER)
        assertFalse(summerWarm.renderFrozen)
        assertFalse(summerWarm.passableFrozen)
    }

    @Test
    fun `null season falls back to spring default`() {
        val hook = SeasonWorldHook()
        val snap = hook.applySeason(null)
        assertEquals(Season.SPRING, snap.season)
        assertEquals(Season.SPRING, hook.current)
        assertEquals(BloomStage.PEACH, snap.bloomStage)
    }
}
