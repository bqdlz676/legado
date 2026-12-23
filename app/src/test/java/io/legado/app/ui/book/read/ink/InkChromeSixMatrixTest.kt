package io.legado.app.ui.book.read.ink

import io.legado.app.help.config.ReaderInfoValues
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 六槽装配 · 组合矩阵单测（离线 JVM，不触 Android / ReadTipConfig / ReadBook / Compose）。
 *
 * 矩阵 24 组：页眉模式 {0 随状态栏, 1 始终显示, 2 始终隐藏} × 页脚模式 {0 显示, 1 隐藏}
 * × 章就绪 {true, false} × 槽配置 {全空, 满配}，把可见性与六槽文本钉成基线，
 * 防止后续波次改门禁时回退。
 *
 * 口径实读自 `InkChromeSix.assemble` / `InkChrome.headerVisible` / `InkChrome.footerVisible`：
 *  - 页眉可见 = 三槽有字 ∧ 模式允许；模式允许：SHOW=真，HIDE=假，FOLLOW_STATUS_BAR=!状态栏可见；
 *  - 页脚可见 = 章就绪 ∧ 三槽有字 ∧ 模式允许；页脚模式允许：HIDE=假，其余=真；
 *  - 页眉进度槽按槽门禁（`gateHeaderProgress=true` 默认）：章未就绪时引用进度类占位符的槽落空；
 *    `{时间}` / `{电量}` / `{书名}` 槽不受门禁；页脚只做整行门禁，槽文本不被清空。
 */
class InkChromeSixMatrixTest {

    private fun values(
        bookName: String = "红楼梦",
        chapterTitle: String = "第一章 风起",
        page: String = "3",
        totalPages: String = "12",
        readProgress: String = "25%",
        chapter: String = "1",
        totalChapters: String = "120",
        time: String = "08:30",
        battery: Int = 100,
    ) = ReaderInfoValues(
        bookName = bookName,
        chapterTitle = chapterTitle,
        time = time,
        battery = battery,
        page = page,
        totalPages = totalPages,
        readProgress = readProgress,
        chapter = chapter,
        totalChapters = totalChapters,
    )

    /** 全空配置：六槽类型编号 0、模板 null，全部落空串。 */
    private fun emptyBindings() = InkChromeSix.bindingsOf(
        0, null, 0, null, 0, null,
        0, null, 0, null, 0, null,
    )

    /** 满配：页眉 时间 | 空 | 电量；页脚 章节 | 空 | 页码/总页数+进度。 */
    private fun fullBindings() = InkChromeSix.bindingsOf(
        headerLeft = 0, headerLeftTemplate = "{时间}",
        headerMiddle = 0, headerMiddleTemplate = null,
        headerRight = 0, headerRightTemplate = "{电量}",
        footerLeft = 0, footerLeftTemplate = "{章节}",
        footerMiddle = 0, footerMiddleTemplate = null,
        footerRight = 0, footerRightTemplate = "{页码}/{总页数} {阅读进度}",
    )

    private data class MatrixCase(
        val label: String,
        val headerMode: Int,
        val footerMode: Int,
        val chapterReady: Boolean,
        val emptySlots: Boolean,
        val expectHeaderVisible: Boolean,
        val expectFooterVisible: Boolean,
    )

