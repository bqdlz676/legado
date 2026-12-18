package io.legado.app.ui.map.sandbox

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.cos
import kotlin.math.sin

/**
 * 相机投影单测（纯 JVM，负责统一口径 [SandboxRigProjection] 的回归锁）。
 *
 * 锁三件事：
 * 1. 隆起向上浮、高处更近（此前两份私有公式把 lift 符号写反，山往下沉、都城光柱向下长）；
 * 2. yaw / tilt / distance / pan 四轴都进投影，河与地形同一条数；
 * 3. 方位箭头随相机 yaw 旋、随 tilt 压南北分量且始终归一。
 */
class SandboxRigProjectionTest {

    private val focus = LatLng(35.0, 110.0)

    private fun rig(
        yaw: Double = 0.0,
        tilt: Double = 0.0,
        distance: Double = CameraRig.DEFAULT_DISTANCE,
        panEast: Double = 0.0,
        panNorth: Double = 0.0,
    ) = CameraRig(focus, yawDeg = yaw, tiltDeg = tilt, distance = distance, panEastKm = panEast, panNorthKm = panNorth)

    private fun near(expected: Double, actual: Double, eps: Double = 1e-3) =
        assertEquals(expected, actual, eps)

    @Test
    fun `零姿态时东为右、北为上、原点居中`() {
        val proj = SandboxRigProjection(400f, 400f, rig())
        val center = proj.project(0.0, 0.0, 0.0)
        near(200.0, center.x.toDouble(), 1e-5)
        near(200.0, center.y.toDouble(), 1e-5)

        val scale = 400.0 * SandboxRigProjection.RIG_HEIGHT_RATIO
        val east = proj.project(10.0, 0.0, 0.0)
        near(200.0 + 10.0 * scale, east.x.toDouble())
        near(200.0, east.y.toDouble())
        val north = proj.project(0.0, 10.0, 0.0)
        near(200.0, north.x.toDouble())
        near(200.0 - 10.0 * scale, north.y.toDouble())
    }

    @Test
    fun `隆起越高屏幕落点越靠上且视图深度更近`() {
        val tilt = 35.0
        val proj = SandboxRigProjection(400f, 400f, rig(tilt = tilt))
        val base = proj.project(0.0, 0.0, 0.0)
        val peak = proj.project(0.0, 0.0, 10.0)
        val scale = 400.0 * SandboxRigProjection.RIG_HEIGHT_RATIO
        val lift = 10.0 * SandboxConfig.TERRAIN_LIFT_EXAGGERATION

        assertTrue("高处向上浮（y 减小）", peak.y < base.y)
        near((base.y - peak.y).toDouble(), lift * sin(Math.toRadians(tilt)) * scale)
        assertTrue("高处离俯视相机更近（depth 更小）", peak.depth < base.depth)
        // depth 是视图空间距离（km，未乘屏幕比例尺），只用于画家算法排序。
        near(base.depth - peak.depth, lift * cos(Math.toRadians(tilt)))
    }

    @Test
    fun `俯仰把南北向压 cos 而东西向不变`() {
        val tilt = 60.0
        val proj = SandboxRigProjection(400f, 400f, rig(tilt = tilt))
        val scale = 400.0 * SandboxRigProjection.RIG_HEIGHT_RATIO

        val north = proj.project(0.0, 10.0, 0.0)
        near(200.0 - 10.0 * cos(Math.toRadians(tilt)) * scale, north.y.toDouble())
        val east = proj.project(10.0, 0.0, 0.0)
        near(200.0 + 10.0 * scale, east.x.toDouble())
        near(200.0, east.y.toDouble())
    }

    @Test
    fun `偏航九十度把正东转到屏幕上方`() {
        val proj = SandboxRigProjection(400f, 400f, rig(yaw = 90.0))
        val scale = 400.0 * SandboxRigProjection.RIG_HEIGHT_RATIO

        val east = proj.project(10.0, 0.0, 0.0)
        near(200.0, east.x.toDouble(), 1e-3)
        near(200.0 - 10.0 * scale, east.y.toDouble(), 1e-3)
    }

    @Test
    fun `双指平移把整幅画面按比例尺扣走`() {
        val proj = SandboxRigProjection(400f, 400f, rig(panEast = 5.0, panNorth = 3.0))
        val scale = 400.0 * SandboxRigProjection.RIG_HEIGHT_RATIO
        val p = proj.project(0.0, 0.0, 0.0)
        near(200.0 - 5.0 * scale, p.x.toDouble())
        near(200.0 - 3.0 * scale, p.y.toDouble())
    }

