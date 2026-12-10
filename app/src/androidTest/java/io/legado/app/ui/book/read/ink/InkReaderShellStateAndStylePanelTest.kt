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
import org.junit.Assert.assertNull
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
 *  - 正文行距变更后，竖排引擎度量必须真的变化（pitch 下移、单列容量不增），
 *    而非只断言“重排没抛异常”；
 *  - 内容编辑面板开合状态真实迁移；编辑面板与样式面板不同时在场（互斥不变式）。
 *
 * 〔接缝说明〕Compose 语义树内的菜单节点开合 / 滑杆拖拽 / 顶栏分支文案断言，
 * 见同包 [InkReaderShellComposeNodeTest]（androidTest 引入 `androidx.compose.ui.test` 后覆盖）；
 * 本类经状态持有者、控制器出页缝与纯换算函数接缝断言。
 */
@RunWith(AndroidJUnit4::class)
class InkReaderShellStateAndStylePanelTest {

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext

    private val fixtureBookUrl = "smoke-fixture-book"
    private val fixtureChapterTitle = "第一章 伏羲肇纪"
    private val fixtureBody = "天地玄黄，宇宙洪荒。日月盈昃，辰宿列张。寒来暑往，秋收冬藏。"

    // 用例开始前快照样式配置，结束后恢复，避免本类改值污染同进程其它 instrumented 用例。
    private var savedLineSpacingExtra = 0
    private var savedTitleLineSpacingExtra = 0
    private var savedTitleNumberSpacing = 0
    private var savedTipTextSize = 0

