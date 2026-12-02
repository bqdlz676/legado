package io.legado.app.core.campaign

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 双模式自动裁决内核单测（纯 JVM，不依赖平台运行时）。
 *
 * 锁定口径：高精度区陆地 + 高程齐备 + 引擎齐备 → 沙盘 A* / 兰彻斯特；海域 / 河流 /
 * 极区 / 长跨度 → 球面大圆 / 遭遇；陆地缺高程 / 区外 / 未缓存 → 陆地降级简化并提示；
 * 所需引擎不可用 → 不可推演，不静默降级；空点 / 单点 / 地形未知缺高程 → 数据不足；
 * 负跨度 / 参与方非正 / 坐标混用越界 → 不可受理。
 */
class CampaignModeArbiterTest {

    private fun wp(
        id: String,
        sequence: Int,
        terrain: CampaignModeArbiter.TerrainKind,
        coord: CampaignModeArbiter.GeoCoord,
        inHighZone: Boolean = true,
        elevation: Double? = 500.0,
        faction: String? = "A",
    ) = CampaignModeArbiter.Waypoint(
        id = id, sequence = sequence, coord = coord, terrain = terrain,
        inSandboxHighZone = inHighZone, elevationMeters = elevation, realmFactionId = faction,
    )

    private fun lat(lat: Double, lng: Double) = CampaignModeArbiter.GeoCoord.LatLng(lat, lng)
    private fun plane(x: Double, y: Double) = CampaignModeArbiter.GeoCoord.Plane(x, y)

    private fun attrs(
        crossesSea: Boolean = false,
        spanKm: Double = 100.0,
        participants: Int = 2,
    ) = CampaignModeArbiter.CampaignAttributes(crossesSea, spanKm, participants)

    private fun caps(
        sandbox: Boolean = true,
        sphere: Boolean = true,
        elevationCached: Boolean = true,
    ) = CampaignModeArbiter.EngineCapabilities(sandbox, sphere, elevationCached)

