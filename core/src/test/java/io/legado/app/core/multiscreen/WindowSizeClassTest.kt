package io.legado.app.core.multiscreen

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * READ-MULTISCREEN-01 窗口尺寸分级与分屏提示内核测试。
 * 断言：三档分级正确；窄数据回落 COMPACT；分屏/小窗可识别；受限功能给原因与替代；异常回退单栏。
 * 纯 JVM。
 */
class WindowSizeClassTest {

    @Test
    fun `classify compact medium expanded`() {
        assertEquals(WindowSizeClass.COMPACT, WindowSizeClassKernel.classify(360, 720))
        assertEquals(WindowSizeClass.MEDIUM, WindowSizeClassKernel.classify(700, 900))
        assertEquals(WindowSizeClass.EXPANDED, WindowSizeClassKernel.classify(900, 1200))
    }

    @Test
    fun `missing size falls back to compact`() {
        assertEquals(WindowSizeClass.COMPACT, WindowSizeClassKernel.classify(0, 0))
    }

    @Test
    fun `detect split or floating when window smaller than device`() {
        val shape = WindowSizeClassKernel.detectSplitOrFloating(400, 720, 1080, 2280)
        assertTrue(shape.isSplitOrFloating)
        assertTrue(shape.reason.isNotBlank())
    }

    @Test
    fun `notice carries reason and alternative`() {
        val shape = WindowSizeClassKernel.detectSplitOrFloating(700, 900, 1080, 2280)
        val notice = WindowSizeClassKernel.noticeFor("宽屏双栏", shape)
        assertEquals("宽屏双栏", notice.feature)
        assertTrue(notice.reason.isNotBlank())
        assertTrue(notice.alternative.isNotBlank())
    }

    @Test
    fun `fallback layout is single column vertical`() {
        assertEquals("single-column-vertical", WindowSizeClassKernel.FALLBACK_LAYOUT)
        assertFalse(WindowSizeClassKernel.FALLBACK_LAYOUT.isBlank())
    }
}
