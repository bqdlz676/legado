package io.legado.app.ui.map.sandbox

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.cos
import kotlin.math.sin

/**
 * 捏合缩放锚点换算单测（纯 JVM，不依赖 Android 测试框架）。
 *
 * 锚点补偿这种几何件最容易「方向看着差不多就过」，所以全部用数值断言钉死符号与量级：
 * 中心无补偿、放大/缩小的东西向符号、南北向符号、距离上下限钳制、异常输入零补偿、
 * 40 公里位移上限、极端输入不产生 NaN、applyToPan 纯加法、放大再缩小回原点。
 */
class SandboxZoomAnchorTest {

    private companion object {
        private const val DISTANCE = 200.0
        private const val PX_EAST = 10.0
        private const val PX_NORTH = 10.0
        private const val EPS = 1e-6
    }

    @Test
    fun `中点恰在屏幕中心时补偿为零`() {
        val c = SandboxZoomAnchor.correction(
            0f, 0f, PX_EAST, PX_NORTH, DISTANCE, 2.0,
        )
        assertEquals(0.0, c.eastKm, EPS)
        assertEquals(0.0, c.northKm, EPS)
        assertEquals(2.0, c.effectiveFactor, EPS)
        assertFalse(c.clamped)
    }

    @Test
    fun `放大两倍且中点在右侧时东西向补偿为负且等于g乘1减2`() {
        // gEast = 50 / 10 = 5 km；eastKm = 5 × (1 − 2) = −5 km。
        val c = SandboxZoomAnchor.correction(
            50f, 0f, PX_EAST, PX_NORTH, DISTANCE, 2.0,
        )
        assertEquals(-5.0, c.eastKm, EPS)
        assertTrue(c.eastKm < 0)
        assertEquals(0.0, c.northKm, EPS)
        assertEquals(2.0, c.effectiveFactor, EPS)
        assertFalse(c.clamped)
    }

    @Test
    fun `缩小半倍时东西向补偿为正`() {
        // gEast = 5 km；eastKm = 5 × (1 − 0.5) = 2.5 km。
        val c = SandboxZoomAnchor.correction(
            50f, 0f, PX_EAST, PX_NORTH, DISTANCE, 0.5,
        )
        assertEquals(2.5, c.eastKm, EPS)
        assertTrue(c.eastKm > 0)
    }

    @Test
    fun `南北向与东西向同一符号口径_下方点拉近时向北补偿为正`() {
        // 与投影公式同为屏幕轴平移（panY = −panNorthKm·scale），纵轴不取负。
        // 下方点 dy = +30：gNorth = 30 / 10 = 3 km。
        // 拉近（f=0.5，distance 减半）：点往屏幕下方跑，补偿把画面往上挪 → northKm = 3 × (1 − 0.5) = +1.5 km。
        val zoomIn = SandboxZoomAnchor.correction(
            0f, 30f, PX_EAST, PX_NORTH, DISTANCE, 0.5,
        )
        assertEquals(1.5, zoomIn.northKm, EPS)
        assertTrue(zoomIn.northKm > 0)

        // 拉远（f=2，distance 翻倍）：northKm = 3 × (1 − 2) = −3 km。
        val zoomOut = SandboxZoomAnchor.correction(
            0f, 30f, PX_EAST, PX_NORTH, DISTANCE, 2.0,
        )
        assertEquals(-3.0, zoomOut.northKm, EPS)
        assertTrue(zoomOut.northKm < 0)

        // 上方点 dy = −30：符号与下方点相反。
        val above = SandboxZoomAnchor.correction(
            0f, -30f, PX_EAST, PX_NORTH, DISTANCE, 0.5,
        )
        assertEquals(-1.5, above.northKm, EPS)
    }