    /**
     * 距离 → 比例尺：量程内无死区（规格四.C）。
     *
     * 旧实现把夹取界写死 0.6..1.8：距离 90..166.7 段被上界 1.8 夹死、500..560 段被下界 0.6 夹死，
     * 这两段捏合画面不跟手。新界由 CameraRig 距离量程推导 [DEFAULT/MAX, DEFAULT/MIN]：
     * 量程内每一段距离都真改比例尺；量程外仍夹在推导界；坏距离回落 1:1。
     */
    @Test
    fun `量程内距离单调改比例尺量程外夹推导界坏距离回落一比一`() {
        val vp = 400f
        val base = 400.0 * SandboxRigProjection.RIG_HEIGHT_RATIO
        val minRatio = CameraRig.DEFAULT_DISTANCE / SandboxConfig.CAMERA_MAX_DISTANCE // 300/560 ≈ 0.5357（最远）
        val maxRatio = CameraRig.DEFAULT_DISTANCE / SandboxConfig.CAMERA_MIN_DISTANCE // 300/90 ≈ 3.3333（最近）

        // (a) 量程内：最近 90 → 180 → 默认 300 → 400 → 最远 560，比例尺严格递减、互不相等。
        val sNear = SandboxRigProjection.scaleOf(vp, SandboxConfig.CAMERA_MIN_DISTANCE)
        val sNearMid = SandboxRigProjection.scaleOf(vp, 180.0)
        val sMid = SandboxRigProjection.scaleOf(vp, CameraRig.DEFAULT_DISTANCE)
        val sFarMid = SandboxRigProjection.scaleOf(vp, 400.0)
        val sFar = SandboxRigProjection.scaleOf(vp, SandboxConfig.CAMERA_MAX_DISTANCE)

        assertTrue("最近距离比例尺大于近中段", sNear > sNearMid)
        assertTrue("中段随距离拉远而变小", sNearMid > sMid && sMid > sFarMid)
        assertTrue("远中段大于最远距离", sFarMid > sFar)
        assertTrue("五点互不相等", sNear != sNearMid && sNearMid != sMid && sMid != sFarMid && sFarMid != sFar)
        near(base * maxRatio, sNear)
        near(base * 1.0, sMid)
        near(base * minRatio, sFar)

        // (b) 量程外：夹在推导界且保持有限。
        val sTooNear = SandboxRigProjection.scaleOf(vp, 30.0)
        assertTrue("过近距离夹上界且有限", sTooNear.isFinite())
        near(base * maxRatio, sTooNear)
        val sTooFar = SandboxRigProjection.scaleOf(vp, 900.0)
        assertTrue("过远距离夹下界且有限", sTooFar.isFinite())
        near(base * minRatio, sTooFar)

        // (c) 坏距离回落 1:1，不产 NaN / 除零。
        listOf(0.0, Double.NaN, -300.0, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY).forEach { bad ->
            val s = SandboxRigProjection.scaleOf(vp, bad)
            assertTrue("坏距离 $bad 回落有限", s.isFinite())
            near(base, s)
        }
    }

    @Test
    fun `坏距离零与非数回落一比一不产非数`() {
        listOf(0.0, Double.NaN, -300.0).forEach { bad ->
            val proj = SandboxRigProjection(400f, 400f, rig(distance = bad))
            val p = proj.project(1.0, 2.0, 3.0)
            assertTrue("x finite for $bad", p.x.isFinite())
            assertTrue("y finite for $bad", p.y.isFinite())
            assertTrue("depth finite for $bad", p.depth.isFinite())
            val scale = 400.0 * SandboxRigProjection.RIG_HEIGHT_RATIO
            near(200.0 + scale, p.x.toDouble(), 1e-3)
        }
    }

    @Test
    fun `方位箭头零姿态正北指上正东指右`() {
        val proj = SandboxRigProjection(400f, 400f, rig())
        val (nx, ny) = proj.screenDirectionOf(0.0)
        near(0.0, nx.toDouble(), 1e-5)
        near(-1.0, ny.toDouble(), 1e-5)
        val (ex, ey) = proj.screenDirectionOf(90.0)
        near(1.0, ex.toDouble(), 1e-5)
        near(0.0, ey.toDouble(), 1e-5)
    }

    @Test
    fun `方位箭头随偏航旋转`() {
        val proj = SandboxRigProjection(400f, 400f, rig(yaw = 90.0))
        // 地图偏航 90° 后正北指向屏幕左侧、正东指向屏幕上方。
        val (nx, ny) = proj.screenDirectionOf(0.0)
        near(-1.0, nx.toDouble(), 1e-5)
        near(0.0, ny.toDouble(), 1e-5)
        val (ex, ey) = proj.screenDirectionOf(90.0)
        near(0.0, ex.toDouble(), 1e-5)
        near(-1.0, ey.toDouble(), 1e-5)
    }

    @Test
    fun `方位箭头俯仰压南北分量且始终是单位向量`() {
        val tilt = 60.0
        val proj = SandboxRigProjection(400f, 400f, rig(tilt = tilt))
        val (dx, dy) = proj.screenDirectionOf(45.0)
        near(1.0, Math.hypot(dx.toDouble(), dy.toDouble()), 1e-5)
        assertTrue("东北向在俯仰后仍偏上", dy < 0f)
        // 南北分量被 cos(tilt) 压扁：|dy/dx| = cos(tilt)。
        near(cos(Math.toRadians(tilt)), Math.abs(dy / dx).toDouble(), 1e-4)
    }

    @Test
    fun `平移锁旋转但投影照常跟平移走`() {
        val r = rig(tilt = 35.0)
        r.panBy(2.0, 1.0)
        assertTrue(r.rotationLocked)
        r.rotateBy(30.0, 10.0)
        near(0.0, r.yawDeg, 1e-9)
        r.endPan()
        assertFalse(r.rotationLocked)
        r.rotateBy(30.0, 10.0)
        near(30.0, r.yawDeg, 1e-9)
    }
}