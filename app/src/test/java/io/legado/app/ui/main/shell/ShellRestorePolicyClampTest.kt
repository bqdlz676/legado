package io.legado.app.ui.main.shell

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 壳槽位可见集钳制纯 JVM 单测。
 *
 * 改坏会红在：默认发现但发现页被关时仍选中隐藏槽、可见集为空时兜底落空、null 映射未回落书架。
 */
class ShellRestorePolicyClampTest {

    private val visibleWithoutExplore = listOf(ShellTab.BOOKSHELF, ShellTab.SETTINGS)

    @Test
    fun `hidden tab falls back to first visible slot`() {
        val clamped = ShellRestorePolicy.clampToVisible(ShellTab.EXPLORE, visibleWithoutExplore)
        assertEquals(ShellTab.BOOKSHELF, clamped)
    }

    @Test
    fun `visible tab stays put`() {
        assertEquals(
            ShellTab.SETTINGS,
            ShellRestorePolicy.clampToVisible(ShellTab.SETTINGS, visibleWithoutExplore),
        )
    }

    @Test
    fun `empty visible list falls back to bookshelf`() {
        assertEquals(
            ShellTab.BOOKSHELF,
            ShellRestorePolicy.clampToVisible(ShellTab.EXPLORE, emptyList()),
        )
    }

    @Test
    fun `sanitize with visible set clamps hidden restore slot`() {
        assertEquals(
            ShellTab.BOOKSHELF,
            ShellRestorePolicy.sanitizeTab(ShellTab.EXPLORE, visibleWithoutExplore),
        )
        assertEquals(
            ShellTab.BOOKSHELF,
            ShellRestorePolicy.sanitizeTab(null, visibleWithoutExplore),
        )
    }

    @Test
    fun `legacy overload keeps default order fallback`() {
        assertEquals(ShellTab.BOOKSHELF, ShellRestorePolicy.sanitizeTab(null))
        assertEquals(ShellTab.EXPLORE, ShellRestorePolicy.sanitizeTab(ShellTab.EXPLORE))
    }
}