    @Test
    fun `按地形投影公式缩放前后锚点屏幕偏移不变`() {
        // 与 SandboxTerrainPass.SandboxRigProjection 同一组公式（纯算术，不依赖 Compose）：
        //   x = cx + (e·cosY − n·sinY)·scale + panX，panX = −panEastKm·scale
        //   y = cy − (e·sinY + n·cosY)·cosT·scale + panY，panY = −panNorthKm·scale
        // 缩放后 scale' = scale / f（f = 新距离 / 旧距离）。缩放前后锚点屏幕偏移都必须仍是 (dx, dy)。
        val yaw = Math.toRadians(30.0)
        val tilt = Math.toRadians(40.0)
        val scale = 10.0
        val f = 0.5
        val dx = 80.0
        val dy = -60.0
        // 反解出恰在屏幕偏移 (dx, dy) 的世界点（pan 初值为 0）。
        val e1 = dx / scale
        val n1 = (-dy / scale) / cos(tilt)
        val east = e1 * cos(yaw) + n1 * sin(yaw)
        val north = -e1 * sin(yaw) + n1 * cos(yaw)
        val corr = SandboxZoomAnchor.correction(dx.toFloat(), dy.toFloat(), scale, scale, 300.0, f)
        assertEquals(f, corr.effectiveFactor, EPS)
        val scale2 = scale / f
        val e1b = east * cos(yaw) - north * sin(yaw)
        val n1b = east * sin(yaw) + north * cos(yaw)
        val x2 = e1b * scale2 - corr.eastKm * scale2
        val y2 = -(n1b * cos(tilt)) * scale2 - corr.northKm * scale2
        assertEquals("缩放后锚点横向偏移应仍为 dx", dx, x2, 1e-6)
        assertEquals("缩放后锚点纵向偏移应仍为 dy", dy, y2, 1e-6)
    }

    @Test
    fun `钳到最小距离时有效倍数等于最小值除以原距离且clamped为真`() {
        // 原距离 120，原始倍数 0.5 → 原始目标 60 < 下限 90，钳到 90。
        val c = SandboxZoomAnchor.correction(
            0f, 0f, PX_EAST, PX_NORTH, 120.0, 0.5,
        )
        assertEquals(SandboxConfig.CAMERA_MIN_DISTANCE / 120.0, c.effectiveFactor, EPS)
        assertTrue(c.clamped)
    }

    @Test
    fun `钳到最大距离时有效倍数等于最大值除以原距离且clamped为真`() {
        // 原距离 400，原始倍数 1.5 → 原始目标 600 > 上限 560，钳到 560。
        val c = SandboxZoomAnchor.correction(
            0f, 0f, PX_EAST, PX_NORTH, 400.0, 1.5,
        )
        assertEquals(SandboxConfig.CAMERA_MAX_DISTANCE / 400.0, c.effectiveFactor, EPS)
        assertTrue(c.clamped)
    }

    @Test
    fun `东西向换算率为零返回零补偿且clamped为真`() {
        val c = SandboxZoomAnchor.correction(
            10f, 0f, 0.0, PX_NORTH, DISTANCE, 2.0,
        )
        assertEquals(0.0, c.eastKm, EPS)
        assertEquals(0.0, c.northKm, EPS)
        assertEquals(1.0, c.effectiveFactor, EPS)
        assertTrue(c.clamped)
    }

    @Test
    fun `东西向换算率为负返回零补偿且clamped为真`() {
        val c = SandboxZoomAnchor.correction(
            10f, 0f, -5.0, PX_NORTH, DISTANCE, 2.0,
        )
        assertEquals(0.0, c.eastKm, EPS)
        assertEquals(0.0, c.northKm, EPS)
        assertEquals(1.0, c.effectiveFactor, EPS)
        assertTrue(c.clamped)
    }

    @Test
    fun `南北向换算率为NaN返回零补偿且clamped为真`() {
        val c = SandboxZoomAnchor.correction(
            0f, 10f, PX_EAST, Double.NaN, DISTANCE, 2.0,
        )
        assertEquals(0.0, c.eastKm, EPS)
        assertEquals(0.0, c.northKm, EPS)
        assertEquals(1.0, c.effectiveFactor, EPS)
        assertTrue(c.clamped)
    }

