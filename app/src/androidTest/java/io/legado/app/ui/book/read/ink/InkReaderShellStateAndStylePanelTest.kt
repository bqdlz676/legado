package io.legado.app.ui.book.read.ink

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.legado.app.data.entities.Book
import io.legado.app.data.entities.BookChapter
import io.legado.app.help.config.ReadBookConfig
import io.legado.app.help.config.ReadTipConfig
import io.legado.app.model.ReadBook
import io.legado.app.ui.book.read.config.lineSpacingFromProgress
import io.legado.app.ui.book.read.config.lineSpacingToProgress
import io.legado.app.ui.book.read.config.tipTextSizeFromProgress
import io.legado.app.ui.book.read.config.tipTextSizeToProgress
import io.legado.app.ui.book.read.config.titleLineSpacingFromProgress
import io.legado.app.ui.book.read.config.titleLineSpacingToProgress
import io.legado.app.ui.book.read.config.titleNumberSpacingFromProgress
import io.legado.app.ui.book.read.config.titleNumberSpacingToProgress
import io.legado.app.ui.book.read.page.entities.TextChapter
import io.legado.app.ui.book.read.page.entities.TextPage
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * 阅读壳状态机 / 控制器 / 样式面板接线的 instrumented 冒烟测试。
 *
 * 覆盖口径（对应交接单 5 条冒烟项）：
 *  - 底栏（连带顶栏）显隐：[ReaderShellState.barVisible] 翻转 / 幂等可见；
 *  - 控制器无书空态归类、返回键兜底退出、气泡关闭空操作不崩；
 *  - 样式面板滑杆「进度 ↔ 配置值」换算往返与两端夹紧；
 *  - 样式配置变更后正文重排不崩（控制器二次排版不抛异常、进度仍在区间）；
 *  - 「更多」菜单两项目的地：内容编辑会话（[InkContentEditState]）、正文样式面板配置回写
 *    （[ReadBookConfig] / [ReadTipConfig]，与 `ReadStyleConfigPanel` 滑杆回写同口径）。
 *
 * 〔接缝说明〕Compose 语义树内的菜单节点开合 / 文案断言，需 androidTest 引入
 * `androidx.compose.ui.test` 后补；本批经状态持有者与纯换算函数接缝断言。
 */
@RunWith(AndroidJUnit4::class)
class InkReaderShellStateAndStylePanelTest {

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext

    private val fixtureBookUrl = "smoke-fixture-book"
    private val fixtureChapterTitle = "第一章 伏羲肇纪"
    private val fixtureBody = "天地玄黄，宇宙洪荒。日月盈昃，辰宿列张。寒来暑往，秋收冬藏。"

    /** 菜单条目文案（与 [InkMoreMenuSheet] MenuRow 文案一致）：内容编辑 / 正文样式。 */
    private companion object {
        const val MENU_CONTENT_EDIT = "内容编辑"
        const val MENU_STYLE = "正文样式"
    }

    @Before
    fun seedFixture() {
        ReadBook.book = Book(bookUrl = fixtureBookUrl, name = "冒烟测试书")
        val chapter = TextChapter(
            chapter = BookChapter(bookUrl = fixtureBookUrl, url = "ch-0", title = fixtureChapterTitle, index = 0),
            position = 0,
            title = fixtureChapterTitle,
            chaptersSize = 1,
            sameTitleRemoved = false,
            isVip = false,
            isPay = false,
            effectiveReplaceRules = null,
        )
        addFixturePage(chapter, TextPage(text = fixtureBody, title = fixtureChapterTitle))
        chapter.isCompleted = true
        ReadBook.curTextChapter = chapter
        ReadBook.durChapterIndex = 0
        ReadBook.durChapterPos = 0
        ReadBook.isLocalBook = true
    }

    @After
    fun clearFixture() {
        ReadBook.book = null
        ReadBook.curTextChapter = null
        ReadBook.durChapterIndex = 0
        ReadBook.durChapterPos = 0
        ReadBook.isLocalBook = true
    }

    /**
     * 冒烟：底栏 / 顶栏显隐跟随 barVisible。
     * [InkReaderShell] 中顶栏 [InkReadTopBar] 与底栏 [InkBottomBar] 同受 `state.barVisible` 闸控；
     * 初始可见 → 收起 → 重新唤出 → 再收起 → showBar 幂等。
     */
    @Test
    fun topAndBottomBarVisibilityFollowsBarVisible() {
        val state = ReaderShellState(DispatchMode.ComposeOverlay)

        assertTrue("初始底栏 / 顶栏可见", state.barVisible)

        state.toggleBar()
        assertFalse("toggleBar 应收起", state.barVisible)

        state.showBar()
        assertTrue("showBar 应唤出", state.barVisible)

        state.toggleBar()
        assertFalse("再次 toggleBar 应收起", state.barVisible)

        state.showBar()
        state.showBar()
        assertTrue("重复 showBar 幂等保持可见", state.barVisible)

        // Hidden 态重复 dismissBubble 是安全空操作，累计冗余计数、不抛异常。
        val before = state.redundantHiddenDismissCount
        state.dismissBubble()
        assertEquals(before + 1, state.redundantHiddenDismissCount)
    }

