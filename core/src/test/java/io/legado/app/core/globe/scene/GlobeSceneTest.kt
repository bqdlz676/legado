package io.legado.app.core.globe.scene

import io.legado.app.core.observer.Observer
import io.legado.app.core.observer.ObserverSource
import io.legado.app.core.terrain.TerrainSampler
import io.legado.app.core.terrain.TerrariumTile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/**
 * 地球仪一体装配单测（纯 JVM）。
 * 覆盖：三项齐全装配、缺地形 null + reason、缺锚点整项 reason、缺地平整项 reason、
 * 三项独立可缺、GlobeEntry 委托接线、场景弧端点方位角对齐朝向（硬线③）。
 */
class GlobeSceneTest {

    private fun samplerOf(elev: Float): TerrainSampler {
        val tile = TerrariumTile(0, 0, 0, 4, 4, FloatArray(16) { elev }, degraded = false)
        return TerrainSampler { _, _, _ -> tile }
    }

    private fun catalogAnchors(): SatelliteAnchors = SatelliteAnchors(
        listOf(
            SatelliteAnchors.SatelliteAnchorRecord("iss", ratioOverride = 1.0627, aKm = 6778.137),
            SatelliteAnchors.SatelliteAnchorRecord("gps", ratioOverride = 4.1671, aKm = 26578.137),
            SatelliteAnchors.SatelliteAnchorRecord("beidou_geo", ratioOverride = 6.6107, aKm = 42164.137),
            SatelliteAnchors.SatelliteAnchorRecord("beidou_igso", ratioOverride = 6.6107, aKm = 42164.137),
            SatelliteAnchors.SatelliteAnchorRecord("galileo", ratioOverride = 4.6409, aKm = 29600.137),
            SatelliteAnchors.SatelliteAnchorRecord("tiangong", ratioOverride = 1.0611, aKm = 6768.137),
        ),
    )

    private fun observer(heading: Double = 90.0): Observer = Observer.of(
        lat = 30.0,
        lng = 120.0,
        altM = 0.0,
        utcMillis = 0L,
        headingDeg = heading,
        pitchDeg = 0.0,
        rollDeg = 0.0,
        source = ObserverSource.MANUAL,
    )

    @Test
    fun `full assembly yields terrain summary six anchors and horizon arc`() {
        val scene = GlobeScene(
            sampler = samplerOf(100f),
            anchors = catalogAnchors(),
            horizon = HorizonOnGlobe(samplerOf(0f), stepKm = 2.0, maxRangeKm = 10.0),
        ).assemble(observer(), atUtcMillis = 0L, zoom = 2, exaggeration = 1.0)

        // 地形摘要：5×5 网格，平地 100m，点数与 min/max 齐全。
        assertEquals(25, scene.terrain.sampleCount)
        assertEquals(100f, scene.terrain.minElevM)
        assertEquals(100f, scene.terrain.maxElevM)
        val terrainPoints = requireNotNull(scene.terrain.points) { "点位不应为空" }
        assertEquals(25, terrainPoints.size)
        assertNull(scene.terrain.reason)

        // 六颗星逐条出锚点，无整项缺数据。
        assertEquals(6, scene.satellites.entries.size)
        assertTrue(scene.satellites.entries.all { it.point != null && it.reason == null })
        assertNull(scene.satellites.reason)

        // 地平弧非空，端点方位角对齐输入朝向 90°（硬线③，容差 0.5°）。
        val horizonPoints = requireNotNull(scene.horizon.points) { "地平线点位不应为空" }
        assertTrue(horizonPoints.isNotEmpty())
        val endpoint = requireNotNull(scene.horizon.endpointAzDeg) { "端点方位角不应为空" }
        val diff = abs(((endpoint - 90.0) % 360.0 + 540.0) % 360.0 - 180.0)
        assertTrue(diff < 0.5)
        assertNull(scene.horizon.reason)
    }