    private fun arbitrate(
        points: List<CampaignModeArbiter.Waypoint>,
        attr: CampaignModeArbiter.CampaignAttributes = attrs(),
        capability: CampaignModeArbiter.EngineCapabilities = caps(),
    ) = CampaignModeArbiter.Contract.arbitrate(points, attr, capability)
    @Test
    fun `empty waypoints result in insufficient data`() {
        val result = arbitrate(emptyList())
        assertTrue(result.verdict is CampaignModeArbiter.ModeVerdict.InsufficientData)
        assertEquals(CampaignModeArbiter.EngineMode.NONE, result.overallMode)
    }
    @Test
    fun `single waypoint result in insufficient data`() {
        val result = arbitrate(listOf(wp("p0", 0, CampaignModeArbiter.TerrainKind.LAND, lat(30.0, 120.0))))
        assertTrue(result.verdict is CampaignModeArbiter.ModeVerdict.InsufficientData)
    }
    @Test
    fun `zero participants not accepted`() {
        val points = listOf(
            wp("p0", 0, CampaignModeArbiter.TerrainKind.LAND, lat(30.0, 120.0)),
            wp("p1", 1, CampaignModeArbiter.TerrainKind.LAND, lat(31.0, 121.0)),
        )
        val result = arbitrate(points, attrs(participants = 0))
        assertTrue(result.verdict is CampaignModeArbiter.ModeVerdict.NotAccepted)
    }
    @Test
    fun `negative span not accepted`() {
        val points = listOf(
            wp("p0", 0, CampaignModeArbiter.TerrainKind.LAND, lat(30.0, 120.0)),
            wp("p1", 1, CampaignModeArbiter.TerrainKind.LAND, lat(31.0, 121.0)),
        )
        val result = arbitrate(points, attrs(spanKm = -12.0))
        assertTrue(result.verdict is CampaignModeArbiter.ModeVerdict.NotAccepted)
    }
    @Test
    fun `zero span insufficient data`() {
        val points = listOf(
            wp("p0", 0, CampaignModeArbiter.TerrainKind.LAND, lat(30.0, 120.0)),
            wp("p1", 1, CampaignModeArbiter.TerrainKind.LAND, lat(30.0, 120.0)),
        )
        val result = arbitrate(points, attrs(spanKm = 0.0))
        assertTrue(result.verdict is CampaignModeArbiter.ModeVerdict.InsufficientData)
    }
    @Test
    fun `mixed coordinate kinds not accepted`() {
        val points = listOf(
            wp("p0", 0, CampaignModeArbiter.TerrainKind.LAND, lat(30.0, 120.0)),
            wp("p1", 1, CampaignModeArbiter.TerrainKind.LAND, plane(1.0, 2.0)),
        )
        val result = arbitrate(points)
        assertTrue(result.verdict is CampaignModeArbiter.ModeVerdict.NotAccepted)
    }
    @Test
    fun `latitude out of range not accepted`() {
        val points = listOf(
            wp("p0", 0, CampaignModeArbiter.TerrainKind.LAND, lat(95.0, 120.0)),
            wp("p1", 1, CampaignModeArbiter.TerrainKind.LAND, lat(31.0, 121.0)),
        )
        val result = arbitrate(points)
        assertTrue(result.verdict is CampaignModeArbiter.ModeVerdict.NotAccepted)
    }
    @Test
    fun `duplicate waypoint id insufficient data`() {
        val points = listOf(
            wp("p0", 0, CampaignModeArbiter.TerrainKind.LAND, lat(30.0, 120.0)),
            wp("p0", 1, CampaignModeArbiter.TerrainKind.LAND, lat(31.0, 121.0)),
        )
        val result = arbitrate(points)
        assertTrue(result.verdict is CampaignModeArbiter.ModeVerdict.InsufficientData)
    }
    @Test
    fun `blank waypoint id insufficient data`() {
        val points = listOf(
            wp(" ", 0, CampaignModeArbiter.TerrainKind.LAND, lat(30.0, 120.0)),
            wp("p1", 1, CampaignModeArbiter.TerrainKind.LAND, lat(31.0, 121.0)),
        )
        val result = arbitrate(points)
        assertTrue(result.verdict is CampaignModeArbiter.ModeVerdict.InsufficientData)
    }
    @Test
    fun `pure land high zone with elevation deducible sandbox`() {
        val points = listOf(
            wp("p0", 0, CampaignModeArbiter.TerrainKind.LAND, lat(30.0, 120.0)),
            wp("p1", 1, CampaignModeArbiter.TerrainKind.CITY, lat(30.5, 120.5)),
        )
        val result = arbitrate(points)
        assertTrue(result.verdict is CampaignModeArbiter.ModeVerdict.Deducible)
        assertEquals(CampaignModeArbiter.EngineMode.SANDBOX, result.overallMode)
        assertEquals(CampaignModeArbiter.SegmentMode.SANDBOX_ASTAR, result.segments[0].mode)
        assertEquals(CampaignModeArbiter.SettlementBasis.LANCHESTER, result.segments[0].settlement)
        assertTrue(result.lanchesterSegments.contains(0))
        assertFalse(result.promptNoTerrainAnalysis)
    }
    @Test
    fun `sea segment runs sphere encounter never sandbox`() {
        val points = listOf(
            wp("p0", 0, CampaignModeArbiter.TerrainKind.SEA, lat(30.0, 120.0)),
            wp("p1", 1, CampaignModeArbiter.TerrainKind.SEA, lat(31.0, 121.0)),
        )
        val result = arbitrate(points, attrs(crossesSea = true))
        assertEquals(CampaignModeArbiter.EngineMode.SPHERE, result.overallMode)
        assertEquals(CampaignModeArbiter.SegmentMode.SPHERE_GREAT_CIRCLE, result.segments[0].mode)
        assertEquals(CampaignModeArbiter.SettlementBasis.ENCOUNTER, result.segments[0].settlement)
        assertTrue(result.encounterSegments.contains(0))
    }
    @Test
    fun `river segment runs sphere encounter`() {
        val points = listOf(
            wp("p0", 0, CampaignModeArbiter.TerrainKind.RIVER, lat(30.0, 120.0)),
            wp("p1", 1, CampaignModeArbiter.TerrainKind.LAND, lat(30.5, 120.5)),
        )
        val result = arbitrate(points)
        assertEquals(CampaignModeArbiter.SegmentMode.SPHERE_GREAT_CIRCLE, result.segments[0].mode)
    }
    @Test
    fun `land outside high zone degrades simplified and prompts`() {
        val points = listOf(
            wp("p0", 0, CampaignModeArbiter.TerrainKind.LAND, plane(0.0, 0.0), inHighZone = false),
            wp("p1", 1, CampaignModeArbiter.TerrainKind.LAND, plane(5.0, 0.0), inHighZone = false),
        )
        val result = arbitrate(points)
        assertTrue(result.verdict is CampaignModeArbiter.ModeVerdict.Degraded)
        assertEquals(CampaignModeArbiter.SegmentMode.LAND_SIMPLIFIED, result.segments[0].mode)
        assertEquals(1, result.degraded.size)
        assertTrue(result.promptNoTerrainAnalysis)
    }
    @Test
    fun `land missing elevation degrades simplified without fake terrain analysis`() {
        val points = listOf(
            wp("p0", 0, CampaignModeArbiter.TerrainKind.MOUNTAIN, plane(0.0, 0.0), elevation = null),
            wp("p1", 1, CampaignModeArbiter.TerrainKind.MOUNTAIN, plane(5.0, 0.0), elevation = null),
        )
        val result = arbitrate(points)
        assertEquals(CampaignModeArbiter.SegmentMode.LAND_SIMPLIFIED, result.segments[0].mode)
        assertTrue(result.degraded[0].reason.contains("缺高程"))
    }
    @Test
    fun `elevation not cached degrades simplified`() {
        val points = listOf(
            wp("p0", 0, CampaignModeArbiter.TerrainKind.LAND, plane(0.0, 0.0)),
            wp("p1", 1, CampaignModeArbiter.TerrainKind.LAND, plane(5.0, 0.0)),
        )
        val result = arbitrate(points, capability = caps(elevationCached = false))
        assertEquals(CampaignModeArbiter.SegmentMode.LAND_SIMPLIFIED, result.segments[0].mode)
        assertTrue(result.degraded[0].reason.contains("高程未缓存"))
    }
    @Test
    fun `long span land falls back to sphere simplified`() {
        val points = listOf(
            wp("p0", 0, CampaignModeArbiter.TerrainKind.LAND, plane(0.0, 0.0)),
            wp("p1", 1, CampaignModeArbiter.TerrainKind.LAND, plane(600.0, 0.0)),
        )
        val result = arbitrate(points)
        assertEquals(CampaignModeArbiter.SegmentMode.LAND_SIMPLIFIED, result.segments[0].mode)
        assertTrue(result.degraded[0].reason.contains("超出战区高精度半径"))
    }
    @Test
    fun `polar segment runs sphere great circle`() {
        val points = listOf(
            wp("p0", 0, CampaignModeArbiter.TerrainKind.LAND, lat(70.0, 0.0)),
            wp("p1", 1, CampaignModeArbiter.TerrainKind.LAND, lat(71.0, 10.0)),
        )
        val result = arbitrate(points)
        assertEquals(CampaignModeArbiter.SegmentMode.SPHERE_GREAT_CIRCLE, result.segments[0].mode)
        assertTrue(result.polarSegments.contains(0))
    }
    @Test
    fun `date line crossing flagged`() {
        val points = listOf(
            wp("p0", 0, CampaignModeArbiter.TerrainKind.SEA, lat(0.0, 179.0)),
            wp("p1", 1, CampaignModeArbiter.TerrainKind.SEA, lat(0.0, -179.0)),
        )
        val result = arbitrate(points, attrs(crossesSea = true))
        assertTrue(result.crossesDateLine)
    }
    @Test
    fun `unknown terrain with elevation degrades simplified`() {
        val points = listOf(
            wp("p0", 0, CampaignModeArbiter.TerrainKind.UNKNOWN, plane(0.0, 0.0)),
            wp("p1", 1, CampaignModeArbiter.TerrainKind.UNKNOWN, plane(5.0, 0.0)),
        )
        val result = arbitrate(points)
        assertTrue(result.verdict is CampaignModeArbiter.ModeVerdict.Degraded)
        assertEquals(CampaignModeArbiter.SegmentMode.LAND_SIMPLIFIED, result.segments[0].mode)
    }
    @Test
    fun `unknown terrain without elevation insufficient data`() {
        val points = listOf(
            wp("p0", 0, CampaignModeArbiter.TerrainKind.UNKNOWN, plane(0.0, 0.0), elevation = null),
            wp("p1", 1, CampaignModeArbiter.TerrainKind.UNKNOWN, plane(5.0, 0.0), elevation = null),
        )
        val result = arbitrate(points)
        assertTrue(result.verdict is CampaignModeArbiter.ModeVerdict.InsufficientData)
    }
    @Test
    fun `sandbox engine unavailable inadmissible with blocked entry`() {
        val points = listOf(
            wp("p0", 0, CampaignModeArbiter.TerrainKind.LAND, plane(0.0, 0.0)),
            wp("p1", 1, CampaignModeArbiter.TerrainKind.CITY, plane(5.0, 0.0)),
        )
        val result = arbitrate(points, capability = caps(sandbox = false))
        assertTrue(result.verdict is CampaignModeArbiter.ModeVerdict.Inadmissible)
        assertEquals(CampaignModeArbiter.EngineMode.NONE, result.overallMode)
        assertEquals(1, result.blocked.size)
        assertEquals("沙盘 A* 引擎", result.blocked[0].missingEngine)
    }
    @Test
    fun `sphere engine unavailable on sea inadmissible`() {
        val points = listOf(
            wp("p0", 0, CampaignModeArbiter.TerrainKind.SEA, lat(30.0, 120.0)),
            wp("p1", 1, CampaignModeArbiter.TerrainKind.SEA, lat(31.0, 121.0)),
        )
        val result = arbitrate(points, capability = caps(sphere = false))
        assertTrue(result.verdict is CampaignModeArbiter.ModeVerdict.Inadmissible)
        assertEquals("球面简化引擎", result.blocked[0].missingEngine)
    }
    @Test
    fun `both engines unavailable inadmissible`() {
        val points = listOf(
            wp("p0", 0, CampaignModeArbiter.TerrainKind.LAND, plane(0.0, 0.0)),
            wp("p1", 1, CampaignModeArbiter.TerrainKind.LAND, plane(5.0, 0.0)),
        )
        val result = arbitrate(points, capability = caps(sandbox = false, sphere = false))
        assertTrue(result.verdict is CampaignModeArbiter.ModeVerdict.Inadmissible)
    }
    @Test
    fun `mixed land and sea overall mixed mode`() {
        val points = listOf(
            wp("p0", 0, CampaignModeArbiter.TerrainKind.LAND, plane(0.0, 0.0)),
            wp("p1", 1, CampaignModeArbiter.TerrainKind.CITY, plane(5.0, 0.0)),
            wp("p2", 2, CampaignModeArbiter.TerrainKind.SEA, plane(20.0, 0.0)),
        )
        val result = arbitrate(points, attrs(crossesSea = true))
        assertEquals(CampaignModeArbiter.EngineMode.MIXED, result.overallMode)
        assertEquals(CampaignModeArbiter.SegmentMode.SANDBOX_ASTAR, result.segments[0].mode)
        assertEquals(CampaignModeArbiter.SegmentMode.SPHERE_GREAT_CIRCLE, result.segments[1].mode)
    }
    @Test
    fun `all sea overall sphere`() {
        val points = listOf(
            wp("p0", 0, CampaignModeArbiter.TerrainKind.SEA, lat(30.0, 120.0)),
            wp("p1", 1, CampaignModeArbiter.TerrainKind.SEA, lat(31.0, 121.0)),
            wp("p2", 2, CampaignModeArbiter.TerrainKind.SEA, lat(32.0, 122.0)),
        )
        val result = arbitrate(points, attrs(crossesSea = true))
        assertEquals(CampaignModeArbiter.EngineMode.SPHERE, result.overallMode)
        assertEquals(2, result.segments.size)
    }
    @Test
    fun `shuffled input yields same segments with order trace`() {
        val sorted = listOf(
            wp("p0", 0, CampaignModeArbiter.TerrainKind.LAND, plane(0.0, 0.0)),
            wp("p1", 1, CampaignModeArbiter.TerrainKind.CITY, plane(5.0, 0.0)),
            wp("p2", 2, CampaignModeArbiter.TerrainKind.LAND, plane(10.0, 0.0)),
        )
        val shuffled = listOf(sorted[2], sorted[0], sorted[1])
        val a = arbitrate(sorted)
        val b = arbitrate(shuffled)
        assertEquals(a.overallMode, b.overallMode)
        assertEquals(a.segments.map { it.startId to it.endId }, b.segments.map { it.startId to it.endId })
        assertTrue(b.orderTrace.any { it.contains("重排") })
    }
    @Test
    fun `cross realm boundary flagged on segment`() {
        val points = listOf(
            wp("p0", 0, CampaignModeArbiter.TerrainKind.LAND, plane(0.0, 0.0), faction = "A"),
            wp("p1", 1, CampaignModeArbiter.TerrainKind.CITY, plane(5.0, 0.0), faction = "B"),
        )
        val result = arbitrate(points)
        assertTrue(result.segments[0].crossRealmBoundary)
    }
    @Test
    fun `duplicate coordinate distinct id keeps zero length segment`() {
        val points = listOf(
            wp("p0", 0, CampaignModeArbiter.TerrainKind.LAND, plane(0.0, 0.0)),
            wp("p1", 1, CampaignModeArbiter.TerrainKind.LAND, plane(0.0, 0.0)),
        )
        val result = arbitrate(points)
        assertEquals(1, result.segments.size)
        assertEquals(CampaignModeArbiter.SegmentMode.SANDBOX_ASTAR, result.segments[0].mode)
    }
    @Test
    fun `twenty thousand kilometer span never sandbox`() {
        val points = listOf(
            wp("p0", 0, CampaignModeArbiter.TerrainKind.LAND, lat(0.0, 0.0)),
            wp("p1", 1, CampaignModeArbiter.TerrainKind.LAND, lat(0.0, 170.0)),
        )
        val result = arbitrate(points, attrs(spanKm = 20000.0))
        assertFalse(result.segments.any { it.mode == CampaignModeArbiter.SegmentMode.SANDBOX_ASTAR })
        assertEquals(CampaignModeArbiter.EngineMode.SPHERE, result.overallMode)
    }
    @Test
    fun `deducible sandbox has no encounter prompt`() {
        val points = listOf(
            wp("p0", 0, CampaignModeArbiter.TerrainKind.PASS, plane(0.0, 0.0)),
            wp("p1", 1, CampaignModeArbiter.TerrainKind.CITY, plane(4.0, 3.0)),
        )
        val result = arbitrate(points)
        assertTrue(result.verdict is CampaignModeArbiter.ModeVerdict.Deducible)
        assertTrue(result.encounterSegments.isEmpty())
        assertFalse(result.promptNoTerrainAnalysis)
    }
}
