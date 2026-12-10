package io.legado.app.ui.map.port

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * FU-233 [GlobeTracePort] 契约语义与 [InMemoryGlobeTracePort] 确定性投影单测。
 *
 * 纯 JVM：不引 Android / Compose 类型，不跑时钟、不取随机。每条断言都给具体期望值；
 * 被过滤条目不进返回表，跳过计数由调用方在返回值外完成，端口不回 skipped 字段。
 */
class GlobeTracePortTest {

    private val port: GlobeTracePort = InMemoryGlobeTracePort()

    private fun project(lat: Double, lon: Double, fov: Float = 180f) =
        port.project(listOf(GeoPoint(lat = lat, lon = lon)), fov).firstOrNull()

    @Test
    fun `empty input projects to empty result`() {
        val result = port.project(emptyList(), 60f)
        assertTrue(result.isEmpty())
    }

    @Test
    fun `equator prime meridian lands at origin and visible`() {
        val point = project(0.0, 0.0)
        requireNotNull(point)
        assertEquals(0f, point.x, 1e-6f)
        assertEquals(0f, point.y, 1e-6f)
        assertTrue(point.visible)
    }

    @Test
    fun `valid point maps to normalized plane coordinate`() {
        val point = project(0.0, 90.0)
        requireNotNull(point)
        assertEquals(0.5f, point.x, 1e-6f)
        assertEquals(0f, point.y, 1e-6f)
        assertTrue(point.visible)
    }

    @Test
    fun `latitude below south pole is filtered out`() {
        val result = port.project(listOf(GeoPoint(lat = -90.1, lon = 0.0)), 60f)
        assertTrue(result.isEmpty())
    }

    @Test
    fun `latitude above north pole is filtered out`() {
        val result = port.project(listOf(GeoPoint(lat = 90.1, lon = 0.0)), 60f)
        assertTrue(result.isEmpty())
    }

    @Test
    fun `longitude below minus 180 is filtered out`() {
        val result = port.project(listOf(GeoPoint(lat = 0.0, lon = -180.1)), 60f)
        assertTrue(result.isEmpty())
    }

    @Test
    fun `longitude above 180 is filtered out`() {
        val result = port.project(listOf(GeoPoint(lat = 0.0, lon = 180.1)), 60f)
        assertTrue(result.isEmpty())
    }

    @Test
    fun `NaN latitude is filtered out`() {
        val result = port.project(
            listOf(GeoPoint(lat = Double.NaN, lon = 0.0)),
            60f,
        )
        assertTrue(result.isEmpty())
    }

    @Test
    fun `NaN longitude is filtered out`() {
        val result = port.project(
            listOf(GeoPoint(lat = 0.0, lon = Double.NaN)),
            60f,
        )
        assertTrue(result.isEmpty())
    }

    @Test
    fun `mixed valid and invalid keeps valid entries only`() {
        val result = port.project(
            listOf(
                GeoPoint(lat = 0.0, lon = 0.0),
                GeoPoint(lat = 91.0, lon = 0.0),
                GeoPoint(lat = 0.0, lon = 181.0),
            ),
            180f,
        )
        assertEquals(1, result.size)
        assertEquals(0f, result.first().x, 1e-6f)
        assertEquals(0f, result.first().y, 1e-6f)
    }

    @Test
    fun `narrow fov shrinks projected scale`() {
        val wide = project(0.0, 90.0, fov = 180f)
        val narrow = project(0.0, 90.0, fov = 18f)
        requireNotNull(wide)
        requireNotNull(narrow)
        assertEquals(0.5f, wide.x, 1e-6f)
        assertEquals(0.05f, narrow.x, 1e-6f)
    }

    @Test
    fun `fov below lower bound is clamped to narrowest scale`() {
        val point = project(0.0, 90.0, fov = 1f)
        requireNotNull(point)
        assertEquals(0.05f, point.x, 1e-6f)
    }

    @Test
    fun `fov above upper bound is clamped to full scale`() {
        val point = project(0.0, 90.0, fov = 360f)
        requireNotNull(point)
        assertEquals(0.5f, point.x, 1e-6f)
    }

    @Test
    fun `back hemisphere corner is projected but marked invisible`() {
        val point = project(90.0, 180.0)
        requireNotNull(point)
        assertEquals(1f, point.x, 1e-6f)
        assertEquals(-1f, point.y, 1e-6f)
        assertFalse(point.visible)
    }

    @Test
    fun `filtered skipped count stays outside return value`() {
        val raw = listOf(
            GeoPoint(lat = 0.0, lon = 0.0),
            GeoPoint(lat = 45.0, lon = 30.0),
            GeoPoint(lat = 200.0, lon = 0.0),
            GeoPoint(lat = 0.0, lon = -200.0),
        )
        val result = port.project(raw, 180f)
        val skipped = raw.size - result.size
        assertEquals(2, result.size)
        assertEquals(2, skipped)
        assertEquals(0f, result[0].x, 1e-6f)
    }
}
