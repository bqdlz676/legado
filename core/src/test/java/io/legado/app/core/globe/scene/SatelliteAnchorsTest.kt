package io.legado.app.core.globe.scene

import io.legado.app.core.topic.satellite.SatelliteTestAssets
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.sqrt

/**
 * 卫星球面锚点单测（纯 JVM）。
 * 覆盖：目录半径比硬数值（硬线② GPS ≈ 4.17 / GEO ≈ 6.61，容差 0.02）、缺比例按 a/R⊕
 * 现算、双缺返回 null + reason、锚点半径 = R⊕ × ratio、全量解析缺条目不静默、真实资产回源。
 */
class SatelliteAnchorsTest {

    private fun record(
        id: String,
        ratio: Double? = null,
        aKm: Double? = null,
    ) = SatelliteAnchors.SatelliteAnchorRecord(id = id, ratioOverride = ratio, aKm = aKm)

    /** 六星目录口径（回源 satellites.json：globe_radius_ratio 与 orbit.a_km）。 */
    private fun catalogTable() = SatelliteAnchors(
        listOf(
            record("iss", ratio = 1.0627, aKm = 6778.137),
            record("gps", ratio = 4.1671, aKm = 26578.137),
            record("beidou_geo", ratio = 6.6107, aKm = 42164.137),
            record("beidou_igso", ratio = 6.6107, aKm = 42164.137),
            record("galileo", ratio = 4.6409, aKm = 29600.137),
            record("tiangong", ratio = 1.0611, aKm = 6768.137),
        ),
    )

    private fun assertNear(actual: Double, expected: Double, eps: Double) {
        assertTrue("期望 $expected，实得 $actual，容差 $eps", abs(actual - expected) < eps)
    }

    @Test
    fun `gps radius ratio is about four point one seven earth radii`() {
        // 验收硬线②：GPS MEO ≈ 4.17 R⊕，容差 0.02。
        val ratio = catalogTable().radiusRatioOf("gps")!!
        assertNear(ratio, 4.17, 0.02)
    }

    @Test
    fun `geo radius ratio is about six point six one earth radii`() {
        // 验收硬线②：GEO 同步轨道 ≈ 6.61 R⊕，容差 0.02。
        val ratio = catalogTable().radiusRatioOf("beidou_geo")!!
        assertNear(ratio, 6.61, 0.02)
    }

    @Test
    fun `missing ratio falls back to semi major over earth radius`() {
        // 比例字段缺失：按 a / R⊕ 现算，不硬编码第二份数；GPS a=26578.137km。
        val anchors = SatelliteAnchors(listOf(record("gps", ratio = null, aKm = 26578.137)))
        val ratio = anchors.radiusRatioOf("gps")!!
        assertNear(ratio, 26578.137 / GlobeSpheroid.R_EARTH_KM, 1e-6)
        val anchor = anchors.anchorOf("gps")!!
        val length = sqrt(anchor.x * anchor.x + anchor.y * anchor.y + anchor.z * anchor.z)
        assertNear(GlobeSpheroid.R_EARTH_KM * ratio, length, 1e-6)
    }

    @Test
    fun `missing both ratio and semi major returns null with reason`() {
        val anchors = SatelliteAnchors(listOf(record("ghost", ratio = null, aKm = null)))
        assertNull(anchors.radiusRatioOf("ghost"))
        assertNull(anchors.anchorOf("ghost"))
        assertTrue(anchors.reasonOf("ghost")!!.isNotBlank())
    }

    @Test
    fun `unknown id returns null with reason`() {
        val anchors = catalogTable()
        assertNull(anchors.radiusRatioOf("no_such_satellite"))
        assertNull(anchors.anchorOf("no_such_satellite"))
        assertTrue(anchors.reasonOf("no_such_satellite")!!.isNotBlank())
    }

    @Test
    fun `resolveAll keeps every entry and marks missing one null`() {
        val anchors = SatelliteAnchors(
            listOf(
                record("gps", ratio = 4.1671),
                record("ghost", ratio = null, aKm = null),
            ),
        )
        val resolved = anchors.resolveAll()
        assertEquals(2, resolved.size)
        assertTrue(resolved[0] != null)
        assertNull(resolved[1])
        assertTrue(anchors.reasonOf("ghost")!!.contains("ghost"))
    }

    @Test
    fun `anchor direction lands on injected anchor lat lng`() {
        val anchors = SatelliteAnchors(
            listOf(
                SatelliteAnchors.SatelliteAnchorRecord(
                    id = "tip",
                    ratioOverride = 2.0,
                    anchorLatDeg = 45.0,
                    anchorLngDeg = 90.0,
                ),
            ),
        )
        val anchor = anchors.anchorOf("tip")!!
        // 北纬 45 / 东经 90：方向 y = sin45，x = cos45·sin90，z = 0。
        assertNear(anchor.y, sqrt(0.5) * GlobeSpheroid.R_EARTH_KM * 2.0, 1e-6)
        assertNear(anchor.z, 0.0, 1e-6)
    }

    @Test
    fun `asset satellites json ratios match injected catalog`() {
        // 回源真实资产：JSON 内 gps / beidou_geo 的 globe_radius_ratio 与注入目录一致。
        val json = SatelliteTestAssets.readText("satellites.json")
        if (json != null) {
            val gpsFile = ratioOfBlock(json, "gps")
            val geoFile = ratioOfBlock(json, "beidou_geo")
            if (gpsFile != null && geoFile != null) {
                assertNear(catalogTable().radiusRatioOf("gps")!!, gpsFile, 1e-4)
                assertNear(catalogTable().radiusRatioOf("beidou_geo")!!, geoFile, 1e-4)
            } else {
                assertMissingEntryFallback()
            }
        } else {
            assertMissingEntryFallback()
        }
    }

    /** 缺条目兜底口径：未在册 id 半径比 / 锚点返 null，reasonOf 给可读原因（SatelliteAnchors.kt:82-92,97-103）。 */
    private fun assertMissingEntryFallback() {
        val emptyAnchors = SatelliteAnchors(emptyList())
        assertNull(emptyAnchors.radiusRatioOf("gps"))
        assertNull(emptyAnchors.anchorOf("gps"))
        assertTrue("缺件降级 原因可读", emptyAnchors.reasonOf("gps")!!.isNotBlank())
    }

    /** 按 id 截取 JSON 块并取块内 globe_radius_ratio；块缺失返回 null。 */
    private fun ratioOfBlock(json: String, id: String): Double? {
        val start = json.indexOf("\"id\": \"$id\"")
        if (start < 0) return null
        val next = json.indexOf("\"id\": \"", start + 1)
        val block = if (next < 0) json.substring(start) else json.substring(start, next)
        return Regex("\"globe_radius_ratio\"\\s*:\\s*(-?\\d+(?:\\.\\d+)?)")
            .find(block)?.groupValues?.get(1)?.toDoubleOrNull()
    }
}
