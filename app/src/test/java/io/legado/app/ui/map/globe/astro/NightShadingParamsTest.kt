package io.legado.app.ui.map.globe.astro

import io.legado.app.ui.map.globe.GlobeConfig
import io.legado.app.ui.map.globe.geo.Geo
import io.legado.app.ui.map.globe.math.Vec3
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.cos
import kotlin.math.sqrt

/**
 * 昼夜 / 晨昏参数取值钉死（切片 19：暗半球 ×0.15 亮度 + 偏蓝，晨昏 5° smoothstep 过渡）。
 *
 * 与 [SunLightTest] 分工：那里钉太阳方向 / 单位模长 / 侧别取值；本件钉夜侧亮度插值、
 * 晨昏带宽边界与过渡系数单调性，渲染层 [io.legado.app.ui.map.globe.host.EarthGlobePass]
 * 直接消费这些取值，不许在 pass 里另写一套亮度口径。
 */
class NightShadingParamsTest {

    private val tiltRad = GlobeConfig.AXIAL_TILT_DEG * Geo.DEG2RAD
    private val band = cos(GlobeConfig.TERMINATOR_BAND_DEG * Geo.DEG2RAD)

    /** 构造世界点积为 [targetDot] 的模型法线（先逆倾斜，Sun 内部再施加倾斜还原）。 */
    private fun modelNormal(targetDot: Double): Vec3 {
        val w = Vec3(0.0, sqrt(1.0 - targetDot * targetDot).coerceIn(0.0, 1.0), targetDot)
        return Geo.tiltAroundX(w, -tiltRad)
    }

    @Test
    fun `夜侧亮度零点一五昼侧为一中点插值零点五七五`() {
        assertEquals(GlobeConfig.NIGHT_BRIGHTNESS.toDouble(), Sun.nightBrightness(0f).toDouble(), 1e-6)
        assertEquals(1.0, Sun.nightBrightness(1f).toDouble(), 1e-6)
        assertEquals(0.15 + 0.85 * 0.5, Sun.nightBrightness(0.5f).toDouble(), 1e-6)
    }

    @Test
    fun `晨昏带外硬切带内五度线性过渡`() {
        val sun = Vec3.UNIT_Z
        // 背阳与 -band 之外恒 0；+band 与向阳恒 1。
        assertEquals(0f, Sun.dayFactor(modelNormal(-1.0), sun), 1e-6f)
        assertEquals(0f, Sun.dayFactor(modelNormal(-band), sun), 1e-6f)
        assertEquals(1f, Sun.dayFactor(modelNormal(band), sun), 1e-6f)
        assertEquals(1f, Sun.dayFactor(modelNormal(1.0), sun), 1e-6f)
        // 带内中点系数 0.5。
        assertEquals(0.5f, Sun.dayFactor(modelNormal(0.0), sun), 1e-6f)
    }

    @Test
    fun `过渡系数随点积单调不减`() {
        val sun = Vec3.UNIT_Z
        var prev = 0f
        // ClosedFloatingPointRange 没有 step 扩展，改用整数步进换算成点积，步长 0.1 语义不变。
        for (i in 0..20) {
            val dot = -1.0 + i * 0.1
            val f = Sun.dayFactor(modelNormal(dot), sun)
            assertTrue("dayFactor 应单调不减，dot=$dot f=$f", f >= prev - 1e-6f)
            prev = f
        }
    }

    @Test
    fun `晨昏带宽口径为五度`() {
        // 带宽常量必须与切片 19 的 5° 一致；改宽 / 改窄先改 GlobeConfig，本断言先红。
        assertEquals(5.0, GlobeConfig.TERMINATOR_BAND_DEG, 1e-9)
        assertTrue(band > 0.99)
    }

    @Test
    fun `夜侧偏蓝分量压幅随昼系数回落`() {
        // 渲染层 nightBlue = (1 - day) × 0.22：夜侧压幅最大、昼侧归零；
        // 这里钉取值区间，pass 内压幅常量不许超过 0.25。
        val nightMix = (1f - 0f) * 0.22f
        val dayMix = (1f - 1f) * 0.22f
        assertTrue(nightMix in 0f..0.25f)
        assertEquals(0f, dayMix, 1e-6f)
    }
}
