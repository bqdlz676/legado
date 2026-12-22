package io.legado.app.core.comic

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * READ-COMIC-01 漫画横屏全屏与悬浮尺寸内核测试。
 * 断言：可进可退；退出恢复原页；能力不足回落页内；悬浮小/中/大档可切。纯 JVM。
 */
class MangaViewStateTest {

    @Test
    fun `enter fullscreen records source page`() {
        val result = MangaViewKernel.enterFullscreen(MangaViewSettings.DEFAULT, 5, canEnter = true)
        assertTrue(result is MangaFullscreenResult.Entered)
        assertEquals(5, (result as MangaFullscreenResult.Entered).settings.enteredFromPage)
    }

    @Test
    fun `exit fullscreen restores source page`() {
        val entered = MangaViewKernel.enterFullscreen(MangaViewSettings.DEFAULT, 8, canEnter = true)
        val settings = (entered as MangaFullscreenResult.Entered).settings
        val exited = MangaViewKernel.exitFullscreen(settings)
        assertTrue(exited is MangaFullscreenResult.Exited)
        assertEquals(8, (exited as MangaFullscreenResult.Exited).pageToRestore)
    }

    @Test
    fun `enter failure falls back to in-page`() {
        val result = MangaViewKernel.enterFullscreen(MangaViewSettings.DEFAULT, 1, canEnter = false)
        assertTrue(result is MangaFullscreenResult.FailedFallback)
        assertTrue((result as MangaFullscreenResult.FailedFallback).reason.isNotBlank())
    }

    @Test
    fun `float size switches small medium large`() {
        val small = MangaViewKernel.setFloatSize(MangaViewSettings.DEFAULT, MangaFloatSize.SMALL)
        val large = MangaViewKernel.setFloatSize(small, MangaFloatSize.LARGE)
        assertEquals(MangaFloatSize.SMALL, small.floatSize)
        assertEquals(MangaFloatSize.LARGE, large.floatSize)
        assertEquals("大", MangaFloatSize.LARGE.label)
    }
}
