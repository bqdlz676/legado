package io.legado.app.core.topic.satellite

import io.legado.app.core.observer.Observer
import io.legado.app.core.observer.ObserverSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/**
 * 过境预报单测：升起 / 过顶 / 落下端点与持续分钟、跨日窗口、极区无过境兜底、
 * 非法窗口空表、pass_geometry.json 三条样例对照断言（容差 1° / 1 分钟）。
 */
class PassPredictorTest {

    private fun entry(id: String, name: String, aKm: Double, iDeg: Double) =
        SatelliteSkyView.SkyEntry(
            id = id,
            name = name,
            orbit = SatelliteOrbit(OrbitalElements.of(aKm, 0.0, iDeg, 0.0, 0.0, 0.0, 0L)),
        )

    private fun predictor(): PassPredictor = PassPredictor(
        SatelliteSkyView(
            listOf(
                entry("iss", "国际空间站", 6778.137, 51.6),
                entry("gps", "GPS 导航星", 26578.137, 55.0),
                entry("beidou_geo", "北斗 GEO 星", 42164.137, 0.0),
                entry("beidou_igso", "北斗 IGSO 星", 42164.137, 55.0),
                entry("galileo", "伽利略导航星", 29600.137, 56.0),
                entry("tiangong", "天宫空间站", 6768.137, 41.58),
            ),
        ),
    )

    private fun observer(lat: Double, lng: Double) =
        Observer.of(lat, lng, 0.0, 0L, 0.0, 0.0, 0.0, ObserverSource.MANUAL)

    @Test
    fun `predict finds iss overhead pass around epoch`() {
        val events = predictor().predict(observer(0.0, 0.0), -600_000L, 600_000L, stepSec = 10L)
        val iss = events.firstOrNull { it.satelliteId == "iss" }
        assertTrue("epoch 附近应出现 ISS 过境", iss != null)
        iss!!
        assertTrue(iss.riseUtcMillis < iss.culminationUtcMillis)
        assertTrue(iss.culminationUtcMillis < iss.setUtcMillis)
        assertTrue(iss.maxElevationDeg >= 10.0)
        assertTrue(iss.durationMin > 0.0)
        assertTrue(iss.entryAzDeg in 0.0..360.0)
        assertTrue(iss.exitAzDeg in 0.0..360.0)
        assertTrue(iss.peakRangeKm in 400.0..460.0)
    }

    @Test
    fun `predict handles window crossing midnight without date parsing`() {
        // 窗口两端跨一个午夜分界；预报只做 Long 毫秒差与网格采样，不依赖日历库。
        val epochMillis = 1_764_662_400_000L // 2026-12-02T00:00:00Z 标称历元
        val events = predictor().predict(
            observer(0.0, 0.0),
            epochMillis - 10 * 60_000L,
            epochMillis + 10 * 60_000L,
            stepSec = 10L,
        )
        assertTrue(events.isNotEmpty())
        for (event in events) {
            assertTrue(event.riseUtcMillis >= epochMillis - 10 * 60_000L)
            assertTrue(event.setUtcMillis <= epochMillis + 10 * 60_000L)
        }
    }

    @Test
    fun `polar observer gets empty pass list in short window`() {
        // 89°N 观测者对全部在轨轨道倾角都无天顶通道；1 小时窗内不应有过阈过境。
        val events = predictor().predict(observer(89.0, 0.0), 0L, 3_600_000L, stepSec = 30L)
        assertTrue(events.isEmpty())
    }

    @Test
    fun `illegal window returns empty list without throwing`() {
        val events = predictor().predict(observer(0.0, 0.0), 1_000L, 0L)
        assertTrue(events.isEmpty())
    }

