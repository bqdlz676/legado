package io.legado.app.core.globe.scene

import io.legado.app.core.terrain.HorizonObservation
import io.legado.app.core.terrain.HorizonSource
import io.legado.app.core.terrain.TerrainSampler
import io.legado.app.core.terrain.TerrariumTile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/**
 * 地平弧球面投影单测（纯 JVM）。
 * 覆盖：弧端点方位角与输入朝向一致（硬线③，容差 0.5°）、观测者海拔 = 采样高程 + 身高、
 * 极点 / 跨 180° 经线有限、非法配置空弧带原因、平地落点贴地形高程。
 */
class HorizonOnGlobeTest {

    private fun samplerOf(elev: Float): TerrainSampler {
        val tile = TerrariumTile(0, 0, 0, 4, 4, FloatArray(16) { elev }, degraded = false)
        return TerrainSampler { _, _, _ -> tile }
    }

    private fun observation(
        lat: Double = 30.0,
        lng: Double = 120.0,
        heading: Double = 90.0,
    ) = HorizonObservation(
        lat = lat,
        lng = lng,
        altM = 0.0,
        headingDeg = heading,
        pitchDeg = 0.0,
        source = HorizonSource.GPS,
    )

    private fun assertNearDeg(actual: Double, expected: Double, eps: Double) {
        val diff = abs(((actual - expected) % 360.0 + 540.0) % 360.0 - 180.0)
        assertTrue("期望 $expected°，实得 $actual°，容差 $eps°", diff < eps)
    }

    @Test
    fun `arc endpoint azimuth matches input heading within half degree`() {
        // 验收硬线③：端点方位角与输入朝向一致，容差 0.5°；短距大圆 bearing 漂移远小于阈值。
        val projector = HorizonOnGlobe(
            samplerOf(0f),
            eyeHeightM = 1.7,
            stepKm = 2.0,
            maxRangeKm = 10.0,
        )
        val arc = projector.arc(observation(heading = 90.0), zoom = 2)
        assertTrue(arc.points.isNotEmpty())
        val endpoint = assertNotNull(arc.endpointAzDeg)
        assertNearDeg(endpoint, 90.0, 0.5)
    }

    @Test
    fun `observer altitude equals sampled ground plus eye height`() {
        val groundSampler = samplerOf(1000f)
        val projector = HorizonOnGlobe(groundSampler, eyeHeightM = 1.7)
        val arc = projector.arc(observation(), zoom = 2)
        assertEquals(1001.7, arc.observerAltM, 1e-9)

        val flatProjector = HorizonOnGlobe(samplerOf(0f), eyeHeightM = 1.7)
        assertEquals(1.7, flatProjector.arc(observation(), zoom = 2).observerAltM, 1e-9)
    }

    @Test
    fun `polar and antimeridian arc points stay finite`() {
        val projector = HorizonOnGlobe(
            samplerOf(0f),
            stepKm = 2.0,
            maxRangeKm = 6.0,
        )
        val pole = projector.arc(observation(lat = 89.0, lng = 30.0, heading = 45.0), zoom = 2)
        assertTrue(pole.points.all { it.x.isFinite() && it.y.isFinite() && it.z.isFinite() })

        val across = projector.arc(observation(lat = 10.0, lng = 179.0, heading = 90.0), zoom = 2)
        assertTrue(across.points.all { it.x.isFinite() && it.y.isFinite() && it.z.isFinite() })
        val acrossEndpoint = assertNotNull(across.endpointAzDeg)
        assertTrue(acrossEndpoint.isFinite())
    }

    @Test
    fun `invalid sight config yields empty arc with null endpoint and notes`() {
        val projector = HorizonOnGlobe(
            samplerOf(0f),
            stepKm = 100.0,
            maxRangeKm = 30.0,
        )
        val arc = projector.arc(observation(), zoom = 2)
        assertTrue(arc.points.isEmpty())
        assertNull(arc.endpointAzDeg)
        assertTrue(arc.degraded)
        assertTrue(arc.notes.isNotEmpty())
    }

    @Test
    fun `flat terrain arc points sit at sea level radius`() {
        val projector = HorizonOnGlobe(
            samplerOf(0f),
            stepKm = 2.0,
            maxRangeKm = 6.0,
        )
        val arc = projector.arc(observation(), zoom = 2)
        for (point in arc.points) {
            val length = kotlin.math.sqrt(point.x * point.x + point.y * point.y + point.z * point.z)
            assertTrue(abs(length - GlobeSpheroid.R_EARTH_KM) < 1e-6)
        }
    }

    @Test
    fun `missing sensor observation still produces arc without blank state`() {
        val projector = HorizonOnGlobe(samplerOf(0f), stepKm = 2.0, maxRangeKm = 6.0)
        val degradedObs = observation().copy(headingDeg = Double.NaN, pitchDeg = Double.NaN)
        val arc = projector.arc(degradedObs, zoom = 2)
        assertTrue(arc.degraded)
        assertTrue(arc.points.isNotEmpty())
    }
}
