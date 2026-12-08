package io.legado.app.core.text.layout.figure

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 图框缩放单测（纯 JVM，只用 org.junit）。
 *
 * 覆盖派单①等比缩到版心宽、②超版心高再按高缩并标 shrunk、③零尺寸图返回 null。
 * 夹具版心宽 100、高 200、正文字号 10。
 */
class FigureBoxTest {

    private val metrics = FigureMetrics(contentWidth = 100f, contentHeight = 200f, bodyFontSize = 10f)

    @Test
    fun `等比缩到版心宽不触发按高缩`() {
        // 改坏：宽缩后误标 shrunk，或放大原图，即红。
        val box = assertNotNull(FigureBox.of("f1", 200f, 100f, metrics = metrics))

        assertEquals(100f, box.width, 0.001f)
        assertEquals(50f, box.height, 0.001f)
        assertEquals(0.5f, box.scale, 0.001f)
        assertFalse(box.shrunk)
    }

    @Test
    fun `超版心高再按高缩并标 shrunk`() {
        // 改坏：竖长图仍按宽留高，溢出版心即红。
        val box = assertNotNull(FigureBox.of("f2", 100f, 300f, metrics = metrics))

        assertEquals(200f, box.height, 0.001f)
        assertEquals(66.6667f, box.width, 0.01f)
        assertTrue(box.shrunk)
    }

    @Test
    fun `零尺寸负尺寸非有限尺寸返回 null 不抛`() {
        assertNull(FigureBox.of("z1", 0f, 50f, metrics = metrics))
        assertNull(FigureBox.of("z2", 50f, -1f, metrics = metrics))
        assertNull(FigureBox.of("z3", Float.NaN, 50f, metrics = metrics))
        assertNull(FigureBox.of("z4", 50f, Float.POSITIVE_INFINITY, metrics = metrics))
    }
}