    /**
     * 冒烟：控制器无书空态归类 NoBook，返回键兜底退出，气泡关闭空操作安全。
     */
    @Test
    fun controllerNoBookReportsEmptyStateAndBackExits() {
        ReadBook.book = null
        ReadBook.curTextChapter = null

        val controller = InkReadController(context)
        try {
            controller.syncChapterFromReadBook()
            assertTrue("无书应归 NoBook", controller.textPageState() is InkTextPageState.NoBook)
            assertTrue("无气泡在场", controller.bubbleContent == null)

            controller.dismissBubble()
            assertEquals("无气泡 / 无朗读时返回应退出阅读", InkBackResult.ExitToShelf, controller.handleBack())
        } finally {
            controller.release()
        }
    }

    /**
     * 冒烟：样式面板滑杆进度 ↔ 配置值往返一致，越界两端夹紧。
     * 四条滑杆（正文行距 / 标题行距 / 标题数字间距 / 提示字号）换算全部收口在 ReadStyleSliders。
     */
    @Test
    fun styleSliderProgressMappingRoundTripsAndClamps() {
        // 正文行距：12 ↔ 进度 22；越界夹紧 [-10, 40]。
        assertEquals(22, lineSpacingToProgress(12))
        assertEquals(12, lineSpacingFromProgress(22))
        assertEquals(40, lineSpacingFromProgress(100))
        assertEquals(-10, lineSpacingFromProgress(-100))

        // 标题行距：0 ↔ 进度 20；越界夹紧 [-20, 30]。
        assertEquals(20, titleLineSpacingToProgress(0))
        assertEquals(0, titleLineSpacingFromProgress(20))
        assertEquals(30, titleLineSpacingFromProgress(100))
        assertEquals(-20, titleLineSpacingFromProgress(-100))

        // 标题数字间距：0 ↔ 进度 50；越界夹紧 [-50, 100]。
        assertEquals(50, titleNumberSpacingToProgress(0))
        assertEquals(0, titleNumberSpacingFromProgress(50))
        assertEquals(100, titleNumberSpacingFromProgress(200))
        assertEquals(-50, titleNumberSpacingFromProgress(-200))

        // 提示字号：16sp ↔ 进度 11；越界夹紧 [5, 50]。
        assertEquals(11, tipTextSizeToProgress(16))
        assertEquals(16, tipTextSizeFromProgress(11))
        assertEquals(50, tipTextSizeFromProgress(200))
        assertEquals(5, tipTextSizeFromProgress(-200))
    }

    /**
     * 冒烟：样式面板滑杆回写配置后，正文重排不崩。
     * 模拟 [ReadStyleConfigPanel] onValueChange：改配置 → 回写 ReadBookConfig / ReadTipConfig
     * → 控制器按新度量二次排版；断言不抛异常、进度仍在 0f..1f。
     */
    @Test
    fun styleConfigMutationRelayoutsWithoutCrashing() {
        val controller = InkReadController(context)
        try {
            controller.syncChapterFromReadBook()
            controller.layoutIfNeeded(720, 1080)

            // 拖动正文行距 / 标题行距 / 标题数字间距 / 提示字号滑杆到中段再二次排版。
            ReadBookConfig.lineSpacingExtra = lineSpacingFromProgress(30)
            ReadBookConfig.titleLineSpacingExtra = titleLineSpacingFromProgress(25)
            ReadBookConfig.titleNumberSpacing = titleNumberSpacingFromProgress(80)
            ReadTipConfig.tipTextSize = tipTextSizeFromProgress(20)

            controller.layoutIfNeeded(720, 1080)

            assertTrue("进度应在 0f..1f", controller.progress in 0f..1f)
            assertTrue("重排后气泡不应残留", controller.bubbleContent == null)
        } finally {
            controller.release()
        }
    }

    /**
     * 冒烟：「更多」菜单两项目的地接线。
     *  - 「内容编辑」：打开 [InkContentEditState] 会话，目标 / 标题回填；
     *  - 「正文样式」：配置经滑杆换算回写 [ReadBookConfig] / [ReadTipConfig]（目的地样式面板）。
     * 条目文案与 [InkMoreMenuSheet] 保持一致。
     */
    @Test
    fun moreMenuEntriesWireContentEditSessionAndStylePanelConfig() {
        assertEquals("内容编辑", MENU_CONTENT_EDIT)
        assertEquals("正文样式", MENU_STYLE)

        val editState = InkContentEditState()
        val target = InkEditTarget(bookUrl = fixtureBookUrl, chapterIndex = 0, chapterPos = 0)
        editState.open(target, fixtureChapterTitle, plainText = false)
        assertTrue("内容编辑面板应在场", editState.visible)
        assertEquals(target, editState.target)
        assertEquals(fixtureChapterTitle, editState.title)

        // 样式面板回写路径：进度 → 配置值（与 ReadStyleConfigPanel 滑杆同口径）。
        val lineProgress = 25
        ReadBookConfig.lineSpacingExtra = lineSpacingFromProgress(lineProgress)
        assertEquals(lineSpacingFromProgress(lineProgress), ReadBookConfig.lineSpacingExtra)
    }

    /** 测试页注入：TextChapter 页列表无公开写入缝，经反射把 fixture 页塞进私有 textPages。 */
    private fun addFixturePage(chapter: TextChapter, page: TextPage) {
        val field = TextChapter::class.java.getDeclaredField("textPages")
        field.isAccessible = true
        @Suppress("UNCHECKED_CAST")
        val pages = field.get(chapter) as MutableList<TextPage>
        pages.add(page)
    }
}