    @Test
    fun `24 组矩阵 页眉页脚模式 x 就绪态 x 槽配置 可见性与文本钉基线`() {
        // 矩阵固定状态栏隐藏：mode 0（随状态栏）退化为「有字即显」；
        // 状态栏可见分支由反退化用例「mode0 状态栏翻转」单独钉住。
        val statusBarVisible = false
        val cases = mutableListOf<MatrixCase>()
        val headerModes = listOf(HeaderMode.FOLLOW_STATUS_BAR, HeaderMode.SHOW, HeaderMode.HIDE)
        val footerModes = listOf(FooterMode.SHOW, FooterMode.HIDE)
        for (headerMode in headerModes) {
            for (footerMode in footerModes) {
                for (chapterReady in listOf(true, false)) {
                    for (emptySlots in listOf(true, false)) {
                        val headerHasText = !emptySlots
                        val footerHasText = !emptySlots
                        val headerModeAllows = when (headerMode) {
                            HeaderMode.SHOW -> true
                            HeaderMode.HIDE -> false
                            else -> !statusBarVisible
                        }
                        val footerModeAllows = footerMode != FooterMode.HIDE
                        cases.add(
                            MatrixCase(
                                label = "headerMode=$headerMode footerMode=$footerMode " +
                                    "ready=$chapterReady empty=$emptySlots",
                                headerMode = headerMode,
                                footerMode = footerMode,
                                chapterReady = chapterReady,
                                emptySlots = emptySlots,
                                expectHeaderVisible = headerHasText && headerModeAllows,
                                expectFooterVisible = chapterReady && footerHasText && footerModeAllows,
                            ),
                        )
                    }
                }
            }
        }
        assertEquals(24, cases.size)

        for (case in cases) {
            val bindings = if (case.emptySlots) emptyBindings() else fullBindings()
            val slots = InkChromeSix.assemble(
                bindings = bindings,
                values = values(),
                headerMode = case.headerMode,
                footerMode = case.footerMode,
                statusBarVisible = statusBarVisible,
                chapterReady = case.chapterReady,
            )

            assertEquals(case.label, case.expectHeaderVisible, slots.headerVisible)
            assertEquals(case.label, case.expectFooterVisible, slots.footerVisible)

            if (case.emptySlots) {
                assertEquals(case.label, "", slots.headerLeft)
                assertEquals(case.label, "", slots.headerMiddle)
                assertEquals(case.label, "", slots.headerRight)
                assertEquals(case.label, "", slots.footerLeft)
                assertEquals(case.label, "", slots.footerMiddle)
                assertEquals(case.label, "", slots.footerRight)
            } else {
                // 页眉：时间 / 电量不属于进度类占位符，章未就绪照常上屏。
                assertEquals(case.label, "08:30", slots.headerLeft)
                assertEquals(case.label, "", slots.headerMiddle)
                assertEquals(case.label, "100%", slots.headerRight)
                // 页脚：只做整行门禁，槽文本不被清空；未就绪时整行不可见，文本仍按真值渲染。
                assertEquals(case.label, "第一章 风起", slots.footerLeft)
                assertEquals(case.label, "", slots.footerMiddle)
                assertEquals(case.label, "3/12 25%", slots.footerRight)
            }
        }
    }

    // ---- 反退化断言 ----

    @Test
    fun `页眉模式切换不影响页脚可见性 页脚模式切换不影响页眉可见性`() {
        val bindings = fullBindings()
        val shownBoth = InkChromeSix.assemble(
            bindings, values(),
            headerMode = HeaderMode.SHOW, footerMode = FooterMode.SHOW,
            statusBarVisible = false, chapterReady = true,
        )
        assertTrue(shownBoth.headerVisible)
        assertTrue(shownBoth.footerVisible)

        // 页眉切隐藏：页脚仍跟随 footerMode 显示。
        val headerHidden = InkChromeSix.assemble(
            bindings, values(),
            headerMode = HeaderMode.HIDE, footerMode = FooterMode.SHOW,
            statusBarVisible = false, chapterReady = true,
        )
        assertFalse(headerHidden.headerVisible)
        assertTrue(headerHidden.footerVisible)

        // 页脚切隐藏：页眉仍跟随 headerMode 显示。
        val footerHidden = InkChromeSix.assemble(
            bindings, values(),
            headerMode = HeaderMode.SHOW, footerMode = FooterMode.HIDE,
            statusBarVisible = false, chapterReady = true,
        )
        assertTrue(footerHidden.headerVisible)
        assertFalse(footerHidden.footerVisible)
    }

    @Test
    fun `章就绪翻转不影响页眉时间槽与电量槽文本`() {
        val bindings = fullBindings()
        val ready = InkChromeSix.assemble(bindings, values(), chapterReady = true)
        val notReady = InkChromeSix.assemble(bindings, values(), chapterReady = false)
        assertEquals(ready.headerLeft, notReady.headerLeft)
        assertEquals("08:30", notReady.headerLeft)
        assertEquals(ready.headerRight, notReady.headerRight)
        assertEquals("100%", notReady.headerRight)
    }

