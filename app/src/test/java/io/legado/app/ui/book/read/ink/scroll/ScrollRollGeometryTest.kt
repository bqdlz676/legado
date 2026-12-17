package io.legado.app.ui.book.read.ink.scroll

import io.legado.app.core.compute.RodKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 卷轴版式几何桥纯 JVM 单测：版心 / 杆位 / 列数折算与兜底版式，不起 Android 进程。
 */
class ScrollRollGeometryTest {

    @Test
    fun `正常视口装裱出版心两杆与列数`() {
        val layout = ScrollRollGeometry.plan(
            axisWidthCells = 30f,
            axisHeightCells = 20f,
            bodyChars = 100,
        )

        assertTrue(layout.ok)
        assertEquals(2, layout.rods.size)
        assertTrue(layout.linesPerColumn >= 1)
        assertTrue(layout.columns >= 1)
        // 列长 = 列数 × 列宽 + 列距，卷长为正。
        assertTrue(layout.contentLengthCells > 0f)

        val leftRod = layout.rods.first { it.kind == RodKind.EARTH_ROD }
        val rightRod = layout.rods.first { it.kind == RodKind.HEAVEN_ROD }
        assertEquals(0f, leftRod.anchorX, 1e-6f)
        assertEquals(30f, rightRod.anchorX, 1e-6f)
    }

    @Test
    fun `空章列数为零不抛异常`() {
        val layout = ScrollRollGeometry.plan(
            axisWidthCells = 30f,
            axisHeightCells = 20f,
            bodyChars = 0,
        )

        assertTrue(layout.ok)
        assertEquals(0, layout.columns)
        assertEquals(0f, layout.contentLengthCells, 1e-6f)
    }

    @Test
    fun `非法视口回落兜底版式不崩`() {
        val layout = ScrollRollGeometry.plan(
            axisWidthCells = 0f,
            axisHeightCells = 20f,
            bodyChars = 50,
        )

        assertFalse(layout.ok)
        assertTrue(!layout.reason.isNullOrEmpty())
        assertEquals(2, layout.rods.size)
        assertTrue(layout.body.widthCells > 0f)
    }

    @Test
    fun `列数按每列容量向上取整`() {
        val layout = ScrollRollGeometry.plan(
            axisWidthCells = 30f,
            axisHeightCells = 20f,
            bodyChars = 1,
        )

        assertEquals(1, layout.columns)
    }
}
