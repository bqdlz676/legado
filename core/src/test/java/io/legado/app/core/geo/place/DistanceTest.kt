package io.legado.app.core.geo.place

import io.legado.app.core.geo.place.distance.CoordClamp
import io.legado.app.core.geo.place.distance.DistQuery
import io.legado.app.core.geo.place.distance.DistanceUnit
import io.legado.app.core.geo.place.distance.GeoDistance
import io.legado.app.core.geo.place.distance.SphereCoord
import io.legado.app.core.geo.place.distance.SphereDistance
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 球面距离层单测（纯 JVM，只用 org.junit；浮点断言带容差）。
 * 覆盖：同点 0、经纬钳制边界、非有限值兜底、已知城市对距离量级、
 * 公里 / 里双单位换算、距离对称性。
 */
class DistanceTest {

    private val beijing = SphereCoord(39.9042, 116.4074)
    private val shanghai = SphereCoord(31.2304, 121.4737)

    // —— 同点短路 ——

    @Test
    fun `same point returns zero kilometers`() {
        val result = GeoDistance.distanceKm(beijing, beijing)
        assertTrue(result is DistQuery.Ok)
        assertEquals(0.0, (result as DistQuery.Ok).km, 1e-9)
    }

    @Test
    fun `same point returns zero li`() {
        val result = GeoDistance.distance(beijing, beijing, DistanceUnit.LI)
        assertTrue(result is DistQuery.Ok)
        assertEquals(0.0, (result as DistQuery.Ok).km, 1e-9)
    }

    // —— 经纬钳制 ——

    @Test
    fun `latitude above 90 clamps to 90`() {
        val clamped = CoordClamp.clamp(120.0, 20.0)
        assertEquals(90.0, clamped.coord.latDeg, 1e-9)
        assertTrue(clamped.wasClamped)
    }

    @Test
    fun `latitude below minus 90 clamps to minus 90`() {
        val clamped = CoordClamp.clamp(-120.0, 20.0)
        assertEquals(-90.0, clamped.coord.latDeg, 1e-9)
        assertTrue(clamped.wasClamped)
    }

    @Test
    fun `longitude above 180 clamps to 180`() {
        val clamped = CoordClamp.clamp(20.0, 220.0)
        assertEquals(180.0, clamped.coord.lngDeg, 1e-9)
        assertTrue(clamped.wasClamped)
    }

    @Test
    fun `longitude below minus 180 clamps to minus 180`() {
        val clamped = CoordClamp.clamp(20.0, -220.0)
        assertEquals(-180.0, clamped.coord.lngDeg, 1e-9)
        assertTrue(clamped.wasClamped)
    }

    @Test
    fun `non finite coordinate falls back invalid`() {
        val result = GeoDistance.distanceKm(SphereCoord(Double.NaN, 20.0), beijing)
        assertTrue(result is DistQuery.Invalid)
    }

    // —— 球面距离数值 ——

    @Test
    fun `known city pair lands in plausible km band`() {
        val result = GeoDistance.distanceKm(beijing, shanghai)
        assertTrue(result is DistQuery.Ok)
        val km = (result as DistQuery.Ok).km
        assertTrue("km=$km 超出预期量级", km > 1000.0 && km < 1150.0)
    }

    @Test
    fun `distance is symmetric`() {
        val forward = (GeoDistance.distanceKm(beijing, shanghai) as DistQuery.Ok).km
        val reverse = (GeoDistance.distanceKm(shanghai, beijing) as DistQuery.Ok).km
        assertEquals(forward, reverse, 1e-9)
    }

    @Test
    fun `sphere distance matches facade km`() {
        val direct = SphereDistance.haversineKm(beijing, shanghai)
        val viaFacade = (GeoDistance.distanceKm(beijing, shanghai) as DistQuery.Ok).km
        assertEquals(direct, viaFacade, 1e-9)
    }

    // —— 单位换算 ——

    @Test
    fun `one kilometer equals two li`() {
        assertEquals(2.0, GeoDistance.toLi(1.0), 1e-9)
    }

    @Test
    fun `li distance doubles kilometer value`() {
        val km = (GeoDistance.distanceKm(beijing, shanghai) as DistQuery.Ok).km
        val li = (GeoDistance.distance(beijing, shanghai, DistanceUnit.LI) as DistQuery.Ok).km
        assertEquals(GeoDistance.toLi(km), li, 1e-9)
    }

    @Test
    fun `li to kilometer inverse conversion`() {
        assertEquals(2.0, GeoDistance.toKmFromLi(4.0), 1e-9)
    }

    @Test
    fun `in range coordinate stays unclamped`() {
        val clamped = CoordClamp.clamp(30.0, 120.0)
        assertEquals(30.0, clamped.coord.latDeg, 1e-9)
        assertEquals(120.0, clamped.coord.lngDeg, 1e-9)
        assertTrue(!clamped.wasClamped)
    }
}