    @Test
    fun `六槽全空时页眉页脚两行都不显示`() {
        val bindings = emptyBindings()
        for (headerMode in listOf(HeaderMode.FOLLOW_STATUS_BAR, HeaderMode.SHOW, HeaderMode.HIDE)) {
            for (footerMode in listOf(FooterMode.SHOW, FooterMode.HIDE)) {
                for (chapterReady in listOf(true, false)) {
                    val slots = InkChromeSix.assemble(
                        bindings, values(),
                        headerMode = headerMode,
                        footerMode = footerMode,
                        statusBarVisible = false,
                        chapterReady = chapterReady,
                    )
                    assertFalse(slots.headerVisible)
                    assertFalse(slots.footerVisible)
                }
            }
        }
    }

    @Test
    fun `满配就绪页脚三段文本齐全且顺序不变`() {
        val slots = InkChromeSix.assemble(
            fullBindings(), values(),
            headerMode = HeaderMode.SHOW, footerMode = FooterMode.SHOW,
            statusBarVisible = false, chapterReady = true,
        )
        assertTrue(slots.footerVisible)
        assertEquals("第一章 风起", slots.text(ChromeRegion.Footer, ChromeSlot.Left))
        assertEquals("", slots.text(ChromeRegion.Footer, ChromeSlot.Middle))
        assertEquals("3/12 25%", slots.text(ChromeRegion.Footer, ChromeSlot.Right))
        assertEquals(slots.footerLeft, slots.text(ChromeRegion.Footer, ChromeSlot.Left))
        assertEquals(slots.footerRight, slots.text(ChromeRegion.Footer, ChromeSlot.Right))
    }

    @Test
    fun `mode0 随状态栏 状态栏可见隐藏页眉 状态栏隐藏显示页眉`() {
        val bindings = fullBindings()
        val barShown = InkChromeSix.assemble(
            bindings, values(),
            headerMode = HeaderMode.FOLLOW_STATUS_BAR, statusBarVisible = true,
            chapterReady = true,
        )
        assertFalse(barShown.headerVisible)

        val barHidden = InkChromeSix.assemble(
            bindings, values(),
            headerMode = HeaderMode.FOLLOW_STATUS_BAR, statusBarVisible = false,
            chapterReady = true,
        )
        assertTrue(barHidden.headerVisible)
    }

    @Test
    fun `章未就绪页眉进度槽落空 时间槽照显`() {
        val bindings = InkChromeSix.bindingsOf(
            headerLeft = 0, headerLeftTemplate = "{阅读进度}",
            headerMiddle = 0, headerMiddleTemplate = "{时间}",
            headerRight = 0, headerRightTemplate = null,
            footerLeft = 0, footerLeftTemplate = null,
            footerMiddle = 0, footerMiddleTemplate = null,
            footerRight = 0, footerRightTemplate = null,
        )
        val notReady = InkChromeSix.assemble(
            bindings, values(readProgress = "0%"), chapterReady = false,
        )
        assertEquals("", notReady.headerLeft)
        assertEquals("08:30", notReady.headerMiddle)
        assertTrue(notReady.headerVisible)
    }

    @Test
    fun `章未就绪页眉书名页码混合槽整槽落空 纯书名槽不受影响`() {
        val mixed = InkChromeSix.bindingsOf(
            headerLeft = 0, headerLeftTemplate = "{书名} {页码}",
            headerMiddle = 0, headerMiddleTemplate = null,
            headerRight = 0, headerRightTemplate = null,
            footerLeft = 0, footerLeftTemplate = null,
            footerMiddle = 0, footerMiddleTemplate = null,
            footerRight = 0, footerRightTemplate = null,
        )
        val notReady = InkChromeSix.assemble(mixed, values(page = "0"), chapterReady = false)
        assertEquals("", notReady.headerLeft)

        val bookOnly = InkChromeSix.bindingsOf(
            headerLeft = 0, headerLeftTemplate = "{书名}",
            headerMiddle = 0, headerMiddleTemplate = null,
            headerRight = 0, headerRightTemplate = null,
            footerLeft = 0, footerLeftTemplate = null,
            footerMiddle = 0, footerMiddleTemplate = null,
            footerRight = 0, footerRightTemplate = null,
        )
        val ready = InkChromeSix.assemble(bookOnly, values(), chapterReady = false)
        assertEquals("红楼梦", ready.headerLeft)
    }
}
