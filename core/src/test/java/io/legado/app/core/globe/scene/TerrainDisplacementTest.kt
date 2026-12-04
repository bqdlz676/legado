package io.legado.app.core.globe.scene

import io.legado.app.core.terrain.TerrainSampler
import io.legado.app.core.terrain.TerrariumTile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.sqrt

/**
 * 球面地形位移单测（纯 JVM）。
 * 覆盖：高程与采样器同源位相等（硬线①）、exaggeration 0 / 2、洋盆负高程压平、
 * 极点 / 跨 180° 经线、海拔 0 与 8848m 径向落点。
 */
class TerrainDisplacementTest {

    private fun samplerOf(elev: Float): TerrainSampler {
        val tile = TerrariumTile(0, 0, 0, 4, 4, FloatArray(16) { elev }, degraded = false)
        return TerrainSampler { _, _, _ -> tile }
    }

    private fun pointLength(point: io.legado.app.core.globe.GlobeVec3): Double =
        sqrt(point.x * point.x + point.y * point.y + point.z * point.z)

    private fun assertNear(actual: Double, expected: Double, eps: Double = 1e-6) {
        assertTrue("期望 $expected，实得 $actual", abs(actual - expected) < eps)
    }

    @Test
    fun `displacement elevation bitwise equals sampler source`() {
        // 验收硬线①：同一经纬同一 zoom，位移层取到的高程与 elevationAt / displacementElevation 位相等。
        val sampler = samplerOf(1234.5f)
        val displacement = TerrainDisplacement(sampler)
        val lng = 116.4
        val lat = 39.9
        val direct = sampler.elevationAt(lng, lat, 2)
        val viaSampler = sampler.displacementElevation(lng, lat, 2)
        val viaDisplacement = displacement.rawElevationM(lng, lat, 2)
        assertTrue(direct == viaSampler)
        assertTrue(viaSampler == viaDisplacement)
        assertEquals(direct, viaDisplacement)
    }

    @Test
    fun `exaggeration zero leaves point on reference sphere`() {
        val displacement = TerrainDisplacement(samplerOf(1000f))
        val point = displacement.displacedPoint(116.0, 30.0, zoom = 2, exaggeration = 0.0)
        assertNear(GlobeSpheroid.R_EARTH_KM, pointLength(point), 1e-6)
    }

    @Test
    fun `exaggeration two doubles the radial lift`() {
        val elevationM = 1000.0f
        val displacement = TerrainDisplacement(samplerOf(elevationM))
        val once = displacement.displacedPoint(116.0, 30.0, zoom = 2, exaggeration = 1.0)
        val twice = displacement.displacedPoint(116.0, 30.0, zoom = 2, exaggeration = 2.0)
        assertNear(GlobeSpheroid.R_EARTH_KM + elevationM / 1000.0, pointLength(once), 1e-6)
        assertNear(GlobeSpheroid.R_EARTH_KM + 2.0 * elevationM / 1000.0, pointLength(twice), 1e-6)
    }

    @Test
    fun `ocean floor negative elevation is flattened to zero lift`() {
        // 洋盆 -3000m：原始高程保留可读，径向不内陷，落点贴参考球面。
        val displacement = TerrainDisplacement(samplerOf(-3000f))
        val raw = displacement.rawElevationM(116.0, 30.0, 2)
        assertTrue(raw < 0f)
        val point = displacement.displacedPoint(116.0, 30.0, zoom = 2, exaggeration = 1.0)
        assertNear(GlobeSpheroid.R_EARTH_KM, pointLength(point), 1e-6)
    }

    @Test
    fun `polar and antimeridian points stay finite`() {
        val displacement = TerrainDisplacement(samplerOf(500f))
        for ((lon, lat) in listOf(0.0 to 90.0, 0.0 to -90.0, 180.0 to 10.0, -181.0 to -10.0)) {
            val point = displacement.displacedPoint(lon, lat, zoom = 2, exaggeration = 1.0)
            assertTrue(point.x.isFinite() && point.y.isFinite() && point.z.isFinite())
        }
    }

    @Test
    fun `8848 meter terrain lifts to summit radius`() {
        val displacement = TerrainDisplacement(samplerOf(8848f))
        val point = displacement.displacedPoint(86.925, 27.988, zoom = 2, exaggeration = 1.0)
        assertNear(GlobeSpheroid.R_EARTH_KM + 8.848, pointLength(point), 1e-6)
    }

    @Test
    fun `nonfinite exaggeration falls back to default without NaN`() {
        val displacement = TerrainDisplacement(samplerOf(400f))
        val point = displacement.displacedPoint(10.0, 10.0, zoom = 2, exaggeration = Double.NaN)
        assertTrue(pointLength(point).isFinite())
    }
}