    @Test
    fun `missing terrain sampler nulls terrain item with reason`() {
        val scene = GlobeScene(
            sampler = null,
            anchors = catalogAnchors(),
            horizon = HorizonOnGlobe(samplerOf(0f), stepKm = 2.0, maxRangeKm = 6.0),
        ).assemble(observer(), atUtcMillis = 0L, zoom = 2, exaggeration = 1.0)

        assertNull(scene.terrain.points)
        assertEquals(0, scene.terrain.sampleCount)
        assertNull(scene.terrain.minElevM)
        assertNull(scene.terrain.maxElevM)
        val terrainReason = requireNotNull(scene.terrain.reason) { "原因不应为空" }
        assertTrue(terrainReason.isNotBlank())

        // 其余两项不受牵连：缺地形不拖垮锚点与地平弧。
        assertEquals(6, scene.satellites.entries.size)
        assertTrue(requireNotNull(scene.horizon.points) { "地平线点位不应为空" }.isNotEmpty())
    }

    @Test
    fun `missing anchor table nulls satellite item with reason`() {
        val scene = GlobeScene(
            sampler = samplerOf(0f),
            anchors = null,
            horizon = HorizonOnGlobe(samplerOf(0f), stepKm = 2.0, maxRangeKm = 6.0),
        ).assemble(observer(), atUtcMillis = 0L, zoom = 2, exaggeration = 1.0)

        assertEquals(0, scene.satellites.entries.size)
        val satellitesReason = requireNotNull(scene.satellites.reason) { "原因不应为空" }
        assertTrue(satellitesReason.isNotBlank())
        val terrainPoints = requireNotNull(scene.terrain.points) { "点位不应为空" }
        assertEquals(25, terrainPoints.size)
        assertTrue(requireNotNull(scene.horizon.points) { "地平线点位不应为空" }.isNotEmpty())
    }

    @Test
    fun `missing horizon projector nulls horizon item with reason`() {
        val scene = GlobeScene(
            sampler = samplerOf(0f),
            anchors = catalogAnchors(),
            horizon = null,
        ).assemble(observer(), atUtcMillis = 0L, zoom = 2, exaggeration = 1.0)

        assertNull(scene.horizon.points)
        assertNull(scene.horizon.endpointAzDeg)
        val horizonReason = requireNotNull(scene.horizon.reason) { "原因不应为空" }
        assertTrue(horizonReason.isNotBlank())
        val terrainPoints = requireNotNull(scene.terrain.points) { "点位不应为空" }
        assertEquals(25, terrainPoints.size)
        assertEquals(6, scene.satellites.entries.size)
    }

    @Test
    fun `entry delegates to globe scene assemble`() {
        // 接线自证：GlobeScene.assemble 经 GlobeEntry.assembleScene 被内核入口调用。
        val scene = GlobeEntry.assembleScene(
            observer = observer(),
            atUtcMillis = 1_700_000_000_000L,
            zoom = 2,
            exaggeration = 1.0,
            sampler = samplerOf(0f),
            anchors = catalogAnchors(),
            horizon = HorizonOnGlobe(samplerOf(0f), stepKm = 2.0, maxRangeKm = 6.0),
        )
        assertEquals(1_700_000_000_000L, scene.assembledAtUtcMillis)
        assertEquals(25, scene.terrain.sampleCount)
        assertEquals(6, scene.satellites.entries.size)
        assertTrue(requireNotNull(scene.horizon.points) { "地平线点位不应为空" }.isNotEmpty())
    }

    @Test
    fun `entry factories build anchors and horizon projector`() {
        val anchors = GlobeEntry.anchorsOf(
            listOf(SatelliteAnchors.SatelliteAnchorRecord("gps", ratioOverride = 4.1671)),
        )
        assertEquals("gps", anchors.ids().first())
        val horizon = GlobeEntry.horizonOf(samplerOf(0f), eyeHeightM = 1.7)
        val arc = horizon.arc(
            io.legado.app.core.terrain.HorizonObservation(
                lat = 30.0, lng = 120.0, altM = 0.0,
                headingDeg = 90.0, pitchDeg = 0.0, source = io.legado.app.core.terrain.HorizonSource.MANUAL,
            ),
            zoom = 2,
        )
        assertTrue(arc.points.isNotEmpty())
        assertEquals(1.7, arc.observerAltM, 1e-9)
    }
}
