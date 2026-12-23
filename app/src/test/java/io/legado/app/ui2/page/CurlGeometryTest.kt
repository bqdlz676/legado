package io.legado.app.ui2.page

import io.legado.app.ui2.page.curl.Corner
import io.legado.app.ui2.page.curl.CurlGeometry
import io.legado.app.ui2.page.curl.curlFrom
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 折角几何纯函数单测：阈值判定、四角归属、半径/弧度增长、边界夹取与退化输入。
 */
class CurlGeometryTest {

    private val width = 300f
    private val height = 200f
    private val threshold = 40f

    @Test
    fun `inside threshold returns null`() {
        assertNull(curlFrom(5f, 5f, width, height, threshold))
    }

    @Test
    fun `beyond threshold returns geometry`() {
        assertNotNull(curlFrom(150f, 100f, width, height, threshold))
    }

    @Test
    fun `nearest corner is top left`() {
        val g = curlFrom(60f, 20f, width, height, threshold)
        assertNotNull(g)
        assertEquals(Corner.TopLeft, g!!.corner)
    }

    @Test
    fun `nearest corner is top right`() {
        val g = curlFrom(240f, 20f, width, height, threshold)
        assertNotNull(g)
        assertEquals(Corner.TopRight, g!!.corner)
    }

    @Test
    fun `nearest corner is bottom left`() {
        val g = curlFrom(60f, 180f, width, height, threshold)
        assertNotNull(g)
        assertEquals(Corner.BottomLeft, g!!.corner)
    }

    @Test
    fun `nearest corner is bottom right`() {
        val g = curlFrom(240f, 180f, width, height, threshold)
        assertNotNull(g)
        assertEquals(Corner.BottomRight, g!!.corner)
    }

    @Test
    fun `radius grows with drag distance`() {
        val near = curlFrom(60f, 20f, width, height, threshold)!!
        val far = curlFrom(120f, 40f, width, height, threshold)!!
        assertTrue(far.radius > near.radius)
    }

    @Test
    fun `x out of bounds is clamped into page`() {
        val g = curlFrom(9999f, 60f, width, height, threshold)
        assertNotNull(g)
        assertTrue(g!!.anchorX in 0f..width)
        assertTrue(g.anchorY in 0f..height)
    }

    @Test
    fun `y out of bounds is clamped into page`() {
        val g = curlFrom(60f, 9999f, width, height, threshold)
        assertNotNull(g)
        assertTrue(g!!.anchorX in 0f..width)
        assertTrue(g.anchorY in 0f..height)
    }

    @Test
    fun `angle stays within zero to max angle`() {
        listOf(
            60f to 20f,
            240f to 20f,
            60f to 180f,
            240f to 180f,
            150f to 100f,
        ).forEach { (x, y) ->
            val g = curlFrom(x, y, width, height, threshold)
            assertNotNull(g)
            assertTrue(g!!.angle >= 0f)
            assertTrue(g.angle <= CurlGeometry.MAX_ANGLE)
        }
    }

    @Test
    fun `angle grows with fold progress`() {
        val near = curlFrom(60f, 20f, width, height, threshold)!!
        val far = curlFrom(140f, 50f, width, height, threshold)!!
        assertTrue(far.angle >= near.angle)
    }

    @Test
    fun `anchor matches top left corner`() {
        val g = curlFrom(60f, 20f, width, height, threshold)!!
        assertEquals(0f, g.anchorX, 1e-6f)
        assertEquals(0f, g.anchorY, 1e-6f)
    }

    @Test
    fun `zero width returns null without throwing`() {
        assertNull(curlFrom(60f, 20f, 0f, height, threshold))
    }

    @Test
    fun `zero height returns null without throwing`() {
        assertNull(curlFrom(60f, 20f, width, 0f, threshold))
    }

    @Test
    fun `negative threshold is coerced and geometry still builds`() {
        val g = curlFrom(10f, 10f, width, height, -5f)
        assertNotNull(g)
    }

    @Test
    fun `radius never exceeds short page side`() {
        val g = curlFrom(240f, 180f, width, height, threshold)
        assertNotNull(g)
        assertTrue(g!!.radius <= minOf(width, height))
    }
}
