package io.legado.app.core.globe

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/**
 * 手绘地图投影校正单测：三地标恰定拟合、四地标最小二乘、逐地标残差、残差超阈弱拟合、
 * 南上北下朝向、镜像朝向、任意点投影、地标不足、重合退化、经纬越界、残差阈负、
 * 坐标系未登记、共线退化、非有限坐标、确定性、回代近零，逐条收口到 sealed 分型。
 */
class PaintedMapProjectionTest {

    // 北上图基准夹具：图上 100px 对应 10°；lng = 100 + 0.1x，lat = 30 - 0.1y。
    private val northUpAnchors = listOf(
        MapAnchor("A", 0.0, 0.0, lat = 30.0, lng = 100.0),
        MapAnchor("B", 100.0, 0.0, lat = 30.0, lng = 110.0),
        MapAnchor("C", 0.0, 100.0, lat = 20.0, lng = 100.0),
    )

    private fun fit(
        anchors: List<MapAnchor>,
        crs: String = MapCrs.GEOGRAPHIC_DEG,
        maxResidualDeg: Double = PaintedMapProjection.DEFAULT_MAX_RESIDUAL_DEG,
    ): PaintedMapFit = PaintedMapProjection.fit(anchors, crs, maxResidualDeg)

    private fun projected(fit: PaintedMapFit): PaintedMapFit.Projected {
        assertTrue("应 Projected，实得 $fit", fit is PaintedMapFit.Projected)
        return fit as PaintedMapFit.Projected
    }

    private fun weak(fit: PaintedMapFit): PaintedMapFit.WeakFit {
        assertTrue("应 WeakFit，实得 $fit", fit is PaintedMapFit.WeakFit)
        return fit as PaintedMapFit.WeakFit
    }

    private fun insufficient(fit: PaintedMapFit): PaintedMapFit.InsufficientData {
        assertTrue("应 InsufficientData，实得 $fit", fit is PaintedMapFit.InsufficientData)
        return fit as PaintedMapFit.InsufficientData
    }

    private fun assertNear(actual: Double, expected: Double, eps: Double = 1e-9) {
        assertTrue("期望 $expected，实得 $actual", abs(actual - expected) < eps)
    }

    @Test
    fun `three anchors fit exact affine transform`() {
        val result = projected(fit(northUpAnchors))

        // 三地标恰定解：lng 行 a=0.1、b=0、c=100；lat 行 d=0、e=-0.1、f=30。
        assertNear(0.1, result.transform.lngA)
        assertNear(0.0, result.transform.lngB)
        assertNear(100.0, result.transform.lngC)
        assertNear(0.0, result.transform.latD)
        assertNear(-0.1, result.transform.latE)
        assertNear(30.0, result.transform.latF)
        assertEquals(MapOrientation.NORTH_UP, result.transform.orientation)
    }

    @Test
    fun `four anchors least squares averages noisy observations`() {
        // 第四点带 0.05° 描点噪声；LSQ 不强行过点，系数仍贴近真实仿射。
        val noisy = northUpAnchors + MapAnchor(
            "D", 100.0, 100.0, lat = 20.05, lng = 109.95,
        )
        val result = projected(fit(noisy, maxResidualDeg = 1.0))

        assertNear(0.1, result.transform.lngA, 1e-3)
        assertNear(-0.1, result.transform.latE, 1e-3)
        assertTrue("四地标残差清单应含 4 条，实得 ${result.residuals.size}", result.residuals.size == 4)
        assertTrue("RMS 应大于零（有噪声），实得 ${result.rmsDeg}", result.rmsDeg > 0.0)
    }

    @Test
    fun `residuals report per anchor label and predicted coords`() {
        val result = projected(fit(northUpAnchors))

        assertEquals(3, result.residuals.size)
        val labels = result.residuals.map { it.label }
        assertEquals(listOf("A", "B", "C"), labels)
        val anchorA = result.residuals.first { it.label == "A" }
        assertNear(30.0, anchorA.givenLat)
        assertNear(100.0, anchorA.givenLng)
        assertNear(30.0, anchorA.predictedLat, 1e-8)
        assertNear(100.0, anchorA.predictedLng, 1e-8)
        assertTrue("残差非负，实得 ${anchorA.residualDeg}", anchorA.residualDeg >= 0.0)
    }

    @Test
    fun `residual above threshold yields weak fit retaining transform`() {
        // 噪声 0.05°，残差阈压到 1e-3°：超阈落 WeakFit；变换与残差仍回传供复核。
        val noisy = northUpAnchors + MapAnchor(
            "D", 100.0, 100.0, lat = 20.05, lng = 109.95,
        )
        val result = weak(fit(noisy, maxResidualDeg = 1e-3))

        assertEquals(WeakFitReason.RESIDUAL_ABOVE_THRESHOLD, result.reason)
        assertTrue("弱拟合仍应回传变换，实得 ${result.transform}", result.transform.lngC.isFinite())
        assertEquals(4, result.residuals.size)
        assertTrue("最大残差应超阈，实得 ${result.residuals.maxOf { it.residualDeg }}",
            result.residuals.maxOf { it.residualDeg } > 1e-3)
    }

