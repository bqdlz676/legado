package io.legado.app.ui.map.globe.astro.layer

import io.legado.app.ui.map.globe.astro.cosmo.CosmoParams
import io.legado.app.ui.map.globe.astro.cosmo.Wuxing
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.sqrt

/**
 * 道相图层纯函数几何单测（N-020 S2；切片-27 冲突 14/15/16、T1 单测锚点）。
 *
 * 覆盖：回归线 ±23.44、直射点与赤纬同向量、冬夏至相位、五锚点不重合且落中国区盒、
 * 节气盘角度↔黄经换算与吸附三边界（正好中点 / 越界 / NaN）、物候线端点在带内。
 * 纯 JVM：只用 org.junit，不碰 Android / Canvas。
 */
class CosmoGeometryTest {

    private companion object {
        const val TILT: Double = CosmoParams.AXIAL_TILT_ASTRONOMICAL_DEG
        const val EPS: Double = 1e-9
    }

    // ───────────────────── 回归线 ─────────────────────

    @Test
    fun `回归线-南北纬等于历算倾角正负二十三点四四`() {
        val (south, north) = CosmoGeometry.tropicLatitudes()
        assertEquals(-TILT, south, EPS)
        assertEquals(TILT, north, EPS)
    }

    // ───────────────────── 直射点 ─────────────────────

    @Test
    fun `直射点-纬度等于赤纬同向量`() {
        val declination = 12.34
        val (lat, _) = CosmoGeometry.subSolarLatLng(declination, 30.0)
        assertEquals(declination, lat, EPS)
    }

    @Test
    fun `直射点-赤纬越界钳制在回归线带内`() {
        val (latHigh, _) = CosmoGeometry.subSolarLatLng(89.0, 0.0)
        val (latLow, _) = CosmoGeometry.subSolarLatLng(-89.0, 0.0)
        assertEquals(TILT, latHigh, EPS)
        assertEquals(-TILT, latLow, EPS)
    }

    @Test
    fun `直射点-经度跨一百八十度归一到正负一百八十`() {
        val (_, lngOver) = CosmoGeometry.subSolarLatLng(0.0, 200.0)
        val (_, lngUnder) = CosmoGeometry.subSolarLatLng(0.0, -200.0)
        assertTrue(lngOver in -180.0..180.0)
        assertTrue(lngUnder in -180.0..180.0)
        assertEquals(-160.0, lngOver, EPS)
        assertEquals(160.0, lngUnder, EPS)
    }

    // ───────────────────── 五方锚点 ─────────────────────

    @Test
    fun `锚点-投影方向均为单位球面向量`() {
        CosmoGeometry.anchorDirections().forEach { dir ->
            val len = sqrt(dir.x * dir.x + dir.y * dir.y + dir.z * dir.z)
            assertEquals(1.0, len, 1e-6)
        }
    }

    @Test
    fun `锚点-五方互不重合`() {
        val dirs = CosmoGeometry.anchorDirections()
        assertEquals(5, dirs.size)
        dirs.forEachIndexed { i, a ->
            dirs.forEachIndexed { j, b ->
                if (i != j) {
                    assertTrue("锚点 $i 与 $j 重合", a.dot(b) < 1.0 - 1e-9)
                }
            }
        }
    }

    @Test
    fun `锚点-纬度落在十八到四十五度中国区盒`() {
        Wuxing.ANCHORS.forEach { anchor ->
            assertTrue(anchor.lat in CosmoParams.CHINA_BOX_MIN_LAT..CosmoParams.CHINA_BOX_MAX_LAT)
        }
    }

    @Test
    fun `锚点-经度落在七十三到一百三十五度中国区盒`() {
        Wuxing.ANCHORS.forEach { anchor ->
            assertTrue(anchor.lng in CosmoParams.CHINA_BOX_MIN_LNG..CosmoParams.CHINA_BOX_MAX_LNG)
        }
    }

