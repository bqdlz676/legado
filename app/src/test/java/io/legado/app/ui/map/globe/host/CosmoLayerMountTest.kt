package io.legado.app.ui.map.globe.host

import io.legado.app.ui.map.globe.astro.cosmo.CosmoState
import io.legado.app.ui.map.globe.astro.layer.CosmoLayer
import io.legado.app.ui.map.globe.astro.layer.GeoLine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 道相挂载点的纯几何断言：不搭 DrawScope，只验「该画几个、画在哪」。
 * 为什么单测这层：CosmoLayerMount 一旦漏挂，整个道相在地球上就是空的，
 * 而 GUI 层无法在 JVM 单测里跑，只能把可测部分压到这里。
 * 适用条件：不依赖系统时钟——所有派生都喂固定毫秒。
 */
class CosmoLayerMountTest {

    /** 2026-06-21 12:00 UTC 附近：夏至前后，直射点北纬，便于断言符号。 */
    private val summerSolstice = 1_782_000_000_000L

    /** 2026-12-21 12:00 UTC 附近：冬至前后，直射点南纬。 */
    private val winterSolstice = 1_797_800_000_000L

    @Test
    fun `cosmo 为 null 时图元数为零`() {
        assertEquals(0, CosmoLayerMount.primitiveCount(null))
    }

    @Test
    fun `非 null 时图元数为九`() {
        val state = CosmoState.derive(summerSolstice)
        assertEquals(9, CosmoLayerMount.primitiveCount(state))
    }

    @Test
    fun `同一状态重复派生图元数一致`() {
        val a = CosmoState.derive(summerSolstice)
        val b = CosmoState.derive(summerSolstice)
        assertEquals(CosmoLayerMount.primitiveCount(a), CosmoLayerMount.primitiveCount(b))
    }

    @Test
    fun `退出道相后再进入仍为九`() {
        val state = CosmoState.derive(summerSolstice)
        assertEquals(9, CosmoLayerMount.primitiveCount(state))
        assertEquals(0, CosmoLayerMount.primitiveCount(null))
        assertEquals(9, CosmoLayerMount.primitiveCount(state))
    }

    @Test
    fun `采样步数小于二返回空表`() {
        val line = GeoLine(23.44, -180.0, 23.44, 180.0)
        assertTrue(CosmoLayerMount.sampleLine(line, 1).isEmpty())
        assertTrue(CosmoLayerMount.sampleLine(line, 0).isEmpty())
    }

    @Test
    fun `默认采样为三十三点`() {
        val line = GeoLine(-23.44, -180.0, -23.44, 180.0)
        assertEquals(33, CosmoLayerMount.sampleLine(line).size)
    }

    @Test
    fun `采样首尾与线段端点一致`() {
        val line = GeoLine(-23.44, -180.0, -23.44, 180.0)
        val pts = CosmoLayerMount.sampleLine(line)
        assertEquals(-23.44, pts.first().first, 0.0)
        assertEquals(-180.0, pts.first().second, 0.0)
        assertEquals(-23.44, pts.last().first, 0.0)
        assertEquals(180.0, pts.last().second, 0.0)
    }

    @Test
    fun `采样中点为经纬线性插值`() {
        val line = GeoLine(0.0, -90.0, 20.0, 90.0)
        val pts = CosmoLayerMount.sampleLine(line, 3)
        assertEquals(10.0, pts[1].first, 1e-9)
        assertEquals(0.0, pts[1].second, 1e-9)
    }

    @Test
    fun `回归线纬度为正负二十三点四四`() {
        val layer = CosmoLayer()
        layer.bind(CosmoState.derive(summerSolstice))
        val tropics = layer.tropicLines()
        assertEquals(2, tropics.size)
        val lats = tropics.map { it.latA }.toSet()
        assertTrue(lats.contains(23.44) || lats.contains(-23.44))
        assertTrue(lats.any { it > 0 })
        assertTrue(lats.any { it < 0 })
    }

    @Test
    fun `回归线横跨三百六十度经度`() {
        val layer = CosmoLayer()
        layer.bind(CosmoState.derive(summerSolstice))
        layer.tropicLines().forEach { line ->
            assertEquals(360.0, kotlin.math.abs(line.lngB - line.lngA), 1e-6)
        }
    }

    @Test
    fun `五方锚点数量为五且方向互不重合`() {
        val layer = CosmoLayer()
        layer.bind(CosmoState.derive(summerSolstice))
        val dots = layer.anchorDots()
        assertEquals(5, dots.size)
        assertEquals(5, dots.map { "${it.direction.x},${it.direction.y},${it.direction.z}" }.toSet().size)
    }

