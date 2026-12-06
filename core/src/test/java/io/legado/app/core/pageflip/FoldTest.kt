package io.legado.app.core.pageflip

import io.legado.app.core.pageflip.fold.FoldCorner
import io.legado.app.core.pageflip.fold.FoldEdgeTopology
import io.legado.app.core.pageflip.fold.FoldPolygon
import io.legado.app.core.pageflip.fold.FoldRadius
import io.legado.app.core.pageflip.fold.FoldVertex
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 卷角形变单测（纯 JVM，只用 org.junit + Assert.*，浮点带容差）。
 *
 * 覆盖口径：退化半径钳最小；过大半径按页钳制；非法页面兜底；顶点数与切点距离；
 * 顶点有限；四角锚点不同；生成轮廓不交叉；交叉链判交叉；退化输入判无效；
 * 走向回折判无效；同输入确定性；弧段数下限收敛。
 */
class FoldTest {

    @Test
    fun `degenerate radius clamps to minimum`() {
        val nan = FoldRadius.resolve(Double.NaN, 100.0, 200.0)
        assertEquals(FoldRadius.MIN_RADIUS, nan.radius, 1e-12)
        assertTrue(nan.clampedMin)
        assertFalse(nan.clampedPage)
        val neg = FoldRadius.resolve(-4.0, 100.0, 200.0)
        assertEquals(FoldRadius.MIN_RADIUS, neg.radius, 1e-12)
        assertTrue(neg.clampedMin)
    }

    @Test
    fun `oversize radius clamps to half short side`() {
        val rr = FoldRadius.resolve(90.0, 100.0, 60.0)
        assertEquals(30.0, rr.radius, 1e-12)
        assertTrue(rr.clampedPage)
        assertFalse(rr.clampedMin)
    }

    @Test
    fun `illegal page dimensions flag page fallback`() {
        val rr = FoldRadius.resolve(12.0, -100.0, 200.0)
        assertTrue(rr.illegalPage)
        assertTrue(rr.radius >= FoldRadius.MIN_RADIUS)
        val zero = FoldRadius.resolve(12.0, 0.0, 200.0)
        assertTrue(zero.illegalPage)
    }

    @Test
    fun `outline vertex count follows arc segments`() {
        val outline = FoldPolygon.outline(100.0, 200.0, FoldCorner.TOP_RIGHT, 20.0)
        // 角点 + 切点一 + (段数-1) 弧点 + 切点二 = 段数 + 2
        assertEquals(FoldPolygon.DEFAULT_ARC + 2, outline.size)
    }

    @Test
    fun `tangent distance from anchor equals radius`() {
        val r = 20.0
        val outline = FoldPolygon.outline(100.0, 200.0, FoldCorner.TOP_LEFT, r)
        val anchor = outline.first()
        val tangentA = outline[1]
        assertEquals(r, tangentA.x - anchor.x, 1e-9)
        assertEquals(0.0, tangentA.y - anchor.y, 1e-9)
    }

    @Test
    fun `all outline vertices are finite`() {
        val outline = FoldPolygon.outline(100.0, 200.0, FoldCorner.BOTTOM_RIGHT, 20.0)
        assertTrue(outline.all { it.isFinite() })
    }

    @Test
    fun `four corners carry distinct anchors`() {
        val w = 100.0
        val h = 200.0
        val anchors = FoldCorner.values().map {
            FoldPolygon.outline(w, h, it, 10.0).first()
        }
        assertEquals(FoldVertex(0.0, 0.0), anchors[0])
        assertEquals(FoldVertex(w, 0.0), anchors[1])
        assertEquals(FoldVertex(0.0, h), anchors[2])
        assertEquals(FoldVertex(w, h), anchors[3])
    }

    @Test
    fun `generated outline is non crossing`() {
        FoldCorner.values().forEach { corner ->
            val outline = FoldPolygon.outline(100.0, 200.0, corner, 20.0)
            assertEquals(FoldEdgeTopology.EdgeVerdict.NON_CROSSING, FoldEdgeTopology.checkOutline(outline))
        }
    }

    @Test
    fun `crossing chains are detected`() {
        val top = listOf(FoldVertex(0.0, 5.0), FoldVertex(10.0, 5.0))
        val bottom = listOf(FoldVertex(0.0, 1.0), FoldVertex(10.0, 1.0))
        assertEquals(FoldEdgeTopology.EdgeVerdict.CROSSING, FoldEdgeTopology.checkChains(top, bottom))
    }

    @Test
    fun `valid parallel chains stay non crossing`() {
        val top = listOf(FoldVertex(0.0, 0.0), FoldVertex(10.0, 0.0))
        val bottom = listOf(FoldVertex(0.0, 8.0), FoldVertex(10.0, 8.0))
        assertEquals(FoldEdgeTopology.EdgeVerdict.NON_CROSSING, FoldEdgeTopology.checkChains(top, bottom))
    }

    @Test
    fun `degenerate chain is invalid`() {
        val single = listOf(FoldVertex(0.0, 0.0))
        val bottom = listOf(FoldVertex(0.0, 8.0), FoldVertex(10.0, 8.0))
        assertEquals(FoldEdgeTopology.EdgeVerdict.INVALID, FoldEdgeTopology.checkChains(single, bottom))
    }

    @Test
    fun `x reversal chain is invalid`() {
        val top = listOf(FoldVertex(0.0, 0.0), FoldVertex(10.0, 0.0), FoldVertex(4.0, 0.0))
        val bottom = listOf(FoldVertex(0.0, 8.0), FoldVertex(10.0, 8.0), FoldVertex(4.0, 8.0))
        assertEquals(FoldEdgeTopology.EdgeVerdict.INVALID, FoldEdgeTopology.checkChains(top, bottom))
    }

    @Test
    fun `outline is deterministic for same input`() {
        val a = FoldPolygon.outline(100.0, 200.0, FoldCorner.BOTTOM_LEFT, 20.0)
        val b = FoldPolygon.outline(100.0, 200.0, FoldCorner.BOTTOM_LEFT, 20.0)
        assertEquals(a, b)
    }

    @Test
    fun `arc segment count below one converges to one`() {
        val outline = FoldPolygon.outline(100.0, 200.0, FoldCorner.TOP_RIGHT, 20.0, arcSegments = 0)
        assertEquals(FoldPolygon.MIN_ARC + 2, outline.size)
    }
}