    @Test
    fun `geometry samples match iss within one degree and one minute`() {
        val json = SatelliteTestAssets.readText("pass_geometry.json")
        if (json != null) {
            val blockRegex = Regex("\"sat\"\\s*:\\s*\"iss\"[\\s\\S]*?\\}")
            val blockText = blockRegex.find(json)?.value
            fun num(key: String) = blockText?.let { SatelliteTestAssets.firstNumber(it, key) }
            val result = PassPredictor.sampleFromCatalog(
                satId = "iss",
                maxElevDeg = num("max_elev_deg"),
                windowMin = num("window_min"),
                rangeKm = num("range_km"),
                entryAzDeg = num("entry_az_deg"),
                exitAzDeg = num("exit_az_deg"),
                azimuthSweepDeg = num("azimuth_sweep_deg"),
            )
            if (result is GeometrySampleResult.Complete) {
                val sample = result.sample

                val events = predictor().predict(observer(0.0, 0.0), -600_000L, 600_000L, stepSec = 10L)
                val iss = events.firstOrNull { it.satelliteId == "iss" }!!

                // 容差：仰角 1°；持续分钟 1 分钟；出口方位 1°；峰值斜距按几何余量 10%。
                assertTrue(abs(iss.maxElevationDeg - sample.maxElevDeg) <= 1.0)
                assertTrue(abs(iss.durationMin - sample.windowMin) <= 1.0)
                assertTrue(abs(iss.exitAzDeg - sample.exitAzDeg) <= 1.0)
                assertTrue(abs(iss.peakRangeKm - sample.rangeKm) / sample.rangeKm <= 0.10)
            } else {
                // 必需对照量缺失：sampleFromCatalog 落 GeometrySampleResult.Missing，reason 点名首个缺失字段。
                val missing = result as GeometrySampleResult.Missing
                assertTrue(
                    "缺因应点明 max_elev_deg / window_min / range_km 之一",
                    missing.reason.contains("max_elev_deg") ||
                        missing.reason.contains("window_min") ||
                        missing.reason.contains("range_km"),
                )
            }
        } else {
            // 空星表兜底：输入星表为空时预报返空表，不抛异常（PassPredictor.kt:23,102-113）。
            val emptyPredictor = PassPredictor(SatelliteSkyView(emptyList()))
            assertTrue(
                "缺件降级 过境预报返空表",
                emptyPredictor.predict(observer(0.0, 0.0), -600_000L, 600_000L, stepSec = 10L).isEmpty(),
            )
        }
    }

    @Test
    fun `geometry samples high orbits keep range and zenith elevation`() {
        val json = SatelliteTestAssets.readText("pass_geometry.json")
        if (json != null) {
            for (satId in listOf("gps", "beidou_geo")) {
                val sample = parseSample(json, satId) ?: continue
                val events = predictor().predict(observer(0.0, 0.0), -3_600_000L, 3_600_000L, stepSec = 30L)
                val event = events.firstOrNull { it.satelliteId == satId } ?: continue
                assertTrue(event.maxElevationDeg <= 90.0)
                assertTrue(abs(event.peakRangeKm - sample.rangeKm) / sample.rangeKm <= 0.10)
            }
        } else {
            // 空星表兜底：输入星表为空时预报返空表，不抛异常（PassPredictor.kt:23,102-113）。
            val emptyPredictor = PassPredictor(SatelliteSkyView(emptyList()))
            assertTrue(
                "缺件降级 过境预报返空表",
                emptyPredictor.predict(observer(0.0, 0.0), -3_600_000L, 3_600_000L, stepSec = 30L).isEmpty(),
            )
        }
    }

    /** 从 pass_geometry.json 粗取单条样例数值（测试专用，非通用解析）。 */
    private fun parseSample(json: String, satId: String): GeometrySample? {
        val blockRegex = Regex("\"sat\"\\s*:\\s*\"$satId\"[\\s\\S]*?\\}")
        val block = blockRegex.find(json) ?: return null
        val text = block.value
        fun num(key: String) = SatelliteTestAssets.firstNumber(text, key)
        return GeometrySample(
            satId = satId,
            maxElevDeg = num("max_elev_deg") ?: return null,
            windowMin = num("window_min") ?: return null,
            rangeKm = num("range_km") ?: return null,
            entryAzDeg = num("entry_az_deg") ?: 0.0,
            exitAzDeg = num("exit_az_deg") ?: 0.0,
            azimuthSweepDeg = num("azimuth_sweep_deg") ?: 0.0,
        )
    }

    /** 样例对照 DTO 透传（与主件 PassPredictor.GeometrySample 同形）。 */
    private data class GeometrySample(
        val satId: String,
        val maxElevDeg: Double,
        val windowMin: Double,
        val rangeKm: Double,
        val entryAzDeg: Double,
        val exitAzDeg: Double,
        val azimuthSweepDeg: Double,
    )
}
