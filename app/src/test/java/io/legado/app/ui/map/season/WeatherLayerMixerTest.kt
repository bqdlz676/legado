package io.legado.app.ui.map.season

import io.legado.app.core.world.Season
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

/**
 * [WeatherLayerMixer] 单测：端点守恒、中点最短弧、缺预设回落、同输入同输出。
 */
class WeatherLayerMixerTest {

    private val mixer = WeatherLayerMixer()

    @Test
    fun `mix zero endpoint keeps from preset`() {
        val frame = mixer.mix(Season.SPRING, Season.WINTER, 0f)
        assertEquals("skybox_spring", frame.skyboxKey)
        assertEquals("water_spring", frame.waterMaterialKey)
        assertEquals(58.0, frame.sunAngleDeg, 1e-9)
    }

    @Test
    fun `mix one endpoint keeps to preset`() {
        val frame = mixer.mix(Season.SPRING, Season.WINTER, 1f)
        assertEquals("skybox_winter", frame.skyboxKey)
        assertEquals("water_winter", frame.waterMaterialKey)
        assertEquals(35.0, frame.sunAngleDeg, 1e-9)
    }

    @Test
    fun `mix midpoint sun angle follows shortest arc`() {
        // 春 58 度 → 冬 35 度，劣弧差值 -23，中点 46.5 度。
        val frame = mixer.mix(Season.SPRING, Season.WINTER, 0.5f)
        assertEquals(46.5, frame.sunAngleDeg, 1e-9)
    }

    @Test
    fun `missing preset falls back to builtin frame without null`() {
        val empty = WeatherLayerMixer(emptyMap())
        val frame = empty.mix(Season.SPRING, Season.SUMMER, 0.5f)
        assertEquals(WeatherFrame.FALLBACK.skyboxKey, frame.skyboxKey)
        assertEquals(WeatherFrame.FALLBACK.waterMaterialKey, frame.waterMaterialKey)
        assertNotEquals("", frame.skyboxKey)
    }

    @Test
    fun `mix is deterministic for same input`() {
        val a = mixer.mix(Season.SUMMER, Season.AUTUMN, 0.35f)
        val b = mixer.mix(Season.SUMMER, Season.AUTUMN, 0.35f)
        assertEquals(a.skyboxKey, b.skyboxKey)
        assertEquals(a.waterMaterialKey, b.waterMaterialKey)
        assertEquals(a.sunAngleDeg, b.sunAngleDeg, 1e-9)
        assertEquals(a.skyTintArgb, b.skyTintArgb)
        assertEquals(a.fog, b.fog)
    }
}
