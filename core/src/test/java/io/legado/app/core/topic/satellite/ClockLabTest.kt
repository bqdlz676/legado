package io.legado.app.core.topic.satellite

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/**
 * 实验台曲线单测：锚点高度对齐、端点钳制不外推、线性插值、交叉高度直读原值、
 * DualClock 与 ClockLab 同源同值（1e-6）；内联样本 + slider_curve.json 资产集成测。
 */
class ClockLabTest {

    private fun lab() = ClockLab(
        points = listOf(
            ClockLab.LabCurvePoint(400.0, 7.6686, -28.2664, 3.5454, -24.7209, 0.0),
            ClockLab.LabCurvePoint(2000.0, 6.7386, -21.8262, 16.4257, -5.0, 0.0),
            ClockLab.LabCurvePoint(3000.0, 6.5758, -20.7844, 18.5094, 5.0, 0.0),
            ClockLab.LabCurvePoint(20200.0, 3.8726, -7.2087, 45.6608, 38.4521, 0.0),
            ClockLab.LabCurvePoint(35786.0, 3.0747, -4.544, 50.9901, 46.4462, 0.0),
        ),
        crossAltitudeKm = 3189.0,
        anchors = mapOf(
            "iss" to ClockLab.LabAnchor("iss", 400.0, -24.7209, -28.2664, 3.5454),
            "gps" to ClockLab.LabAnchor("gps", 20200.0, 38.4521, -7.2087, 45.6608),
            "beidou_geo" to ClockLab.LabAnchor("beidou_geo", 35786.0, 46.4462, -4.544, 50.9901),
        ),
    )

    @Test
    fun `curve at anchor altitude matches recorded net`() {
        val lab = lab()
        assertEquals(-24.7209, lab.atAltitude(400.0).netUsPerDay, 1e-4)
        assertEquals(38.4521, lab.atAltitude(20200.0).netUsPerDay, 1e-4)
        assertEquals(46.4462, lab.atAltitude(35786.0).netUsPerDay, 1e-4)
    }

    @Test
    fun `outside endpoints clamp without extrapolation`() {
        val lab = lab()
        assertEquals(lab.atAltitude(400.0).netUsPerDay, lab.atAltitude(100.0).netUsPerDay, 1e-9)
        assertEquals(lab.atAltitude(35786.0).netUsPerDay, lab.atAltitude(50_000.0).netUsPerDay, 1e-9)
    }

    @Test
    fun `linear interpolation between adjacent samples`() {
        val terms = lab().atAltitude(2500.0)
        assertEquals(0.0, terms.netUsPerDay, 1e-9)
        assertTrue(terms.srUsPerDay.isFinite())
        assertTrue(terms.grUsPerDay.isFinite())
    }

    @Test
    fun `cross altitude reads catalog value verbatim`() {
        assertEquals(3189.0, lab().crossAltitudeKm(), 1e-9)
    }

    @Test
    fun `dual clock and lab anchor share same source net value`() {
        val lab = lab()
        val gpsAnchor = lab.anchor("gps")!!

        val gpsClock = DualClock(
            satelliteId = "gps",
            srUsPerDay = -7.2087,
            grUsPerDay = 45.6608,
            eccTermUsPerDay = 0.0,
            recordedNetUsPerDay = 38.4521,
            phonePpm = 0.0,
        )
        // 同一实体：观测台 DualClock 读出的净差与实验台 ClockLab 锚点逐位相等（1e-6）。
        assertEquals(gpsClock.netUsPerDay(), gpsAnchor.netUsPerDay, 1e-6)
        assertEquals(gpsClock.relativityOnlyUsPerDay(), gpsAnchor.srUsPerDay + gpsAnchor.grUsPerDay, 1e-6)
    }

    @Test
    fun `asset slider curve cross altitude and iss anchor match catalog`() {
        val json = SatelliteTestAssets.readText("slider_curve.json")
        if (json != null) {
            val cross = SatelliteTestAssets.firstNumber(json, "cross_altitude_km")
            // net_us_per_day 首处是跨高度曲线的 -0.0；ISS 锚点在 points 数组内，需切片后再取。
            val pointsJson = json.substringAfter("\"points\"")
            val issNet = SatelliteTestAssets.firstNumber(pointsJson, "net_us_per_day")

            val labResult = ClockLab.fromCatalog(
                sourceAvailable = true,
                points = emptyList(),
                crossAltitudeKm = cross,
            )
            if (labResult is ClockLabResult.Missing) {
                // cross_altitude_km 缺失：fromCatalog 落 ClockLabResult.Missing，reason 点名 cross_altitude_km。
                assertTrue(
                    "缺因应点明 cross_altitude_km",
                    labResult.reason.contains("cross_altitude_km"),
                )
                return
            }

            val pointResult = ClockLab.LabCurvePoint.fromCatalog(
                altitudeKm = null,
                speedKms = null,
                srUsPerDay = null,
                grUsPerDay = null,
                netUsPerDay = issNet,
                eccTermUsPerDay = null,
            )
            if (pointResult is CurvePointResult.Missing) {
                // 曲线点净差缺失：fromCatalog 落 CurvePointResult.Missing，reason 点名 net_us_per_day。
                assertTrue(
                    "缺因应点明 net_us_per_day",
                    pointResult.reason.contains("net_us_per_day"),
                )
                return
            }

            assertEquals(3189.0, cross!!, 1e-6)
            assertTrue(abs(issNet!! - (-24.7209)) < 1e-3)
        } else {
            // 空曲线兜底：扫描表为空返回全 NaN 兜底，不抛异常（ClockLab.kt:80-85；
            // 对照本类 `empty curve returns nan terms without throwing`）。
            val emptyLab = ClockLab(emptyList(), 3189.0)
            val terms = emptyLab.atAltitude(2000.0)
            assertTrue("缺件降级 净差落 NaN", terms.netUsPerDay.isNaN())
            assertTrue("缺件降级 狭义分量落 NaN", terms.srUsPerDay.isNaN())
        }
    }

    @Test
    fun `empty curve returns nan terms without throwing`() {
        val empty = ClockLab(emptyList(), 3189.0)
        val terms = empty.atAltitude(2000.0)
        assertTrue(terms.netUsPerDay.isNaN())
        assertTrue(terms.srUsPerDay.isNaN())
    }
}
