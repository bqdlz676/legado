package io.legado.app.ui.map.sandbox

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/**
 * 河流 / 箭头逐点贴地几何单测（U10 D10）：样条采样、高程兜底、退化段、落箭头间距、
 * 方位角、投影收框与高度抬升。纯 JVM，不引 Android / Compose。
 */
class RiverGroundingTest {

    /** 随纬度线性给高的样例地形：lat=35 → 5.0 世界单位。 */
    private class SlopeElevation : TerrainElevation {
        override fun heightAt(lat: Double, lng: Double): Double = (lat - 30.0) * 1.0
    }

    /** 交替吐出 NaN / 负值的坏地形，验证兜底第二道防线。 */
    private class BrokenElevation(private val values: List<Double>) : TerrainElevation {
        private var n = 0
        override fun heightAt(lat: Double, lng: Double): Double = values[n++ % values.size]
    }

    private fun river(pts: List<LatLng>, valleyWidth: Double = 1.0) = RiverLine(
        id = "test_river",
        name = "样板河",
        eraLabel = "all",
        fromYear = null,
        toYear = null,
        version = null,
        pts = pts,
        valleyWidth = valleyWidth,
    )

    private fun assertNear(actual: Double, expected: Double, eps: Double = 1e-9) {
        assertTrue("期望 $expected，实得 $actual", abs(actual - expected) < eps)
    }

    @Test
    fun `样条逐点贴地采样，高度来自注入高程`() {
        val r = river(
            listOf(LatLng(35.0, 105.0), LatLng(35.2, 107.0), LatLng(35.0, 109.0)),
        )
        val ground = RiverGrounding.samplePath(r, SlopeElevation())

        assertTrue("采样点不少于控制点", ground.size >= r.pts.size)
        ground.forEach { g ->
            assertTrue("高度须有限且非负", g.height.isFinite() && g.height >= 0.0)
            assertNear(g.height, g.lat - 30.0, 1e-9)
        }
    }

    @Test
    fun `Flat 兜底时贴地高度恒零`() {
        val r = river(listOf(LatLng(35.0, 105.0), LatLng(35.0, 107.0)))
        val ground = RiverGrounding.samplePath(r, TerrainElevation.Flat)
        assertTrue(ground.isNotEmpty())
        assertTrue(ground.all { it.height == 0.0 })
    }

    @Test
    fun `点不足两个的无效河流返回空序列与空锚点`() {
        val r = river(listOf(LatLng(35.0, 105.0)))
        val ground = RiverGrounding.samplePath(r, SlopeElevation())
        val anchors = RiverGrounding.flowAnchors(ground)
        assertTrue(ground.isEmpty())
        assertTrue(anchors.isEmpty())
    }

    @Test
    fun `短于最短弧长的河道不落流向箭头`() {
        // 0.1° 经度在 lat35 约 9.3km，短于 MIN_ARC_KM=20km。
        val r = river(listOf(LatLng(35.0, 105.0), LatLng(35.0, 105.1)))
        val ground = RiverGrounding.samplePath(r, SlopeElevation())
        val anchors = RiverGrounding.flowAnchors(ground)
        assertTrue(anchors.isEmpty())
    }

    @Test
    fun `长链按间距落箭头，方位朝东且长度封顶`() {
        // 纬向 10° 经度在 lat35 约 900km，远超间距 250km。
        val r = river(listOf(LatLng(35.0, 105.0), LatLng(35.0, 115.0)))
        val ground = RiverGrounding.samplePath(r, SlopeElevation())
        val anchors = RiverGrounding.flowAnchors(ground)

        assertTrue("长链至少落一支箭头", anchors.isNotEmpty())
        anchors.forEach { a ->
            assertNear(a.bearingDeg, 90.0, 1e-6)
            assertTrue(a.lengthKm > 0.0)
            assertTrue(a.lengthKm <= RiverGrounding.MAX_ARROW_LENGTH_KM)
            assertTrue(a.sample.height.isFinite() && a.sample.height >= 0.0)
        }
        assertEquals("下标沿流向连续", anchors.indices.toList(), anchors.map { it.index })
    }

    @Test
    fun `高程非有限与负值兜底零不抛异常`() {
        val badElevation = BrokenElevation(listOf(Double.NaN, -5.0))
        val r = river(listOf(LatLng(35.0, 105.0), LatLng(35.0, 107.0)))
        val ground = RiverGrounding.samplePath(r, badElevation)
        assertTrue(ground.isNotEmpty())
        assertTrue(ground.all { it.height == 0.0 })
    }

    @Test
    fun `投影把锚点收进视口，高度越高落点越靠上`() {
        val focus = LatLng(35.0, 110.0)
        val anchors = listOf(LatLng(35.0, 105.0), LatLng(35.0, 115.0))
        val proj = SandboxProjection.from(anchors, viewportW = 400f, viewportH = 400f, focus = focus)

        val low = proj.project(35.0, 110.0, height = 0.0)
        val high = proj.project(35.0, 110.0, height = 10.0)

        assertTrue(low.x in 18f..382f)
        assertTrue(low.y in 18f..382f)
        assertTrue("高处向上浮（y 减小）", high.y < low.y)
        assertNear(10.0, high.height, 1e-9)
    }

    @Test
    fun `空锚点投影回落画布中心不抛异常`() {
        val proj = SandboxProjection.from(
            emptyList(),
            viewportW = 400f,
            viewportH = 400f,
            focus = LatLng(35.0, 110.0),
        )
        val p = proj.project(35.0, 110.0, 0.0)
        assertNear(200f.toDouble(), p.x.toDouble(), 1e-6)
        assertNear(200f.toDouble(), p.y.toDouble(), 1e-6)
    }

    @Test
    fun `箭头净空对齐 30 米 × 零点零零九 夸张系数口径`() {
        assertNear(
            30.0 * DemTerrainElevation.VERTICAL_EXAGGERATION,
            RiverGrounding.ARROW_LIFT_UNITS,
            1e-12,
        )
    }
}
