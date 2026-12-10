package io.legado.app.ui.main.shell

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 落文 · 主壳三槽结构与偏好映射单测（D25，纯 JVM）。
 *
 * 三件事必须钉死：槽位只有三个（第四槽一旦出现即红）、顺序为「书架 · 发现 · 设置」、
 * 默认主页偏好损坏时不落空白页。角标文案归并同在本文件（同属壳层纯逻辑）。
 */
class ShellTabTest {

    @Test
    fun `槽位恰好三个，顺序为书架发现设置`() {
        assertEquals(3, ShellTab.values().size)
        assertEquals(
            listOf(ShellTab.BOOKSHELF, ShellTab.EXPLORE, ShellTab.SETTINGS),
            ShellTab.defaultOrder,
        )
    }

    @Test
    fun `默认主页偏好映射：explore 发现，my 设置，其余回落书架`() {
        assertEquals(ShellTab.EXPLORE, ShellTab.initialTab("explore"))
        assertEquals(ShellTab.EXPLORE, ShellTab.initialTab("  EXPLORE "))
        assertEquals(ShellTab.SETTINGS, ShellTab.initialTab("my"))
        assertEquals(ShellTab.BOOKSHELF, ShellTab.initialTab(""))
        assertEquals(ShellTab.BOOKSHELF, ShellTab.initialTab(null))
        assertEquals(ShellTab.BOOKSHELF, ShellTab.initialTab("bookshelf"))
        // 损坏偏好（旧版本遗留值 / 乱码）不落空白页，回落书架。
        assertEquals(ShellTab.BOOKSHELF, ShellTab.initialTab("\u0000broken"))
    }

    @Test
    fun `槽位图标双态资源齐备且不重复`() {
        val offIcons = ShellTab.defaultOrder.map { it.iconOffRes }
        val onIcons = ShellTab.defaultOrder.map { it.iconOnRes }
        assertEquals(3, offIcons.toSet().size)
        assertEquals(3, onIcons.toSet().size)
        assertTrue((offIcons + onIcons).toSet().size == 6)
    }

    @Test
    fun `角标文案：0 不显示、两位原样、99 以上归并为 99+`() {
        assertEquals("", ShellBadgeText.of(0))
        assertEquals("", ShellBadgeText.of(-1))
        assertEquals("1", ShellBadgeText.of(1))
        assertEquals("9", ShellBadgeText.of(9))
        assertEquals("99", ShellBadgeText.of(99))
        assertEquals("99+", ShellBadgeText.of(100))
        assertEquals("99+", ShellBadgeText.of(9_999))
    }
}
