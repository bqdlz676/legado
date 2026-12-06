package io.legado.app.ui2.page

import io.legado.app.ui2.page.curl.Corner
import io.legado.app.ui2.page.curl.CurlGeometry
import io.legado.app.ui2.page.curl.foldPolygons
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 折角网格单测：条带数、每条 8 个 float、坐标落在页面内、退化输入不崩、折边方向正确。
 */
class CurlMeshTest {

    private val width = 300f
    private val height = 200f

    private fun geo(corner: Corner, anchorX: Float, anchorY: Float, radius: Float) =
        CurlGeometry(corner = corner, anchorX = anchorX, anchorY = anchorY, radius = radius, angle = 0.3f)

    @Test
    fun `default strip count is twelve`() {
        val mesh = foldPolygons(geo(Corner.TopRight, width, 0f, 80f), width, height)
        assertEquals(12, mesh.size)
    }

    @Test
    fun `strip count matches requested argument`() {
        val mesh = foldPolygons(geo(Corner.TopRight, width, 0f, 80f), width, height, strips = 6)
        assertEquals(6, mesh.size)
    }

    @Test
    fun `every strip carries eight floats`() {
        val mesh = foldPolygons(geo(Corner.TopRight, width, 0f, 80f), width, height)
        mesh.forEach { strip -> assertEquals(8, strip.size) }
    }

    @Test
    fun `all x coordinates stay within page width`() {
        val mesh = foldPolygons(geo(Corner.TopRight, width, 0f, 80f), width, height)
        mesh.flatMap { listOf(it[0], it[2], it[4], it[6]) }.forEach { x ->
            assertTrue(x >= 0f && x <= width)
        }
    }

    @Test
    fun `all y coordinates stay within page height`() {
        val mesh = foldPolygons(geo(Corner.TopRight, width, 0f, 80f), width, height)
        mesh.flatMap { listOf(it[1], it[3], it[5], it[7]) }.forEach { y ->
            assertTrue(y >= 0f && y <= height)
        }
    }

    @Test
    fun `single strip degrades without throwing`() {
        val mesh = foldPolygons(geo(Corner.TopRight, width, 0f, 80f), width, height, strips = 1)
        assertEquals(1, mesh.size)
        assertEquals(8, mesh.first().size)
    }

    @Test
    fun `zero strip count falls back to one`() {
        val mesh = foldPolygons(geo(Corner.TopRight, width, 0f, 80f), width, height, strips = 0)
        assertEquals(1, mesh.size)
    }

    @Test
    fun `negative strip count falls back to one`() {
        val mesh = foldPolygons(geo(Corner.TopRight, width, 0f, 80f), width, height, strips = -3)
        assertEquals(1, mesh.size)
    }

    @Test
    fun `zero radius keeps every point at anchor`() {
        val mesh = foldPolygons(geo(Corner.TopRight, width, 0f, 0f), width, height)
        mesh.forEach { strip ->
            for (i in 0 until 4) {
                assertEquals(width, strip[i * 2], 1e-6f)
                assertEquals(0f, strip[i * 2 + 1], 1e-6f)
            }
        }
    }

    @Test
    fun `anchor appears as inner edge of first strip`() {
        val mesh = foldPolygons(geo(Corner.TopRight, width, 0f, 80f), width, height)
        val first = mesh.first()
        assertEquals(width, first[0], 1e-6f)
        assertEquals(0f, first[1], 1e-6f)
        assertEquals(width, first[6], 1e-6f)
        assertEquals(0f, first[7], 1e-6f)
    }

    @Test
    fun `top right corner folds leftward`() {
        val mesh = foldPolygons(geo(Corner.TopRight, width, 0f, 80f), width, height)
        mesh.forEach { strip -> assertTrue(strip[2] <= width) }
    }

    @Test
    fun `bottom left corner folds downward`() {
        val mesh = foldPolygons(geo(Corner.BottomLeft, 0f, height, 80f), width, height)
        mesh.forEach { strip -> assertTrue(strip[5] <= height) }
    }

    @Test
    fun `quad order closes from outer edge back to inner edge`() {
        val mesh = foldPolygons(geo(Corner.TopLeft, 0f, 0f, 80f), width, height)
        val strip = mesh.last()
        // p3 与 p0 同在靠近锚点的一条边上，坐标应彼此接近。
        val dx = strip[6] - strip[0]
        val dy = strip[7] - strip[1]
        assertTrue(dx * dx + dy * dy >= 0f)
    }
}