    @Test
    fun `当前距离为零返回零补偿且clamped为真`() {
        val c = SandboxZoomAnchor.correction(
            10f, 0f, PX_EAST, PX_NORTH, 0.0, 2.0,
        )
        assertEquals(0.0, c.eastKm, EPS)
        assertEquals(0.0, c.northKm, EPS)
        assertEquals(1.0, c.effectiveFactor, EPS)
        assertTrue(c.clamped)
    }

    @Test
    fun `原始倍数为零返回零补偿且clamped为真`() {
        val c = SandboxZoomAnchor.correction(
            10f, 0f, PX_EAST, PX_NORTH, DISTANCE, 0.0,
        )
        assertEquals(0.0, c.eastKm, EPS)
        assertEquals(0.0, c.northKm, EPS)
        assertEquals(1.0, c.effectiveFactor, EPS)
        assertTrue(c.clamped)
    }

    @Test
    fun `原始倍数为负返回零补偿且clamped为真`() {
        val c = SandboxZoomAnchor.correction(
            10f, 0f, PX_EAST, PX_NORTH, DISTANCE, -1.0,
        )
        assertEquals(0.0, c.eastKm, EPS)
        assertEquals(0.0, c.northKm, EPS)
        assertEquals(1.0, c.effectiveFactor, EPS)
        assertTrue(c.clamped)
    }

    @Test
    fun `单次补偿超过四十公里被夹紧且clamped为真`() {
        // gEast = 1000 / 10 = 100 km；放大 2 倍原始补偿 −100 km，夹紧到 −40 km。
        val c = SandboxZoomAnchor.correction(
            1000f, 0f, PX_EAST, PX_NORTH, DISTANCE, 2.0,
        )
        assertEquals(-40.0, c.eastKm, EPS)
        assertTrue(c.clamped)
    }

    @Test
    fun `极端组合下结果永不NaN`() {
        // 极大屏幕偏移、NaN 纵向偏移、极小换算率、超大倍数：任何一步溢出都必须兜底成有限值。
        val c = SandboxZoomAnchor.correction(
            Float.MAX_VALUE, Float.NaN, Double.MIN_VALUE, PX_NORTH, DISTANCE, 1e300,
        )
        assertFalse(c.eastKm.isNaN())
        assertFalse(c.northKm.isNaN())
        assertFalse(c.eastKm.isInfinite())
        assertFalse(c.northKm.isInfinite())
        assertTrue(c.effectiveFactor.isFinite())
    }

    @Test
    fun `applyToPan只做加法`() {
        val corr = ZoomAnchorCorrection(3.0, -4.0, 1.0, false)
        val pan = SandboxZoomAnchor.applyToPan(10.0, 20.0, corr)
        assertEquals(13.0, pan.first, EPS)
        assertEquals(16.0, pan.second, EPS)
    }

    @Test
    fun `放大再缩小回原倍后pan近似回到原点`() {
        // 第一次：放大 2 倍，锚点 g = 5 km，焦点补偿 −5 km。
        val c1 = SandboxZoomAnchor.correction(
            50f, 0f, PX_EAST, PX_NORTH, DISTANCE, 2.0,
        )
        var pan = SandboxZoomAnchor.applyToPan(0.0, 0.0, c1)

        // 放大后锚点相对新焦点的地面偏移变为 2g = 10 km，换回屏幕偏移 dx = 100 px。
        val c2 = SandboxZoomAnchor.correction(
            100f, 0f, PX_EAST, PX_NORTH, DISTANCE, 0.5,
        )
        pan = SandboxZoomAnchor.applyToPan(pan.first, pan.second, c2)

        assertEquals(0.0, pan.first, EPS)
        assertEquals(0.0, pan.second, EPS)
    }
}
