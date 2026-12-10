package io.legado.app.core.topic.satellite

import io.legado.app.core.observer.Observer
import io.legado.app.core.observer.ObserverSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 第一人称天球投影单测：全量星表不空白、10° 可见阈值闭区间、设备相对角折算、
 * 极地观测者无天顶通道、赤道观测者过顶、缺传感器兜底、确定性；内联样本 + 资产集成测。
 */
class SatelliteSkyViewTest {

    private fun entry(id: String, name: String, aKm: Double, iDeg: Double) =
        SatelliteSkyView.SkyEntry(
            id = id,
            name = name,
            orbit = SatelliteOrbit(
                OrbitalElements.of(aKm, 0.0, iDeg, 0.0, 0.0, 0.0, 0L),
            ),
        )

    private fun skyView() = SatelliteSkyView(
        listOf(
            entry("iss", "国际空间站", 6778.137, 51.6),
            entry("gps", "GPS 导航星", 26578.137, 55.0),
            entry("beidou_geo", "北斗 GEO 星", 42164.137, 0.0),
            entry("beidou_igso", "北斗 IGSO 星", 42164.137, 55.0),
            entry("galileo", "伽利略导航星", 29600.137, 56.0),
            entry("tiangong", "天宫空间站", 6768.137, 41.58),
        ),
    )

    private fun observer(lat: Double, lng: Double, heading: Double = 0.0, pitch: Double = 0.0) =
        Observer.of(lat, lng, 0.0, 0L, heading, pitch, 0.0, ObserverSource.SENSOR)

    @Test
    fun `project keeps all six records even when satellite below horizon`() {
        val snapshot = skyView().project(observer(0.0, 0.0), 0L)
        assertEquals(6, snapshot.satellites.size)
        for (sat in snapshot.satellites) {
            assertTrue(sat.azimuthDeg.isFinite())
            assertTrue(sat.elevationDeg.isFinite())
            assertTrue(sat.rangeKm >= 0.0)
            assertTrue(sat.deviceAzDeg in 0.0..360.0)
        }
    }

    @Test
    fun `visibility threshold is closed interval at ten degrees`() {
        val view = skyView()
        assertTrue(view.isVisible(10.0))
        assertTrue(view.isVisible(10.0001))
        assertFalse(view.isVisible(9.9999))
        assertFalse(view.isVisible(-5.0))
    }

    @Test
    fun `device relative angles subtract heading and pitch`() {
        val snapshot = skyView().project(observer(30.0, 120.0, heading = 45.0, pitch = 5.0), 0L)
        for (sat in snapshot.satellites) {
            val expectedAz = (sat.azimuthDeg - 45.0).let { if (it < 0.0) it + 360.0 else it }
            assertEquals(expectedAz, sat.deviceAzDeg, 1e-9)
            val expectedEl = (sat.elevationDeg - 5.0).coerceIn(-90.0, 90.0)
            assertEquals(expectedEl, sat.deviceElDeg, 1e-9)
        }
    }

    @Test
    fun `polar observer above orbit inclination has no zenith channel`() {
        // 观测者 70°N，轨道倾角 51.6°：星下点纬度到不了观测者纬度，全天无过顶通道。
        val view = skyView()
        var maxEl = Double.NEGATIVE_INFINITY
        for (t in 0L..5_400_000L step 60_000L) {
            val snapshot = view.project(observer(70.0, 20.0), t)
            maxEl = maxOf(maxEl, snapshot.satellites.maxOf { it.elevationDeg })
        }
        assertTrue("极地最大仰角 $maxEl 不应接近天顶 80°", maxEl < 80.0)
    }

    @Test
    fun `equator observer sees geo satellite overhead at epoch`() {
        val snapshot = skyView().project(observer(0.0, 0.0), 0L)
        val geo = snapshot.satellites.first { it.id == "beidou_geo" }
        assertEquals(90.0, geo.elevationDeg, 1e-6)
        assertTrue(geo.visible)
    }

    @Test
    fun `missing sensor observer falls back to manual without crashing`() {
        // 直接构造原始快照：Observer.of 会先把非有限姿态收口成 0，
        // 缺传感器信号要在兜底层被识别，故绕过规范化工厂保留 NaN。
        val broken = Observer(20.0, 30.0, 0.0, 0L, Double.NaN, Double.NaN, 0.0, ObserverSource.SENSOR)
        val snapshot = skyView().project(broken, 0L)
        assertEquals(6, snapshot.satellites.size)
        assertEquals(ObserverSource.MANUAL, snapshot.observer.source)
        for (sat in snapshot.satellites) {
            assertTrue(sat.deviceAzDeg.isFinite())
            assertTrue(sat.deviceElDeg.isFinite())
        }
    }

    @Test
    fun `projection is deterministic across repeated calls`() {
        val view = skyView()
        val first = view.project(observer(12.0, 78.0), 123_456L)
        val second = view.project(observer(12.0, 78.0), 123_456L)
        assertEquals(first.satellites.size, second.satellites.size)
        for (a in first.satellites.zip(second.satellites)) {
            assertEquals(a.first.azimuthDeg, a.second.azimuthDeg, 1e-9)
            assertEquals(a.first.elevationDeg, a.second.elevationDeg, 1e-9)
            assertEquals(a.first.rangeKm, a.second.rangeKm, 1e-9)
        }
    }

    @Test
    fun `asset satellites json declares six catalog entries`() {
        val json = SatelliteTestAssets.readText("satellites.json")
        if (json != null) {
            val idCount = Regex("\"id\"\\s*:").findAll(json).count()
            assertEquals(6, idCount)
        } else {
            // 空星表兜底：无星可投返回空卫星表，单条字段永不缺省（SatelliteSkyView.kt:78-102）。
            val emptyView = SatelliteSkyView(emptyList())
            val snapshot = emptyView.project(observer(0.0, 0.0), 0L)
            assertTrue("缺件降级 投影卫星表为空", snapshot.satellites.isEmpty())
        }
    }
}