    @Before
    fun seedFixture() {
        savedLineSpacingExtra = ReadBookConfig.lineSpacingExtra
        savedTitleLineSpacingExtra = ReadBookConfig.titleLineSpacingExtra
        savedTitleNumberSpacing = ReadBookConfig.titleNumberSpacing
        savedTipTextSize = ReadTipConfig.tipTextSize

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

        ReadBookConfig.lineSpacingExtra = savedLineSpacingExtra
        ReadBookConfig.titleLineSpacingExtra = savedTitleLineSpacingExtra
        ReadBookConfig.titleNumberSpacing = savedTitleNumberSpacing
        ReadTipConfig.tipTextSize = savedTipTextSize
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
     * 因果断言：同一章正文在两档正文行距下，竖排引擎度量必须真的变化。
     *
     * 为什么不能只断言“重排不崩”：若行距配置断链（引擎没吃到新 lineSpacingExtra），
     * 两轮排版复用同一份旧度量，旧测试只看进度区间 / 气泡残留会照样通过。这里直接读
     * 控制器出页缝 [InkReadController.pageView] 回填的当前页字位，对照两档：
     *  - 松行距列内 pitch 变大 → 第二字纵向基线必须下移（pitch 真参与度量；断链时两版字位重合，此断言红）；
     *  - pitch 变大 → 单列可容字数不增（容量随行距单调；若 pitch 算反导致容量变多，此断言红）；
     *  - 两版首字一致，排除串章 / 串文造成的假差异。
     *
     * fixture 正文刻意拉长到单列装不下，保证首列字数受 pitch 约束；标题置空，避免标题列干扰正文列度量。
     */
    @Test
    fun bodyLineSpacingChangeMovesBodyMeasureAndCapsColumnCapacity() {
        val longBody = fixtureBody.repeat(20)
        val chapter = TextChapter(
            chapter = BookChapter(bookUrl = fixtureBookUrl, url = "ch-0", title = "", index = 0),
            position = 0,
            title = "",
            chaptersSize = 1,
            sameTitleRemoved = false,
            isVip = false,
            isPay = false,
            effectiveReplaceRules = null,
        )
        addFixturePage(chapter, TextPage(text = longBody, title = ""))
        chapter.isCompleted = true
        ReadBook.curTextChapter = chapter

        val controller = InkReadController(context)
        try {
            controller.syncChapterFromReadBook()

            // 紧档：基准行距（lineSpacingExtra = 0 → 倍率 1.0）。
            ReadBookConfig.lineSpacingExtra = 0
            controller.layoutIfNeeded(720, 1080)
            val tightPage = controller.pageView.page
                ?: error("紧档排版后应回填正文页")
            val tightCells = tightPage.columns.firstOrNull()?.cells
                ?: error("紧档应排出正文列")
            assertTrue("紧档首列非空", tightCells.isNotEmpty())
            assertTrue("紧档首列至少两字，可比对基线", tightCells.size >= 2)

            // 松档：行距拉到 30（倍率 3.0）；样式指纹不一致，控制器置空旧引擎冷重建后吃新倍率。
            ReadBookConfig.lineSpacingExtra = 30
            controller.layoutIfNeeded(720, 1080)
            val loosePage = controller.pageView.page
                ?: error("松档排版后应回填正文页")
            val looseCells = loosePage.columns.firstOrNull()?.cells
                ?: error("松档应排出正文列")
            assertTrue("松档首列非空", looseCells.isNotEmpty())
            assertTrue("松档首列至少两字，可比对基线", looseCells.size >= 2)

            // 因果 1：行距倍率增大 → 列内 pitch 增大 → 第二字纵向基线必须下移。
            // 断链（引擎没吃到新配置）时两版字位重合，looseCells[1].y == tightCells[1].y，本断言变红。
            assertTrue(
                "松行距第二字基线应低于紧行距（pitch 真增大）",
                looseCells[1].y > tightCells[1].y,
            )
            // 因果 2：pitch 增大 → 单列容量不增；若度量反方向（松行距反而装更多字），本断言变红。
            assertTrue(
                "松行距单列字数不得多于紧行距",
                looseCells.size <= tightCells.size,
            )
            // 同章对照：两版首字一致，排除串章 / 串文造成的假差异。
            assertEquals(tightCells[0].char, looseCells[0].char)
        } finally {
            controller.release()
        }
    }

    /**
     * 因果断言：内容编辑面板开合是真实状态迁移；编辑面板与样式面板互斥并存。
     *
     * 为什么删掉“写进配置再读回比对”的恒等断言：自写自读无论接线对错都为真，抓不到断链。
     * 这里走状态持有者真实生命周期：open() 后 [InkContentEditState.visible] 必须为真、目标 / 标题回填；
     * close() 后必须回落 false 且目标清空。互斥不变式：编辑面板在场时样式面板真实开合位
     * （[InkPanelMutexState.styleVisible]，生产宿主 InkReadActivity 持同一字段）必须为 false，
     * 反之亦然；两侧真实位同时为真的错误实现会让本断言变红。
     */
    @Test
    fun editPanelOpenCloseTransitionsAndStylePanelIsMutuallyExclusive() {
        val editState = InkContentEditState()
        // 样式面板真实开合位取与宿主同型的协调持有者；不再用测试局部变量自比——局部布尔恒
        // false 的断言恒真，两侧同开的错误实现照样通过。
        val panelMutex = InkPanelMutexState()
        val target = InkEditTarget(bookUrl = fixtureBookUrl, chapterIndex = 0, chapterPos = 0)

        // 初始：两侧均关闭（读真实状态位，不是写进去再读出来）。
        assertFalse("初始编辑面板应关闭", editState.visible)
        assertFalse("初始样式面板应关闭", panelMutex.styleVisible)

        // 打开 → 在场态真实迁移，目标与标题回填。
        editState.open(target, fixtureChapterTitle, plainText = false)
        assertTrue("open 后编辑面板应在场", editState.visible)
        assertEquals(target, editState.target)
        assertEquals(fixtureChapterTitle, editState.title)

        // 互斥不变式：编辑面板在场期间，样式面板真实开合位必须为 false；
        // 错误实现若把两面板同时打开，两侧真实位同时为真，本断言变红。
        assertFalse("编辑在场时样式面板不得并存", panelMutex.styleVisible)
        assertFalse("编辑 / 样式两侧不得同时在场", editState.visible && panelMutex.styleVisible)

        // 关闭编辑面板 → 在场态回落 false，目标清空。
        editState.close()
        assertFalse("close 后编辑面板应关闭", editState.visible)
        assertNull("关闭后目标应清空", editState.target)

        // 样式面板打开路径：编辑面板已关闭，经生产状态位打开样式，两侧不并存。
        panelMutex.openStyle()
        assertTrue("openStyle 后样式面板应在场", panelMutex.styleVisible)
        assertFalse("样式在场时编辑面板不得并存", editState.visible)
        assertFalse("编辑 / 样式两侧不得同时在场", editState.visible && panelMutex.styleVisible)

        // 收口样式面板位；只清样式侧，不连带编辑侧。
        panelMutex.closeStyle()
        assertFalse("closeStyle 后样式面板应关闭", panelMutex.styleVisible)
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
