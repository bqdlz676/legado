package io.legado.app.core.topic.satellite

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/**
 * 轨道来源裁决单测：正常接入、坏行回落、缺行回落、超期回落四态；非北斗四星忽略 TLE；
 * 离线三档置信度；六星批量裁决。
 */
class SatelliteOrbitSourceTest {

    private companion object {
        const val DAY = 86_400_000L
    }

    private val now: Long = 1_766_000_000_000L

    private fun offline(aKm: Double, epochMillis: Long) = OrbitalElements.of(
        aKm = aKm, e = 0.0, iDeg = 0.0, raanDeg = 0.0, argpDeg = 0.0, m0Deg = 0.0,
        epochUtcMillis = epochMillis,
    )

    private fun near(actual: Double, expected: Double, eps: Double) =
        assertTrue("期望 $expected，实得 $actual", abs(actual - expected) < eps)

    private val badTle =
        "1 48901U 23001A   26341.50000000  .00000000  00000-0  00000-0 0  9990\n" +
            "2 48901 XXXXXXXX  100.000 0000721  90.000 270.000  1.00270000 99999"

    @Test
    fun `beidou igso with valid tle switches to live ok source`() {
        val text = SatelliteTestAssets.tleSample(55.0, 120.0, 0.0000721, 90.0, 270.0, 1.0027)
        val epoch = TleParser.parse(text)!!.epochUtcMillis
        val src = SatelliteOrbitResolver.resolve("beidou_igso", offline(42164.137, epoch), text, nowUtcMillis = epoch)
        assertTrue(src.liveFromTle)
        assertEquals(OrbitSourceKind.TLE_LIVE, src.kind)
        assertEquals("TLE 实时根数", src.sourceLabel)
        assertEquals(OrbitConfidence.OK, src.confidence)
        near(55.0, src.elements.iDeg, 1e-4)
    }

    @Test
    fun `beidou geo with bad tle line falls back to offline`() {
        val src = SatelliteOrbitResolver.resolve("beidou_geo", offline(42164.137, now), badTle, nowUtcMillis = now)
        assertFalse(src.liveFromTle)
        assertEquals(OrbitSourceKind.OFFLINE_NOMINAL, src.kind)
        near(42164.137, src.elements.aKm, 1e-9)
        assertNotNull(src.note)
    }

    @Test
    fun `missing tle text stays offline nominal`() {
        val src = SatelliteOrbitResolver.resolve("beidou_geo", offline(42164.137, now), null, nowUtcMillis = now)
        assertFalse(src.liveFromTle)
        assertEquals(OrbitSourceKind.OFFLINE_NOMINAL, src.kind)
        assertEquals("离线标称根数", src.sourceLabel)
        near(42164.137, src.elements.aKm, 1e-9)
    }

    @Test
    fun `expired tle falls back to offline nominal`() {
        val text = SatelliteTestAssets.tleSample(0.05, 100.0, 0.0000721, 90.0, 270.0, 1.0027)
        val expiredNow = TleParser.parse(text)!!.epochUtcMillis + 60L * DAY
        val src = SatelliteOrbitResolver.resolve("beidou_geo", offline(42164.137, expiredNow), text, nowUtcMillis = expiredNow)
        assertFalse(src.liveFromTle)
        assertEquals(OrbitSourceKind.OFFLINE_NOMINAL, src.kind)
        near(42164.137, src.elements.aKm, 1e-9)
        assertTrue(src.note != null && src.note!!.contains("超期"))
    }

    @Test
    fun `non eligible satellite ignores tle and stays offline`() {
        val text = SatelliteTestAssets.tleSample(51.6, 0.0, 0.0, 0.0, 0.0, 15.5)
        val src = SatelliteOrbitResolver.resolve("iss", offline(6778.137, now), text, nowUtcMillis = now)
        assertFalse(src.liveFromTle)
        assertEquals(OrbitSourceKind.OFFLINE_NOMINAL, src.kind)
        near(6778.137, src.elements.aKm, 1e-9)
        assertNotNull(src.note)
    }

    @Test
    fun `offline confidence tiers ok warn low by epoch age`() {
        val ok = SatelliteOrbitResolver.resolve("gps", offline(26578.137, now - 3L * DAY), null, nowUtcMillis = now)
        val warn = SatelliteOrbitResolver.resolve("gps", offline(26578.137, now - 15L * DAY), null, nowUtcMillis = now)
        val low = SatelliteOrbitResolver.resolve("gps", offline(26578.137, now - 45L * DAY), null, nowUtcMillis = now)
        assertEquals(OrbitConfidence.OK, ok.confidence)
        assertEquals(OrbitConfidence.WARN, warn.confidence)
        assertEquals(OrbitConfidence.LOW, low.confidence)
    }

    @Test
    fun `resolve all keeps two beidou live and four offline`() {
        val geo = SatelliteTestAssets.tleSample(0.05, 100.0, 0.0000721, 90.0, 270.0, 1.0027)
        val igso = SatelliteTestAssets.tleSample(55.0, 120.0, 0.0000721, 90.0, 270.0, 1.0027)
        val epoch = TleParser.parse(geo)!!.epochUtcMillis
        val offlineList = listOf(
            "iss" to offline(6778.137, epoch),
            "gps" to offline(26578.137, epoch),
            "beidou_geo" to offline(42164.137, epoch),
            "beidou_igso" to offline(42164.137, epoch),
            "galileo" to offline(29600.137, epoch),
            "tiangong" to offline(6768.137, epoch),
        )
        val sources = SatelliteOrbitResolver.resolveAll(
            offlineList, mapOf("beidou_geo" to geo, "beidou_igso" to igso), nowUtcMillis = epoch,
        )
        val byId = sources.associateBy { it.id }
        assertEquals(6, sources.size)
        assertTrue(byId.getValue("beidou_geo").liveFromTle)
        assertTrue(byId.getValue("beidou_igso").liveFromTle)
        assertFalse(byId.getValue("iss").liveFromTle)
        assertFalse(byId.getValue("gps").liveFromTle)
        assertFalse(byId.getValue("galileo").liveFromTle)
        assertFalse(byId.getValue("tiangong").liveFromTle)
    }
}
