package io.legado.app.ui.book.read.page

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 落文 · 横向翻页代理接线契约单测（纯 JVM，按走查缝读源码）。
 *
 * 覆盖：多点触控焦点坐标（focusX/focusY）参与起点 / 触点落位，
 * 方向可按 delta 正负反转；旧的求和坐标口径不得残留。
 */
class HorizontalPageDelegateContractTest {

    @Test
    fun `horizontal gestures use focal point and can reverse direction`() {
        val source = File(
            "src/main/java/io/legado/app/ui/book/read/page/delegate/HorizontalPageDelegate.kt"
        ).readText().lines()
            .filterNot { it.trimStart().startsWith("*") || it.trimStart().startsWith("//") }
            .joinToString("\n")

        assertTrue(source.contains("val focusX = sumX / div"))
        assertTrue(source.contains("val focusY = sumY / div"))
        assertTrue(source.contains("if (focusX - startX > 0)"))
        assertTrue(source.contains("readView.setStartPoint(focusX, focusY, false)"))
        assertTrue(source.contains("mDirection == PageDirection.NEXT && delta > 0"))
        assertTrue(source.contains("mDirection == PageDirection.PREV && delta < 0"))
        assertTrue(source.contains("readView.setTouchPoint(focusX, focusY)"))
        assertFalse(source.contains("if (sumX - startX > 0)"))
        assertFalse(source.contains("readView.setTouchPoint(sumX, sumY)"))
    }
}