    @Test
    fun `south up ancient map orientation corrected and projects`() {
        // 南上北下：图上 y 增大对应向北，lat = 30 + 0.1y。
        val southUp = listOf(
            MapAnchor("A", 0.0, 0.0, lat = 30.0, lng = 100.0),
            MapAnchor("B", 100.0, 0.0, lat = 30.0, lng = 110.0),
            MapAnchor("C", 0.0, 100.0, lat = 40.0, lng = 100.0),
        )
        val result = projected(fit(southUp))

        assertEquals(MapOrientation.SOUTH_UP, result.transform.orientation)
        val mid = result.transform.project(50.0, 50.0)
        assertNear(35.0, mid.lat)
        assertNear(105.0, mid.lng)
    }

    @Test
    fun `mirrored illustration orientation detected`() {
        // 左右镜像：东西向反转，B 落在图上 x=0、A 落在 x=100；lng = 110 - 0.1x。
        val mirrored = listOf(
            MapAnchor("A", 100.0, 0.0, lat = 30.0, lng = 100.0),
            MapAnchor("B", 0.0, 0.0, lat = 30.0, lng = 110.0),
            MapAnchor("C", 0.0, 100.0, lat = 20.0, lng = 100.0),
        )
        val result = projected(fit(mirrored))

        assertEquals(MapOrientation.MIRRORED, result.transform.orientation)
        val pointA = result.transform.project(100.0, 0.0)
        assertNear(30.0, pointA.lat)
        assertNear(100.0, pointA.lng)
    }

    @Test
    fun `arbitrary non anchor point projects to expected geo`() {
        val result = projected(fit(northUpAnchors))

        val point = result.transform.project(50.0, 50.0)
        assertNear(25.0, point.lat)
        assertNear(105.0, point.lng)
    }

    @Test
    fun `two anchors rejected as insufficient anchors`() {
        val onlyTwo = northUpAnchors.take(2)
        val result = fit(onlyTwo)

        assertTrue("应 InsufficientAnchors，实得 $result", result is PaintedMapFit.InsufficientAnchors)
        val insufficient = result as PaintedMapFit.InsufficientAnchors
        assertEquals(3, insufficient.need)
        assertEquals(2, insufficient.got)
    }

    @Test
    fun `coincident anchors rejected as degenerate`() {
        val coincident = listOf(
            MapAnchor("A", 0.0, 0.0, lat = 30.0, lng = 100.0),
            MapAnchor("B", 0.0, 0.0, lat = 30.0, lng = 110.0),
            MapAnchor("C", 100.0, 100.0, lat = 20.0, lng = 100.0),
        )
        val result = insufficient(fit(coincident))
        assertEquals(PaintedInsufficientReason.ANCHORS_COINCIDENT, result.reason)
    }

    @Test
    fun `out of range latitude rejected`() {
        val badLat = northUpAnchors.replace(0, northUpAnchors.first().copy(lat = 95.0))
        val result = insufficient(fit(badLat))
        assertEquals(PaintedInsufficientReason.COORD_OUT_OF_RANGE, result.reason)
    }

    @Test
    fun `negative residual threshold rejected`() {
        val result = insufficient(fit(northUpAnchors, maxResidualDeg = -0.01))
        assertEquals(PaintedInsufficientReason.RESIDUAL_THRESHOLD_NEGATIVE, result.reason)
    }

    @Test
    fun `unregistered coordinate system rejected`() {
        val result = insufficient(fit(northUpAnchors, crs = "epsg:3857"))
        assertEquals(PaintedInsufficientReason.CRS_NOT_REGISTERED, result.reason)
    }

    @Test
    fun `collinear anchors rejected as degenerate geometry`() {
        // 图上三点共线：正规方程秩不足，仿射无唯一解。
        val collinear = listOf(
            MapAnchor("A", 0.0, 0.0, lat = 30.0, lng = 100.0),
            MapAnchor("B", 10.0, 10.0, lat = 29.0, lng = 101.0),
            MapAnchor("C", 20.0, 20.0, lat = 28.0, lng = 102.0),
        )
        val result = insufficient(fit(collinear))
        assertEquals(PaintedInsufficientReason.DEGENERATE_GEOMETRY, result.reason)
    }

    @Test
    fun `non finite coordinate rejected`() {
        val nanLat = northUpAnchors.replace(0, northUpAnchors.first().copy(lat = Double.NaN))
        val result = insufficient(fit(nanLat))
        assertEquals(PaintedInsufficientReason.NONFINITE_COORD, result.reason)
    }

    @Test
    fun `fit is deterministic across repeated calls`() {
        val first = projected(fit(northUpAnchors))
        val second = projected(fit(northUpAnchors))

        assertEquals(first.transform, second.transform)
        assertEquals(first.residuals, second.residuals)
        assertNear(first.rmsDeg, second.rmsDeg)
    }

    @Test
    fun `fitted anchors back substitute to near zero residual`() {
        val result = projected(fit(northUpAnchors))

        result.residuals.forEach { residual ->
            assertTrue(
                "地标 ${residual.label} 回代残差应近零，实得 ${residual.residualDeg}",
                residual.residualDeg < 1e-8,
            )
        }
        assertNear(0.0, result.rmsDeg, 1e-8)
    }

    private fun <T> List<T>.replace(index: Int, element: T): List<T> =
        mapIndexed { i, old -> if (i == index) element else old }
}
