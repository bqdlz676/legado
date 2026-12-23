package io.legado.app.ui2.shelf

import androidx.compose.ui.unit.dp
import io.legado.app.ui2.shelf.spine.SpineGeometry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 书脊几何与投影斜切纯函数单测：左右对称、字段独立、厚度不影响高度。
 */
class SpineGeometryTest {

    private val geometry = SpineGeometry(width = 12.dp, height = 180.dp, thickness = 4.dp)

    @Test
    fun `left and right skew are strict opposites`() {
        assertEquals(
            geometry.shadowSkew(lightFromLeft = true),
            -geometry.shadowSkew(lightFromLeft = false),
            1e-6f,
        )
    }

    @Test
    fun `light from left gives positive skew`() {
        assertTrue(geometry.shadowSkew(lightFromLeft = true) > 0f)
    }

    @Test
    fun `light from right gives negative skew`() {
        assertTrue(geometry.shadowSkew(lightFromLeft = false) < 0f)
    }

    @Test
    fun `skew magnitude is fixed`() {
        assertEquals(0.12f, kotlin.math.abs(geometry.shadowSkew(true)), 1e-6f)
    }

    @Test
    fun `width is preserved`() {
        assertEquals(12.dp, geometry.width)
    }

    @Test
    fun `height is preserved`() {
        assertEquals(180.dp, geometry.height)
    }

    @Test
    fun `thickness is preserved`() {
        assertEquals(4.dp, geometry.thickness)
    }

    @Test
    fun `thickness change does not alter height`() {
        val slim = geometry.copy(thickness = 1.dp)
        val stout = geometry.copy(thickness = 10.dp)
        assertEquals(slim.height, stout.height)
        assertEquals(geometry.height, stout.height)
    }

    @Test
    fun `equal geometries are structurally equal`() {
        val other = SpineGeometry(width = 12.dp, height = 180.dp, thickness = 4.dp)
        assertEquals(geometry, other)
    }

    @Test
    fun `copy keeps all fields`() {
        val copied = geometry.copy()
        assertEquals(geometry.width, copied.width)
        assertEquals(geometry.height, copied.height)
        assertEquals(geometry.thickness, copied.thickness)
    }

    @Test
    fun `skew is independent of dimensions`() {
        val other = SpineGeometry(width = 1.dp, height = 2.dp, thickness = 1.dp)
        assertEquals(
            geometry.shadowSkew(true),
            other.shadowSkew(true),
            1e-6f,
        )
    }

    @Test
    fun `zero dp construction does not throw`() {
        val flat = SpineGeometry(width = 0.dp, height = 0.dp, thickness = 0.dp)
        assertEquals(0.dp, flat.height)
    }
}
