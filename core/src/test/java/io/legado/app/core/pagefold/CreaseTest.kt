package io.legado.app.core.pagefold

import io.legado.app.core.pagefold.crease.CreaseBezier
import io.legado.app.core.pagefold.crease.CreaseBounds
import io.legado.app.core.pagefold.crease.CreasePoint
import io.legado.app.core.pagefold.crease.CreaseSampler
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 折痕采样 / 贝塞尔求解 / 页界收口单测（纯 JVM，只用 org.junit + Assert.*，浮点带容差）。
 *
 * 覆盖口径：均分点数与首尾落位；中点插值；脏端点与非法段数拒入；控制点法向偏移；
 * 零拱高平弦；负拱高钳零；退化弦拒算；越界贴边；界内保留；非法页面拒收口；点有限性。
 */
class CreaseTest {

    @Test
    fun `sample produces n plus one points anchored at endpoints`() {
        val result = CreaseSampler.sample(ax = 0.0, ay = 0.0, bx = 4.0, by = 2.0, segments = 4)
        assertTrue(result.valid)
        assertEquals(5, result.points.size)
        assertEquals(0.0, result.points.first().x, 1e-12)
        assertEquals(0.0, result.points.first().y, 1e-12)
        assertEquals(4.0, result.points.last().x, 1e-12)
        assertEquals(2.0, result.points.last().y, 1e-12)
    }

    @Test
    fun `sample lerps midpoint at half parameter`() {
        val result = CreaseSampler.sample(ax = 0.0, ay = 0.0, bx = 10.0, by = 6.0, segments = 2)
        val mid = result.points[1]
        assertEquals(5.0, mid.x, 1e-12)
        assertEquals(3.0, mid.y, 1e-12)
        assertEquals(0.5, mid.t, 1e-12)
    }

    @Test
    fun `rejects non finite endpoint with empty list`() {
        val result = CreaseSampler.sample(ax = Double.NaN, ay = 0.0, bx = 1.0, by = 1.0, segments = 3)
        assertFalse(result.valid)
        assertTrue(result.points.isEmpty())
        assertEquals(0, result.segments)
    }

    @Test
    fun `rejects non positive segments`() {
        val result = CreaseSampler.sample(ax = 0.0, ay = 0.0, bx = 1.0, by = 1.0, segments = 0)
        assertFalse(result.valid)
        assertTrue(result.points.isEmpty())
    }

    @Test
    fun `bezier control sits on normal at twice bulge`() {
        // 弦 (0,0)→(4,0)，单位法向 (0,1)；拱高 1 → 控制点 = 中点 + 2·1·法向 = (2,2)。
        val control = CreaseBezier.control(ax = 0.0, ay = 0.0, bx = 4.0, by = 0.0, bulge = 1.0)
        assertTrue(control.valid)
        assertFalse(control.degenerate)
        assertEquals(2.0, control.cx, 1e-12)
        assertEquals(2.0, control.cy, 1e-12)
        assertEquals(1.0, control.bulge, 1e-12)
    }

    @Test
    fun `zero bulge control equals chord midpoint`() {
        val control = CreaseBezier.control(ax = 0.0, ay = 0.0, bx = 4.0, by = 0.0, bulge = 0.0)
        assertEquals(2.0, control.cx, 1e-12)
        assertEquals(0.0, control.cy, 1e-12)
        assertEquals(0.0, control.bulge, 1e-12)
    }

    @Test
    fun `negative bulge clamps to zero and flags`() {
        val control = CreaseBezier.control(ax = 0.0, ay = 0.0, bx = 4.0, by = 0.0, bulge = -2.0)
        assertTrue(control.clampedBulge)
        assertEquals(0.0, control.bulge, 1e-12)
    }

    @Test
    fun `degenerate chord is invalid with normal undefined`() {
        val control = CreaseBezier.control(ax = 1.0, ay = 1.0, bx = 1.0, by = 1.0, bulge = 1.0)
        assertFalse(control.valid)
        assertTrue(control.degenerate)
    }

    @Test
    fun `bounds clamp out of range point to page edges`() {
        val point = CreasePoint(x = 120.0, y = -2.0, t = 0.5)
        val bound = CreaseBounds.clamp(point, pageWidth = 100.0, pageHeight = 200.0)
        assertTrue(bound.valid)
        assertEquals(100.0, bound.x, 1e-12)
        assertEquals(0.0, bound.y, 1e-12)
        assertTrue(bound.clamped)
        assertFalse(bound.inside)
    }

    @Test
    fun `bounds keep inside point unchanged`() {
        val point = CreasePoint(x = 40.0, y = 90.0, t = 0.25)
        val bound = CreaseBounds.clamp(point, pageWidth = 100.0, pageHeight = 200.0)
        assertTrue(bound.valid)
        assertTrue(bound.inside)
        assertFalse(bound.clamped)
        assertEquals(40.0, bound.x, 1e-12)
        assertEquals(90.0, bound.y, 1e-12)
    }

    @Test
    fun `bounds reject invalid page size`() {
        val point = CreasePoint(x = 1.0, y = 1.0, t = 0.0)
        val bound = CreaseBounds.clamp(point, pageWidth = -10.0, pageHeight = 200.0)
        assertFalse(bound.valid)
        assertEquals(0.0, bound.x, 1e-12)
    }

    @Test
    fun `point finite check separates dirty sample`() {
        val clean = CreasePoint(1.0, 2.0, 0.5)
        val dirty = CreasePoint(Double.NaN, 2.0, 0.5)
        assertTrue(clean.isFinite())
        assertFalse(dirty.isFinite())
    }
}