    @Test
    fun `锚点-方向与经纬度互逆`() {
        Wuxing.ANCHORS.forEach { anchor ->
            val dir = CosmoGeometry.anchorDirection(anchor.lat, anchor.lng)
            val (lat, lng) = CosmoGeometry.latLngOf(dir)
            assertEquals(anchor.lat, lat, 1e-6)
            assertEquals(anchor.lng, lng, 1e-6)
        }
    }

    // ───────────────────── 物候锋线 ─────────────────────

    @Test
    fun `物候线-两端纬度都在回归线带内`() {
        val (west, east) = CosmoGeometry.houLineEndpoints(20.0)
        assertTrue(west.first in -TILT..TILT)
        assertTrue(east.first in -TILT..TILT)
    }

    @Test
    fun `物候线-两端经度跨正负一百八十度`() {
        val (west, east) = CosmoGeometry.houLineEndpoints(0.0)
        assertEquals(-180.0, west.second, EPS)
        assertEquals(180.0, east.second, EPS)
    }

    // ───────────────────── 节气盘角度 ↔ 黄经 ─────────────────────

    @Test
    fun `盘角-夏至黄经九十映射盘顶零度`() {
        assertEquals(0.0, CosmoGeometry.longitudeToDialDeg(90.0), EPS)
    }

    @Test
    fun `盘角-黄经与盘角往返互逆`() {
        listOf(0.0, 45.0, 90.0, 135.0, 180.0, 225.0, 270.0, 315.0).forEach { lon ->
            val back = CosmoGeometry.dialDegToLongitude(CosmoGeometry.longitudeToDialDeg(lon))
            assertEquals(lon, back, 1e-6)
        }
    }

    @Test
    fun `竖轴分数-夏至为零冬至为一春秋分零点五`() {
        assertEquals(0f, CosmoGeometry.dialVerticalFraction(TILT), 1e-6f)
        assertEquals(1f, CosmoGeometry.dialVerticalFraction(-TILT), 1e-6f)
        assertEquals(0.5f, CosmoGeometry.dialVerticalFraction(0.0), 1e-6f)
    }

    // ───────────────────── 吸附最近节气（三边界）─────────────────────

    @Test
    fun `吸附-夏至锚角命中夏至`() {
        val snapped = CosmoGeometry.snapToJieqi(90.0)
        assertEquals("夏至", snapped.name)
    }

    @Test
    fun `吸附-正好中点归向上一锚角`() {
        // 7.5° 是春分 0° 与清明 15° 的正中点；与 Jieqi.jieqiAt 同一半归一口径 → 清明 15°。
        val snapped = CosmoGeometry.snapToJieqi(7.5)
        assertEquals("清明", snapped.name)
        assertEquals(15.0, snapped.solarLongitudeDeg, EPS)
    }

    @Test
    fun `吸附-越界三百六十归一到春分锚角`() {
        val snapped = CosmoGeometry.snapToJieqi(360.0)
        assertEquals("春分", snapped.name)
        assertEquals(0.0, snapped.solarLongitudeDeg, EPS)
    }

    @Test
    fun `吸附-NaN回落零黄经节气不抛异常`() {
        val snapped = CosmoGeometry.snapToJieqi(Double.NaN)
        assertNotNull(snapped)
        assertEquals("春分", snapped.name)
    }

    @Test
    fun `吸附-冬至锚角命中冬至`() {
        val snapped = CosmoGeometry.snapToJieqi(270.0)
        assertEquals("冬至", snapped.name)
    }

    @Test
    fun `吸附-赤纬冬至相位零夏至相位一`() {
        // 冬夏至相位判据：与 CosmoState.yinYangPhase 同一归一（冬至 0、夏至 1）。
        val winter = CosmoGeometry.dialVerticalFraction(-TILT)
        val summer = CosmoGeometry.dialVerticalFraction(TILT)
        assertTrue(abs(winter - 1f) <= 1e-6f)
        assertTrue(abs(summer - 0f) <= 1e-6f)
    }
}