    @Test
    fun `当令锚点恰好一个`() {
        val layer = CosmoLayer()
        layer.bind(CosmoState.derive(summerSolstice))
        assertEquals(1, layer.anchorDots().count { it.active })
    }

    @Test
    fun `直射点纬度与赤纬一致`() {
        val state = CosmoState.derive(summerSolstice)
        val layer = CosmoLayer()
        layer.bind(state)
        val dot = layer.subsolarDot()
        assertNotNull(dot)
        val lat = io.legado.app.ui.map.globe.astro.layer.CosmoGeometry.latLngOf(dot!!.direction).first
        assertEquals(state.declinationDeg, lat, 1e-6)
    }

    @Test
    fun `冬至直射点在南半球`() {
        val state = CosmoState.derive(winterSolstice)
        val layer = CosmoLayer()
        layer.bind(state)
        val dot = layer.subsolarDot()!!
        val lat = io.legado.app.ui.map.globe.astro.layer.CosmoGeometry.latLngOf(dot.direction).first
        assertTrue(lat < 0.0)
        assertEquals(state.declinationDeg, lat, 1e-6)
    }

    @Test
    fun `物候线两端同纬且在回归带内`() {
        val layer = CosmoLayer()
        layer.bind(CosmoState.derive(summerSolstice))
        val line = layer.houFrontierLine()
        assertNotNull(line)
        assertEquals(line!!.latA, line.latB, 1e-9)
        assertTrue(line.latA <= 23.5 && line.latA >= -23.5)
    }

    @Test
    fun `解除绑定后不再持有图元`() {
        val layer = CosmoLayer()
        layer.bind(CosmoState.derive(summerSolstice))
        assertEquals(9, CosmoLayerMount.primitiveCount(CosmoState.derive(summerSolstice)))
        layer.bind(null)
        assertNull(layer.subsolarDot())
        assertEquals(0, layer.anchorDots().size)
        assertEquals(0, layer.tropicLines().size)
    }

    /**
     * 降级 L1–L4 必须在图元数上真的少画：只改档位数字不改绘制等于没降。
     * 档位从 L0 起逐档喂，断言严格递减到 L2 后持平（L3 只影响卦条、L4 只影响光晕层）。
     */
    @Test
    fun `降级阶梯逐档减少图元数`() {
        val state = CosmoState.derive(summerSolstice)
        assertEquals(9, CosmoLayerMount.primitiveCount(state, CosmoDegrade.Level.L0))
        assertEquals(4, CosmoLayerMount.primitiveCount(state, CosmoDegrade.Level.L1))
        assertEquals(3, CosmoLayerMount.primitiveCount(state, CosmoDegrade.Level.L2))
        assertEquals(3, CosmoLayerMount.primitiveCount(state, CosmoDegrade.Level.L3))
        assertEquals(3, CosmoLayerMount.primitiveCount(state, CosmoDegrade.Level.L4))
    }

    /** L1 只隐五方锚点：物候线与直射点仍在，锚点恰好少五个。 */
    @Test
    fun `L1 仅隐五方锚点`() {
        val state = CosmoState.derive(summerSolstice)
        val l0 = CosmoLayerMount.primitiveCount(state, CosmoDegrade.Level.L0)
        val l1 = CosmoLayerMount.primitiveCount(state, CosmoDegrade.Level.L1)
        assertEquals(5, l0 - l1)
    }

    /** L2 再隐物候锋线：与 L1 差恰为一条线。 */
    @Test
    fun `L2 在 L1 之上再少一条物候线`() {
        val state = CosmoState.derive(summerSolstice)
        val l1 = CosmoLayerMount.primitiveCount(state, CosmoDegrade.Level.L1)
        val l2 = CosmoLayerMount.primitiveCount(state, CosmoDegrade.Level.L2)
        assertEquals(1, l1 - l2)
    }

    /** L4 光晕单层：层数由二降一，直射点本体不消失。 */
    @Test
    fun `L4 直射点光晕降为单层`() {
        assertEquals(2, CosmoLayerMount.glowLayers(CosmoDegrade.Level.L0))
        assertEquals(2, CosmoLayerMount.glowLayers(CosmoDegrade.Level.L3))
        assertEquals(1, CosmoLayerMount.glowLayers(CosmoDegrade.Level.L4))
        assertTrue(CosmoLayerMount.primitiveCount(CosmoState.derive(summerSolstice), CosmoDegrade.Level.L4) >= 1)
    }

    /** 降级档位不改变零残留语义：cosmo 为 null 时任何档位都画零个。 */
    @Test
    fun `降级档位下 null 状态仍为零图元`() {
        CosmoDegrade.Level.entries.forEach { level ->
            assertEquals(0, CosmoLayerMount.primitiveCount(null, level))
        }
    }
}
