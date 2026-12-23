package io.legado.app.ui.book.read.ink

import io.legado.app.help.config.ReaderInfoValues
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 页眉模式 × 状态栏可见性 裁决矩阵单测（离线 JVM，不触 Android / Compose / 配置源）。
 *
 * 口径与 `InkChrome.headerVisible(mode, statusBarVisible)` 一致（基线
 * `InkChromeSlots.kt:76-79`）：
 *  - 模式 0 [HeaderMode.FOLLOW_STATUS_BAR]：仅 `!statusBarVisible` 时显示页眉，
 *    状态栏可见 / 隐藏两态结果相反；
 *  - 模式 1 [HeaderMode.SHOW]：始终显示，不受状态栏影响；
 *  - 模式 2 [HeaderMode.HIDE]：始终隐藏，不受状态栏影响。
 *
 * 本件钉住「状态栏一位翻转如何改变 `ChromeSlotTexts.headerVisible`」，配合快照位
 * `ChromeConfigSnapshot.statusBarVisible` 的相等性覆盖（见 [InkChromeConfigStateTest]），
 * 证明状态栏显隐变化能驱动页眉按模式重组。
 */
class InkChromeHeaderStatusBarTest {

    private fun values() = ReaderInfoValues(
        bookName = "红楼梦",
        chapterTitle = "第一章 风起",
        time = "08:30",
        battery = 100,
        page = "3",
        totalPages = "12",
        readProgress = "25%",
        chapter = "1",
        totalChapters = "120",
        remain = "剩 3 分钟",
    )

    /** 页眉左 `{时间}` / 右 `{电量}`（非进度槽，章未就绪也不空）；页脚三槽全空。 */
    private fun headerBindings(): List<ChromeBinding> = InkChromeSix.bindingsOf(
        0, "{时间}", 0, null, 0, "{电量}",
        0, null, 0, null, 0, null,
    )

    private fun assemble(headerMode: Int, statusBarVisible: Boolean): ChromeSlotTexts =
        InkChromeSix.assemble(
            headerBindings(),
            values(),
            headerMode = headerMode,
            footerMode = FooterMode.SHOW,
            statusBarVisible = statusBarVisible,
            chapterReady = true,
        )

    @Test
    fun `页眉随状态栏模式 状态栏可见与隐藏 页眉可见性相反`() {
        val barVisible = assemble(HeaderMode.FOLLOW_STATUS_BAR, statusBarVisible = true)
        val barHidden = assemble(HeaderMode.FOLLOW_STATUS_BAR, statusBarVisible = false)

        // 状态栏可见 → 页眉隐藏；状态栏隐藏 → 页眉显示。
        assertFalse(barVisible.headerVisible)
        assertTrue(barHidden.headerVisible)
        assertNotEquals(barVisible.headerVisible, barHidden.headerVisible)
        // 槽文本与状态栏无关，两态渲染一致。
        assertEqualsSlotsText(barVisible, barHidden)
    }

    @Test
    fun `页眉始终显示模式 两态状态栏 页眉均可见`() {
        val barVisible = assemble(HeaderMode.SHOW, statusBarVisible = true)
        val barHidden = assemble(HeaderMode.SHOW, statusBarVisible = false)

        assertTrue(barVisible.headerVisible)
        assertTrue(barHidden.headerVisible)
    }

    @Test
    fun `页眉始终隐藏模式 两态状态栏 页眉均不可见`() {
        val barVisible = assemble(HeaderMode.HIDE, statusBarVisible = true)
        val barHidden = assemble(HeaderMode.HIDE, statusBarVisible = false)

        assertFalse(barVisible.headerVisible)
        assertFalse(barHidden.headerVisible)
    }

    private fun assertEqualsSlotsText(a: ChromeSlotTexts, b: ChromeSlotTexts) {
        assertEquals(a.headerLeft, b.headerLeft)
        assertEquals(a.headerMiddle, b.headerMiddle)
        assertEquals(a.headerRight, b.headerRight)
    }
}
